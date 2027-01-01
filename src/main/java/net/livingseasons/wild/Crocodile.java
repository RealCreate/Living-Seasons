package net.livingseasons.wild;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Crocodiles bask with open jaws and float with only their eyes above the water. Whoever swims close is stalked and bitten, and on
 * land they hiss first. One that was fed leaves people alone.
 */
public class Crocodile extends WildSwimmer {
	public static final int GAPE = 1, HISS = 2, SNAP = 3;
	private static final Gait GAIT = new Gait(0.8f, 1.25f, 3.4f, 0.55f);
	public static final List<String> COATS = List.of("green", "dark", "sandy", "white");

	/** Ticks of the bite that is going on, and until the next. */
	private int snap, cool;

	public Crocodile(EntityType<? extends Crocodile> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.15).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return land.is(ConventionalBiomeTags.IS_SWAMP) ? new int[]{45, 40, 14, 1} : new int[]{35, 14, 50, 1};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
		goalSelector.addGoal(6, new Stroll(0.9, 300));
	}

	@Override
	protected double swimPace() {
		return 0.13;
	}

	/** Most of the time it floats. */
	@Override
	protected double depth(double bottom, double surface) {
		return random.nextInt(4) == 0 ? super.depth(bottom, surface) : Math.max(bottom + 0.1, surface - 0.62);
	}

	@Override
	protected float beatsPerTick() {
		return 0.038f;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.CHICKEN) || stack.is(Items.COD) || stack.is(Items.SALMON);
	}

	@Override
	public boolean belongs(Season season) {
		return season != Season.WINTER || !(level() instanceof ServerLevel level) || !Climate.isFreezing(level, blockPosition());
	}

	/** Someone it would bite. */
	private @Nullable Player victim(ServerLevel level, double far) {
		if (isBaby() || !isWild() || level.getDifficulty() == Difficulty.PEACEFUL) {
			return null;
		}
		Player near = level.getNearestPlayer(getX(), getY(), getZ(), far, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		return near != null && hasLineOfSight(near) ? near : null;
	}

	private void snapAt(Entity victim) {
		act(SNAP, 20);
		snap = 18;
		getNavigation().stop();
		turnTo(victim);
		say(WildSounds.CROCODILE_GROWL);
	}

	private void turnTo(Entity victim) {
		turn(victim.position().subtract(position()));
	}

	/** The jaws shut in the middle of the leap. */
	private void snapping(ServerLevel level) {
		snap--;
		if (snap == 9) {
			cool = 70;
			playSound(SoundEvents.EVOKER_FANGS_ATTACK, 0.7f, 0.8f);
			Vec3 jaws = position().add(Vec3.directionFromRotation(0, getYRot()).scale(1.5));
			for (Player p : level.getEntitiesOfClass(Player.class, around(2.4, 1.2), EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
				if (p.distanceToSqr(jaws) < 2.1 * 2.1) {
					doHurtTarget(level, p);
				} else {
					Deeds.near(level, blockPosition(), 5, "wild/croc_miss");
				}
			}
		}
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		if (snap > 0) {
			setDeltaMovement(getDeltaMovement().scale(0.92).add(0, snap < 9 ? -0.03 : 0, 0));
			return true;
		}
		Player victim = cool > 0 ? null : victim(level, 12);
		if (victim == null || !victim.isInWater() && distanceToSqr(victim) > 4.5 * 4.5) {
			return false;
		}
		double far = distanceTo(victim);
		if (far < 3.4) {
			Vec3 d = victim.position().subtract(position());
			setDeltaMovement(d.normalize().scale(0.34).add(0, d.y > -0.5 ? 0.16 : 0, 0));
			snapAt(victim);
			playSound(SoundEvents.GENERIC_SPLASH, 0.8f, 0.8f);
			level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.7, getZ(), 40, 0.8, 0.1, 0.8, 0.2);
		} else {
			// Slowly, like a log, and the last blocks fast.
			double low = victim.isUnderWater() ? victim.getY() : top(level, getBlockX(), getBlockZ()) - 0.62;
			steer(new Vec3(victim.getX(), low, victim.getZ()), far < 6 ? 2.1 : 0.9);
		}
		return true;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (cool > 0) {
			cool--;
		}
		if (!isOnLand()) {
			return;
		}
		if (snap > 0) {
			snapping(level);
			return;
		}
		Player near = tickCount % 4 == 0 || act() == HISS ? victim(level, 6) : null;
		if (near != null && distanceTo(near) < (near.isDiscrete() ? 3 : 6)) {
			turnTo(near);
			if (act() != HISS) {
				getNavigation().stop();
				act(HISS, 60);
				say(WildSounds.CROCODILE_HISS);
			} else if (cool <= 0 && distanceTo(near) < (near.isDiscrete() ? 1.7 : 2.9) && actLeft() < 50) {
				snapAt(near);
			}
		} else if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		} else if (isIdle() && random.nextInt(90) == 0) {
			if (isBaby()) {
				say(WildSounds.CROCODILE_CHIRP);
				calm = 200;
			} else if (level.isDarkOutside()) {
				toSea(40);
			} else {
				act(GAPE, 300 + random.nextInt(500));
				calm = 100 + random.nextInt(200);
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (snap > 0 && isInWater() && level() instanceof ServerLevel level && isAlive()) {
			snapping(level);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (by instanceof Player && !isBaby() && snap <= 0 && distanceTo(by) < 3.5) {
			snapAt(by);
		} else {
			toSea(0);
		}
	}

	@Override
	protected float actPace(int act) {
		return act == SNAP ? 0.3f : act == HISS ? 0.16f : 0.05f;
	}

	@Override
	public float getVoicePitch() {
		return 1 + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return isBaby() ? WildSounds.CROCODILE_CHIRP : WildSounds.CROCODILE_GROWL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return isBaby() ? WildSounds.CROCODILE_CHIRP : WildSounds.CROCODILE_GROWL;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.TURTLE_SHAMBLE, 0.2f, 0.6f);
	}
}
