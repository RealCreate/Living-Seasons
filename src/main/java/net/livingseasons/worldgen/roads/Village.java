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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
	private final List<Paved> paved = new ArrayList<>();
	private BoundingBox box;
	/** Whether streets count only where they are paved. Else the whole box around them counts, which can be a chunk. */
	private final boolean exact;

	/** The streets inside one chunk, in small parts. */
	private record Paved(BoundingBox all, List<BoundingBox> parts) {
	}

	Village(ChunkPos chunk, Structure.GenerationStub plan, boolean exact, Function<List<StructurePiece>, @Nullable Site> shaping) {
		this.shaping = shaping;
		this.exact = exact;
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
			if (exact && piece instanceof VillagePieces.Ground ground) {
				paved.add(new Paved(b, parts(ground)));
			} else {
				pieces.add(b);
			}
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
			if (near(b, px, pz, margin)) {
				return true;
			}
		}
		for (Paved street : paved) {
			if (near(street.all, px, pz, margin)) {
				for (BoundingBox part : street.parts) {
					if (near(part, px, pz, margin)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Whether a building or anything else but a street is this close. */
	boolean stands(double px, double pz, int margin) {
		return pieces.stream().anyMatch(b -> near(b, px, pz, margin));
	}

	private static boolean near(BoundingBox b, double px, double pz, int margin) {
		return px >= b.minX() - margin && px < b.maxX() + 1 + margin && pz >= b.minZ() - margin && pz < b.maxZ() + 1 + margin;
	}

	/** Boxes around the pavement in every 4 by 4 blocks. */
	private static List<BoundingBox> parts(VillagePieces.Ground ground) {
		Map<Long, BoundingBox> found = new LinkedHashMap<>();
		ground.columns((px, pz, y, house) -> found.merge((long) (px >> 2) << 32 | pz >> 2 & 0xffffffffL,
			new BoundingBox(px, y, pz, px, y, pz), (p, q) -> BoundingBox.encapsulating(p, q)));
		return List.copyOf(found.values());
	}

	/** Whether a building or street of this village is within some blocks of a position. */
	boolean covers(double px, double pz, int margin) {
		return px >= box.minX() - margin && px <= box.maxX() + 1 + margin && pz >= box.minZ() - margin && pz <= box.maxZ() + 1 + margin
			&& blocked(px, pz, margin);
	}

	double distanceTo(double px, double pz) {
		return Math.hypot(px - x, pz - z);
	}

	/** All street ends with room for a road, and places at the side of a street where one can leave the village. */
	List<Exit> openExits() {
		List<Exit> found = new ArrayList<>();
		for (Exit exit : exits) {
			if (clear(exit, 0)) {
				found.add(exit);
			}
		}
		for (Paved street : paved) {
			for (BoundingBox b : street.parts) {
				double cx = (b.minX() + b.maxX() + 1) / 2.0;
				double cz = (b.minZ() + b.maxZ() + 1) / 2.0;
				for (Exit exit : new Exit[] {new Exit(b.maxX() + 1, cz, 1, 0), new Exit(b.minX(), cz, -1, 0), new Exit(cx, b.maxZ() + 1, 0, 1), new Exit(cx, b.minZ(), 0, -1)}) {
					if (clear(exit, 5)) {
						found.add(exit);
					}
				}
			}
		}
		return found;
	}

	boolean isStreetEnd(Exit exit) {
		return exits.contains(exit);
	}

	/** Whether nothing is built in front of a place, for a road that is this wide to each side. */
	private boolean clear(Exit exit, int half) {
		for (int step = 6; step <= CLEARANCE; step += 3) {
			for (int side = -half; side <= half; side += Math.max(1, half)) {
				if (blocked(exit.x + exit.dx * step + exit.dz * side, exit.z + exit.dz * step + exit.dx * side, 2)) {
					return false;
				}
			}
		}
		return true;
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
