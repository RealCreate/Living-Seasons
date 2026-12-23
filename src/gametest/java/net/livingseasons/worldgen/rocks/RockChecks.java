package net.livingseasons.worldgen.rocks;

import java.util.HashSet;
import java.util.Set;

/** Checks on the shapes of rocks that need no world. */
public final class RockChecks {
	private RockChecks() {
	}

	/** Every block of a reef must be joined to its lowest layer, and every reef must come out of the water without towering over it. */
	public static void nothingFloats() {
		int lowest = 99, highest = 0;
		for (int i = 0; i < 400; i++) {
			int water = 3 + i % 22;
			RockGrower.Rock rock = SeaRocks.grow(i * 104729L, water);
			Set<Integer> left = new HashSet<>();
			int[] c = rock.cells();
			int bottom = 99;
			for (int k = 0; k < c.length; k += 3) {
				left.add(key(c[k], c[k + 1], c[k + 2]));
				bottom = Math.min(bottom, c[k + 1]);
			}
			java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
			for (int k = 0; k < c.length; k += 3) {
				if (c[k + 1] == bottom && left.remove(key(c[k], c[k + 1], c[k + 2]))) {
					queue.add(new int[] {c[k], c[k + 1], c[k + 2]});
				}
			}
			while (!queue.isEmpty()) {
				int[] at = queue.poll();
				for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
					if (left.remove(key(at[0] + d[0], at[1] + d[1], at[2] + d[2]))) {
						queue.add(new int[] {at[0] + d[0], at[1] + d[1], at[2] + d[2]});
					}
				}
			}
			if (!left.isEmpty()) {
				throw new AssertionError(left.size() + " blocks float in reef " + i);
			}
			lowest = Math.min(lowest, rock.top() - water);
			highest = Math.max(highest, rock.top() - water);
		}
		System.out.println("[SeaStacks] 400 reefs: nothing floats, tops " + lowest + " to " + highest + " blocks over the sea");
		if (lowest < 1 || highest > 12) {
			throw new AssertionError("reefs rise " + lowest + " to " + highest + " blocks out of the sea");
		}
	}

	private static int key(int x, int y, int z) {
		return (y + 64) << 16 | (x + 64) << 8 | z + 64;
	}
}
