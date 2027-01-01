package net.livingseasons.wild;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.world.WaterSim;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * At home on land and in the sea. Now and then one goes to the water, the others follow, and after a while under water it comes back to
 * a shore and leaps out. Under water it steers itself, smoothly and in every direction.
 */
public abstract class WildSwimmer extends WildAnimal {
	enum Trip {
		LAND, TO_SEA, SEA, HOME
	}

	private Trip trip = Trip.LAND;
	private int time;
	/** Ticks until it wants to go to the water, and until it is hungry again. */
	private int ashore = 500 + random.nextInt(1500), full = 200;
	/** Where it goes in, or out. */
	private @Nullable Vec3 door;
	/** The open water before the shore where it comes home. */
	private @Nullable Vec3 hole;
	private @Nullable Vec3 aim;
	private @Nullable AbstractFish prey;
	private int aimed, leap;

	protected WildSwimmer(EntityType<? extends WildSwimmer> type, Level level) {
		super(type, level);
		setPathfindingMalus(PathType.WATER, 4);
	}

	/** How fast it swims, in blocks a tick. */
	protected abstract double swimPace();

	@Override
	public boolean isDiving() {
		return isInWater() && getFluidHeight(FluidTags.WATER) > getBbHeight() * 0.3;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	/** What it would rather do in the water than swim about. True as long as it moves itself. */
	protected boolean ownWay(ServerLevel level) {
		return false;
	}

	/** It has just eaten a fish. */
	protected void caught() {
	}

	/** How high it swims over a bottom and below the surface. */
	protected double depth(double bottom, double surface) {
		return Math.clamp(getY() + random.nextDouble() * 7 - 3.5, bottom + 0.6, Math.max(bottom + 0.6, surface - 1.1));
	}

	/** Lies on the water and drifts. This much of it is below. */
	protected void drift(ServerLevel level, double below) {
		Vec3 v = getDeltaMovement();
		setDeltaMovement(v.x * 0.94, Math.clamp((top(level, getBlockX(), getBlockZ()) - 0.11 - below - getY()) * 0.2, -0.06, 0.1), v.z * 0.94);
	}

	protected boolean isOnLand() {
		return trip == Trip.LAND && !isInWater();
	}

	Trip trip() {
		return trip;
	}

	/** Goes to the water soon. */
	void toSea(int soon) {
		ashore = Math.min(ashore, soon);
	}

	private void go(Trip next) {
		trip = next;
		time = 0;
		aim = null;
		prey = null;
	}

	/** The sea may freeze right above it. */
	@Override
	public boolean isInvulnerableTo(ServerLevel level, net.minecraft.world.damagesource.DamageSource source) {
		return source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) && isInWater() || super.isInvulnerableTo(level, source);
	}

	/** Keeps a hole in the thin ice, as seals do. */
	private void breakIce(ServerLevel level) {
		boolean trapped = trip == Trip.SEA && time > 2000;
		BlockPos head = BlockPos.containing(getX(), getBoundingBox().maxY, getZ());
		for (BlockPos p : new BlockPos[]{head, head.above()}) {
			BlockState there = level.getBlockState(p);
			// Thick ice only when there was no way out for long, and never ice that somebody built with.
			if (there.is(ModBlocks.THIN_ICE) || trapped && there.is(Blocks.ICE) && WaterSim.isFrozenWater(level, p, there)) {
				level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, p, Block.getId(there));
				level.setBlockAndUpdate(p, Blocks.WATER.defaultBlockState());
			}
		}
	}

	@Override
	protected void live(ServerLevel level) {
		if (isInWater() && tickCount % 10 == 0) {
			breakIce(level);
		}
		time++;
		full--;
		if (leap > 0) {
			leap--;
			return;
		}
		if (isInWater() && (trip == Trip.LAND || trip == Trip.TO_SEA) && getFluidHeight(FluidTags.WATER) > 0.3) {
			stopAct();
			getNavigation().stop();
			go(Trip.SEA);
			full = Math.min(full, 100);
		}
		switch (trip) {
			case LAND -> {
				if (--ashore <= 0 && !isBaby() && onGround()) {
					ashore = 300 + random.nextInt(600);
					door = isLeashed() ? null : water(level);
					if (door != null) {
						stopAct();
						go(Trip.TO_SEA);
						level.getEntitiesOfClass(WildSwimmer.class, around(10, 4), w -> w != this && w.getType() == getType() && w.trip == Trip.LAND).forEach(w -> w.toSea(20 + random.nextInt(160)));
					}
				}
			}
			case TO_SEA -> {
				if (door == null || time > 500) {
					go(Trip.LAND);
				} else if (onGround() && flat(door) < 2.3) {
					getNavigation().stop();
					leapTo(door, 0.26);
				} else if (getNavigation().isDone() && time % 10 == 1) {
					getNavigation().moveTo(door.x, door.y, door.z, 1.1);
				}
			}
			case SEA -> {
				if (!isInWater()) {
					if (onGround()) {
						landed();
					}
				} else if (ownWay(level)) {
					aim = null;
				} else if (time > 700 + getId() % 600 && time % 20 == 0 && (door = shore(level)) != null) {
					go(Trip.HOME);
				} else {
					swim(level);
				}
			}
			case HOME -> {
				if (door == null || hole == null || time > 400) {
					go(isInWater() ? Trip.SEA : Trip.LAND);
				} else if (!isInWater()) {
					if (onGround()) {
						landed();
					}
				} else if (hole != null && flat(hole) < 0.9 && door.y - getY() < 2.2) {
					leapTo(door, 0.36 + Math.max(0, door.y - getY()) * 0.14);
				} else {
					steer(new Vec3(hole.x, Math.min(door.y - 1.1, hole.y - 0.6), hole.z), 1.2);
				}
			}
		}
	}

	private void landed() {
		go(Trip.LAND);
		ashore = 1200 + random.nextInt(2400);
		calm = 40;
	}

	private double flat(Vec3 to) {
		return to.subtract(position()).horizontalDistance();
	}

	/** Out of the water or into it in one arc. */
	private void leapTo(Vec3 to, double up) {
		Vec3 d = to.subtract(position()).multiply(1, 0, 1);
		double far = Math.max(0.2, d.horizontalDistance());
		setDeltaMovement(d.scale(Math.min(0.34, 0.12 + far * 0.09) / far).add(0, up, 0));
		turn(d);
		leap = 14;
		playSound(SoundEvents.GENERIC_SPLASH, 0.25f, 1.3f);
	}

	protected void turn(Vec3 way) {
		if (way.horizontalDistanceSqr() > 0.0001) {
			setYRot(Mth.rotLerp(0.3f, getYRot(), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90));
			yBodyRot = yHeadRot = getYRot();
		}
	}

	protected void steer(Vec3 to, double haste) {
		Vec3 want = to.subtract(position());
		want = want.lengthSqr() < 0.01 ? Vec3.ZERO : want.normalize().scale(swimPace() * haste);
		Vec3 v = getDeltaMovement().lerp(want, 0.13);
		if (horizontalCollision) {
			v = v.add(0, 0.05, 0);
		}
		// The sky is not for swimmers.
		double over = getY() + getBbHeight() * 0.7 - top(level(), getBlockX(), getBlockZ());
		if (over > 0 && v.y > 0) {
			v = new Vec3(v.x, -0.02, v.z);
		}
		setDeltaMovement(v);
		turn(v);
	}

	private void swim(ServerLevel level) {
		if (prey != null) {
			if (!prey.isAlive() || distanceToSqr(prey) > 14 * 14 || aimed++ > 160) {
				prey = null;
			} else {
				steer(prey.position(), 1.5);
				if (distanceToSqr(prey) < 1.2) {
					level.sendParticles(ParticleTypes.BUBBLE, prey.getX(), prey.getY() + 0.2, prey.getZ(), 8, 0.2, 0.2, 0.2, 0.02);
					playSound(SoundEvents.DOLPHIN_EAT, 0.6f, 1.3f);
					prey.discard();
					prey = null;
					full = 2400;
					caught();
				}
				return;
			}
		}
		if (full <= 0 && time % 20 == 0) {
			prey = level.getEntitiesOfClass(AbstractFish.class, around(9, 5), f -> !f.hasCustomName() && !f.fromBucket() && !f.isPersistenceRequired() && hasLineOfSight(f)).stream().findFirst().orElse(null);
			aimed = 0;
		}
		if (aim == null || aimed++ > 80 || aim.distanceToSqr(position()) < 1.2 || horizontalCollision && aimed > 10) {
			aim = null;
			aimed = 0;
			for (int i = 0; i < 8 && aim == null; i++) {
				double a = (getYRot() + 90 + random.nextInt(151) - 75 + (i > 3 ? 180 : 0)) * Mth.DEG_TO_RAD, far = 4 + random.nextInt(7);
				int x = Mth.floor(getX() + Math.cos(a) * far), z = Mth.floor(getZ() + Math.sin(a) * far);
				if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
					continue;
				}
				int bottom = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), high = top(level, x, z);
				double y = depth(bottom, high);
				BlockPos p = BlockPos.containing(x, y, z);
				if (level.getFluidState(p).is(FluidTags.WATER) && level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
					aim = new Vec3(x + 0.5, y, z + 0.5);
				}
			}
		}
		if (aim != null) {
			steer(aim, 1);
		} else {
			setDeltaMovement(getDeltaMovement().scale(0.9));
		}
	}

	/** Open water close by that is deep enough. */
	private @Nullable Vec3 water(ServerLevel level) {
		Vec3 best = null;
		for (int i = 0; i < 60; i++) {
			int x = getBlockX() + random.nextInt(41) - 20, z = getBlockZ() + random.nextInt(41) - 20;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			BlockPos p = new BlockPos(x, y - 1, z);
			if (level.getFluidState(p).is(FluidTags.WATER) && level.getFluidState(p.below()).is(FluidTags.WATER) && Math.abs(y - getY()) < 6) {
				Vec3 at = new Vec3(x + 0.5, y, z + 0.5);
				if (best == null || flat(at) < flat(best)) {
					best = at;
				}
			}
		}
		return best;
	}

	/** Water beside a place on land without ice on it. */
	private static @Nullable BlockPos open(ServerLevel level, BlockPos land) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos p = land.relative(d);
			for (int down = 1; down < 3 && level.getBlockState(p).getCollisionShape(level, p).isEmpty(); down++) {
				p = p.below();
				if (level.getFluidState(p).is(FluidTags.WATER)) {
					return p;
				}
			}
		}
		return null;
	}

	/** Dry ground, not high above the water. */
	private @Nullable Vec3 shore(ServerLevel level) {
		Vec3 best = null;
		for (int i = 0; i < 40; i++) {
			int x = getBlockX() + random.nextInt(37) - 18, z = getBlockZ() + random.nextInt(37) - 18;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos p = new BlockPos(x, y, z);
			if (level.getFluidState(p.below()).isEmpty() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && y - top(level, getBlockX(), getBlockZ()) < 2) {
				Vec3 at = Vec3.atBottomCenterOf(p);
				BlockPos open = best != null && flat(at) >= flat(best) || level.getBlockState(p.below()).is(ModBlocks.THIN_ICE) ? null : open(level, p);
				if (open != null) {
					best = at;
					hole = Vec3.atBottomCenterOf(open.above());
				}
			}
		}
		return best;
	}

	@Override
	public void travel(Vec3 input) {
		if (isInWater() && !isNoAi()) {
			move(MoverType.SELF, getDeltaMovement());
			applyEffectsFromBlocks();
		} else {
			super.travel(input);
		}
	}

	/** Strolls and the like are for the land. */
	protected final class Stroll extends WaterAvoidingRandomStrollGoal {
		Stroll(double speed, int every) {
			super(WildSwimmer.this, speed);
			setInterval(every);
		}

		@Override
		public boolean canUse() {
			return isOnLand() && act() == 0 && super.canUse();
		}

		@Override
		public boolean canContinueToUse() {
			return isOnLand() && super.canContinueToUse();
		}
	}
}
