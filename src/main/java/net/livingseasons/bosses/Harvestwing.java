package net.livingseasons.bosses;

import net.minecraft.core.particles.ColorParticleOption;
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
 * Fall: a turkey as tall as a house, with a tail of burning leaves. It pecks and beats its wings, leaps at its prey, shoots feathers
 * and calls its flock. In a storm of leaves it stands around its prey several times over, but only the tail of the real one glows.
 * Strike that one, and the others are gone. It took the place of the Hollow Reaper and keeps its id, so that old worlds go on.
 */
public class Harvestwing extends SeasonBoss {
	public static final int STRIKE = OWN, STORM = OWN + 1, FLOCK = OWN + 2, HARVEST = OWN + 3, LEAP = OWN + 4, QUILLS = OWN + 5;
	/** One peck or beat of the wings, and when in it that hits. */
	public static final int BLOW = 24, HIT = 17;
	/** When a leap leaves the ground and when it lands. */
	public static final int OFF = 16, DOWN = 38;
	/** When feathers fly for the first time, and how long until the next ones. */
	public static final int SHOT = 20, AGAIN = 12;
	/** In the storm: when it comes back into sight, and when it strikes. */
	public static final int HIDDEN = 30, FOUND_OUT = 105;
	private static final int MOST = 12;
	private static final EntityDataAccessor<Boolean> SHADE = SynchedEntityData.defineId(Harvestwing.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> GONE = SynchedEntityData.defineId(Harvestwing.class, EntityDataSerializers.BOOLEAN);
	private final List<Harvestwing> shades = new ArrayList<>();
	private @Nullable Harvestwing real;
	private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
	private int leaps;

	public Harvestwing(EntityType<? extends Harvestwing> type, Level level) {
		super(type, level, BossKind.HOLLOW_REAPER);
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

	/** Out of sight, in the storm. */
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
		if (real == null || real.isRemoved() || real.isDeadOrDying() || real.act() != STORM || tickCount > 200) {
			fade(level);
		}
	}

	@Override
	public boolean shouldBeSaved() {
		return !isShade() && super.shouldBeSaved();
	}

	private void fade(ServerLevel level) {
		leaves(level, 60, 1.4);
		discard();
	}

	private void leaves(ServerLevel level, int n, double wide) {
		level.sendParticles(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | kind.color), true, true, getX(), getY(0.5), getZ(), n, wide, 2, wide, 0.1);
		level.sendParticles(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | kind.second), true, true, getX(), getY(0.5), getZ(), n, wide, 2, wide, 0.1);
	}

	@Override
	protected int choose(ServerPlayer target, double far) {
		leaps = stage() / 2;
		boolean room = flock(level()) < 4;
		int call = room ? FLOCK : QUILLS;
		if (far > 9) {
			return pick(LEAP, LEAP, QUILLS, call, STORM);
		}
		return stage() > 0 ? pick(STRIKE, STRIKE, HARVEST, STORM, QUILLS, call, LEAP) : pick(STRIKE, STRIKE, LEAP, QUILLS, call, STORM);
	}

	private int flock(Level level) {
		return level.getEntitiesOfClass(BossProp.class, getBoundingBox().inflate(48), p -> p.kind() == BossProp.Kind.TURKEY && p.helps(this)).size();
	}

	@Override
	protected void idle(ServerLevel level, ServerPlayer target) {
		if (distanceTo(target) > 5) {
			super.idle(level, target);
		} else {
			getNavigation().stop();
			face(target.position(), 8);
			getLookControl().setLookAt(target, 12, 20);
		}
	}

	@Override
	protected void act(ServerLevel level, int act, @Nullable ServerPlayer target) {
		switch (act) {
			case STRIKE -> {
				int turn = time % BLOW;
				if (target != null && turn < 13) {
					face(target.position(), 12);
				}
				if (turn == HIT) {
					if (time / BLOW % 2 == 0) {
						// The beak: far ahead, but narrow.
						playSound(SoundEvents.PLAYER_ATTACK_STRONG, 4, 0.5f);
						burst(level, floor(position().add(ahead().scale(5))), 1.6);
						sweep(level, 8, 70, 13, 0.3);
					} else {
						slash(level, 8, 220);
						sweep(level, 8, 220, 10, 0.4);
					}
				}
				if (time >= BLOW * (2 + stage()) - 2) {
					end();
				}
			}
			case FLOCK -> {
				if (time == 12) {
					gobble(0.8f);
				}
				if (time >= 12 && time % 4 == 0 && time < 12 + 4 * (4 + 2 * stage()) && flock(level) < MOST) {
					call(level, position().add(Math.cos(time * 0.9) * 4, 0, Math.sin(time * 0.9) * 4), null);
				}
				if (time > 60) {
					end();
				}
			}
			case QUILLS -> quills(level, target);
			case LEAP -> leap(level, target);
			case HARVEST -> harvest(level);
			case STORM -> storm(level, target);
			default -> end();
		}
	}

	private void gobble(float pitch) {
		playSound(BossSounds.GOBBLE, 5, pitch);
	}

	/** A young one runs in, after this player or anyone. */
	private void call(ServerLevel level, Vec3 at, @Nullable ServerPlayer prey) {
		List<ServerPlayer> players = players();
		if (prey == null && players.isEmpty()) {
			return;
		}
		BossProp young = BossProp.add(this, BossProp.Kind.TURKEY, floor(at), 10, 1);
		if (young != null) {
			young.hunt(prey == null ? players.get(random.nextInt(players.size())) : prey);
			level.sendParticles(ParticleTypes.POOF, young.getX(), young.getY() + 0.5, young.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
		}
	}

	/** Fans its tail, shakes it, and feathers fly out of it to all sides of its prey. */
	private void quills(ServerLevel level, @Nullable ServerPlayer target) {
		int volleys = 1 + stage();
		if (target != null) {
			face(target.position(), 10);
		}
		if (time < SHOT && time % 3 == 0) {
			playSound(SoundEvents.BIG_DRIPLEAF_TILT_UP, 4, 0.5f + time * 0.03f);
			Vec3 tail = tail();
			level.sendParticles(ParticleTypes.FLAME, true, true, tail.x, tail.y, tail.z, 12, 1.6, 1.6, 1.6, 0.02);
		}
		int since = time - SHOT;
		if (since >= 0 && since % AGAIN == 0 && since / AGAIN < volleys && target != null) {
			playSound(SoundEvents.ENDER_DRAGON_FLAP, 4, 1.2f);
			Vec3 tail = tail(), at = target.getEyePosition().subtract(0, 0.6, 0);
			int n = 7 + 2 * stage();
			for (int i = 0; i < n; i++) {
				// Those beside the middle one leave gaps to step into, and every second volley closes them.
				double turn = Math.toRadians((i - (n - 1) / 2.0 + (since / AGAIN % 2 == 0 ? 0 : 0.5)) * 11);
				BossProp quill = BossProp.add(this, BossProp.Kind.QUILL, tail, 0, 1);
				if (quill != null) {
					quill.shoot(at.subtract(tail).normalize().yRot((float) turn).scale(0.95));
				}
			}
		}
		if (since > AGAIN * volleys + 14) {
			end();
		}
	}

	/** The middle of its tail, high above its back. */
	private Vec3 tail() {
		return position().subtract(ahead().scale(1.2)).add(0, 5, 0);
	}

	/** Leaps high and lands on whoever stands in the ring. Where it lands, a wave runs over the ground. */
	private void leap(ServerLevel level, @Nullable ServerPlayer target) {
		if (time < OFF) {
			if (target != null) {
				face(target.position(), 14);
			}
			return;
		}
		if (time == OFF) {
			from = position();
			to = floor(target == null ? position() : target.position());
			Vec3 out = to.subtract(middle()).multiply(1, 0, 1);
			if (out.length() > ARENA - 6) {
				to = floor(middle().add(out.normalize().scale(ARENA - 6)));
			}
			mark(to, 4.5, 0, DOWN - OFF, 14);
			playSound(SoundEvents.ENDER_DRAGON_FLAP, 5, 0.6f);
			setNoGravity(true);
			noPhysics = true;
		}
		if (time <= DOWN) {
			double u = (time - OFF) / (double) (DOWN - OFF);
			setDeltaMovement(Vec3.ZERO);
			setPos(from.lerp(to, u).add(0, 26 * u * (1 - u), 0));
			if (time % 7 == 0) {
				playSound(SoundEvents.ENDER_DRAGON_FLAP, 4, 0.8f);
			}
		}
		if (time == DOWN) {
			ground();
			wave(to, 0, 9);
			leaves(level, 30, 2.5);
		}
		if (time > DOWN + (leaps > 0 ? 8 : 18)) {
			if (leaps-- > 0 && target != null) {
				begin(LEAP);
			} else {
				end();
			}
		}
	}

	private void ground() {
		setNoGravity(false);
		noPhysics = false;
		resetFallDistance();
	}

	private void slash(ServerLevel level, double reach, double degrees) {
		playSound(SoundEvents.ENDER_DRAGON_FLAP, 4, 0.7f);
		double middle = Math.toRadians(getYRot() + 90);
		for (int i = 0; i < 60; i++) {
			double a = middle + Math.toRadians(degrees) * (i / 59.0 - 0.5), r = reach * (0.7 + 0.3 * random.nextDouble());
			fling(level, new DustParticleOptions(i % 3 == 0 ? kind.second : kind.color, 2), position().add(Math.cos(a) * r, 1.1, Math.sin(a) * r), -Math.sin(a), 0, Math.cos(a), 0.3);
		}
	}

	/** Draws everyone in with its wings, then turns once around itself: run. */
	private void harvest(ServerLevel level) {
		if (time == 1) {
			say(players(), "livingseasons.boss.hollow_reaper.harvest");
			mark(floor(position()), 9, 0, 62, 17);
		}
		if (time < 50) {
			if (time % 8 == 0) {
				playSound(SoundEvents.ENDER_DRAGON_FLAP, 4, 0.5f);
			}
			for (ServerPlayer p : players()) {
				Vec3 way = position().subtract(p.position()).multiply(1, 0, 1);
				if (way.length() > 2 && way.length() < 22) {
					p.push(way.normalize().scale(p.onGround() ? 0.05 : 0.025));
					p.connection.send(new ClientboundSetEntityMotionPacket(p));
				}
			}
			for (int i = 0; i < 6; i++) {
				double a = random.nextDouble() * Mth.TWO_PI, r = 8 + 10 * random.nextDouble();
				fling(level, new DustParticleOptions(i % 2 == 0 ? kind.second : kind.color, 1.6f), position().add(Math.cos(a) * r, 0.5 + 2 * random.nextDouble(), Math.sin(a) * r), -Math.cos(a - 0.6), 0, -Math.sin(a - 0.6), 0.9);
			}
		}
		if (time == 62) {
			slash(level, 9, 360);
		}
		if (time > 80) {
			end();
		}
	}

	private void storm(ServerLevel level, @Nullable ServerPlayer target) {
		setDeltaMovement(0, getDeltaMovement().y, 0);
		if (time == 1) {
			shades.clear();
			say(players(), "livingseasons.boss.hollow_reaper.fog");
			playSound(SoundEvents.WIND_CHARGE_BURST.value(), 4, 0.5f);
			players().forEach(p -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, HIDDEN + 25)));
			leaves(level, 120, 3);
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
			double first = random.nextDouble() * Mth.TWO_PI;
			for (int i = 0; i < n; i++) {
				double a = first + i * Mth.TWO_PI / n;
				Vec3 at = floor(target.position().add(Math.cos(a) * 7.5, 0, Math.sin(a) * 7.5));
				float yaw = (float) Math.toDegrees(a) + 90;
				Harvestwing one = i == me ? this : new Harvestwing(Bosses.HOLLOW_REAPER, level);
				one.snapTo(at.x, at.y, at.z, yaw, 0);
				one.setYHeadRot(yaw);
				one.yBodyRot = yaw;
				if (one != this) {
					one.entityData.set(SHADE, true);
					one.real = this;
					one.begin(STORM);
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
		if (time == FOUND_OUT) {
			slash(level, 10, 200);
			sweep(level, 10, 200, 16, 0.5);
			shades.forEach(s -> s.slash(level, 9, 120));
		}
		if (time > FOUND_OUT + 12) {
			end();
		}
	}

	@Override
	protected void end() {
		entityData.set(GONE, false);
		ground();
		super.end();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isShade()) {
			if (source.getEntity() instanceof ServerPlayer player) {
				// The wrong one: a young one jumps out of the leaves.
				if (real != null) {
					real.call(level, position(), player);
				}
				playSound(BossSounds.YOUNG, 2, 0.8f);
				fade(level);
			}
			return true;
		}
		if (isGone()) {
			return false;
		}
		boolean found = act() == STORM && time > HIDDEN && time < FOUND_OUT && source.getEntity() instanceof ServerPlayer;
		boolean hit = super.hurtServer(level, source, damage);
		if (found && isAlive()) {
			say(players(), "livingseasons.boss.hollow_reaper.found");
			stun(75);
		}
		return hit;
	}

	@Override
	protected void always(ServerLevel level, List<ServerPlayer> players) {
		if (act() != LEAP && (isNoGravity() || noPhysics)) {
			ground(); // a world saved it in the middle of a leap, or when it still was the reaper, which floated
		}
		if (tickCount % 5 == 0 && !isGone()) {
			Vec3 tail = tail();
			level.sendParticles(kind.spark, tail.x, tail.y, tail.z, 2, 1.5, 1.2, 1.5, 0);
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		ground();
	}

	@Override
	public boolean isPickable() {
		return !isGone() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	/** It takes the harvest: whoever it hits goes hungry. */
	@Override
	protected void touch(ServerPlayer p) {
		p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 140 + 60 * stage(), 1 + stage()));
	}

	@Override
	protected SoundEvent voice() {
		return BossSounds.GOBBLE;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.CREAKING_SWAY;
	}
}
