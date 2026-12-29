package net.livingseasons.runes;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.LivingSeasons;
import net.livingseasons.book.Explored;
import net.livingseasons.compat.Compat;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.villagers.Towns;
import net.livingseasons.worldgen.BiomeLookup;
import net.livingseasons.worldgen.TerrainDensity;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The land on the travel map: for every cell what kind of land lies there, worked out from the world generator on other
 * threads, without making any chunks. Land the player has never been near stays blank.
 */
public final class LandSketch {
	/** Cells across and down. A little more than any map shows, so that it can begin at a whole {@link #STEP}. */
	public static final int WIDTH = 256, HEIGHT = 180;
	/** Heights are known for every second cell. */
	public static final int STEP = 2;
	public static final int HEIGHTS_WIDE = WIDTH / STEP, HEIGHTS_DOWN = HEIGHT / STEP;
	/** What a cell can be. The order must match LandPainter. */
	public static final byte UNKNOWN = 0, DEEP = 1, SEA = 2, RIVER = 3, BEACH = 4, PLAINS = 5, FOREST = 6, CONIFER = 7, JUNGLE = 8, MOUNTAIN = 9, DESERT = 10,
		BADLANDS = 11, SAVANNA = 12, SWAMP = 13, SNOW = 14, WASTES = 15, CRIMSON = 16, WARPED = 17, SOUL = 18, BASALT = 19, LAVA = 20, END = 21, CHORUS = 22,
		CRYSTAL = 23, VOID = 24;
	/** Set on top of the kind of land where a road runs. */
	public static final byte ROAD = 64;
	/** Zoom levels, in blocks per cell. */
	public static final int[] ZOOMS = {2, 4, 8, 16, 32};
	/** Around stones you know, you know the land this far. */
	private static final int KNOWN_AROUND = 400;
	private static final int ROWS = 12;
	/** Where nothing solid is at any of these heights lies a lava sea of the Nether, or the void of the End. */
	private static final int[] LAVA_HEIGHTS = {31, 38}, ISLAND_HEIGHTS = {44, 54, 62, 70, 80};

	private static final Map<Holder<Biome>, Byte> KINDS = new ConcurrentHashMap<>();
	/** Players whose map is being drawn, with the newest place they asked for since. Server thread only. */
	private static final Map<UUID, RunePayloads.AskLand> WAITING = new HashMap<>();

	private LandSketch() {
	}

	static void clear() {
		KINDS.clear();
		WAITING.clear();
	}

	static void ask(ServerPlayer player, RunePayloads.AskLand ask) {
		boolean valid = false;
		for (int zoom : ZOOMS) {
			valid |= zoom == ask.blocksPerCell();
		}
		if (!valid || Math.abs((long) ask.centerX()) > Level.MAX_LEVEL_SIZE || Math.abs((long) ask.centerZ()) > Level.MAX_LEVEL_SIZE
				|| player.level().getServer().getLevel(ask.dimension()) == null) {
			return;
		}
		// One at a time for each player. Whoever scrolls quickly gets only the last place.
		if (WAITING.containsKey(player.getUUID())) {
			WAITING.put(player.getUUID(), ask);
			return;
		}
		WAITING.put(player.getUUID(), ask);
		draw(player, ask);
	}

	private static void draw(ServerPlayer player, RunePayloads.AskLand ask) {
		ServerLevel level = player.level().getServer().getLevel(ask.dimension());
		Explored.look(player);
		Explored.Land seen = Explored.of(player, ask.dimension());
		List<int[]> known = new ArrayList<>();
		for (StoneBook.Stone stone : Runestones.known(player)) {
			if (stone.dimension() == ask.dimension()) {
				known.add(new int[]{stone.pos().getX(), stone.pos().getZ()});
			}
		}
		byte[] cells = new byte[WIDTH * HEIGHT];
		byte[] heights = new byte[2 * HEIGHTS_WIDE * HEIGHTS_DOWN];
		List<RunePayloads.Village> villages = villages(player, ask, seen);
		Deeds.max(player, "max/map_villages", (int) Towns.all(level.getServer()).stream().filter(town -> Explored.has(player, town.dimension(), town.center().getX(), town.center().getZ())).count());
		List<CompletableFuture<Void>> parts = new ArrayList<>();
		for (int row = 0; row < HEIGHT; row += ROWS) {
			int from = row;
			parts.add(CompletableFuture.runAsync(() -> lookUp(level, ask, seen, known, cells, heights, from), Util.backgroundExecutor()));
		}
		CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).thenRunAsync(() -> roads(level, ask, cells), Util.backgroundExecutor()).whenComplete((done, error) -> level.getServer().execute(() -> {
			if (error != null) {
				LivingSeasons.LOGGER.error("Could not draw the land on a travel map", error);
			}
			RunePayloads.AskLand newest = WAITING.remove(player.getUUID());
			if (player.hasDisconnected()) {
				return;
			}
			ServerPlayNetworking.send(player, new RunePayloads.Land(ask.dimension(), ask.centerX(), ask.centerZ(), ask.blocksPerCell(), cells, heights, villages));
			if (newest != null && !newest.equals(ask)) {
				ask(player, newest);
			}
		}));
	}

	private static void lookUp(ServerLevel level, RunePayloads.AskLand ask, Explored.Land seen, List<int[]> known, byte[] cells, byte[] heights, int from) {
		ServerChunkCache chunks = level.getChunkSource();
		// Each thread has its own lookup, because it remembers the last place it was asked about.
		BiomeLookup land = Compat.biomeLookup(chunks.getGenerator(), chunks.randomState());
		boolean nether = level.dimension() == Level.NETHER;
		TerrainDensity density = Compat.terrainDensity(chunks.getGenerator(), chunks.randomState());
		TerrainDensity rock = nether || level.dimension() == Level.END ? density : null;
		int bottom = level.getMinY(), top = level.getMaxY(), sea = level.getSeaLevel(), near = sea + 32;
		int y = level.getSeaLevel() >> 2;
		int scale = ask.blocksPerCell();
		for (int row = from; row < Math.min(HEIGHT, from + ROWS); row++) {
			for (int column = 0; column < WIDTH; column++) {
				int x = ask.centerX() + (column - WIDTH / 2) * scale;
				int z = ask.centerZ() + (row - HEIGHT / 2) * scale;
				if (isKnown(x, z, seen, known)) {
					cells[row * WIDTH + column] = rock != null && isOpen(rock, nether ? LAVA_HEIGHTS : ISLAND_HEIGHTS, x, z) ? nether ? LAVA : VOID
						: KINDS.computeIfAbsent(land.at(x >> 2, y, z >> 2), LandSketch::kind);
					// How high the land is, for the light and shadow on hills. The roof of the Nether has none.
					if (density != null && !nether && row % STEP == 0 && column % STEP == 0) {
						near = density.ground(x, z, near, bottom, top);
						// Two bytes above the bottom of the world, where 0 is unknown. The sea is flat.
						int high = Math.max(near, sea - 1) - bottom + 1, at = 2 * (row / STEP * HEIGHTS_WIDE + column / STEP);
						heights[at] = (byte) (high >> 8);
						heights[at + 1] = (byte) high;
					}
				}
			}
		}
	}

	/** Villages that someone has found and this player has seen. */
	private static List<RunePayloads.Village> villages(ServerPlayer player, RunePayloads.AskLand ask, Explored.Land seen) {
		int wide = WIDTH / 2 * ask.blocksPerCell(), high = HEIGHT / 2 * ask.blocksPerCell();
		return Towns.all(player.level().getServer()).stream()
			.filter(town -> town.dimension() == ask.dimension() && Math.abs(town.center().getX() - ask.centerX()) < wide && Math.abs(town.center().getZ() - ask.centerZ()) < high
				&& seen.has(town.center().getX(), town.center().getZ()))
			.limit(RunePayloads.Land.MOST_VILLAGES).map(town -> new RunePayloads.Village(town.name(), town.center().getX(), town.center().getZ())).toList();
	}

	private static boolean isOpen(TerrainDensity rock, int[] heights, int x, int z) {
		for (int y : heights) {
			if (rock.at(x, y, z) > 0) {
				return false;
			}
		}
		return true;
	}

	/** Roads through land that the player knows. */
	private static void roads(ServerLevel level, RunePayloads.AskLand ask, byte[] cells) {
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		int scale = ask.blocksPerCell();
		int left = ask.centerX() - WIDTH / 2 * scale;
		int top = ask.centerZ() - HEIGHT / 2 * scale;
		VillageRoads.eachRoad(level, left, top, left + WIDTH * scale, top + HEIGHT * scale, (x, z) -> {
			for (int i = 0; i < x.length; i++) {
				int column = Math.floorDiv((int) x[i] - left, scale);
				int row = Math.floorDiv((int) z[i] - top, scale);
				if (column >= 0 && row >= 0 && column < WIDTH && row < HEIGHT && cells[row * WIDTH + column] != UNKNOWN) {
					cells[row * WIDTH + column] |= ROAD;
				}
			}
		});
	}

	/** The edge of what you know is frayed, not straight. */
	private static boolean isKnown(int x, int z, Explored.Land seen, List<int[]> known) {
		float fray = SeasonClock.hash01(x, 7, z);
		for (int[] at : known) {
			double reach = KNOWN_AROUND - fray * 70;
			double dx = x - at[0], dz = z - at[1];
			if (dx * dx + dz * dz < reach * reach) {
				return true;
			}
		}
		return seen.has(x + (int) ((SeasonClock.hash01(x, 5, z) - 0.5f) * 40), z + (int) ((fray - 0.5f) * 40));
	}

	static byte kind(Holder<Biome> biome) {
		String path = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		if (biome.is(BiomeTags.IS_NETHER)) {
			return has(path, "crimson", "fungal", "ember") ? CRIMSON : has(path, "warped", "frostfire") ? WARPED : has(path, "soul") ? SOUL
				: has(path, "basalt", "ash", "obsidian") ? BASALT : WASTES;
		} else if (biome.is(BiomeTags.IS_END)) {
			return has(path, "chorus") ? CHORUS : has(path, "crystal", "starlit") ? CRYSTAL : has(path, "spires") ? MOUNTAIN : has(path, "amber") ? SAVANNA : END;
		}
		float temperature = biome.value().getBaseTemperature();
		if (biome.is(BiomeTags.IS_DEEP_OCEAN)) {
			return DEEP;
		} else if (biome.is(BiomeTags.IS_OCEAN)) {
			return SEA;
		} else if (biome.is(BiomeTags.IS_RIVER)) {
			return RIVER;
		} else if (biome.is(BiomeTags.IS_BEACH)) {
			return BEACH;
		} else if (biome.is(ConventionalBiomeTags.IS_MOUNTAIN) || has(path, "peak", "mountain", "slope", "spire", "windswept", "karst", "alpine", "glacier")) {
			return MOUNTAIN;
		} else if (biome.is(BiomeTags.IS_BADLANDS) || has(path, "canyon", "badland", "volcanic")) {
			return BADLANDS;
		} else if (has(path, "desert", "dune", "salt_flat")) {
			return DESERT;
		} else if (biome.is(BiomeTags.IS_JUNGLE)) {
			return JUNGLE;
		} else if (has(path, "swamp", "marsh", "bog", "fen")) {
			return SWAMP;
		} else if (biome.is(BiomeTags.IS_SAVANNA) || has(path, "steppe", "shrub")) {
			return SAVANNA;
		} else if (biome.is(BiomeTags.IS_TAIGA) || has(path, "taiga", "redwood", "pine", "fir")) {
			return CONIFER;
		} else if (temperature < 0.15f) {
			return SNOW;
		} else if (biome.is(BiomeTags.IS_FOREST) || has(path, "forest", "woods", "grove", "valley")) {
			return FOREST;
		}
		return PLAINS;
	}

	private static boolean has(String path, String... words) {
		for (String word : words) {
			if (path.contains(word)) {
				return true;
			}
		}
		return false;
	}
}
