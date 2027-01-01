package net.livingseasons.dragon;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A wall on four legs. It rolls up and charges, with a rider it breaks right through natural rock, and it smells ore. */
public class Cragback extends Drake {
	private static final EntityDataAccessor<Boolean> ROLLING = SynchedEntityData.defineId(Cragback.class, EntityDataSerializers.BOOLEAN);
	/** What it rolls through: only what the land is made of. */
	private static final TagKey<Block> DIGS = TagKey.create(Registries.BLOCK, LivingSeasons.id("cragback_digs"));
	private static final int ROLLS = 74, CURLS = 14, SMELLS = 10;
	private static final double PACE = 0.62;
	/** How thick the ball is from its middle, in pixels of the model. */
	public static final float BALL = 23;

	/** How much higher the ball is than its back, in the same pixels. */
	private static final float LIFTS = 10;

	private int rolling;
	/** How far it is rolled up, and on the client how far it has turned, in radians. */
	public float curl, curlO, spin, spinO;

	Cragback(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(ROLLING, false);
	}

	public boolean isRolling() {
		return entityData.get(ROLLING);
	}

	@Override
	public boolean breathe() {
		if (breathRest > 0 || !isYoung() || !isAlive() || level().isClientSide() || !onGround()) {
			return false;
		}
		breathRest = ROLLS + 60;
		rolling = ROLLS;
		entityData.set(ROLLING, true);
		playSound(shout(), 1.3f, getVoicePitch());
		return true;
	}

	@Override
	protected void live(ServerLevel level) {
		if (rolling > 0) {
			if (curl < 1) {
				navigation.stop();
			} else if (getControllingPassenger() == null) {
				LivingEntity target = getTarget();
				Vec3 way = target != null ? target.position().subtract(position()).multiply(1, 0, 1).normalize() : Vec3.directionFromRotation(0, getYRot());
				navigation.stop();
				if (target != null) {
					setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
				}
				setDeltaMovement(way.x * PACE, getDeltaMovement().y, way.z * PACE);
			}
			if (rolling % 4 == 0) {
				bump(level);
			}
			if (curl >= 1 && getControllingPassenger() instanceof ServerPlayer rider) {
				dig(level, rider);
			}
			if (rolling % 5 == 0) {
				playSound(SoundEvents.RAVAGER_STEP, 1.5f, 0.5f);
				BlockState on = getBlockStateOn();
				if (!on.isAir()) {
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, on), getX(), getY() + 0.1, getZ(), 12, 0.8, 0.1, 0.8, 0.1);
				}
			}
			if (--rolling == 0) {
				entityData.set(ROLLING, false);
			}
		}
		if (tickCount % 60 == 0 && isGrown() && getOwner() instanceof ServerPlayer owner && owner.level() == level && distanceToSqr(owner) < 12 * 12) {
			smell(level, owner);
		}
	}

	/** Whoever is in its way is thrown aside. */
	private void bump(ServerLevel level) {
		LivingEntity rider = getControllingPassenger();
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.8), this::mayBurn)) {
			if (target.hurtServer(level, rider instanceof Player player ? damageSources().mobProjectile(this, player) : damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
				target.knockback(1.4, getX() - target.getX(), getZ() - target.getZ(), damageSources().mobAttack(this), 0f, true);
			}
		}
	}

	/** Makes room for itself and its rider, upwards or downwards if they look there. */
	private void dig(ServerLevel level, ServerPlayer rider) {
		if (!rider.mayBuild()) {
			return;
		}
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		float look = rider.getXRot();
		AABB room = getBoundingBox().setMaxY(getY() + getBbHeight() + 1.9 + LIFTS * size() / 16).move(ahead.scale(1.1));
		double floor = getY() + (look > 35 ? -0.9 : look < -35 ? 1.1 : 0.1);
		for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(room.minX), Mth.floor(floor), Mth.floor(room.minZ), Mth.floor(room.maxX), Mth.floor(room.maxY), Mth.floor(room.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && level.mayInteract(rider, pos)) {
				boolean ore = state.is(ConventionalBlockTags.ORES);
				if (ore || state.is(DIGS)) {
					// Plain stone turns to dust, ore falls out of the wall.
					level.destroyBlock(pos, ore, rider, 512);
					if (ore) {
						Deeds.add(rider, "cragback_ore", 1);
					}
				}
			}
		}
	}

	/** Shows its owner where the nearest ore is that nobody can see. */
	private void smell(ServerLevel level, ServerPlayer owner) {
		BlockPos at = blockPosition(), best = null;
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-SMELLS, -SMELLS, -SMELLS), at.offset(SMELLS, SMELLS, SMELLS))) {
			if ((best == null || pos.distSqr(at) < best.distSqr(at)) && level.isLoaded(pos) && worth(level.getBlockState(pos))) {
				best = pos.immutable();
			}
		}
		if (best == null) {
			return;
		}
		Vec3 from = position().add(0, getBbHeight() * 0.5, 0), way = Vec3.atCenterOf(best).subtract(from);
		DustParticleOptions dust = new DustParticleOptions(glow(), 1.2f);
		for (int i = 0; i < 10; i++) {
			Vec3 p = from.add(way.normalize().scale(1.5 * size() + i * 0.35));
			level.sendParticles(owner, dust, true, false, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
		}
	}

	private static boolean worth(BlockState state) {
		return state.is(ConventionalBlockTags.ORES) && !state.is(ConventionalBlockTags.COAL_ORES) && !state.is(ConventionalBlockTags.COPPER_ORES);
	}

	/** In the rider's own game: while it rolls it only goes ahead, and they steer. */
	@Override
	protected boolean ridden(Player rider) {
		if (!isRolling()) {
			return super.ridden(rider);
		}
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(curl < 1 ? 0 : PACE);
		double up = rider.getXRot() < -35 && horizontalCollision ? 0.42 : getDeltaMovement().y - 0.08;
		setDeltaMovement(ahead.x, up, ahead.z);
		move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
		if (onGround()) {
			setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
		}
		return true;
	}

	@Override
	public void tick() {
		curlO = curl;
		curl = Mth.approach(curl, isRolling() ? 1 : 0, 1f / CURLS);
		super.tick();
	}

	/** Its rider goes up with the back of the ball. */
	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		return super.getPassengerRidingPosition(passenger).add(0, curl * LIFTS * size() / 16, 0);
	}

	@Override
	protected void look() {
		super.look();
		spinO = spin;
		if (isRolling() && curl >= 1) {
			spin += (float) Math.sqrt(Mth.square(getX() - xo) + Mth.square(getZ() - zo)) * 16 / (BALL * size());
		} else if (curl <= 0) {
			spin = spinO = 0;
		} else {
			// It comes out of the ball the right way up.
			float whole = Math.round(spin / Mth.TWO_PI) * Mth.TWO_PI;
			spin += (whole - spin) * 0.5f;
		}
	}

	@Override
	protected Fire fire() {
		return new Fire(0xe4fffa, 0x3cd0c0, 0x2c5a5c, 0x7e9094, ParticleTypes.POOF, SoundEvents.ARMADILLO_ROLL);
	}
}
