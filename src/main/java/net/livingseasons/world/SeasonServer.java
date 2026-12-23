package net.livingseasons.world;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.net.SeasonSyncPayload;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.season.SeasonData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Server side heartbeat: advances the year, drives wind and seasonal weather, blizzards, syncing. */
public final class SeasonServer {
	private SeasonServer() {
	}

	public static final AttachmentType<SeasonData> SEASON_DATA = AttachmentRegistry.create(LivingSeasons.id("season"),
		b -> b.persistent(SeasonData.CODEC).initializer(SeasonData::new));
	public static final AttachmentType<Integer> CHUNK_STAMP = AttachmentRegistry.create(LivingSeasons.id("season_stamp"),
		b -> b.persistent(Codec.INT));

	/** Set once a chunk is known to be free of the raised water that floods left behind up to version 1.3.0. */
	public static final AttachmentType<Boolean> FLOOD_CHECKED = AttachmentRegistry.create(LivingSeasons.id("flood_checked"),
		b -> b.persistent(Codec.BOOL));

	/** Players currently caught in a blizzard (hunger drains twice as fast). */
	private static final Set<UUID> IN_BLIZZARD = new HashSet<>();

	public static void init() {
	}

	public static SeasonData data(ServerLevel level) {
		ServerLevel overworld = level.getServer().overworld();
		return overworld.getAttachedOrCreate(SEASON_DATA);
	}

	public static boolean isInBlizzard(ServerPlayer player) {
		return IN_BLIZZARD.contains(player.getUUID());
	}

	public static void onServerStopped() {
		IN_BLIZZARD.clear();
		Avalanches.clear();
		CatchUp.clear();
		FloodRepair.clear();
		Climate.clearRivers(false);
		SeasonClock.setActive(false);
	}

	/** Called at the end of each overworld tick. */
	public static void tickOverworld(ServerLevel level) {
		SeasonClock.markServerThread();
		SeasonData data = level.getAttachedOrCreate(SEASON_DATA);
		RandomSource random = level.getRandom();

		// Advance the year with the day/night clock, so sleeping and time skips count but /time set backwards doesn't.
		long clock = level.getOverworldClockTime();
		if (data.lastClock >= 0) {
			long delta = clock - data.lastClock;
			if (delta > 0 && delta <= 48000L) {
				data.yearTicks = Math.floorMod(data.yearTicks + delta, SeasonClock.yearLength());
			}
		}
		data.lastClock = clock;
		// A day of the year begins at sunrise, also after a command changed the time or the season.
		data.yearTicks += Math.floorMod(clock, SeasonClock.TICKS_PER_DAY) - data.yearTicks % SeasonClock.TICKS_PER_DAY;

		long time = level.getGameTime();
		if (time % 20 == 0) {
			updateWind(level, data, random);
		}
		boolean stormy = level.isRaining() && (level.isThundering() || data.windStrength > 0.7f);
		long dayBefore = SeasonClock.isActive() ? SeasonClock.dayOfYear() : -1;
		SeasonClock.set(data.yearTicks, data.windAngle, data.windStrength, stormy);

		if (time % 1200 == 0) {
			seasonalWeather(level, random);
		}
		if (time % 20 == 0) {
			tickPlayers(level, random);
		}
		Season now = SeasonClock.season();
		if (time % 100 == 0 || SeasonClock.dayOfYear() != dayBefore) {
			syncAll(level.getServer());
		}
		if (time % 600 == 0) {
			level.setAttached(SEASON_DATA, data); // mark dirty for saving
		}
		// Floods drain away once spring is over.
		if (now == Season.SUMMER || now == Season.SPRING && SeasonClock.seasonProgress() > 0.7f) {
			if (!data.flooded.isEmpty() && time % 5 == 0) {
				WaterSim.recedeFloods(level, data, 8);
			}
		}
	}

	/** Every sky-lit level: avalanches and chunk catch-up. */
	public static void tickLevel(ServerLevel level) {
		if (!SeasonClock.isActive() || !level.dimensionType().hasSkyLight()) {
			return;
		}
		Avalanches.tick(level);
		CatchUp.tick(level);
		FloodRepair.tick(level);
	}

	private static void updateWind(ServerLevel level, SeasonData data, RandomSource random) {
		float target;
		if (level.isThundering()) {
			target = 0.95f;
		} else if (level.isRaining()) {
			target = SeasonClock.season() == Season.WINTER ? 0.6f : 0.5f;
		} else {
			target = 0.2f + 0.2f * Mth.sin(level.getGameTime() / 6000f);
		}
		data.windStrength += (target - data.windStrength) * 0.02f;
		data.windAngle += (random.nextFloat() - 0.5f) * 0.03f;
		// A new storm often comes from a new direction.
		if (level.isRaining() && level.getRainLevel(1f) < 0.05f && random.nextInt(4) == 0) {
			data.windAngle = random.nextFloat() * Mth.TWO_PI;
		}
		data.windAngle = Mth.wrapDegrees(data.windAngle * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
	}

	/** Winters are stormy, summers are dry. Only nudges the vanilla weather cycle. */
	private static void seasonalWeather(ServerLevel level, RandomSource random) {
		if (!level.getGameRules().get(GameRules.ADVANCE_WEATHER)) {
			return;
		}
		MinecraftServer server = level.getServer();
		Season season = SeasonClock.season();
		if (season == Season.WINTER && !level.isRaining() && random.nextFloat() < 0.18f) {
			server.setWeatherParameters(0, 6000 + random.nextInt(9000), true, random.nextFloat() < 0.35f);
		} else if (season == Season.SUMMER && level.isRaining() && !level.isThundering() && random.nextFloat() < 0.3f) {
			server.setWeatherParameters(12000 + random.nextInt(12000), 0, false, false);
		} else if (season == Season.FALL && !level.isRaining() && random.nextFloat() < 0.08f) {
			// Fall gales: windy days scatter the leaves.
			server.setWeatherParameters(0, 3000 + random.nextInt(4000), true, false);
		}
	}

	private static void tickPlayers(ServerLevel level, RandomSource random) {
		for (ServerPlayer player : level.players()) {
			BlockPos pos = BlockPos.containing(player.getEyePosition());
			boolean blizzard = !player.isSpectator() && !player.isCreative() && Climate.isBlizzardAt(level, pos)
				&& level.getBrightness(LightLayer.BLOCK, player.blockPosition()) < 10;
			if (blizzard) {
				IN_BLIZZARD.add(player.getUUID());
				if (player.canFreeze()) {
					Compat.freezeInBlizzard(player);
				}
			} else {
				IN_BLIZZARD.remove(player.getUUID());
			}
			if (SeasonClock.season() == Season.SUMMER || SeasonClock.season() == Season.FALL) {
				Wildfires.maybeDryLightning(level, player, random);
			}
		}
	}

	public static SeasonSyncPayload payload() {
		return new SeasonSyncPayload(SeasonClock.yearTicks(), SeasonsConfig.INSTANCE.daysPerSeason, SeasonClock.windAngle(),
			SeasonClock.windStrength(), SeasonClock.stormy());
	}

	public static void syncAll(MinecraftServer server) {
		SeasonSyncPayload payload = payload();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(player, SeasonSyncPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** Jump to a point in the year (commands). */
	public static void setYearTicks(MinecraftServer server, long ticks) {
		ServerLevel overworld = server.overworld();
		SeasonData data = overworld.getAttachedOrCreate(SEASON_DATA);
		data.yearTicks = Math.floorMod(ticks, SeasonClock.yearLength());
		overworld.setAttached(SEASON_DATA, data);
		SeasonClock.set(data.yearTicks, data.windAngle, data.windStrength, SeasonClock.stormy());
		syncAll(server);
	}

	public static void setWind(MinecraftServer server, float angleRadians, float strength) {
		ServerLevel overworld = server.overworld();
		SeasonData data = overworld.getAttachedOrCreate(SEASON_DATA);
		data.windAngle = angleRadians;
		data.windStrength = Math.clamp(strength, 0f, 1f);
		overworld.setAttached(SEASON_DATA, data);
		SeasonClock.set(data.yearTicks, data.windAngle, data.windStrength, SeasonClock.stormy());
		syncAll(server);
	}

	static boolean isOverworld(Level level) {
		return level.dimension() == Level.OVERWORLD;
	}
}
