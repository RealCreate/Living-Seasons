package net.livingseasons.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/** What a dragon does when nobody rides it. All of these fly with {@link Dragon#steer}. */
final class DragonGoals {
	private DragonGoals() {
	}

	/** Flies after an owner who is far off or high up, and comes down beside them. */
	static final class FlyToOwner extends Goal {
		private final Dragon dragon;
		private @Nullable LivingEntity owner;
		private int stuck;
		private Vec3 last = Vec3.ZERO;

		FlyToOwner(Dragon dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		private boolean ready() {
			owner = dragon.getOwner();
			return owner != null && owner.isAlive() && dragon.isYoung() && !dragon.isWild() && !dragon.isVehicle() && !dragon.unableToMoveToOwner() && !dragon.isLeashed();
		}

		private double across() {
			return Math.hypot(owner.getX() - dragon.getX(), owner.getZ() - dragon.getZ());
		}

		@Override
		public boolean canUse() {
			return ready() && (across() > 18 || Math.abs(owner.getY() - dragon.getY()) > 7 || dragon.isFlying() && across() > 6);
		}

		@Override
		public boolean canContinueToUse() {
			return ready() && (dragon.isFlying() || across() > 10);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			stuck = 0;
			last = dragon.position();
		}

		@Override
		public void tick() {
			boolean inTheAir = !owner.onGround() && owner.level().noCollision(owner.getBoundingBox().expandTowards(0, -4, 0));
			double far = across();
			if (far > 90) {
				dragon.tryToTeleportToOwner();
				return;
			}
			double high = inTheAir ? 2 : far > 7 ? 5 : 0;
			Vec3 to = owner.position();
			if (far < 7 && !inTheAir) {
				// Beside the owner, not on their head.
				Vec3 away = dragon.position().subtract(to).multiply(1, 0, 1);
				away = away.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : away.normalize();
				to = to.add(away.scale(2 + 1.5 * dragon.size()));
			}
			dragon.steer(to.add(0, high, 0), far > 24 ? 1.25 : 0.8);
			if (dragon.tickCount % 40 == 0) {
				stuck = dragon.position().distanceToSqr(last) < 2 && far > 7 ? stuck + 1 : 0;
				last = dragon.position();
				if (stuck >= 3) {
					dragon.tryToTeleportToOwner();
					stuck = 0;
				}
			}
		}
	}

	/** Dives at its target and bites, climbs away and comes back, and breathes in between. */
	static final class Fight extends Goal {
		private final Dragon dragon;
		private int away;
		private int side = 1;

		Fight(Dragon dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = dragon.getTarget();
			return target != null && target.isAlive() && dragon.canAttack(target) && !dragon.isVehicle() && !dragon.isOrderedToSit() && inBounds(target);
		}

		/** A wild one does not leave its home, and a tame one does not leave its owner. */
		private boolean inBounds(LivingEntity target) {
			BlockPos home = dragon.home();
			if (home != null) {
				return target.blockPosition().distToCenterSqr(home.getX(), home.getY(), home.getZ()) < Mth.square(dragon.homeRadius() * 2.0 + 16);
			}
			LivingEntity owner = dragon.getOwner();
			return owner == null || owner.distanceToSqr(target) < 48 * 48;
		}

		@Override
		public void stop() {
			dragon.setTarget(null);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity target = dragon.getTarget();
			if (target == null) {
				return;
			}
			dragon.getLookControl().setLookAt(target, 30, 40);
			Vec3 to = target.position().subtract(dragon.position());
			double far = to.length();
			if (away > 0) {
				away--;
				Vec3 out = to.multiply(-1, 0, -1).normalize().yRot(side * 0.9f);
				dragon.steer(target.position().add(out.scale(8 + 5 * dragon.size())).add(0, 5 + 3 * dragon.size(), 0), 0.9);
				if (away == 12 && dragon.hasLineOfSight(target)) {
					dragon.breathe();
				}
				return;
			}
			dragon.steer(target.position().add(0, target.getBbHeight() * 0.3, 0), 1);
			if (far < 1.6 + dragon.getBbWidth() * 0.9 + target.getBbWidth() / 2) {
				dragon.doHurtTarget((ServerLevel) dragon.level(), target);
				away = 50 + dragon.getRandom().nextInt(30);
				side = dragon.getRandom().nextBoolean() ? 1 : -1;
			}
		}
	}

	/** A wild dragon's day: round and round over its home. */
	static final class CircleHome extends Goal {
		private final Dragon dragon;
		private double angle;
		private double high;
		private double wide;
		private int until;

		CircleHome(Dragon dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			// The elder dragon is wild without such a home.
			return dragon.isWild() && dragon.home() != null && !dragon.isVehicle() && (dragon.isFlying() || dragon.getRandom().nextInt(reducedTickDelay(dragon.isFierce() ? 200 : 2400)) == 0 || tooFar());
		}

		private boolean tooFar() {
			BlockPos home = dragon.home();
			return home != null && !home.closerToCenterThan(dragon.position(), dragon.homeRadius() + 8);
		}

		@Override
		public boolean canContinueToUse() {
			return dragon.isWild() && dragon.home() != null && (dragon.tickCount < until || tooFar());
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			BlockPos home = dragon.home();
			angle = Math.atan2(dragon.getZ() - home.getZ(), dragon.getX() - home.getX());
			until = dragon.tickCount + 600 + dragon.getRandom().nextInt(1200);
			change();
		}

		private void change() {
			wide = dragon.homeRadius() * (0.5 + 0.5 * dragon.getRandom().nextDouble());
			high = 10 + dragon.getRandom().nextInt(12);
		}

		@Override
		public void tick() {
			BlockPos home = dragon.home();
			if (dragon.getRandom().nextInt(200) == 0) {
				change();
			}
			angle += dragon.topSpeed() * 0.7 / Math.max(8, wide);
			double x = home.getX() + 0.5 + Math.cos(angle) * wide;
			double z = home.getZ() + 0.5 + Math.sin(angle) * wide;
			int ground = dragon.level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
			// steer slows down close to its goal, so the goal runs ahead.
			dragon.steer(new Vec3(x, Math.max(home.getY(), ground) + high, z), 0.75);
		}
	}

	/** Wild ones go for players who come close to their home. */
	static final class GuardHome extends NearestAttackableTargetGoal<Player> {
		private final Dragon dragon;

		GuardHome(Dragon dragon) {
			super(dragon, Player.class, true, (target, level) -> dragon.home() != null
				&& dragon.home().closerToCenterThan(target.position(), dragon.homeRadius()));
			this.dragon = dragon;
		}

		@Override
		public boolean canUse() {
			return dragon.isFierce() && super.canUse();
		}
	}
}
