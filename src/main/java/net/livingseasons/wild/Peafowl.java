package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A peacock opens his wheel for a peahen, most of all in spring, and lets every feather tremble. They sleep up in the trees, and scream
 * when a monster comes near, so some people keep them by the house.
 */
public class Peafowl extends WildBird {
	public static final int FAN = 1, RATTLE = 2, CALL = 3, PECK = 4;
	public static final int COCK = 0, HEN = 1;
	private static final Gait GAIT = new Gait(0.9f, 0.8f, 3.9f, 0.36f);
	public static final List<String> COATS = List.of("blue", "green", "dark", "white");

	private int warned, wheel;
	private boolean roosts;

	public Peafowl(EntityType<? extends Peafowl> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.2).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{58, 24, 14, 4};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.peacock." + (isBaby() ? "young" : kind()) + (isRare() ? ".white" : ""));
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	public boolean isCock() {
		return kind() == COCK && !isBaby();
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(3, new BreedGoal(this, 0.75));
		goalSelector.addGoal(4, new TemptGoal(this, 0.85, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1));
		goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.72) {
			@Override
			public boolean canUse() {
				return act() == 0 && !roosts && !isFlying() && super.canUse();
			}
		});
		goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 10));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(ItemTags.CHICKEN_FOOD);
	}

	@Override
	protected double cruisingPace() {
		return 0.38;
	}

	@Override
	protected float beatsPerTick() {
		return 0.23f;
	}

	@Override
	protected float restless() {
		return 1;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isFlying()) {
			if (!hasGoal() && off == null) {
				lost(level);
			}
			return;
		}
		if (warned > 0) {
			warned--;
		}
		if ((tickCount + getId()) % 5 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 1.5 : WildAnimals.isLoud(near) ? 9 : 3.5) && !isFood(near.getMainHandItem())) {
				away(level, near.position());
				return;
			}
		}
		if ((tickCount + getId()) % 30 == 0 && warned == 0 && !isBaby()) {
			Entity bad = level.getEntitiesOfClass(LivingEntity.class, around(16, 8), e -> e.isAlive() && (e instanceof Monster || e instanceof Lion l && l.isHunting())).stream().filter(this::hasLineOfSight).findFirst().orElse(null);
			if (bad != null) {
				warned = 500;
				getNavigation().stop();
				stopAct();
				call();
				if (!isWild()) {
					Deeds.near(level, blockPosition(), 32, "wild/peacock_guard");
				}
			}
		}
		if (act() == CALL && actLeft() == 32) {
			say(WildSounds.PEACOCK_SCREAM);
		} else if (act() == FAN || act() == RATTLE) {
			wheel(level);
		} else if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		}
		sleep(level);
		if (!roosts && isIdle() && !isLeashed()) {
			boolean spring = SeasonClock.isActive() && SeasonClock.season() == Season.SPRING;
			if (isCock() && !level.isDarkOutside() && random.nextInt(spring ? 260 : 1600) == 0) {
				open();
			} else if (random.nextInt(1600) == 0 && !isBaby()) {
				call();
			} else if (random.nextInt(70) == 0) {
				act(PECK, 50 + random.nextInt(90));
				calm = 30;
			}
		}
	}

	void open() {
		act(FAN, 120);
		wheel = 2 + random.nextInt(4);
		calm = 400;
	}

	private void call() {
		act(CALL, 40);
		calm = Math.max(calm, 80);
	}

	/** Turns to whoever is there to see it, and trembles from time to time. */
	private void wheel(ServerLevel level) {
		LivingEntity hen = level.getEntitiesOfClass(Peafowl.class, around(8, 3), p -> p.kind() == HEN && !p.isBaby()).stream().findFirst().orElse(null);
		LivingEntity to = hen != null ? hen : level.getNearestPlayer(this, 8);
		if (to != null) {
			float yaw = (float) (Mth.atan2(to.getZ() - getZ(), to.getX() - getX()) * Mth.RAD_TO_DEG) - 90 + Mth.sin(tickCount * 0.03f) * 30;
			setYRot(Mth.rotLerp(0.05f, getYRot(), yaw));
		} else {
			setYRot(getYRot() + Mth.sin(tickCount * 0.02f) * 0.8f);
		}
		yBodyRot = yHeadRot = getYRot();
		getNavigation().stop();
		if (act() == RATTLE && actLeft() % 14 == 0) {
			say(WildSounds.PEACOCK_RATTLE);
		}
		if (actLeft() == 1 && --wheel > 0) {
			act(act() == FAN ? RATTLE : FAN, 60 + random.nextInt(50));
			Deeds.near(level, blockPosition(), 16, "wild/peacock_fan");
		}
	}

	/** At night up into a tree, and down again in the morning. */
	private void sleep(ServerLevel level) {
		if (isBaby() || isLeashed() || tickCount % 40 != 0) {
			return;
		}
		if (level.isDarkOutside() && !roosts && isWild()) {
			if (random.nextInt(4) == 0) {
				Vec3 to = perch(3, 16, true);
				if (to != null && level.getBlockState(BlockPos.containing(to).below()).is(BlockTags.LEAVES)) {
					roosts = true;
					flyTo(to, cruisingPace(), true);
				}
			}
		} else if (!level.isDarkOutside() && level.getBlockState(blockPosition().below()).is(BlockTags.LEAVES) && random.nextInt(4) == 0) {
			Vec3 to = perch(3, 16, false);
			if (to != null) {
				flyTo(to, cruisingPace(), true);
			}
			roosts = false;
		} else if (!level.isDarkOutside()) {
			roosts = false;
		}
	}

	private void away(ServerLevel level, Vec3 from) {
		stopAct();
		for (int i = 0; i < 5; i++) {
			Vec3 to = perch(6, 18, random.nextBoolean());
			if (to != null && to.distanceToSqr(from) > distanceToSqr(from) + 16) {
				flyTo(to, cruisingPace(), true);
				return;
			}
		}
		lost(level);
	}

	@Override
	protected void lost(ServerLevel level) {
		Vec3 to = perch(4, 20, false);
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			say(WildSounds.PEACOCK_SCREAM);
			away(level, by == null ? position().add(1, 0, 0) : by.position());
		}
	}

	@Override
	protected float actPace(int act) {
		return act == FAN || act == RATTLE ? 0.04f : 0.16f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.PEACOCK_SCREAM;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.PEACOCK_SCREAM;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.PARROT_STEP, 0.1f, 0.8f);
	}
}
