package net.livingseasons.worldgen.trees;

import it.unimi.dsi.fastutil.longs.Long2ByteLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;

/** The blocks of one tree, relative to the foot of its trunk. */
public final class GrownTree {
	private static final int SIZE = 1 << 20, MASK = (1 << 21) - 1;

	public final long[] positions;
	public final byte[] kinds;
	/** Horizontal reach in each direction, and the top. */
	public final int minX, maxX, minZ, maxZ, minY, maxY;

	GrownTree(Long2ByteLinkedOpenHashMap blocks) {
		positions = new long[blocks.size()];
		kinds = new byte[blocks.size()];
		int i = 0, x0 = 0, x1 = 0, y0 = 0, y1 = 0, z0 = 0, z1 = 0;
		for (Long2ByteMap.Entry e : blocks.long2ByteEntrySet()) {
			long k = e.getLongKey();
			positions[i] = k;
			kinds[i++] = e.getByteValue();
			x0 = Math.min(x0, x(k));
			x1 = Math.max(x1, x(k));
			y0 = Math.min(y0, y(k));
			y1 = Math.max(y1, y(k));
			z0 = Math.min(z0, z(k));
			z1 = Math.max(z1, z(k));
		}
		minX = x0;
		maxX = x1;
		minY = y0;
		maxY = y1;
		minZ = z0;
		maxZ = z1;
	}

	/** How far it reaches from the trunk, sideways. */
	public int reach() {
		return Math.max(Math.max(maxX, -minX), Math.max(maxZ, -minZ));
	}

	public static boolean isWood(byte kind) {
		return kind <= TreeGrower.BRANCH;
	}

	static long pack(int x, int y, int z) {
		return ((long) (x + SIZE) & MASK) << 42 | ((long) (y + SIZE) & MASK) << 21 | ((long) (z + SIZE) & MASK);
	}

	public static int x(long key) {
		return (int) (key >>> 42 & MASK) - SIZE;
	}

	public static int y(long key) {
		return (int) (key >>> 21 & MASK) - SIZE;
	}

	public static int z(long key) {
		return (int) (key & MASK) - SIZE;
	}
}
