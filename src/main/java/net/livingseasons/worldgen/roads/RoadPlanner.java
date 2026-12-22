package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Plans one road between two villages the way people would lay one: around mountains instead of over them, across
 * rivers where the crossing is short, and never steeper than a horse can walk.
 *
 * <p>First a search over a coarse grid finds the route, then the route is smoothed into curves, bridges are
 * straightened, and finally the height of the road is worked out along the whole line.
 */
final class RoadPlanner {
	private static final int GRID = 16;
	/** Above 1 the search heads for the goal more directly. Curves cost at least 1 and about 1.2 a block, so this loses little. */
	private static final double HURRY = 1.2;
	/** Gives up when the search has looked at this many grid points. */
	private static final int MAX_NODES = 9000;
	/** Widest water a road crosses, in blocks. */
	private static final int MAX_BRIDGE = 130;
	/** Tallest bridge pier and deepest tunnel. */
	private static final int MAX_DROP = 48;
	private static final int MAX_TUNNEL = 120;
	/** Longest and deepest valley that a road crosses in one straight line, and how far the land must fall away for that. */
	private static final int MAX_LEAP = 112;
	private static final int MAX_LEAP_DROP = 140;
	private static final int VALLEY = 13;
	/** Distance to keep from the middle of a giant tree, with room for its roots. */
	private static final int TRUNK = 20;
	/**
	 * Steepness to try, in blocks up per block forward: gentle first. At one in four every height lasts four blocks, which
	 * leaves room for a slab before each step even on a diagonal, so nobody has to jump. Do not go steeper.
	 */
	private static final float[] GRADES = {0.17f, 0.25f};
	/** Banks this high or low are fine. Beyond that the road becomes a bridge or a tunnel. */
	private static final int MAX_FILL = 4;
	private static final int MAX_CUT = 7;
	private static final int[][] MOVES = {
		{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
		{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

	private final RoadNetwork network;
	private final Village a;
	private final Village b;
	private final int sea;
	private final long seed;
	private final List<Leap> leaps = new ArrayList<>();
	private final Long2IntOpenHashMap heights = new Long2IntOpenHashMap();

	RoadPlanner(RoadNetwork network, Village a, Village b) {
		this.network = network;
		this.a = a;
		this.b = b;
		this.sea = network.seaLevel();
		this.seed = network.seed();
		heights.defaultReturnValue(Integer.MIN_VALUE);
	}

	/** The finished road, or null when the land allows none. */
	@Nullable Road plan() {
		a.layOut();
		b.layOut();
		Village.Exit from = a.exitTowards(b.x, b.z);
		Village.Exit to = b.exitTowards(a.x, a.z);
		List<double[]> route = route(from, to);
		if (route == null) {
			return null;
		}
		List<double[]> line = smooth(route);
		// Straightening a bridge can move its ends a little, so look for water twice.
		for (int pass = 0; pass < 2; pass++) {
			line = straightenBridges(line, floors(line));
		}
		for (Leap leap : leaps) {
			line = straightenLeap(line, leap);
		}
		boolean[] leaping = new boolean[line.size()];
		for (Leap leap : leaps) {
			int start = nearest(line, leap.x1, leap.z1);
			int end = nearest(line, leap.x2, leap.z2);
			if (start < end) {
				Arrays.fill(leaping, start, end + 1, true);
			}
		}
		short[] floor = floors(line);
		for (float grade : GRADES) {
			Road road = grade(line, floor, leaping, grade, grade == GRADES[GRADES.length - 1]);
			if (road != null) {
				return road;
			}
		}
		return null;
	}

	private int ground(int x, int z, int near) {
		long key = (long) x << 32 | z & 0xffffffffL;
		int known = heights.get(key);
		if (known == Integer.MIN_VALUE) {
			known = network.ground(x, z, near);
			heights.put(key, known);
		}
		return known;
	}

	private boolean water(int ground) {
		return ground < sea - 1;
	}

	// ---------------------------------------------------------------- route

	private static final class Node {
		final int gx;
		final int gz;
		double cost = Double.MAX_VALUE;
		double waterRun;
		@Nullable Node parent;
		boolean done;
		/** Reached in one go across a valley. */
		boolean leap;

		Node(int gx, int gz) {
			this.gx = gx;
			this.gz = gz;
		}
	}

	/** A stretch that crosses a valley in a straight line. */
	private record Leap(double x1, double z1, double x2, double z2) {
	}

	private record Open(Node node, double cost, double total, int order) {
	}

	private @Nullable List<double[]> route(Village.Exit from, Village.Exit to) {
		int startX = (int) Math.round((from.x() + from.dx() * 20) / GRID);
		int startZ = (int) Math.round((from.z() + from.dz() * 20) / GRID);
		int goalX = (int) Math.round((to.x() + to.dx() * 20) / GRID);
		int goalZ = (int) Math.round((to.z() + to.dz() * 20) / GRID);
		RoadNetwork.Link link = new RoadNetwork.Link(a, b);

		Long2ObjectOpenHashMap<Node> nodes = new Long2ObjectOpenHashMap<>();
		PriorityQueue<Open> open = new PriorityQueue<>((p, q) -> {
			int c = Double.compare(p.total, q.total);
			return c != 0 ? c : Integer.compare(p.order, q.order);
		});
		Node start = new Node(startX, startZ);
		start.cost = 0;
		nodes.put(key(startX, startZ), start);
		int order = 0;
		open.add(new Open(start, 0, 0, order++));
		int visited = 0;
		while (!open.isEmpty()) {
			Open next = open.poll();
			Node node = next.node;
			if (node.done || next.cost > node.cost) {
				continue;
			}
			node.done = true;
			if (node.gx == goalX && node.gz == goalZ) {
				List<double[]> route = new ArrayList<>();
				route.add(new double[] {to.x(), to.z()});
				route.add(new double[] {to.x() + to.dx() * 8, to.z() + to.dz() * 8});
				for (Node n = node; n != null; n = n.parent) {
					route.add(new double[] {n.gx * GRID + 0.5, n.gz * GRID + 0.5});
					if (n.leap && n.parent != null) {
						leaps.add(new Leap(n.parent.gx * GRID + 0.5, n.parent.gz * GRID + 0.5, n.gx * GRID + 0.5, n.gz * GRID + 0.5));
					}
				}
				route.add(new double[] {from.x() + from.dx() * 8, from.z() + from.dz() * 8});
				route.add(new double[] {from.x(), from.z()});
				Collections.reverse(route);
				return route;
			}
			if (++visited > MAX_NODES) {
				return null;
			}
			int here = ground(node.gx * GRID, node.gz * GRID, network.maxY());
			for (int[] move : MOVES) {
				int gx = node.gx + move[0];
				int gz = node.gz + move[1];
				double x = gx * GRID;
				double z = gz * GRID;
				if (!link.reaches(x, z, 64)) {
					continue;
				}
				Node to2 = nodes.computeIfAbsent(key(gx, gz), k -> new Node(gx, gz));
				if (to2.done) {
					continue;
				}
				double length = Math.hypot(move[0], move[1]) * GRID;
				int there = ground((int) x, (int) z, here);
				double run = 0;
				double cost = length * (1 + 0.45 * meander(x, z));
				double rise = Math.abs(Math.max(there, sea) - Math.max(here, sea)) / length;
				cost += length * (60 * rise * rise + (rise > 0.4 ? 40 * (rise - 0.4) : 0));
				if (water(there)) {
					run = node.waterRun + length;
					if (run > MAX_BRIDGE) {
						continue;
					}
					cost += length * 3 + (water(here) ? 0 : 50);
				}
				if (a.covers(x, z, 6) || b.covers(x, z, 6)) {
					cost += length * 12;
				}
				// Around giant trees, not through their trunks. A move can be 36 blocks long, so look halfway too.
				if (network.giantTreeNear(x, z, TRUNK) || network.giantTreeNear((x + node.gx * GRID) / 2, (z + node.gz * GRID) / 2, TRUNK)) {
					cost += length * 12;
				}
				double total = node.cost + cost;
				if (total < to2.cost) {
					to2.cost = total;
					to2.parent = node;
					to2.leap = false;
					to2.waterRun = run;
					open.add(new Open(to2, total, total + Math.hypot(gx - goalX, gz - goalZ) * GRID * HURRY, order++));
				}
			}
			for (int k = 0; k < 8; k++) {
				Node far = leapFrom(node, MOVES[k], here, nodes, link);
				if (far == null) {
					continue;
				}
				double length = Math.hypot(far.gx - node.gx, far.gz - node.gz) * GRID;
				double total = node.cost + 50 + length * 1.7;
				if (total < far.cost) {
					far.cost = total;
					far.parent = node;
					far.leap = true;
					far.waterRun = 0;
					open.add(new Open(far, total, total + Math.hypot(far.gx - goalX, far.gz - goalZ) * GRID * HURRY, order++));
				}
			}
		}
		return null;
	}

	/** The other side of a valley that starts right here in some direction, if a level bridge can reach it. */
	private @Nullable Node leapFrom(Node node, int[] move, int here, Long2ObjectOpenHashMap<Node> nodes, RoadNetwork.Link link) {
		int before = here;
		int lowest = here;
		for (int step = 1; ; step++) {
			int gx = node.gx + move[0] * step;
			int gz = node.gz + move[1] * step;
			double x = gx * GRID;
			double z = gz * GRID;
			double length = Math.hypot(move[0], move[1]) * GRID * step;
			if (length > MAX_LEAP || !link.reaches(x, z, 64) || network.giantTreeNear(x, z, TRUNK)) {
				return null;
			}
			int there = ground((int) x, (int) z, before);
			if (step == 1 && here - Math.max(there, sea) < 8) {
				return null;
			}
			before = there;
			if (Math.abs(there - here) <= length * 0.15) {
				if (here - lowest < VALLEY || water(there)) {
					return null;
				}
				Node far = nodes.computeIfAbsent(key(gx, gz), k -> new Node(gx, gz));
				return far.done ? null : far;
			}
			if (there > here) {
				return null;
			}
			lowest = Math.min(lowest, there);
		}
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xffffffffL;
	}

	/** Smooth 0 to 1 noise, about 90 blocks wide, that gives roads on flat land a reason to curve. */
	private double meander(double x, double z) {
		return noise(x / 90, z / 90);
	}

	private double noise(double x, double z) {
		int ix = (int) Math.floor(x);
		int iz = (int) Math.floor(z);
		double fx = x - ix;
		double fz = z - iz;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		double top = hash(ix, iz) * (1 - fx) + hash(ix + 1, iz) * fx;
		double bottom = hash(ix, iz + 1) * (1 - fx) + hash(ix + 1, iz + 1) * fx;
		return top * (1 - fz) + bottom * fz;
	}

	private double hash(int x, int z) {
		return RoadBuilder.hash(seed, x, z, 11);
	}

	// ---------------------------------------------------------------- line

	/** Turns the grid route into a curve with a point about every block. */
	private List<double[]> smooth(List<double[]> route) {
		List<double[]> line = resample(route, 6);
		for (int round = 0; round < 8; round++) {
			List<double[]> next = new ArrayList<>(line);
			// The first and last stretch stay put, so the road leaves each village in line with its street.
			for (int i = 2; i < line.size() - 2; i++) {
				double[] p = line.get(i - 1);
				double[] q = line.get(i);
				double[] r = line.get(i + 1);
				next.set(i, new double[] {(p[0] + 2 * q[0] + r[0]) / 4, (p[1] + 2 * q[1] + r[1]) / 4});
			}
			line = next;
		}
		return resample(line, 1);
	}

	private static List<double[]> resample(List<double[]> line, double spacing) {
		List<double[]> out = new ArrayList<>();
		out.add(line.getFirst());
		double left = spacing;
		for (int i = 1; i < line.size(); i++) {
			double[] p = line.get(i - 1);
			double[] q = line.get(i);
			double length = Math.hypot(q[0] - p[0], q[1] - p[1]);
			double at = left;
			while (at <= length) {
				double t = at / length;
				out.add(new double[] {p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t});
				at += spacing;
			}
			left = at - length;
		}
		double[] last = line.getLast();
		double[] end = out.getLast();
		if (Math.hypot(last[0] - end[0], last[1] - end[1]) > 0.3) {
			out.add(last);
		}
		return out;
	}

	/** Natural ground along the line, measured every few blocks. */
	private short[] floors(List<double[]> line) {
		int n = line.size();
		short[] floor = new short[n];
		int every = 4;
		int last = 0;
		for (int i = 0; i < n; i = i == n - 1 ? n : Math.min(i + every, n - 1)) {
			floor[i] = (short) ground((int) Math.floor(line.get(i)[0]), (int) Math.floor(line.get(i)[1]), i == 0 ? network.maxY() : floor[last]);
			for (int j = last + 1; j < i; j++) {
				floor[j] = (short) Math.round(floor[last] + (floor[i] - floor[last]) * (double) (j - last) / (i - last));
			}
			last = i;
		}
		return floor;
	}

	/** Average height of the land just before a rim, going away from the valley. */
	private float rim(short[] floor, int at, int step) {
		float sum = 0;
		int count = 0;
		for (int j = at; j >= 0 && j < floor.length && count < 6; j += step) {
			sum += Math.max(floor[j], sea);
			count++;
		}
		return sum / count;
	}

	private static int nearest(List<double[]> line, double x, double z) {
		int best = 0;
		double bestDistance = Double.MAX_VALUE;
		for (int i = 0; i < line.size(); i++) {
			double d = Math.hypot(line.get(i)[0] - x, line.get(i)[1] - z);
			if (d < bestDistance) {
				bestDistance = d;
				best = i;
			}
		}
		return best;
	}

	private static List<double[]> straightenLeap(List<double[]> line, Leap leap) {
		int from = nearest(line, leap.x1, leap.z1);
		int to = nearest(line, leap.x2, leap.z2);
		if (to - from < 2) {
			return line;
		}
		List<double[]> out = new ArrayList<>(line.subList(0, from + 1));
		out.addAll(line.subList(to, line.size()));
		return resample(out, 1);
	}

	private List<double[]> straightenBridges(List<double[]> line, short[] floor) {
		List<double[]> out = new ArrayList<>();
		int n = line.size();
		int i = 0;
		while (i < n) {
			if (!water(floor[i])) {
				out.add(line.get(i++));
				continue;
			}
			int end = i;
			// Small islands belong to the same bridge.
			for (int j = i; j < n && j - end < 10; j++) {
				if (water(floor[j])) {
					end = j;
				}
			}
			int from = Math.max(1, i - 5);
			int to = Math.min(n - 2, end + 5);
			if (end - i < 5 || to <= from) {
				while (i <= end) {
					out.add(line.get(i++));
				}
				continue;
			}
			double[] p = line.get(i);
			for (int back = i - from; back > 0 && out.size() > 1; back--) {
				p = out.removeLast();
			}
			double[] q = line.get(to);
			int steps = Math.max(1, (int) Math.round(Math.hypot(q[0] - p[0], q[1] - p[1])));
			for (int s = 0; s < steps; s++) {
				double t = (double) s / steps;
				out.add(new double[] {p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t});
			}
			i = to;
		}
		return resample(out, 1);
	}

	// ---------------------------------------------------------------- height

	/** Works out the road surface for one steepness, or null if that needs too high a bank, bridge or tunnel. */
	private @Nullable Road grade(List<double[]> line, short[] floor, boolean[] leaping, float grade, boolean last) {
		int n = line.size();
		float[] wanted = new float[n];
		for (int i = 0; i < n; i++) {
			float sum = 0;
			int count = 0;
			for (int j = Math.max(0, i - 6); j <= Math.min(n - 1, i + 6); j++) {
				sum += Math.max(floor[j], sea);
				count++;
			}
			wanted[i] = sum / count;
		}
		// Straight across a valley, from the height of one rim to the other.
		for (int i = 0; i < n; i++) {
			if (!leaping[i]) {
				continue;
			}
			int end = i;
			while (end + 1 < n && leaping[end + 1]) {
				end++;
			}
			float from = rim(floor, i, -1);
			float to = rim(floor, end, 1);
			for (int j = i; j <= end; j++) {
				wanted[j] = from + (to - from) * (j - i) / Math.max(1, end - i);
			}
			i = end;
		}

		// The lowest the road may be: above the water, and high enough for a boat to pass under longer bridges.
		float[] lowest = new float[n];
		Arrays.fill(lowest, sea);
		boolean[] wet = new boolean[n];
		for (int i = 0; i < n; i++) {
			if (water(floor[i])) {
				int end = i;
				for (int j = i; j < n && j - end < 10; j++) {
					if (water(floor[j])) {
						end = j;
					}
				}
				int span = end - i + 1;
				if (span > MAX_BRIDGE + 20) {
					return null;
				}
				float height = span < 6 ? sea : span < 12 ? sea + 1 : sea + 3;
				for (int j = i; j <= end; j++) {
					lowest[j] = height;
					wet[j] = true;
				}
				i = end;
			}
		}

		float[] up = wanted.clone();
		float[] down = wanted.clone();
		spread(up, grade, 1);
		spread(down, grade, -1);
		spread(lowest, grade, 1);
		float[] height = new float[n];
		for (int i = 0; i < n; i++) {
			height[i] = Math.max((up[i] + down[i]) / 2, lowest[i]);
		}

		short[] y = new short[n];
		int current = Math.round(height[0]);
		for (int i = 0; i < n; i++) {
			// Only move to a new height once the line is clearly there, so gentle slopes do not flicker.
			while (height[i] - current > 0.6f) {
				current++;
			}
			while (current - height[i] > 0.6f) {
				current--;
			}
			y[i] = (short) current;
		}

		byte[] kind = new byte[n];
		int worst = 0;
		for (int i = 0; i < n; i++) {
			int over = y[i] - floor[i];
			if (wet[i] || over > MAX_FILL) {
				kind[i] = Road.BRIDGE;
			} else if (-over > MAX_CUT) {
				kind[i] = Road.TUNNEL;
			}
			if (!wet[i] && !leaping[i]) {
				worst = Math.max(worst, Math.abs(over));
			}
		}
		if (!last && worst > MAX_CUT) {
			return null;
		}
		join(kind, Road.BRIDGE, 8);
		join(kind, Road.TUNNEL, 6);
		// Tunnels shorter than this are just cuttings.
		dropShort(kind, Road.TUNNEL, 6);
		int tunnel = 0;
		for (int i = 0; i < n; i++) {
			tunnel = kind[i] == Road.TUNNEL ? tunnel + 1 : 0;
			if (tunnel > MAX_TUNNEL || y[i] - floor[i] > (leaping[i] ? MAX_LEAP_DROP : MAX_DROP) || floor[i] - y[i] > MAX_DROP || y[i] + 8 > network.maxY()) {
				return null;
			}
		}

		float[] x = new float[n];
		float[] z = new float[n];
		for (int i = 0; i < n; i++) {
			x[i] = (float) line.get(i)[0];
			z[i] = (float) line.get(i)[1];
		}
		Road road = new Road(x, z, y, floor, kind, new byte[n]);
		BridgeDesign.choose(road, network);
		return road;
	}

	/** Limits how fast a line may change: raises it to its highest neighbours (sign 1) or lowers it to the lowest (-1). */
	private static void spread(float[] v, float grade, int sign) {
		for (int i = 1; i < v.length; i++) {
			v[i] = sign * Math.max(sign * v[i], sign * v[i - 1] - grade);
		}
		for (int i = v.length - 2; i >= 0; i--) {
			v[i] = sign * Math.max(sign * v[i], sign * v[i + 1] - grade);
		}
	}

	/** Fills short gaps between two stretches of the same kind. */
	private static void join(byte[] kind, byte type, int gap) {
		int previous = -1;
		for (int i = 0; i < kind.length; i++) {
			if (kind[i] == type) {
				if (previous >= 0 && i - previous > 1 && i - previous <= gap) {
					Arrays.fill(kind, previous, i, type);
				}
				previous = i;
			}
		}
	}

	private static void dropShort(byte[] kind, byte type, int shortest) {
		for (int i = 0; i < kind.length; i++) {
			if (kind[i] == type) {
				int end = i;
				while (end < kind.length && kind[end] == type) {
					end++;
				}
				if (end - i < shortest) {
					Arrays.fill(kind, i, end, Road.GROUND);
				}
				i = end;
			}
		}
	}
}
