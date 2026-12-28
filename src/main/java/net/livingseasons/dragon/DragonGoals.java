package net.livingseasons.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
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
			return ready() && (across() > dragon.followsFrom() + 7 || Math.abs(owner.getY() - dragon.getY()) > 7 || dragon.isFlying() && across() > dragon.followsTo());
		}

		@Override
		public boolean canContinueToUse() {
			return ready() && (dragon.isFlying() || across() > dragon.followsFrom());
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
			double beside = dragon.followsTo();
			double high = inTheAir ? 2 : far > beside + 4 ? 5 : 0;
			Vec3 to = owner.position();
			// Beside the owner, not on their head.
			Vec3 away = dragon.position().subtract(to).multiply(1, 0, 1);
			to = to.add((away.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : away.normalize()).scale(beside));
			dragon.steer(to.add(0, high, 0), far > 24 ? 1.25 : 0.8);
			if (dragon.tickCount % 40 == 0) {
				stuck = dragon.position().distanceToSqr(last) < 2 && far > beside + 4 ? stuck + 1 : 0;
				last = dragon.position();
				if (stuck >= 3) {
					dragon.tryToTeleportToOwner();
					stuck = 0;
				}
			}
		}
	}

	/** Stays where it is as long as it was told to. If something attacks its owner it gets up, and lies down again afterwards. */
	static final class Rest extends Goal {
		private final Dragon dragon;

		Rest(Dragon dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			return dragon.isTame() && dragon.isOrderedToSit() && !busy() && !dragon.isInWater() && dragon.onGround() && !dragon.isFlying() && !BackToPost.far(dragon);
		}

		@Override
		public boolean canContinueToUse() {
			return dragon.isOrderedToSit() && !busy();
		}

		private boolean busy() {
			return dragon.getTarget() != null && dragon.getTarget().isAlive() && !dragon.isPassenger();
		}

		@Override
		public void start() {
			dragon.getNavigation().stop();
			dragon.setInSittingPose(true);
		}

		@Override
		public void stop() {
			dragon.setInSittingPose(false);
		}
	}

	/** After a fight it goes back to the place where it was told to stay. */
	static final class BackToPost extends Goal {
		private final Dragon dragon;
		private int left;

		BackToPost(Dragon dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
		}

		static boolean far(Dragon dragon) {
			BlockPos post = dragon.post();
			return post != null && Vec3.atBottomCenterOf(post).distanceToSqr(dragon.position()) > Mth.square(2 + dragon.size());
		}

		@Override
		public boolean canUse() {
			return dragon.isTame() && dragon.getTarget() == null && !dragon.isPassenger() && !dragon.isVehicle() && !dragon.isLeashed() && far(dragon);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			left = 400;
		}

		@Override
		public void tick() {
			BlockPos post = dragon.post();
			if (post == null) {
				return;
			}
			Vec3 to = Vec3.atBottomCenterOf(post);
			if (--left <= 0 || to.distanceToSqr(dragon.position()) > 100 * 100) {
				dragon.settleHere();
				return;
			}
			double across = Math.hypot(to.x - dragon.getX(), to.z - dragon.getZ());
			if (dragon.isYoung()) {
				dragon.steer(to.add(0, across > 4 + 2 * dragon.size() ? 4 : 0, 0), 0.7);
			} else {
				dragon.getNavigation().moveTo(to.x, to.y, to.z, 1);
			}
		}

		@Override
		public void stop() {
			dragon.getNavigation().stop();
		}
	}

	/** Goes for whoever hurt its owner, also when it was told to stay. */
	static final class Defend extends TargetGoal {
		private final Dragon dragon;
		private @Nullable LivingEntity foe;
		private int seen;

		Defend(Dragon dragon) {
			super(dragon, false);
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			LivingEntity owner = dragon.isTame() && !dragon.isPassenger() ? dragon.getOwner() : null;
			if (owner == null || owner.getLastHurtByMobTimestamp() == seen || dragon.isOrderedToSit() && dragon.distanceToSqr(owner) > 40 * 40) {
				return false;
			}
			foe = owner.getLastHurtByMob();
			return canAttack(foe, TargetingConditions.DEFAULT) && dragon.wantsToAttack(foe, owner);
		}

		@Override
		public void start() {
			dragon.setTarget(foe);
			dragon.avenge(foe);
			LivingEntity owner = dragon.getOwner();
			if (owner != null) {
				seen = owner.getLastHurtByMobTimestamp();
			}
			super.start();
		}
	}

	/** Walks after its owner, and leaves them some room. */
	static final class Follow extends Goal {
		private final Dragon dragon;
		private @Nullable LivingEntity owner;
		private int next;

		Follow(Dragon dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			owner = dragon.getOwner();
			return owner != null && !dragon.isWild() && !dragon.unableToMoveToOwner() && dragon.distanceToSqr(owner) > Mth.square(dragon.followsFrom());
		}

		@Override
		public boolean canContinueToUse() {
			return owner != null && owner.isAlive() && !dragon.getNavigation().isDone() && !dragon.unableToMoveToOwner() && dragon.distanceToSqr(owner) > Mth.square(dragon.followsTo());
		}

		@Override
		public void start() {
			next = 0;
		}

		@Override
		public void stop() {
			owner = null;
			dragon.getNavigation().stop();
		}

		@Override
		public void tick() {
			dragon.getLookControl().setLookAt(owner, 10, dragon.getMaxHeadXRot());
			if (--next <= 0) {
				next = adjustedTickDelay(10);
				if (dragon.shouldTryTeleportToOwner()) {
					dragon.tryToTeleportToOwner();
				} else {
					dragon.getNavigation().moveTo(owner, 1.15);
				}
			}
		}
	}

	/** Wanders about, but not while its owner is busy in one place: then it settles down. */
	static final class Stroll extends WaterAvoidingRandomStrollGoal {
		private final Dragon dragon;

		Stroll(Dragon dragon) {
			super(dragon, 0.68);
			this.dragon = dragon;
		}

		@Override
		public boolean canUse() {
			return !dragon.isCalm() && super.canUse();
		}

		@Override
		protected @Nullable Vec3 getPosition() {
			Vec3 to = super.getPosition();
			LivingEntity owner = dragon.getOwner();
			// Not onto its owner's toes.
			return to != null && owner != null && !dragon.isYoung() && owner.position().distanceTo(to) < dragon.followsTo() ? null : to;
		}
	}

	/** On its feet it turns in a bow, too. The game's own way would spin it round in a tick or two. */
	static final class Walk extends MoveControl {
		private final Dragon dragon;

		Walk(Dragon dragon) {
			super(dragon);
			this.dragon = dragon;
		}

		@Override
		public void tick() {
			float before = dragon.getYRot();
			boolean goes = operation == Operation.MOVE_TO;
			super.tick();
			if (goes) {
				float want = dragon.getYRot();
				dragon.setYRot(before);
				dragon.turnFeet(want);
				// It slows down for a sharp turn, or it would never get round.
				float off = Mth.wrapDegrees(want - dragon.getYRot()) * Mth.DEG_TO_RAD;
				dragon.setSpeed(dragon.getSpeed() * Math.max(0.12f, Mth.cos(off)));
			}
		}
	}

	/** The body follows the head as slowly as it follows the feet. */
	static final class Body extends BodyRotationControl {
		private final Dragon dragon;
		private float spin;

		Body(Dragon dragon) {
			super(dragon);
			this.dragon = dragon;
		}

		@Override
		public void clientTick() {
			float before = dragon.yBodyRot;
			if (dragon.resting() != Dragon.UP && dragon.tickCount > 5) {
				// It lies there and only its head turns.
				spin = 0;
				return;
			}
			super.clientTick();
			float left = Mth.wrapDegrees(dragon.yBodyRot - before);
			if (dragon.tickCount < 5) {
				return;
			}
			spin = Dragon.ease(spin, left, dragon.agility() * 1.3f);
			dragon.yBodyRot = before + (Math.abs(left) <= Math.abs(spin) || Math.abs(left) < 0.4f ? left : spin);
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
			return target != null && target.isAlive() && dragon.canAttack(target) && !dragon.isVehicle() && !dragon.isPassenger() && inBounds(target);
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
