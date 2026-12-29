package net.livingseasons.worldgen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.livingseasons.yungs.Yungs;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * How one world is generated. Chosen once, when the world is made, and kept in the world's own folder
 * (livingseasons-world.json) so it never changes afterwards. In single player the choices come from the Customize
 * button on the world creation screen, on a server from config/livingseasons-world.json.
 *
 * <p>Numbers next to 1.0 are multipliers of the mod's own default.
 */
public final class WorldSettings {
	public static final String FILE = "livingseasons-world.json";
	/** Build limits, as the highest block: vanilla's own (also the lowest that can be picked) and ours. */
	public static final int VANILLA_TOP = 319, DEFAULT_TOP = 511;
	/** Mountains grow with the build limit up to here, which is also where the slider ends. */
	public static final int TALLEST_TERRAIN_TOP = 1023;
	/** The game's own maximum. */
	public static final int MAX_TOP = 2031;
	/** The game only allows build limits in steps of this many blocks. */
	public static final int TOP_STEP = 16;
	/** The newest look of our rocks: 1 is that of 1.2.1 to 1.3.1, 2 has low reefs in the sea, bare stacks on rocky shores and no grass under water. */
	public static final int ROCK_SHAPES = 2;
	/**
	 * What gentle slopes are: 1 is that of 1.2.1 to 1.40.5, wider valleys only; 2 also has wide, round mountains with foothills, as in 1.41.0;
	 * 3 has pointed tops on them.
	 */
	public static final int SLOPE_SHAPES = 3;
	/** What rivers are: 1 follows the valleys of a noise, as up to 1.41.0; 2 joins them and leads all of them to the sea; 3 also takes them through mountains in caves. */
	public static final int RIVER_SHAPES = 3;
	/** What hillsides look like: 0 is even, as up to 1.47.0, 1 has gullies, ledges and rough ground. */
	public static final int RELIEF_SHAPES = 1;
	/** How the land is shaped around large structures: 0 is not at all, as up to 1.7.0, 1 slopes to them, 2 also to the houses of villages, 3 also to ocean monuments. */
	public static final int GROUND_SHAPES = 3;
	/** Nothing of Biomes O' Plenty, its biomes on our map, or only its woods and plants in our own biomes. */
	public static final int PLENTY_OFF = 0, PLENTY_BIOMES = 1, PLENTY_BLOCKS = 2;
	/** The game's own villages, or ours in their place: as up to 1.44, or in every size. A world keeps what it began with, because its roads end at its villages. */
	public static final int VILLAGES_GAME = 0, VILLAGES_OURS = 1, VILLAGES_ALL_SIZES = 2;
	/** The game's own End, or ours, see {@link net.livingseasons.worldgen.end.EndLand}. */
	public static final int END_GAME = 0, END_OURS = 1;
	/** The game's own Nether, or ours in its place. */
	public static final int NETHER_GAME = 0, NETHER_OURS = 1;
	/** Fewest, most and usual number of rare buildings, next to the plain game's. */
	public static final double FEWEST_BUILDINGS = 0.5, MOST_BUILDINGS = 4, RARE_BUILDINGS = 2;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Highest block that can be placed: 319 to 2031 in steps of 16. Mountains are scaled to fit. */
	public int worldTop = DEFAULT_TOP;
	/** How high mountains rise. */
	public double mountainHeight = 1;
	/** Above 1: valleys lie closer together, so slopes are steeper. */
	public double mountainSteepness = 1;
	public double riverWidth = 1;
	public double continentSize = 1;
	public double biomeSize = 1;
	public double caveSize = 1;
	public double treeSize = 1;
	/** How common giant trees are in the forests that have them. 0 turns them off. */
	public double giantTrees = 1;
	/** How common boulders, arches and spires are. 0 turns them off. */
	public double boulders = 1;
	/** How common volcanoes are. 0 turns them off, which is also what files from 1.19.0 and older mean. */
	public double volcanoes = 1;
	/** What Biomes O' Plenty, if it is installed, gives this world: see the three constants. Files that do not have this mean its biomes. */
	public int biomesOPlenty = PLENTY_BIOMES;
	/** Whose villages there are, see the constants. Files of worlds that do not have this mean the game's. */
	public int villages = VILLAGES_ALL_SIZES;
	/** Which End there is, see the two constants. Files of worlds that do not have this mean the game's. */
	public int end = END_OURS;
	/** Whose Nether a new world gets, see the two constants. Files of worlds that do not have this mean the game's. */
	public int nether = NETHER_OURS;
	/**
	 * How many outposts, temples, igloos, huts, sea monuments and mansions there are, next to the plain game's 1. Files from
	 * before this existed mean 0: leave the buildings of that world where they are. See {@link RareBuildings}.
	 */
	public double rareBuildings = RARE_BUILDINGS;
	/** Roads between villages. */
	public boolean villageRoads = true;
	/**
	 * Which look the world's rocks have. Not a choice: new worlds get the newest, and a world keeps what it was made with.
	 * Files from 1.3.1 and older do not have this and mean 1.
	 */
	public int rockShapes = ROCK_SHAPES;
	/** How the land lies around large structures. Like rockShapes, a world keeps what it was made with; files without it mean 0. */
	public int groundShapes = GROUND_SHAPES;
	/** Which gentle slopes this world has. Like rockShapes, a world keeps what it was made with; files without it mean 1. */
	public int slopeShapes = SLOPE_SHAPES;
	/** Which rivers this world has. Like rockShapes, a world keeps what it was made with; files without it mean 1. */
	public int riverShapes = RIVER_SHAPES;
	/** Which hillsides this world has. Like rockShapes, a world keeps what it was made with; files without it mean 0. */
	public int reliefShapes = RELIEF_SHAPES;
	/** Whether villages keep clear of each other: 1 they do, 0 they do not. Like rockShapes, a world keeps what it was made with; files without it mean 0. */
	public int villageRoom = 1;
	/** Pink petals under cherry trees. On in new worlds. Files from 1.4.1 and older do not have this and mean off. */
	public boolean fallenPetals = true;
	/**
	 * Which of YUNG's structure mods build in this world, see {@link Yungs#ALL}. New worlds get all of them, or none if
	 * they are switched off. Files from before a mod was added do not name it, so old worlds never get new structures.
	 */
	public List<String> yungsStructures = List.copyOf(Yungs.ALL);
	/** Days per season in this world, or 0 to use config/livingseasons.json. */
	public int daysPerSeason = 0;

	/** What the world that is being made or running now uses. World generation threads read it. */
	private static volatile WorldSettings active = new WorldSettings();
	/** What the world creation screen has picked so far. */
	private static volatile @Nullable WorldSettings picked;

	public static WorldSettings active() {
		return active;
	}

	static void activate(WorldSettings settings) {
		active = settings;
		Yungs.setActive(settings.yungsStructures);
	}

	public static WorldSettings picked() {
		WorldSettings p = picked;
		return p == null ? defaults() : p;
	}

	/** Remembers the choices for the next world made in single player; null goes back to the defaults. */
	public static void pick(@Nullable WorldSettings settings) {
		picked = settings;
	}

	/** config/livingseasons-world.json, which is written with the defaults if it is missing. */
	public static WorldSettings defaults() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE);
		WorldSettings settings = read(path, false);
		if (settings == null) {
			settings = new WorldSettings();
			if (!Files.exists(path)) {
				settings.write(path);
			}
		}
		settings.rockShapes = ROCK_SHAPES;
		settings.slopeShapes = SLOPE_SHAPES;
		settings.riverShapes = RIVER_SHAPES;
		settings.reliefShapes = RELIEF_SHAPES;
		settings.groundShapes = GROUND_SHAPES;
		settings.villageRoom = 1;
		settings.fallenPetals = true;
		// The file may be from before there was every size.
		if (settings.villages != VILLAGES_GAME) {
			settings.villages = VILLAGES_ALL_SIZES;
		}
		settings.setYungsStructures(!settings.yungsStructures.isEmpty());
		return settings;
	}

	public void setYungsStructures(boolean on) {
		yungsStructures = on ? List.copyOf(Yungs.ALL) : List.of();
	}

	/** The settings kept in a world's folder, or null if it has none yet. */
	public static @Nullable WorldSettings read(Path path) {
		return read(path, true);
	}

	/**
	 * @param world whether this is the file of a world. What such a file does not name did not exist when the world was made,
	 *              so it stays off. The file with the defaults for new worlds gets our default instead.
	 */
	private static @Nullable WorldSettings read(Path path, boolean world) {
		if (!Files.isRegularFile(path)) {
			return null;
		}
		try {
			JsonObject json = GSON.fromJson(Files.readString(path), JsonObject.class);
			if (json == null) {
				return null;
			}
			if (!world) {
				return GSON.fromJson(json, WorldSettings.class).limited();
			}
			if (!json.has("rockShapes")) {
				json.addProperty("rockShapes", 1);
			}
			if (!json.has("slopeShapes")) {
				json.addProperty("slopeShapes", 1);
			}
			if (!json.has("riverShapes")) {
				json.addProperty("riverShapes", 1);
			}
			if (!json.has("reliefShapes")) {
				json.addProperty("reliefShapes", 0);
			}
			if (!json.has("groundShapes")) {
				json.addProperty("groundShapes", 0);
			}
			if (!json.has("villageRoom")) {
				json.addProperty("villageRoom", 0);
			}
			if (!json.has("fallenPetals")) {
				json.addProperty("fallenPetals", false);
			}
			if (!json.has("yungsStructures")) {
				json.add("yungsStructures", new JsonArray());
			}
			if (!json.has("volcanoes")) {
				json.addProperty("volcanoes", 0);
			}
			if (!json.has("villages")) {
				json.addProperty("villages", VILLAGES_GAME);
			}
			if (!json.has("end")) {
				json.addProperty("end", END_GAME);
			}
			if (!json.has("nether")) {
				json.addProperty("nether", NETHER_GAME);
			}
			if (!json.has("rareBuildings")) {
				json.addProperty("rareBuildings", 0);
			}
			return GSON.fromJson(json, WorldSettings.class).limited();
		} catch (IOException | JsonParseException e) {
			LivingSeasons.LOGGER.error("Could not read world settings from {}", path, e);
			return null;
		}
	}

	public void write(Path path) {
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(this) + "\n");
		} catch (IOException e) {
			LivingSeasons.LOGGER.error("Could not write world settings to {}", path, e);
		}
	}

	public WorldSettings copy() {
		return GSON.fromJson(GSON.toJson(this), WorldSettings.class);
	}

	/** Keeps hand-written files inside the range that the terrain was tested with. */
	private WorldSettings limited() {
		worldTop = nearestTop(worldTop);
		mountainHeight = limit(mountainHeight, 0.3, 1.6);
		mountainSteepness = limit(mountainSteepness, 0.6, 1.8);
		riverWidth = limit(riverWidth, 0.4, 2.5);
		continentSize = limit(continentSize, 0.4, 3);
		biomeSize = limit(biomeSize, 0.4, 3);
		caveSize = limit(caveSize, 0, 2);
		treeSize = limit(treeSize, 0.6, 1.5);
		giantTrees = limit(giantTrees, 0, 2);
		boulders = limit(boulders, 0, 3);
		volcanoes = limit(volcanoes, 0, 2);
		rareBuildings = rareBuildings == 0 ? 0 : limit(rareBuildings, FEWEST_BUILDINGS, MOST_BUILDINGS);
		biomesOPlenty = Math.clamp(biomesOPlenty, PLENTY_OFF, PLENTY_BLOCKS);
		villages = Math.clamp(villages, VILLAGES_GAME, VILLAGES_ALL_SIZES);
		end = Math.clamp(end, END_GAME, END_OURS);
		nether = Math.clamp(nether, NETHER_GAME, NETHER_OURS);
		rockShapes = Math.max(1, Math.min(ROCK_SHAPES, rockShapes));
		slopeShapes = Math.max(1, Math.min(SLOPE_SHAPES, slopeShapes));
		riverShapes = Math.max(1, Math.min(RIVER_SHAPES, riverShapes));
		reliefShapes = Math.max(0, Math.min(RELIEF_SHAPES, reliefShapes));
		if (yungsStructures == null) {
			yungsStructures = List.of();
		}
		groundShapes = Math.max(0, Math.min(GROUND_SHAPES, groundShapes));
		daysPerSeason = Math.max(0, Math.min(365, daysPerSeason));
		return this;
	}

	/** The closest build limit that the game allows. */
	public static int nearestTop(int top) {
		int limited = Math.max(VANILLA_TOP, Math.min(MAX_TOP, top));
		return (limited + 1 + TOP_STEP / 2) / TOP_STEP * TOP_STEP - 1;
	}

	private static double limit(double value, double min, double max) {
		return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : 1;
	}

	/** True when the terrain files need no changes, only the parts that Java reads differ at most. */
	boolean hasDefaultTerrain() {
		return riverShapes == 1 && reliefShapes == 0 && worldTop == DEFAULT_TOP && mountainHeight == 1 && mountainSteepness == 1 && riverWidth == 1
				&& continentSize == 1 && biomeSize == 1 && caveSize == 1;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof WorldSettings s && GSON.toJson(this).equals(GSON.toJson(s));
	}

	@Override
	public int hashCode() {
		return Objects.hash(worldTop, mountainHeight, treeSize);
	}
}
