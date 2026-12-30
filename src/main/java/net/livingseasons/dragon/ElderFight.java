package net.livingseasons.dragon;

import net.livingseasons.danger.Danger;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneDrops;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragonarmor.DragonSpoils;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.together.Owed;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ClipContext;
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
 * The fight with the elder dragon. It has eight stages: one for each of its powers, in which that power decides what it
 * does, and a last one with all of them. It fights from the air, and every now and then it has to come down and rest,
 * which is the time for swords. Everything it does can be seen coming:
 * <ul>
 * <li>Void pulls everyone to the middle, where the ground bursts. Run outward.</li>
 * <li>Ember lets meteors fall into rings on the ground. Frost cracks the ground in lines. Bloom grows under your feet,
 * three times in a row. Step out of them.</li>
 * <li>Sun burns everything that it can see. Hide behind a pillar.</li>
 * <li>Soul sends seven bolts that follow you, but turn slowly. Run to the side.</li>
 * <li>Tide sends waves over the ground. Jump.</li>
 * </ul>
 */
final class ElderFight {
	static final float BOLT_DAMAGE = 9;
	/** What a winner who had won before is owed: which win it was, or 0 for one that does not count. */
	private static final String REMATCH = "rematch";
	static final int STAGES = DragonKind.values().length + 1;
	/** Armor does not help, Protection does: otherwise good armor would make it easy. */
	private static final ResourceKey<DamageType> WRATH = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("elder_wrath"));
	/** The most health that one blow can take. */
	private static final float MOST_PER_BLOW = 12;
	/** What is left of a blow while it flies: arrows help, but it falls on the ground. */
	private static final float IN_THE_AIR = 0.6f;
	private static final float UNSKILLED = 0.15f;
	private static final int WAKING = 110, AIR = 420, DOWN = 200, LONELY = 300;
	private static final double ORBIT = 27;

	private enum Mood { WAKES, FLIES, HOVERS, LANDS, RESTS }

	/** A ring on the ground that bursts when its time is up. */
	private record Ring(Vec3 at, double radius, int from, int until, float damage, DragonKind kind, boolean falls, int more, @Nullable UUID player) {
	}

	private static final class Wave {
		final DragonKind kind;
		final int from;
		final Set<UUID> hit = new HashSet<>();
		double radius = 2;

		Wave(DragonKind kind, int from) {
			this.kind = kind;
			this.from = from;
		}
	}

	private final ElderDragon dragon;
	private final ServerLevel level;
	/** The place where it sleeps: the middle of the arena, on top of the ground. */
	private final Vec3 center;
	private final UUID waker;
	private final RandomSource random;
	/** How often whoever woke it has beaten it before. Every time it is a little stronger. */
	private final int round;
	private final ServerBossEvent bar;
	private final Set<UUID> fighters = new LinkedHashSet<>();
	private final Set<UUID> seers = new HashSet<>();
	private final Map<UUID, Long> struck = new HashMap<>();
	private final List<Ring> rings = new ArrayList<>();
	private final List<Wave> waves = new ArrayList<>();
	private Mood mood = Mood.WAKES;
	private int clock;
	/** Since when it is in this mood. */
	private int since;
	private int nextPower = WAKING + 60, nextFire = WAKING + 140, nextBolts = WAKING + 220;
	private int stage;
	private int group = 1;
	private int alone;
	private double orbit;
	private int pull, nova;
	private boolean over;

	ElderFight(ElderDragon dragon, ServerLevel level, Vec3 center, ServerPlayer waker) {
		this.dragon = dragon;
		this.level = level;
		this.center = center;
		this.waker = waker.getUUID();
		random = level.getRandom();
		round = ElderStory.wins(waker);
		bar = new ServerBossEvent(Mth.createInsecureUUID(random), dragon.getDisplayName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
		bar.setDarkenScreen(true);
		fighters.add(waker.getUUID());
		dragon.setTame(false, true);
		dragon.setOrderedToSit(false);
		dragon.setInSittingPose(false);
		dragon.setHealth(dragon.getMaxHealth());
		dragon.setStage(0);
		dragon.setFlying(false);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 8, 0.5f);
	}

	/** How hard it hits, 1 for the first time. */
	float power() {
		return ElderConfig.INSTANCE.power * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1) * (1 + ElderConfig.INSTANCE.rematchPower * harder());
	}

	private int harder() {
		return Math.min(round, ElderConfig.INSTANCE.rematchMost);
	}

	/** Those who are in the arena and can be hurt. */
	private List<ServerPlayer> players() {
		return level.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && here(p));
	}

	boolean here(ServerPlayer p) {
		return Math.hypot(p.getX() - center.x, p.getZ() - center.z) < ElderLair.RADIUS + 26 && p.getY() > center.y - 14 && p.getY() < center.y + 60;
	}

	private DragonKind kind() {
		return stage < DragonKind.values().length ? DragonKind.of(stage) : DragonKind.of(random.nextInt(DragonKind.values().length));
	}

	// --- Every tick ---

	void tick() {
		if (over) {
			return;
		}
		clock++;
		List<ServerPlayer> players = players();
		alone = players.isEmpty() ? alone + 1 : 0;
		if (alone > LONELY) {
			lose();
			return;
		}
		group = Math.clamp(players.size(), Math.max(1, group - (clock % 1200 == 0 ? 1 : 0)), 8);
		if (clock % 10 == 1) {
			sendAway();
		}
		if (clock % 10 == 0) {
			bar(players);
			for (ServerPlayer p : players) {
				// Whoever could see it when it woke sees it to the end, also after they died and came back.
				if (p.hasEffect(Elder.SIGHT)) {
					seers.add(p.getUUID());
				} else if (seers.contains(p.getUUID())) {
					p.addEffect(new MobEffectInstance(Elder.SIGHT, 600));
				}
				if (p.hasEffect(Elder.SIGHT) && p.getEffect(Elder.SIGHT).endsWithin(300)) {
					p.addEffect(new MobEffectInstance(Elder.SIGHT, 600));
				}
			}
		}
		while (stage < STAGES - 1 && dragon.getHealth() <= dragon.getMaxHealth() * (STAGES - 1 - stage) / STAGES) {
			nextStage(players);
		}
		rescue();
		rings();
		waves();
		if (pull > 0) {
			pull();
		}
		if (nova > 0) {
			nova();
		}
		move(players);
		if (mood != Mood.WAKES && !players.isEmpty()) {
			attack(players);
		}
	}

	/** Whoever is thrown off the rock is lifted back up, for a price. The void would take everything they carry. */
	private void rescue() {
		for (ServerPlayer p : level.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.isFallFlying() && !p.isPassenger())) {
			if (p.getY() < center.y - 14 && p.getY() > center.y - 60 && p.getDeltaMovement().y < -0.4 && Math.hypot(p.getX() - center.x, p.getZ() - center.z) < ElderLair.RADIUS + 26) {
				Vec3 to = ElderLair.arrival(level);
				p.teleportTo(to.x, to.y, to.z);
				p.resetFallDistance();
				hurt(p, 8, DragonKind.VOID);
				p.sendSystemMessage(Component.translatable("livingseasons.elder.caught").withStyle(ChatFormatting.GRAY), true);
				level.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 0.5f);
			}
		}
	}

	/** The elder dragons of the players do not fight their own kind. They set down whoever sits on them, and come again when the horn calls. */
	private void sendAway() {
		for (ElderDragon other : level.getEntitiesOfClass(ElderDragon.class, net.minecraft.world.phys.AABB.ofSize(center.add(0, 23, 0), 2 * ElderLair.RADIUS + 52, 74, 2 * ElderLair.RADIUS + 52), d -> d != dragon && d.isTame() && d.isUnique() && !d.isRemoved())) {
			for (net.minecraft.world.entity.Entity rider : List.copyOf(other.getPassengers())) {
				rider.stopRiding();
				if (rider instanceof ServerPlayer p) {
					Vec3 to = ElderLair.arrival(level);
					p.teleportTo(to.x, to.y, to.z);
					p.resetFallDistance();
					p.sendSystemMessage(Component.translatable("livingseasons.elder.not_against_its_own"), true);
				}
			}
			level.sendParticles(ParticleTypes.END_ROD, true, true, other.getX(), other.getY(0.5), other.getZ(), 120, 3, 2, 3, 0.2);
			other.discard();
		}
	}

	private void mood(Mood to) {
		mood = to;
		since = clock;
	}

	private void move(List<ServerPlayer> players) {
		int time = clock - since;
		if (dragon.getTarget() == null || !players.contains(dragon.getTarget()) || clock % 160 == 0) {
			dragon.setTarget(players.isEmpty() ? null : players.get(random.nextInt(players.size())));
		}
		switch (mood) {
			case WAKES -> {
				if (time == 30) {
					dragon.setAsleep(false);
				}
				if (time == 60) {
					roar(players);
				}
				if (time >= WAKING) {
					wave(kind(), 0);
					level.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 10, 0.4f);
					mood(Mood.FLIES);
				}
			}
			case FLIES -> {
				orbit += 0.62 / ORBIT;
				dragon.steer(center.add(Math.cos(orbit) * ORBIT, 15 + 4 * Math.sin(clock * 0.03), Math.sin(orbit) * ORBIT), 0.55);
				if (time > AIR && pull == 0 && nova == 0) {
					mood(Mood.LANDS);
				}
			}
			case HOVERS -> {
				dragon.steer(nova > 0 ? center.add(0, 11, 0) : center.add(Math.cos(orbit) * ORBIT * 0.75, 12, Math.sin(orbit) * ORBIT * 0.75), nova > 0 ? 0.6 : 0.25);
				face(4);
				if (nova == 0 && !dragon.isBreathing() && time > 10) {
					// Goes on from where it is now.
					orbit = Math.atan2(dragon.getZ() - center.z, dragon.getX() - center.x);
					since = clock - Math.min(AIR, time);
					mood = Mood.FLIES;
				}
			}
			case LANDS -> {
				Vec3 at = dragon.position();
				double beside = Math.hypot(at.x - center.x, at.z - center.z);
				if (dragon.isFlying()) {
					dragon.steer(center.add(0, beside > 9 ? 9 : 0, 0), beside > 9 ? 0.6 : 0.45);
				}
				if (beside < 6 && at.y < center.y + 1.5 || time > 200) {
					dragon.setFlying(false);
					dragon.setDeltaMovement(Vec3.ZERO);
					wave(kind(), 0);
					level.playSound(null, dragon.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 5, 0.5f);
					mood(Mood.RESTS);
				}
			}
			case RESTS -> {
				face(1.2f);
				// It is worn out, but not harmless: it strikes at whoever stands close for too long.
				if (time % 70 == 45) {
					ring(center, 9, 0, 28, 11, kind(), false, 0, null);
				}
				if (time > DOWN) {
					wave(kind(), 0);
					level.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 10, 0.7f);
					orbit = random.nextDouble() * Mth.TWO_PI;
					mood(Mood.FLIES);
				}
			}
		}
	}

	private void face(float fast) {
		if (dragon.getTarget() != null) {
			Vec3 to = dragon.getTarget().position().subtract(dragon.position());
			float yaw = Mth.approachDegrees(dragon.getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90, fast);
			dragon.face(yaw);
		}
	}

	// --- What it does ---

	private void attack(List<ServerPlayer> players) {
		if (mood != Mood.FLIES || pull > 0 || nova > 0 || dragon.isBreathing()) {
			return;
		}
		boolean alpha = stage == STAGES - 1;
		if (clock >= nextPower) {
			nextPower = clock + (alpha ? 70 : 125 - 5 * stage) + random.nextInt(25);
			use(kind(), players);
		} else if (clock >= nextFire) {
			nextFire = clock + 260 - 12 * stage + random.nextInt(60);
			dragon.breathRest = 0;
			dragon.breathe();
			mood = Mood.HOVERS;
			since = clock - (clock - since);
		} else if (clock >= nextBolts && stage > 1) {
			nextBolts = clock + 200 - 10 * stage + random.nextInt(60);
			dragon.volleyRest = 0;
			dragon.shoot();
		}
	}

	/** One of the seven powers. */
	void use(DragonKind kind, List<ServerPlayer> players) {
		float more = 1 + 0.06f * stage;
		say(players, Component.translatable("livingseasons.elder.power." + kind.getSerializedName()).withColor(kind.color));
		sound(kind.roar, 6, 0.5f);
		switch (kind) {
			case VOID -> {
				pull = 80;
				ring(center, 13, 0, 80, 17 * more, kind, false, 0, null);
			}
			case EMBER -> {
				for (int i = 0; i < 8 + 3 * players.size(); i++) {
					ServerPlayer p = players.get(i % players.size());
					double a = random.nextDouble() * Mth.TWO_PI, far = i < players.size() ? 0 : 3 + 10 * random.nextDouble();
					ring(floor(p.position().add(Math.cos(a) * far, 0, Math.sin(a) * far)), 3.2, i * 5, 36, 12 * more, kind, true, 0, null);
				}
			}
			case FROST -> {
				for (ServerPlayer p : players) {
					double a = Math.atan2(p.getZ() - center.z, p.getX() - center.x);
					for (int ray = -1; ray <= 1; ray++) {
						for (int i = 0; i < 15; i++) {
							double far = 3 + i * 2.7, turn = a + ray * 0.42;
							ring(center.add(Math.cos(turn) * far, 0, Math.sin(turn) * far), 1.9, 6 + i * 2, 24, 11 * more, kind, false, 0, null);
						}
					}
				}
			}
			case BLOOM -> players.forEach(p -> ring(floor(p.position()), 3.4, 0, 26, 9 * more, kind, false, 3, p.getUUID()));
			case SUN -> {
				nova = 90;
				mood = Mood.HOVERS;
			}
			case SOUL -> {
				dragon.volleyRest = 0;
				dragon.shoot();
				players.forEach(p -> ring(floor(p.position()), 2.6, 25, 26, 9 * more, kind, false, 1, p.getUUID()));
			}
			case TIDE -> {
				for (int i = 0; i < 3; i++) {
					wave(kind, i * 24);
				}
			}
		}
	}

	private void nextStage(List<ServerPlayer> players) {
		stage++;
		dragon.setStage(stage);
		nextPower = Math.max(nextPower, clock + 50);
		roar(players);
		say(players, Component.translatable("livingseasons.elder.stage." + (stage == STAGES - 1 ? "alpha" : DragonKind.of(stage).getSerializedName()))
			.withColor(stage == STAGES - 1 ? 0xffd27a : DragonKind.of(stage).color).withStyle(ChatFormatting.BOLD));
	}

	private void roar(List<ServerPlayer> players) {
		sound(SoundEvents.ENDER_DRAGON_GROWL, 16, 0.4f);
		sound(SoundEvents.WARDEN_ROAR, 10, 0.5f);
		Vec3 at = dragon.position().add(0, 5, 0);
		for (int i = 0; i < 70; i++) {
			double a = Mth.TWO_PI * i / 70;
			fling(ElderDragon.puff(i % 2 == 0 ? 0x0c0614 : ElderDragon.color(i / 70f), 2.6f), at, Math.cos(a), 0.05, Math.sin(a), 1.5);
		}
		for (ServerPlayer p : players) {
			double dx = p.getX() - dragon.getX(), dz = p.getZ() - dragon.getZ();
			if (dx * dx + dz * dz < 18 * 18 && Math.abs(p.getY() - dragon.getY()) < 12) {
				push(p, dx, dz, 1.1, 0.5);
			}
		}
	}

	private void pull() {
		pull--;
		for (ServerPlayer p : players()) {
			Vec3 to = center.subtract(p.position()).multiply(1, 0, 1);
			if (to.length() > 2) {
				p.push(to.normalize().scale(p.onGround() ? 0.055 : 0.03));
				p.connection.send(new ClientboundSetEntityMotionPacket(p));
			}
		}
		for (int i = 0; i < 10; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, far = 12 + 26 * random.nextDouble();
			Vec3 at = center.add(Math.cos(a) * far, 0.4 + 3 * random.nextDouble(), Math.sin(a) * far);
			fling(i % 3 == 0 ? ElderDragon.puff(DragonKind.VOID.deep, 1.4f) : ColorParticleOption.create(Dragons.SPARK, 0xff000000 | DragonKind.VOID.color), at, -Math.cos(a - 0.5), 0, -Math.sin(a - 0.5), 1.1);
		}
	}

	private void nova() {
		nova--;
		Vec3 heart = dragon.position().add(0, 4, 0);
		if (nova > 0) {
			double r = 4 + nova * 0.16;
			for (int i = 0; i < 14; i++) {
				double a = random.nextDouble() * Mth.TWO_PI, b = Math.asin(random.nextDouble() * 2 - 1);
				Vec3 out = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b));
				fling(ElderDragon.puff(i % 4 == 0 ? 0xfff2c0 : DragonKind.SUN.color, 1.5f), heart.add(out.scale(r)), -out.x, -out.y, -out.z, r * 0.1);
			}
			if (nova % 15 == 0) {
				sound(SoundEvents.BEACON_ACTIVATE, 8, 0.6f + (90 - nova) * 0.012f);
			}
			return;
		}
		sound(SoundEvents.GENERIC_EXPLODE.value(), 10, 0.5f);
		sound(SoundEvents.WARDEN_SONIC_BOOM, 8, 0.6f);
		for (int i = 0; i < 260; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, b = Math.asin(random.nextDouble() * 2 - 1);
			fling(ElderDragon.puff(i % 3 == 0 ? 0xfff6d0 : i % 3 == 1 ? DragonKind.SUN.color : DragonKind.SUN.deep, 3.4f), heart, Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b), 2.4 + 1.2 * random.nextDouble());
		}
		for (ServerPlayer p : players()) {
			if (level.clip(new ClipContext(heart, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon)).getType() == HitResult.Type.MISS) {
				hurt(p, 26 + stage, DragonKind.SUN);
				p.igniteForSeconds(5);
			}
		}
	}

	// --- Rings and waves ---

	private void ring(Vec3 at, double radius, int delay, int warning, float damage, DragonKind kind, boolean falls, int more, @Nullable UUID player) {
		rings.add(new Ring(at, radius, clock + delay, clock + delay + warning, damage, kind, falls, more, player));
	}

	/** The ground of the arena under this place. */
	private Vec3 floor(Vec3 at) {
		HitResult hit = level.clip(new ClipContext(at.add(0, 0.3, 0), at.add(0, -7, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, dragon));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	private void rings() {
		for (Ring r : List.copyOf(rings)) {
			int left = r.until - clock;
			if (clock < r.from) {
				continue;
			}
			if (left > 0) {
				if (left % 3 == 0) {
					float part = left / (float) (r.until - r.from);
					circle(r.at, r.radius, (int) (8 + r.radius * 5), new DustParticleOptions(r.kind.color, 1.7f));
					circle(r.at, r.radius * part, (int) (5 + r.radius * 3), new DustParticleOptions(r.kind.hot, 1.1f));
				}
				if (r.falls && left <= 24) {
					Vec3 at = r.at.add(left * 0.5, left * 1.3, left * 0.25);
					send(ElderDragon.puff(r.kind.color, 2.6f), at, 3, 0.3, 0.02);
					send(ElderDragon.puff(0x0c0614, 2.4f), at.add(0.5, 1.2, 0.2), 1, 0.3, 0.02);
				}
				continue;
			}
			rings.remove(r);
			burst(r);
			if (r.more > 0 && r.player != null && level.getServer().getPlayerList().getPlayer(r.player) instanceof ServerPlayer p && p.level() == level && p.isAlive() && here(p)) {
				ring(floor(p.position()), r.radius, 0, Math.max(17, r.until - r.from - 3), r.damage, r.kind, r.falls, r.more - 1, r.player);
			}
		}
	}

	private void burst(Ring r) {
		int n = (int) (10 + r.radius * 5);
		for (int i = 0; i < n; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, far = Math.sqrt(random.nextDouble()) * r.radius;
			fling(ElderDragon.puff(i % 4 == 0 ? 0x0c0614 : i % 4 == 1 ? r.kind.deep : r.kind.color, 1.8f), r.at.add(Math.cos(a) * far, 0.2, Math.sin(a) * far), 0.12 * Math.cos(a), 1, 0.12 * Math.sin(a), 0.35 + 0.35 * random.nextDouble());
		}
		send(ColorParticleOption.create(Dragons.SPARK, 0xff000000 | r.kind.hot), r.at.add(0, 0.5, 0), n, r.radius * 0.5, 0.3);
		level.playSound(null, r.at.x, r.at.y, r.at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.5f, 1 + 0.3f * random.nextFloat());
		for (ServerPlayer p : players()) {
			double dx = p.getX() - r.at.x, dz = p.getZ() - r.at.z, dy = p.getY() - r.at.y;
			if (dx * dx + dz * dz <= r.radius * r.radius && dy > -2 && dy < 3.5 && hurt(p, r.damage, r.kind)) {
				push(p, dx, dz, 0.5, 0.6);
			}
		}
	}

	private void wave(DragonKind kind, int delay) {
		waves.add(new Wave(kind, clock + delay));
	}

	private void waves() {
		waves.removeIf(w -> {
			if (clock < w.from) {
				return false;
			}
			if (clock == w.from) {
				sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 6, 0.5f);
			}
			w.radius += 0.62;
			int points = (int) (w.radius * 4);
			for (int i = 0; i < points; i++) {
				double a = Mth.TWO_PI * (i + 0.5 * (clock % 2)) / points;
				Vec3 at = center.add(Math.cos(a) * w.radius, 0.3, Math.sin(a) * w.radius);
				fling(i % 5 == 0 ? new DustParticleOptions(w.kind.hot, 2) : ElderDragon.puff(i % 5 == 1 ? w.kind.deep : w.kind.color, 1), at, Math.cos(a), 0.35, Math.sin(a), 0.22);
			}
			for (ServerPlayer p : players()) {
				double dx = p.getX() - center.x, dz = p.getZ() - center.z;
				if (Math.abs(Math.hypot(dx, dz) - w.radius) < 0.8 && Math.abs(p.getY() - center.y) < 0.6 && w.hit.add(p.getUUID()) && hurt(p, 10, w.kind)) {
					push(p, dx, dz, 1, 0.5);
				}
			}
			return w.radius > ElderLair.RADIUS;
		});
	}

	// --- Blows ---

	private boolean hurt(ServerPlayer p, float damage, DragonKind kind) {
		if (p.hurtServer(level, level.damageSources().source(WRATH, dragon), damage * power())) {
			kind.touch(level, p, dragon);
			return true;
		}
		return false;
	}

	/** What is left of a blow on the dragon. */
	float through(DamageSource source, float damage) {
		if (over || mood == Mood.WAKES) {
			return 0;
		}
		if (!(source.getEntity() instanceof ServerPlayer player)) {
			return damage * 0.1f;
		}
		if (player.isCreative()) {
			return damage;
		}
		if (!here(player)) {
			return 0;
		}
		fighters.add(player.getUUID());
		// Minecraft lets a mob take only two blows a second, no matter from how many players. Here everyone's blows count.
		long now = level.getGameTime();
		Long last = struck.get(player.getUUID());
		if (last == null || now - last >= 10) {
			dragon.damageCooldownTime = Math.min(dragon.damageCooldownTime, 10);
			struck.put(player.getUUID(), now);
		}
		SkillData data = Skills.data(player);
		int need = ElderConfig.INSTANCE.hideStrength;
		float skill = need <= 1 || !SkillsConfig.INSTANCE.skills ? 1 : UNSKILLED + (1 - UNSKILLED) * Math.min(1, data.bestLevel(MountDemand.bestWeapon(data)) / (float) need);
		if (skill < 0.6f) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.glances").withStyle(ChatFormatting.GRAY), true);
		}
		damage *= skill * (dragon.isFlying() ? IN_THE_AIR : 1) * (source.is(DamageTypeTags.IS_EXPLOSION) ? 0.4f : 1);
		ElderConfig c = ElderConfig.INSTANCE;
		return Math.min(MOST_PER_BLOW, damage / ((c.toughness + c.toughnessPerPlayer * (group - 1)) * (1 + c.rematchToughness * harder()) * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1)));
	}

	// --- The end ---

	private void stop() {
		over = true;
		rings.clear();
		waves.clear();
		bar.removeAllPlayers();
		dragon.fight = null;
		dragon.setTarget(null);
		dragon.setStage(-1);
		dragon.setHealth(dragon.getMaxHealth());
	}

	/** Nobody is left: it lies down again. */
	private void lose() {
		stop();
		Component text = Component.translatable("livingseasons.elder.lost").withStyle(ChatFormatting.GRAY);
		for (UUID id : fighters) {
			if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) {
				p.sendSystemMessage(text);
			}
		}
		dragon.goHome();
	}

	/**
	 * Beaten: it bows, and everyone who fought has an elder dragon of their own from now on. The one that woke up follows
	 * whoever woke it, more come down for the others, and after a while a wild one sleeps in the lair again. For those who
	 * have one already there are scales, once a week.
	 */
	void win() {
		stop();
		MinecraftServer server = level.getServer();
		ElderStory.State state = ElderStory.state(server);
		boolean first = state.friends().isEmpty();
		List<ServerPlayer> winners = new ArrayList<>();
		List<ServerPlayer> fresh = new ArrayList<>();
		Map<UUID, CompoundTag> about = new HashMap<>();
		long again = ElderStory.nextRematch(server);
		for (UUID id : fighters) {
			if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) {
				winners.add(p);
				if (!state.friends().contains(id)) {
					fresh.add(p);
				}
			}
			CompoundTag tag = net.livingseasons.together.Company.won(new CompoundTag(), fighters.size());
			ElderStory.Mount mount = state.mount(id);
			if (!state.friends().contains(id)) {
				state = state.friend(id).mount(id, mount.wonFirst(again));
			} else if (ElderStory.untilRematch(server, id) == 0) {
				mount = mount.won(again);
				state = state.mount(id, mount);
				tag.putInt(REMATCH, mount.wins());
			} else {
				tag.putInt(REMATCH, 0); // only helped the others
			}
			about.put(id, tag);
		}
		ElderStory.remember(server, state.beaten(server.overworld().getGameTime() + ElderConfig.INSTANCE.healMinutes * 1200L));
		roar(List.of());
		sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 8, 0.7f);
		ServerPlayer rider = fresh.stream().filter(p -> p.getUUID().equals(waker)).findFirst().orElse(fresh.isEmpty() ? null : fresh.getFirst());
		if (rider == null) {
			// They all have one already: it bows, and is gone.
			for (int i = 0; i < 160; i++) {
				double a = random.nextDouble() * Mth.TWO_PI;
				fling(ElderDragon.puff(ElderDragon.color(i / 160f), 2.4f), dragon.position().add(4 * random.nextGaussian(), 5 * random.nextDouble(), 4 * random.nextGaussian()), 0.3 * Math.cos(a), 1, 0.3 * Math.sin(a), 0.9);
			}
			dragon.discard();
		} else {
			ElderStory.give(dragon, rider);
			dragon.setOrderedToSit(true);
			fresh.remove(rider);
			arrive(fresh.stream().filter(p -> p.level() == level && p.isAlive() && here(p)).toList());
		}
		MutableComponent names = Component.empty();
		for (int i = 0; i < winners.size(); i++) {
			names.append(i == 0 ? "" : ", ").append(winners.get(i).getDisplayName());
		}
		about.forEach((id, tag) -> Owed.pay(server, id, "elder_dragon", tag));
		if (!winners.isEmpty()) {
			server.getPlayerList().broadcastSystemMessage(Component.translatable(first ? "livingseasons.elder.won.first" : rider == null ? "livingseasons.elder.won.again" : "livingseasons.elder.won", names).withStyle(ChatFormatting.GOLD), false);
		}
	}

	/** The dragons of the other winners come down around the arena. Whoever is not here now can call theirs. */
	private void arrive(List<ServerPlayer> others) {
		for (int i = 0; i < others.size(); i++) {
			double a = Mth.TWO_PI * (i + 0.5) / others.size();
			Vec3 at = center.add(Math.cos(a) * ORBIT, 20, Math.sin(a) * ORBIT);
			ElderStory.bringOwn(others.get(i), at, (float) (a * Mth.RAD_TO_DEG) + 90);
		}
	}

	static void reward(ServerPlayer player, CompoundTag about) {
		if (about.contains(REMATCH)) {
			rematch(player, about.getIntOr(REMATCH, 0));
			return;
		}
		player.getInventory().placeItemBackInInventory(new ItemStack(ElderItems.HORN), Prediction.SERVER_ONLY);
		player.sendSystemMessage(Component.translatable("livingseasons.elder.friend").withStyle(ChatFormatting.LIGHT_PURPLE));
		DragonSpoils.reward(player, 3);
		DragonSpoils.rewardElder(player);
		if (RuneConfig.INSTANCE.runes) {
			for (int i = 0; i < 4; i++) {
				Holder<Enchantment> rune = RuneDrops.random(player.level(), true, player.getRandom());
				if (rune != null) {
					player.getInventory().placeItemBackInInventory(Carving.stack(rune, true, 1), Prediction.SERVER_ONLY);
				}
			}
		}
		if (SkillsConfig.INSTANCE.skills) {
			Skills.addXp(player, MountDemand.bestWeapon(Skills.data(player)), 2000);
			Skills.addXp(player, Skill.TOUGHNESS, 2000);
		}
		tellStronger(player);
		Deeds.event(player, "elder", "won", 1);
	}

	/** For someone who has beaten it before. No wins means that their week is not over yet. */
	private static void rematch(ServerPlayer player, int wins) {
		if (wins == 0) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.rematch.helped").withStyle(ChatFormatting.GRAY));
			return;
		}
		DragonSpoils.rewardElder(player);
		int days = ElderConfig.INSTANCE.rematchDays;
		player.sendSystemMessage((days > 0 ? Component.translatable("livingseasons.elder.rematch.won", wins, days) : Component.translatable("livingseasons.elder.rematch.won.now", wins)).withStyle(ChatFormatting.LIGHT_PURPLE));
		if (SkillsConfig.INSTANCE.skills) {
			Skills.addXp(player, MountDemand.bestWeapon(Skills.data(player)), 1000);
			Skills.addXp(player, Skill.TOUGHNESS, 1000);
		}
		tellStronger(player);
		Deeds.event(player, "elder", "again", 1);
	}

	/** Out in the world its fall is felt. */
	private static void tellStronger(ServerPlayer player) {
		int most = Danger.feltBy(player, Danger.MAX);
		if (most > Danger.MAX) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.stronger", Danger.roman(most)).withStyle(ChatFormatting.DARK_PURPLE));
		}
	}

	/** It was taken out of the world while it fought. */
	void abandon() {
		bar.removeAllPlayers();
		over = true;
	}

	// --- Helpers ---

	private void bar(List<ServerPlayer> players) {
		boolean alpha = stage == STAGES - 1;
		MutableComponent name = dragon.getDisplayName().copy().append(" · ").append(alpha ? Component.translatable("livingseasons.elder.alpha").withColor(0xffd27a) : DragonKind.of(stage).title());
		if (round > 0) {
			name.append(" · ").append(Component.translatable("livingseasons.elder.rematch", round));
		}
		bar.setName(name);
		bar.setProgress(Math.clamp(dragon.getHealth() / dragon.getMaxHealth(), 0f, 1f));
		bar.setColor(alpha ? BossEvent.BossBarColor.WHITE : switch (DragonKind.of(stage)) {
			case VOID -> BossEvent.BossBarColor.PURPLE;
			case EMBER -> BossEvent.BossBarColor.RED;
			case FROST, TIDE -> BossEvent.BossBarColor.BLUE;
			case BLOOM -> BossEvent.BossBarColor.PINK;
			case SUN -> BossEvent.BossBarColor.YELLOW;
			case SOUL -> BossEvent.BossBarColor.GREEN;
		});
		for (ServerPlayer p : List.copyOf(bar.getPlayers())) {
			if (!players.contains(p)) {
				bar.removePlayer(p);
			}
		}
		players.forEach(bar::addPlayer);
	}

	private static void say(List<ServerPlayer> players, Component text) {
		players.forEach(p -> p.sendSystemMessage(text, true));
	}

	private void sound(SoundEvent sound, float volume, float pitch) {
		level.playSound(null, dragon.getX(), dragon.getY(), dragon.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
	}

	private static void push(ServerPlayer p, double dx, double dz, double out, double up) {
		double d = Math.max(0.1, Math.hypot(dx, dz));
		p.push(dx / d * out, up, dz / d * out);
		p.connection.send(new ClientboundSetEntityMotionPacket(p)); // a player moves on its own side
	}

	private void circle(Vec3 at, double radius, int points, ParticleOptions particle) {
		for (int i = 0; i < points; i++) {
			double a = Mth.TWO_PI * i / points;
			send(particle, at.add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius), 1, 0, 0);
		}
	}

	private void send(ParticleOptions particle, Vec3 at, int count, double wide, double speed) {
		level.sendParticles(particle, true, true, at.x, at.y, at.z, count, wide, wide * 0.5, wide, speed);
	}

	/** One particle that flies this way. */
	private void fling(ParticleOptions particle, Vec3 at, double x, double y, double z, double speed) {
		level.sendParticles(particle, true, true, at.x, at.y, at.z, 0, x, y, z, speed);
	}
}
