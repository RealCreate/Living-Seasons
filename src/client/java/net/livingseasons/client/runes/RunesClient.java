package net.livingseasons.client.runes;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.book.MapPages;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.runes.RunestoneBlockEntity;
import net.livingseasons.runes.Runestones;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** The light, the sparks and the map of runestones. */
public final class RunesClient {
	private static final int CAST_TICKS = 45;
	/** Players who are about to leave: entity id to ticks so far. */
	private static final Map<Integer, Integer> LEAVING = new HashMap<>();
	private static final int SWIRL_TICKS = 32;
	/** So long a swirl waits at most until the land around it can be seen. */
	private static final int PATIENCE = 100;
	private static final List<Swirl> SWIRLS = new ArrayList<>();

	/** Runes that shoot up where someone vanished, or wind down where someone appears. */
	private static final class Swirl {
		final Vec3 at;
		final double wide;
		final boolean up;
		int waited;
		int tick;

		Swirl(Vec3 at, double wide, boolean up) {
			this.at = at;
			this.wide = wide;
			this.up = up;
		}
	}

	private RunesClient() {
	}

	public static void init() {
		BlockEntityRenderers.register((WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, Runestones.BLOCK_ENTITY, context -> new RunestoneRenderer());
		Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, LivingSeasons.id("season"), SeasonLight.CODEC);
		ParticleProviderRegistry.getInstance().register(Runestones.RUNE, sprites -> new RuneParticle.Provider(sprites, false));
		ParticleProviderRegistry.getInstance().register(Runestones.MOTE, sprites -> new RuneParticle.Provider(sprites, true));
		RunestoneBlockEntity.ambience = RunesClient::ambience;
		ClientPlayNetworking.registerGlobalReceiver(RunePayloads.OpenMap.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			if (payload.from().equals(RunePayloads.BOOK)) {
				MapPages.stones(payload);
			} else if (ClientCompat.screen(mc) instanceof TravelMapScreen map) {
				map.refresh(payload);
			} else if (ClientCompat.screen(mc) == null) {
				ClientCompat.setScreen(mc, new TravelMapScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RunePayloads.Land.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) instanceof TravelMapScreen map) {
				map.land(payload);
			} else if (ClientCompat.screen(context.client()) instanceof OpenBook) {
				MapPages.land(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RunePayloads.Effect.TYPE, (payload, context) -> show(payload));
		ClientTickEvents.END_CLIENT_TICK.register(RunesClient::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			LEAVING.clear();
			SWIRLS.clear();
		});
	}

	static boolean isAwake(RunestoneBlockEntity stone) {
		Player player = Minecraft.getInstance().player;
		return player != null && stone.stone() != null && Runestones.woken(player).contains(stone.stone());
	}

	// --- Sparks ---

	private static ParticleOptions glowing(ParticleType<ColorParticleOption> type) {
		return ColorParticleOption.create(type, SeasonLight.color(ThreadLocalRandom.current().nextInt(3)));
	}

	/** What drifts around a stone in this season. */
	private static ParticleOptions seasonal() {
		return switch (SeasonClock.season()) {
			case SPRING -> ParticleTypes.CHERRY_LEAVES;
			case SUMMER -> ParticleTypes.FIREFLY;
			case FALL -> ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFFD06A24);
			case WINTER -> ParticleTypes.SNOWFLAKE;
		};
	}

	/** Every tick, for every stone around. */
	private static void ambience(RunestoneBlockEntity stone) {
		if (!(stone.getLevel() instanceof ClientLevel level)) {
			return;
		}
		Player player = Minecraft.getInstance().player;
		boolean awake = isAwake(stone);
		stone.lastGlow = stone.glow;
		stone.glow = awake ? Math.min(1f, stone.glow + 0.04f) : Math.max(0f, stone.glow - 0.04f);
		if (player == null) {
			return;
		}
		RandomSource random = level.getRandom();
		BlockPos pos = stone.getBlockPos();
		double away = player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
		if (away > 32 * 32) {
			return;
		}
		boolean close = away < 6 * 6;
		RuneKind kind = stone.kind();
		int every = (awake ? close ? 4 : 9 : 40) * (kind == RuneKind.WAYSHRINE ? 2 : 1) / (kind == RuneKind.GREAT ? 2 : 1);
		if (random.nextInt(Math.max(1, every)) == 0) {
			// Out of one of the four sides, at any height.
			double angle = random.nextInt(4) * Math.PI / 2 + (random.nextDouble() - 0.5) * 1.1;
			double out = kind == RuneKind.GREAT ? 0.75 : kind == RuneKind.WAYSHRINE ? 0.4 : 0.55;
			double tall = kind == RuneKind.WAYSHRINE ? 1.3 : kind.height;
			level.addParticle(glowing(random.nextInt(3) == 0 ? Runestones.RUNE : Runestones.MOTE), pos.getX() + 0.5 + Math.cos(angle) * out,
				pos.getY() + 0.3 + random.nextDouble() * tall * 0.8, pos.getZ() + 0.5 + Math.sin(angle) * out,
				Math.cos(angle) * 0.004, 0.012 + random.nextDouble() * 0.012, Math.sin(angle) * 0.004);
		}
		if (awake && random.nextInt(close ? 30 : 70) == 0) {
			level.addParticle(seasonal(), pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 2.4, pos.getY() + 0.8 + random.nextDouble() * kind.height,
				pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 2.4, 0, SeasonClock.season() == Season.SUMMER ? 0.02 : 0, 0);
		}
	}

	private static void show(RunePayloads.Effect effect) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 at = effect.at();
		switch (effect.show()) {
			case WAKE -> {
				// Rings that run out over the ground, and a pillar of runes that winds up around the stone.
				for (int i = 0; i < 72; i++) {
					double a = i * Math.PI * 2 / 72;
					level.addParticle(glowing(Runestones.MOTE), at.x + Math.cos(a) * 0.7, at.y + 0.15, at.z + Math.sin(a) * 0.7, Math.cos(a) * 0.16, 0.005, Math.sin(a) * 0.16);
				}
				for (int i = 0; i < 90; i++) {
					double t = i / 90.0;
					double a = t * Math.PI * 7;
					double r = 0.95 - t * 0.35;
					level.addParticle(glowing(i % 2 == 0 ? Runestones.RUNE : Runestones.MOTE), at.x + Math.cos(a) * r, at.y + t * (effect.height() + 0.6), at.z + Math.sin(a) * r,
						-Math.sin(a) * 0.05, 0.02 + t * 0.07, Math.cos(a) * 0.05);
				}
				for (int i = 0; i < 24; i++) {
					level.addParticle(seasonal(), at.x + random.nextGaussian() * 0.8, at.y + effect.height() + random.nextDouble() * 0.8, at.z + random.nextGaussian() * 0.8,
						random.nextGaussian() * 0.03, 0.03, random.nextGaussian() * 0.03);
				}
			}
			case DEPART -> LEAVING.put(effect.entity(), 0);
			case STOP -> LEAVING.remove(effect.entity());
			case ARRIVE -> {
				boolean up = effect.height() == RunePayloads.Effect.VANISHED;
				LEAVING.remove(effect.entity());
				SWIRLS.add(new Swirl(at, wide(level.getEntity(effect.entity())), up));
			}
		}
	}

	/** How much wider than around a player the swirl has to be, for someone who rides. */
	private static double wide(@Nullable Entity who) {
		return who == null ? 1 : Math.clamp(who.getRootVehicle().getBbWidth() * 0.9, 1.0, 6.0);
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.isPaused()) {
			return;
		}
		leaving(mc.level);
		// Not behind the screen that covers a long trip.
		if (!(ClientCompat.screen(mc) instanceof LevelLoadingScreen)) {
			SWIRLS.removeIf(swirl -> isInSight(mc, swirl) && swirl(mc.level, swirl));
		}
	}

	/** Two dense strands of runes climb around whoever is about to leave, tighter and faster until they are gone. */
	private static void leaving(ClientLevel level) {
		for (Iterator<Map.Entry<Integer, Integer>> it = LEAVING.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Integer, Integer> entry = it.next();
			int tick = entry.getValue();
			Entity who = level.getEntity(entry.getKey());
			if (who == null || tick > CAST_TICKS) {
				it.remove();
				continue;
			}
			entry.setValue(tick + 1);
			float t = tick / (float) CAST_TICKS;
			double wide = wide(who);
			double ground = who.getRootVehicle().getY();
			for (int i = 0; i < 10; i++) {
				// Spread over the whole height of a strand, so that the player stands in the middle of them from the start.
				double climb = (i * 0.2 + tick * (0.02 + t * 0.03)) % 1;
				double a = i % 2 * Math.PI + climb * Math.PI * 2 + tick * (0.14 + t * 0.2);
				double r = (1.3 - t * 0.5) * wide;
				level.addParticle(glowing((i + tick) % 4 == 0 ? Runestones.RUNE : Runestones.MOTE), who.getX() + Math.cos(a) * r, ground + climb * 2.3 * Math.sqrt(wide),
					who.getZ() + Math.sin(a) * r, -Math.sin(a) * 0.05, 0.02 + t * 0.08, Math.cos(a) * 0.05);
			}
			// A ring on the ground.
			for (int i = 0; i < 3; i++) {
				double a = (tick * 3 + i) * 2.4;
				level.addParticle(glowing(Runestones.MOTE), who.getX() + Math.cos(a) * 1.3 * wide, ground + 0.08, who.getZ() + Math.sin(a) * 1.3 * wide, 0, 0.004, 0);
			}
		}
	}

	/** After a long trip the land appears a moment later than the player. */
	private static boolean isInSight(Minecraft mc, Swirl swirl) {
		return swirl.up || swirl.tick > 0 || ++swirl.waited > PATIENCE || mc.levelRenderer.isSectionCompiledAndVisible(BlockPos.containing(swirl.at).below(), 0L);
	}

	/** One tick of a swirl. Returns true when it is over. */
	private static boolean swirl(ClientLevel level, Swirl swirl) {
		RandomSource random = level.getRandom();
		double tall = 4.2 * Math.sqrt(swirl.wide);
		// Several steps in each tick, so that a strand is a line and not a row of dots.
		for (int step = 0; step < 5; step++) {
			double t = (swirl.tick + step / 5.0) / SWIRL_TICKS;
			// Up: from the ground, faster and closer together. Down: from the sky, wider and slower to the ground.
			double y = swirl.up ? t * t * tall : (1 - t) * (1 - t) * tall;
			double r = (swirl.up ? 1.0 - t * 0.7 : 0.3 + t * 0.9) * swirl.wide;
			for (int strand = 0; strand < 4; strand++) {
				double a = strand * Math.PI / 2 + (swirl.up ? t : -t) * Math.PI * 4;
				double turn = swirl.up ? 0.04 : -0.04;
				level.addParticle(glowing(step == 0 && (swirl.tick + strand) % 2 == 0 ? Runestones.RUNE : Runestones.MOTE), swirl.at.x + Math.cos(a) * r, swirl.at.y + 0.1 + y,
					swirl.at.z + Math.sin(a) * r, -Math.sin(a) * turn, swirl.up ? 0.05 + t * 0.1 : -0.045 * (1 - t), Math.cos(a) * turn);
			}
		}
		if (++swirl.tick < SWIRL_TICKS) {
			return false;
		}
		if (!swirl.up) {
			// It lands: a ring runs out over the ground, with something of the season.
			for (int i = 0; i < 72; i++) {
				double a = i * Math.PI * 2 / 72;
				level.addParticle(glowing(i % 6 == 0 ? Runestones.RUNE : Runestones.MOTE), swirl.at.x + Math.cos(a) * 1.1 * swirl.wide, swirl.at.y + 0.12, swirl.at.z + Math.sin(a) * 1.1 * swirl.wide,
					Math.cos(a) * 0.12, 0.006, Math.sin(a) * 0.12);
			}
			for (int i = 0; i < 14; i++) {
				level.addParticle(seasonal(), swirl.at.x + random.nextGaussian() * 0.8 * swirl.wide, swirl.at.y + 1 + random.nextDouble() * 1.4, swirl.at.z + random.nextGaussian() * 0.8 * swirl.wide, 0, 0.02, 0);
			}
		}
		return true;
	}
}
