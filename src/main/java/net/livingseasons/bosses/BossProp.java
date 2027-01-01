package net.livingseasons.bosses;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** What a boss brings into its fight: thorns, falling rocks and ice, flowers that heal the stag, and the young turkeys and feathers of the Harvestwing. Never saved. */
public class BossProp extends Entity {
	public enum Kind { THORN, ICE_SPIKE, EMBER_ROCK, ICICLE, TURKEY, FLOWER, QUILL }

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BossProp.class, EntityDataSerializers.INT);
	/** How many ticks it takes to come up or down. */
	private static final EntityDataAccessor<Integer> WAIT = SynchedEntityData.defineId(BossProp.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(BossProp.class, EntityDataSerializers.FLOAT);
	/** How long thorns and ice stay after they came out. */
	public static final int STAY = 14;
	private static final byte PECK = 4;

	/** Goes when this does. Only a season boss sends turkeys and grows flowers. */
	private @Nullable Mob owner;
	private @Nullable ServerPlayer prey;
	private int life, hits = 3, pecked;
	/** Client: when it last pecked. */
	public int peck = -100;
	private boolean done;

	public BossProp(EntityType<? extends BossProp> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	public static @Nullable BossProp add(Mob boss, Kind kind, Vec3 at, int wait, float size) {
		BossProp prop = new BossProp(Bosses.PROP, boss.level());
		prop.owner = boss;
		prop.entityData.set(KIND, kind.ordinal());
		prop.entityData.set(WAIT, wait);
		prop.entityData.set(SIZE, size);
		prop.life = switch (kind) {
			case THORN, ICE_SPIKE -> wait + STAY;
			case EMBER_ROCK, ICICLE -> wait + 1;
			case TURKEY -> 340;
			case QUILL -> 45;
			case FLOWER -> 260;
		};
		prop.snapTo(at.x, at.y, at.z, boss.getRandom().nextFloat() * 360, 0);
		return boss.level().addFreshEntity(prop) ? prop : null;
	}

	void hunt(ServerPlayer player) {
		prey = player;
	}

	void shoot(Vec3 way) {
		setDeltaMovement(way);
		setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
		setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
		yRotO = getYRot();
		xRotO = getXRot();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(KIND, 0).define(WAIT, 20).define(SIZE, 1f);
	}

	public Kind kind() {
		return Kind.values()[Math.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
	}

	public int waiting() {
		return entityData.get(WAIT);
	}

	public float size() {
		return entityData.get(SIZE);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		if (owner == null || owner.isRemoved() || owner.isDeadOrDying() || done || tickCount > life) {
			if (isPickable()) {
				level.sendParticles(ParticleTypes.POOF, getX(), getY(0.5), getZ(), 6, 0.2, 0.2, 0.2, 0.02);
			}
			discard();
			return;
		}
		if (kind() == Kind.TURKEY) {
			run(level);
		} else if (kind() == Kind.QUILL) {
			fly(level);
		} else if (kind() == Kind.FLOWER && tickCount > 30 && tickCount % 10 == 0 && owner instanceof SeasonBoss boss) {
			boss.drink(level, this);
		}
	}

	/** Young turkeys run after their prey, hop over what is in the way and peck. */
	private void run(ServerLevel level) {
		if (tickCount < waiting() || owner == null) {
			return;
		}
		if ((prey == null || !prey.isAlive() || prey.level() != level || prey.isSpectator()) && owner instanceof SeasonBoss boss) {
			List<ServerPlayer> players = boss.players();
			prey = players.isEmpty() ? null : players.get(random.nextInt(players.size()));
		}
		if (prey == null) {
			return;
		}
		Vec3 to = prey.position().subtract(position()), flat = to.multiply(1, 0, 1);
		Vec3 go = flat.length() > 1.3 ? flat.normalize().scale(0.23) : Vec3.ZERO;
		for (BossProp other : level.getEntitiesOfClass(BossProp.class, getBoundingBox().inflate(0.2), p -> p != this && p.kind() == Kind.TURKEY)) {
			Vec3 apart = position().subtract(other.position()).multiply(1, 0, 1);
			go = go.add(apart.lengthSqr() < 0.001 ? new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5).scale(0.1) : apart.normalize().scale(0.07));
		}
		Vec3 next = position().add(go);
		HitResult ground = level.clip(new ClipContext(next.add(0, 1.6, 0), next.add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
		double y = ground.getType() == HitResult.Type.MISS ? getY() : ground.getLocation().y;
		setPos(next.x, getY() + Math.clamp(y - getY(), -0.5, 0.35), next.z);
		setYRot((float) Math.toDegrees(Math.atan2(flat.z, flat.x)) - 90);
		if (--pecked <= 0 && flat.length() < 1.7 && Math.abs(to.y) < 1.8 && owner instanceof SeasonBoss boss) {
			pecked = 26;
			level.broadcastEntityEvent(this, PECK);
			playSound(SoundEvents.CHICKEN_EGG, 1, 0.7f);
			boss.hurt(level, prey, 4);
		}
		if (random.nextInt(70) == 0) {
			playSound(BossSounds.YOUNG, 1, 0.9f + 0.3f * random.nextFloat());
		}
	}

	@Override
	public void handleEntityEvent(byte id) {
		if (id == PECK) {
			peck = tickCount;
		} else {
			super.handleEntityEvent(id);
		}
	}

	/** Feathers fly straight until they meet somebody or a wall. */
	private void fly(ServerLevel level) {
		Vec3 v = getDeltaMovement(), next = position().add(v);
		if (owner instanceof SeasonBoss boss) {
			for (ServerPlayer p : boss.players()) {
				if (p.getBoundingBox().inflate(0.35).clip(position(), next).isPresent() && boss.hurt(level, p, 8)) {
					done = true;
					return;
				}
			}
		}
		HitResult wall = level.clip(new ClipContext(position(), next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (wall.getType() != HitResult.Type.MISS) {
			Vec3 at = wall.getLocation();
			level.sendParticles(BossKind.HOLLOW_REAPER.spark, at.x, at.y, at.z, 5, 0.2, 0.2, 0.2, 0.02);
			done = true;
			return;
		}
		setPos(next);
		if (tickCount % 2 == 0) {
			level.sendParticles(ParticleTypes.SMALL_FLAME, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
		}
	}

	/** Whether it is one of those that this boss has called, and still there. */
	boolean helps(SeasonBoss boss) {
		return owner == boss && !done && isPickable();
	}

	@Override
	public boolean isPickable() {
		return kind() == Kind.TURKEY || kind() == Kind.FLOWER;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (!isPickable() || !(source.getEntity() instanceof ServerPlayer) || done) {
			return false;
		}
		if (kind() == Kind.FLOWER && --hits > 0 && damage < 12) {
			playSound(SoundEvents.CROP_BREAK, 1.5f, 0.8f);
			level.sendParticles(ParticleTypes.CHERRY_LEAVES, getX(), getY(0.7), getZ(), 14, 0.5, 0.5, 0.5, 0);
			return true;
		}
		if (kind() == Kind.TURKEY) {
			playSound(BossSounds.YOUNG, 1.2f, 1.2f);
			// One good blow is enough. A weak one throws it back.
			if (damage < 7 && hits-- > 2) {
				Vec3 away = position().subtract(source.getEntity().position()).multiply(1, 0, 1).normalize();
				setPos(position().add(away.scale(1.2)));
				pecked = 15;
				return true;
			}
			level.sendParticles(BossKind.HOLLOW_REAPER.spark, getX(), getY(0.6), getZ(), 14, 0.4, 0.4, 0.4, 0.05);
			Deeds.event((ServerPlayer) source.getEntity(), "flock", "young", 1);
		} else {
			playSound(SoundEvents.SNIFFER_EGG_CRACK, 1.5f, 0.6f);
		}
		done = true;
		return true;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
