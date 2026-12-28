package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.compat.Compat;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.ground.GroundShape;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The runestones that stand in the world from the start: a great one at the square of every village, and a wayshrine
 * where one road joins another. Where a stone goes is worked out from the plans of villages and roads alone, so every
 * chunk comes to the same answer, and the chunk it lies in builds it once its own trees have grown.
 */
final class OldStones {
	/** Free blocks between a village's stone and its houses and streets. */
	private static final int ROOM = 2;
	/** How far from the square a village's stone may stand. */
	private static final int SQUARE = 12;
	/** No tree grows this close to a village's stone. */
	private static final int OPEN = 7;
	/** Nor this close to the houses of our own villages. */
	private static final int BESIDE = 4, GARDEN = 9;
	/** Free blocks between a wayshrine and the middle of any road. */
	private static final double VERGE = 4.3;
	private static final int ROADSIDE = 8;
	/** Junctions so close to a village have its stone already. */
	private static final int NEAR_VILLAGE = 90;
	/** No tree grows this close to a wayshrine either: clearing the space for it would cut the trunk and leave the rest hanging. */
	private static final int GLADE = 6;
	/** Of junctions this close together only one gets a wayshrine. */
	private static final int APART = 64;

	private OldStones() {
	}

	/** Villages whose square has been looked for, because every tree in one asks. */
	private static final Map<StructureStart, Optional<Place>> SQUARES = Collections.synchronizedMap(new WeakHashMap<>());

	/** A column where a stone stands. */
	record Place(int x, int z) {
	}

	static void place(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, @Nullable RoadNetwork roads) {
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		var kinds = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		List<BoundingBox> buildings = new ArrayList<>();
		for (StructureStart start : Compat.structuresAt(structures, chunk.getPos())) {
			start.getPieces().forEach(piece -> buildings.add(piece.getBoundingBox()));
			if (kinds.wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) {
				Place place = square(start);
				if (place != null && place.x >> 4 == cx && place.z >> 4 == cz) {
					build(level, place, RuneKind.GREAT, start.getPieces().getFirst().getBoundingBox().minY());
				}
			}
		}
		if (roads == null) {
			return;
		}
		for (Road road : roads.near(cx, cz)) {
			for (int end : new int[]{0, road.length - 1}) {
				// The stone stands at most this far from the junction.
				if (Math.abs(road.x[end] - (cx * 16 + 8)) > 9 + ROADSIDE || Math.abs(road.z[end] - (cz * 16 + 8)) > 9 + ROADSIDE) {
					continue;
				}
				Place place = wayshrine(roads, road, end);
				if (place != null && place.x >> 4 == cx && place.z >> 4 == cz && buildings.stream().noneMatch(box -> covers(box, place.x, place.z, ROOM))) {
					build(level, place, RuneKind.WAYSHRINE, road.y[end]);
				}
			}
		}
	}

	/** How many chunks from its first chunk a village's square can be, and a tree beside it. */
	private static final int SQUARE_CHUNKS = 6;

	/** Whether something that grows here would stand on a village's square and hide its stone. */
	static boolean onSquare(WorldGenLevel level, StructureManager structures, int x, int z) {
		int cx = x >> 4;
		int cz = z >> 4;
		var kinds = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		boolean[] found = new boolean[1];
		for (var entry : level.getChunk(cx, cz, ChunkStatus.STRUCTURE_REFERENCES).getAllReferences().entrySet()) {
			if (!kinds.wrapAsHolder(entry.getKey()).is(StructureTags.VILLAGE)) {
				continue;
			}
			// A tree may stand in the next chunk. A village can reach that one from so far away that its start is out of sight
			// from the chunk being made, and asking for it anyway would stop the game. Its square is not here then.
			LongOpenHashSet near = new LongOpenHashSet();
			entry.getValue().forEach((long at) -> {
				if (Math.max(Math.abs(ChunkPos.getX(at) - cx), Math.abs(ChunkPos.getZ(at) - cz)) <= SQUARE_CHUNKS) {
					near.add(at);
				}
			});
			structures.fillStartsForStructure(entry.getKey(), near, start -> {
				Place place = square(start);
				found[0] |= place != null && Math.hypot(place.x - x, place.z - z) < OPEN;
				if (!found[0] && start.getPieces().getFirst() instanceof VillagePieces.Heart) {
					// Nor right beside a house of ours or a street, and only a few in the gardens between them.
					int free = RoadBuilder.hash(level.getSeed(), x, z, 93) < 0.12 ? BESIDE : GARDEN;
					found[0] = start.getPieces().stream().anyMatch(piece -> covers(piece.getBoundingBox(), x, z, free));
				}
			});
		}
		return found[0];
	}

	/** Whether something that grows here would stand over a wayshrine. */
	static boolean atWayshrine(RoadNetwork roads, int x, int z) {
		for (int cx = x - GLADE >> 4; cx <= x + GLADE >> 4; cx++) {
			for (int cz = z - GLADE >> 4; cz <= z + GLADE >> 4; cz++) {
				for (Road road : roads.near(cx, cz)) {
					for (int end : new int[]{0, road.length - 1}) {
						if (Math.hypot(road.x[end] - x, road.z[end] - z) > GLADE + ROADSIDE + 2) {
							continue;
						}
						Place place = wayshrine(roads, road, end);
						if (place != null && Math.hypot(place.x - x, place.z - z) < GLADE) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	/** The same as {@link #junction}, remembered, because every tree nearby asks. */
	private static @Nullable Place wayshrine(RoadNetwork roads, Road road, int end) {
		Map<Integer, Optional<Place>> known = roads.wayshrines.computeIfAbsent(road, r -> new ConcurrentHashMap<>());
		Optional<Place> place = known.get(end);
		if (place == null) {
			place = Optional.ofNullable(junction(roads, road, end));
			known.put(end, place);
		}
		return place.orElse(null);
	}

	private static @Nullable Place square(StructureStart village) {
		return SQUARES.computeIfAbsent(village, start -> Optional.ofNullable(square(start.getPieces()))).orElse(null);
	}

	/** The free spot closest to the middle of a village, next to its well, fountain or whatever it grew around. */
	static @Nullable Place square(List<StructurePiece> pieces) {
		if (pieces.isEmpty()) {
			return null;
		}
		if (pieces.getFirst() instanceof VillagePieces.Heart heart) {
			return new Place(heart.stone.getX(), heart.stone.getZ());
		}
		BoundingBox middle = pieces.getFirst().getBoundingBox();
		double midX = (middle.minX() + middle.maxX()) / 2.0;
		double midZ = (middle.minZ() + middle.maxZ()) / 2.0;
		Place best = null;
		double closest = Double.MAX_VALUE;
		for (int x = middle.minX() - SQUARE; x <= middle.maxX() + SQUARE; x++) {
			for (int z = middle.minZ() - SQUARE; z <= middle.maxZ() + SQUARE; z++) {
				double away = Math.hypot(x - midX, z - midZ);
				if (away >= closest) {
					continue;
				}
				boolean free = true;
				for (StructurePiece piece : pieces) {
					free &= !covers(piece.getBoundingBox(), x, z, ROOM);
				}
				if (free) {
					best = new Place(x, z);
					closest = away;
				}
			}
		}
		return best;
	}

	/** Where the wayshrine for a junction stands, or null if this end of the road is none or has no good place for one. */
	static @Nullable Place junction(RoadNetwork roads, Road road, int end) {
		int beyond = end == 0 ? road.beyondStart : road.beyondEnd;
		if (beyond < NEAR_VILLAGE || road.fromVillage(end) < NEAR_VILLAGE || road.kind[end] != Road.GROUND) {
			return null;
		}
		float x = road.x[end];
		float z = road.z[end];
		List<Road> around = new ArrayList<>();
		for (int cx = (int) Math.floor(x) - APART >> 4; cx <= (int) Math.floor(x) + APART >> 4; cx++) {
			for (int cz = (int) Math.floor(z) - APART >> 4; cz <= (int) Math.floor(z) + APART >> 4; cz++) {
				for (Road other : roads.near(cx, cz)) {
					if (!around.contains(other)) {
						around.add(other);
					}
				}
			}
		}
		for (Road other : around) {
			for (int e : new int[]{0, other.length - 1}) {
				boolean junction = (e == 0 ? other.beyondStart : other.beyondEnd) >= NEAR_VILLAGE && other.kind[e] == Road.GROUND;
				double away = Math.hypot(other.x[e] - x, other.z[e] - z);
				if (junction && away < APART && (other.x[e] < x || other.x[e] == x && (other.z[e] < z || other.z[e] == z && other.id < road.id))) {
					return null;
				}
			}
		}
		Place best = null;
		double least = Double.MAX_VALUE;
		for (int dx = -ROADSIDE; dx <= ROADSIDE; dx++) {
			for (int dz = -ROADSIDE; dz <= ROADSIDE; dz++) {
				int px = (int) Math.floor(x) + dx;
				int pz = (int) Math.floor(z) + dz;
				double away = Math.hypot(dx, dz);
				if (away > ROADSIDE || away >= least || !verge(around, px, pz)) {
					continue;
				}
				int ground = roads.land(px, pz, road.y[end]);
				if (ground >= roads.seaLevel() && Math.abs(ground - road.y[end]) <= 3) {
					best = new Place(px, pz);
					least = away;
				}
			}
		}
		return best;
	}

	/** Whether a place is off every road, and not under a bridge or on a mine. */
	private static boolean verge(List<Road> roads, int x, int z) {
		for (Road road : roads) {
			IntArrayList points = road.pointsNear(x >> 4, z >> 4);
			for (int k = 0; points != null && k < points.size(); k++) {
				int i = points.getInt(k);
				if (Math.hypot(road.x[i] - x - 0.5, road.z[i] - z - 0.5) < (road.kind[i] == Road.GROUND ? VERGE : VERGE + 3)) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean covers(BoundingBox box, int x, int z, int margin) {
		return x >= box.minX() - margin && x <= box.maxX() + margin && z >= box.minZ() - margin && z <= box.maxZ() + margin;
	}

	private static void build(WorldGenLevel level, Place place, RuneKind kind, int near) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, place.x, place.z) + 2;
		while (y > level.getMinY() && !isGround(level.getBlockState(pos.set(place.x, y, place.z)))) {
			y--;
		}
		// Not in water, down a hole or up on something.
		// The square of a mountain village can lie well below its first house. Its land has no holes since it is shaped to the houses.
		int off = kind == RuneKind.GREAT && WorldSettings.active().groundShapes >= GroundShape.FIRST_WITH_VILLAGES ? 16 : 8;
		if (Math.abs(y - near) > off || !level.getBlockState(pos.set(place.x, y + 1, place.z)).getFluidState().isEmpty()) {
			return;
		}
		double roll = RoadBuilder.hash(level.getSeed(), place.x, place.z, 90);
		RuneRock rock = RuneRock.of(level.getBiome(pos.set(place.x, y, place.z)), roll);
		BlockState floor = rock.floor().defaultBlockState();
		BlockState worn = rock.wornFloor().defaultBlockState();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int x = place.x + dx;
				int z = place.z + dz;
				// The paving follows the slope by a step, so that it lies in the land and not on it like a crate.
				int top = y;
				if (dx != 0 || dz != 0) {
					if (isGround(level.getBlockState(pos.set(x, y + 1, z))) && !isGround(level.getBlockState(pos.set(x, y + 2, z)))) {
						top++;
					} else if (!isGround(level.getBlockState(pos.set(x, y, z))) && isGround(level.getBlockState(pos.set(x, y - 1, z)))) {
						top--;
					}
				}
				for (int up = top + 1; up <= y + kind.height + 1; up++) {
					BlockState above = level.getBlockState(pos.set(x, up, z));
					if (!above.isAir() && above.getFluidState().isEmpty()) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					}
				}
				// Corners are often lost to the grass.
				boolean corner = dx != 0 && dz != 0;
				if (!corner || !isGround(level.getBlockState(pos.set(x, top, z))) || RoadBuilder.hash(level.getSeed(), x, z, 91) < 0.4) {
					BlockState slab = RoadBuilder.hash(level.getSeed(), x, z, 92) < 0.35 ? worn : floor;
					level.setBlock(pos.set(x, top, z), slab, Block.UPDATE_CLIENTS);
				}
				for (int down = 1; down <= 4 && !isGround(level.getBlockState(pos.set(x, top - down, z))); down++) {
					level.setBlock(pos, floor, Block.UPDATE_CLIENTS);
				}
			}
		}
		BlockState stone = Runestones.BLOCKS.get(kind).get(rock).defaultBlockState();
		for (int part = 0; part < kind.height; part++) {
			level.setBlock(pos.set(place.x, y + 1 + part, place.z), stone.setValue(RunestoneBlock.PART, part), Block.UPDATE_CLIENTS);
			if (part > 0) {
				// Only the lowest block keeps data, but the generator reserves some for every block of the kind.
				level.getChunk(pos).removeBlockEntity(pos);
			}
		}
	}

	private static boolean isGround(BlockState state) {
		return state.isSolid() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.ICE);
	}
}
