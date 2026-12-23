package net.livingseasons.worldgen.roads;

import net.livingseasons.worldgen.ground.Site;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** A village as the world generator will build it: where it is, its buildings, and where its streets end. */
final class Village {
	/** How far past the end of a street must be free of buildings for a road to leave there. */
	private static final int CLEARANCE = 24;

	/** A street end, with the direction that leads out of the village. */
	record Exit(double x, double z, int dx, int dz) {
	}

	final int chunkX;
	final int chunkZ;
	/** The village's meeting point, where it starts to grow from. */
	final double x;
	final double z;
	private Structure.@Nullable GenerationStub plan;
	/** How the land is shaped to its houses, if it is. */
	private final Function<List<StructurePiece>, @Nullable Site> shaping;
	private @Nullable Site site;
	private final List<BoundingBox> pieces = new ArrayList<>();
	private final List<Exit> exits = new ArrayList<>();
	private BoundingBox box;

	Village(ChunkPos chunk, Structure.GenerationStub plan, Function<List<StructurePiece>, @Nullable Site> shaping) {
		this.shaping = shaping;
		chunkX = chunk.x();
		chunkZ = chunk.z();
		x = plan.position().getX() + 0.5;
		z = plan.position().getZ() + 0.5;
		this.plan = plan;
	}

	/** Works out the buildings and streets. That is slow, so it only happens for villages that get a road. */
	synchronized void layOut() {
		if (plan == null) {
			return;
		}
		List<BoundingBox> streets = new ArrayList<>();
		BoundingBox all = new BoundingBox(plan.position());
		List<StructurePiece> built = plan.getPiecesBuilder().build().pieces();
		for (StructurePiece piece : built) {
			BoundingBox b = piece.getBoundingBox();
			pieces.add(b);
			all = BoundingBox.encapsulating(all, b);
			// Pool elements print the template they place, for example minecraft:village/plains/streets/corner_01.
			if (piece instanceof PoolElementStructurePiece pool) {
				String name = pool.getElement().toString();
				if (name.contains("/streets/") || name.contains("/terminators/")) {
					streets.add(b);
				}
			}
		}
		box = all;
		for (BoundingBox b : streets) {
			double cx = (b.minX() + b.maxX() + 1) / 2.0;
			double cz = (b.minZ() + b.maxZ() + 1) / 2.0;
			int sizeX = b.getXSpan();
			int sizeZ = b.getZSpan();
			if (sizeX * 2 >= sizeZ) {
				addExit(b.maxX() + 1, cz, 1, 0);
				addExit(b.minX(), cz, -1, 0);
			}
			if (sizeZ * 2 >= sizeX) {
				addExit(cx, b.maxZ() + 1, 0, 1);
				addExit(cx, b.minZ(), 0, -1);
			}
		}
		if (!built.isEmpty() && built.getFirst() instanceof VillagePieces.Heart heart) {
			heart.eachEnd((ex, ez, out) -> exits.add(new Exit(ex + 0.5 + out.getStepX() * 0.5, ez + 0.5 + out.getStepZ() * 0.5, out.getStepX(), out.getStepZ())));
		}
		site = shaping.apply(built);
		plan = null;
	}

	/** What the houses mean for the land, or null if it stays as it is. */
	@Nullable Site site() {
		layOut();
		return site;
	}

	private void addExit(double ex, double ez, int dx, int dz) {
		if (!blocked(ex + dx * 1.5, ez + dz * 1.5, 1)) {
			exits.add(new Exit(ex, ez, dx, dz));
		}
	}

	private boolean blocked(double px, double pz, int margin) {
		for (BoundingBox b : pieces) {
			if (px >= b.minX() - margin && px < b.maxX() + 1 + margin && pz >= b.minZ() - margin && pz < b.maxZ() + 1 + margin) {
				return true;
			}
		}
		return false;
	}

	/** Whether a building or street of this village is within some blocks of a position. */
	boolean covers(double px, double pz, int margin) {
		return px >= box.minX() - margin && px <= box.maxX() + 1 + margin && pz >= box.minZ() - margin && pz <= box.maxZ() + 1 + margin
			&& blocked(px, pz, margin);
	}

	double distanceTo(double px, double pz) {
		return Math.hypot(px - x, pz - z);
	}

	/**
	 * The street end that leads best towards a point: closest to it, with no buildings in the way.
	 *
	 * @param hardship how bad the land in front of a street end is, in blocks of detour that it is worth to avoid it
	 */
	Exit exitTowards(double tx, double tz, ToDoubleFunction<Exit> hardship) {
		Exit best = null;
		double bestScore = Double.MAX_VALUE;
		double length = Math.max(1, distanceTo(tx, tz));
		for (Exit exit : exits) {
			double score = Math.hypot(tx - exit.x, tz - exit.z);
			// Leaving straight at the other village beats leaving sideways.
			score -= 24 * (exit.dx * (tx - x) + exit.dz * (tz - z)) / length;
			for (int step = 3; step <= CLEARANCE; step += 3) {
				if (blocked(exit.x + exit.dx * step, exit.z + exit.dz * step, 2)) {
					score += 25;
				}
			}
			score += hardship.applyAsDouble(exit);
			if (score < bestScore) {
				bestScore = score;
				best = exit;
			}
		}
		if (best != null) {
			return best;
		}
		// No street with an open end: stop at the edge of the village that faces the other one.
		boolean alongX = Math.abs(tx - x) > Math.abs(tz - z);
		int dx = alongX ? (tx > x ? 1 : -1) : 0;
		int dz = alongX ? 0 : (tz > z ? 1 : -1);
		return new Exit(x + dx * box.getXSpan() / 2.0, z + dz * box.getZSpan() / 2.0, dx, dz);
	}
}
