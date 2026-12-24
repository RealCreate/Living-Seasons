package net.livingseasons.worldgen.ground;

import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.livingseasons.mixin.SinglePoolElementAccessor;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * One structure as the land sees it: the columns it fills, and how high the ground should be at its edge.
 *
 * <p>Structures bring their own air, usually a square box of it down to the height of their floor. That box is what cuts a
 * straight wall into a hill. The height of that floor along the edge is where the slopes around it start.
 */
public final class Site {
	/** How far slopes reach at most, and at least for the smallest structures. */
	static final int WIDEST = 48, NARROWEST = 14;
	/** The same for villages, whose houses already stand at the height of the land. */
	private static final int VILLAGE = 28;
	/** Chunks can only see structures that start this many chunks away or nearer, so slopes have to end before that. */
	static final int SIGHT = 8;
	/** Floors that are this much higher or lower than the usual one are balconies, cellars and towers. */
	private static final int LEVEL_GROUND = 5;
	/** A house of a village that stands higher than this above the land was not meant to stand on it. */
	private static final int HIGHEST_FILL = 12;
	private static final int NOTHING = Integer.MIN_VALUE;

	public final int minX, minZ, sizeX, sizeZ;
	/** Highest solid block of the ground at the floor of the largest building. */
	public final int ground;
	public final int reach;
	/** The ground height of each column that the structure fills, or NOTHING. */
	private final int[] filled;
	/** Edge columns as x, z and their own ground height. */
	private final int[] edgeX, edgeZ, edgeGround;
	private final int seenMinX, seenMinZ, seenMaxX, seenMaxZ;

	private Site(ChunkPos start, int minX, int minZ, int sizeX, int sizeZ, int ground, int reach, int[] filled, List<int[]> edge) {
		this.minX = minX;
		this.minZ = minZ;
		this.sizeX = sizeX;
		this.sizeZ = sizeZ;
		this.ground = ground;
		this.filled = filled;
		this.reach = reach;
		this.edgeX = edge.stream().mapToInt(e -> e[0]).toArray();
		this.edgeZ = edge.stream().mapToInt(e -> e[1]).toArray();
		this.edgeGround = edge.stream().mapToInt(e -> e[2]).toArray();
		this.seenMinX = start.getMinBlockX() - SIGHT * 16;
		this.seenMinZ = start.getMinBlockZ() - SIGHT * 16;
		this.seenMaxX = start.getMaxBlockX() + SIGHT * 16;
		this.seenMaxZ = start.getMaxBlockZ() + SIGHT * 16;
	}

	/**
	 * Reads a structure, or returns null if the land should stay as it is: it is no building made from templates, it floats, lies
	 * under the ground or in water, or it does not clear any land.
	 *
	 * @param land height of the highest solid block of the untouched land
	 */
	static @Nullable Site of(StructureStart start, StructureTemplateManager templates, int seaLevel, IntBinaryOperator land) {
		BoundingBox box = null;
		List<Part> parts = new ArrayList<>();
		for (StructurePiece piece : start.getPieces()) {
			if (piece instanceof PoolElementStructurePiece pool && pool.getElement().getProjection() == StructureTemplatePool.Projection.RIGID) {
				Part part = Part.of(pool, templates);
				if (part != null) {
					parts.add(part);
					box = box == null ? piece.getBoundingBox() : BoundingBox.encapsulating(box, piece.getBoundingBox());
				}
			}
		}
		if (box == null) {
			return null;
		}

		int minX = box.minX(), minZ = box.minZ(), minY = box.minY(), sizeX = box.getXSpan(), sizeZ = box.getZSpan();
		boolean[] filled = new boolean[sizeX * sizeZ];
		int[] bottom = new int[sizeX * sizeZ];
		Arrays.fill(bottom, Integer.MAX_VALUE);
		for (Part part : parts) {
			for (int x = 0; x < part.columns.sizeX; x++) {
				for (int z = 0; z < part.columns.sizeZ; z++) {
					if (part.columns.isWritten(x, z)) {
						int i = (part.x(x, z) - minX) * sizeZ + part.z(x, z) - minZ;
						filled[i] = true;
						bottom[i] = Math.min(bottom[i], part.position.getY() + part.columns.lowest(x, z));
					}
				}
			}
		}

		// All air in the outermost columns. Parts stand on top of each other, so this has to look at them together.
		BitSet[] air = new BitSet[sizeX * sizeZ];
		for (Part part : parts) {
			TemplateColumns columns = part.columns;
			for (int x = 0; x < columns.sizeX; x++) {
				for (int z = 0; z < columns.sizeZ; z++) {
					int cx = part.x(x, z) - minX, cz = part.z(x, z) - minZ, i = cx * sizeZ + cz;
					if (columns.isWritten(x, z) && isEdge(filled, sizeX, sizeZ, cx, cz)) {
						if (air[i] == null) {
							air[i] = new BitSet();
						}
						for (int y = columns.lowest(x, z); y <= columns.highest(x, z); y++) {
							if (columns.isAir(x, y, z)) {
								air[i].set(part.position.getY() + y - minY);
							}
						}
					}
				}
			}
		}

		// Buildings that do not touch each other each have their own floor.
		int[] ground = new int[sizeX * sizeZ];
		Arrays.fill(ground, NOTHING);
		boolean[] seen = new boolean[sizeX * sizeZ];
		List<int[]> edge = new ArrayList<>();
		int largest = 0, main = NOTHING;
		for (int from = 0; from < filled.length; from++) {
			if (filled[from] && !seen[from]) {
				IntArrayList building = building(filled, seen, sizeX, sizeZ, from);
				int floor = floor(building, bottom, air, minX, minY, minZ, sizeZ, box.maxY(), seaLevel, land, edge);
				if (floor != NOTHING) {
					for (int i : building) {
						ground[i] = floor;
					}
					if (building.size() > largest) {
						largest = building.size();
						main = floor;
					}
				}
			}
		}
		return main == NOTHING ? null : new Site(start.getChunkPos(), minX, minZ, sizeX, sizeZ, main,
			Math.clamp(Math.max(sizeX, sizeZ) * 2 / 3, NARROWEST, WIDEST), ground, edge);
	}

	/**
	 * Reads a village: every house has a floor of its own, and streets follow the land wherever it ends up. Null if the land should
	 * stay as it is, because the village lies at sea or has no houses on the land.
	 */
	static @Nullable Site ofVillage(ChunkPos start, List<StructurePiece> pieces, StructureTemplateManager templates, int seaLevel, IntBinaryOperator land) {
		BoundingBox middle = pieces.isEmpty() ? null : pieces.getFirst().getBoundingBox();
		if (middle == null || land.applyAsInt(middle.getCenter().getX(), middle.getCenter().getZ()) < seaLevel - 6) {
			return null;
		}
		record House(Part part, int floor, int off) {
		}
		if (pieces.getFirst() instanceof VillagePieces.Heart heart) {
			return ofOwnVillage(start, pieces, heart);
		}
		BoundingBox box = null;
		List<House> houses = new ArrayList<>();
		for (StructurePiece piece : pieces) {
			if (piece instanceof PoolElementStructurePiece pool && pool.getElement().getProjection() == StructureTemplatePool.Projection.RIGID) {
				Part part = Part.of(pool, templates);
				BoundingBox b = piece.getBoundingBox();
				int floor = b.minY() + pool.getGroundLevelDelta() - 1;
				int height = part == null ? 0 : land.applyAsInt(b.getCenter().getX(), b.getCenter().getZ());
				// Not cellars, nor what is built on top of other houses or hangs in the air.
				if (part != null && b.maxY() > height && floor <= Math.max(height, seaLevel - 1) + HIGHEST_FILL) {
					houses.add(new House(part, floor, Math.abs(floor - height)));
					box = box == null ? b : BoundingBox.encapsulating(box, b);
				}
			}
		}
		if (box == null) {
			return null;
		}
		int minX = box.minX(), minZ = box.minZ(), sizeX = box.getXSpan(), sizeZ = box.getZSpan();
		int[] ground = new int[sizeX * sizeZ];
		Arrays.fill(ground, NOTHING);
		// Where one part of a house stands on another, the one closest to the land has the door.
		houses.sort((a, b) -> Integer.compare(b.off, a.off));
		for (House house : houses) {
			for (int x = 0; x < house.part.columns.sizeX; x++) {
				for (int z = 0; z < house.part.columns.sizeZ; z++) {
					if (house.part.columns.isWritten(x, z)) {
						ground[(house.part.x(x, z) - minX) * sizeZ + house.part.z(x, z) - minZ] = house.floor;
					}
				}
			}
		}
		boolean[] filled = new boolean[ground.length];
		for (int i = 0; i < ground.length; i++) {
			filled[i] = ground[i] != NOTHING;
		}
		List<int[]> edge = new ArrayList<>();
		for (int i = 0; i < ground.length; i++) {
			if (filled[i] && isEdge(filled, sizeX, sizeZ, i / sizeZ, i % sizeZ)) {
				edge.add(new int[] {minX + i / sizeZ, minZ + i % sizeZ, ground[i]});
			}
		}
		return edge.isEmpty() ? null : new Site(start, minX, minZ, sizeX, sizeZ, houses.getLast().floor, VILLAGE, ground, edge);
	}

	/** The same for one of our own villages, which knows the height of every floor and street. */
	private static @Nullable Site ofOwnVillage(ChunkPos start, List<StructurePiece> pieces, VillagePieces.Heart heart) {
		BoundingBox box = null;
		for (StructurePiece piece : pieces) {
			if (piece instanceof VillagePieces.OnLand) {
				box = box == null ? piece.getBoundingBox() : BoundingBox.encapsulating(box, piece.getBoundingBox());
			}
		}
		if (box == null) {
			return null;
		}
		// One more on each side for the level ground around a house.
		int minX = box.minX() - 1, minZ = box.minZ() - 1, sizeX = box.getXSpan() + 2, sizeZ = box.getZSpan() + 2;
		int[] ground = new int[sizeX * sizeZ];
		Arrays.fill(ground, NOTHING);
		for (boolean wanted : new boolean[] {true, false}) {
			for (StructurePiece piece : pieces) {
				if (piece instanceof VillagePieces.OnLand land) {
					land.columns((x, z, height, apron) -> {
						if (apron == wanted) {
							ground[(x - minX) * sizeZ + z - minZ] = height;
						}
					});
				}
			}
		}
		boolean[] filled = new boolean[ground.length];
		for (int i = 0; i < ground.length; i++) {
			filled[i] = ground[i] != NOTHING;
		}
		List<int[]> edge = new ArrayList<>();
		for (int i = 0; i < ground.length; i++) {
			if (filled[i] && isEdge(filled, sizeX, sizeZ, i / sizeZ, i % sizeZ)) {
				edge.add(new int[] {minX + i / sizeZ, minZ + i % sizeZ, ground[i]});
			}
		}
		return new Site(start, minX, minZ, sizeX, sizeZ, heart.stone.getY(), VILLAGE, ground, edge);
	}

	/** YUNG's ocean monument. Its lowest layer is feet that go down into the ground, the one above is the sea floor between them. */
	static @Nullable Site ofMonument(StructureStart start, StructureTemplateManager templates) {
		if (!(start.getPieces().getFirst() instanceof PoolElementStructurePiece piece)) {
			return null;
		}
		Part part = Part.of(piece, templates);
		if (part == null) {
			return null;
		}
		BoundingBox box = piece.getBoundingBox();
		int minX = box.minX(), minZ = box.minZ(), sizeX = box.getXSpan(), sizeZ = box.getZSpan(), floor = box.minY() + 1;
		int[] ground = new int[sizeX * sizeZ];
		Arrays.fill(ground, NOTHING);
		boolean[] filled = new boolean[ground.length];
		for (int x = 0; x < part.columns.sizeX; x++) {
			for (int z = 0; z < part.columns.sizeZ; z++) {
				if (part.columns.isWritten(x, z)) {
					int i = (part.x(x, z) - minX) * sizeZ + part.z(x, z) - minZ;
					ground[i] = floor;
					filled[i] = true;
				}
			}
		}
		List<int[]> edge = new ArrayList<>();
		for (int i = 0; i < ground.length; i++) {
			if (filled[i] && isEdge(filled, sizeX, sizeZ, i / sizeZ, i % sizeZ)) {
				edge.add(new int[] {minX + i / sizeZ, minZ + i % sizeZ, floor});
			}
		}
		return edge.isEmpty() ? null : new Site(start.getChunkPos(), minX, minZ, sizeX, sizeZ, floor, WIDEST, ground, edge);
	}

	/** All columns that hang together with one. */
	private static IntArrayList building(boolean[] filled, boolean[] seen, int sizeX, int sizeZ, int from) {
		IntArrayList columns = new IntArrayList();
		columns.add(from);
		seen[from] = true;
		for (int next = 0; next < columns.size(); next++) {
			int x = columns.getInt(next) / sizeZ, z = columns.getInt(next) % sizeZ;
			for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				int nx = x + step[0], nz = z + step[1], n = nx * sizeZ + nz;
				if (nx >= 0 && nz >= 0 && nx < sizeX && nz < sizeZ && filled[n] && !seen[n]) {
					seen[n] = true;
					columns.add(n);
				}
			}
		}
		return columns;
	}

	/** Where the land should join a building, or NOTHING. Adds the building's outermost columns to the edge. */
	private static int floor(IntArrayList building, int[] bottom, BitSet[] air, int minX, int minY, int minZ, int sizeZ, int top, int seaLevel,
			IntBinaryOperator land, List<int[]> edge) {
		// Every floor along the edge. The lowest common one is the one that people walk in at.
		Int2IntOpenHashMap counts = new Int2IntOpenHashMap();
		int edges = 0, lowest = Integer.MAX_VALUE, x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = 0, z1 = 0;
		for (int i : building) {
			lowest = Math.min(lowest, bottom[i]);
			x0 = Math.min(x0, i / sizeZ);
			x1 = Math.max(x1, i / sizeZ);
			z0 = Math.min(z0, i % sizeZ);
			z1 = Math.max(z1, i % sizeZ);
			if (air[i] != null) {
				edges++;
				for (int y = air[i].nextSetBit(0); y >= 0; y = air[i].nextSetBit(air[i].nextClearBit(y))) {
					counts.addTo(minY + y - 1, 1);
				}
			}
		}
		int most = 0, usual = NOTHING;
		for (int count : counts.values()) {
			most = Math.max(most, count);
		}
		if (most * 4 < edges) {
			// It hardly brings any air of its own, so it does not cut into the land either.
			return NOTHING;
		}
		for (var entry : counts.int2IntEntrySet()) {
			if (entry.getIntValue() * 2 >= most && (usual == NOTHING || entry.getIntKey() < usual)) {
				usual = entry.getIntKey();
			}
		}
		if (usual == NOTHING || usual <= seaLevel - 2) {
			return NOTHING;
		}

		int[] heights = new int[9];
		for (int i = 0; i < 9; i++) {
			heights[i] = land.applyAsInt(minX + x0 + (x1 - x0) * (i % 3) / 2, minZ + z0 + (z1 - z0) * (i / 3) / 2);
		}
		int centre = heights[4];
		Arrays.sort(heights);
		boolean floats = lowest > Math.max(centre, heights[4]) + 3, buried = usual < heights[0] - 40 || top < heights[0], inWater = heights[4] < seaLevel - 3;
		if (floats || buried || inWater) {
			return NOTHING;
		}

		for (int i : building) {
			if (air[i] != null) {
				int nearest = NOTHING;
				for (int y = air[i].nextSetBit(0); y >= 0; y = air[i].nextSetBit(air[i].nextClearBit(y))) {
					int floor = minY + y - 1;
					if (Math.abs(floor - usual) <= LEVEL_GROUND && (nearest == NOTHING || Math.abs(floor - usual) < Math.abs(nearest - usual))) {
						nearest = floor;
					}
				}
				if (nearest != NOTHING) {
					edge.add(new int[] {minX + i / sizeZ, minZ + i % sizeZ, nearest});
				}
			}
		}
		return usual;
	}

	private static boolean isEdge(boolean[] filled, int sizeX, int sizeZ, int x, int z) {
		return x == 0 || z == 0 || x == sizeX - 1 || z == sizeZ - 1
			|| !filled[(x - 1) * sizeZ + z] || !filled[(x + 1) * sizeZ + z] || !filled[x * sizeZ + z - 1] || !filled[x * sizeZ + z + 1];
	}

	boolean touches(ChunkPos chunk) {
		return chunk.getMaxBlockX() >= minX - reach && chunk.getMinBlockX() < minX + sizeX + reach
			&& chunk.getMaxBlockZ() >= minZ - reach && chunk.getMinBlockZ() < minZ + sizeZ + reach;
	}

	/** The outermost columns, each as x, z and the ground height it should have. */
	public int[][] edge() {
		int[][] out = new int[edgeX.length][];
		for (int i = 0; i < out.length; i++) {
			out[i] = new int[] {edgeX[i], edgeZ[i], edgeGround[i]};
		}
		return out;
	}

	public boolean fills(int x, int z) {
		return x >= minX && z >= minZ && x < minX + sizeX && z < minZ + sizeZ && filled[(x - minX) * sizeZ + z - minZ] != NOTHING;
	}

	/** The edge columns that can matter to a chunk. */
	int[] edgeNear(ChunkPos chunk) {
		int count = 0;
		int[] near = new int[edgeX.length];
		for (int i = 0; i < edgeX.length; i++) {
			if (edgeX[i] >= chunk.getMinBlockX() - reach && edgeX[i] <= chunk.getMaxBlockX() + reach
				&& edgeZ[i] >= chunk.getMinBlockZ() - reach && edgeZ[i] <= chunk.getMaxBlockZ() + reach) {
				near[count++] = i;
			}
		}
		return Arrays.copyOf(near, count);
	}

	/**
	 * How the land may lie in one column.
	 *
	 * @param near what {@link #edgeNear} gave for the chunk
	 * @param uneven from -1 to 1, slowly changing over the land, so that slopes do not follow the square outline
	 * @return ground height, how far the land may be above or below it, and how far away the structure is; null if it is too far away
	 */
	double @Nullable [] at(int x, int z, int[] near, double uneven) {
		int cx = x - minX, cz = z - minZ;
		if (cx >= 0 && cz >= 0 && cx < sizeX && cz < sizeZ && filled[cx * sizeZ + cz] != NOTHING) {
			return new double[] {filled[cx * sizeZ + cz], 0, 0};
		}
		double closest = Double.MAX_VALUE, weights = 0, sum = 0;
		for (int i : near) {
			double dx = x - edgeX[i], dz = z - edgeZ[i];
			double square = dx * dx + dz * dz;
			closest = Math.min(closest, square);
			double weight = 1 / (square * square);
			weights += weight;
			sum += weight * edgeGround[i];
		}
		double distance = Math.sqrt(closest);
		if (distance >= reach) {
			return null;
		}
		double toBorder = Math.min(Math.min(x - seenMinX, seenMaxX - x), Math.min(z - seenMinZ, seenMaxZ - z));
		double part = Math.max(distance / reach, 1 - toBorder / 20);
		if (part >= 1) {
			return null;
		}
		double free = slope(distance * (1 + 0.5 * uneven)) + 14 * part * part * part / (1 - part);
		return new double[] {sum / weights, free, distance};
	}

	/** Nearly level at the walls, then steeper and steeper up to a walkable hillside. */
	private static double slope(double distance) {
		return 0.8 * distance * distance / (distance + 9);
	}

	/** One template of the structure, turned and put in its place. */
	private record Part(TemplateColumns columns, BlockPos position, net.minecraft.world.level.block.Rotation rotation) {
		static @Nullable Part of(PoolElementStructurePiece piece, StructureTemplateManager templates) {
			StructurePoolElement element = piece.getElement();
			if (!(element instanceof SinglePoolElement)) {
				return null;
			}
			Either<Identifier, StructureTemplate> template = ((SinglePoolElementAccessor) element).livingseasons$template();
			TemplateColumns columns = TemplateColumns.of(template.map(templates::getOrEmpty, t -> t));
			return new Part(columns, piece.getPosition(), piece.getRotation());
		}

		int x(int x, int z) {
			return position.getX() + StructureTemplate.transform(new BlockPos(x, 0, z), Mirror.NONE, rotation, BlockPos.ZERO).getX();
		}

		int z(int x, int z) {
			return position.getZ() + StructureTemplate.transform(new BlockPos(x, 0, z), Mirror.NONE, rotation, BlockPos.ZERO).getZ();
		}
	}
}
