package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Flies in smooth curves from one place to the next: up over whatever is in the way, and down again to land. Leaves let it through. */
public abstract class WildBird extends WildAnimal {
	private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(WildBird.class, EntityDataSerializers.BOOLEAN);

	/** Where it flies to, how high on the way, and how fast in blocks a tick. */
	private @Nullable Vec3 goal;
	private double cruise, pace;
	/** Whether it lands there, or stays in the air. */
	private boolean lands;
	private Vec3 way = Vec3.ZERO;
	private int stuck;
	/** It leaves this land for good, that way. */
	protected @Nullable Vec3 off;

	protected WildBird(EntityType<? extends WildBird> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(FLYING, false);
	}

	@Override
	public boolean isFlying() {
		return entityData.get(FLYING);
	}

	protected void setFlying(boolean flying) {
		if (flying != isFlying()) {
			entityData.set(FLYING, flying);
			setNoGravity(flying);
			noPhysics = false;
			if (flying) {
				stopAct();
				getNavigation().stop();
				way = getDeltaMovement().add(0, 0.12, 0);
			} else {
				setDeltaMovement(getDeltaMovement().scale(0.2));
			}
		}
	}

	/** Sets off for a place. */
	public void flyTo(Vec3 to, double blocksPerTick, boolean land) {
		double dx = to.x - getX(), dz = to.z - getZ(), far = Math.hypot(dx, dz);
		double high = Math.max(getY(), to.y) + Math.min(2, far * 0.12);
		int steps = (int) Math.min(12, far / 4);
		for (int i = 1; i < steps; i++) {
			int x = Mth.floor(getX() + dx * i / steps), z = Mth.floor(getZ() + dz * i / steps);
			if (WildAnimal.isThere(level(), new BlockPos(x, 0, z))) {
				high = Math.max(high, top(level(), x, z) + 1.5);
			}
		}
		goal = to;
		cruise = high;
		pace = blocksPerTick;
		lands = land;
		stuck = 0;
		setFlying(true);
	}

	/** Goes that way right now, for one that finds its own way. */
	protected void steer(Vec3 motion) {
		way = motion;
		noPhysics = onlyLeaves(level(), getBoundingBox().expandTowards(motion).inflate(0.05));
		setDeltaMovement(motion);
		if (motion.horizontalDistanceSqr() > 0.0004) {
			setYRot(Mth.rotLerp(0.3f, getYRot(), (float) (Mth.atan2(motion.z, motion.x) * Mth.RAD_TO_DEG) - 90));
		}
		yBodyRot = yHeadRot = getYRot();
	}

	/** The straight way, for places below a roof. */
	protected void flyStraight(Vec3 to, double blocksPerTick) {
		flyTo(to, blocksPerTick, true);
		cruise = Math.max(getY(), to.y + 0.6);
	}

	protected boolean hasGoal() {
		return goal != null;
	}

	/** It has come to where it wanted to be. */
	protected void arrived(ServerLevel level) {
	}

	/** No way there. */
	protected void lost(ServerLevel level) {
	}

	/** Leaves for another land and is not seen again. */
	protected void departs(ServerLevel level, Vec3 direction) {
		off = direction;
		flyTo(position().add(direction.scale(30)).add(0, 22, 0), cruisingPace(), false);
	}

	protected abstract double cruisingPace();

	@Override
	protected void live(ServerLevel level) {
		if (off != null) {
			if (goal == null) {
				flyTo(position().add(off.scale(40)).add(0, 4, 0), cruisingPace(), false);
			}
			if (level.getNearestPlayer(getX(), getY(), getZ(), 72, false) == null || !level.isPositionEntityTicking(blockPosition().offset((int) (off.x * 16), 0, (int) (off.z * 16)))) {
				discard();
				return;
			}
		}
		if (isFlying()) {
			fly(level);
		}
	}

	private void fly(ServerLevel level) {
		if (goal == null) {
			return;
		}
		Vec3 here = position();
		double dx = goal.x - here.x, dz = goal.z - here.z, flat = Math.hypot(dx, dz), down = here.y - goal.y;
		if (flat < (lands ? 0.35 : 2) && Math.abs(down) < (lands ? 0.45 : 2)) {
			Vec3 at = goal;
			goal = null;
			if (lands) {
				setFlying(false);
				setPos(at.x, Math.max(getY(), at.y), at.z);
				calm = 20;
			}
			arrived(level);
			return;
		}
		// Straight at it when it is time to come down, or else ahead at the height it travels in.
		Vec3 aim;
		if (flat < Math.max(2.5, (cruise - goal.y) * 1.4)) {
			aim = lands ? goal.add(0, Math.min(1.2, flat * 0.35), 0) : goal;
		} else {
			aim = new Vec3(here.x + dx / flat * 4, Math.min(cruise, here.y + 5), here.z + dz / flat * 4);
		}
		double left = Math.sqrt(flat * flat + down * down);
		double fast = lands ? Math.min(pace, 0.07 + left * 0.055) : pace;
		Vec3 want = aim.subtract(here).normalize().scale(fast);
		way = way.lerp(want, lands && left < 4 ? 0.3 : 0.14);
		if (horizontalCollision) {
			way = way.add(0, 0.1, 0);
		}
		if (++stuck > 100 + flat / pace * 3) {
			goal = null;
			stuck = 0;
			lost(level);
			return;
		}
		noPhysics = onlyLeaves(level, getBoundingBox().expandTowards(way).inflate(0.05));
		setDeltaMovement(way);
		if (way.horizontalDistanceSqr() > 0.0004) {
			setYRot(Mth.rotLerp(0.25f, getYRot(), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90));
		}
		yBodyRot = yHeadRot = getYRot();
	}

	private static boolean onlyLeaves(Level level, AABB box) {
		boolean leaves = false;
		for (BlockPos p : BlockPos.betweenClosed(box)) {
			BlockState state = level.getBlockState(p);
			if (state.is(BlockTags.LEAVES)) {
				leaves = true;
			} else if (!state.getCollisionShape(level, p).isEmpty()) {
				return false;
			}
		}
		return leaves;
	}

	@Override
	public void travel(Vec3 input) {
		if (isFlying()) {
			move(MoverType.SELF, getDeltaMovement());
			applyEffectsFromBlocks();
		} else {
			super.travel(input);
		}
	}

	@Override
	protected void checkFallDamage(boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public boolean causeFallDamage(double distance, float modifier, DamageSource source) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return !isFlying() && super.isPushable();
	}

	@Override
	protected void doPush(Entity other) {
		if (!isFlying()) {
			super.doPush(other);
		}
	}

	@Override
	public boolean onClimbable() {
		return false;
	}

	/** A place on top of something, or null. */
	protected @Nullable Vec3 perch(int near, int far, boolean high) {
		Vec3 best = null;
		for (int i = 0; i < 10; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, r = near + random.nextDouble() * (far - near);
			int x = Mth.floor(getX() + Math.cos(a) * r), z = Mth.floor(getZ() + Math.sin(a) * r);
			BlockPos p = new BlockPos(x, top(level(), x, z), z);
			if (!WildAnimal.isThere(level(), p) || !level().getFluidState(p.below()).isEmpty() || Math.abs(p.getY() - getY()) > 30) {
				continue;
			}
			BlockState on = level().getBlockState(p.below());
			if (on.is(BlockTags.FENCES) || on.is(BlockTags.WALLS)) {
				continue; // one would hover over those
			}
			boolean up = p.getY() > level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) || on.is(BlockTags.LOGS);
			Vec3 at = Vec3.atBottomCenterOf(p);
			if (up == high) {
				return at;
			}
			best = at;
		}
		return best;
	}

	/** Straight away from someone. */
	protected static Vec3 awayFrom(Vec3 from, Vec3 here) {
		Vec3 d = here.subtract(from).multiply(1, 0, 1);
		return d.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : d.normalize();
	}
}
