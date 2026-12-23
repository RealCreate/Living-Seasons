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
import java.util.concurrent.CancellationException;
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
	/** Longest straight distance between two villages that a road will bridge, and the shorter one of the first layout. */
	private static final int MAX_DISTANCE = 2000;
	private static final int FIRST_MAX_DISTANCE = 1400;
	/** A road between two villages is left out if going through a third one is at most this much longer. */
	private static final double WAY_ROUND = 1.25;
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
	/** The rules the world was made with, see {@link VillageRoads}. */
	private final int layout;
	private final int maxDistance;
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
	private final ConcurrentHashMap<String, CompletableFuture<Optional<Road>>> drafts = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, CompletableFuture<List<Road>>> tiles = new ConcurrentHashMap<>();

	private final ConcurrentHashMap<Long, Holder<Biome>> biomes = new ConcurrentHashMap<>();

	private volatile boolean closed;
	private final Set<Long> ahead = ConcurrentHashMap.newKeySet();
	private final ExecutorService planner = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "Living Seasons road planner");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	RoadNetwork(ServerLevel level, Path folder, int layout) {
		this.level = level;
		this.folder = folder;
		this.layout = layout;
		this.maxDistance = layout == 1 ? FIRST_MAX_DISTANCE : MAX_DISTANCE;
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

	/** Whether roads are mined through mountains in this world. */
	boolean mines() {
		return layout >= 2;
	}

	/** Whether roads that meet ease to the same height there. In older worlds that would leave steps next to finished land. */
	boolean joinsRoads() {
		return layout >= 2;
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
		return biome(road, road.bridgeStart[index]);
	}

	/** The biome at a point of a road, without looking at chunks. */
	Holder<Biome> biome(Road road, int start) {
		int x = (int) Math.floor(road.x[start]);
		int z = (int) Math.floor(road.z[start]);
		return biomes.computeIfAbsent(ChunkPos.pack(x, z),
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
		List<Road> found = once(tiles, key, () -> roadsInTile(tileX, tileZ, true));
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
				planner.execute(() -> planLater(tileX, tileZ));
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
						planner.execute(() -> planLater(x, z));
					} catch (RejectedExecutionException e) {
						return;
					}
				}
			}
		}
	}

	/**
	 * Stops planning ahead when the world closes. Never interrupts the thread: if it is reading a village from Minecraft's
	 * own file just then, Java would close that file, and no other world would load until the game is started again.
	 */
	void close() {
		closed = true;
		planner.shutdown();
	}

	/** Works out a tile on the background thread, unless the world closes first. */
	private void planLater(int tileX, int tileZ) {
		if (closed) {
			return;
		}
		try {
			once(tiles, ChunkPos.pack(tileX, tileZ), () -> roadsInTile(tileX, tileZ, false));
		} catch (CancellationException e) {
			LivingSeasons.LOGGER.debug("Stopped planning roads, the world is closing");
		}
	}

	/** The roads that touch a tile. In a hurry, when a chunk waits for them, they are planned on several threads at once. */
	private List<Road> roadsInTile(int tileX, int tileZ, boolean hurry) {
		int size = TILE * 16;
		double cx = (tileX + 0.5) * size;
		double cz = (tileZ + 0.5) * size;
		double margin = size * 0.71 + Road.REACH;
		List<Link> links = new ArrayList<>();
		for (Village village : villagesWithin(cx, cz, maxDistance * (1 + DETOUR) / 2 + margin)) {
			for (Link link : linksOf(village)) {
				// Every link belongs to both of its villages: handle it at the first one.
				if (link.a == village && link.reaches(cx, cz, margin)) {
					links.add(link);
				}
			}
		}
		return (hurry ? links.parallelStream() : links.stream()).map(link -> {
			if (!hurry && closed) {
				throw new CancellationException();
			}
			return road(link);
		}).flatMap(Optional::stream).filter(road -> {
			for (long chunk : road.chunks()) {
				if (Math.floorDiv(ChunkPos.getX(chunk), TILE) == tileX && Math.floorDiv(ChunkPos.getZ(chunk), TILE) == tileZ) {
					return true;
				}
			}
			return false;
		}).toList();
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

	/** The villages connected to one village. */
	List<Link> linksOf(Village village) {
		return once(links, ChunkPos.pack(village.chunkX, village.chunkZ), () -> {
			List<Village> around = villagesWithin(village.x, village.z, maxDistance);
			List<Link> found = new ArrayList<>();
			for (Village other : around) {
				if (same(village, other)) {
					continue;
				}
				if (layout == 1 ? closest(village, other, around) : neighbours(village, other)) {
					found.add(first(village, other) ? new Link(village, other) : new Link(other, village));
				}
			}
			return List.copyOf(found);
		});
	}

	/** The rule of the first layout: no third village is closer to both. */
	private static boolean closest(Village a, Village b, List<Village> around) {
		double distance = a.distanceTo(b.x, b.z);
		for (Village third : around) {
			if (!same(third, a) && !same(third, b) && Math.max(third.distanceTo(a.x, a.z), third.distanceTo(b.x, b.z)) < distance) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Whether two villages are neighbours: they share a side when the villages are joined into a web of triangles
	 * (a Delaunay triangulation), and no village in between is nearly on the way. So every village is linked to the
	 * nearest ones all around it, no road runs past a village to one behind it, and no two links cross.
	 */
	private boolean neighbours(Village a, Village b) {
		double distance = a.distanceTo(b.x, b.z);
		double left = 0;
		double right = 0;
		// The same villages, whichever of the two asks.
		for (Village third : villagesWithin((a.x + b.x) / 2, (a.z + b.z) / 2, distance)) {
			if (same(third, a) || same(third, b)) {
				continue;
			}
			double toA = third.distanceTo(a.x, a.z);
			double toB = third.distanceTo(b.x, b.z);
			if (Math.max(toA, toB) < distance && toA + toB < distance * WAY_ROUND) {
				return false;
			}
			double angle = Math.acos(Math.clamp(((a.x - third.x) * (b.x - third.x) + (a.z - third.z) * (b.z - third.z)) / Math.max(1, toA * toB), -1, 1));
			if ((b.x - a.x) * (third.z - a.z) - (b.z - a.z) * (third.x - a.x) > 0) {
				left = Math.max(left, angle);
			} else {
				right = Math.max(right, angle);
			}
		}
		// No village lies inside the smallest circle through both that has none on one side.
		return left + right <= Math.PI;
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
				planned = joinsRoads() ? settled(link) : draft(link);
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

	/** The road for a link as if it were the only one. */
	private Optional<Road> draft(Link link) {
		return once(drafts, link.name(), () -> Optional.ofNullable(new RoadPlanner(this, link.a, link.b, List.of()).plan()));
	}

	/**
	 * The road for a link, moved out of the way where its bridges and mines would run into another road, or a road into
	 * them. Of two such roads the one with the later name moves. It only looks at drafts, so the outcome does not depend
	 * on which road is asked for first.
	 */
	private Optional<Road> settled(Link link) {
		Optional<Road> draft = draft(link);
		if (draft.isEmpty()) {
			return draft;
		}
		List<Road> others = new ArrayList<>();
		for (Village village : villagesWithin((link.a.x + link.b.x) / 2, (link.a.z + link.b.z) / 2, link.a.distanceTo(link.b.x, link.b.z) / 2 + maxDistance / 2)) {
			for (Link other : linksOf(village)) {
				if (other.a == village && other.name().compareTo(link.name()) < 0 && close(link, other)) {
					draft(other).ifPresent(others::add);
				}
			}
		}
		Road best = draft.get();
		List<double[]> clashes = best.clashes(others);
		int fewest = clashes.size();
		List<double[]> avoid = new ArrayList<>();
		for (int attempt = 0; attempt < 3 && !clashes.isEmpty(); attempt++) {
			avoid.addAll(clashes);
			Road next = new RoadPlanner(this, link.a, link.b, avoid).plan();
			if (next == null) {
				break;
			}
			clashes = next.clashes(others);
			if (clashes.size() < fewest) {
				fewest = clashes.size();
				best = next;
			}
		}
		return Optional.of(best);
	}

	/** Whether the roads of two links may meet: they share a village, or pass within a few hundred blocks. */
	private static boolean close(Link link, Link other) {
		return same(link.a, other.a) || same(link.a, other.b) || same(link.b, other.a) || same(link.b, other.b)
			|| Math.min(Math.min(apart(other.a, link), apart(other.b, link)), Math.min(apart(link.a, other), apart(link.b, other))) < 250;
	}

	/** How far a village is from the straight line of a link. */
	private static double apart(Village village, Link link) {
		double dx = link.b.x - link.a.x;
		double dz = link.b.z - link.a.z;
		double t = Math.clamp(((village.x - link.a.x) * dx + (village.z - link.a.z) * dz) / Math.max(1, dx * dx + dz * dz), 0, 1);
		return village.distanceTo(link.a.x + dx * t, link.a.z + dz * t);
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
