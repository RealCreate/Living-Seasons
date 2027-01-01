package net.livingseasons.wild;

import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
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
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Brown bears mind their own business, as long as nobody hurts them or comes near their cubs. They fish salmon and eat berries, most
 * of all in fall, and sleep all winter under a roof of rock. Whoever stamps through a den wakes a very angry bear.
 */
public class Bear extends WildAnimal {
	public static final int RISE = 1, SLEEP = 2, FISH = 3, EAT = 4, THREAT = 5;
	private static final Gait GAIT = new Gait(1.15f, 1.18f, 5.6f, 0.62f);

	/** Ticks until it is hungry again. */
	private int full = 200;
	private int nextSnore;

	public static final List<String> COATS = List.of("brown", "cinnamon", "black", "spirit");

	public Bear(EntityType<? extends Bear> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 7)
			.add(Attributes.FOLLOW_RANGE, 20).add(Attributes.KNOCKBACK_RESISTANCE, 0.5).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{55, 35, 7, 3} : new int[]{45, 15, 37, 3};
	}

	@Override
	protected Component getTypeName() {
		return coat() > 1 ? Component.translatable("entity.livingseasons.bear." + coatName()) : super.getTypeName();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this) {
			@Override
			public boolean canUse() {
				return act() != FISH && super.canUse();
			}
		});
		goalSelector.addGoal(1, new Sleep());
		goalSelector.addGoal(2, new Fight());
		goalSelector.addGoal(3, new BreedGoal(this, 0.7));
		goalSelector.addGoal(4, new TemptGoal(this, 0.75, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 0.85));
		goalSelector.addGoal(6, new Feed());
		goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.65) {
			@Override
			public boolean canUse() {
				return act() == 0 && super.canUse();
			}
		});
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return !isBaby() && super.canUse();
			}
		}.setAlertOthers());
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SALMON) || stack.is(Items.HONEYCOMB);
	}

	public boolean isAsleep() {
		return act() == SLEEP;
	}

	private static boolean isWinter() {
		return SeasonClock.isActive() && SeasonClock.season() == Season.WINTER;
	}

	/** Puts it to sleep for as long as winter lasts. */
	void sleep() {
		getNavigation().stop();
		setTarget(null);
		act(SLEEP, 0);
	}

	private void wake(@Nullable Player by) {
		if (isAsleep()) {
			stopAct();
			calm = 1200;
			if (by != null) {
				act(THREAT, 30);
				say(WildSounds.BEAR_ROAR);
				if (!isBaby()) {
					setTarget(by);
				}
			}
		}
	}

	@Override
	protected void live(ServerLevel level) {
		if (isAsleep()) {
			if (nextSnore-- <= 0) {
				nextSnore = 90 + random.nextInt(60);
				say(WildSounds.BEAR_SNORE);
			}
			if (tickCount % 10 == 0) {
				List<Player> near = level.getEntitiesOfClass(Player.class, around(7, 3), p -> !p.isSpectator() && hasLineOfSight(p));
				for (Player p : near) {
					if (p instanceof net.minecraft.server.level.ServerPlayer s && net.livingseasons.deeds.Deeds.count(s, "wild/den") == 0) {
						net.livingseasons.deeds.Deeds.add(s, "wild/den", 1);
					}
				}
				near.stream().filter(p -> !p.isCreative() && !p.isDiscrete() && distanceToSqr(p) < 3.2 * 3.2 && random.nextInt(3) == 0).findFirst().ifPresent(this::wake);
				if (!isWinter() && random.nextInt(20) == 0) {
					wake(null);
				}
			}
			return;
		}
		if (full > 0) {
			full--;
		}
		LivingEntity foe = getTarget();
		if (foe != null && (distanceToSqr(foe) > 22 * 22 || foe instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			setTarget(null);
		}
		// Between it and its cubs is no good place to be.
		if (foe == null && !isBaby() && tickCount % 20 == 0 && !level.getEntitiesOfClass(Bear.class, around(9, 4), Bear::isBaby).isEmpty()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 7, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && hasLineOfSight(near) && !(isFood(near.getMainHandItem()) && !isWild())) {
				if (act() == 0) {
					act(THREAT, 30);
					getLookControl().setLookAt(near);
					say(WildSounds.BEAR_ROAR);
				} else if (act() == THREAT && distanceToSqr(near) < 5 * 5) {
					setTarget(near);
				}
			}
		}
		if (foe == null && isIdle() && !isBaby() && random.nextInt(700) == 0) {
			act(RISE, 100);
			calm = 200;
			say(WildSounds.BEAR_GROWL);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (isAsleep()) {
			wake(by instanceof Player p ? p : null);
		} else if (act() == RISE || act() == FISH || act() == EAT) {
			stopAct();
		}
	}

	@Override
	protected float actPace(int act) {
		return act == SLEEP ? 0.03f : act == RISE ? 0.25f : 0.12f;
	}

	@Override
	protected boolean isImmobile() {
		return super.isImmobile() || isAsleep() || act() == RISE;
	}

	@Override
	public boolean isPushable() {
		return !isAsleep() && super.isPushable();
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return isAsleep() ? null : WildSounds.BEAR_GROWL;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.BEAR_GROWL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.BEAR_ROAR;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.12f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.POLAR_BEAR_STEP, 0.15f, 0.9f);
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.POLAR_BEAR_STEP, 0.4f, 0.6f);
	}

	private void crumbs(ServerLevel level, ItemStack of) {
		Vec3 at = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() * 0.9)).add(0, 0.6, 0);
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, of.getItem()), at.x, at.y, at.z, 5, 0.12, 0.1, 0.12, 0.05);
	}

	/** Runs at its foe, rears up just before the blow, and strikes with a paw. */
	private final class Fight extends MeleeAttackGoal {
		Fight() {
			super(Bear.this, 1.45, true);
		}

		@Override
		public boolean canUse() {
			return !isBaby() && !isAsleep() && super.canUse();
		}

		@Override
		protected void checkAndPerformAttack(LivingEntity target) {
			if (canPerformAttack(target)) {
				resetAttackCooldown();
				swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
				doHurtTarget(getServerLevel(Bear.this), target);
				say(WildSounds.BEAR_GROWL);
			}
		}
	}

	/** Looks for a roof of rock when winter comes, and lies down below it. */
	private final class Sleep extends Goal {
		private @Nullable BlockPos den;
		private int wait;

		Sleep() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			if (isAsleep()) {
				return true;
			}
			if (!isWinter() || !isWild() || getTarget() != null || calm > 0 || --wait > 0) {
				return false;
			}
			wait = 40;
			den = null;
			for (BlockPos p : BlockPos.withinBoxByManhattanDistance(blockPosition(), 12, 3, 12)) {
				if (WildAnimal.isThere(level(), p) && isDen(level(), p)) {
					den = p.immutable();
					break;
				}
			}
			return den != null;
		}

		@Override
		public void start() {
			if (!isAsleep() && den != null) {
				getNavigation().moveTo(den.getX() + 0.5, den.getY(), den.getZ() + 0.5, 0.65);
			}
		}

		@Override
		public boolean canContinueToUse() {
			return isAsleep() || isWinter() && getTarget() == null && hurtTime == 0 && !getNavigation().isDone();
		}

		@Override
		public void stop() {
			if (!isAsleep() && calm <= 0 && getTarget() == null && den != null && den.closerToCenterThan(position(), 2)) {
				sleep();
			}
		}
	}

	/** Dry ground with room for a bear and something solid above. */
	static boolean isDen(Level level, BlockPos p) {
		return isCovered(level, p) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)
			&& net.minecraft.core.Direction.Plane.HORIZONTAL.stream().allMatch(d -> isCovered(level, p.relative(d)))
			&& BlockPos.betweenClosedStream(p.offset(-1, 0, -1), p.offset(1, 1, 1)).allMatch(q -> level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getFluidState(q).isEmpty())
			&& !level.canSeeSky(p);
	}

	/** Goes to fish or to berries, and eats. In fall it can hardly stop. */
	private final class Feed extends Goal {
		private @Nullable BlockPos at;
		private int time;
		private boolean berries;

		Feed() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (full > 0 || isBaby() || act() != 0 || getTarget() != null || random.nextInt(20) != 0) {
				return false;
			}
			for (int i = 0; i < 120; i++) {
				BlockPos p = blockPosition().offset(random.nextInt(29) - 14, random.nextInt(9) - 5, random.nextInt(29) - 14);
				if (!WildAnimal.isThere(level(), p)) {
					continue;
				}
				BlockState state = level().getBlockState(p);
				if (state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) > 1) {
					at = p;
					berries = true;
					return true;
				}
				// The bank: water it can stand in, next to land.
				if (level().getFluidState(p).is(FluidTags.WATER) && level().getBlockState(p.above()).isAir() && level().getBlockState(p.below()).isFaceSturdy(level(), p.below(), net.minecraft.core.Direction.UP)) {
					at = p;
					berries = false;
					return true;
				}
			}
			full = 100;
			return false;
		}

		@Override
		public void start() {
			time = 0;
			getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.7);
		}

		@Override
		public boolean canContinueToUse() {
			return at != null && getTarget() == null && hurtTime == 0 && time < 700;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (at == null) {
				return; // done, and about to stop
			}
			ServerLevel level = getServerLevel(Bear.this);
			time++;
			if (act() == 0) {
				double far = Vec3.atBottomCenterOf(at).distanceToSqr(position());
				if (far < 2.4 * 2.4) {
					getNavigation().stop();
					act(berries ? EAT : FISH, berries ? 60 : 80 + random.nextInt(80));
				} else if (getNavigation().isDone()) {
					at = null; // no way there
					full = 300;
				}
				return;
			}
			getLookControl().setLookAt(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			if (act() == FISH && actLeft() == 12) {
				swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
				playSound(SoundEvents.PLAYER_SPLASH, 0.5f, 1.2f);
				level.sendParticles(ParticleTypes.SPLASH, at.getX() + 0.5, at.getY() + 0.9, at.getZ() + 0.5, 30, 0.4, 0.1, 0.4, 0.1);
				AbstractFish fish = level.getNearestEntity(AbstractFish.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight(), Bear.this, getX(), getY(), getZ(), around(6, 3));
				if (fish != null) {
					fish.discard(); // straight into its mouth
				}
				berries = fish == null && random.nextBoolean(); // nothing caught
			} else if (act() == FISH && actLeft() == 1 && !berries) {
				act(EAT, 60);
				net.livingseasons.deeds.Deeds.near(level, blockPosition(), 24, "wild/fishing");
			} else if (act() == EAT) {
				boolean bush = level.getBlockState(at).is(Blocks.SWEET_BERRY_BUSH);
				if (actLeft() % 9 == 0) {
					crumbs(level, new ItemStack(bush ? Items.SWEET_BERRIES : Items.SALMON));
					playEatingSound();
				}
				if (actLeft() <= 1) {
					if (bush && level.getGameRules().get(GameRules.MOB_GRIEFING)) {
						level.setBlock(at, level.getBlockState(at).setValue(SweetBerryBushBlock.AGE, 1), 2);
					}
					heal(4);
					done();
				}
			} else if (actLeft() <= 1) {
				done();
			}
		}

		private void done() {
			full = SeasonClock.isActive() && SeasonClock.season() == Season.FALL ? 300 : 2400;
			at = null;
		}

		@Override
		public void stop() {
			getNavigation().stop();
			if (act() == FISH || act() == EAT) {
				stopAct();
			}
		}
	}
}
