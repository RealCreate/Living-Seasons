package net.livingseasons.bosses;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Summer. Its rock keeps off half of every blow while it is hot. Splash bottles of water, snowballs, rain and water at its
 * feet cool it down, until the rock goes dark and breaks open. Its heat reaches everyone who is not behind a stone.
 */
public class CinderGiant extends SeasonBoss {
	public static final int SLAM = OWN, EMBERS = OWN + 1, HEAT = OWN + 2, SWEEP = OWN + 3;
	private static final EntityDataAccessor<Integer> COLD = SynchedEntityData.defineId(CinderGiant.class, EntityDataSerializers.INT);
	/** So cold that its rock breaks open. */
	public static final int COLD_ENOUGH = 100;
	private final Set<UUID> splashes = new HashSet<>();
	private int warm;

	public CinderGiant(EntityType<? extends CinderGiant> type, Level level) {
		super(type, level, BossKind.CINDER_GIANT);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(COLD, 0);
	}

	/** 0 for glowing to {@link #COLD_ENOUGH}. */
	public int cold() {
		return entityData.get(COLD);
	}

	private void cool(ServerLevel level, int by) {
		if (act() == STUN || act() == RISE || warm > 0) {
			return;
		}
		entityData.set(COLD, Math.min(COLD_ENOUGH, cold() + by));
		level.sendParticles(ParticleTypes.CLOUD, true, true, getX(), getY(0.6), getZ(), 12 + by, 1.6, 2, 1.6, 0.06);
		playSound(SoundEvents.LAVA_EXTINGUISH, 2, 0.7f);
		if (cold() >= COLD_ENOUGH) {
			say(players(), "livingseasons.boss.cinder_giant.cooled");
			stun(130);
		}
	}

	@Override
	protected int choose(ServerPlayer target, double far) {
		if (stage() > 0 && random.nextInt(4) == 0) {
			return pick(HEAT, EMBERS);
		}
		return far < 6.5 ? pick(SLAM, SWEEP, SWEEP, EMBERS) : pick(EMBERS, SLAM, EMBERS, HEAT);
	}

	@Override
	protected void act(ServerLevel level, int act, @Nullable ServerPlayer target) {
		switch (act) {
			case SLAM -> {
				if (target != null && time < 18) {
					face(target.position(), 9);
				}
				if (time == 4) {
					mark(floor(position().add(ahead().scale(3.5))), 5.5, 0, 22, 14);
				}
				if (time == 26) {
					playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 5, 0.5f);
					Vec3 at = floor(position().add(ahead().scale(3.5)));
					for (int i = 0; i <= stage(); i++) {
						wave(at, i * 18, 9);
					}
				}
				if (time > 50 + 12 * stage()) {
					end();
				}
			}
			case EMBERS -> {
				if (time == 14) {
					playSound(SoundEvents.GENERIC_EXPLODE.value(), 5, 0.5f);
				}
				if (time >= 14 && time < 60) {
					Vec3 top = position().add(0, 7, 0);
					fling(level, ParticleTypes.LAVA, top, random.nextGaussian() * 0.3, 1, random.nextGaussian() * 0.3, 0.8);
					level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, top.x, top.y, top.z, 2, 0.8, 0.3, 0.8, 0.04);
					if (time % (8 - 2 * stage()) == 0) {
						for (ServerPlayer p : players()) {
							double a = random.nextDouble() * Mth.TWO_PI, far = time % 3 == 0 ? 0 : 1 + 6 * random.nextDouble();
							mark(floor(p.position().add(Math.cos(a) * far, 0, Math.sin(a) * far)), 2.6, 0, 32, 10, BossProp.Kind.EMBER_ROCK);
						}
					}
				}
				if (time > 80) {
					end();
				}
			}
			case HEAT -> heat(level);
			case SWEEP -> {
				if (target != null && time < 14) {
					face(target.position(), 12);
				}
				if (time == 20 || time == 38 && stage() > 0) {
					playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 5, 0.4f);
					arc(level, 6.5, 150);
					sweep(level, 7.5, 150, 12, 0.5);
				}
				if (time > 34 + (stage() > 0 ? 20 : 0)) {
					end();
				}
			}
			default -> end();
		}
	}

	private void arc(ServerLevel level, double reach, double degrees) {
		double middle = Math.toRadians(getYRot() + 90);
		for (int i = 0; i < 50; i++) {
			double a = middle + Math.toRadians(degrees) * (i / 49.0 - 0.5), r = reach * (0.6 + 0.4 * random.nextDouble());
			fling(level, ParticleTypes.FLAME, position().add(Math.cos(a) * r, 1 + random.nextDouble(), Math.sin(a) * r), Math.cos(a), 0.2, Math.sin(a), 0.15);
		}
	}

	/** Everything it can see burns. */
	private void heat(ServerLevel level) {
		Vec3 heart = position().add(0, 4.4, 0);
		if (time == 1) {
			say(players(), "livingseasons.boss.cinder_giant.heat");
		}
		if (time < 70) {
			double r = 2 + (70 - time) * 0.14;
			for (int i = 0; i < 12; i++) {
				double a = random.nextDouble() * Mth.TWO_PI, b = Math.asin(random.nextDouble() * 2 - 1);
				Vec3 out = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b));
				fling(level, i % 3 == 0 ? new DustParticleOptions(kind.second, 2) : ParticleTypes.FLAME, heart.add(out.scale(r)), -out.x, -out.y, -out.z, r * 0.08);
			}
			if (time % 12 == 0) {
				playSound(SoundEvents.BEACON_ACTIVATE, 5, 0.5f + time * 0.012f);
			}
			return;
		}
		if (time == 70) {
			playSound(SoundEvents.GENERIC_EXPLODE.value(), 8, 0.5f);
			for (int i = 0; i < 220; i++) {
				double a = random.nextDouble() * Mth.TWO_PI, b = Math.asin(random.nextDouble() * 1.4 - 0.7);
				fling(level, i % 3 == 0 ? new DustParticleOptions(kind.second, 3.5f) : ParticleTypes.FLAME, heart, Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b), 1.2 + random.nextDouble());
			}
			for (ServerPlayer p : players()) {
				if (level.clip(new ClipContext(heart, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS && hurt(level, p, 18)) {
					p.igniteForSeconds(4);
				}
			}
		}
		if (time > 92) {
			end();
		}
	}

	@Override
	protected void always(ServerLevel level, List<ServerPlayer> players) {
		if (warm > 0) {
			warm--;
		}
		// A thrown bottle of water only says so to those that water hurts, so look for it here.
		for (Entity e : level.getEntities(this, new AABB(position(), position()).inflate(4, 7, 4), e -> e instanceof AbstractThrownPotion || e instanceof Snowball)) {
			if (e.getBoundingBox().inflate(0.6).intersects(getBoundingBox()) && splashes.add(e.getUUID())) {
				cool(level, e instanceof Snowball ? 6 : 34);
			}
		}
		if (tickCount % 20 == 0) {
			if (isInWaterOrRain()) {
				cool(level, 9);
			} else if (act() != STUN && cold() > 0) {
				entityData.set(COLD, Math.max(0, cold() - 2));
			}
		}
		if (tickCount % 4 == 0 && act() != STUN) {
			level.sendParticles(ParticleTypes.LAVA, getX(), getY(0.9), getZ(), 1, 1.2, 0.5, 1.2, 0);
		}
	}

	@Override
	protected void end() {
		if (act() == STUN) {
			entityData.set(COLD, 0);
			warm = 260;
		}
		super.end();
	}

	@Override
	protected float open(DamageSource source) {
		return act() == STUN ? 1.7f : 0.55f + 0.45f * cold() / COLD_ENOUGH;
	}

	@Override
	protected void touch(ServerPlayer p) {
		p.igniteForSeconds(3);
	}

	@Override
	protected SoundEvent voice() {
		return SoundEvents.WARDEN_ANGRY;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.IRON_GOLEM_HURT;
	}
}
