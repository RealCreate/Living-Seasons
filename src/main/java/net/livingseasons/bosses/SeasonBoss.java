package net.livingseasons.bosses;

import net.livingseasons.bars.Helper;
import net.livingseasons.bars.Helpers;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the four season bosses have in common: how they wake, the three stages of their fight, the warnings on the ground,
 * how strong they are and who has won. What each of them does is in its own class. Every attack can be seen coming.
 * They never break a block, and nothing but players can really hurt them.
 */
public abstract class SeasonBoss extends Monster {
	/** Acts that all of them share. Their own ones follow from {@link #OWN} on. */
	public static final int IDLE = 0, RISE = 1, ROAR = 2, STUN = 3, OWN = 4;
	public static final int RISING = 90, DYING = 90;
	private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(SeasonBoss.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(SeasonBoss.class, EntityDataSerializers.INT);
	/** How far from the altar the fight goes. */
	static final int ARENA = 30;
	private static final int LONELY = 500;
	private static final float MOST_PER_BLOW = 0.025f;

	/** A place on the ground that strikes when its time is up. */
	private record Mark(Vec3 at, double radius, int from, int until, float damage) {
	}

	private static final class Wave {
		final Vec3 middle;
		final int from;
		final float damage;
		final Set<UUID> hit = new HashSet<>();
		double radius = 2;

		Wave(Vec3 middle, int from, float damage) {
			this.middle = middle;
			this.from = from;
			this.damage = damage;
		}
	}

	public final BossKind kind;
	private final ServerBossEvent bar;
	private final Helpers helpers;
	private final Set<UUID> fighters = new LinkedHashSet<>();
	private final Map<UUID, Long> struck = new HashMap<>();
	private final List<Mark> marks = new ArrayList<>();
	private final List<Wave> waves = new ArrayList<>();
	private @Nullable BlockPos home;
	private @Nullable UUID waker;
	/** How often whoever woke it has beaten it before, and what their prestige adds to its health. */
	private int rank;
	private float grown = 1;
	private int group = 1, alone, lastAct;
	/** Ticks in this act, and until the next one. */
	protected int time, rest = 30;
	/** Client: when the current act began. */
	public int actSince;

	protected SeasonBoss(EntityType<? extends SeasonBoss> type, Level level, BossKind kind) {
		super(type, level);
		this.kind = kind;
		bar = new ServerBossEvent(Mth.createInsecureUUID(random), Component.translatable("entity.livingseasons." + kind.id), kind.bar, BossEvent.BossBarOverlay.NOTCHED_6);
		bar.setDarkenScreen(true);
		helpers = new Helpers(bar);
		xpReward = 400;
		setPersistenceRequired();
	}

	static AttributeSupplier.Builder attributes(double speed) {
		return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.ATTACK_DAMAGE, 12).add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.FOLLOW_RANGE, 64)
			.add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.6).add(Attributes.FLYING_SPEED, speed);
	}

	/** Called by the altar. */
	void wake(BlockPos altar, ServerPlayer player, int rank, float grown) {
		home = altar;
		waker = player.getUUID();
		this.rank = rank;
		this.grown = grown;
		fighters.add(player.getUUID());
		Fights.setFought(this, 12);
		entityData.set(ACT, RISE);
		bar(List.of(player));
	}

	// --- What each boss decides ---

	/** Picks what to do next, by its number. */
	protected abstract int choose(ServerPlayer target, double far);

	/** One tick of an act of its own. */
	protected abstract void act(ServerLevel level, int act, @Nullable ServerPlayer target);

	/** Moves while it does nothing else. */
	protected void idle(ServerLevel level, ServerPlayer target) {
		if (tickCount % 5 == 0) {
			getNavigation().moveTo(target, 1);
		}
		getLookControl().setLookAt(target, 12, 20);
	}

	/** Something that goes on all the time. */
	protected void always(ServerLevel level, List<ServerPlayer> players) {
	}

	protected abstract SoundEvent voice();

	/** How much of a blow it feels right now. */
	protected float open(DamageSource source) {
		return act() == STUN ? 1.6f : 1;
	}

	// --- State ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ACT, IDLE).define(STAGE, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (ACT.equals(data)) {
			actSince = tickCount;
		}
	}

	public int act() {
		return entityData.get(ACT);
	}

	/** 0 to 2: it gets faster and does more at two thirds and at one third of its health. */
	public int stage() {
		return entityData.get(STAGE);
	}

	int rank() {
		return rank;
	}

	Vec3 middle() {
		return home == null ? position() : Vec3.atBottomCenterOf(home);
	}

	protected void begin(int act) {
		time = 0;
		lastAct = act;
		entityData.set(ACT, act);
		getNavigation().stop();
	}

	protected void end() {
		entityData.set(ACT, IDLE);
		time = 0;
		rest = 34 - 9 * stage() + random.nextInt(16);
	}

	protected void stun(int ticks) {
		begin(STUN);
		stunned = ticks;
		clever();
		playSound(SoundEvents.SHIELD_BREAK.value(), 3, 0.5f);
	}

	/** Everyone here has found out how to beat what it does best. */
	protected void clever() {
		players().forEach(p -> Deeds.event(p, "boss_trick", kind.id, 1));
	}

	private int stunned;

	/** One of these acts, but not the one it did last. */
	protected int pick(int... acts) {
		int act = acts[random.nextInt(acts.length)];
		return act == lastAct ? acts[random.nextInt(acts.length)] : act;
	}

	// --- Every tick ---

	List<ServerPlayer> players() {
		return level() instanceof ServerLevel level ? level.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && here(p)) : List.of();
	}

	private boolean here(Entity e) {
		Vec3 m = middle();
		return Math.hypot(e.getX() - m.x, e.getZ() - m.z) < ARENA + 8 && Math.abs(e.getY() - m.y) < 24;
	}

	@Override
	protected void registerGoals() {
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (home == null) {
			home = blockPosition().below();
		}
		List<ServerPlayer> players = players();
		alone = players.isEmpty() ? alone + 1 : 0;
		if (alone > LONELY) {
			leave(level);
			return;
		}
		if (tickCount % 10 == 0) {
			group = Math.clamp(players.size(), Math.max(1, group - (tickCount % 1200 == 0 ? 1 : 0)), 8);
			bar(players);
			List<BossProp> called = level.getEntitiesOfClass(BossProp.class, getBoundingBox().inflate(64), p -> p.helps(this));
			helpers.look(Helper.FLOWER, called.stream().filter(p -> p.kind() == BossProp.Kind.FLOWER).toList());
			helpers.look(Helper.TURKEY, called.stream().filter(p -> p.kind() == BossProp.Kind.TURKEY).toList());
			helpers.tell(false);
		}
		if (getTarget() == null || !(getTarget() instanceof ServerPlayer now) || !players.contains(now) || tickCount % 200 == 0) {
			setTarget(players.isEmpty() ? null : players.get(random.nextInt(players.size())));
		}
		marks(level);
		waves(level);
		back(level);
		always(level, players);
		time++;
		ServerPlayer target = getTarget() instanceof ServerPlayer p ? p : null;
		int act = act();
		switch (act) {
			case IDLE -> {
				if (getHealth() < getMaxHealth() * (2 - stage()) / 3) {
					entityData.set(STAGE, stage() + 1);
					begin(ROAR);
				} else if (target != null) {
					idle(level, target);
					if (--rest <= 0) {
						begin(choose(target, distanceTo(target)));
					}
				}
			}
			case RISE -> rise(level, players);
			case ROAR -> {
				if (time == 14) {
					roar(level, players);
					say(players, "livingseasons.boss." + kind.id + ".stage" + stage());
				}
				if (time > 45) {
					end();
				}
			}
			case STUN -> {
				if (time % 6 == 0) {
					level.sendParticles(ParticleTypes.CRIT, getX(), getY(0.95), getZ(), 8, 1.2, 0.3, 1.2, 0.1);
				}
				if (time > stunned) {
					end();
				}
			}
			default -> act(level, act, target);
		}
	}

	private void rise(ServerLevel level, List<ServerPlayer> players) {
		if (time == 1) {
			level.playSound(null, home, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 5, 0.6f);
		}
		if (time < RISING - 25 && time % 2 == 0) {
			BlockState ground = level.getBlockState(home.below());
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), middle().y + 0.3, getZ(), 40, 2, 0.2, 2, 0.2);
			level.sendParticles(kind.spark, true, true, getX(), middle().y + 2, getZ(), 12, 3, 2, 3, 0.05);
			double a = time * 0.35;
			for (int i = 0; i < 4; i++) {
				double turn = a + i * Mth.HALF_PI, r = 13 - time * 0.16;
				level.sendParticles(new DustParticleOptions(i % 2 == 0 ? kind.color : kind.second, 2), true, true, getX() + Math.cos(turn) * r, middle().y + 0.4 + time * 0.05, getZ() + Math.sin(turn) * r, 3, 0.2, 0.2, 0.2, 0);
			}
		}
		if (time == RISING - 25) {
			roar(level, players);
			for (ServerPlayer p : players) {
				p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 50, 20));
				p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("livingseasons.boss." + kind.id + ".title").withColor(kind.second)));
				p.connection.send(new ClientboundSetTitleTextPacket(getType().getDescription().copy().withColor(kind.color).withStyle(ChatFormatting.BOLD)));
			}
		}
		if (time >= RISING) {
			end();
		}
	}

	protected void roar(ServerLevel level, List<ServerPlayer> players) {
		playSound(voice(), 8, 0.6f);
		playSound(SoundEvents.WARDEN_ROAR, 5, 0.55f);
		for (int i = 0; i < 80; i++) {
			double a = Mth.TWO_PI * i / 80;
			fling(level, i % 2 == 0 ? new DustParticleOptions(kind.color, 2.2f) : ParticleTypes.CLOUD, position().add(Math.cos(a) * 2, 1.2, Math.sin(a) * 2), Math.cos(a), 0.08, Math.sin(a), 0.9);
		}
		for (ServerPlayer p : players) {
			double dx = p.getX() - getX(), dz = p.getZ() - getZ();
			if (dx * dx + dz * dz < 12 * 12) {
				push(p, dx, dz, 1.1, 0.45);
			}
		}
	}

	/** It never gets away from its circle. */
	private void back(ServerLevel level) {
		Vec3 m = middle();
		if (Math.hypot(getX() - m.x, getZ() - m.z) > ARENA || getY() < m.y - 10) {
			level.sendParticles(kind.spark, true, true, getX(), getY(0.5), getZ(), 80, 1.5, 2, 1.5, 0.1);
			teleportTo(m.x, m.y + 1, m.z);
			playSound(SoundEvents.ENDERMAN_TELEPORT, 3, 0.5f);
		}
	}

	private void bar(List<ServerPlayer> players) {
		Component name = getType().getDescription();
		bar.setName(rank == 0 ? name : Component.translatable("livingseasons.boss.rank", name, Component.translatable("enchantment.level." + Math.min(10, rank + 1))));
		bar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0, 1));
		for (ServerPlayer p : List.copyOf(bar.getPlayers())) {
			if (!players.contains(p)) {
				bar.removePlayer(p);
			}
		}
		players.forEach(bar::addPlayer);
	}

	protected void say(List<ServerPlayer> players, String key) {
		players.forEach(p -> p.sendSystemMessage(Component.translatable(key).withColor(kind.color), true));
	}

	/** Nobody is left: it goes back to sleep. The offering is lost. */
	private void leave(ServerLevel level) {
		level.sendParticles(ParticleTypes.POOF, getX(), getY(0.5), getZ(), 80, 1.5, 2, 1.5, 0.05);
		for (UUID id : fighters) {
			if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) {
				p.sendSystemMessage(Component.translatable("livingseasons.boss.lost", getType().getDescription()).withStyle(ChatFormatting.GRAY));
			}
		}
		discard();
	}

	// --- Moving ---

	/** Turns towards a place by so many degrees at most. */
	protected void face(Vec3 to, float fast) {
		float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z - getZ(), to.x - getX()) * Mth.RAD_TO_DEG) - 90, fast);
		setYRot(yaw);
		setYHeadRot(yaw);
		yBodyRot = yaw;
	}

	protected Vec3 ahead() {
		return Vec3.directionFromRotation(0, getYRot());
	}

	// --- Attacks ---

	/** A warning ring that fills up, and strikes whoever is still in it. */
	protected void mark(Vec3 at, double radius, int delay, int warning, float damage) {
		marks.add(new Mark(at, radius, tickCount + delay, tickCount + delay + warning, damage));
	}

	/** Like {@link #mark}, with something that comes up from the ground or falls from the sky. */
	protected void mark(Vec3 at, double radius, int delay, int warning, float damage, BossProp.Kind prop) {
		mark(at, radius, delay, warning, damage);
		BossProp.add(this, prop, at, delay + warning, (float) radius);
	}

	protected void wave(Vec3 middle, int delay, float damage) {
		waves.add(new Wave(middle, tickCount + delay, damage));
	}

	/** The ground under a place, or the place itself in the air. */
	protected Vec3 floor(Vec3 at) {
		HitResult hit = level().clip(new ClipContext(at.add(0, 2.5, 0), at.add(0, -9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	private void marks(ServerLevel level) {
		for (Mark m : List.copyOf(marks)) {
			int left = m.until - tickCount;
			if (tickCount < m.from) {
				continue;
			}
			if (left > 0) {
				if (left % 3 == 0) {
					circle(level, m.at, m.radius, new DustParticleOptions(kind.color, 1.5f));
					circle(level, m.at, m.radius * left / (m.until - m.from), new DustParticleOptions(kind.second, 1));
				}
				continue;
			}
			marks.remove(m);
			burst(level, m.at, m.radius);
			for (ServerPlayer p : players()) {
				double dx = p.getX() - m.at.x, dz = p.getZ() - m.at.z, dy = p.getY() - m.at.y;
				if (dx * dx + dz * dz <= m.radius * m.radius && dy > -2 && dy < 3 && hurt(level, p, m.damage)) {
					push(p, dx, dz, 0.4, 0.5);
				}
			}
		}
	}

	protected void burst(ServerLevel level, Vec3 at, double radius) {
		int n = (int) (8 + radius * 5);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), true, true, at.x, at.y + 0.2, at.z, n * 2, radius * 0.4, 0.2, radius * 0.4, 0.2);
		level.sendParticles(kind.spark, true, true, at.x, at.y + 0.5, at.z, n, radius * 0.4, 0.5, radius * 0.4, 0.06);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.2f, 1 + 0.3f * random.nextFloat());
	}

	private void circle(ServerLevel level, Vec3 at, double radius, ParticleOptions what) {
		int n = (int) (6 + radius * 5);
		for (int i = 0; i < n; i++) {
			double a = Mth.TWO_PI * i / n;
			level.sendParticles(what, true, true, at.x + Math.cos(a) * radius, at.y + 0.15, at.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	private void waves(ServerLevel level) {
		waves.removeIf(w -> {
			if (tickCount < w.from) {
				return false;
			}
			if (tickCount == w.from) {
				level.playSound(null, w.middle.x, w.middle.y, w.middle.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3, 0.6f);
			}
			w.radius += 0.55;
			int points = (int) (w.radius * 4);
			for (int i = 0; i < points; i++) {
				double a = Mth.TWO_PI * (i + 0.5 * (tickCount % 2)) / points;
				fling(level, i % 3 == 0 ? kind.spark : new DustParticleOptions(i % 3 == 1 ? kind.color : kind.second, 1.8f), w.middle.add(Math.cos(a) * w.radius, 0.3, Math.sin(a) * w.radius), 0, 1, 0, 0.12);
			}
			for (ServerPlayer p : players()) {
				double dx = p.getX() - w.middle.x, dz = p.getZ() - w.middle.z;
				if (Math.abs(Math.hypot(dx, dz) - w.radius) < 0.8 && Math.abs(p.getY() - w.middle.y) < 0.7 && w.hit.add(p.getUUID()) && hurt(level, p, w.damage)) {
					push(p, dx, dz, 0.9, 0.45);
				}
			}
			return w.radius > ARENA - 4;
		});
	}

	/** Strikes everyone in a part of a circle in front of it. */
	protected void sweep(ServerLevel level, double reach, double degrees, float damage, double throwUp) {
		Vec3 ahead = ahead();
		for (ServerPlayer p : players()) {
			Vec3 to = p.position().subtract(position()).multiply(1, 0, 1);
			if (to.length() < reach + 0.5 && Math.abs(p.getY() - getY()) < 5 && (to.length() < 1.5 || to.normalize().dot(ahead) > Math.cos(Math.toRadians(degrees / 2))) && hurt(level, p, damage)) {
				push(p, to.x, to.z, 1, throwUp);
			}
		}
	}

	protected static void fling(ServerLevel level, ParticleOptions what, Vec3 at, double x, double y, double z, double speed) {
		level.sendParticles(what, true, true, at.x, at.y, at.z, 0, x, y, z, speed);
	}

	protected void push(ServerPlayer p, double dx, double dz, double strength, double up) {
		double far = Math.max(0.01, Math.hypot(dx, dz));
		p.push(dx / far * strength, up, dz / far * strength);
		p.connection.send(new ClientboundSetEntityMotionPacket(p));
	}

	/** Its blows go through armor, but not through Protection, so they stay dangerous for well armed players. */
	boolean hurt(ServerLevel level, ServerPlayer p, float damage) {
		float power = (1 + 0.08f * Math.min(rank, 12)) * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1) * BossConfig.INSTANCE.power;
		if (p.hurtServer(level, level.damageSources().source(Bosses.WRATH, this), damage * power)) {
			touch(p);
			return true;
		}
		return false;
	}

	/** What its blows do besides hurting. */
	protected void touch(ServerPlayer p) {
	}

	/** A flower of the stag feeds it. */
	void drink(ServerLevel level, BossProp flower) {
	}

	// --- Blows on it ---

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, damage);
		}
		if (act() == RISE || !(source.getEntity() instanceof ServerPlayer player)) {
			return false; // no fall, no fire, no golem: only players
		}
		if (!player.isCreative()) {
			if (!here(player)) {
				return false;
			}
			fighters.add(player.getUUID());
			// Minecraft lets a mob take only two blows a second, no matter from how many players. Here everyone's blows count.
			long now = level.getGameTime();
			Long last = struck.get(player.getUUID());
			if (last == null || now - last >= 10) {
				damageCooldownTime = Math.min(damageCooldownTime, 10);
				struck.put(player.getUUID(), now);
			}
			float tough = (1 + 0.7f * (group - 1)) * (1 + 0.18f * rank) * grown * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1) * BossConfig.INSTANCE.toughness;
			// Whoever stands on a tower out of its reach hardly scratches it.
			float high = player.getY() > middle().y + 9 ? 0.2f : 1;
			damage = Math.min(MOST_PER_BLOW * getMaxHealth(), damage * open(source) * high * (source.is(DamageTypeTags.IS_EXPLOSION) ? 0.4f : 1) / tough);
		}
		return super.hurtServer(level, source, damage);
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (level() instanceof ServerLevel level) {
			marks.clear();
			waves.clear();
			bar.removeAllPlayers();
			playSound(voice(), 8, 0.45f);
			if (waker != null) {
				BossRewards.won(level, this, List.copyOf(fighters));
			}
		}
	}

	/** It does not just fall over. */
	@Override
	protected void tickDeath() {
		deathTime++;
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		setDeltaMovement(Vec3.ZERO);
		if (deathTime % 3 == 0) {
			level.sendParticles(kind.spark, true, true, getX(), getY(0.5), getZ(), 25, getBbWidth() * 0.5, getBbHeight() * 0.35, getBbWidth() * 0.5, 0.08);
			double a = deathTime * 0.4;
			for (int i = 0; i < 6; i++) {
				fling(level, new DustParticleOptions(i % 2 == 0 ? kind.color : kind.second, 2.4f), position().add(Math.cos(a + i) * 2.5, 0.3, Math.sin(a + i) * 2.5), 0, 1, 0, 0.6);
			}
		}
		if (deathTime % 18 == 0) {
			playSound(getHurtSound(damageSources().generic()), 4, 0.5f);
		}
		if (deathTime >= DYING) {
			for (int i = 0; i < 160; i++) {
				double a = random.nextDouble() * Mth.TWO_PI;
				fling(level, i % 2 == 0 ? kind.spark : new DustParticleOptions(kind.color, 3), position().add(0, 1 + 3 * random.nextDouble(), 0), Math.cos(a), random.nextDouble(), Math.sin(a), 0.7);
			}
			playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 4, 0.8f);
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		bar.removeAllPlayers();
		super.remove(reason);
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return voice();
	}

	@Override
	public float getVoicePitch() {
		return 0.6f;
	}

	@Override
	protected float getSoundVolume() {
		return 2.5f;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("rank", rank);
		output.putFloat("grown", grown);
		output.putInt("stage", stage());
		output.storeNullable("home", BlockPos.CODEC, home);
		output.storeNullable("waker", net.minecraft.core.UUIDUtil.CODEC, waker);
		output.store("fighters", net.minecraft.core.UUIDUtil.CODEC.listOf(), List.copyOf(fighters));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		rank = input.getIntOr("rank", 0);
		grown = input.getFloatOr("grown", 1);
		entityData.set(STAGE, Math.clamp(input.getIntOr("stage", 0), 0, 2));
		home = input.read("home", BlockPos.CODEC).orElse(null);
		waker = input.read("waker", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
		fighters.addAll(input.read("fighters", net.minecraft.core.UUIDUtil.CODEC.listOf()).orElse(List.of()));
	}
}
