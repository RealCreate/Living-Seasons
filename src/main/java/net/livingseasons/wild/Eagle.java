package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Eagles sit on the highest thing around, circle over the land without a beat of their wings, and come down for fish and hares. What they
 * caught they carry home in their feet and eat there.
 */
public class Eagle extends WildBird {
	public static final int CALL = 1, SPREAD = 2, EAT = 3, DIVE = 4, GRAB = 5;
	/** The kind of one that has a fish. */
	public static final int FISH = 1;
	private static final Gait GAIT = new Gait(0.5f, 0.6f);
	public static final List<String> COATS = List.of("golden", "bald", "sea", "white");

	private int rest = 200 + random.nextInt(500);
	/** The middle of its circles, where it is on them, and how many more steps of them there are. */
	private @Nullable Vec3 middle;
	private double angle, wide;
	private int circles;
	/** Where it strikes, and at whom if it is not a fish. */
	private @Nullable Vec3 strike;
	private @Nullable Animal prey;
	private int striking;

	public Eagle(EntityType<? extends Eagle> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 14).add(Attributes.MOVEMENT_SPEED, 0.12).add(Attributes.ATTACK_DAMAGE, 6);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{34, 36, 28, 2} : new int[]{56, 24, 18, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.eagle." + (isBaby() ? "young" : coatName()));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 1));
		goalSelector.addGoal(4, new TemptGoal(this, 1.2, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.COD) || stack.is(Items.SALMON) || stack.is(Items.RABBIT);
	}

	@Override
	public boolean hasFish() {
		return kind() == FISH;
	}

	@Override
	protected double cruisingPace() {
		return 0.38;
	}

	@Override
	protected float beatsPerTick() {
		return 0.11f;
	}

	@Override
	protected float actPace(int act) {
		return act == DIVE || act == GRAB ? 0.14f : 0.16f;
	}

	@Override
	protected void live(ServerLevel level) {
		if (strike != null) {
			swoop(level);
			return;
		}
		super.live(level);
		if (isFlying()) {
			if (!hasGoal() && off == null) {
				lost(level);
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 12, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && !isFood(near.getMainHandItem())) {
				double far = distanceToSqr(near);
				if (far < Mth.square(near.isDiscrete() ? 2.2 : WildAnimals.isLoud(near) ? 12 : 7)) {
					lost(level);
					return;
				} else if (near.isDiscrete() && far < 5 * 5 && act() != SPREAD && calm <= 0) {
					act(SPREAD, 50); // this far and no further
					calm = 120;
					say(WildSounds.EAGLE_CALL);
				}
			}
		}
		if (isInWater() || !onGround() && getDeltaMovement().y < -0.25) {
			lost(level);
			return;
		}
		boolean night = level.isDarkOutside();
		if (isIdle() && !night && random.nextInt(600) == 0) {
			act(CALL, 44);
			calm = 200;
			say(WildSounds.EAGLE_CALL);
		}
		if (--rest <= 0 && !isLeashed() && act() == 0 && !isInLove()) {
			rest = 500 + random.nextInt(1000);
			if (!night && !isBaby()) {
				soar(level);
			}
		}
	}

	/** Goes up and around over where it sat. */
	void soar(ServerLevel level) {
		middle = position().add(0, 12 + random.nextInt(8), 0);
		wide = 12 + random.nextInt(8);
		angle = random.nextDouble() * Mth.TWO_PI;
		circles = 14 + random.nextInt(22);
		around();
	}

	private void around() {
		angle += 0.62;
		flyTo(middle.add(Math.cos(angle) * wide, Math.sin(angle * 0.31) * 2, Math.sin(angle) * wide), cruisingPace(), false);
	}

	@Override
	protected void arrived(ServerLevel level) {
		if (isFlying() && middle != null) {
			if (circles % 7 == 3 && random.nextInt(2) == 0) {
				say(WildSounds.EAGLE_CALL);
				Deeds.near(level, blockPosition(), 48, "wild/eagle_call");
			}
			if (--circles > 0) {
				around();
			} else {
				middle = null;
				if (!hunt(level)) {
					lost(level);
				}
			}
		} else if (!isFlying() && hasFish()) {
			act(EAT, 150);
			calm = 200;
		}
	}

	@Override
	protected void actEnded(int act) {
		if (act == EAT && !isFlying()) {
			setKind(0);
			playSound(SoundEvents.FOX_EAT, 0.5f, 1);
		}
	}

	/** Looks for a fish below, or for a hare. */
	boolean hunt(ServerLevel level) {
		if (!hasFish() && random.nextInt(3) == 0) {
			prey = level.getEntitiesOfClass(Animal.class, around(24, 40), a -> isFairGame(level, a) && a.getY() < getY() - 3 && isFree(level, a.position().add(0, 0.6, 0))).stream().findFirst().orElse(null);
			if (prey != null) {
				strike(prey.position());
				return true;
			}
		}
		for (int i = 0; i < 50 && !hasFish(); i++) {
			int x = getBlockX() + random.nextInt(57) - 28, z = getBlockZ() + random.nextInt(57) - 28;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			Vec3 at = new Vec3(x + 0.5, y + 0.05, z + 0.5);
			double flat = at.subtract(position()).horizontalDistance();
			if (level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER) && flat > 7 && getY() - y > 2 && flat > (getY() - y) * 0.7 && isFree(level, at.add(0, 0.4, 0))) {
				prey = null;
				strike(at);
				return true;
			}
		}
		return false;
	}

	void strike(Vec3 at) {
		stopAct();
		setFlying(true);
		strike = at;
		striking = 0;
		act(DIVE, 0);
	}

	private boolean isFree(ServerLevel level, Vec3 to) {
		return level.clip(new ClipContext(getEyePosition(), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	/** Down in one long line with its feet in front at the end, and up again without a stop. */
	private void swoop(ServerLevel level) {
		if (prey != null && prey.isAlive()) {
			strike = prey.position().add(0, 0.2, 0);
		}
		Vec3 to = strike.subtract(position());
		double left = to.length();
		if (left < 4.5 && act() != GRAB) {
			stopAct();
			act(GRAB, 0);
		}
		if (left < 0.95 || ++striking > 130 || horizontalCollision && striking > 20) {
			if (left < 1.5) {
				if (prey == null) {
					playSound(SoundEvents.GENERIC_SPLASH, 0.5f, 1.3f);
					level.sendParticles(ParticleTypes.SPLASH, strike.x, strike.y + 0.1, strike.z, 40, 0.35, 0.1, 0.35, 0.25);
					setKind(FISH);
					Deeds.near(level, blockPosition(), 48, "wild/eagle_fish");
				} else if (prey.isAlive() && random.nextInt(2) == 0) {
					doHurtTarget(level, prey);
				}
			}
			Vec3 on = getDeltaMovement().multiply(1, 0, 1).normalize().scale(0.42).add(0, 0.16, 0);
			strike = null;
			prey = null;
			stopAct();
			steer(on);
			lost(level);
			return;
		}
		double fast = Math.min(0.72, 0.3 + striking * 0.014);
		steer(getDeltaMovement().lerp(to.normalize().scale(fast), left < 5 ? 0.45 : 0.16));
	}

	/** The highest place around. */
	@Override
	protected void lost(ServerLevel level) {
		middle = null;
		Vec3 best = null;
		for (int i = 0; i < 5; i++) {
			Vec3 to = perch(8, 34, true);
			if (to != null && (best == null || to.y > best.y)) {
				best = to;
			}
		}
		if (best != null) {
			flyTo(best, cruisingPace(), true);
		} else if (!isFlying() || !hasGoal()) {
			soar(level);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			lost(level);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.EAGLE_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.EAGLE_CALL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.4f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
