package net.livingseasons.bosses;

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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What a boss brings into its fight: thorns, falling rocks and ice, crows, and the flowers that heal the stag. Never saved. */
public class BossProp extends Entity {
	public enum Kind { THORN, ICE_SPIKE, EMBER_ROCK, ICICLE, CROW, FLOWER }

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BossProp.class, EntityDataSerializers.INT);
	/** How many ticks it takes to come up or down. */
	private static final EntityDataAccessor<Integer> WAIT = SynchedEntityData.defineId(BossProp.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(BossProp.class, EntityDataSerializers.FLOAT);
	/** How long thorns and ice stay after they came out. */
	public static final int STAY = 14;

	/** Goes when this does. Only a season boss sends crows and grows flowers. */
	private @Nullable Mob owner;
	private @Nullable ServerPlayer prey;
	private int life, hits = 3;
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
			case CROW -> 130;
			case FLOWER -> 260;
		};
		prop.snapTo(at.x, at.y, at.z, boss.getRandom().nextFloat() * 360, 0);
		return boss.level().addFreshEntity(prop) ? prop : null;
	}

	void hunt(ServerPlayer player) {
		prey = player;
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
			if (kind() == Kind.CROW || kind() == Kind.FLOWER) {
				level.sendParticles(ParticleTypes.POOF, getX(), getY(0.5), getZ(), 6, 0.2, 0.2, 0.2, 0.02);
			}
			discard();
			return;
		}
		if (kind() == Kind.CROW) {
			fly(level);
		} else if (kind() == Kind.FLOWER && tickCount > 30 && tickCount % 10 == 0 && owner instanceof SeasonBoss boss) {
			boss.drink(level, this);
		}
	}

	/** Crows follow their prey, but turn slowly. */
	private void fly(ServerLevel level) {
		if (tickCount < 25) {
			setPos(position().add(0, 0.06, 0));
			return;
		}
		Vec3 v = getDeltaMovement();
		if (prey != null && prey.isAlive() && prey.level() == level) {
			Vec3 to = prey.getEyePosition().subtract(0, 0.4, 0).subtract(position());
			v = v.lengthSqr() < 0.01 ? to.normalize().scale(0.5) : v.scale(0.93).add(to.normalize().scale(0.045)).normalize().scale(0.52);
			if (to.lengthSqr() < 1.1) {
				if (owner instanceof SeasonBoss boss) {
					boss.hurt(level, prey, 5);
				}
				done = true;
			}
		}
		setDeltaMovement(v);
		setPos(position().add(v));
		setYRot((float) Math.toDegrees(Math.atan2(v.z, v.x)) - 90);
		if (!level.getBlockState(blockPosition()).getCollisionShape(level, blockPosition()).isEmpty()) {
			done = true;
		}
	}

	/** Whether it is one of those that this boss has called, and still there. */
	boolean helps(SeasonBoss boss) {
		return owner == boss && !done && isPickable();
	}

	@Override
	public boolean isPickable() {
		return kind() == Kind.CROW || kind() == Kind.FLOWER;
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
		playSound(kind() == Kind.FLOWER ? SoundEvents.SNIFFER_EGG_CRACK : SoundEvents.PARROT_HURT, 1.5f, 0.6f);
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
