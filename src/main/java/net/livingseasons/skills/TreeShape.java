package net.livingseasons.skills;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the logs of one tree, without anything of Minecraft in it so that it can be tested on its own.
 *
 * <p>It spreads from log to log, nearest first. In a forest the crowns of neighbours touch, so it also looks for their
 * trunks: a column of logs standing on the ground. The first trunk it meets is the tree's own. From every other trunk a
 * second front spreads, and each log goes to the trunk it is closest to. The search ends when the own tree has nowhere
 * left to go, so its cost follows the size of the tree and not that of the forest.
 */
public final class TreeShape {
	/** What a block is to a tree. */
	public static final int OPEN = 0, LOG = 1, LEAF = 2, GROUND = 3, BUILT = 4;

	/** Hard end of the search. The biggest trees that grow have about 20,000 logs. */
	static final int MAX_LOGS = 40_000;
	private static final int MAX_RADIUS = 72;
	private static final int MAX_DEPTH = 12;
	private static final int TRUNK_HEIGHT = 4;
	private static final int MIN_LEAVES = 4;

	private static final int THEIRS = 1 << 30;
	private static final int NEW = -1;

	public interface Blocks {
		int kind(int x, int y, int z);
	}

	/** Packs a position. The caller chooses how, so that Minecraft's own packing can be used. */
	public interface Packing {
		long pack(int x, int y, int z);

		int x(long key);

		int y(long key);

		int z(long key);
	}

	private final Blocks blocks;
	private final Packing packing;
	private final int startX, startY, startZ;
	/** Distance to the closest trunk, with THEIRS added when that is not the own trunk. */
	private final Long2IntOpenHashMap reached = new Long2IntOpenHashMap();
	/** Logs to spread from, by distance. */
	private final List<LongArrayList> fronts = new ArrayList<>();
	private final LongOpenHashSet trunk = new LongOpenHashSet();
	private final LongOpenHashSet leaves = new LongOpenHashSet();
	private boolean trunkFound;
	private boolean touchesBuilding;
	private int nearest;
	/** Entries of the own tree that still wait in the fronts. */
	private int ownWaiting;

	private TreeShape(Blocks blocks, Packing packing, int x, int y, int z) {
		this.blocks = blocks;
		this.packing = packing;
		startX = x;
		startY = y;
		startZ = z;
		reached.defaultReturnValue(NEW);
	}

	/** The logs that come down when the log here is cut, that one first and the others from near to far. Empty if it is no tree. */
	public static long[] find(Blocks blocks, Packing packing, int x, int y, int z) {
		TreeShape shape = new TreeShape(blocks, packing, x, y, z);
		shape.spread();
		return shape.logs();
	}

	private void spread() {
		reach(packing.pack(startX, startY, startZ), 0);
		while (ownWaiting > 0 && reached.size() < MAX_LOGS) {
			while (fronts.get(nearest).isEmpty()) {
				nearest++;
			}
			int distance = nearest;
			long key = fronts.get(distance).popLong();
			int state = reached.get(key);
			// The same log can wait twice, when a closer trunk claimed it later.
			boolean theirs = (state & THEIRS) != 0;
			if (key == packing.pack(startX, startY, startZ) && distance > 0) {
				continue;
			}
			if (!theirs) {
				ownWaiting--;
			}
			if ((state & ~THEIRS) != distance) {
				continue;
			}
			int x = packing.x(key), y = packing.y(key), z = packing.z(key);
			if (isTrunkFoot(x, y, z) && !trunk.contains(key)) {
				if (!trunkFound) {
					trunkFound = true;
					collectTrunk(key);
				} else if (distance > 0) {
					reach(key, THEIRS);
					continue;
				}
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						look(x + dx, y + dy, z + dz, distance + 1 | state & THEIRS);
					}
				}
			}
		}
	}
}
