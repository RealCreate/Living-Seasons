package net.livingseasons.bosses;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Fall. It floats, strikes far with its scythe and sends crows. In the fog it stands around its prey several times over, but
 * only the real one has light in its eyes and ribs. Strike that one, and the others are gone.
 */
public class HollowReaper extends SeasonBoss {
	public static final int SCYTHE = OWN, FOG = OWN + 1, CROWS = OWN + 2, HARVEST = OWN + 3;
	private static final EntityDataAccessor<Boolean> SHADE = SynchedEntityData.defineId(HollowReaper.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> GONE = SynchedEntityData.defineId(HollowReaper.class, EntityDataSerializers.BOOLEAN);
	private static final int HIDDEN = 30, STRIKE = 105;
	private final List<HollowReaper> shades = new ArrayList<>();
	private @Nullable HollowReaper real;

	public HollowReaper(EntityType<? extends HollowReaper> type, Level level) {
		super(type, level, BossKind.HOLLOW_REAPER);
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SHADE, false).define(GONE, false);
	}

	/** One of its false copies. */
	public boolean isShade() {
		return entityData.get(SHADE);
	}

	/** Out of sight, in the fog. */
	public boolean isGone() {
		return entityData.get(GONE);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		if (!isShade()) {
			super.customServerAiStep(level);
			return;
		}
		time++;
		if (real == null || real.isRemoved() || real.isDeadOrDying() || real.act() != FOG || tickCount > 200) {
			fade(level);
		}
	}

	@Override
	public boolean shouldBeSaved() {
		return !isShade() && super.shouldBeSaved();
	}

	private void fade(ServerLevel level) {
		level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, getX(), getY(0.5), getZ(), 40, 0.7, 1.8, 0.7, 0.03);
		discard();
	}

	@Override
	protected int choose(ServerPlayer target, double far) {
		return far > 9 ? pick(CROWS, FOG, SCYTHE) : stage() > 0 ? pick(SCYTHE, SCYTHE, HARVEST, FOG, CROWS) : pick(SCYTHE, SCYTHE, CROWS, FOG);
	}

	@Override
	protected void idle(ServerLevel level, ServerPlayer target) {
		face(target.position(), 8);
		glide(target.position(), 4.5, 0.16 + 0.03 * stage());
	}

	/** Floats towards a place until it is this close, a bit above the ground. */
	private void glide(Vec3 to, double close, double speed) {
		Vec3 way = to.subtract(position()).multiply(1, 0, 1);
		Vec3 go = way.length() > close ? way.normalize().scale(speed) : Vec3.ZERO;
		double high = floor(position()).y + 0.6 + 0.25 * Mth.sin(tickCount * 0.08f);
		double up = Math.clamp((Math.max(high, Math.min(to.y, middle().y + 9)) - getY()) * 0.15, -0.25, 0.25);
		setDeltaMovement(getDeltaMovement().multiply(0.8, 0, 0.8).add(go.scale(0.35)).add(0, up, 0));
	}

	@Override
	protected void act(ServerLevel level, int act, @Nullable ServerPlayer target) {
		if (act != FOG) {
			glide(act == SCYTHE && target != null && time < 18 ? target.position() : position(), 3.5, 0.3);
		}
		switch (act) {
			case SCYTHE -> {
				int blow = 22, blows = 1 + stage();
				int turn = time % blow;
				if (target != null && turn < 14) {
					face(target.position(), 14);
				}
				if (turn == 17) {
					slash(level, 8, 190);
					sweep(level, 8, 190, 11, 0.35);
				}
				if (time >= blow * blows + 8) {
					end();
				}
			}
			case CROWS -> {
				if (time == 12) {
					playSound(SoundEvents.PARROT_IMITATE_PHANTOM, 4, 0.6f);
				}
				if (time >= 12 && time < 12 + 4 * (5 + 2 * stage()) && time % 4 == 0) {
					List<ServerPlayer> players = players();
					if (!players.isEmpty()) {
						double a = time * 0.9;
						BossProp crow = BossProp.add(this, BossProp.Kind.CROW, position().add(Math.cos(a) * 2.5, 4 + random.nextDouble(), Math.sin(a) * 2.5), 25, 1);
						if (crow != null) {
							crow.hunt(players.get(random.nextInt(players.size())));
						}
					}
				}
				if (time > 60) {
					end();
				}
			}
			case HARVEST -> harvest(level);
			case FOG -> fog(level, target);
			default -> end();
		}
	}

	private void slash(ServerLevel level, double reach, double degrees) {
		playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 4, 0.5f);
		double middle = Math.toRadians(getYRot() + 90);
		for (int i = 0; i < 60; i++) {
			double a = middle + Math.toRadians(degrees) * (i / 59.0 - 0.5), r = reach * (0.75 + 0.25 * random.nextDouble());
			fling(level, new DustParticleOptions(i % 4 == 0 ? kind.second : kind.color, 2), position().add(Math.cos(a) * r, 1.1, Math.sin(a) * r), -Math.sin(a), 0, Math.cos(a), 0.3);
		}
	}

	/** Draws everyone in, then cuts all around it: run. */
	private void harvest(ServerLevel level) {
		if (time == 1) {
			say(players(), "livingseasons.boss.hollow_reaper.harvest");
			mark(floor(position()), 9, 0, 62, 17);
		}
		if (time < 50) {
			for (ServerPlayer p : players()) {
				Vec3 to = position().subtract(p.position()).multiply(1, 0, 1);
				if (to.length() > 2 && to.length() < 22) {
					p.push(to.normalize().scale(p.onGround() ? 0.05 : 0.025));
					p.connection.send(new ClientboundSetEntityMotionPacket(p));
				}
			}
			for (int i = 0; i < 6; i++) {
				double a = random.nextDouble() * Mth.TWO_PI, r = 8 + 10 * random.nextDouble();
				fling(level, new DustParticleOptions(kind.second, 1.6f), position().add(Math.cos(a) * r, 0.5 + 2 * random.nextDouble(), Math.sin(a) * r), -Math.cos(a - 0.6), 0, -Math.sin(a - 0.6), 0.9);
			}
		}
		if (time == 62) {
			slash(level, 9, 360);
		}
		if (time > 80) {
			end();
		}
	}

	private void fog(ServerLevel level, @Nullable ServerPlayer target) {
		setDeltaMovement(Vec3.ZERO);
		if (time == 1) {
			shades.clear();
			say(players(), "livingseasons.boss.hollow_reaper.fog");
			playSound(SoundEvents.ENDERMAN_STARE, 3, 0.5f);
			players().forEach(p -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, HIDDEN + 25)));
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, getX(), getY(0.4), getZ(), 60, 2.5, 1.5, 2.5, 0.02);
			entityData.set(GONE, true);
			return;
		}
		if (target == null) {
			entityData.set(GONE, false);
			end();
			return;
		}
		if (time == HIDDEN) {
			int n = 4 + stage(), me = random.nextInt(n);
			double from = random.nextDouble() * Mth.TWO_PI;
			for (int i = 0; i < n; i++) {
				double a = from + i * Mth.TWO_PI / n;
				Vec3 at = floor(target.position().add(Math.cos(a) * 6.5, 0, Math.sin(a) * 6.5)).add(0, 0.6, 0);
				float yaw = (float) Math.toDegrees(a) + 90;
				HollowReaper one = i == me ? this : new HollowReaper(Bosses.HOLLOW_REAPER, level);
				one.snapTo(at.x, at.y, at.z, yaw, 0);
				one.setYHeadRot(yaw);
				one.yBodyRot = yaw;
				if (one != this) {
					one.entityData.set(SHADE, true);
					one.real = this;
					one.begin(FOG);
					one.time = time;
					level.addFreshEntity(one);
					shades.add(one);
				}
			}
			entityData.set(GONE, false);
		}
		if (time > HIDDEN) {
			face(target.position(), 5);
			shades.forEach(s -> s.face(target.position(), 5));
		}
		if (time == STRIKE) {
			slash(level, 9, 200);
			sweep(level, 9, 200, 16, 0.5);
			shades.forEach(s -> s.slash(level, 9, 120));
		}
		if (time > STRIKE + 12) {
			end();
		}
	}

	@Override
	protected void end() {
		entityData.set(GONE, false);
		super.end();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isShade()) {
			if (source.getEntity() instanceof ServerPlayer player) {
				// The wrong one: it bursts into a crow.
				BossProp crow = real == null ? null : BossProp.add(real, BossProp.Kind.CROW, position().add(0, 3, 0), 25, 1);
				if (crow != null) {
					crow.hunt(player);
				}
				playSound(SoundEvents.PARROT_IMITATE_PHANTOM, 2, 0.7f);
				fade(level);
			}
			return true;
		}
		if (isGone()) {
			return false;
		}
		boolean found = act() == FOG && time > HIDDEN && time < STRIKE && source.getEntity() instanceof ServerPlayer;
		boolean hit = super.hurtServer(level, source, damage);
		if (found && isAlive()) {
			say(players(), "livingseasons.boss.hollow_reaper.found");
			stun(75);
		}
		return hit;
	}

	@Override
	protected void always(ServerLevel level, List<ServerPlayer> players) {
		if (act() == STUN || act() == RISE || act() == ROAR) {
			glide(position(), 1, 0);
		}
		if (tickCount % 5 == 0 && !isGone()) {
			level.sendParticles(new DustParticleOptions(kind.second, 1.3f), getX(), getY() + 1.5, getZ(), 2, 0.8, 1, 0.8, 0);
		}
	}

	@Override
	public boolean isPickable() {
		return !isGone() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void touch(ServerPlayer p) {
		p.addEffect(new MobEffectInstance(MobEffects.WITHER, 40 + 20 * stage()));
	}

	@Override
	protected SoundEvent voice() {
		return SoundEvents.CREAKING_ACTIVATE;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.CREAKING_SWAY;
	}
}
