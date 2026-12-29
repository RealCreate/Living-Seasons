package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.trees.GiantTreeStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Draws the roads of one chunk while it generates. */
final class RoadBuilder {
	/** Roadside rocks. The last two are the stairs and the slab for tops. */
	private static final Block[] ROCKS = {Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE, Blocks.TUFF, Blocks.ANDESITE_STAIRS, Blocks.ANDESITE_SLAB};
	private static final Block[] SAND_ROCKS = {Blocks.TERRACOTTA, Blocks.GRANITE, Blocks.TERRACOTTA, Blocks.PACKED_MUD, Blocks.GRANITE_STAIRS, Blocks.GRANITE_SLAB};
	private static final Block[] RED_ROCKS = {Blocks.TERRACOTTA, Blocks.GRANITE, Blocks.RED_SANDSTONE, Blocks.TERRACOTTA, Blocks.GRANITE_STAIRS, Blocks.GRANITE_SLAB};
	/** What miners left in the barrels of a mine. The table name starts with chests/, so the Luck skill adds to it. */
	private static final ResourceKey<LootTable> MINERS_BARREL = ResourceKey.create(Registries.LOOT_TABLE,
		Identifier.fromNamespaceAndPath(LivingSeasons.MOD_ID, "chests/miners_barrel"));
	private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** Near a village the road follows the ground exactly, like the village's own streets, then eases into its planned height. */
	private static final int STREET = 10;
	private static final int EASE = 14;
	/** From how far away a road starts to bend up or down to another one that it meets. */
	private static final double JOIN = 11;
	/** Up to the first difference in height two roads meet fully, from the second on not at all. In between it fades, so that there is no sudden step. */
	private static final int JOIN_ALL = 4;
	private static final int JOIN_NONE = 8;
	/** A road keeps one style for about this many blocks. */
	private static final int STRETCH = 220;

	private final RoadNetwork network;
	private final boolean everyWood;
	private final WorldGenLevel level;
	private final ChunkAccess chunk;
	private final StructureManager structures;
	private final int minX;
	private final int minZ;
	private final long seed;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private List<BoundingBox> buildings = List.of();
	private List<Road> roads = List.of();
	/** Where something was taken away. What grew on it or hung from it has to go too, see {@link #tidy}. */
	private final LongOpenHashSet opened = new LongOpenHashSet();

	RoadBuilder(RoadNetwork network, WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
		this.network = network;
		everyWood = network != null && network.everyWood();
		this.level = level;
		this.chunk = chunk;
		this.structures = structures;
		this.minX = chunk.getPos().getMinBlockX();
		this.minZ = chunk.getPos().getMinBlockZ();
		this.seed = level.getSeed();
	}

	/** A random number from 0 to 1 that is always the same for the same place. */
	static double hash(long seed, int x, int z, int salt) {
		long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
		h = (h ^ h >>> 33) * 0xFF51AFD7ED558CCDL;
		h = (h ^ h >>> 33) * 0xC4CEB9FE1A85EC53L;
		return ((h ^ h >>> 33) >>> 11) * 0x1.0p-53;
	}

	void build(List<Road> roads) {
		if (roads.isEmpty()) {
			return;
		}
		this.roads = roads;
		buildings = new ArrayList<>();
		var names = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		for (StructureStart start : Compat.structuresAt(structures, chunk.getPos())) {
			// Roads run under the crown of a giant tree. The planner keeps them away from its trunk.
			// A mineshaft is all passages, so a road may cut through it. The box of a way down into one reaches up to the sky.
			if (start.getStructure() instanceof GiantTreeStructure || names.wrapAsHolder(start.getStructure()).is(StructureTags.MINESHAFT)) {
				continue;
			}
			for (StructurePiece piece : start.getPieces()) {
				BoundingBox b = piece.getBoundingBox();
				if (b.maxX() >= minX && b.minX() <= minX + 15 && b.maxZ() >= minZ && b.minZ() <= minZ + 15) {
					buildings.add(b);
				}
			}
		}
		for (int x = minX; x < minX + 16; x++) {
			for (int z = minZ; z < minZ + 16; z++) {
				Spot spot = nearest(roads, chunk.getPos().x(), chunk.getPos().z(), x, z);
				if (spot != null) {
					column(roads, spot, x, z);
				}
			}
		}
		for (Road road : roads) {
			for (Blueprint bridge : bridges(road, chunk.getPos().x(), chunk.getPos().z(), network)) {
				bridge.build(this, chunk.getPos().x(), chunk.getPos().z());
			}
			for (Mine mine : mines(road, chunk.getPos().x(), chunk.getPos().z(), network)) {
				mine.draw(this, chunk.getPos().x(), chunk.getPos().z());
			}
			lamps(roads, road);
		}
		tidy();
	}

	/**
	 * Takes away what a cutting left in the air. The chunks around this one may have grown first, and their plants reach into it: grass and
	 * vines on a slope that is gone now, or a bush whose trunk stood there.
	 */
	private void tidy() {
		LongArrayFIFOQueue open = new LongArrayFIFOQueue();
		LongOpenHashSet seen = new LongOpenHashSet();
		opened.forEach(open::enqueue);
		opened.clear();
		while (!open.isEmpty()) {
			BlockPos from = BlockPos.of(open.dequeueLong());
			for (Direction side : Direction.values()) {
				BlockPos at = from.relative(side);
				if (!within(at)) {
					continue;
				}
				BlockState state = level.getBlockState(at);
				if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
					if (seen.add(at.asLong())) {
						for (BlockPos loose : loose(at, seen)) {
							level.setBlock(loose, AIR, Block.UPDATE_CLIENTS);
							open.enqueue(loose.asLong());
						}
					}
				} else if (!state.isAir() && !state.liquid() && state.getCollisionShape(level, at).isEmpty() && !state.canSurvive(level, at)) {
					level.setBlock(at, state.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS);
					open.enqueue(at.asLong());
				}
			}
		}
	}

	/** Whether this chunk may change a block: it can write as far as the chunks next to it. */
	private boolean within(BlockPos at) {
		return at.getX() >= minX - 16 && at.getX() < minX + 32 && at.getZ() >= minZ - 16 && at.getZ() < minZ + 32;
	}

	/** The wood and leaves around a block, if none of that wood stands on the ground. Empty if it does, or might outside of what can be seen. */
	private List<BlockPos> loose(BlockPos start, LongOpenHashSet seen) {
		List<BlockPos> all = new ArrayList<>(List.of(start));
		boolean held = false;
		for (int i = 0; i < all.size(); i++) {
			BlockPos at = all.get(i);
			BlockState state = level.getBlockState(at);
			BlockState below = level.getBlockState(at.below());
			boolean wood = state.is(BlockTags.LOGS);
			// Leaves that never fall are a hedge, not a tree.
			held |= (wood || state.getValueOrElse(LeavesBlock.PERSISTENT, false)) && below.isSolid() && !below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES);
			for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
				if (!within(next)) {
					held = true;
					continue;
				}
				if (seen.contains(next.asLong())) {
					continue;
				}
				BlockState there = level.getBlockState(next);
				if (there.is(BlockTags.LEAVES) || there.is(BlockTags.LOGS)) {
					seen.add(next.asLong());
					all.add(next.immutable());
				}
			}
		}
		return held ? List.of() : all;
	}

	/** The bridges of a road that reach into a chunk or come close to it. */
	static List<Blueprint> bridges(Road road, int chunkX, int chunkZ, RoadNetwork network) {
		IntArrayList points = road.pointsNear(chunkX, chunkZ);
		if (points == null) {
			return List.of();
		}
		Set<Integer> starts = new TreeSet<>();
		for (int k = 0; k < points.size(); k++) {
			// The stays of a rope bridge run on past its ends.
			for (int d = -Blueprint.PAST; d <= Blueprint.PAST; d += Blueprint.PAST) {
				int i = points.getInt(k) + d;
				if (i >= 0 && i < road.length && road.kind[i] == Road.BRIDGE) {
					starts.add(road.bridgeStart[i]);
				}
			}
		}
		List<Blueprint> out = new ArrayList<>();
		for (int start : starts) {
			out.add(road.bridge(start, network));
		}
		return out;
	}

	/** The mines of a road that reach into a chunk or come close to it. */
	static List<Mine> mines(Road road, int chunkX, int chunkZ, RoadNetwork network) {
		IntArrayList points = road.pointsNear(chunkX, chunkZ);
		if (points == null) {
			return List.of();
		}
		Set<Integer> starts = new TreeSet<>();
		for (int k = 0; k < points.size(); k++) {
			if (road.mine(points.getInt(k))) {
				starts.add(road.mineStart[points.getInt(k)]);
			}
		}
		List<Mine> out = new ArrayList<>();
		for (int start : starts) {
			out.add(road.mine(start, network));
		}
		return out;
	}

	/** Clears leaves, branches and grass from just above every road that this chunk's trees can reach. */
	void trim() {
		// The widest trees reach further than half a chunk.
		int reach = network.climbs() ? 16 : 8;
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				List<Road> roads = network.near(cx + dx, cz + dz);
				if (roads.isEmpty()) {
					continue;
				}
				int fromX = cx + dx << 4;
				int fromZ = cz + dz << 4;
				for (Road road : roads) {
					for (Blueprint bridge : bridges(road, cx + dx, cz + dz, network)) {
						bridge.prune(this, Math.max(fromX, minX - reach), Math.max(fromZ, minZ - reach), Math.min(fromX + 15, minX + 15 + reach), Math.min(fromZ + 15, minZ + 15 + reach));
					}
					for (Mine mine : mines(road, cx + dx, cz + dz, network)) {
						mine.clear(this, Math.max(fromX, minX - reach), Math.max(fromZ, minZ - reach), Math.min(fromX + 15, minX + 15 + reach), Math.min(fromZ + 15, minZ + 15 + reach));
					}
				}
				for (int x = Math.max(fromX, minX - reach); x < Math.min(fromX + 16, minX + 16 + reach); x++) {
					for (int z = Math.max(fromZ, minZ - reach); z < Math.min(fromZ + 16, minZ + 16 + reach); z++) {
						Spot spot = nearest(roads, cx + dx, cz + dz, x, z);
						if (spot == null || !trimmed(spot)) {
							continue;
						}
						if (spot.road.kind[spot.index] == Road.BRIDGE) {
							// The bridge clears itself, but not the corners right in front of it.
							for (int up = 1; network.climbs() && up <= spot.road.headroom(); up++) {
								BlockState grown = get(x, spot.road.y[spot.index] + up, z);
								if (grown.is(BlockTags.LEAVES) && !grown.getValueOrElse(LeavesBlock.PERSISTENT, true)) {
									set(x, spot.road.y[spot.index] + up, z, AIR);
								}
							}
							continue;
						}
						int y = height(network, roads, cx + dx, cz + dz, spot, x, z);
						for (int up = 1; up <= spot.road.headroom(); up++) {
							BlockState grown = get(x, y + up, z);
							if (grown.is(Blocks.BAMBOO) || grown.is(Blocks.CACTUS)) {
								// These stand on their own foot, so all of it goes.
								for (int top = y + up; get(x, top, z).is(grown.getBlock()); top++) {
									set(x, top, z, AIR);
								}
								continue;
							}
							// The logs in a tunnel are its frame.
							if (grown.is(BlockTags.LEAVES) || grown.is(Blocks.POINTED_DRIPSTONE) || grown.is(BlockTags.LOGS) && spot.road.kind[spot.index] != Road.TUNNEL) {
								set(x, y + up, z, AIR);
							} else if (up < spot.road.headroom() && spot.distance < path(spot.road) && spot.road.kind[spot.index] == Road.GROUND && grown.getFluidState().isEmpty()
									&& !grown.isAir() && !grown.is(Blocks.LANTERN) && !grown.is(Blocks.STONE_BUTTON) && grown.getCollisionShape(level, pos).isEmpty()) {
								// Grass and flowers do not grow where people walk.
								set(x, y + up, z, AIR);
							} else if (up < spot.road.headroom() && spot.distance < path(spot.road) && spot.road.kind[spot.index] == Road.GROUND && grown.isSolidRender()
									&& spot.road.fromVillage(spot.index) > STREET + EASE) {
								// A boulder of a chunk next door.
								set(x, y + up, z, AIR);
							}
						}
					}
				}
			}
		}
		tidy();
	}

	// ---------------------------------------------------------------- columns

	/** The nearest point of any road to a column. Side is positive on one side of the road and negative on the other. */
	record Spot(Road road, int index, double distance, double side) {
	}

	/** Whether branches are kept off the road here. Near a village the road is a street, where trees may stand. */
	static boolean trimmed(Spot spot) {
		return spot.distance <= spot.road.half + 0.5 && spot.road.fromVillage(spot.index) >= STREET;
	}

	/** Whether the road is at its planned height here, not easing down to the ground of a village. */
	static boolean planned(Spot spot) {
		return spot.road.fromVillage(spot.index) >= STREET + EASE;
	}

	/** Half the width of a road where it is narrowest. Its edges reach up to a block further out. */
	private static double path(Road road) {
		return road.wide() ? road.half : 1.7;
	}

	/** Half the width of a road with its edges. */
	private static double lane(Road road) {
		return road.half + 0.7;
	}

	/** Blocks past the edge of the road, negative on it. The edges wander in and out a little, differently on each side. */
	static double beyond(long seed, Spot spot) {
		return spot.distance - path(spot.road) - hash(seed, spot.index / 7, spot.side > 0 ? 1 : 2, 21) * 0.9;
	}

	/** How high the land may be some blocks beyond the edge of a road at height y. Anything above is cut away. */
	static int bank(int y, double beyond) {
		return y + (int) Math.ceil(beyond * 1.2);
	}

	static Spot nearest(List<Road> roads, int chunkX, int chunkZ, int x, int z) {
		Road best = null;
		int bestIndex = 0;
		double bestDistance = Road.REACH * Road.REACH;
		Road onLand = null;
		int landIndex = 0;
		double landDistance = Double.MAX_VALUE;
		for (Road road : roads) {
			IntArrayList points = road.pointsNear(chunkX, chunkZ);
			if (points == null) {
				continue;
			}
			if (inMine(road, points, x, z)) {
				// Drawn as a whole, see build. The land above it may carry another road.
				continue;
			}
			for (int k = 0; k < points.size(); k++) {
				int i = points.getInt(k);
				double dx = x + 0.5 - road.x[i];
				double dz = z + 0.5 - road.z[i];
				double d = dx * dx + dz * dz;
				if (d < bestDistance) {
					bestDistance = d;
					best = road;
					bestIndex = i;
				}
				if (d < landDistance && d < lane(road) * lane(road) && road.kind[i] != Road.BRIDGE) {
					landDistance = d;
					onLand = road;
					landIndex = i;
				}
			}
		}
		if (best == null) {
			return null;
		}
		if (best.kind[bestIndex] == Road.BRIDGE && onLand != null && onLand != best) {
			// One road passes right by the bridge of another.
			best = onLand;
			bestIndex = landIndex;
			bestDistance = landDistance;
		}
		if (best.wide() && best.kind[bestIndex] == Road.BRIDGE) {
			// Where a road turns right at a bridge, the outside of the bend lies past the end of the deck. It belongs to the road.
			for (int next = bestIndex - 1; next <= bestIndex + 1; next += 2) {
				if (next >= 0 && next < best.length && best.kind[next] == Road.GROUND
						&& (x + 0.5 - best.x[bestIndex]) * (best.x[next] - best.x[bestIndex]) + (z + 0.5 - best.z[bestIndex]) * (best.z[next] - best.z[bestIndex]) > 0.4) {
					bestIndex = next;
					bestDistance = Math.min(bestDistance, Math.pow(x + 0.5 - best.x[next], 2) + Math.pow(z + 0.5 - best.z[next], 2));
					break;
				}
			}
		}
		int before = Math.max(0, bestIndex - 1);
		int after = Math.min(best.length - 1, bestIndex + 1);
		double tx = best.x[after] - best.x[before];
		double tz = best.z[after] - best.z[before];
		double side = tx * (z + 0.5 - best.z[bestIndex]) - tz * (x + 0.5 - best.x[bestIndex]);
		return new Spot(best, bestIndex, Math.sqrt(bestDistance), side);
	}

	/** Whether the nearest point of a road is in one of its mines, and the column not just past the end of it. */
	private static boolean inMine(Road road, IntArrayList points, int x, int z) {
		double best = Double.MAX_VALUE;
		boolean mine = false;
		for (int k = 0; k < points.size(); k++) {
			int i = points.getInt(k);
			double d = Math.hypot(x + 0.5 - road.x[i], z + 0.5 - road.z[i]);
			if (d < best) {
				best = d;
				mine = road.mine(i) && !past(road, i, i - 1, x, z) && !past(road, i, i + 1, x, z);
			}
		}
		return mine;
	}

	/**
	 * Height of the road at a column. Where two roads meet, both ease to the same height in between, so that people can
	 * turn from one into the other.
	 */
	static int height(RoadNetwork network, List<Road> roads, int chunkX, int chunkZ, Spot spot, int x, int z) {
		int height = eased(network, roads, chunkX, chunkZ, spot, x, z);
		if (!spot.road.wide() || !slopesTogether(roads, chunkX, chunkZ, spot, x, z, network.climbs() ? 6 : 2)) {
			return height;
		}
		// The road's own slope and the one towards the other road can add up to a step that no cart climbs.
		int reach = network.climbs() ? 4 : 2;
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				int away = Math.max(Math.abs(dx), Math.abs(dz));
				if (away == 0) {
					continue;
				}
				Spot next = nearest(roads, chunkX, chunkZ, x + dx, z + dz);
				if (next != null && next.road.kind[next.index] == Road.GROUND && next.distance < lane(next.road)) {
					height = Math.min(height, eased(network, roads, chunkX, chunkZ, next, x + dx, z + dz) + (network.climbs() ? (away + 1) / 2 : away));
				}
			}
		}
		return height;
	}

	/** Whether another road runs close by at a slightly different height. */
	private static boolean slopesTogether(List<Road> roads, int chunkX, int chunkZ, Spot spot, int x, int z, int reach) {
		if (roads.size() < 2 || spot.road.kind[spot.index] != Road.GROUND || spot.distance > lane(spot.road)) {
			return false;
		}
		for (Road other : roads) {
			IntArrayList points = other == spot.road ? null : other.pointsNear(chunkX, chunkZ);
			for (int k = 0; points != null && k < points.size(); k++) {
				int i = points.getInt(k);
				if (Math.abs(other.y[i] - spot.road.y[spot.index]) <= JOIN_NONE + reach - 2 && Math.hypot(x + 0.5 - other.x[i], z + 0.5 - other.z[i]) < JOIN + reach) {
					return true;
				}
			}
		}
		return false;
	}

	private static int eased(RoadNetwork network, List<Road> roads, int chunkX, int chunkZ, Spot spot, int x, int z) {
		int own = spot.road.y[spot.index];
		if (roads.size() < 2 || !network.joinsRoads() || spot.road.kind[spot.index] != Road.GROUND) {
			return own;
		}
		double sum = own;
		double weights = 1;
		for (Road other : roads) {
			IntArrayList points = other == spot.road ? null : other.pointsNear(chunkX, chunkZ);
			if (points == null) {
				continue;
			}
			double nearest = JOIN * JOIN;
			int at = -1;
			for (int k = 0; k < points.size(); k++) {
				int i = points.getInt(k);
				double dx = x + 0.5 - other.x[i];
				double dz = z + 0.5 - other.z[i];
				if (dx * dx + dz * dz < nearest) {
					nearest = dx * dx + dz * dz;
					at = i;
				}
			}
			if (at < 0 || Math.abs(other.y[at] - own) >= JOIN_NONE) {
				continue;
			}
			double away = Math.sqrt(nearest);
			// Bridges and mines stay as they are, so there this road has to do all of it.
			double weight = other.kind[at] == Road.GROUND ? Math.clamp(1 - (away - spot.distance) / JOIN, 0, 1) : Math.min(30, JOIN / Math.max(0.1, away) - 1);
			weight *= Math.min(1, (JOIN_NONE - Math.abs(other.y[at] - own)) / (double) (JOIN_NONE - JOIN_ALL));
			sum += weight * other.y[at];
			weights += weight;
		}
		if (weights == 1) {
			return own;
		}
		// The ends of this road's own bridges and mines stay where they are too.
		int free = 0;
		while (free < 10 && (spot.index - free - 1 < 0 || spot.road.kind[spot.index - free - 1] == Road.GROUND)
				&& (spot.index + free + 1 >= spot.road.length || spot.road.kind[spot.index + free + 1] == Road.GROUND)) {
			free++;
		}
		return (int) Math.round(own + (sum / weights - own) * free / 10);
	}

	/** Whether the road goes up by a block right next to a column, so that a slab is needed there. */
	private boolean stepsUp(List<Road> roads, int x, int z, int height) {
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		for (int side = 0; side < 4; side++) {
			int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
			int nz = z + (side == 2 ? 1 : side == 3 ? -1 : 0);
			Spot next = nearest(roads, cx, cz, nx, nz);
			if (next != null && next.distance < next.road.half && height(network, roads, cx, cz, next, nx, nz) == height + 1) {
				return true;
			}
		}
		return false;
	}

	/** Whether the road lies a block lower right next to a column, also across its corners, without a slab to climb up on. */
	private boolean dropsNext(List<Road> roads, int x, int z, int height) {
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				Spot next = dx == 0 && dz == 0 ? null : nearest(roads, cx, cz, x + dx, z + dz);
				if (next == null || next.distance >= next.road.half || next.road.kind[next.index] != Road.GROUND) {
					continue;
				}
				int there = height(network, roads, cx, cz, next, x + dx, z + dz);
				if (there < height && !stepsUp(roads, x + dx, z + dz, there)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether the road goes up or down so close by that columns off its middle may need a slab of their own. */
	private static boolean bends(Road road, int index) {
		for (int i = Math.max(1, index - road.half); i <= Math.min(road.length - 1, index + road.half); i++) {
			if (road.y[i] != road.y[i - 1]) {
				return true;
			}
		}
		return false;
	}

	/** Whether a column lies beyond the end of a mine, on the side of the next point, which is outside. */
	private static boolean past(Road road, int end, int next, int x, int z) {
		return next >= 0 && next < road.length && !road.mine(next)
			&& (x + 0.5 - road.x[end]) * (road.x[next] - road.x[end]) + (z + 0.5 - road.z[end]) * (road.z[next] - road.z[end]) > 0.4;
	}

	private void column(List<Road> roads, Spot spot, int x, int z) {
		Road road = spot.road;
		int i = spot.index;
		int planned = height(network, roads, chunk.getPos().x(), chunk.getPos().z(), spot, x, z);
		boolean joined = planned != road.y[i];
		// Between villages a road may pass over what lies buried or sunk. Near them it can still move down a little.
		int under = road.fromVillage(i) < STREET + EASE ? planned - 6 : planned;
		for (BoundingBox b : buildings) {
			if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ() && b.maxY() >= under && b.minY() <= planned + 8) {
				return;
			}
		}
		// Past the last point the road is over: no half circle behind the street it joins.
		if ((i == 0 || i == road.length - 1) && spot.distance > spot.road.half + 0.7) {
			return;
		}
		int ground = groundAt(x, z, planned);
		switch (road.kind[i]) {
			case Road.BRIDGE -> {
				// Drawn as a whole, see build.
			}
			case Road.TUNNEL -> tunnel(spot, x, z, planned);
			default -> {
				int target = planned;
				int fromEnd = road.fromVillage(i);
				if (fromEnd < STREET + EASE) {
					int local = Math.clamp(ground, planned - 4, planned + 4);
					double t = Math.clamp((fromEnd - STREET) / (double) EASE, 0, 1);
					target = (int) Math.round(local + (planned - local) * t);
				}
				boolean step = target == planned && (road.step[i] || road.wide() && bends(road, i) && stepsUp(roads, x, z, planned));
				if (roads.size() > 1 && network.joinsRoads() && spot.distance < lane(road) && target == planned) {
					// Two roads make a slope of their own where they meet.
					boolean up = stepsUp(roads, x, z, planned);
					// Slabs only where a block follows: the road's own steps may have moved.
					boolean moved = joined || network.climbs() && slopesTogether(roads, chunk.getPos().x(), chunk.getPos().z(), spot, x, z, 6);
					step = moved ? up : step || up;
				}
				if (step && network.climbs() && dropsNext(roads, x, z, planned)) {
					// A slab here would make one step too high for a cart. Without it there are two that are not.
					step = false;
				}
				ground(spot, x, z, target, ground, step);
			}
		}
	}

	private void ground(Spot spot, int x, int z, int y, int ground, boolean step) {
		BlockState top = get(x, ground, z);
		boolean wet = !get(x, ground + 1, z).getFluidState().isEmpty();
		Holder<Biome> biome = level.getBiome(pos.set(x, y, z));
		// Styles take turns along a road, and mix a little where they meet.
		int stretch = (int) ((spot.index + hash(seed, x, z, 27) * 14) / STRETCH);
		RoadStyle style = RoadStyle.on(top, biome, hash(seed, spot.road.id, stretch, 28));
		Timber boards = everyWood ? Timber.in(biome, hash(seed, spot.road.id, stretch, 46), true) : Timber.SPRUCE;
		double beyond = beyond(seed, spot);

		if (beyond <= 0) {
			boolean edge = beyond > -0.8;
			if (ground < y - 16) {
				// A cave mouth or ravine opened up under the road: cross it on planks.
				clear(x, y + 1, z, y + spot.road.headroom());
				set(x, y, z, boards.planks);
				if (step) {
					set(x, y + 1, z, boards.slab);
				}
				return;
			}
			for (int fy = Math.min(ground, y - 1); fy < y; fy++) {
				if (fy > ground || isTurf(get(x, fy, z))) {
					set(x, fy, z, wet || y - ground > 5 ? Masonry.STONE.foot(hash(seed, x * 31 + fy, z, 25)) : style.fill);
				}
			}
			clear(x, y + 1, z, Math.max(ground, y + spot.road.headroom()));
			BlockState surface = style.surface(beyond > -0.9, spot.index, worn(x, z), boards);
			if (step) {
				boolean wooden = style == RoadStyle.BOARDS;
				set(x, y, z, wooden ? boards.planks : style.solid);
				set(x, y + 1, z, wooden ? boards.slab : style.slab);
			} else if (!edge || wet || hash(seed, x, z, 23) > 0.22) {
				pave(x, y, z, surface, style);
				if (edge && !wet && !surface.is(Blocks.DIRT_PATH) && hash(seed, x, z, 50) < 0.05) {
					// Loose pebbles.
					set(x, y + 1, z, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR));
				}
			} else {
				set(x, y, z, turf(top));
			}
			return;
		}
		if (wet || spot.distance > Road.REACH - 1) {
			return;
		}
		// Banks: ease the land up or down to the road, more gently the closer it already is.
		int surface = ground;
		int highest = bank(y, beyond);
		int lowest = y - (int) Math.floor(beyond * 0.8);
		if (ground > highest) {
			clear(x, highest + 1, z, ground);
			set(x, highest, z, turf(top));
			surface = highest;
		} else if (ground < lowest && lowest - ground <= 9) {
			if (isTurf(top)) {
				set(x, ground, z, Blocks.DIRT.defaultBlockState());
			}
			for (int fy = ground + 1; fy < lowest; fy++) {
				set(x, fy, z, under(top));
			}
			set(x, lowest, z, turf(top));
			surface = lowest;
		}
		if (Math.abs(surface - y) <= 1) {
			roadside(spot, x, z, surface, beyond, biome, style);
		}
	}

	/** From 0 to 1, in patches a few blocks wide, so that the stones of a road lie in groups. */
	private double worn(int x, int z) {
		double fx = x / 2.7;
		double fz = z / 2.7;
		int ix = (int) Math.floor(fx);
		int iz = (int) Math.floor(fz);
		double tx = fx - ix;
		double tz = fz - iz;
		double top = hash(seed, ix, iz, 29) * (1 - tx) + hash(seed, ix + 1, iz, 29) * tx;
		double bottom = hash(seed, ix, iz + 1, 29) * (1 - tx) + hash(seed, ix + 1, iz + 1, 29) * tx;
		double smooth = Math.clamp((top * (1 - tz) + bottom * tz - 0.5) * 1.5 + 0.5, 0, 1);
		return smooth * 0.5 + hash(seed, x, z, 22) * 0.5;
	}

	/** Hedges, rocks, bits of fence and flowers along the road, in clusters with open stretches between them. */
	private void roadside(Spot spot, int x, int z, int surface, double beyond, Holder<Biome> biome, RoadStyle style) {
		int fromEnd = spot.road.fromVillage(spot.index);
		// Branches are kept off the road up to this distance, see trim.
		if (fromEnd < STREET + 4 || spot.distance <= spot.road.half + 0.5 || beyond > 2.6 || !get(x, surface + 1, z).isAir() || besideOther(spot, x, z)) {
			return;
		}
		int side = spot.side > 0 ? 1 : 0;
		int cluster = spot.index / 7;
		int within = spot.index % 7;
		long own = seed ^ spot.road.id * 31L;
		// Dressed up near villages, plainer in between.
		double kind = hash(own, cluster, side, 41) / (fromEnd < 150 ? 1 : 0.62);
		double here = hash(seed, x, z, 42);
		boolean dry = style == RoadStyle.SAND || style == RoadStyle.RED_SAND;
		boolean open = within == 0;
		boolean first = beyond < 1.25;
		if (kind < 0.34 && !open && !dry) {
			// A hedge, sometimes with a rock or two in it, like a garden path.
			if (beyond < 1.9 && (first || here < 0.5)) {
				BlockState leaves = hedge(biome, hash(own, cluster, side, 43) < 0.4);
				boolean gap = kind > 0.17 && within == 3;
				if (gap) {
					rock(x, z, surface, here, style);
				} else {
					set(x, surface + 1, z, leaves);
					if (here < 0.2) {
						set(x, surface + 2, z, leaves);
					}
				}
			}
			return;
		}
		if (kind < 0.52 && !open) {
			// Rocks, highest in the middle of the group.
			if (beyond < 1.8 && (first || here < 0.4)) {
				int high = within >= 2 && within <= 4 && first ? 2 : 1;
				if (high == 2) {
					set(x, surface + 1, z, rocks(style)[(int) (hash(seed, x, z, 44) * (ROCKS.length - 2))].defaultBlockState());
				}
				rock(x, z, surface + high - 1, here, style);
			}
			return;
		}
		if (kind < 0.62 && within >= 1 && within <= 5) {
			if (first) {
				Timber wood = Timber.in(biome, hash(seed, spot.road.id, 0, 45), everyWood);
				if (within == 1 || within == 5) {
					set(x, surface + 1, z, wood.log);
				} else {
					connected(x, surface + 1, z, wood.fence);
				}
			}
			return;
		}
		if (here < 0.24) {
			BlockState ground = get(x, surface, z);
			double plant = hash(seed, x, z, 46);
			if (dry && ground.is(BlockTags.SAND)) {
				set(x, surface + 1, z, Blocks.DEAD_BUSH.defaultBlockState());
			} else if (ground.is(Blocks.GRASS_BLOCK)) {
				set(x, surface + 1, z, (plant < 0.4 ? Blocks.SHORT_GRASS : plant < 0.6 ? Blocks.FERN : plant < 0.74 ? Blocks.OXEYE_DAISY
					: plant < 0.87 ? Blocks.CORNFLOWER : Blocks.DANDELION).defaultBlockState());
			}
		}
	}

	private static Block[] rocks(RoadStyle style) {
		return style == RoadStyle.SAND ? SAND_ROCKS : style == RoadStyle.RED_SAND ? RED_ROCKS : ROCKS;
	}

	/** The top of a rock: a whole block, a slab or a stair turned any way. */
	private void rock(int x, int z, int on, double roll, RoadStyle style) {
		Block[] rocks = rocks(style);
		double shape = hash(seed, x, z, 48);
		Direction way = Direction.from2DDataValue((int) (hash(seed, x, z, 49) * 4));
		set(x, on + 1, z, shape < 0.4 ? rocks[rocks.length - 1].defaultBlockState() : shape < 0.7 ? Blueprint.stairs(rocks[rocks.length - 2], way)
			: rocks[(int) (roll * (rocks.length - 2))].defaultBlockState());
	}

	private static BlockState hedge(Holder<Biome> biome, boolean flowers) {
		boolean cold = biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f;
		Block leaves = cold ? Blocks.SPRUCE_LEAVES : biome.is(BiomeTags.IS_SAVANNA) ? Blocks.ACACIA_LEAVES
			: biome.is(BiomeTags.IS_JUNGLE) ? Blocks.JUNGLE_LEAVES : flowers ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES;
		return leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	}

	private void tunnel(Spot spot, int x, int z, int y) {
		if (spot.distance > 2.6) {
			return;
		}
		boolean wall = spot.distance > 1.7;
		boolean frame = spot.index % 8 == 0;
		int roof = spot.distance < 1.2 ? y + 4 : y + 3;
		for (int cy = y + 1; cy <= roof; cy++) {
			// Water in the rock stays out of the tunnel.
			boolean fluid = !get(x, cy, z).getFluidState().isEmpty();
			set(x, cy, z, fluid ? Blocks.STONE.defaultBlockState() : AIR);
		}
		if (get(x, roof + 1, z).is(BlockTags.SAND) || get(x, roof + 1, z).is(Blocks.GRAVEL)) {
			set(x, roof + 1, z, Blocks.STONE.defaultBlockState());
		}
		if (spot.road.step[spot.index]) {
			set(x, y, z, RoadStyle.COBBLE.solid);
			set(x, y + 1, z, RoadStyle.COBBLE.slab);
		} else {
			pave(x, y, z, RoadStyle.COBBLE.surface(wall, spot.index, hash(seed, x, z, 22), Timber.SPRUCE), RoadStyle.COBBLE);
		}
		if (frame) {
			if (wall) {
				set(x, y + 1, z, Blocks.SPRUCE_LOG.defaultBlockState());
				set(x, y + 2, z, Blocks.SPRUCE_LOG.defaultBlockState());
				set(x, y + 3, z, Blocks.SPRUCE_LOG.defaultBlockState());
			} else {
				set(x, y + 4, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
				if (spot.distance < 0.75 && spot.index % 16 == 0) {
					set(x, y + 3, z, LANTERN.setValue(LanternBlock.HANGING, true));
				}
			}
		}
	}

	/** Lanterns on posts along the last stretch before a village, on alternating sides. */
	private void lamps(List<Road> roads, Road road) {
		IntArrayList points = road.pointsNear(chunk.getPos().x(), chunk.getPos().z());
		if (points == null) {
			return;
		}
		for (int k = 0; k < points.size(); k++) {
			int i = points.getInt(k);
			int fromEnd = road.fromVillage(i);
			// Close together near a village, far apart between them.
			boolean near = fromEnd <= 110;
			if ((near ? fromEnd % 22 != 12 : fromEnd % 70 != 30) || i == 0 || i == road.length - 1 || road.kind[i] != Road.GROUND) {
				continue;
			}
			double tx = road.x[i + 1] - road.x[i - 1];
			double tz = road.z[i + 1] - road.z[i - 1];
			double size = Math.max(0.01, Math.hypot(tx, tz));
			int side = fromEnd / 22 % 2 == 0 ? 1 : -1;
			int x = (int) Math.floor(road.x[i] - tz / size * (road.half + (road.wide() ? 2.2 : 1.6)) * side);
			int z = (int) Math.floor(road.z[i] + tx / size * (road.half + (road.wide() ? 2.2 : 1.6)) * side);
			if (x >> 4 != minX >> 4 || z >> 4 != minZ >> 4 || inBuilding(x, z) || onOther(roads, road, x, z) || road.wide() && inTheWay(roads, x, z)) {
				continue;
			}
			int ground = groundAt(x, z, road.y[i]);
			if (Math.abs(ground - road.y[i]) > 3 || !get(x, ground + 1, z).isAir()) {
				continue;
			}
			lamp(x, ground, z, (int) Math.signum(road.x[i] - x), (int) Math.signum(road.z[i] - z), Math.abs(tx) > Math.abs(tz),
				Timber.in(level.getBiome(pos.set(x, ground, z)), hash(seed, road.id, 0, 45), everyWood), hash(seed, road.id, fromEnd < i ? 1 : 0, 47));
		}
	}

	/** Whether another road runs so close by that a hedge would stand in the way where the two meet. */
	private boolean besideOther(Spot spot, int x, int z) {
		for (Road other : roads) {
			IntArrayList points = other == spot.road ? null : other.pointsNear(chunk.getPos().x(), chunk.getPos().z());
			for (int k = 0; points != null && k < points.size(); k++) {
				if (Math.hypot(x + 0.5 - other.x[points.getInt(k)], z + 0.5 - other.z[points.getInt(k)]) < 7) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether a place is on another road. */
	private boolean onOther(List<Road> roads, Road road, int x, int z) {
		Spot spot = roads.size() < 2 ? null : nearest(roads, chunk.getPos().x(), chunk.getPos().z(), x, z);
		return spot != null && spot.road != road && spot.distance < lane(spot.road);
	}

	/** Whether a lamp would stand or hang where a cart needs room, on the inside of a bend or beside another road. */
	private boolean inTheWay(List<Road> roads, int x, int z) {
		for (Road road : roads) {
			IntArrayList points = road.pointsNear(chunk.getPos().x(), chunk.getPos().z());
			for (int k = 0; points != null && k < points.size(); k++) {
				// The arm of the lamp takes one block.
				if (Math.hypot(x + 0.5 - road.x[points.getInt(k)], z + 0.5 - road.z[points.getInt(k)]) < road.half + 1.5) {
					return true;
				}
			}
		}
		return false;
	}

	/** One lamp post, in one of three shapes. */
	private void lamp(int x, int ground, int z, int towardsX, int towardsZ, boolean roadAlongX, Timber wood, double shape) {
		set(x, ground + 1, z, (shape < 0.5 ? Blocks.COBBLESTONE_WALL : Blocks.STONE_BRICK_WALL).defaultBlockState());
		if (shape < 0.35) {
			set(x, ground + 2, z, wood.fence.defaultBlockState());
			set(x, ground + 3, z, LANTERN);
			return;
		}
		for (int up = 2; up <= 4; up++) {
			connected(x, ground + up, z, wood.fence);
		}
		set(x, ground + 5, z, wood.slab);
		// Arms lean over the road, or to both sides.
		int dx = roadAlongX ? 0 : towardsX == 0 ? 1 : towardsX;
		int dz = roadAlongX ? towardsZ == 0 ? 1 : towardsZ : 0;
		for (int arm = 1; arm >= (shape < 0.7 ? 1 : -1); arm -= 2) {
			int ax = x + dx * arm;
			int az = z + dz * arm;
			if (get(ax, ground + 4, az).isAir() && get(ax, ground + 3, az).isAir()) {
				connected(ax, ground + 4, az, wood.fence);
				set(ax, ground + 3, az, LANTERN.setValue(LanternBlock.HANGING, true));
			}
		}
	}

	/** Leaves a mine cart on a rail, some with a chest like those in a mineshaft. */
	void cart(int x, int y, int z, boolean alongX, boolean chest) {
		Entity cart = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(chest ? "chest_minecart" : "minecart"))
			.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
		if (cart instanceof AbstractMinecart minecart) {
			minecart.setInitialPos(x + 0.5, y + 0.0625, z + 0.5);
			minecart.setYRot(alongX ? 0 : 90);
			if (minecart instanceof AbstractMinecartContainer container) {
				container.setLootTable(BuiltInLootTables.ABANDONED_MINESHAFT, (long) (hash(seed, x, z, 79) * Long.MAX_VALUE));
			}
			level.addFreshEntity(minecart);
		}
	}

	private boolean inBuilding(int x, int z) {
		for (BoundingBox b : buildings) {
			if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ()) {
				return true;
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- blocks

	/** Top block of the land in a column, looking past water, plants and trees that reached in from the next chunk. */
	int groundAt(int x, int z, int planned) {
		int y = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), planned) + 1;
		int bottom = level.getMinY();
		while (y > bottom) {
			BlockState state = get(x, y, z);
			if (state.isSolid() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS) && !state.is(Blocks.ICE)) {
				return y;
			}
			y--;
		}
		return bottom;
	}

	/** Puts a block in the open air, never in water or rock. */
	void hang(int x, int y, int z, BlockState state) {
		if (get(x, y, z).isAir()) {
			set(x, y, z, state);
		}
	}

	/** Removes land and leaves, but keeps tree trunks and lets water be. */
	void clear(int x, int fromY, int z, int toY) {
		for (int y = fromY; y <= toY; y++) {
			BlockState state = get(x, y, z);
			if (!state.isAir() && state.getFluidState().isEmpty() && !state.is(BlockTags.LOGS)) {
				set(x, y, z, AIR);
			}
		}
	}

	private static boolean isTurf(BlockState state) {
		return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM);
	}

	/** What the surface looks like once the land was moved: the same as before. */
	private static BlockState turf(BlockState top) {
		return top.isAir() || !top.getFluidState().isEmpty() ? Blocks.DIRT.defaultBlockState() : top;
	}

	private static BlockState under(BlockState top) {
		if (top.is(Blocks.SAND)) {
			return Blocks.SANDSTONE.defaultBlockState();
		}
		if (top.is(Blocks.RED_SAND)) {
			return Blocks.RED_SANDSTONE.defaultBlockState();
		}
		return isTurf(top) || top.isAir() || !top.getFluidState().isEmpty() ? Blocks.DIRT.defaultBlockState() : top;
	}

	BlockState get(int x, int y, int z) {
		return level.getBlockState(pos.set(x, y, z));
	}

	void set(int x, int y, int z, BlockState state) {
		if (state.isAir()) {
			opened.add(BlockPos.asLong(x, y, z));
		}
		level.setBlock(pos.set(x, y, z), state, Block.UPDATE_CLIENTS);
		if (state.is(Blocks.BARREL)) {
			RandomizableContainer.setBlockEntityLootTable(level, RandomSource.create((long) (hash(seed + y, x, z, 80) * Long.MAX_VALUE)), pos, MINERS_BARREL);
		}
	}

	/** Lays road surface. Gravel over a cave would fall and leave a hole, so something firm goes there instead. */
	private void pave(int x, int y, int z, BlockState surface, RoadStyle style) {
		boolean falls = surface.getBlock() instanceof FallingBlock && FallingBlock.isFree(get(x, y - 1, z));
		set(x, y, z, falls ? style.solid : surface);
	}

	/** Places a fence or wall that joins up with its neighbours when the chunk finishes. */
	void connected(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
		Compat.finishShapeLater(level.getChunk(pos), pos);
	}
}
