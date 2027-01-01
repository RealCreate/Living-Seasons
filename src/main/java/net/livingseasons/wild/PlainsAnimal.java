package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/** What the beasts of the warm plains have in common: they keep together, run from danger or at it, and go to places to do things there. */
public abstract class PlainsAnimal extends WildAnimal {
	/** What it runs from, and for how long still. */
	private @Nullable Vec3 danger;
	private int afraid, angry;
	/** Ticks until there may be something in the ground again. */
	private int nothing = 600;
	/** What it turns to while it does something. */
	protected @Nullable Vec3 face;
	/** Does not wait long before it goes somewhere. Tests set this. */
	boolean eager;

	protected PlainsAnimal(EntityType<? extends PlainsAnimal> type, Level level) {
		super(type, level);
	}

	protected static AttributeSupplier.Builder beast(double health, double damage, double knockback, double resistance) {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.ATTACK_KNOCKBACK, knockback)
			.add(Attributes.FOLLOW_RANGE, 24).add(Attributes.KNOCKBACK_RESISTANCE, resistance).add(Attributes.STEP_HEIGHT, 1.1);
	}

	/** How fast it walks and runs, as a part of its speed. */
	protected abstract double walking();

	protected abstract double galloping();

	/** Whether it turns on those who hurt it. */
	protected boolean isBrave() {
		return !isBaby();
	}

	/** Whether it can go somewhere while it does this. */
	protected boolean movesWhile(int act) {
		return false;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new Flee());
		goalSelector.addGoal(2, new Charge());
		goalSelector.addGoal(3, new BreedGoal(this, walking()));
		goalSelector.addGoal(4, new TemptGoal(this, walking() * 1.15, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, walking() * 1.4));
		goalSelector.addGoal(7, new Together());
		goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, walking()) {
			@Override
			public boolean canUse() {
				return act() == 0 && super.canUse();
			}
		});
		goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 12));
		goalSelector.addGoal(10, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return isBrave() && super.canUse();
			}
		}.setAlertOthers());
	}

	/** It and all of its kind around run from there. */
	protected void alarm(ServerLevel level, Vec3 from, double far) {
		for (PlainsAnimal a : level.getEntitiesOfClass(PlainsAnimal.class, around(far, 6), a -> a.getType() == getType())) {
			a.run(from, 70 + random.nextInt(50));
		}
	}

	protected void run(Vec3 from, int ticks) {
		danger = from;
		afraid = ticks;
		stopAct();
	}

	protected boolean isAfraid() {
		return afraid > 0;
	}

	/** How long it has been after its foe. */
	protected int angry() {
		return angry;
	}

	/** After this many ticks, or this many blocks away from it, a foe is let go. */
	protected int patience() {
		return 200;
	}

	protected void calmDown(int ticks) {
		setTarget(null);
		setLastHurtByMob(null);
		angry = 0;
		calm = ticks;
	}

	/** Turns up something from the ground, one time in so many, and then nothing more for ten minutes. */
	protected void finds(ServerLevel level, int seldom, net.minecraft.world.item.Item what, String deed) {
		if (nothing <= 0 && random.nextInt(seldom) == 0 && level.getNearestPlayer(this, 24) != null) {
			nothing = 12000;
			Vec3 at = before(0.6, 0.2);
			net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, new net.minecraft.world.item.ItemStack(what));
			item.setDefaultPickUpDelay();
			level.addFreshEntity(item);
			net.livingseasons.deeds.Deeds.near(level, blockPosition(), 24, deed);
		}
	}

	void luck() {
		nothing = 0;
	}

	@Override
	protected void live(ServerLevel level) {
		if (nothing > 0) {
			nothing--;
		}
		if (afraid > 0) {
			afraid--;
		}
		LivingEntity foe = getTarget();
		if (foe == null) {
			angry = 0;
		} else if (++angry > patience() || distanceToSqr(foe) > 20 * 20 || foe instanceof Player && !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(foe)) {
			calmDown(120);
		}
		if (act() != 0) {
			if (!movesWhile(act()) && (!getNavigation().isDone() || foe != null)) {
				stopAct();
			} else if (face != null) {
				turnTo(face, 0.16f);
			}
		}
	}

	protected void turnTo(Vec3 at, float pace) {
		float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90;
		setYRot(Mth.rotLerp(pace, getYRot(), yaw));
		yBodyRot = Mth.rotLerp(pace, yBodyRot, yaw);
		yHeadRot = Mth.rotLerp(pace, yHeadRot, yaw);
	}

	@Override
	protected void actEnded(int act) {
		face = null;
	}

	/** Has nothing to do at all. */
	protected boolean isFree() {
		return act() == 0 && calm <= 0 && afraid <= 0 && getTarget() == null && getNavigation().isDone() && hurtTime == 0 && (onGround() || isInWater()) && !isLeashed();
	}

	/** A player who came closer than this, or half as close on tiptoe, and brings nothing to eat. */
	protected @Nullable Player intruder(ServerLevel level, double far) {
		Player near = level.getNearestPlayer(getX(), getY(), getZ(), far, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		return near == null || near.isDiscrete() && distanceToSqr(near) > far * far / 4 || isFood(near.getMainHandItem()) || isFood(near.getOffhandItem()) || !hasLineOfSight(near) ? null : near;
	}

	protected <T extends PlainsAnimal> List<T> others(Class<T> kind, double far) {
		return level().getEntitiesOfClass(kind, around(far, 5), a -> a != this && a.isAlive());
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		stopAct();
		if (!isBrave()) {
			alarm(level, by == null ? position() : by.position(), 14);
		}
	}

	/** In front of its chest, as far as this many times its width. */
	protected Vec3 before(double far, double up) {
		return position().add(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() * far)).add(0, up, 0);
	}

	/** Water with open ground before it. The first is where it stands, this far from the middle of the water, and the second is the water. */
	protected Vec3 @Nullable [] bank(ServerLevel level, double back) {
		for (int i = 0; i < 40; i++) {
			int x = getBlockX() + random.nextInt(49) - 24, z = getBlockZ() + random.nextInt(49) - 24;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			BlockPos water = new BlockPos(x, top(level, x, z) - 1, z);
			if (!level.getFluidState(water).is(FluidTags.WATER) || Math.abs(water.getY() - getY()) > 8) {
				continue;
			}
			for (Direction d : Direction.Plane.HORIZONTAL) {
				Vec3 at = Vec3.atBottomCenterOf(water).add(d.getStepX() * back, 1, d.getStepZ() * back);
				BlockPos first = water.relative(d), p = BlockPos.containing(at);
				if (isGround(level, first) && isGround(level, p.below()) && isGround(level, p.relative(d).below())) {
					return new Vec3[]{at, Vec3.atCenterOf(water)};
				}
			}
		}
		return null;
	}

	private static boolean isGround(ServerLevel level, BlockPos p) {
		return WildAnimal.isThere(level, p) && level.getBlockState(p).isFaceSturdy(level, p, Direction.UP) && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
	}

	/** Runs away from danger, and looks for a new way at every stop. */
	private final class Flee extends Goal {
		Flee() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return afraid > 0 && danger != null && getTarget() == null;
		}

		@Override
		public void tick() {
			if (getNavigation().isDone() && danger != null) {
				Vec3 away = position().subtract(danger).multiply(1, 0, 1);
				away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
				for (int i = 0; i < 6; i++) {
					Vec3 to = position().add(away.yRot((random.nextFloat() - 0.5f) * (0.5f + i * 0.5f)).scale(14 + random.nextInt(6)));
					int x = Mth.floor(to.x), z = Mth.floor(to.z);
					if (WildAnimal.isThere(level(), new BlockPos(x, 0, z))) {
						int y = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
						if (Math.abs(y - getY()) < 8 && level().getFluidState(new BlockPos(x, y - 1, z)).isEmpty() && getNavigation().moveTo(x + 0.5, y, z + 0.5, galloping())) {
							return;
						}
					}
				}
			}
		}

		@Override
		public void stop() {
			getNavigation().stop();
			calm = 40;
		}
	}

	/** Runs at its foe. */
	private final class Charge extends MeleeAttackGoal {
		Charge() {
			super(PlainsAnimal.this, galloping(), true);
		}

		@Override
		protected void checkAndPerformAttack(LivingEntity target) {
			if (canPerformAttack(target)) {
				resetAttackCooldown();
				swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
				doHurtTarget(getServerLevel(PlainsAnimal.this), target);
			}
		}
	}

	/** Follows the one that leads the herd when it gets too far away. */
	private final class Together extends Goal {
		private @Nullable PlainsAnimal leader;

		Together() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (act() != 0 || isLeashed() || random.nextInt(reducedTickDelay(80)) != 0) {
				return false;
			}
			leader = null;
			for (PlainsAnimal a : others(PlainsAnimal.class, 36)) {
				if (a.getType() == getType() && !a.isBaby() && (leader == null || a.getId() < leader.getId())) {
					leader = a;
				}
			}
			return leader != null && leader.getId() < getId() && distanceToSqr(leader) > 11 * 11;
		}

		@Override
		public void start() {
			getNavigation().moveTo(leader, walking() * 1.25);
		}

		@Override
		public boolean canContinueToUse() {
			return !getNavigation().isDone() && leader != null && distanceToSqr(leader) > 6 * 6;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}
	}

	/** Goes to a place and does something there. */
	protected abstract class Visit extends Goal {
		private final int seldom;
		private Vec3 @Nullable [] place;
		private int time;

		protected Visit(int seldom) {
			this.seldom = seldom;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		/** Where to stand, and what to look at. */
		protected abstract Vec3 @Nullable [] find(ServerLevel level);

		protected abstract void there();

		@Override
		public boolean canUse() {
			if (isBaby() || !isFree() || random.nextInt(reducedTickDelay(eager ? 20 : seldom)) != 0) {
				return false;
			}
			place = find(getServerLevel(PlainsAnimal.this));
			return place != null;
		}

		@Override
		public void start() {
			time = 0;
			getNavigation().moveTo(place[0].x, place[0].y, place[0].z, 0, walking());
		}

		@Override
		public boolean canContinueToUse() {
			return place != null && ++time < 400 && getTarget() == null && !isAfraid() && !getNavigation().isDone();
		}

		@Override
		public void stop() {
			if (place != null && getTarget() == null && !isAfraid() && position().subtract(place[0]).horizontalDistance() < 1.6 && Math.abs(getY() - place[0].y) < 2) {
				getNavigation().stop();
				there();
				face = place[1];
			}
		}
	}
}
