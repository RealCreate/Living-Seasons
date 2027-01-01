package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Moose live alone or with their calf in the cold woods, and wade into ponds to eat what grows there. In fall the bulls call. A bull in
 * fall and a cow with a calf want to be left alone: they shake their heads first, and run at whoever stays.
 */
public class Moose extends WildAnimal {
	public static final int GRAZE = 1, CALL = 2, THREAT = 3;
	public static final int BULL = 0, COW = 1;
	private static final Gait GAIT = new Gait(1.25f, 1.25f, 6.6f, 0.62f);
	public static final List<String> COATS = List.of("brown", "dark", "tawny", "white");

	private int angry;

	public Moose(EntityType<? extends Moose> type, Level level) {
		super(type, level);
		setPathfindingMalus(PathType.WATER, 0);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 36).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.ATTACK_KNOCKBACK, 1.4)
			.add(Attributes.FOLLOW_RANGE, 20).add(Attributes.KNOCKBACK_RESISTANCE, 0.6).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{54, 26, 18, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.moose." + (isBaby() ? "young" : kind()) + (isRare() ? ".white" : ""));
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	public boolean isBull() {
		return kind() == BULL;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this) {
			@Override
			public boolean canUse() {
				return getFluidHeight(FluidTags.WATER) > getBbHeight() * 0.62; // it stands in ponds
			}
		});
		goalSelector.addGoal(1, new PanicGoal(this, 1.5) {
			@Override
			protected boolean shouldPanic() {
				return isBaby() && super.shouldPanic();
			}
		});
		goalSelector.addGoal(2, new Charge());
		goalSelector.addGoal(3, new BreedGoal(this, 0.7));
		goalSelector.addGoal(4, new TemptGoal(this, 0.75, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 0.9));
		goalSelector.addGoal(6, new Wade());
		goalSelector.addGoal(7, new RandomStrollGoal(this, 0.6, 140) {
			@Override
			public boolean canUse() {
				return act() == 0 && super.canUse();
			}
		});
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 14));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return !isBaby() && super.canUse();
			}
		});
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.APPLE) || stack.is(Items.SEAGRASS);
	}

	private boolean isTouchy(ServerLevel level) {
		return !isBaby() && (isBull() ? SeasonClock.isActive() && SeasonClock.season() == Season.FALL : !level.getEntitiesOfClass(Moose.class, around(10, 4), Moose::isBaby).isEmpty());
	}

	@Override
	protected void live(ServerLevel level) {
		LivingEntity foe = getTarget();
		if (foe != null && (++angry > 200 || distanceToSqr(foe) > 18 * 18 || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(foe))) {
			setTarget(null);
			calm = 100;
		}
		if (foe == null) {
			angry = 0;
			if (tickCount % 10 == 0 && isWild() && isTouchy(level)) {
				Player near = level.getNearestPlayer(getX(), getY(), getZ(), 8, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
				if (near != null && hasLineOfSight(near)) {
					if (act() != THREAT && calm <= 0) {
						getNavigation().stop();
						act(THREAT, 60);
						say(WildSounds.MOOSE_GRUNT);
					} else if (act() == THREAT && actLeft() < 20 && distanceToSqr(near) < 6 * 6) {
						setTarget(near);
						stopAct();
						Deeds.near(level, blockPosition(), 8, "wild/moose_charge");
					}
				}
			}
			if (act() == THREAT) {
				Player near = level.getNearestPlayer(this, 12);
				if (near != null) {
					lookAt(near, 12, 30);
					yBodyRot = Mth.rotLerp(0.2f, yBodyRot, getYRot());
				}
			}
		}
		if (act() == CALL && actLeft() == 60) {
			say(WildSounds.MOOSE_CALL);
			Deeds.near(level, blockPosition(), 28, "wild/moose_call");
		}
		if (act() == GRAZE && isInWater() && tickCount % 12 == 0) {
			Vec3 at = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() * 1.3));
			level.sendParticles(ParticleTypes.SPLASH, at.x, getY() + getFluidHeight(FluidTags.WATER) + 0.05, at.z, 6, 0.2, 0, 0.2, 0);
		}
		if (act() != 0 && act() != THREAT && !getNavigation().isDone()) {
			stopAct();
		}
		if (act() == 0 && calm <= 0 && foe == null && getNavigation().isDone() && (onGround() || isInWater())) {
			if (!isBaby() && SeasonClock.isActive() && SeasonClock.season() == Season.FALL && random.nextInt(isBull() ? 900 : 2400) == 0) {
				act(CALL, 80);
				calm = 300;
			} else if (random.nextInt(90) == 0) {
				act(GRAZE, 100 + random.nextInt(200));
				calm = 40 + random.nextInt(120);
			}
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && random.nextInt(3) != 0) { // that will do
			setTarget(null);
			calm = 160;
		}
		return hit;
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		stopAct();
	}

	@Override
	protected float actPace(int act) {
		return act == GRAZE ? 0.045f : 0.16f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return random.nextInt(3) == 0 ? WildSounds.MOOSE_GRUNT : null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.MOOSE_GRUNT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.MOOSE_GRUNT;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.6f : isBull() ? 1 : 1.18f) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.HORSE_EAT, 0.6f, 0.9f);
	}

	/** Trots at whoever did not listen, head down. */
	private final class Charge extends MeleeAttackGoal {
		Charge() {
			super(Moose.this, 1.5, true);
		}

		@Override
		protected void checkAndPerformAttack(LivingEntity target) {
			if (canPerformAttack(target)) {
				resetAttackCooldown();
				swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
				doHurtTarget(getServerLevel(Moose.this), target);
				say(WildSounds.MOOSE_GRUNT);
			}
		}
	}

	/** Goes to shallow water now and then, and eats there. */
	private final class Wade extends Goal {
		private @Nullable BlockPos pond;

		Wade() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (act() != 0 || isBaby() || isInWater() || random.nextInt(500) != 0) {
				return false;
			}
			pond = null;
			for (int i = 0; i < 30 && pond == null; i++) {
				int x = getBlockX() + random.nextInt(41) - 20, z = getBlockZ() + random.nextInt(41) - 20;
				if (WildAnimal.isThere(level(), new BlockPos(x, 0, z))) {
					BlockPos p = new BlockPos(x, top(level(), x, z) - 1, z);
					if (level().getFluidState(p).is(FluidTags.WATER) && level().getFluidState(p.below()).isEmpty()) {
						pond = p;
					}
				}
			}
			return pond != null;
		}

		@Override
		public void start() {
			getNavigation().moveTo(pond.getX() + 0.5, pond.getY(), pond.getZ() + 0.5, 0.65);
		}

		@Override
		public boolean canContinueToUse() {
			return !getNavigation().isDone();
		}

		@Override
		public void stop() {
			if (isInWater() && act() == 0) {
				act(GRAZE, 200 + random.nextInt(200));
			}
		}
	}
}
