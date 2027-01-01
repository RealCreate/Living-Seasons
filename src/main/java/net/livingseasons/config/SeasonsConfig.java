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

	// --- Survival ---
	/**
	 * How hard the seasons are on players. "cozy": the world changes but players never feel cold or heat.
	 * "normal": body temperature slows you down and makes you hungry, but never kills you.
	 * "survival": extreme cold and heat hurt.
	 */
	public String difficulty = "normal";
	/** Crops grow best in their own seasons, faster in spring, and give more at the fall harvest. */
	public boolean seasonalCrops = true;
	/** Spring twins, winter coats, bees staying home in the cold, herds moving away from frozen land. */
	public boolean seasonalAnimals = true;
	/** Deer, bears, squirrels, hedgehogs, songbirds, geese, owls and storks. They have a limit of their own, so that farms stay as they are. */
	public boolean wildAnimals = true;
	/** Dragons that live in the wild, each in its own land. Seldom more than one near you, and they have a limit of their own. */
	public boolean wildDragons = true;
	/** Desert bloom, savanna water holes, jungle monsoon mud, mushrooms, badlands snow. */
	public boolean biomeEvents = true;
	/** Seasonal mobs: winter wolf packs and undead, fall spiders and slimes, summer dolphins, turtles and salmon. */
	public boolean seasonalMobs = true;
	/** Deep snow slows you down, rough winter seas push boats around, thin mountain air makes you hungry. */
	public boolean terrainEffects = true;

	/** What travel between runestones costs: 1 is normal, 2 twice as many levels, 0 free. */
	public float runestoneCost = 1f;
	/** From which level of Exploration on the book (B) can take you to your runestones from anywhere. 0 lets everyone, 101 nobody. */
	public int bookTravelLevel = 40;
	/** The same for the places you marked on its map yourself. */
	public int waypointTravelLevel = 60;

	// --- Your own dragon ---
	/** How many minutes a dragon egg has to lie warm until it hatches. A fallen dragon comes back in a quarter of that. */
	public int dragonHatchMinutes = 20;
	/** How many minutes a hatched dragon takes to grow up without any food. Feeding makes it faster. */
	public int dragonGrowMinutes = 120;

	// --- Danger by distance ---
	/** Mobs fight harder, wear more armor and drop better loot the further from spawn, and chests hold more. Farms are not affected. */
	public boolean dangerByDistance = true;
	/** How far apart the danger levels lie: 2 means that everything starts twice as far from spawn. */
	public float dangerDistance = 1f;
	/** How much stronger mobs get with every level: 0.5 is half as much, 0 leaves only the armor and the loot. */
	public float dangerStrength = 1f;
	/** Every elder dragon that a player beats makes the danger grow by five levels for them, up to C, and brings mobs with the mark of a dragon. */
	public boolean worldGrowsStronger = true;
	/** A line above the hotbar when you come to a more or less dangerous place. */
	public boolean dangerMessages = true;

	// --- Visuals (client) ---
	public boolean seasonalColors = true;
	public boolean bareTreesInWinter = true;
	public boolean blizzardFog = true;
	/** The land that Distant Horizons draws far away gets the colors, snow and ice of the season, if it is installed. */
	public boolean distantSeasons = true;
	/** Our own songs for lands, villages and battles, next to Minecraft's. */
	public boolean ownMusic = true;
	/** Birds sing from the trees around you, by season and time of day. */
	public boolean birdsong = true;
	/** The voice that tells the story at the places that matter. Its loudness is the slider for Voice/Speech. */
	public boolean storyVoice = true;
	/** What the voice says, at the bottom of the screen. */
	public boolean storySubtitles = true;
	/** Every boss and army has a bar of its own, with a mark for each helper. Off brings back Minecraft's. */
	public boolean bossBars = true;
	/** Multiplier for falling leaf particles in fall. Set to 0 to turn the extra particles off. */
	public float leafParticleMultiplier = 6.0f;

	/** The dial at the top of the screen that shows the season, the day and the time of day. */
	public boolean seasonDial = true;
	/** Keep all of the dial on screen. If not, only its day sign shows, and the dial comes down at every sunrise. */
	public boolean seasonDialPinned = false;
	/** "small", "medium" or "large". */
	public String seasonDialSize = "medium";

	/** The ring below the dial that turns with you, with the four winds, degrees and your waypoints. */
	public boolean compassRing = true;

	/** The runestones you have woken as markers on Xaero's World Map and JourneyMap, when one of them is installed. */
	public boolean runestonesOnMaps = true;

	/** The name of a biome or dimension, for a moment after you enter it. */
	public boolean placeTitles = true;

	/** Shows trading as a page of a book. Off = the window of the game or your resource pack. */
	public boolean tradingStyle = true;

	/** Our own pop-up and chat message for every advancement, also those of the game and of data packs. */
	public boolean advancementStyle = true;
	/** Keep the leaderboard on screen. It always shows while you hold the player list key (Tab). */
	public boolean leaderboardPinned = false;

	/** The season length in the file. The one in use can come from the world or the server, and must not be saved. */
	private static int ownDaysPerSeason = 7;

	/** Those settings of a server that a player's own game shows. They go the same way. */
	public record Rules(float runestoneCost, int bookTravelLevel, int waypointTravelLevel, boolean biomeEvents, boolean winterStopsGrowth, boolean seasonalCrops) {
	}

	private static @org.jspecify.annotations.Nullable Rules ownRules;

	public Rules rules() {
		return new Rules(runestoneCost, bookTravelLevel, waypointTravelLevel, biomeEvents, winterStopsGrowth, seasonalCrops);
	}

	private void use(Rules rules) {
		runestoneCost = rules.runestoneCost;
		bookTravelLevel = rules.bookTravelLevel;
		waypointTravelLevel = rules.waypointTravelLevel;
		biomeEvents = rules.biomeEvents;
		winterStopsGrowth = rules.winterStopsGrowth;
		seasonalCrops = rules.seasonalCrops;
	}

	/** Uses the rules of a server, or with null one's own again. */
	public void follow(@org.jspecify.annotations.Nullable Rules theirs) {
		if (theirs == null) {
			if (ownRules != null) {
				use(ownRules);
				daysPerSeason = ownDaysPerSeason;
			}
			ownRules = null;
			return;
		}
		if (ownRules == null) {
			ownRules = rules();
		}
		use(theirs);
	}

	/** How long a season of one's own is, whatever the world or server right now says. */
	public int ownDaysPerSeason() {
		return ownDaysPerSeason;
	}

	/** Counts from the next time that a world is opened. */
	public void ownDaysPerSeason(int days) {
		ownDaysPerSeason = Math.max(1, days);
	}

	public void save() {
		int inUse = daysPerSeason;
		Rules rulesInUse = rules();
		daysPerSeason = ownDaysPerSeason;
		if (ownRules != null) {
			use(ownRules);
		}
		try (Writer writer = Files.newBufferedWriter(FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + ".json"))) {
			GSON.toJson(this, writer);
		} catch (java.io.IOException e) {
			LivingSeasons.LOGGER.error("Could not save the settings", e);
		} finally {
			daysPerSeason = inUse;
			use(rulesInUse);
		}
	}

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
			ownDaysPerSeason = INSTANCE.daysPerSeason;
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
		dangerDistance = Math.clamp(dangerDistance, 0.05f, 100f);
		dangerStrength = Math.clamp(dangerStrength, 0f, 10f);
		runestoneCost = Math.clamp(runestoneCost, 0f, 10f);
		bookTravelLevel = Math.clamp(bookTravelLevel, 0, 101);
		waypointTravelLevel = Math.clamp(waypointTravelLevel, 0, 101);
		leafParticleMultiplier = Math.clamp(leafParticleMultiplier, 0f, 50f);
		if (difficulty == null || !(difficulty.equals("cozy") || difficulty.equals("normal") || difficulty.equals("survival"))) {
			difficulty = "normal";
		}
		if (seasonDialSize == null || !(seasonDialSize.equals("small") || seasonDialSize.equals("medium") || seasonDialSize.equals("large"))) {
			seasonDialSize = "medium";
		}
	}

	public boolean cozy() {
		return "cozy".equals(difficulty);
	}

	public boolean survival() {
		return "survival".equals(difficulty);
	}
}
