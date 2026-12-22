package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.trees.GiantTreeStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.List;

/** Draws the roads of one chunk while it generates. */
final class RoadBuilder {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** Near a village the road follows the ground exactly, like the village's own streets, then eases into its planned height. */
	private static final int STREET = 10;
	private static final int EASE = 14;
	private static final double DECK = 2.0;
	private static final double RAIL = 3.35;
	/** Bridges at least this long are more often built with stone, and wooden ones get lanterns along the rail. */
	private static final int LONG_BRIDGE = 30;

	private final RoadNetwork network;
	private final WorldGenLevel level;
	private final ChunkAccess chunk;
	private final StructureManager structures;
	private final int minX;
	private final int minZ;
	private final long seed;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private List<BoundingBox> buildings = List.of();

	RoadBuilder(RoadNetwork network, WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
		this.network = network;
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
		buildings = new ArrayList<>();
		for (StructureStart start : Compat.structuresAt(structures, chunk.getPos())) {
			// Roads run under the crown of a giant tree. The planner keeps them away from its trunk.
			if (start.getStructure() instanceof GiantTreeStructure) {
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
					column(spot, x, z);
				}
			}
		}
		for (Road road : roads) {
			lamps(road);
		}
	}

	/** Clears leaves and branches from just above every road that this chunk's trees can reach. */
	void trim() {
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
				for (int x = Math.max(fromX, minX - 8); x < Math.min(fromX + 16, minX + 24); x++) {
					for (int z = Math.max(fromZ, minZ - 8); z < Math.min(fromZ + 16, minZ + 24); z++) {
						Spot spot = nearest(roads, cx + dx, cz + dz, x, z);
						if (spot == null || spot.distance > DECK + 0.5 || Math.min(spot.index, spot.road.length - 1 - spot.index) < STREET) {
							continue;
						}
						int y = spot.road.y[spot.index];
						for (int up = 1; up <= 4; up++) {
							BlockState grown = get(x, y + up, z);
							// The logs in a tunnel are its frame.
							if (grown.is(BlockTags.LEAVES) || grown.is(BlockTags.LOGS) && spot.road.kind[spot.index] != Road.TUNNEL) {
								set(x, y + up, z, AIR);
							}
						}
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- columns

	/** The nearest point of any road to a column. Side is positive on one side of the road and negative on the other. */
	private record Spot(Road road, int index, double distance, double side) {
	}

	private static Spot nearest(List<Road> roads, int chunkX, int chunkZ, int x, int z) {
		Road best = null;
		int bestIndex = 0;
		double bestDistance = Road.REACH * Road.REACH;
		for (Road road : roads) {
			IntArrayList points = road.pointsNear(chunkX, chunkZ);
			if (points == null) {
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
			}
		}
		if (best == null) {
			return null;
		}
		int before = Math.max(0, bestIndex - 1);
		int after = Math.min(best.length - 1, bestIndex + 1);
		double tx = best.x[after] - best.x[before];
		double tz = best.z[after] - best.z[before];
		double side = tx * (z + 0.5 - best.z[bestIndex]) - tz * (x + 0.5 - best.x[bestIndex]);
		return new Spot(best, bestIndex, Math.sqrt(bestDistance), side);
	}

	private void column(Spot spot, int x, int z) {
		Road road = spot.road;
		int i = spot.index;
		int planned = road.y[i];
		for (BoundingBox b : buildings) {
			if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ() && b.maxY() >= planned - 6 && b.minY() <= planned + 8) {
				return;
			}
		}
		// Past the last point the road is over: no half circle behind the street it joins.
		if ((i == 0 || i == road.length - 1) && spot.distance > DECK + 0.7) {
			return;
		}
		int ground = groundAt(x, z, planned);
		switch (road.kind[i]) {
			case Road.BRIDGE -> bridge(spot, x, z, planned, ground);
			case Road.TUNNEL -> tunnel(spot, x, z, planned);
			default -> {
				int target = planned;
				int fromEnd = Math.min(i, road.length - 1 - i);
				if (fromEnd < STREET + EASE) {
					int local = Math.clamp(ground, planned - 4, planned + 4);
					double t = Math.clamp((fromEnd - STREET) / (double) EASE, 0, 1);
					target = (int) Math.round(local + (planned - local) * t);
				}
				ground(spot, x, z, target, ground, target == planned && road.step[i]);
			}
		}
	}

	private void ground(Spot spot, int x, int z, int y, int ground, boolean step) {
		BlockState top = get(x, ground, z);
		boolean wet = !get(x, ground + 1, z).getFluidState().isEmpty();
		RoadStyle style = RoadStyle.on(top);
		// The edges wander in and out a little, differently on each side.
		double wander = hash(seed, spot.index / 7, spot.side > 0 ? 1 : 2, 21) * 0.9;
		double width = 1.7 + wander;
		double beyond = spot.distance - width;

		if (beyond <= 0) {
			boolean edge = beyond > -0.8;
			if (ground < y - 7) {
				// A cave mouth or ravine opened up under the road: cross it on planks.
				clear(x, y + 1, z, y + 4);
				set(x, y, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
				if (step) {
					set(x, y + 1, z, Blocks.SPRUCE_SLAB.defaultBlockState());
				}
				return;
			}
			for (int fy = Math.min(ground, y - 1); fy < y; fy++) {
				if (fy > ground || isTurf(get(x, fy, z))) {
					set(x, fy, z, style.fill);
				}
			}
			clear(x, y + 1, z, Math.max(ground, y + 4));
			BlockState surface = style.surface(hash(seed, x, z, 22));
			if (step) {
				set(x, y, z, style.solid);
				set(x, y + 1, z, style.slab);
			} else if (!edge || wet || hash(seed, x, z, 23) > 0.3) {
				pave(x, y, z, surface, style);
			} else {
				set(x, y, z, turf(top));
			}
			return;
		}
		if (wet || spot.distance > Road.REACH - 1) {
			return;
		}
		// Banks: ease the land up or down to the road, more gently the closer it already is.
		int highest = y + (int) Math.ceil(beyond * 1.2);
		int lowest = y - (int) Math.floor(beyond * 0.8);
		if (ground > highest) {
			clear(x, highest + 1, z, ground);
			set(x, highest, z, turf(top));
		} else if (ground < lowest && lowest - ground <= 6) {
			if (isTurf(top)) {
				set(x, ground, z, Blocks.DIRT.defaultBlockState());
			}
			for (int fy = ground + 1; fy < lowest; fy++) {
				set(x, fy, z, under(top));
			}
			set(x, lowest, z, turf(top));
		}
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
			set(x, y, z, RoadStyle.STONE.solid);
			set(x, y + 1, z, RoadStyle.STONE.slab);
		} else {
			pave(x, y, z, RoadStyle.STONE.surface(hash(seed, x, z, 22)), RoadStyle.STONE);
		}
		if (frame) {
			if (wall) {
				set(x, y + 1, z, Blocks.SPRUCE_LOG.defaultBlockState());
				set(x, y + 2, z, Blocks.SPRUCE_LOG.defaultBlockState());
				set(x, y + 3, z, Blocks.SPRUCE_LOG.defaultBlockState());
			} else {
				set(x, y + 4, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
				if (spot.distance < 0.75 && spot.index % 16 == 0) {
					set(x, y + 3, z, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
				}
			}
		}
	}

	/** What a bridge is made of. Short ones are mostly timber, long ones are a mix, and one bridge is the same all along. */
	enum Design {
		/** Wood all the way down: posts with beams and braces under the deck. */
		TIMBER,
		/** A wooden deck on stone pillars. */
		PILLARS,
		/** Stone arches. */
		STONE;

		static Design of(long seed, Road road, int index) {
			int length = road.bridgeLength[index];
			double roll = roll(seed, road, index, 31);
			if (length < 12) {
				return TIMBER;
			}
			if (length < LONG_BRIDGE) {
				return roll < 0.6 ? TIMBER : roll < 0.85 ? PILLARS : STONE;
			}
			return roll < 0.35 ? TIMBER : roll < 0.65 ? PILLARS : STONE;
		}

		/** A random number from 0 to 1 that is the same for the whole bridge. */
		static double roll(long seed, Road road, int index, int salt) {
			int start = road.bridgeStart[index];
			return hash(seed, (int) Math.floor(road.x[start]), (int) Math.floor(road.z[start]), salt);
		}
	}

	private void bridge(Spot spot, int x, int z, int y, int ground) {
		if (spot.distance > RAIL) {
			return;
		}
		Road road = spot.road;
		int length = road.bridgeLength[spot.index];
		clear(x, y + 1, z, y + 4);
		Design design = Design.of(seed, road, spot.index);
		// Supports stand at even distances, with one at each end.
		int spans = Math.max(1, Math.round(length / (design == Design.TIMBER ? 8f : design == Design.PILLARS ? 13f : 16f)));
		double span = (double) length / spans;
		double at = (spot.index - road.bridgeStart[spot.index] + 0.5) % span;
		double fromSupport = Math.min(at, span - at);
		if (design == Design.STONE) {
			stoneBridge(spot, x, z, y, ground, spans, span, fromSupport);
		} else {
			woodenBridge(spot, x, z, y, ground, design == Design.PILLARS, at, fromSupport);
		}
	}

	private void stoneBridge(Spot spot, int x, int z, int y, int ground, int arches, double span, double fromPier) {
		boolean rail = spot.distance > DECK;
		boolean pier = fromPier < 1.5;
		if (pier) {
			pillar(x, z, y - 1, ground);
		} else {
			// Thin in the middle of the arch, thick where it meets the pier.
			double centre = 1 - (fromPier - 1.5) / Math.max(1, span / 2 - 1.5);
			int depth = centre < 0.55 ? 0 : centre < 0.8 ? 1 : centre < 0.93 ? 2 : 3;
			pillar(x, z, y - 1, Math.max(ground, y - 1 - depth));
			footing(x, z, y, ground, fromPier);
		}
		set(x, y, z, masonry(x, y, z));
		if (rail) {
			connected(x, y + 1, z, Blocks.STONE_BRICK_WALL);
			if (fromPier < 0.6 && arches > 1) {
				set(x, y + 2, z, Blocks.LANTERN.defaultBlockState());
			}
		} else if (spot.road.step[spot.index]) {
			set(x, y + 1, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
		}
	}

	private void woodenBridge(Spot spot, int x, int z, int y, int ground, boolean pillars, double at, double fromSupport) {
		Road road = spot.road;
		int i = spot.index;
		int along = i - road.bridgeStart[i];
		int length = road.bridgeLength[i];
		boolean rail = spot.distance > DECK;
		boolean outer = spot.distance > 2.4;
		boolean end = along == 0 || along == length - 1;
		Timber wood = Timber.in(network.bridgeBiome(road, i), Design.roll(seed, road, i, 32));

		int before = Math.max(0, i - 1);
		int after = Math.min(road.length - 1, i + 1);
		boolean alongX = Math.abs(road.x[after] - road.x[before]) > Math.abs(road.z[after] - road.z[before]);
		BlockState lengthwise = wood.beam(alongX ? Direction.Axis.X : Direction.Axis.Z);
		BlockState across = wood.beam(alongX ? Direction.Axis.Z : Direction.Axis.X);

		set(x, y, z, rail ? lengthwise : wood.planks.defaultBlockState());
		double fromPost = fromSupport;
		if (pillars) {
			if (fromSupport < 1.5) {
				pillar(x, z, y - 1, ground);
			} else {
				footing(x, z, y, ground, fromSupport);
			}
			fromPost = fromSupport - 0.5;
		} else if (fromSupport < 1) {
			hang(x, y - 1, z, across);
			if (outer) {
				for (int py = y - 1; py > ground && py > y - 60; py--) {
					set(x, py, z, wood.log.defaultBlockState());
				}
			} else if (at < 1) {
				// Tall posts are tied together, but not where a boat could hit its head.
				for (int py = y - 7; py > Math.max(ground, level.getSeaLevel() + 3); py -= 6) {
					hang(x, py, z, across);
				}
			}
		}
		// Braces lean from each support out to the deck.
		if (outer && fromPost >= 1 && fromPost < 3) {
			hang(x, fromPost < 2 ? y - 2 : y - 1, z, lengthwise);
		}

		if (rail && length >= 5) {
			connected(x, y + 1, z, wood.fence);
			boolean lamp = end || length >= LONG_BRIDGE && at < 1 && along > 4 && along < length - 5;
			if (lamp && length >= 12 && outer) {
				set(x, y + 2, z, Blocks.LANTERN.defaultBlockState());
			}
		} else if (!rail && road.step[i]) {
			set(x, y + 1, z, wood.slab.defaultBlockState());
		}
	}

	/** Stonework from a height down to the ground. */
	private void pillar(int x, int z, int top, int ground) {
		for (int y = top; y > ground; y--) {
			set(x, y, z, masonry(x, y, z));
		}
	}

	/** The wider foot of a tall stone pillar. */
	private void footing(int x, int z, int deck, int ground, double fromPier) {
		if (fromPier < 2.5 && deck - ground > 6) {
			pillar(x, z, ground + 2, ground);
		}
	}

	/** Puts a beam in the open air, never in water or rock. */
	private void hang(int x, int y, int z, BlockState beam) {
		if (get(x, y, z).isAir()) {
			set(x, y, z, beam);
		}
	}

	private BlockState masonry(int x, int y, int z) {
		double roll = hash(seed, x * 31 + y, z, 24);
		return (roll < 0.72 ? Blocks.STONE_BRICKS : roll < 0.86 ? Blocks.MOSSY_STONE_BRICKS : roll < 0.95 ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE).defaultBlockState();
	}

	private enum Timber {
		OAK(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_SLAB),
		BIRCH(Blocks.BIRCH_PLANKS, Blocks.BIRCH_LOG, Blocks.BIRCH_FENCE, Blocks.BIRCH_SLAB),
		DARK_OAK(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_SLAB),
		JUNGLE(Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_LOG, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_SLAB),
		SPRUCE(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB),
		ACACIA(Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.ACACIA_FENCE, Blocks.ACACIA_SLAB);

		final Block planks;
		final Block log;
		final Block fence;
		final Block slab;

		Timber(Block planks, Block log, Block fence, Block slab) {
			this.planks = planks;
			this.log = log;
			this.fence = fence;
			this.slab = slab;
		}

		/** Wood that suits the biome. The roll, 0 to 1, picks between the kinds that do. */
		static Timber in(Holder<Biome> biome, double roll) {
			if (biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS)) {
				return ACACIA;
			}
			if (biome.is(BiomeTags.IS_JUNGLE)) {
				return JUNGLE;
			}
			if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f) {
				return roll < 0.65 ? SPRUCE : DARK_OAK;
			}
			return roll < 0.4 ? OAK : roll < 0.65 ? DARK_OAK : roll < 0.85 ? SPRUCE : BIRCH;
		}

		BlockState beam(Direction.Axis axis) {
			return log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
		}
	}

	/** Lanterns on posts along the last stretch before a village, on alternating sides. */
	private void lamps(Road road) {
		IntArrayList points = road.pointsNear(chunk.getPos().x(), chunk.getPos().z());
		if (points == null) {
			return;
		}
		for (int k = 0; k < points.size(); k++) {
			int i = points.getInt(k);
			int fromEnd = Math.min(i, road.length - 1 - i);
			if (fromEnd % 22 != 12 || fromEnd > 110 || i == 0 || i == road.length - 1 || road.kind[i] != Road.GROUND) {
				continue;
			}
			double tx = road.x[i + 1] - road.x[i - 1];
			double tz = road.z[i + 1] - road.z[i - 1];
			double size = Math.max(0.01, Math.hypot(tx, tz));
			int side = fromEnd / 22 % 2 == 0 ? 1 : -1;
			int x = (int) Math.floor(road.x[i] - tz / size * 3.6 * side);
			int z = (int) Math.floor(road.z[i] + tx / size * 3.6 * side);
			if (x >> 4 != minX >> 4 || z >> 4 != minZ >> 4 || inBuilding(x, z)) {
				continue;
			}
			int ground = groundAt(x, z, road.y[i]);
			if (Math.abs(ground - road.y[i]) > 3 || !get(x, ground + 1, z).isAir()) {
				continue;
			}
			Timber wood = Timber.in(level.getBiome(pos.set(x, ground, z)), 0);
			set(x, ground + 1, z, wood.fence.defaultBlockState());
			set(x, ground + 2, z, wood.fence.defaultBlockState());
			set(x, ground + 3, z, Blocks.LANTERN.defaultBlockState());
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
	private int groundAt(int x, int z, int planned) {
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

	/** Removes land and leaves, but keeps tree trunks and lets water be. */
	private void clear(int x, int fromY, int z, int toY) {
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

	private BlockState get(int x, int y, int z) {
		return level.getBlockState(pos.set(x, y, z));
	}

	private void set(int x, int y, int z, BlockState state) {
		level.setBlock(pos.set(x, y, z), state, Block.UPDATE_CLIENTS);
	}

	/** Lays road surface. Gravel over a cave would fall and leave a hole, so something firm goes there instead. */
	private void pave(int x, int y, int z, BlockState surface, RoadStyle style) {
		boolean falls = surface.getBlock() instanceof FallingBlock && FallingBlock.isFree(get(x, y - 1, z));
		set(x, y, z, falls ? style.solid : surface);
	}

	/** Places a fence or wall that joins up with its neighbours when the chunk finishes. */
	private void connected(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
		Compat.finishShapeLater(level.getChunk(pos), pos);
	}
}
