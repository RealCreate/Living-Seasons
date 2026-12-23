package net.livingseasons.skills;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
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
	/** What a block is to a tree. BUILT is anything solid that neither grows nor belongs to the ground; CROWN is what giant fungi wear for leaves. */
	public static final int OPEN = 0, LOG = 1, LEAF = 2, GROUND = 3, BUILT = 4, CROWN = 5;

	/** Hard end of the search. The biggest trees that grow have about 20,000 logs. */
	static final int MAX_LOGS = 40_000;
	private static final int MAX_RADIUS = 72;
	private static final int MAX_DEPTH = 12;
	/** Logs right above each other, from the ground up, that make a trunk. Roots and low branches are shorter. */
	private static final int TRUNK_HEIGHT = 4;
	private static final int TRUNK_RADIUS = 40;
	/** Logs in one layer above the roots that make a trunk a giant's, and how far up that layer is. */
	private static final int GIANT_TRUNK = 48, GIANT_LAYER = 5;
	/** How much higher or lower than its first block a trunk's foot can go on, on a slope. */
	private static final int TRUNK_SLOPE = 4;
	/** How far around the own tree its neighbours are followed. */
	private static final int NEIGHBOURHOOD = 8;
	/** Trunks with more logs than this never have gaps. */
	private static final int SLIM = 60;
	private static final int MIN_LEAVES = 4;
	/** A tree has at least one leaf against its wood for this many logs. A log house under a tree has far fewer. */
	private static final int LOGS_PER_LEAF = 4;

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

	/** Logs to spread from, by distance. */
	private static final class Front {
		private final List<LongArrayList> byDistance = new ArrayList<>();
		private int nearest;
		private int size;

		void push(long key, int distance) {
			while (byDistance.size() <= distance) {
				byDistance.add(new LongArrayList());
			}
			byDistance.get(distance).push(key);
			nearest = size == 0 ? distance : Math.min(nearest, distance);
			size++;
		}

		/** The smallest distance waiting. Only when something is. */
		int distance() {
			while (byDistance.get(nearest).isEmpty()) {
				nearest++;
			}
			return nearest;
		}

		long pop() {
			size--;
			return byDistance.get(nearest).popLong();
		}
	}

	private final Blocks blocks;
	private final Packing packing;
	private final int startX, startY, startZ, max;
	/** Distance to the closest trunk in half blocks, with THEIRS added when that is not the own trunk. */
	private final Long2IntOpenHashMap reached = new Long2IntOpenHashMap();
	private final Front own = new Front(), theirs = new Front();
	private final LongOpenHashSet trunk = new LongOpenHashSet();
	private final LongOpenHashSet leaves = new LongOpenHashSet();
	private boolean trunkFound, neighbourFound, touchesBuilding;
	private int crownBlocks, ownSteps;
	/** How far the own tree has come, in steps and in blocks. */
	private long top;
	private int farthest, minX, maxX, minZ, maxZ;

	private TreeShape(Blocks blocks, Packing packing, int x, int y, int z, int max) {
		this.max = max;
		this.blocks = blocks;
		this.packing = packing;
		startX = minX = maxX = x;
		startY = y;
		startZ = minZ = maxZ = z;
		reached.defaultReturnValue(NEW);
		top = packing.pack(x, y, z);
	}

	/**
	 * @param logs   what comes down when the log is cut: that log first, the others from the ground up. Empty if it is no tree,
	 *               or one that is too big
	 * @param tooBig a tree with more logs than allowed
	 * @param size   how many logs a tree that is too big has, or 0 if they were not all counted
	 */
	public record Result(long[] logs, boolean tooBig, int size) {
	}

	private static final Result NO_TREE = new Result(new long[0], false, 0);

	/** Finds the tree that the log here belongs to, if it has no more than max logs. */
	public static Result find(Blocks blocks, Packing packing, int x, int y, int z, int max) {
		TreeShape shape = new TreeShape(blocks, packing, x, y, z, max);
		boolean complete = shape.spread();
		return shape.result(complete);
	}

	/** False if it stopped early at a tree that is far too big: some of what it found could still turn out to be a neighbour's. */
	private boolean spread() {
		claim(packing.pack(startX, startY, startZ), 0);
		while (reached.size() < MAX_LOGS) {
			// Neighbours catch up first, so that they take back what is theirs before the own tree spreads on from there. At the
			// end they go on for as long as they could still be closer to one of the own logs.
			if (theirs.size > 0 && theirs.distance() < (own.size > 0 ? own.distance() : farthest)) {
				step(theirs, THEIRS);
			} else if (own.size > 0) {
				if (++ownSteps > 3 * max + 500) {
					return false;
				}
				step(own, 0);
			} else if (!bridgeGap()) {
				return true;
			}
		}
		return false;
	}

	/** The thin, curved trunks of some palms skip a block. Goes on from the top of such a trunk if there is wood just past it. */
	private boolean bridgeGap() {
		if (reached.size() > SLIM || neighbourFound) {
			return false;
		}
		int x = packing.x(top), y = packing.y(top), z = packing.z(top);
		for (int dy = 1; dy <= 2; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					long key = packing.pack(x + dx, y + dy, z + dz);
					if (reached.get(key) == NEW && blocks.kind(x + dx, y + dy, z + dz) == LOG) {
						claim(key, farthest + 4);
						return true;
					}
				}
			}
		}
		return false;
	}

	private void step(Front front, int owner) {
		int distance = front.distance();
		long key = front.pop();
		// A closer trunk may have claimed this log while it waited.
		if (reached.get(key) != (distance | owner)) {
			return;
		}
		int x = packing.x(key), y = packing.y(key), z = packing.z(key);
		if (owner == 0) {
			farthest = Math.max(farthest, distance);
			if (y > packing.y(top)) {
				top = key;
			}
			minX = Math.min(minX, x);
			maxX = Math.max(maxX, x);
			minZ = Math.min(minZ, z);
			maxZ = Math.max(maxZ, z);
		} else if (x < minX - NEIGHBOURHOOD || x > maxX + NEIGHBOURHOOD || z < minZ - NEIGHBOURHOOD || z > maxZ + NEIGHBOURHOOD) {
			return;
		}
		if (distance > 0 || owner == 0) {
			if (isTrunk(x, y, z) && isFoot(x, y, z) && !trunk.contains(key)) {
				if (!trunkFound) {
					trunkFound = true;
					collectTrunk(key);
				} else {
					neighbourFound = true;
					claim(key, THEIRS);
					return;
				}
			}
		}
		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					look(x + dx, y + dy, z + dz, distance + 1 + Math.abs(dx) + Math.abs(dy) + Math.abs(dz) | owner);
				}
			}
		}
	}

	private void look(int x, int y, int z, int state) {
		if (y < startY - MAX_DEPTH || Math.abs(x - startX) > MAX_RADIUS || Math.abs(z - startZ) > MAX_RADIUS) {
			return;
		}
		long key = packing.pack(x, y, z);
		if (reached.get(key) != NEW) {
			claim(key, state);
			return;
		}
		boolean mine = (state & THEIRS) == 0 && y >= startY;
		switch (blocks.kind(x, y, z)) {
			case LOG -> claim(key, state);
			case LEAF -> {
				if (mine) {
					leaves.add(key);
				}
			}
			case CROWN -> {
				if (mine) {
					crownBlocks++;
				}
			}
			case BUILT -> touchesBuilding |= mine;
			default -> {
			}
		}
	}

	/** Gives a log to a trunk that is closer than the one that had it. */
	private void claim(long key, int state) {
		int before = reached.get(key);
		int distance = state & ~THEIRS;
		if (before == NEW || distance < (before & ~THEIRS)) {
			reached.put(key, state);
			((state & THEIRS) == 0 ? own : theirs).push(key, distance);
		}
	}

	private boolean isLog(int x, int y, int z) {
		return reached.get(packing.pack(x, y, z)) != NEW || blocks.kind(x, y, z) == LOG;
	}

	private boolean isTrunk(int x, int y, int z) {
		for (int i = 1; i < TRUNK_HEIGHT; i++) {
			if (!isLog(x, y + i, z)) {
				return false;
			}
		}
		return true;
	}

	private boolean isFoot(int x, int y, int z) {
		int below = blocks.kind(x, y - 1, z);
		return below == GROUND || below == BUILT;
	}

	/**
	 * Every part of the own trunk near the ground. Roots thinner than two blocks end it, so neighbours stay apart. A giant's
	 * roots stand on their own feet well away from its trunk, so for a giant everything that hangs together down there counts.
	 */
	private void collectTrunk(long foot) {
		LongOpenHashSet low = lowLogs(foot, false);
		trunk.addAll(isGiant(low, packing.y(foot) + GIANT_LAYER) ? low : lowLogs(foot, true));
	}

	/** Whether these logs have one wide disc of wood at this height, and not just many slim trunks. */
	private boolean isGiant(LongOpenHashSet low, int layer) {
		LongOpenHashSet left = new LongOpenHashSet();
		for (long key : low) {
			if (packing.y(key) == layer) {
				left.add(key);
			}
		}
		LongArrayList open = new LongArrayList();
		while (left.size() >= GIANT_TRUNK) {
			long first = left.iterator().nextLong();
			left.remove(first);
			open.push(first);
			int size = 0;
			while (!open.isEmpty()) {
				long key = open.popLong();
				size++;
				int x = packing.x(key), z = packing.z(key);
				for (int i = 0; i < 4; i++) {
					long next = packing.pack(x + (i == 0 ? 1 : i == 1 ? -1 : 0), layer, z + (i == 2 ? 1 : i == 3 ? -1 : 0));
					if (left.remove(next)) {
						open.push(next);
					}
				}
			}
			if (size >= GIANT_TRUNK) {
				return true;
			}
		}
		return false;
	}

	private LongOpenHashSet lowLogs(long foot, boolean thick) {
		int bottom = packing.y(foot) - (thick ? TRUNK_SLOPE : MAX_DEPTH), top = packing.y(foot) + (thick ? TRUNK_SLOPE : GIANT_LAYER);
		LongOpenHashSet found = new LongOpenHashSet();
		LongArrayList open = new LongArrayList();
		open.push(foot);
		found.add(foot);
		while (!open.isEmpty()) {
			long key = open.popLong();
			int x = packing.x(key), y = packing.y(key), z = packing.z(key);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						int nx = x + dx, ny = y + dy, nz = z + dz;
						long next = packing.pack(nx, ny, nz);
						if (ny >= bottom && ny <= top && Math.abs(nx - startX) <= TRUNK_RADIUS && Math.abs(nz - startZ) <= TRUNK_RADIUS
							&& !found.contains(next) && isLog(nx, ny, nz) && (!thick || isLog(nx, ny + 1, nz))) {
							found.add(next);
							open.push(next);
						}
					}
				}
			}
		}
		return found;
	}

	private Result result(boolean complete) {
		LongArrayList found = new LongArrayList();
		long start = packing.pack(startX, startY, startZ);
		for (Long2IntMap.Entry e : reached.long2IntEntrySet()) {
			long key = e.getLongKey();
			if ((e.getIntValue() & THEIRS) == 0 && key != start && packing.y(key) >= startY) {
				found.add(key);
			}
		}
		// A log house has no natural leaves of its own, or only the few that a tree lays on its roof.
		int count = found.size() + 1;
		boolean leafy = leaves.size() >= MIN_LEAVES && leaves.size() * LOGS_PER_LEAF >= count;
		if (count < 2 || !leafy && !isBare(found)) {
			return NO_TREE;
		}
		if (!complete || count > max) {
			return new Result(new long[0], true, complete ? count : 0);
		}
		found.sort((a, b) -> Integer.compare(packing.y(a), packing.y(b)));
		found.add(0, start);
		return new Result(found.toLongArray(), false, 0);
	}

	/**
	 * Dead trees and the giant fungi of the Nether have no leaves to know them by, so this is strict: one slim trunk that
	 * stands alone and touches nothing that was built, with bare branches or a fungus crown on it.
	 */
	private boolean isBare(LongArrayList logs) {
		if (!trunkFound || neighbourFound || touchesBuilding) {
			return false;
		}
		int top = startY, foot = 0, branches = 0;
		LongOpenHashSet all = new LongOpenHashSet(logs);
		for (int i = 0; i < logs.size(); i++) {
			long key = logs.getLong(i);
			int x = packing.x(key), y = packing.y(key), z = packing.z(key);
			top = Math.max(top, y);
			if (y == startY + 1) {
				foot++;
				if (Math.abs(x - startX) > 5 || Math.abs(z - startZ) > 5) {
					return false;
				}
			}
			if (y > startY + 2 && !all.contains(packing.pack(x, y - 1, z)) && !all.contains(packing.pack(x, y + 1, z))) {
				branches++;
			}
		}
		int height = top - startY + 1;
		return foot <= 12 && (crownBlocks >= 10 && height >= 4 || branches >= 3 && height >= 7);
	}
}
