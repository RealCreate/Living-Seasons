package net.livingseasons.dragon;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/** The ways of the dragons in the wild, as long as they belong to nobody. */
final class DrakeGoals {
	private DrakeGoals() {
	}

	/** Height over the ground or the water at a place, if that place is loaded. */
	private static double ground(Drake drake, double x, double z) {
		return drake.level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
	}

	/** It lies there and waits for what its master will do. */
	static final class Beaten extends Goal {
		private final Drake drake;

		Beaten(Drake drake) {
			this.drake = drake;
			setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			return drake.isFree() && drake.isDown();
		}

		@Override
		public void start() {
			drake.getNavigation().stop();
		}
	}

	/** Shy ones keep away from people who run, ride or come too close. Sneaking, or with its food in your hand, you can walk up to it. */
	static final class Flee extends Goal {
		private final Drake drake;
		private @Nullable Player from;
		private Vec3 to = Vec3.ZERO;
		private int left;

		Flee(Drake drake) {
			this.drake = drake;
			setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
		}

		private boolean scares(Player player) {
			if (player.isSpectator() || player.isCreative() || drake.knows(player)) {
				return false;
			}
			double far = drake.distanceTo(player) - drake.getBbWidth() / 2;
			if (player.isSprinting() || player.isPassenger()) {
				return far < 16;
			}
			return far < 8 && !player.isShiftKeyDown() && !drake.isFood(player.getMainHandItem()) && !drake.isFood(player.getOffhandItem());
		}

		@Override
		public boolean canUse() {
			if (!drake.isFree() || drake.isVehicle() || drake.isLeashed()) {
				return false;
			}
			boolean hurt = drake.scared > 0 && (drake.species().temper == Species.Temper.SHY || !drake.isGrown());
			if (!hurt && drake.species().temper != Species.Temper.SHY) {
				return false;
			}
			from = drake.level().getNearestPlayer(drake, hurt ? 32 : 18);
			return from != null && (hurt && !from.isCreative() || scares(from));
		}

		@Override
		public boolean canContinueToUse() {
			return drake.isFree() && left > 0;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			left = drake.species().flies() ? 140 : 100;
			pick();
		}

		private void pick() {
			if (from == null) {
				return;
			}
			if (drake.species().flies() && drake.isYoung()) {
				Vec3 away = drake.position().subtract(from.position()).multiply(1, 0, 1).normalize().yRot((drake.getRandom().nextFloat() - 0.5f) * 0.8f);
				to = drake.position().add(away.scale(44));
				to = new Vec3(to.x, Math.max(ground(drake, to.x, to.z), drake.getY()) + 12, to.z);
			} else {
				Vec3 found = DefaultRandomPos.getPosAway(drake, 20, 7, from.position());
				to = found == null ? drake.position() : found;
				drake.getNavigation().moveTo(to.x, to.y, to.z, 1.7);
			}
		}

		@Override
		public void tick() {
			left--;
			if (drake.species().flies() && drake.isYoung()) {
				if (left > 30) {
					drake.steer(to, 0.9);
				}
			} else if (drake.getNavigation().isDone()) {
				pick();
			}
		}
	}

	/** Now and then a free one takes off and sails round over its land. */
	static final class Soar extends Goal {
		private final Drake drake;
		private Vec3 middle = Vec3.ZERO;
		private double angle, high, wide;
		private int left, side = 1;

		Soar(Drake drake) {
			this.drake = drake;
			setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return drake.isFree() && drake.isYoung() && !drake.isCalm() && !drake.isLeashed() && drake.getTarget() == null && (drake.isFlying() || drake.getRandom().nextInt(reducedTickDelay(900)) == 0);
		}

		@Override
		public boolean canContinueToUse() {
			return drake.isFree() && left > 0 && drake.getTarget() == null;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			left = 700 + drake.getRandom().nextInt(900);
			side = drake.getRandom().nextBoolean() ? 1 : -1;
			wide = 22 + drake.getRandom().nextInt(16);
			high = 16 + drake.getRandom().nextInt(16);
			angle = drake.getRandom().nextDouble() * Math.PI * 2;
			middle = drake.position().subtract(Math.cos(angle) * wide, 0, Math.sin(angle) * wide);
		}

		@Override
		public void tick() {
			left--;
			angle += side * drake.topSpeed() * 0.6 / wide;
			if (left % 200 == 0) {
				high = 12 + drake.getRandom().nextInt(20);
			}
			double x = middle.x + Math.cos(angle) * wide, z = middle.z + Math.sin(angle) * wide;
			drake.steer(new Vec3(x, ground(drake, x, z) + high, z), 0.65);
		}
	}

	/** Comes to someone who stands still with its favorite food, but not too near. */
	static final class Curious extends Goal {
		private final Drake drake;
		private @Nullable Player who;

		Curious(Drake drake) {
			this.drake = drake;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		private boolean holds(Player player) {
			return !player.isSprinting() && (drake.isFood(player.getMainHandItem()) || drake.isFood(player.getOffhandItem()));
		}

		@Override
		public boolean canUse() {
			if (!drake.isFree() || drake.isFlying() || drake.getTarget() != null || drake.species().temper == Species.Temper.PROUD && drake.isGrown()) {
				return false;
			}
			who = drake.level().getNearestPlayer(drake, 20);
			return who != null && holds(who);
		}

		@Override
		public boolean canContinueToUse() {
			return drake.isFree() && who != null && who.isAlive() && holds(who) && drake.distanceToSqr(who) < 26 * 26;
		}

		@Override
		public void tick() {
			drake.getLookControl().setLookAt(who, 15, drake.getMaxHeadXRot());
			if (drake.distanceTo(who) > 2 + drake.getBbWidth() * 1.2) {
				drake.getNavigation().moveTo(who, 0.75);
			} else {
				drake.getNavigation().stop();
			}
		}

		@Override
		public void stop() {
			drake.getNavigation().stop();
		}
	}

	/** A proud one drives people off its land. */
	static final class Proud extends NearestAttackableTargetGoal<Player> {
		private final Drake drake;

		Proud(Drake drake) {
			super(drake, Player.class, 10, true, false, (target, level) -> drake.distanceToSqr(target) < 15 * 15);
			this.drake = drake;
		}

		@Override
		public boolean canUse() {
			return drake.species().temper == Species.Temper.PROUD && drake.isFree() && drake.isGrown() && !drake.isDown() && drake.resting() != Dragon.ASLEEP && super.canUse();
		}
	}
}
