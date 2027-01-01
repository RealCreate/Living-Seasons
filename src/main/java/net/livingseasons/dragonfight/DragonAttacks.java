package net.livingseasons.dragonfight;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What the dragon does beyond Minecraft's own attacks. Each one can be seen coming and avoided:
 * <ul>
 * <li>a void strike: a ring closes on the ground under a player, then the ground bursts. Step out of it.</li>
 * <li>a gust: a wave runs over the ground from the perched dragon. Jump over it.</li>
 * <li>a volley of fireballs, from the second stage on.</li>
 * <li>a charge at a player, from the second stage on in a group, in the last stage always.</li>
 * <li>phantoms that come with every new stage.</li>
 * </ul>
 */
final class DragonAttacks {
	/** Armor does not help, Protection does: otherwise good armor would make the fight easy. */
	static final ResourceKey<DamageType> VOID_STRIKE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("void_strike"));
	private static final int VOID_COLOR = 0xB03CFF, WARNING_COLOR = 0xFF4FD8;
	static final double STRIKE_RADIUS = 2.6;
	private static final float STRIKE_DAMAGE = 9f, GUST_DAMAGE = 6f;
	private static final double GUST_SPEED = 0.55, GUST_REACH = 18;
	private static final double REACH = 128;
	private static final String BROOD = "livingseasons.dragon_brood";

	/** A ring on the ground that bursts when its time is up, and may be followed by another under the same player. */
	private static final class Strike {
		final EnderDragon dragon;
		final UUID player;
		final Vec3 at;
		final int warning;
		final int more;
		int age;

		Strike(EnderDragon dragon, ServerPlayer player, int warning, int more) {
			this.dragon = dragon;
			this.player = player.getUUID();
			this.at = ground((ServerLevel) dragon.level(), player);
			this.warning = warning;
			this.more = more;
		}
	}

	private static final class Gust {
		final EnderDragon dragon;
		final Vec3 center;
		final Set<UUID> hit = new HashSet<>();
		double radius = 3;

		Gust(EnderDragon dragon) {
			this.dragon = dragon;
			this.center = dragon.position();
		}
	}

	private record Beam(EndCrystal crystal, long until) {
	}

	private static final List<Strike> STRIKES = new ArrayList<>();
	private static final List<Gust> GUSTS = new ArrayList<>();
	private static final List<Beam> BEAMS = new ArrayList<>();

	private DragonAttacks() {
	}

	static void clear() {
		STRIKES.clear();
		GUSTS.clear();
		BEAMS.clear();
	}

	static void tick(EnderDragon dragon, DragonState state, List<ServerPlayer> players) {
		ServerLevel level = (ServerLevel) dragon.level();
		strikes(level);
		gusts(level);
		BEAMS.removeIf(b -> {
			boolean over = b.crystal.isRemoved() || level.getGameTime() > b.until;
			if (over) {
				b.crystal.setBeamTarget(null);
			}
			return over;
		});
		List<ServerPlayer> near = new ArrayList<>(players.stream().filter(p -> p.distanceToSqr(dragon) < REACH * REACH).toList());
		if (near.isEmpty()) {
			return;
		}
		RandomSource random = dragon.getRandom();
		DragonPhaseInstance phase = dragon.getPhaseManager().getCurrentPhase();
		Util.shuffle(near, random);
		if (--state.nextStrike <= 0) {
			state.nextStrike = Math.max(60, 190 - 45 * state.stage - 8 * state.rank) + random.nextInt(30);
			int targets = Math.min(near.size(), 1 + (state.group - 1 + state.stage) / 2);
			for (ServerPlayer p : near.subList(0, targets)) {
				strike(dragon, p, 32 - 4 * state.stage, state.stage);
			}
		}
		boolean circling = phase.getPhase() == EnderDragonPhase.HOLDING_PATTERN;
		if (state.stage > 0 && circling && --state.nextVolley <= 0) {
			ServerPlayer target = near.stream().filter(p -> p.distanceToSqr(dragon) < 80 * 80 && dragon.hasLineOfSight(p)).findFirst().orElse(null);
			if (target != null) {
				state.nextVolley = 240 - 60 * state.stage + random.nextInt(60);
				volley(dragon, target, 1 + 2 * state.stage);
			}
		}
		if ((state.stage == DragonFights.STAGES - 1 || state.stage > 0 && state.group > 1) && circling && --state.nextCharge <= 0) {
			state.nextCharge = 220 + random.nextInt(80);
			dragon.getPhaseManager().setPhase(EnderDragonPhase.CHARGING_PLAYER);
			dragon.getPhaseManager().getPhase(EnderDragonPhase.CHARGING_PLAYER).setTarget(near.getFirst().position());
			level.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 10f, 1.3f);
		}
		if (!phase.isSitting()) {
			state.nextGust = 50;
		} else if (--state.nextGust <= 0) {
			state.nextGust = 110 - 20 * state.stage;
			gust(dragon);
		}
	}

	// --- Void strikes ---

	static void strike(EnderDragon dragon, ServerPlayer player, int warning, int more) {
		Strike strike = new Strike(dragon, player, warning, more);
		STRIKES.add(strike);
		dragon.level().playSound(null, BlockPos.containing(strike.at), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 1.5f, 0.6f);
	}

	/** The ground under a player, or the player's own place in the air when the ground is far. */
	private static Vec3 ground(ServerLevel level, ServerPlayer player) {
		Vec3 feet = player.position().add(0, 0.2, 0);
		HitResult hit = level.clip(new ClipContext(feet, feet.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		return hit.getType() == HitResult.Type.MISS ? player.position() : hit.getLocation();
	}

	private static void strikes(ServerLevel level) {
		List<Strike> next = new ArrayList<>();
		for (Iterator<Strike> it = STRIKES.iterator(); it.hasNext(); ) {
			Strike s = it.next();
			if (s.dragon.level() != level) {
				continue;
			}
			if (s.dragon.isRemoved()) {
				it.remove();
				continue;
			}
			if (s.age++ < s.warning) {
				if (s.age % 3 == 1) {
					float left = 1f - s.age / (float) s.warning;
					ring(level, s.at, STRIKE_RADIUS, 26, new DustParticleOptions(VOID_COLOR, 1.6f));
					ring(level, s.at, STRIKE_RADIUS * left, 16, new DustParticleOptions(WARNING_COLOR, 1.2f));
				}
				continue;
			}
			it.remove();
			burst(level, s);
			if (s.more > 0 && level.getServer().getPlayerList().getPlayer(s.player) instanceof ServerPlayer p && p.level() == level && DragonFights.fights(p)) {
				next.add(new Strike(s.dragon, p, Math.max(18, s.warning - 4), s.more - 1));
			}
		}
		STRIKES.addAll(next);
	}

	private static void burst(ServerLevel level, Strike s) {
		send(level, PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1f), s.at.add(0, 0.3, 0), 60, 1.2, 0.2, 0.08);
		send(level, ParticleTypes.REVERSE_PORTAL, s.at.add(0, 1.5, 0), 70, 0.9, 1.3, 0.05);
		send(level, ParticleTypes.EXPLOSION, s.at.add(0, 0.5, 0), 3, 0.8, 0.2, 0);
		level.playSound(null, BlockPos.containing(s.at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2f, 1.3f);
		for (ServerPlayer p : level.getPlayers(DragonFights::fights)) {
			double dx = p.getX() - s.at.x, dz = p.getZ() - s.at.z, dy = p.getY() - s.at.y;
			if (dx * dx + dz * dz <= STRIKE_RADIUS * STRIKE_RADIUS && dy > -2 && dy < 3) {
				if (p.hurtServer(level, level.damageSources().source(VOID_STRIKE, s.dragon), STRIKE_DAMAGE)) {
					push(p, dx, dz, 0.4, 0.7);
				}
			}
		}
	}

	// --- Gusts ---

	static void gust(EnderDragon dragon) {
		GUSTS.add(new Gust(dragon));
		dragon.level().playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 8f, 0.5f);
	}

	private static void gusts(ServerLevel level) {
		for (Iterator<Gust> it = GUSTS.iterator(); it.hasNext(); ) {
			Gust g = it.next();
			if (g.dragon.level() != level) {
				continue;
			}
			g.radius += GUST_SPEED;
			if (g.radius > GUST_REACH || g.dragon.isRemoved()) {
				it.remove();
				continue;
			}
			int points = (int) (g.radius * 7);
			ParticleOptions dust = new DustParticleOptions(VOID_COLOR, 2f);
			for (int i = 0; i < points; i++) {
				double a = Math.PI * 2 * i / points;
				double x = g.center.x + Math.cos(a) * g.radius, z = g.center.z + Math.sin(a) * g.radius;
				send(level, i % 4 == 0 ? ParticleTypes.CLOUD : dust, new Vec3(x, surface(level, x, z) + 0.15 + 0.3 * (i % 3), z), 1, 0, 0, 0);
			}
			for (ServerPlayer p : level.getPlayers(DragonFights::fights)) {
				double dx = p.getX() - g.center.x, dz = p.getZ() - g.center.z;
				if (Math.abs(Math.sqrt(dx * dx + dz * dz) - g.radius) < 0.7 && Math.abs(p.getY() - surface(level, p.getX(), p.getZ())) < 0.4 && g.hit.add(p.getUUID())
					&& p.hurtServer(level, level.damageSources().mobAttack(g.dragon), GUST_DAMAGE)) {
					push(p, dx, dz, 1.3, 0.45);
				}
			}
		}
	}

	private static double surface(ServerLevel level, double x, double z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
	}

	// --- Fireballs, phantoms and the roar ---

	static void volley(EnderDragon dragon, ServerPlayer target, int count) {
		ServerLevel level = (ServerLevel) dragon.level();
		Vec3 from = new Vec3(dragon.head.getX(), dragon.head.getY(0.5) + 0.5, dragon.head.getZ());
		Vec3 aim = new Vec3(target.getX(), target.getY(0.5), target.getZ()).subtract(from).normalize();
		level.levelEvent(null, 1017, dragon.blockPosition(), 0);
		for (int i = 0; i < count; i++) {
			Vec3 way = aim.yRot((float) Math.toRadians(7 * (i - (count - 1) / 2.0)));
			DragonFireball ball = new DragonFireball(level, dragon, way);
			ball.snapTo(from.x, from.y, from.z, 0f, 0f);
			level.addFreshEntity(ball);
		}
	}

	/** The start of a stage: everyone close is thrown back, and phantoms come. */
	static void roar(EnderDragon dragon, DragonState state, List<ServerPlayer> players) {
		ServerLevel level = (ServerLevel) dragon.level();
		level.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 16f, 0.5f);
		send(level, ParticleTypes.SONIC_BOOM, dragon.position().add(0, 2, 0), 1, 0, 0, 0);
		for (ServerPlayer p : players) {
			if (p.distanceToSqr(dragon) < 24 * 24) {
				push(p, p.getX() - dragon.getX(), p.getZ() - dragon.getZ(), 1.6, 0.5);
			}
		}
		if (players.isEmpty()) {
			return;
		}
		for (int i = 0; i < 1 + state.group; i++) {
			ServerPlayer target = players.get(i % players.size());
			Phantom phantom = EntityTypes.PHANTOM.create(level, EntitySpawnReason.EVENT);
			if (phantom != null) {
				BlockPos pos = target.blockPosition().offset(dragon.getRandom().nextInt(17) - 8, 18 + dragon.getRandom().nextInt(6), dragon.getRandom().nextInt(17) - 8);
				phantom.snapTo(pos, 0f, 0f);
				phantom.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);
				phantom.setPhantomSize(1 + state.stage);
				phantom.setPersistenceRequired();
				phantom.addTag(BROOD);
				phantom.setTarget(target);
				level.addFreshEntity(phantom);
			}
		}
	}

	/** Shows a beam from a crystal for a few seconds. */
	static void beam(EndCrystal crystal, BlockPos target) {
		crystal.setBeamTarget(target);
		BEAMS.add(new Beam(crystal, crystal.level().getGameTime() + 100));
	}

	/** The phantoms that it called. */
	static List<Phantom> brood(ServerLevel level) {
		return level.getEntitiesOfClass(Phantom.class, new AABB(-200, level.getMinY(), -200, 200, level.getMaxY(), 200), p -> p.isAlive() && p.entityTags().contains(BROOD));
	}

	/** The dragon is dead, and with it goes everything it called. */
	static void end(ServerLevel level) {
		STRIKES.clear();
		GUSTS.clear();
		BEAMS.forEach(b -> b.crystal.setBeamTarget(null));
		BEAMS.clear();
		for (Phantom p : brood(level)) {
			send(level, ParticleTypes.POOF, p.position(), 12, 0.5, 0.3, 0.02);
			p.discard();
		}
	}

	// --- Helpers ---

	private static void push(ServerPlayer p, double dx, double dz, double out, double up) {
		double d = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
		p.push(dx / d * out, up, dz / d * out);
		p.connection.send(new ClientboundSetEntityMotionPacket(p)); // a player moves on its own side
	}

	private static void ring(ServerLevel level, Vec3 at, double radius, int points, ParticleOptions particle) {
		for (int i = 0; i < points; i++) {
			double a = Math.PI * 2 * i / points;
			send(level, particle, at.add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius), 1, 0, 0, 0);
		}
	}

	private static void send(ServerLevel level, ParticleOptions particle, Vec3 at, int count, double wide, double high, double speed) {
		level.sendParticles(particle, true, true, at.x, at.y, at.z, count, wide, high, wide, speed);
	}
}
