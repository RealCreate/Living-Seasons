package net.livingseasons.wild;

import net.livingseasons.ships.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Lives in the sea and nowhere else. It always swims the way its head points and turns only so fast, so that big ones go in wide
 * curves. One that belongs to others follows the first of them.
 */
public abstract class SeaAnimal extends WildAnimal {
	/** The ground below the water and its surface, at one place. */
	record Water(int bottom, double surface) {
		double deep() {
			return surface - bottom;
		}
	}

	private @Nullable Vec3 aim;
	private @Nullable SeaAnimal first;
	private @Nullable AbstractFish prey;
	private int aimed, full = 300 + random.nextInt(900), fear, dry;
	/** How steeply it swims up, in degrees, and how fast, in blocks a tick. */
	protected float steep;
	protected double speed;
	/** Flies through the air by its own swing. */
	protected boolean leaping;

	protected SeaAnimal(EntityType<? extends SeaAnimal> type, Level level) {
		super(type, level);
	}

	/** How fast it swims when nothing is the matter, in blocks a tick. */
	protected abstract double pace();

	/** How far it can turn in a tick, in degrees. */
	protected float turning() {
		return 5;
	}

	/** How steeply it goes up and down, in degrees. */
	protected float slope() {
		return 35;
	}

	/** How much water it wants below and above itself. */
	protected double room() {
		return getBbHeight() * 2 + 1;
	}

	/** Swims together with its own kind. */
	protected boolean isSocial() {
		return false;
	}

	protected boolean eatsFish() {
		return false;
	}

	/** What it would rather do than swim about. True as long as it moves itself. */
	protected boolean ownWay(ServerLevel level) {
		return false;
	}

	/** Where between the ground and the surface it likes to be. */
	protected double depth(Water w) {
		double low = w.bottom + 0.5 + getBbHeight() * 0.3, high = Math.max(low, w.surface - getBbHeight() - 1);
		return Math.clamp(getY() + (random.nextDouble() - 0.5) * 12, low, high);
	}

	/** What it is called, apart from being young or white. */
	protected Component plainName() {
		return super.getTypeName();
	}

	@Override
	protected Component getTypeName() {
		return isRare() ? Component.translatable("entity.livingseasons.sea.white", plainName()) : plainName();
	}

	@Override
	protected Gait gait() {
		return new Gait(1, 1);
	}

	@Override
	public boolean isDiving() {
		return true;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean canFreeze() {
		return false;
	}

	/** The big ones push nobody around, and no boat pushes them. */
	private boolean isBig() {
		return getType().getDimensions().width() > 1.5f;
	}

	@Override
	public boolean isPushable() {
		return !isBig() && super.isPushable();
	}

	@Override
	protected void pushEntities() {
		if (!isBig()) {
			super.pushEntities();
		}
	}

	/** Its back may touch a rock. */
	@Override
	public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
		return source.is(DamageTypes.IN_WALL) && isInWater() || source.is(DamageTypes.FALL) || super.isInvulnerableTo(level, source);
	}

	/** The water at a place, also below ice. Null on land and where the land is not ready. */
	static @Nullable Water water(Level level, int x, int z) {
		if (!isThere(level, new BlockPos(x, 0, z))) {
			return null;
		}
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top - 1, z);
		for (int i = 0; i < 10 && level.getBlockState(p).is(BlockTags.ICE); i++) {
			p.move(0, -1, 0);
		}
		if (!level.getFluidState(p).is(FluidTags.WATER)) {
			return null;
		}
		return new Water(Math.min(level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) > p.getY() ? floor(level, p) : level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), p.getY()), p.getY() + 0.89);
	}

	/** Below ice the map of the ground shows the ice. */
	private static int floor(Level level, BlockPos.MutableBlockPos p) {
		BlockPos.MutableBlockPos q = p.mutable();
		while (q.getY() > level.getMinY() && level.getFluidState(q).is(FluidTags.WATER)) {
			q.move(0, -1, 0);
		}
		return q.getY() + 1;
	}

	protected @Nullable Water here() {
		return water(level(), getBlockX(), getBlockZ());
	}

	/** Open sky above the water here. */
	protected boolean isOpen() {
		return level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, getBlockX(), getBlockZ()) - 1 == Mth.floor(here() instanceof Water w ? w.surface : -999);
	}

	/** Someone floats above, or would be in the way. */
	protected boolean isCrowded(ServerLevel level) {
		Vec3 ahead = forward().scale(6);
		return !level.getEntities(this, getBoundingBox().move(ahead.x, 0, ahead.z).inflate(8, 30, 8), e -> e instanceof VehicleEntity || e instanceof Ship || e.isVehicle()).isEmpty();
	}

	protected Vec3 forward() {
		return Vec3.directionFromRotation(0, getYRot());
	}

	protected Vec3 middle() {
		return position().add(0, getBbHeight() / 2, 0);
	}

	// --- How it swims ---

	/** Turns towards a place, as well as it can, and swims on. */
	protected void steer(Vec3 to, double haste) {
		Vec3 d = to.subtract(position());
		double flat = d.horizontalDistance();
		float off = flat < 0.3 ? 0 : Mth.wrapDegrees((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90 - getYRot());
		head(off, Math.clamp((float) (Mth.atan2(d.y, Math.max(flat, 0.5)) * Mth.RAD_TO_DEG), -slope(), slope()), haste * (1 - 0.7 * Math.min(1, Math.abs(off) / 90)));
	}

	/** Turns by this much at most, points up this steeply and goes. */
	protected void head(float off, float up, double haste) {
		float turn = turning() * (float) Math.max(1, haste);
		setYRot(getYRot() + Math.clamp(off, -turn, turn));
		yBodyRot = yHeadRot = getYRot();
		steep = Mth.approach(steep, up, turn * 0.7f);
		speed += (pace() * haste - speed) * 0.08;
		Vec3 v = Vec3.directionFromRotation(-steep, getYRot()).scale(speed);
		// The sky is not for swimmers.
		Water w = here();
		if (w != null && v.y > 0 && getY() + getBbHeight() * 0.75 + v.y > w.surface) {
			v = new Vec3(v.x, Math.max(-0.05, w.surface - getBbHeight() * 0.75 - getY()), v.z);
			steep = Math.min(steep, 5);
		}
		setDeltaMovement(v);
	}

	/** Loses its speed and stays where it is. */
	protected void rest() {
		speed *= 0.9;
		steep = Mth.approach(steep, 0, 2);
		setDeltaMovement(getDeltaMovement().scale(0.85));
	}

	void hungry() {
		full = 0;
	}

	protected boolean isFollowing() {
		return first != null;
	}

	protected @Nullable SeaAnimal first() {
		return first;
	}

	/** Those who follow it. */
	protected List<SeaAnimal> others(ServerLevel level) {
		return level.getEntitiesOfClass(SeaAnimal.class, around(32, 20), a -> a.first == this);
	}

	protected void flee(@Nullable Entity from) {
		Vec3 away = from == null ? forward() : position().subtract(from.position()).multiply(1, 0, 1);
		aim = position().add(away.lengthSqr() < 0.01 ? forward().scale(12) : away.normalize().scale(12));
		aimed = 0;
		fear = 60;
	}

	protected boolean isAfraid() {
		return fear > 0;
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!leaping) {
			stopAct();
			flee(by);
		}
	}

	@Override
	protected void live(ServerLevel level) {
		if (leaping) {
			ownWay(level);
			return;
		}
		if (!isInWater()) {
			stranded(level);
			return;
		}
		dry = 0;
		full--;
		if (fear > 0) {
			fear--;
		}
		if (tickCount % 60 == getId() % 60 && (isSocial() || isBaby())) {
			follow(level);
		}
		if (fear == 0 && ownWay(level)) {
			aim = null;
			return;
		}
		if (hunt(level)) {
			return;
		}
		if (fear == 0 && first != null && keepUp()) {
			aim = null;
			return;
		}
		if (horizontalCollision && aimed > 20) {
			aim = null;
		}
		if (aim == null || aimed++ > 300 || aim.distanceToSqr(position()) < Mth.square(1.5 + getBbWidth() * 1.3)) {
			aim = somewhere(level);
			aimed = 0;
		}
		steer(aim, fear > 0 ? 2.2 : 1);
	}

	/** Looks for the one that it goes with: a young one for its mother, others for the oldest. */
	private void follow(ServerLevel level) {
		if (first != null && first.isAlive() && first.first == null && distanceToSqr(first) < 48 * 48) {
			return;
		}
		first = level.getEntitiesOfClass(SeaAnimal.class, around(32, 20), a -> a != this && a.getType() == getType() && !a.isBaby() && a.first == null && (isBaby() || a.getId() < getId()))
			.stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
	}

	/** Swims beside the first. False if there is no room. */
	private boolean keepUp() {
		double side = (getId() % 2 == 0 ? 1 : -1) * (1 + getId() / 2 % 2 * 0.8) * (first.getBbWidth() * 0.9 + getBbWidth() * 0.8 + 0.6), back = 1 + getId() % 3 * 1.3;
		Vec3 f = first.forward(), to = first.position().add(f.scale(7 - back)).add(-f.z * side, isBaby() ? 1 : getId() % 3 - 1, f.x * side);
		Water w = water(level(), Mth.floor(to.x), Mth.floor(to.z));
		if (w == null || w.deep() < getBbHeight() + 1 || horizontalCollision) {
			return false;
		}
		double behind = to.subtract(position()).dot(f) - 7;
		steer(new Vec3(to.x, Math.clamp(to.y, w.bottom + 0.4, Math.max(w.bottom + 0.4, w.surface - getBbHeight() * 0.7)), to.z), Math.clamp(first.speed / pace() + behind * 0.12, 0.4, 2));
		return true;
	}

	/** A place ahead with enough water all the way. */
	protected Vec3 somewhere(ServerLevel level) {
		double far = 8 + getBbWidth() * 6;
		for (int i = 0; i < 14; i++) {
			float yaw = getYRot() + (random.nextFloat() - 0.5f) * (i < 5 ? 110 : i < 9 ? 220 : 360);
			Vec3 way = Vec3.directionFromRotation(0, yaw);
			Water end = null;
			for (double d = far / 3; d <= far + 0.1; d += far / 3) {
				end = water(level, Mth.floor(getX() + way.x * d), Mth.floor(getZ() + way.z * d));
				if (end == null || end.deep() < room() && i < 12) {
					end = null;
					break;
				}
			}
			if (end != null && likes(level.getBiome(BlockPos.containing(getX() + way.x * far, end.surface, getZ() + way.z * far)))) {
				return new Vec3(getX() + way.x * far, depth(end), getZ() + way.z * far);
			}
		}
		return position().add(Vec3.directionFromRotation(0, getYRot() + 150).scale(far)); // turns around
	}

	protected boolean likes(Holder<Biome> land) {
		return land.is(BiomeTags.IS_OCEAN) || !isWild() || random.nextInt(6) == 0;
	}

	private boolean hunt(ServerLevel level) {
		if (!eatsFish() || isBaby()) {
			return false;
		}
		if (prey == null && full <= 0 && tickCount % 20 == 0) {
			prey = level.getEntitiesOfClass(AbstractFish.class, around(10, 6), f -> !f.hasCustomName() && !f.fromBucket() && !f.isPersistenceRequired() && f.isInWater() && hasLineOfSight(f)).stream().findFirst().orElse(null);
			aimed = 0;
		}
		if (prey == null) {
			return false;
		}
		if (!prey.isAlive() || distanceToSqr(prey) > 400 || aimed++ > 160) {
			prey = null;
			full = Math.max(full, 200);
			return false;
		}
		steer(prey.position().subtract(0, getBbHeight() / 2, 0), 1.7);
		if (middle().distanceTo(prey.position()) < 1.3 + getBbWidth() * 0.9) {
			level.sendParticles(ParticleTypes.BUBBLE, prey.getX(), prey.getY() + 0.2, prey.getZ(), 10, 0.3, 0.3, 0.3, 0.02);
			playSound(SoundEvents.DOLPHIN_EAT, 0.7f, 0.8f);
			prey.discard();
			prey = null;
			full = 2400;
			bite();
		}
		return true;
	}

	/** Its jaws close on something. */
	protected void bite() {
	}

	/** On land it flops back to the water, and does not live long without. */
	private void stranded(ServerLevel level) {
		speed = 0;
		if (!onGround()) {
			return;
		}
		if (tickCount % 25 == 0) {
			Vec3 best = null;
			for (int i = 0; i < 24; i++) {
				int x = getBlockX() + random.nextInt(25) - 12, z = getBlockZ() + random.nextInt(25) - 12;
				Vec3 to = new Vec3(x + 0.5, getY(), z + 0.5);
				if (water(level, x, z) != null && (best == null || distanceToSqr(to) < distanceToSqr(best))) {
					best = to;
				}
			}
			Vec3 way = best == null ? Vec3.directionFromRotation(0, random.nextFloat() * 360) : best.subtract(position()).normalize();
			setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
			yBodyRot = yHeadRot = getYRot();
			setDeltaMovement(way.x * 0.28, 0.32, way.z * 0.28);
			playSound(SoundEvents.COD_FLOP, 0.6f, isBig() ? 0.5f : 1);
		}
		if (++dry > 400 && dry % 40 == 0) {
			hurtServer(level, damageSources().dryOut(), 1);
		}
	}

	@Override
	public void travel(Vec3 input) {
		if (isNoAi()) {
			super.travel(input);
			return;
		}
		if (leaping || !isInWater()) {
			Vec3 v = getDeltaMovement();
			setDeltaMovement(onGround() ? v.x * 0.6 : v.x, v.y - fall(), onGround() ? v.z * 0.6 : v.z);
		}
		move(MoverType.SELF, getDeltaMovement());
		applyEffectsFromBlocks();
	}

	/** How fast it falls. Big ones take their time. */
	protected double fall() {
		return leaping ? 0.035 : 0.06;
	}

	/** Water all around where it went in or came out. */
	protected void splash(ServerLevel level, double surface, double size, SoundEvent sound) {
		double w = getBbWidth() * size;
		level.sendParticles(ParticleTypes.SPLASH, true, false, getX(), surface + 0.2, getZ(), (int) (60 * w), w, 0.3, w, 0.4);
		level.sendParticles(ParticleTypes.CLOUD, true, false, getX(), surface + 0.3, getZ(), (int) (22 * w), w * 0.7, 0.5, w * 0.7, 0.08);
		for (int i = 0; i < 18 * w; i++) { // a crown of water that flies up and out
			double a = random.nextDouble() * Math.PI * 2, out = 0.1 + random.nextDouble() * 0.16;
			level.sendParticles(ParticleTypes.CLOUD, true, false, getX() + Math.cos(a) * w * 0.6, surface + 0.2, getZ() + Math.sin(a) * w * 0.6, 0, Math.cos(a) * out, 0.25 + random.nextDouble() * 0.3, Math.sin(a) * out, 1);
		}
		playSound(sound, 1, 0.9f + random.nextFloat() * 0.2f);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.COD_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.COD_DEATH;
	}

	@Override
	protected SoundEvent getSwimSound() {
		return SoundEvents.FISH_SWIM;
	}
}
