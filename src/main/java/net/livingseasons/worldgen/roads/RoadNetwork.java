package net.livingseasons.worldgen.roads;

import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.BiomeLookup;
import net.livingseasons.worldgen.TerrainDensity;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.trees.GiantTreeStructure;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import org.jspecify.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Works out which villages are connected, and by which roads, for any part of the world. Everything follows from
 * the seed, so the answer never depends on which chunks were generated first. Finished roads are also saved in the
 * world folder: a half-explored road keeps its route after a Minecraft or mod update.
 *
 * <p>Called from many chunk threads at once. Each village and road is worked out by the first thread that needs it
 * while the others wait for that one result.
 */
final class RoadNetwork {
	/** Longest straight distance between two villages that a road will bridge. */
	static final int MAX_DISTANCE = 1400;
	/** How much longer than the straight line a road may run, as an ellipse around both villages. */
	static final double DETOUR = 1.3;
	private static final int TILE = 16;
	/** Height of one cell of terrain noise. */
	private static final int CELL = 8;
	/** How far above an expected height the search for the ground starts. */
	private static final int SEARCH = 32;

	private final ServerLevel level;
	private final ChunkGenerator generator;
	private final ChunkGeneratorStructureState state;
	private final RandomState random;
	private final @Nullable TerrainDensity density;
	private final Path folder;
	private final List<StructureSet> villageSets = new ArrayList<>();

	private final List<RandomSpreadStructurePlacement> giantTrees = new ArrayList<>();

	private record Cell(int set, int x, int z) {
	}

	/** Two connected villages, always in the same order. */
	record Link(Village a, Village b) {
		boolean reaches(double x, double z, double margin) {
			return a.distanceTo(x, z) + b.distanceTo(x, z) <= a.distanceTo(b.x, b.z) * DETOUR + 2 * margin;
		}

		String name() {
			return a.chunkX + "." + a.chunkZ + "_" + b.chunkX + "." + b.chunkZ;
		}
	}

	private final ConcurrentHashMap<Cell, CompletableFuture<Optional<Village>>> villages = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, CompletableFuture<List<Link>>> links = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, CompletableFuture<Optional<Road>>> roads = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, CompletableFuture<List<Road>>> tiles = new ConcurrentHashMap<>();

	private final ConcurrentHashMap<Long, Holder<Biome>> bridgeBiomes = new ConcurrentHashMap<>();

	private final Set<Long> ahead = ConcurrentHashMap.newKeySet();
	private final ExecutorService planner = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "Living Seasons road planner");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	RoadNetwork(ServerLevel level, Path folder) {
		this.level = level;
		this.folder = folder;
		generator = level.getChunkSource().getGenerator();
		state = level.getChunkSource().getGeneratorState();
		random = level.getChunkSource().randomState();
		density = Compat.terrainDensity(generator, random);
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			boolean village = set.value().structures().stream().anyMatch(entry -> entry.structure().is(StructureTags.VILLAGE));
			if (village && set.value().placement() instanceof RandomSpreadStructurePlacement) {
				villageSets.add(set.value());
			}
			if (WorldSettings.active().giantTrees > 0 && set.value().placement() instanceof RandomSpreadStructurePlacement placement
					&& set.value().structures().stream().anyMatch(entry -> entry.structure().value() instanceof GiantTreeStructure)) {
				giantTrees.add(placement);
			}
		}
	}

	int seaLevel() {
		return generator.getSeaLevel();
	}

	int maxY() {
		return level.getMinY() + level.getHeight() - 1;
	}

	long seed() {
		return state.getLevelSeed();
	}

	/**
	 * Height of the top solid block, before trees and buildings, to within a block or two. Below sea level this is the
	 * river or sea bed. Asking the generator for a whole column is exact but takes milliseconds on some versions, far too
	 * slow for the thousands of places a road looks at, so this only looks around an expected height.
	 *
	 * @param near a height nearby, or the world's top to search from the sky down
	 */
	int ground(int x, int z, int near) {
		if (density == null) {
			return exactGround(x, z);
		}
		// Terrain noise is worked out on the corners of 4 by 8 blocks and blended in between: stay on those corners.
		int cx = x & ~3;
		int cz = z & ~3;
		int bottom = level.getMinY();
		int y = Math.min(near + SEARCH, maxY()) - bottom & ~(CELL - 1);
		double above = density.at(cx, bottom + y, cz);
		if (above > 0) {
			// Higher than expected: climb out into the air.
			double below = above;
			while (above > 0 && bottom + y + CELL <= maxY()) {
				below = above;
				y += CELL;
				above = density.at(cx, bottom + y, cz);
			}
			return above > 0 ? maxY() : surface(bottom + y - CELL, below, above);
		}
		while (y >= CELL) {
			y -= CELL;
			double below = density.at(cx, bottom + y, cz);
			if (below > 0) {
				return surface(bottom + y, below, above);
			}
			above = below;
		}
		return bottom;
	}

	private static int surface(int y, double below, double above) {
		return y + (int) (CELL * below / (below - above));
	}

	/**
	 * Whether a giant tree may stand within some blocks of a position. It only looks at where one can start, not whether
	 * the land there really grows one: that takes many exact heights, and a bend around an empty spot does no harm.
	 */
	boolean giantTreeNear(double x, double z, int distance) {
		int chunkX = (int) Math.floor(x) >> 4;
		int chunkZ = (int) Math.floor(z) >> 4;
		int reach = (distance >> 4) + 1;
		for (RandomSpreadStructurePlacement placement : giantTrees) {
			for (int cx = chunkX - reach; cx <= chunkX + reach; cx++) {
				for (int cz = chunkZ - reach; cz <= chunkZ + reach; cz++) {
					if (Math.hypot((cx << 4) + 8 - x, (cz << 4) + 8 - z) > distance) {
						continue;
					}
					ChunkPos start = placement.getPotentialStructureChunk(state.getLevelSeed(), cx, cz);
					if (start.x() == cx && start.z() == cz && placement.isStructureChunk(state, cx, cz)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** The biome where a bridge starts, so that all of it can be built from the same wood, however far apart its chunks are. */
	Holder<Biome> bridgeBiome(Road road, int index) {
		int start = road.bridgeStart[index];
		int x = (int) Math.floor(road.x[start]);
		int z = (int) Math.floor(road.z[start]);
		return bridgeBiomes.computeIfAbsent(ChunkPos.pack(x, z),
			key -> Compat.biomeLookup(generator, random).at(x >> 2, road.y[start] >> 2, z >> 2));
	}

	/** The same height, exactly as the generator works it out. */
	int exactGround(int x, int z) {
		return generator.getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random) - 1;
	}

	/** The roads that can touch a chunk. */
	List<Road> near(int chunkX, int chunkZ) {
		int tileX = Math.floorDiv(chunkX, TILE);
		int tileZ = Math.floorDiv(chunkZ, TILE);
		long key = ChunkPos.pack(tileX, tileZ);
		if (!tiles.containsKey(key)) {
			planAhead(tileX, tileZ);
		}
		List<Road> found = once(tiles, key, () -> roadsInTile(tileX, tileZ));
		if (found.isEmpty()) {
			return found;
		}
		List<Road> here = new ArrayList<>(found.size());
		for (Road road : found) {
			if (road.pointsNear(chunkX, chunkZ) != null) {
				here.add(road);
			}
		}
		return here;
	}

	/** The same, but only if that is known already. If not, it is worked out in the background for a later look. */
	List<Road> known(int chunkX, int chunkZ) {
		int tileX = Math.floorDiv(chunkX, TILE);
		int tileZ = Math.floorDiv(chunkZ, TILE);
		long key = ChunkPos.pack(tileX, tileZ);
		CompletableFuture<List<Road>> tile = tiles.get(key);
		if (tile != null) {
			return tile.isDone() && !tile.isCompletedExceptionally() ? tile.join() : List.of();
		}
		if (ahead.add(key)) {
			try {
				planner.execute(() -> once(tiles, key, () -> roadsInTile(tileX, tileZ)));
			} catch (RejectedExecutionException e) {
				return List.of();
			}
		}
		return List.of();
	}

	/** Plans the surrounding tiles on a quiet background thread, so chunks rarely have to wait for a road. */
	private void planAhead(int tileX, int tileZ) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int x = tileX + dx;
				int z = tileZ + dz;
				long key = ChunkPos.pack(x, z);
				if ((dx != 0 || dz != 0) && !tiles.containsKey(key) && ahead.add(key)) {
					try {
						planner.execute(() -> once(tiles, key, () -> roadsInTile(x, z)));
					} catch (RejectedExecutionException e) {
						return;
					}
				}
			}
		}
	}

	/** Stops planning ahead when the world closes. */
	void close() {
		planner.shutdownNow();
	}

	private List<Road> roadsInTile(int tileX, int tileZ) {
		int size = TILE * 16;
		double cx = (tileX + 0.5) * size;
		double cz = (tileZ + 0.5) * size;
		double margin = size * 0.71 + Road.REACH;
		List<Road> found = new ArrayList<>();
		for (Village village : villagesWithin(cx, cz, MAX_DISTANCE * (1 + DETOUR) / 2 + margin)) {
			for (Link link : linksOf(village)) {
				// Every link belongs to both of its villages: handle it at the first one.
				if (link.a == village && link.reaches(cx, cz, margin)) {
					road(link).ifPresent(road -> {
						for (long chunk : road.chunks()) {
							if (Math.floorDiv(ChunkPos.getX(chunk), TILE) == tileX && Math.floorDiv(ChunkPos.getZ(chunk), TILE) == tileZ) {
								found.add(road);
								break;
							}
						}
					});
				}
			}
		}
		return List.copyOf(found);
	}

	/** Villages whose centre is within a distance, in a fixed order. */
	List<Village> villagesWithin(double x, double z, double distance) {
		List<Village> found = new ArrayList<>();
		for (int set = 0; set < villageSets.size(); set++) {
			int cell = ((RandomSpreadStructurePlacement) villageSets.get(set).placement()).spacing();
			// Village centres can lie a few chunks away from the chunk they start in.
			double reach = distance + 96;
			int minX = Math.floorDiv((int) Math.floor((x - reach) / 16), cell);
			int maxX = Math.floorDiv((int) Math.floor((x + reach) / 16), cell);
			int minZ = Math.floorDiv((int) Math.floor((z - reach) / 16), cell);
			int maxZ = Math.floorDiv((int) Math.floor((z + reach) / 16), cell);
			for (int cellX = minX; cellX <= maxX; cellX++) {
				for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
					village(new Cell(set, cellX, cellZ)).filter(v -> v.distanceTo(x, z) <= distance).ifPresent(found::add);
				}
			}
		}
		return found;
	}

	private Optional<Village> village(Cell cell) {
		return once(villages, cell, () -> {
			StructureSet set = villageSets.get(cell.set);
			RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) set.placement();
			ChunkPos chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), cell.x * placement.spacing(), cell.z * placement.spacing());
			if (!placement.isStructureChunk(state, chunk.x(), chunk.z())) {
				return Optional.empty();
			}
			return villageIn(set, chunk);
		});
	}

	/** Surface biomes where a village starting in this chunk can have its first building. Rules out most chunks quickly. */
	private Set<Holder<Biome>> biomesAround(ChunkPos chunk) {
		BiomeLookup lookup = Compat.biomeLookup(generator, random);
		int y = ground(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), seaLevel() + SEARCH);
		Set<Holder<Biome>> found = new HashSet<>();
		for (int dx = -24; dx <= 40; dx += 8) {
			for (int dz = -24; dz <= 40; dz += 8) {
				found.add(lookup.at(chunk.getMinBlockX() + dx >> 2, y >> 2, chunk.getMinBlockZ() + dz >> 2));
			}
		}
		return found;
	}

	/** The village a structure set puts in a chunk. This makes the same draw as ChunkGenerator.createStructures. */
	private Optional<Village> villageIn(StructureSet set, ChunkPos chunk) {
		List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.structures());
		WorldgenRandom draw = new WorldgenRandom(new LegacyRandomSource(0L));
		draw.setLargeFeatureSeed(state.getLevelSeed(), chunk.x(), chunk.z());
		int total = left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
		Set<Holder<Biome>> biomes = biomesAround(chunk);
		while (!left.isEmpty()) {
			int index = 0;
			if (set.structures().size() > 1) {
				int choice = draw.nextInt(total);
				while ((choice -= left.get(index).weight()) >= 0) {
					index++;
				}
			}
			StructureSet.StructureSelectionEntry picked = left.remove(index);
			total -= picked.weight();
			Structure structure = picked.structure().value();
			if (Collections.disjoint(biomes, structure.biomes().stream().toList())) {
				continue;
			}
			Optional<Structure.GenerationStub> point = structure.findValidGenerationPoint(Compat.structureContext(level, generator, state, structure, chunk));
			if (point.isPresent()) {
				return picked.structure().is(StructureTags.VILLAGE) ? Optional.of(new Village(chunk, point.get())) : Optional.empty();
			}
		}
		return Optional.empty();
	}

	/**
	 * The villages connected to one village. Two villages are connected when no third village is closer to both of
	 * them. That gives a natural network: near neighbours are linked, and there are no pointless parallel roads.
	 */
	List<Link> linksOf(Village village) {
		return once(links, ChunkPos.pack(village.chunkX, village.chunkZ), () -> {
			List<Village> around = villagesWithin(village.x, village.z, MAX_DISTANCE);
			List<Link> found = new ArrayList<>();
			for (Village other : around) {
				double distance = village.distanceTo(other.x, other.z);
				if (same(village, other)) {
					continue;
				}
				boolean closest = true;
				for (Village third : around) {
					if (!same(third, village) && !same(third, other)
							&& Math.max(third.distanceTo(village.x, village.z), third.distanceTo(other.x, other.z)) < distance) {
						closest = false;
						break;
					}
				}
				if (closest) {
					found.add(first(village, other) ? new Link(village, other) : new Link(other, village));
				}
			}
			return List.copyOf(found);
		});
	}

	private static boolean same(Village a, Village b) {
		return a.chunkX == b.chunkX && a.chunkZ == b.chunkZ;
	}

	private static boolean first(Village a, Village b) {
		return a.chunkX != b.chunkX ? a.chunkX < b.chunkX : a.chunkZ < b.chunkZ;
	}

	/** The road for a link, or empty if the land between the two villages allows none. */
	Optional<Road> road(Link link) {
		return once(roads, link.name(), () -> {
			Path file = folder.resolve(link.name() + ".road");
			Optional<Road> saved = load(file);
			if (saved != null) {
				return saved;
			}
			long start = System.nanoTime();
			Optional<Road> planned;
			try {
				planned = Optional.ofNullable(new RoadPlanner(this, link.a, link.b).plan());
			} catch (RuntimeException e) {
				// A missing road is better than a chunk that cannot generate.
				LivingSeasons.LOGGER.error("Could not plan road {}, leaving it out", link.name(), e);
				return Optional.empty();
			}
			LivingSeasons.LOGGER.debug("Road {}: {} blocks, planned in {} ms", link.name(),
				planned.map(r -> r.length).orElse(0), (System.nanoTime() - start) / 1_000_000);
			save(file, planned);
			return planned;
		});
	}

	/** A saved road, empty if the link was found impossible, or null if it was never planned. */
	private static Optional<Road> load(Path file) {
		if (!Files.exists(file)) {
			return null;
		}
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
			return in.readBoolean() ? Optional.of(Road.read(in)) : Optional.empty();
		} catch (IOException e) {
			LivingSeasons.LOGGER.warn("Could not read road {}, planning it again", file, e);
			return null;
		}
	}

	private static void save(Path file, Optional<Road> road) {
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp))))) {
				out.writeBoolean(road.isPresent());
				if (road.isPresent()) {
					road.get().write(out);
				}
			}
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LivingSeasons.LOGGER.warn("Could not save road {}", file, e);
		}
	}

	/** Computes a value once. Other threads that ask meanwhile wait for the first one. */
	private static <K, V> V once(ConcurrentHashMap<K, CompletableFuture<V>> cache, K key, Supplier<V> compute) {
		CompletableFuture<V> known = cache.get(key);
		if (known != null) {
			return known.join();
		}
		CompletableFuture<V> mine = new CompletableFuture<>();
		known = cache.putIfAbsent(key, mine);
		if (known != null) {
			return known.join();
		}
		try {
			V value = compute.get();
			mine.complete(value);
			return value;
		} catch (Throwable t) {
			// Do not remember a failure, and do not leave the waiting threads hanging.
			cache.remove(key, mine);
			mine.completeExceptionally(t);
			throw t;
		}
	}
}
