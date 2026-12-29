package net.livingseasons.worldgen.roads;

import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.BiomeLookup;
import net.livingseasons.worldgen.TerrainDensity;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.ground.GroundShape;
import net.livingseasons.worldgen.rivers.RiverCaves;
import net.livingseasons.worldgen.trees.GiantTreeStructure;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import org.jspecify.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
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
	/** Every village gets this many roads where the land allows it at all. */
	private static final int LEAST_ROADS = 2;
	/** How the files of roads end that were planned after the others. */
	private static final String LATE = "_late.road";
	/** A road between two villages is left out if going through a third one is at most this much longer. */
	private static final double WAY_ROUND = 1.25;
	/** How much longer than the straight line a road may run, as an ellipse around both villages. */
	static final double DETOUR = 1.3;
	private static final int TILE = 16;

	private final ServerLevel level;
	private final ChunkGenerator generator;
	private final ChunkGeneratorStructureState state;
	private final RandomState random;
	private final @Nullable TerrainDensity density;
	private final @Nullable RiverCaves caves;
	private final Path folder;
	/** The rules the world was made with, see {@link VillageRoads}. */
	private final int layout;
	private final int maxDistance;
	private final List<StructureSet> villageSets = new ArrayList<>();

	private final List<RandomSpreadStructurePlacement> giantTrees = new ArrayList<>();
	/** Everything else that stands on the land. */
	private final List<StructureSet> buildingSets = new ArrayList<>();
	private static final int SITE_TILE = 128;
	/** Furthest that a structure stretches from the chunk it starts in. */
	private static final int SITE_REACH = 144;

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
	private final ConcurrentHashMap<String, CompletableFuture<Optional<Road>>> lateRoads = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, CompletableFuture<Optional<Road>>> drafts = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, CompletableFuture<List<Road>>> tiles = new ConcurrentHashMap<>();
	/** Where the wayshrine at each end of a road stands, see {@link OldStones}. */
	final ConcurrentHashMap<Road, Map<Integer, Optional<OldStones.Place>>> wayshrines = new ConcurrentHashMap<>();

	private final ConcurrentHashMap<Long, CompletableFuture<List<Site>>> sites = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Cell, CompletableFuture<Optional<Site>>> built = new ConcurrentHashMap<>();

	/** Furthest from the middle of a village that the land is shaped to its houses. */
	private static final int VILLAGE_LAND = 230;
	private final ConcurrentHashMap<Long, CompletableFuture<Optional<GroundShape>>> shapes = new ConcurrentHashMap<>();

	/** Heights of the land in each chunk, one for every 4 by 4 blocks, see {@link #quickLand}. */
	private final ConcurrentHashMap<Long, short[]> lands = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, Boolean> treeStarts = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, Holder<Biome>> biomes = new ConcurrentHashMap<>();

	/** Marks a column that no road runs through. */
	static final short NO_ROAD = Short.MIN_VALUE;
	private static final short[] NOWHERE = new short[256];
	static {
		Arrays.fill(NOWHERE, NO_ROAD);
	}
	private final ConcurrentHashMap<Long, short[]> surfaces = new ConcurrentHashMap<>();

	/** Saved roads that were read for a map. */
	private final ConcurrentHashMap<String, Optional<Road>> drawn = new ConcurrentHashMap<>();

	private volatile boolean closed;
	private final Set<Long> ahead = ConcurrentHashMap.newKeySet();
	private final ExecutorService planner = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "Living Seasons road planner");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	/** Search for difficult roads side by side. What runs here never waits for another road, so the threads cannot block each other. */
	private final ExecutorService searchers = Executors.newFixedThreadPool(Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 1, 4), task -> {
		Thread thread = new Thread(task, "Living Seasons road search");
		thread.setDaemon(true);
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
		caves = RiverCaves.of(generator, random);
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			boolean village = set.value().structures().stream().anyMatch(entry -> entry.structure().is(StructureTags.VILLAGE));
			if (village && set.value().placement() instanceof RandomSpreadStructurePlacement) {
				villageSets.add(set.value());
			}
			if (!village && set.value().placement() instanceof RandomSpreadStructurePlacement && set.value().structures().stream()
					.anyMatch(entry -> standsOnLand(entry.structure().value()) && !(entry.structure().value() instanceof GiantTreeStructure))) {
				buildingSets.add(set.value());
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

	/** Whether roads to the same village join on the way, and stay clear of buildings, bays and holes. */
	boolean sharesRoads() {
		return layout >= 3;
	}

	/** Whether roads know every building on the land, whichever step it is placed in, and that a village at sea needs none. */
	private boolean seesEveryBuilding() {
		return layout >= 6;
	}

	/** Whether a structure is a building that roads go round. The first layouts that did only knew those of the usual step. */
	private boolean standsOnLand(Structure structure) {
		return switch (structure.step()) {
			case SURFACE_STRUCTURES -> true;
			case LOCAL_MODIFICATIONS, FLUID_SPRINGS, VEGETAL_DECORATION, TOP_LAYER_MODIFICATION -> seesEveryBuilding();
			default -> false;
		};
	}

	/** Whether routes wind up steep slopes instead of trying to go straight, so that more villages get a road. */
	boolean climbs() {
		return layout >= 9;
	}

	/** Whether a village that has too few roads gets long bridges over the sea and long mines. */
	boolean persists() {
		return layout >= 10;
	}

	/** Free blocks to each side of the middle of a road: two carts can pass each other since layout 8. */
	int half() {
		return layout >= 8 ? Road.WIDE : Road.NARROW;
	}

	/** Whether roads, bridges and mines may use every kind of wood, not just the first six. */
	boolean everyWood() {
		return layout >= 4;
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
		return density.ground(x, z, near, level.getMinY(), maxY());
	}

	/** The top of the cave that a river runs through under a place, or far below everything where there is none. */
	int caveTop(double x, double z) {
		return caves == null ? Integer.MIN_VALUE : caves.top((int) Math.floor(x), (int) Math.floor(z));
	}

	/**
	 * Whether a giant tree may stand within some blocks of a position. It only looks at where one can start, not whether
	 * the land there really grows one: that takes many exact heights, and a bend around an empty spot does no harm.
	 */
	boolean giantTreeNear(double x, double z, int distance) {
		int chunkX = (int) Math.floor(x) >> 4;
		int chunkZ = (int) Math.floor(z) >> 4;
		int reach = (distance >> 4) + 1;
		for (int cx = chunkX - reach; cx <= chunkX + reach; cx++) {
			for (int cz = chunkZ - reach; cz <= chunkZ + reach; cz++) {
				if (Math.hypot((cx << 4) + 8 - x, (cz << 4) + 8 - z) <= distance && giantTreeStarts(cx, cz)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Remembered, because finding out that no village stands too close to a tree is slow and roads ask for the same places a lot. */
	private boolean giantTreeStarts(int chunkX, int chunkZ) {
		if (giantTrees.isEmpty()) {
			return false;
		}
		return treeStarts.computeIfAbsent(ChunkPos.pack(chunkX, chunkZ), key -> {
			for (RandomSpreadStructurePlacement placement : giantTrees) {
				ChunkPos start = placement.getPotentialStructureChunk(state.getLevelSeed(), chunkX, chunkZ);
				if (start.x() == chunkX && start.z() == chunkZ && placement.isStructureChunk(state, chunkX, chunkZ)) {
					return true;
				}
			}
			return false;
		});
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

	/** The height from {@link #ground}, as the land lies once it is shaped to the houses of the villages around. */
	int land(int x, int z, int near) {
		return shaped(x, z, ground(x, z, near));
	}

	/**
	 * The height of the land for the 4 by 4 blocks around a position, remembered for all roads. It is always looked up in the
	 * same way, so it does not matter which road asks first.
	 */
	int quickLand(int x, int z) {
		short[] chunk = lands.computeIfAbsent(ChunkPos.pack(x >> 4, z >> 4), key -> {
			short[] fresh = new short[16];
			Arrays.fill(fresh, NO_ROAD);
			return fresh;
		});
		int cell = (x >> 2 & 3) << 2 | z >> 2 & 3;
		if (chunk[cell] == NO_ROAD) {
			int near = cell == 0 ? maxY() : quickLand(x & ~15, z & ~15);
			chunk[cell] = (short) land(x & ~3, z & ~3, near);
		}
		return chunk[cell];
	}

	/** The same, from the exact height. */
	int exactLand(int x, int z) {
		return shaped(x, z, exactGround(x, z));
	}

	private int shaped(int x, int z, int ground) {
		if (layout < 7) {
			return ground;
		}
		ChunkPos chunk = new ChunkPos(x >> 4, z >> 4);
		GroundShape shape = once(shapes, chunk.pack(), () -> Optional.ofNullable(GroundShape.of(villagesWithin(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), VILLAGE_LAND)
			.stream().map(Village::site).filter(Objects::nonNull).toList(), seed(), chunk))).orElse(null);
		return shape == null ? ground : shape.moved(x, z, ground);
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

	/**
	 * Height of the road surface in each column of a chunk, counted x first, or {@link #NO_ROAD}. Null as long as the roads
	 * here are not known. Never waits for them.
	 */
	short @Nullable [] surface(int chunkX, int chunkZ) {
		long key = ChunkPos.pack(chunkX, chunkZ);
		short[] found = surfaces.get(key);
		if (found != null) {
			return found;
		}
		CompletableFuture<List<Road>> tile = tiles.get(ChunkPos.pack(Math.floorDiv(chunkX, TILE), Math.floorDiv(chunkZ, TILE)));
		List<Road> near = known(chunkX, chunkZ).stream().filter(road -> road.pointsNear(chunkX, chunkZ) != null).toList();
		if (tile == null || !tile.isDone()) {
			return null;
		}
		found = NOWHERE;
		for (int i = 0; i < 256 && !near.isEmpty(); i++) {
			int x = (chunkX << 4) + (i >> 4);
			int z = (chunkZ << 4) + (i & 15);
			RoadBuilder.Spot spot = RoadBuilder.nearest(near, chunkX, chunkZ, x, z);
			if (spot == null || spot.road().kind[spot.index()] == Road.TUNNEL) {
				continue;
			}
			boolean bridge = spot.road().kind[spot.index()] == Road.BRIDGE;
			if (spot.distance() > spot.road().half + (bridge ? 0.6 : 0.2)) {
				continue;
			}
			if (found == NOWHERE) {
				found = NOWHERE.clone();
			}
			found[i] = (short) (bridge ? spot.road().deck(spot.index(), this) : RoadBuilder.height(this, near, chunkX, chunkZ, spot, x, z));
		}
		surfaces.put(key, found);
		return found;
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
		searchers.shutdown();
	}

	/** The road of the first search in line that is done. Those behind it do not count, and are left out if they have not started. */
	@Nullable Road firstDone(List<Supplier<RoadPlanner.Try>> searches) {
		AtomicInteger first = new AtomicInteger(searches.size());
		List<CompletableFuture<RoadPlanner.Try>> results = new ArrayList<>();
		for (int i = 0; i < searches.size(); i++) {
			int number = i;
			Supplier<RoadPlanner.Try> search = () -> {
				if (first.get() < number) {
					return null;
				}
				RoadPlanner.Try found = searches.get(number).get();
				if (found.done()) {
					first.accumulateAndGet(number, Math::min);
				}
				return found;
			};
			try {
				results.add(CompletableFuture.supplyAsync(search, searchers));
			} catch (RejectedExecutionException e) {
				// The world is closing, so finish this road here.
				results.add(CompletableFuture.completedFuture(search.get()));
			}
		}
		for (CompletableFuture<RoadPlanner.Try> result : results) {
			RoadPlanner.Try found = result.join();
			if (found != null && found.done()) {
				return found.road();
			}
		}
		return null;
	}

	/** Works something out on the background thread. If the world closes first, it is cancelled. */
	<T> CompletableFuture<T> later(Supplier<T> work) {
		try {
			return CompletableFuture.supplyAsync(() -> {
				if (closed) {
					throw new CancellationException();
				}
				return work.get();
			}, planner);
		} catch (RejectedExecutionException e) {
			return CompletableFuture.failedFuture(e);
		}
	}

	/** The road for a link if it was planned before, by whoever made the land around it. Plans nothing. */
	@Nullable Road ready(Link link) {
		CompletableFuture<Optional<Road>> known = roads.get(link.name());
		if (known != null ? !known.isDone() || known.isCompletedExceptionally() : !isSaved(link)) {
			return null;
		}
		return road(link).orElse(null);
	}

	private boolean isSaved(Link link) {
		Optional<Road> saved = load(folder.resolve(link.name() + ".road"));
		return saved != null && (saved.isPresent() || !persists() || Files.exists(folder.resolve(link.name() + LATE)));
	}

	/** The connected villages whose road may come near a place, each once. */
	List<Link> linksNear(double x, double z, double margin) {
		List<Link> found = new ArrayList<>();
		for (Village village : villagesWithin(x, z, maxDistance * (1 + DETOUR) / 2 + margin)) {
			for (Link link : linksOf(village)) {
				if (link.a == village && link.reaches(x, z, margin)) {
					found.add(link);
				}
			}
		}
		return found;
	}

	/** The biome at a place, without looking at chunks. */
	Holder<Biome> biomeAt(int x, int y, int z) {
		return Compat.biomeLookup(generator, random).at(x >> 2, y >> 2, z >> 2);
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
		int y = ground(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), seaLevel() + TerrainDensity.SEARCH);
		Set<Holder<Biome>> found = new HashSet<>();
		for (int dx = -24; dx <= 40; dx += 8) {
			for (int dz = -24; dz <= 40; dz += 8) {
				found.add(lookup.at(chunk.getMinBlockX() + dx >> 2, y >> 2, chunk.getMinBlockZ() + dz >> 2));
			}
		}
		return found;
	}

	/** The village a structure set puts in a chunk. */
	private Optional<Village> villageIn(StructureSet set, ChunkPos chunk) {
		Picked picked = pick(set, chunk);
		if (picked == null || !picked.structure.is(StructureTags.VILLAGE)) {
			return Optional.empty();
		}
		BlockPos centre = picked.point.position();
		// Ships out at sea, for example.
		if (seesEveryBuilding() && ground(centre.getX(), centre.getZ(), seaLevel()) < seaLevel() - 6) {
			return Optional.empty();
		}
		boolean shaped = layout >= 7 && WorldSettings.active().groundShapes >= GroundShape.FIRST_WITH_VILLAGES && GroundShape.standsOnLand(picked.structure.value());
		return Optional.of(new Village(chunk, picked.point, persists(), pieces -> shaped ? GroundShape.village(level, generator, random, chunk, pieces) : null));
	}

	private record Picked(Holder<Structure> structure, Structure.GenerationStub point) {
	}

	/** The structure a set puts in a chunk, or null. This makes the same draw as ChunkGenerator.createStructures. */
	private @Nullable Picked pick(StructureSet set, ChunkPos chunk) {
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
				return new Picked(picked.structure(), point.get());
			}
		}
		return null;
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
		Optional<Road> early = early(link);
		return early.isPresent() || !persists() ? early : late(link);
	}

	/** The road for a link, planned without a look at how many roads its villages have. */
	private Optional<Road> early(Link link) {
		return once(roads, link.name(), () -> planned(link, ".road", () -> sharesRoads() ? joined(link) : joinsRoads() ? settled(link) : draft(link)));
	}

	/**
	 * A second try for a link without a road, if one of its villages has fewer than two. It knows all early roads around it,
	 * so it can branch off from them, and it goes further: over the sea on long bridges, or through wide mountains.
	 */
	private Optional<Road> late(Link link) {
		return once(lateRoads, link.name(), () -> planned(link, LATE, () -> {
			if (hasEnough(link.a, link) && hasEnough(link.b, link)) {
				return Optional.empty();
			}
			return Optional.ofNullable(new RoadPlanner(this, link.a, link.b, waysNear(link, true)).planAnyhow());
		}));
	}

	/** Whether a village has its roads without this link, counting the late ones that come before it. */
	private boolean hasEnough(Village village, Link without) {
		// Those that are known or short first: then few others have to be planned.
		return linksOf(village).stream().sorted(Comparator.comparing((Link link) -> !isKnown(link)).thenComparing(link -> link.a.distanceTo(link.b.x, link.b.z)))
			.filter(link -> early(link).isPresent() || before(link, without) && late(link).isPresent()).limit(LEAST_ROADS).count() == LEAST_ROADS;
	}

	private boolean isKnown(Link link) {
		CompletableFuture<Optional<Road>> known = roads.get(link.name());
		return known != null && known.isDone();
	}

	/** The saved result, or a new one that is saved then. */
	private Optional<Road> planned(Link link, String ending, Supplier<Optional<Road>> plan) {
		Path file = folder.resolve(link.name() + ending);
		Optional<Road> saved = load(file);
		if (saved != null) {
			return saved;
		}
		long start = System.nanoTime();
		Optional<Road> planned;
		try {
			planned = plan.get();
		} catch (RuntimeException e) {
			// A missing road is better than a chunk that cannot generate.
			LivingSeasons.LOGGER.error("Could not plan road {}, leaving it out", link.name(), e);
			return Optional.empty();
		}
		LivingSeasons.LOGGER.debug("Road {}: {} blocks, planned in {} ms", link.name(),
			planned.map(r -> r.length).orElse(0), (System.nanoTime() - start) / 1_000_000);
		save(file, planned);
		return planned;
	}

	/** A road and the villages it leads to. */
	record Way(Link link, Road road) {
		/** Blocks along this road, and the ones it joins, from one of its points to a village. Endless if it does not lead there. */
		int left(int index, Village to) {
			return same(link.a, to) ? index + road.beyondStart : same(link.b, to) ? road.length - 1 - index + road.beyondEnd : Integer.MAX_VALUE;
		}
	}

	/**
	 * The road for a link, planned with the roads around it that come first in mind, so that it can join them. The order is
	 * drawn from the seed: that keeps the chain of roads that must be known first short, wherever someone starts.
	 */
	private Optional<Road> joined(Link link) {
		return Optional.ofNullable(new RoadPlanner(this, link.a, link.b, waysNear(link, false)).plan());
	}

	/** The roads that a new one may join: those that come before it. Late roads come after all early ones. */
	private List<Way> waysNear(Link link, boolean late) {
		List<Way> ways = new ArrayList<>();
		for (Village village : villagesWithin((link.a.x + link.b.x) / 2, (link.a.z + link.b.z) / 2, link.a.distanceTo(link.b.x, link.b.z) / 2 + maxDistance / 2)) {
			for (Link other : linksOf(village)) {
				if (other.a != village || !close(link, other)) {
					continue;
				}
				boolean sooner = before(other, link);
				(late && sooner ? road(other) : late || sooner ? early(other) : Optional.<Road>empty()).ifPresent(road -> ways.add(new Way(other, road)));
			}
		}
		return ways;
	}

	private boolean before(Link one, Link other) {
		int order = Double.compare(RoadBuilder.hash(seed(), one.a.chunkX * 31 + one.b.chunkX, one.a.chunkZ * 31 + one.b.chunkZ, 82),
			RoadBuilder.hash(seed(), other.a.chunkX * 31 + other.b.chunkX, other.a.chunkZ * 31 + other.b.chunkZ, 82));
		return (order != 0 ? order : one.name().compareTo(other.name())) < 0;
	}

	/** The buildings of one structure that stand on the land, of this game or any other mod. */
	record Site(List<BoundingBox> pieces) {
		/** Large enough for the land around it to be shaped. */
		boolean wide() {
			return pieces.stream().anyMatch(b -> Math.max(b.getXSpan(), b.getZSpan()) >= 24);
		}

		boolean covers(double x, double z, double margin) {
			for (BoundingBox b : pieces) {
				if (x >= b.minX() - margin && x <= b.maxX() + 1 + margin && z >= b.minZ() - margin && z <= b.maxZ() + 1 + margin) {
					return true;
				}
			}
			return false;
		}
	}

	/** The structures that stand near a place. Works out where they will be, so no chunk has to exist yet. */
	List<Site> sitesNear(double x, double z) {
		int tileX = Math.floorDiv((int) Math.floor(x), SITE_TILE);
		int tileZ = Math.floorDiv((int) Math.floor(z), SITE_TILE);
		return once(sites, ChunkPos.pack(tileX, tileZ), () -> {
			List<Site> found = new ArrayList<>();
			BoundingBox here = new BoundingBox(tileX * SITE_TILE - 32, level.getMinY(), tileZ * SITE_TILE - 32, (tileX + 1) * SITE_TILE + 32, maxY(), (tileZ + 1) * SITE_TILE + 32);
			for (int set = 0; set < buildingSets.size(); set++) {
				RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) buildingSets.get(set).placement();
				int cell = placement.spacing();
				int minX = Math.floorDiv(here.minX() - SITE_REACH >> 4, cell);
				int maxX = Math.floorDiv(here.maxX() + SITE_REACH >> 4, cell);
				int minZ = Math.floorDiv(here.minZ() - SITE_REACH >> 4, cell);
				int maxZ = Math.floorDiv(here.maxZ() + SITE_REACH >> 4, cell);
				for (int cellX = minX; cellX <= maxX; cellX++) {
					for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
						ChunkPos start = placement.getPotentialStructureChunk(state.getLevelSeed(), cellX * cell, cellZ * cell);
						if ((start.x() << 4) < here.minX() - SITE_REACH || (start.x() << 4) > here.maxX() + SITE_REACH
								|| (start.z() << 4) < here.minZ() - SITE_REACH || (start.z() << 4) > here.maxZ() + SITE_REACH) {
							continue;
						}
						site(new Cell(set, cellX, cellZ), start, placement).filter(site -> site.pieces.stream().anyMatch(here::intersects)).ifPresent(found::add);
					}
				}
			}
			return List.copyOf(found);
		});
	}

	private Optional<Site> site(Cell cell, ChunkPos start, RandomSpreadStructurePlacement placement) {
		return once(built, cell, () -> {
			if (!placement.isStructureChunk(state, start.x(), start.z())) {
				return Optional.empty();
			}
			try {
				Picked picked = pick(buildingSets.get(cell.set), start);
				if (picked == null || !standsOnLand(picked.structure.value())) {
					return Optional.empty();
				}
				List<BoundingBox> pieces = new ArrayList<>();
				for (StructurePiece piece : picked.point.getPiecesBuilder().build().pieces()) {
					BoundingBox b = piece.getBoundingBox();
					int ground = ground((b.minX() + b.maxX()) / 2, (b.minZ() + b.maxZ()) / 2, maxY());
					// Not wrecks under water, nor what is buried. The game's oldest structures only find their height when they are built.
					if (ground >= seaLevel() - 1 && !(piece instanceof PoolElementStructurePiece && b.maxY() < ground - 3)) {
						pieces.add(b);
					}
				}
				return pieces.isEmpty() ? Optional.empty() : Optional.of(new Site(pieces));
			} catch (RuntimeException e) {
				// Structures of other mods run their own code here. Without an answer the road just does not know about it.
				LivingSeasons.LOGGER.debug("Could not tell what stands in chunk {} {}", start.x(), start.z(), e);
				return Optional.empty();
			}
		});
	}

	/** The road for a link as if it were the only one. */
	private Optional<Road> draft(Link link) {
		return once(drafts, link.name(), () -> Optional.ofNullable(new RoadPlanner(this, link.a, link.b).plan()));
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
			Road next = new RoadPlanner(this, link.a, link.b).avoiding(avoid).plan();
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
	private boolean close(Link link, Link other) {
		return same(link.a, other.a) || same(link.a, other.b) || same(link.b, other.a) || same(link.b, other.b)
			|| Math.min(Math.min(apart(other.a, link), apart(other.b, link)), Math.min(apart(link.a, other), apart(link.b, other))) < (persists() ? 450 : 250);
	}

	/** How far a village is from the straight line of a link. */
	private static double apart(Village village, Link link) {
		double dx = link.b.x - link.a.x;
		double dz = link.b.z - link.a.z;
		double t = Math.clamp(((village.x - link.a.x) * dx + (village.z - link.a.z) * dz) / Math.max(1, dx * dx + dz * dz), 0, 1);
		return village.distanceTo(link.a.x + dx * t, link.a.z + dz * t);
	}

	/** The roads that were planned by now and may run through an area. Plans nothing. */
	List<Road> planned(int minX, int minZ, int maxX, int maxZ) {
		List<Road> found = new ArrayList<>();
		try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.road")) {
			for (Path file : files) {
				String name = file.getFileName().toString().replace(".road", "");
				Optional<Road> road = drawn.get(name);
				if (road == null) {
					road = load(file);
					if (road == null) {
						continue;
					}
					drawn.put(name, road);
				}
				road.filter(r -> {
					for (int i = 0; i < r.length; i += 8) {
						if (r.x[i] >= minX && r.x[i] <= maxX && r.z[i] >= minZ && r.z[i] <= maxZ) {
							return true;
						}
					}
					return false;
				}).ifPresent(found::add);
			}
		} catch (IOException e) {
			// No road was planned yet.
			LivingSeasons.LOGGER.debug("No roads to draw in {}", folder);
		}
		return found;
	}

	/** A saved road, empty if the link was found impossible, or null if it was never planned. */
	private Optional<Road> load(Path file) {
		if (!Files.exists(file)) {
			return null;
		}
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
			return in.readBoolean() ? Optional.of(Road.read(in, half())) : Optional.empty();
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
