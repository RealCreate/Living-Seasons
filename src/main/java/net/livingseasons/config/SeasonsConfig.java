package net.livingseasons.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Plain JSON config in config/livingseasons.json. Every gameplay system can be switched off
 * and the heavy ones have budgets, so slower PCs and big servers can tune them down.
 */
public final class SeasonsConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static SeasonsConfig INSTANCE = new SeasonsConfig();

	// --- Time ---
	/** In-game days per season. A full year is four times this. */
	public int daysPerSeason = 7;

	// --- Surface simulation (runs on Minecraft's own random "weather ticks", near players only) ---
	/** How many snow/leaf/melt updates run per vanilla weather tick of a chunk. Higher = faster change, more CPU. */
	public int surfaceUpdatesPerTick = 2;
	/** Max snow layers that can build up on open ground (8 = one full block). */
	public int maxSnowLayers = 8;
	/** Max snow layers in drifts sheltered from the wind (24 = three blocks). */
	public int maxDriftLayers = 24;
	/** Chunks per tick that catch up on the season when they load (snow for chunks you were away from, melting, etc.). */
	public int catchUpChunksPerTick = 3;

	// --- Features ---
	public boolean fallingLeafPiles = true;
	public boolean windDrifts = true;
	public boolean roofCollapse = true;
	public boolean steepRoofShedding = true;
	public boolean avalanches = true;
	/** Max avalanche/slide steps per tick across the whole world. */
	public int avalancheStepsPerTick = 48;
	public boolean thinIce = true;
	public boolean blizzards = true;
	public boolean winterStopsGrowth = true;
	public boolean meltwaterAndFloods = true;
	public boolean pondsDryInSummer = true;
	public boolean wildfires = true;
	/** Chance per in-game hour, per player, of a dry lightning strike nearby during a hot, clear summer. */
	public float dryLightningChancePerHour = 0.04f;
	public boolean burnedGroundRegrows = true;

	// --- Visuals (client) ---
	public boolean seasonalColors = true;
	public boolean bareTreesInWinter = true;
	public boolean blizzardFog = true;
	/** Multiplier for falling leaf particles in fall. Set to 0 to turn the extra particles off. */
	public float leafParticleMultiplier = 6.0f;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + ".json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					SeasonsConfig loaded = GSON.fromJson(reader, SeasonsConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.sanitize();
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(INSTANCE, writer);
			}
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new SeasonsConfig();
		}
	}

	private void sanitize() {
		daysPerSeason = Math.max(1, daysPerSeason);
		surfaceUpdatesPerTick = Math.clamp(surfaceUpdatesPerTick, 0, 16);
		maxSnowLayers = Math.clamp(maxSnowLayers, 1, 8);
		maxDriftLayers = Math.clamp(maxDriftLayers, maxSnowLayers, 24);
		catchUpChunksPerTick = Math.clamp(catchUpChunksPerTick, 0, 32);
		avalancheStepsPerTick = Math.clamp(avalancheStepsPerTick, 0, 1024);
		leafParticleMultiplier = Math.clamp(leafParticleMultiplier, 0f, 50f);
	}
}
