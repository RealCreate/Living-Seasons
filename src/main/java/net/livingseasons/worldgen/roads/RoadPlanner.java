package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Supplier;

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
	/** Since layout 9: straighter to the goal, for more tries in the same time. */
	private static final double MORE_HURRY = 1.7;
	/** Blocks that a road runs straight on in front of a bridge. */
	private static final int FORECOURT = 6;
	/** Gives up when the search has looked at this many grid points. */
	private static final int MAX_NODES = 14000;
	/** Widest water a road crosses, in blocks. */
	private static final int MAX_BRIDGE = 130;
	/** Tallest bridge pier and deepest tunnel. */
	private static final int MAX_DROP = 48;
	private static final int MAX_TUNNEL = 120;
	/** Longest and deepest valley that a road crosses in one straight line, and how far the land must fall away for that. */
	private static final int MAX_LEAP = 112;
	private static final int MAX_LEAP_DROP = 140;
	private static final int VALLEY = 13;
	/** Longest mine through a mountain, and how high the mountain must rise above the road to be worth one. */
	private static final int MAX_MINE = 640;
	/** The same for {@link Manner#STUBBORN}, and the longest bridge over the sea. */
	private static final int LONGEST_MINE = 1200;
	private static final int LONGEST_BRIDGE = 900;
	private static final int MOUNTAIN = 18;
	/** Distance to keep from the middle of a giant tree, with room for its roots. */
	private static final int TRUNK = 20;
	/**
	 * Steepness to try, in blocks up per block forward: gentle first. At one in four every height lasts four blocks, which
	 * leaves room for a slab before each step even on a diagonal, so nobody has to jump. Do not go steeper.
	 */
	private static final float[] GRADES = {0.17f, 0.25f};
	/** The steepest that the land may rise between two points of a route, a little less than the steepest road. */
	private static final double STEEP = 0.21;
	/** Blocks of ordinary road between two bridges over a valley or two mines. */
	private static final int BETWEEN_LEAPS = 40;
	/** Banks this high or low are fine. Beyond that the road becomes a bridge or a tunnel. */
	private static final int MAX_FILL = 4;
	private static final int MAX_CUT = 7;
	/** Where no bridge fits, a bank may be this high. */
	private static final int MAX_BANK = 14;
	/** Widest water that is crossed on a bank of stones where no bridge fits, and where a village stands right at the shore. */
	private static final int MAX_CAUSEWAY = 24;
	private static final int SHORE = 8;
	private static final int ATTEMPTS = 10;
	/** For each further {@link Manner}. */
	private static final int MORE_ATTEMPTS = 7;
	/** How often a village with too few roads tries quite different ways. */
	private static final int WANDERS = 5;
	/** A mine that takes the place of a deep cutting starts where it is this deep, and is at least this long. */
	private static final int SHALLOW = 7;
	private static final int SHORTEST_MINE = 28;

	/** How a route deals with steep land. */
	private enum Manner {
		/** Goes round steep land. */
		PLAIN,
		/** Goes no steeper than the road can climb, with few bends. */
		LEVEL,
		/** Goes round steep land even more, with few bends. */
		WINDING,
		/** Crosses arms of the sea on long bridges and goes through wide mountains, for villages that have too few roads. */
		STUBBORN,
		/** The same, but keeps closer to the height that the road has already reached. */
		STEADY
	}

	/** A cart can turn by this much, in radians, over so many blocks. */
	private static final double MAX_TURN = 1.05;
	private static final int TURN = 8;
	/** The first and last blocks of a road, which stay in line with the street or the other road. */
	private static final int FIRM = 6;
	/** Between legs this far apart one cart still gets through, but two do not pass each other. */
	private static final double NARROW_LEGS = 6;
	/** Distance between the legs of a road that winds up a slope. */
	private static final double LEGS = 11;
	/** A road that goes wrong this close to a village tries another street end. */
	private static final int DOORSTEP = 72;
	/** Distance to keep from a spot where an earlier try went wrong. */
	private static final double AVOID = 56;
	/** Blocks of ordinary road before it meets another one. */
	private static final int MEETING = 14;
	/** This much of a road may touch the village it starts in. */
	private static final int LEAVING = 14;
	/** Distance that roads keep from the houses of a village, once they have left it. */
	private static final int HOUSES = 9;
	/** Around a large building the land may be shaped (see worldgen.ground), so the heights known here are off. */
	private static final int SLOPES = 32;
	/** A road with more faults than this is not built. */
	private static final double UNFIT = 60;
	/** Where the best road so far has more faults than this, other manners do not help either. */
	private static final double HOPELESS = 200;
	/** A road cuts this deep into the land where it runs through no mine. */
	private static final int MAX_CUTTING = 12;
	/** Limits for the depth of a cutting and the height of a bank where there is no gentler way. */
	private static final int MAX_GORGE = 24;
	private static final int MAX_DAM = 20;
	/** What a block along an existing road costs, against 1 or more for a new one, and what it costs to join one. */
	private static final double SHARED = 0.7;
	private static final double JOINING = 25;
	private static final int[][] MOVES = {
		{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
		{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

	private final RoadNetwork network;
	private final Village a;
	private final Village b;
	private final int sea;
	private final long seed;
	private final List<Leap> leaps = new ArrayList<>();
	private final List<double[]> causeways = new ArrayList<>();
	/** Places where earlier attempts found no way through. */
	private final List<double[]> avoid = new ArrayList<>();
	/** Street ends where earlier attempts went wrong. */
	private final List<Village.Exit> shut = new ArrayList<>();
	private double @Nullable [] trouble;
	private final Long2IntOpenHashMap heights = new Long2IntOpenHashMap();
	private final Map<Long, Integer> exact = new HashMap<>();
	private final Map<Long, Boolean> trunks = new HashMap<>();
	private final Map<Long, Double> rough = new HashMap<>();

	/** Roads that were planned before this one, which it may join. */
	private final List<RoadNetwork.Way> ways;
	/** Buildings that earlier attempts ran into. */
	private final Set<RoadNetwork.Site> sites = new LinkedHashSet<>();
	private final Set<Village> villages = new LinkedHashSet<>();
	/** Where the road starts from another one and where it ends on one, or null at a village. */
	private @Nullable Joint leaves;
	private @Nullable Joint joins;
	/** Where an earlier attempt wanted to join another road and could not. */
	private final List<double[]> missed = new ArrayList<>();
	/** How often the route is rounded off. A road that winds up a mountain needs its bends. */
	private Manner manner = Manner.PLAIN;
	private boolean reachable;
	/** Each number leads the route through other parts of the land. */
	private int wander;
	/** The street ends that the last route starts and ends at. */
	private Village.Exit[] used;
	/** The faults of the best road that the last tries found. */
	private double least;
	/** The part of a road's faults that only looks rough, such as deep cuttings. */
	private double mild;
	/** The best road for carts so far, however rough it looks, for a village that would have none. And the faults that count for it. */
	private @Nullable Road spare;
	private double strict = UNFIT;
	/** Where the last road that was tried lies so deep in a slope that it should rather be a mine. */
	private final List<Gap> cuts = new ArrayList<>();
	private int rounds = 8;

	RoadPlanner(RoadNetwork network, Village a, Village b) {
		this(network, a, b, List.of());
	}

	/** @param ways the roads around that are there already */
	RoadPlanner(RoadNetwork network, Village a, Village b, List<RoadNetwork.Way> ways) {
		this.ways = ways;
		this.network = network;
		this.a = a;
		this.b = b;
		this.sea = network.seaLevel();
		this.seed = network.seed();
		heights.defaultReturnValue(Integer.MIN_VALUE);
	}

	/** Places to stay away from if there is another way. */
	RoadPlanner avoiding(List<double[]> places) {
		avoid.addAll(places);
		return this;
	}

	/** The finished road, or null when the land allows none. */
	@Nullable Road plan() {
		a.layOut();
		b.layOut();
		return network.sharesRoads() ? best() : first();
	}

	/** Tries everything that suits the layout of the world. */
	private @Nullable Road best() {
		if (!network.climbs()) {
			return attempts();
		}
		Road road = gently();
		return road != null ? road : spare;
	}

	/** A road for a village that has too few, whatever it takes. */
	@Nullable Road planAnyhow() {
		a.layOut();
		b.layOut();
		Try first = anotherWay(0);
		if (first.done) {
			return first.road;
		}
		// The other ways do not depend on each other, so they are searched side by side. The first in line that works is taken,
		// however fast the others are, so a world always gets the same roads.
		List<Supplier<Try>> others = new ArrayList<>();
		for (int number = 1; number < 2 * WANDERS; number++) {
			RoadPlanner other = new RoadPlanner(network, a, b, ways);
			other.heights.putAll(heights);
			other.exact.putAll(exact);
			other.trunks.putAll(trunks);
			other.rough.putAll(rough);
			int way = number;
			others.add(() -> other.anotherWay(way));
		}
		return network.firstDone(others);
	}

	private Try anotherWay(int number) {
		wander = number / 2;
		begin(number % 2 == 0 ? Manner.STUBBORN : Manner.STEADY);
		Road road = attempts();
		road = road != null ? road : spare;
		return new Try(road, road != null || !reachable);
	}

	/** What came of one way to search. It is done when there is a road, or when no way will find one. */
	record Try(@Nullable Road road, boolean done) {}

	private boolean stubborn() {
		return manner == Manner.STUBBORN || manner == Manner.STEADY;
	}

	private void begin(Manner way) {
		manner = way;
		avoid.clear();
		shut.clear();
		sites.clear();
		villages.clear();
	}

	/** The road that goes round what is in the way, or null. */
	private @Nullable Road gently() {
		double nearest = Double.MAX_VALUE;
		// In steep land each manner finds ways that the others miss.
		for (Manner way : new Manner[] {Manner.PLAIN, Manner.LEVEL, Manner.WINDING}) {
			begin(way);
			Road road = attempts();
			if (road != null || !reachable) {
				return road;
			}
			nearest = Math.min(nearest, least);
			boolean untold = way == Manner.PLAIN && nearest == Double.MAX_VALUE;
			if (nearest > HOPELESS && !untold || spare != null && way == Manner.LEVEL) {
				// No try came close, such as between high peaks. The search is slow, and new land waits for it.
				return null;
			}
		}
		return null;
	}

	/** Tries different ways until one has nothing wrong with it, or takes the one with the least. */
	private @Nullable Road attempts() {
		villages.add(a);
		villages.add(b);
		Road best = null;
		least = Double.MAX_VALUE;
		int stuck = 0;
		reachable = true;
		for (int attempt = 0; attempt < (manner == Manner.PLAIN ? ATTEMPTS : MORE_ATTEMPTS); attempt++) {
			Village.Exit from = a.exitTowards(b.x, b.z, this::hardship);
			Village.Exit to = b.exitTowards(a.x, a.z, this::hardship);
			leaps.clear();
			causeways.clear();
			trouble = null;
			used = new Village.Exit[] {from, to};
			rounds = attempt < 2 ? 8 : attempt < 5 ? 4 : 2;
			Road road = plan(from, to);
			List<double[]> wrong = new ArrayList<>();
			if (road != null) {
				road.beyondStart = leaves == null ? 0 : leaves.left(a);
				road.beyondEnd = joins == null ? 0 : joins.left(b);
				double score = faults(road, wrong);
				if (network.persists() && score - mild < strict) {
					strict = score - mild;
					spare = road;
				}
				if (score < least) {
					least = score;
					best = road;
				}
				if (score == 0 || attempt >= 4 && least < 3) {
					return best;
				}
			} else if (trouble != null) {
				wrong.add(trouble);
			}
			if (wrong.isEmpty()) {
				// Not even a route, such as over a wide sea. Another manner will not find one either.
				reachable = attempt > 0;
				break;
			}
			if (network.climbs() && road == null && avoid.stream().anyMatch(spot -> Math.hypot(spot[0] - trouble[0], spot[1] - trouble[1]) < 4) && ++stuck == (manner == Manner.STEADY ? 6 : 2)) {
				// The same dead end again and again.
				break;
			}
			// Try another way that stays clear of the spots where this one went wrong.
			for (double[] spot : wrong) {
				// The same dead end again: go round it in a wider circle.
				long before = manner == Manner.STEADY ? avoid.stream().filter(p -> Math.hypot(p[0] - spot[0], p[1] - spot[1]) < 40).count() : 0;
				avoid.add(before == 0 ? spot : new double[] {spot[0], spot[1], AVOID + 48 * before});
				for (Village.Exit exit : new Village.Exit[] {leaves == null ? used[0] : null, joins == null ? used[1] : null}) {
					if (exit != null && !shut.contains(exit) && Math.hypot(spot[0] - exit.x(), spot[1] - exit.z()) < DOORSTEP) {
						shut.add(exit);
					}
				}
			}
		}
		return least > UNFIT ? null : best;
	}

	/** Adds up what is wrong with a road, and collects where. */
	private double faults(Road road, List<double[]> where) {
		double score = 0;
		mild = 0;
		int tangle = tangle(road);
		if (tangle >= 0) {
			// Where a road is built into itself, a cart is stuck. Then rather no road.
			boolean narrow = network.climbs() && tangle(road, NARROW_LEGS) < 0;
			score += narrow ? UNFIT / 4 : road.wide() ? UNFIT + 1 : UNFIT / 2;
			where.add(new double[] {road.x[tangle], road.z[tangle]});
		}
		List<Road> others = ways.stream().map(RoadNetwork.Way::road).toList();
		List<double[]> clashes = road.clashes(others);
		score += clashes.size() * 4;
		where.addAll(clashes);
		if (network.persists()) {
			for (Joint joint : new Joint[] {leaves, joins}) {
				if (joint != null && cramped(road, joint == leaves ? 0 : road.length - 1)) {
					score += UNFIT + 1;
					where.add(new double[] {joint.x(), joint.z()});
					missed.add(new double[] {joint.x(), joint.z()});
				}
			}
		}
		int last = -100;
		for (int i = 0; i < road.length; i += 3) {
			if (road.mine(i)) {
				continue;
			}
			int home = road.fromVillage(i);
			boolean bridge = road.kind[i] == Road.BRIDGE;
			double fault = 0;
			double serious = 0;
			for (Village village : villagesNear(road.x[i], road.z[i])) {
				boolean own = village == a || village == b;
				// The street a road leaves by has houses on both sides.
				if (!(own && home < LEAVING) && village.covers(road.x[i], road.z[i], network.half() + (bridge ? 3 : 1))) {
					// Even a lamp post stops a cart.
					fault = Math.max(fault, network.persists() && village.stands(road.x[i], road.z[i], network.half() + 1) ? 25 : bridge ? 12 : 8);
					serious = fault;
				} else if (!(own && home < HOUSES + 12) && village.covers(road.x[i], road.z[i], HOUSES)) {
					fault = Math.max(fault, bridge ? 4 : 1.5);
				}
				if (fault > 0) {
					villages.add(village);
				}
			}
			for (RoadNetwork.Site site : network.sitesNear(road.x[i], road.z[i])) {
				if (site.covers(road.x[i], road.z[i], network.half() + 2)) {
					sites.add(site);
					fault = Math.max(fault, 8);
					serious = Math.max(serious, 8);
				} else if (site.wide() && home > HOUSES && site.covers(road.x[i], road.z[i], SLOPES)) {
					sites.add(site);
					fault = Math.max(fault, 0.2);
				}
			}
			if (network.climbs() && road.kind[i] == Road.GROUND) {
				// Deep cuttings and high banks only where nothing gentler works.
				fault = Math.max(fault, Math.max(road.floor[i] - road.y[i] - MAX_CUTTING, road.y[i] - road.floor[i] - MAX_BANK) * 0.2);
			}
			if (network.persists() && road.kind[i] == Road.GROUND && onBank(road, i)) {
				serious = Math.max(serious, UNFIT / 2);
				fault = Math.max(fault, UNFIT / 2);
			}
			if (road.floor[i] >= sea && network.giantTreeNear(road.x[i], road.z[i], 10)) {
				serious = Math.max(serious, network.climbs() ? UNFIT / 2 : 6);
				fault = Math.max(fault, network.climbs() ? UNFIT / 2 : 6);
			}
			if (road.kind[i] == Road.GROUND && home > LEAVING && hole(road, i)) {
				fault = Math.max(fault, 1.5);
			}
			if (road.wide() && home > FIRM + TURN && road.kind[i] == Road.GROUND && turn(road, i) > MAX_TURN * 1.4) {
				serious = Math.max(serious, 4);
				fault = Math.max(fault, 4);
			}
			if (network.climbs() && road.kind[i] == Road.BRIDGE && (i + 3 >= road.length || i < 3 || road.kind[i + 3] != Road.BRIDGE || road.kind[i - 3] != Road.BRIDGE)
					&& corner(road, i)) {
				// The parapet of a bridge leaves no room to turn.
				serious = Math.max(serious, UNFIT / 4);
				fault = Math.max(fault, UNFIT / 4);
			}
			if (network.persists() && kinked(road, i)) {
				serious = UNFIT + 1;
				fault = UNFIT + 1;
			}
			if (fault > 0) {
				score += fault;
				mild += (fault - serious) * 0.9;
				if (i - last >= 24) {
					where.add(new double[] {road.x[i], road.z[i]});
					last = i;
				}
			}
		}
		return score;
	}

	/** Whether a road has a bridge or a mine right where it meets another one. */
	private static boolean cramped(Road road, int end) {
		for (int k = 0; k < Math.min(MEETING, road.length); k++) {
			if (road.kind[Math.abs(end - k)] != Road.GROUND) {
				return true;
			}
		}
		return false;
	}

	/** Whether another road runs so close by, and so much higher or lower, that the bank between them would cut into one of the two. */
	private boolean onBank(Road road, int i) {
		for (RoadNetwork.Way way : ways) {
			Road other = way.road();
			IntArrayList points = other.pointsNear((int) Math.floor(road.x[i]) >> 4, (int) Math.floor(road.z[i]) >> 4);
			for (int k = 0; points != null && k < points.size(); k++) {
				int j = points.getInt(k);
				int off = Math.abs(other.y[j] - road.y[i]);
				if (off >= 3 && other.kind[j] == Road.GROUND && Math.hypot(other.x[j] - road.x[i], other.z[j] - road.z[i]) < 1.5 * off + 0.5) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether the road goes round a corner right at the end of a bridge that is close to one of its points. */
	private static boolean corner(Road road, int i) {
		for (int k = Math.max(5, i - 4); k <= Math.min(road.length - 6, i + 4); k++) {
			double x1 = road.x[k] - road.x[k - 5];
			double z1 = road.z[k] - road.z[k - 5];
			double x2 = road.x[k + 5] - road.x[k];
			double z2 = road.z[k + 5] - road.z[k];
			if (x1 * x2 + z1 * z2 < Math.cos(MAX_TURN) * Math.hypot(x1, z1) * Math.hypot(x2, z2)) {
				return true;
			}
		}
		return false;
	}

	/** Whether the road turns off so sharply at the end of a bridge that a cart is caught on the parapet. */
	private static boolean kinked(Road road, int i) {
		for (int end = Math.max(4, i - 1); end <= Math.min(road.length - 5, i + 1); end++) {
			for (int way = -1; way <= 1; way += 2) {
				if (road.kind[end] == Road.BRIDGE && road.kind[end + way] != Road.BRIDGE) {
					double onX = road.x[end] - road.x[end - way];
					double onZ = road.z[end] - road.z[end - way];
					double far = (road.x[end + way * 3] - road.x[end]) * onX + (road.z[end + way * 3] - road.z[end]) * onZ;
					if (far < 2 * Math.hypot(onX, onZ)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** By how much, in radians, the road turns around one of its points. */
	private static double turn(Road road, int i) {
		double[] before = direction(road, i - TURN / 2, 1);
		double[] after = direction(road, i + TURN / 2, 1);
		return Math.acos(Math.clamp(before[0] * after[0] + before[1] * after[1], -1, 1));
	}

	/** Whether the land drops away right beside the road, as at the mouth of a big cave or the edge of a cliff. */
	private boolean hole(Road road, int i) {
		int before = Math.max(0, i - 2);
		int after = Math.min(road.length - 1, i + 2);
		double dx = road.x[after] - road.x[before];
		double dz = road.z[after] - road.z[before];
		double size = Math.max(0.1, Math.hypot(dx, dz));
		for (int side = -5; side <= 5; side += 10) {
			if (ground((int) Math.floor(road.x[i] - dz / size * side), (int) Math.floor(road.z[i] + dx / size * side), road.y[i]) < road.y[i] - 14) {
				return true;
			}
		}
		return false;
	}

	/** The villages near a place, with their houses known. */
	private List<Village> villagesNear(double x, double z) {
		return around.computeIfAbsent((long) Math.floorDiv((int) x, 64) << 32 | Math.floorDiv((int) z, 64) & 0xffffffffL, key -> {
			List<Village> near = network.villagesWithin(x, z, 230);
			near.forEach(Village::layOut);
			return near;
		});
	}

	private final Map<Long, List<Village>> around = new HashMap<>();

	/** The first way without big faults, as the first two layouts plan their roads. */
	private @Nullable Road first() {
		Road spare = null;
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			Village.Exit from = a.exitTowards(b.x, b.z, this::hardship);
			Village.Exit to = b.exitTowards(a.x, a.z, this::hardship);
			leaps.clear();
			causeways.clear();
			trouble = null;
			Road road = plan(from, to);
			if (road != null) {
				int tangle = tangle(road);
				if (tangle < 0) {
					tangle = trunk(road);
					if (tangle < 0) {
						return road;
					}
					// Good enough if there is no other way: few of these spots grow a tree, and the road keeps clear of most trunks.
					spare = road;
				}
				trouble = new double[] {road.x[tangle], road.z[tangle]};
			}
			if (trouble == null) {
				return spare;
			}
			// Try another way that stays clear of the spot where this one went wrong.
			avoid.add(trouble);
			for (Village.Exit exit : new Village.Exit[] {from, to}) {
				if (Math.hypot(trouble[0] - exit.x(), trouble[1] - exit.z()) < DOORSTEP) {
					shut.add(exit);
				}
			}
		}
		return spare;
	}

	/** Where a road runs through a spot for a giant tree or past a village's own houses, or -1. No road is laid inside a house. */
	private int trunk(Road road) {
		for (int i = LEAVING; i < road.length - LEAVING; i += 2) {
			if (a.covers(road.x[i], road.z[i], 2) || b.covers(road.x[i], road.z[i], 2)) {
				return i;
			}
		}
		for (int i = 0; i < road.length; i += 4) {
			if (road.floor[i] >= sea && !road.mine(i) && network.giantTreeNear(road.x[i], road.z[i], 10)) {
				return i;
			}
		}
		return -1;
	}

	/** Water and cliffs right in front of a street end, where the road has no room yet to go round them. */
	private double hardship(Village.Exit exit) {
		double score = 0;
		for (Village.Exit other : shut) {
			// Its neighbours face the same trouble.
			double near = Math.hypot(other.x() - exit.x(), other.z() - exit.z());
			score += other.equals(exit) ? 1000 : other.dx() == exit.dx() && other.dz() == exit.dz() ? Math.max(0, 120 - near * 3) : 0;
		}
		int start = ground((int) Math.floor(exit.x()), (int) Math.floor(exit.z()), network.maxY());
		for (int step = 4; step <= 28; step += 4) {
			int here = ground((int) Math.floor(exit.x() + exit.dx() * step), (int) Math.floor(exit.z() + exit.dz() * step), start);
			score += water(here) ? 40 : Math.max(0, Math.abs(here - Math.max(start, sea)) - 3 - step * 0.3) * 8;
		}
		return score;
	}

	/** Where a road doubles back so close to itself that one part would be built into the other, or -1. */
	private static int tangle(Road road) {
		return tangle(road, road.wide() ? 2 * road.half + 1.5 : 4.5);
	}

	private static int tangle(Road road, double legs) {
		for (int i = 0; i < road.length; i++) {
			// Distance along the road is at least the distance across, so whole stretches can be passed over.
			for (int j = i + 14; j < road.length; j++) {
				double apart = Math.hypot(road.x[i] - road.x[j], road.z[i] - road.z[j]);
				boolean mine = road.wide() && road.mine(i) != road.mine(j) && Math.abs(road.y[i] - road.y[j]) < 9;
				boolean bridge = mine || road.kind[i] == Road.BRIDGE || road.kind[j] == Road.BRIDGE;
				if (apart < (bridge ? 2 * road.half + 3 : legs) && (bridge || Math.abs(road.y[i] - road.y[j]) > 1)
						&& (!bridge || road.bridgeStart[i] != road.bridgeStart[j] || road.kind[i] != road.kind[j])) {
					return road.kind[j] == Road.BRIDGE ? j : i;
				}
				j += Math.max(0, (int) (apart / 1.5) - 7);
			}
		}
		return -1;
	}

	private @Nullable Road plan(Village.Exit from, Village.Exit to) {
		List<double[]> route = route(from, to);
		if (route == null) {
			return null;
		}
		List<double[]> line = smooth(route);
		if (network.sharesRoads()) {
			line = joined(line);
			if (line == null) {
				return null;
			}
		}
		Course start = new Course(line, new ArrayList<>());
		for (Leap leap : leaps) {
			int near = nearest(start.line, leap.x1, leap.z1);
			int far = nearest(start.line, leap.x2, leap.z2);
			Course leapt = near < far ? cross(start, new Gap(near, far, leap.mine), leap, 0) : null;
			if (leapt == null) {
				trouble = new double[] {(leap.x1 + leap.x2) / 2, (leap.z1 + leap.z2) / 2};
				return null;
			}
			start = leapt;
		}
		start = eased(crossWater(start));
		if (start == null) {
			return null;
		}
		for (float grade : GRADES) {
			boolean last = grade == GRADES[GRADES.length - 1];
			Course course = start;
			// Dips that the road cannot follow become bridges as well. That moves the road a little, so look again.
			for (int pass = 0; pass < 6; pass++) {
				List<Gap> dips = new ArrayList<>();
				short[] floor = floors(course.line);
				Road road = grade(course, floor, grade, last, dips);
				if (road != null) {
					return road;
				}
				if (!cuts.isEmpty()) {
					Course dug = dig(course);
					if (dug != null) {
						course = dug;
						continue;
					}
				}
				if (dips.isEmpty()) {
					break;
				}
				Course next = course;
				boolean moved = false;
				int[] deck = new int[dips.size()];
				for (int k = 0; k < deck.length; k++) {
					deck[k] = Math.min(heightAt(course, floor, dips.get(k).from), heightAt(course, floor, dips.get(k).to));
				}
				for (int k = dips.size() - 1; k >= 0; k--) {
					Course bridged = cross(next, dips.get(k), null, deck[k]);
					if (bridged != null) {
						next = bridged;
						moved = true;
					}
				}
				next = moved ? eased(crossWater(next)) : null;
				if (next == null || pass == 5) {
					// No good place for a bridge. Rather build up the bank.
					road = grade(course, floor, grade, last, null);
					if (road != null) {
						return road;
					}
					break;
				}
				course = next;
			}
		}
		return null;
	}

	/** Takes the road through a mine where it would lie too deep in a slope, or null when that does not work out. */
	private @Nullable Course dig(Course course) {
		Course next = course;
		for (int k = cuts.size() - 1; k >= 0; k--) {
			Gap cut = cuts.get(k);
			double[] from = course.line.get(cut.from);
			double[] to = course.line.get(cut.to);
			double dx = to[0] - from[0];
			double dz = to[1] - from[1];
			boolean alongX = Math.abs(dx) > Math.abs(dz);
			double length = Math.max(Math.abs(dx), Math.abs(dz));
			double aside = Math.min(Math.abs(dx), Math.abs(dz));
			if (length < SHORTEST_MINE || length > maxMine() || aside > length * 0.6) {
				return null;
			}
			double x = (from[0] + to[0]) / 2;
			double z = (from[1] + to[1]) / 2;
			// The bends at both ends take up what the road moves to the side.
			double trim = Math.min(aside / 2, (length - SHORTEST_MINE) / 2);
			double sx = Math.signum(dx) * trim;
			double sz = Math.signum(dz) * trim;
			next = next == null ? null : cross(next, cut, alongX ? new Leap(from[0] + sx, z, to[0] - sx, z, true) : new Leap(x, from[1] + sz, x, to[1] - sz, true), 0);
		}
		return next == null ? null : eased(crossWater(next));
	}

	/** About where the road will run at a point next to a dip: the height of the land on that side. */
	private int heightAt(Course course, short[] floor, int at) {
		int highest = sea;
		for (int i = Math.max(0, at - 12); i <= Math.min(floor.length - 1, at + 12); i++) {
			if (!course.touches(i, i)) {
				highest = Math.max(highest, floor[i]);
			}
		}
		return highest;
	}

	/** A line of points about a block apart, and the straight pieces of it that are bridges, in order. */
	private record Course(List<double[]> line, List<Gap> bridges) {
		/** Whether a point is on one of the bridges. */
		boolean contains(double[] point) {
			return bridges.stream().anyMatch(g -> distance(line.get(g.from), point) + distance(line.get(g.to), point) < g.to - g.from + 0.5);
		}

		private static double distance(double[] p, double[] q) {
			return Math.hypot(p[0] - q[0], p[1] - q[1]);
		}

		boolean touches(int from, int to) {
			// A plain loop: this is asked for every point of every road, over and over.
			for (Gap gap : bridges) {
				if (gap.from <= to && gap.to >= from) {
					return true;
				}
			}
			return false;
		}
	}

	/** First and last point of a stretch of the line that is a bridge, or a mine. */
	private record Gap(int from, int to, boolean mine) {
		Gap(int from, int to) {
			this(from, to, false);
		}
	}

	/** Bridges every stretch of water that has none yet, or null when that does not work out. */
	private @Nullable Course crossWater(Course course) {
		for (int pass = 0; pass < 20; pass++) {
			short[] floor = floors(course.line);
			Gap wet = null;
			for (int i = 0; i < floor.length && wet == null; i++) {
				if (i >= SHORE && i < floor.length - SHORE && water(floor[i]) && !course.touches(i, i)) {
					int end = i;
					// Small islands belong to the same bridge.
					for (int j = i; j < floor.length - SHORE && j - end < 10 && !course.touches(j, j); j++) {
						if (water(floor[j])) {
							end = j;
						}
					}
					if (end - i < 2 || onCauseway(course, new Gap(i, end)) || dry(course, i, end)) {
						i = end;
					} else {
						wet = new Gap(i, end);
					}
				}
			}
			if (wet == null) {
				return course;
			}
			trouble = line(course, wet);
			Course bridged = cross(course, wet, null, 0);
			if (bridged == null) {
				if (wet.to - wet.from > MAX_CAUSEWAY) {
					return null;
				}
				causeways.add(trouble);
			} else {
				course = bridged;
			}
		}
		return null;
	}

	/** Whether a short stretch that looks like water at first is none. The quick heights are off by a few blocks at times. */
	private boolean dry(Course course, int from, int to) {
		if (!network.sharesRoads() || to - from > 14) {
			return false;
		}
		for (int i = from; i <= to; i += 2) {
			if (water(exactLand((int) Math.floor(course.line.get(i)[0]), (int) Math.floor(course.line.get(i)[1])))) {
				return false;
			}
		}
		return true;
	}

	private static double[] line(Course course, Gap gap) {
		return course.line.get((gap.from + gap.to) / 2);
	}

	/** Whether narrow water is crossed on a bank of stones because no bridge fits there. */
	private boolean onCauseway(Course course, Gap gap) {
		double[] at = line(course, gap);
		return gap.to - gap.from <= MAX_CAUSEWAY && causeways.stream().anyMatch(c -> Math.hypot(c[0] - at[0], c[1] - at[1]) < 10);
	}

	/**
	 * Puts a bridge over a gap. It runs exactly along x or z, so it can be built from straight blocks, and starts and ends
	 * where the land is firm. The road before and after bends to meet it.
	 */
	private @Nullable Course cross(Course course, Gap gap, @Nullable Leap leap, int deck) {
		List<double[]> line = course.line;
		int n = line.size();
		// How much of the road may move to make room.
		int first = 6;
		int last = n - 7;
		for (Gap other : course.bridges) {
			if (other.to < gap.from) {
				first = Math.max(first, other.to + 3);
			}
			if (other.from > gap.to) {
				last = Math.min(last, other.from - 3);
			}
		}
		int low = gap.from;
		int high = gap.to;
		if (course.bridges.stream().anyMatch(other -> other.mine && other.from <= high && other.to >= low)) {
			return null;
		}
		// Two bridges never touch. Make one of them instead.
		for (Gap other : leap != null ? List.<Gap>of() : course.bridges) {
			if (!other.mine && other.to + 12 > gap.from && other.from - 12 < gap.to && (first > gap.from - 9 || last < gap.to + 9)) {
				List<Gap> rest = new ArrayList<>(course.bridges);
				rest.remove(other);
				Course merged = cross(new Course(line, rest), new Gap(Math.min(gap.from, other.from), Math.max(gap.to, other.to)), null, deck);
				// If that only gives the same bridge again, the rest has to do without one.
				return merged == null || merged.contains(line.get(other.from)) && merged.contains(line.get(other.to)) ? null : merged;
			}
		}
		// Next to a village the first few blocks stay as they are.
		gap = new Gap(first == 6 ? Math.max(first, gap.from) : gap.from, last == n - 7 ? Math.min(last, gap.to) : gap.to, gap.mine);
		if (first > gap.from || last < gap.to || gap.to - gap.from < 2) {
			return null;
		}
		double[] a = line.get(Math.max(first, gap.from - 8));
		double[] b = line.get(Math.min(last, gap.to + 8));
		int[] site = leap != null ? null : site(line.get(gap.from), line.get(gap.to), a, b, deck);
		if (leap != null) {
			site = trimmed((int) Math.floor(leap.x1), (int) Math.floor(leap.z1), (int) Math.floor(leap.x2), (int) Math.floor(leap.z2), leap.mine);
		}
		if (site == null) {
			return null;
		}
		int dx = Integer.signum(site[2] - site[0]);
		int dz = Integer.signum(site[3] - site[1]);
		double[] p = {site[0] + 0.5, site[1] + 0.5};
		double[] q = {site[2] + 0.5, site[3] + 0.5};
		int from = joint(line, p, dx, dz, first, gap.from, -1);
		int to = joint(line, q, dx, dz, last, gap.to, 1);
		// Straight on for a few blocks in front of a bridge: its beams and towers reach out there.
		int before = 0;
		int behind = 0;
		if (network.climbs() && !gap.mine) {
			double[] sooner = {p[0] - dx * FORECOURT, p[1] - dz * FORECOURT};
			int joint = joint(line, sooner, dx, dz, first, gap.from, -1);
			if ((sooner[0] - line.get(joint)[0]) * dx + (sooner[1] - line.get(joint)[1]) * dz >= 4) {
				from = joint;
				before = FORECOURT;
			}
			double[] later = {q[0] + dx * FORECOURT, q[1] + dz * FORECOURT};
			joint = joint(line, later, dx, dz, last, gap.to, 1);
			if ((line.get(joint)[0] - later[0]) * dx + (line.get(joint)[1] - later[1]) * dz >= 4) {
				to = joint;
				behind = FORECOURT;
			}
		}

		List<double[]> out = new ArrayList<>(line.subList(0, from + 1));
		bend(out, direction(line, from), new double[] {p[0] - dx * before, p[1] - dz * before}, new double[] {dx, dz});
		for (int k = before; k > 0; k--) {
			out.add(new double[] {p[0] - dx * k, p[1] - dz * k});
		}
		int start = out.size();
		int length = Math.abs(site[2] - site[0]) + Math.abs(site[3] - site[1]) + 1;
		for (int k = 0; k < length; k++) {
			out.add(new double[] {p[0] + dx * k, p[1] + dz * k});
		}
		int end = out.size() - 1;
		for (int k = 1; k <= behind; k++) {
			out.add(new double[] {q[0] + dx * k, q[1] + dz * k});
		}
		bend(out, new double[] {dx, dz}, line.get(to), direction(line, to));
		int shift = out.size() - to;
		out.addAll(line.subList(to, n));

		List<Gap> bridges = new ArrayList<>();
		for (Gap other : course.bridges) {
			if (other.to < gap.from) {
				bridges.add(other);
			}
		}
		bridges.add(new Gap(start, end, gap.mine));
		for (Gap other : course.bridges) {
			if (other.from > gap.to) {
				bridges.add(new Gap(other.from + shift, other.to + shift, other.mine));
			}
		}
		return new Course(out, bridges);
	}

	/** Rounds off the bends that are too tight for a cart with its animals. Bridges and mines stay where they are. */
	private @Nullable Course eased(@Nullable Course course) {
		if (course == null || network.half() < Road.WIDE) {
			return course;
		}
		List<double[]> line = new ArrayList<>(course.line);
		boolean[] forecourt = network.climbs() ? forecourts(course) : new boolean[line.size()];
		boolean changed = network.climbs() && spread(line, course, forecourt);
		for (int round = 0; round < 60; round++) {
			boolean[] tight = new boolean[line.size()];
			boolean any = false;
			for (int i = FIRM + TURN; i < line.size() - FIRM - TURN; i++) {
				double[] before = direction(line, i - TURN / 2);
				double[] after = direction(line, i + TURN / 2);
				if (!course.touches(i, i) && before[0] * after[0] + before[1] * after[1] < Math.cos(MAX_TURN)) {
					Arrays.fill(tight, i - TURN, i + TURN + 1, true);
					any = true;
				}
			}
			if (!any) {
				break;
			}
			List<double[]> next = new ArrayList<>(line);
			for (int i = FIRM; i < line.size() - FIRM; i++) {
				// The blocks right in front of a bridge keep its direction.
				if (tight[i] && !forecourt[i] && !course.touches(i - 1, i + 1)) {
					double[] p = line.get(i - 3);
					double[] q = line.get(i);
					double[] r = line.get(i + 3);
					next.set(i, new double[] {(p[0] + 2 * q[0] + r[0]) / 4, (p[1] + 2 * q[1] + r[1]) / 4});
				}
			}
			line = next;
			changed = true;
		}
		if (!changed) {
			return course;
		}
		// The rounds above look three points ahead, which leaves small zigzags behind.
		for (int round = 0; network.climbs() && round < 6; round++) {
			List<double[]> next = new ArrayList<>(line);
			for (int i = FIRM; i < line.size() - FIRM; i++) {
				if (!forecourt[i] && !course.touches(i - 1, i + 1)) {
					double[] p = line.get(i - 1);
					double[] q = line.get(i);
					double[] r = line.get(i + 1);
					next.set(i, new double[] {(p[0] + 2 * q[0] + r[0]) / 4, (p[1] + 2 * q[1] + r[1]) / 4});
				}
			}
			line = next;
		}
		// The points moved together. Spread them out again.
		List<double[]> out = new ArrayList<>();
		List<Gap> bridges = new ArrayList<>();
		int from = 0;
		for (Gap gap : course.bridges) {
			out.addAll(resample(line.subList(from, gap.from), 1));
			int start = out.size();
			out.addAll(line.subList(gap.from, gap.to + 1));
			bridges.add(new Gap(start, out.size() - 1, gap.mine));
			from = gap.to + 1;
		}
		out.addAll(resample(line.subList(from, line.size()), 1));
		return new Course(out, bridges);
	}

	/** The points in front of bridges where the road runs straight on, and has to. */
	private static boolean[] forecourts(Course course) {
		List<double[]> line = course.line;
		boolean[] found = new boolean[line.size()];
		for (Gap gap : course.bridges) {
			if (gap.mine) {
				continue;
			}
			int axis = Math.abs(line.get(gap.to)[0] - line.get(gap.from)[0]) > 0.5 ? 1 : 0;
			double middle = line.get(gap.from)[axis];
			for (int k = 1; k <= FORECOURT && gap.from - k >= 0 && Math.abs(line.get(gap.from - k)[axis] - middle) < 0.01; k++) {
				found[gap.from - k] = true;
			}
			for (int k = 1; k <= FORECOURT && gap.to + k < found.length && Math.abs(line.get(gap.to + k)[axis] - middle) < 0.01; k++) {
				found[gap.to + k] = true;
			}
		}
		return found;
	}

	/** Pushes the legs of a winding road apart where they come so close that one would be built into the other. */
	private static boolean spread(List<double[]> line, Course course, boolean[] forecourt) {
		boolean changed = false;
		for (int round = 0; round < 40; round++) {
			double[][] push = new double[line.size()][];
			boolean any = false;
			double[] x = new double[line.size()];
			double[] z = new double[line.size()];
			for (int i = 0; i < x.length; i++) {
				x[i] = line.get(i)[0];
				z[i] = line.get(i)[1];
			}
			for (int i = 0; i < line.size(); i++) {
				double nearest = Double.MAX_VALUE;
				for (int j = i + 18; j < line.size(); j++) {
					double dx = x[i] - x[j];
					double dz = z[i] - z[j];
					double apart = Math.sqrt(dx * dx + dz * dz);
					if (apart < LEGS && apart > 0.5) {
						double by = Math.min(0.5, (LEGS - apart) * 0.25) / apart;
						push[i] = pushed(push[i], dx * by, dz * by);
						push[j] = pushed(push[j], -dx * by, -dz * by);
						any = true;
					}
					nearest = Math.min(nearest, apart);
					// Distance along the road is at least the distance across, so whole stretches can be passed over.
					j += Math.max(0, (int) (apart / 1.5) - (int) LEGS);
				}
				i += Math.max(0, (int) (Math.min(nearest, 200) / 3) - (int) LEGS);
			}
			if (!any) {
				break;
			}
			// Everything around a push gives way a little, so that the road stays a curve.
			List<double[]> next = new ArrayList<>(line);
			for (int i = FIRM; i < line.size() - FIRM; i++) {
				if (forecourt[i] || course.touches(i - 3, i + 3)) {
					continue;
				}
				double moveX = 0;
				double moveZ = 0;
				for (int k = -5; k <= 5; k++) {
					double[] here = i + k < 0 || i + k >= push.length ? null : push[i + k];
					if (here != null) {
						double share = (6 - Math.abs(k)) / 36.0 / here[2];
						moveX += here[0] * share;
						moveZ += here[1] * share;
					}
				}
				if (moveX != 0 || moveZ != 0) {
					next.set(i, new double[] {x[i] + moveX, z[i] + moveZ});
					changed = true;
				}
			}
			line.clear();
			line.addAll(next);
		}
		return changed;
	}

	private static double[] pushed(double @Nullable [] before, double x, double z) {
		return before == null ? new double[] {x, z, 1} : new double[] {before[0] + x, before[1] + z, before[2] + 1};
	}

	/** Which way the line runs at a point. */
	private static double[] direction(List<double[]> line, int at) {
		double[] p = line.get(Math.max(0, at - 2));
		double[] q = line.get(Math.min(line.size() - 1, at + 2));
		double size = Math.max(0.01, Math.hypot(q[0] - p[0], q[1] - p[1]));
		return new double[] {(q[0] - p[0]) / size, (q[1] - p[1]) / size};
	}

	/** Where the old line should let go to reach the end of a bridge in an easy curve. */
	private int joint(List<double[]> line, double[] end, int dx, int dz, int limit, int near, int step) {
		int best = near;
		double bestScore = Double.MAX_VALUE;
		for (int i = near; step > 0 ? i <= limit : i >= limit; i += step) {
			double ex = (end[0] - line.get(i)[0]) * -step;
			double ez = (end[1] - line.get(i)[1]) * -step;
			// Blocks ahead of the bridge end, and off to the side of it.
			double ahead = -(ex * dx + ez * dz) * -1;
			double off = Math.abs(ex * dz - ez * dx);
			double wanted = 7 + off * 1.3;
			double score = Math.abs(ahead - wanted) + (ahead < 3 ? 40 : 0) + Math.abs(i - near) * 0.15;
			if (score > bestScore) {
				continue;
			}
			for (double t = 0.15; t < 1; t += 0.2) {
				double px = line.get(i)[0] + (end[0] - line.get(i)[0]) * t;
				double pz = line.get(i)[1] + (end[1] - line.get(i)[1]) * t;
				score += network.giantTreeNear(px, pz, TRUNK) || water(ground((int) Math.floor(px), (int) Math.floor(pz), network.maxY())) ? 15 : 0;
			}
			if (score < bestScore) {
				bestScore = score;
				best = i;
			}
		}
		return best;
	}

	/** Adds a smooth bend from the end of the line to a point, leaving out that point. */
	private static void bend(List<double[]> line, double[] leaving, double[] to, double[] arriving) {
		double[] from = line.getLast();
		double reach = Math.hypot(to[0] - from[0], to[1] - from[1]);
		if (reach < 1.5) {
			return;
		}
		List<double[]> curve = new ArrayList<>();
		int steps = (int) Math.ceil(reach * 3);
		double pull = reach * 1.1;
		for (int k = 0; k <= steps; k++) {
			double t = (double) k / steps;
			double h1 = 2 * t * t * t - 3 * t * t + 1;
			double h2 = t * t * t - 2 * t * t + t;
			double h3 = -2 * t * t * t + 3 * t * t;
			double h4 = t * t * t - t * t;
			curve.add(new double[] {h1 * from[0] + h2 * pull * leaving[0] + h3 * to[0] + h4 * pull * arriving[0],
				h1 * from[1] + h2 * pull * leaving[1] + h3 * to[1] + h4 * pull * arriving[1]});
		}
		List<double[]> even = resample(curve, 1);
		int last = even.size() - 1;
		// The last point is the target, or so close to it that the next one would double up.
		for (int k = 1; k < last; k++) {
			line.add(even.get(k));
		}
	}

	/** Ends of the best bridge over a gap, as x1, z1, x2, z2, or null. */
	private int @Nullable [] site(double[] gapStart, double[] gapEnd, double[] before, double[] after, int deck) {
		double mx = (gapStart[0] + gapEnd[0]) / 2;
		double mz = (gapStart[1] + gapEnd[1]) / 2;
		double dirX = after[0] - before[0];
		double dirZ = after[1] - before[1];
		double size = Math.max(0.01, Math.hypot(dirX, dirZ));
		int middle = ground((int) Math.floor(mx), (int) Math.floor(mz), network.maxY());
		boolean wet = water(middle) || water(ground((int) Math.floor(gapStart[0]), (int) Math.floor(gapStart[1]), network.maxY()));
		int rim = Math.max(ground((int) Math.floor(before[0]), (int) Math.floor(before[1]), network.maxY()),
			ground((int) Math.floor(after[0]), (int) Math.floor(after[1]), network.maxY()));
		int firm = wet && deck < sea + 4 ? sea - 1 : Math.max(sea - 1, Math.min(rim, deck) - 3);
		int[] best = null;
		double bestCost = Double.MAX_VALUE;
		for (int axis = 0; axis < 2; axis++) {
			double along = (axis == 0 ? dirX : dirZ) / size;
			if (Math.abs(along) < 0.3) {
				continue;
			}
			int step = along > 0 ? 1 : -1;
			for (int off = -32; off <= 32; off += 4) {
				int cx = (int) Math.floor(axis == 0 ? mx : mx + off);
				int cz = (int) Math.floor(axis == 0 ? mz + off : mz);
				int back = bank(cx, cz, axis == 0 ? -step : 0, axis == 0 ? 0 : -step, firm);
				int on = back < 0 ? -1 : bank(cx, cz, axis == 0 ? step : 0, axis == 0 ? 0 : step, firm);
				if (on < 0 || back + on + 1 > MAX_BRIDGE + 20) {
					continue;
				}
				// Short enough to be a plank, but still wide enough for posts at both ends.
				while (back + on + 1 < 5) {
					back++;
					on++;
				}
				int[] ends = axis == 0 ? new int[] {cx - back * step, cz, cx + on * step, cz} : new int[] {cx, cz - back * step, cx, cz + on * step};
				double cost = (back + on) * 1.7 + bendCost(before, ends[0], ends[1], axis, step, 1) + bendCost(after, ends[2], ends[3], axis, step, -1);
				cost += 3 * Math.abs(ground(ends[0], ends[1], rim) - ground(ends[2], ends[3], rim));
				cost += 60 * (troubleBetween(before, ends[0], ends[1]) + troubleBetween(after, ends[2], ends[3]));
				if (network.giantTreeNear(ends[0], ends[1], TRUNK) || network.giantTreeNear(ends[2], ends[3], TRUNK)
						|| a.covers(ends[0], ends[1], 2) || a.covers(ends[2], ends[3], 2) || b.covers(ends[0], ends[1], 2) || b.covers(ends[2], ends[3], 2)) {
					cost += 200;
				}
				if (cost < bestCost) {
					bestCost = cost;
					best = ends;
				}
			}
		}
		return best;
	}

	/** Giant trees and water on the way from the road to a bridge. */
	private int troubleBetween(double[] from, int x, int z) {
		int count = 0;
		for (double t = 0; t < 1; t += 0.2) {
			double px = from[0] + (x - from[0]) * t;
			double pz = from[1] + (z - from[1]) * t;
			count += network.giantTreeNear(px, pz, TRUNK) || water(ground((int) Math.floor(px), (int) Math.floor(pz), network.maxY())) ? 1 : 0;
		}
		return count;
	}

	/** Longer ways round cost more, and going backwards costs a lot. */
	private static double bendCost(double[] from, int x, int z, int axis, int step, int sign) {
		double ex = x - from[0];
		double ez = z - from[1];
		double ahead = (axis == 0 ? ex : ez) * step * sign;
		double off = Math.abs(axis == 0 ? ez : ex);
		return Math.abs(ahead) + off * 1.5 + Math.max(0, off - ahead) * 2;
	}

	/** Steps from a point over a gap to firm ground, or -1 if that is too far. */
	private int bank(int x, int z, int dx, int dz, int firm) {
		int near = network.maxY();
		int dry = 0;
		for (int k = 0; k <= MAX_BRIDGE; k++) {
			int here = ground(x + dx * k, z + dz * k, near);
			near = here;
			dry = here >= firm ? dry + 1 : 0;
			if (dry >= 5) {
				// One block back from the edge.
				return Math.max(1, k - 3);
			}
		}
		return -1;
	}

	/** Moves the ends of a leap in from its grid points to the rims of the valley, or to the foot of the mountain. */
	private int[] trimmed(int x1, int z1, int x2, int z2, boolean mine) {
		int dx = Integer.signum(x2 - x1);
		int dz = Integer.signum(z2 - z1);
		int length = Math.abs(x2 - x1) + Math.abs(z2 - z1);
		int from = 0;
		int to = length;
		int start = ground(x1, z1, network.maxY());
		int end = ground(x2, z2, start);
		while (from < length / 3 && (mine ? start + 2 - ground(x1 + dx * (from + 4), z1 + dz * (from + 4), start)
				: ground(x1 + dx * (from + 2), z1 + dz * (from + 2), start) - start + 2) >= 0) {
			from++;
		}
		while (to > length * 2 / 3 && (mine ? end + 2 - ground(x1 + dx * (to - 4), z1 + dz * (to - 4), end)
				: ground(x1 + dx * (to - 2), z1 + dz * (to - 2), end) - end + 2) >= 0) {
			to--;
		}
		return new int[] {x1 + dx * from, z1 + dz * from, x1 + dx * to, z1 + dz * to};
	}

	/** Routes come by the same points of the grid again and again. */
	private boolean trunkNear(double x, double z) {
		return trunks.computeIfAbsent((long) x << 32 | (long) z & 0xffffffffL, key -> network.giantTreeNear(x, z, TRUNK));
	}

	private int exactLand(int x, int z) {
		return exact.computeIfAbsent((long) x << 32 | z & 0xffffffffL, key -> network.exactLand(x, z));
	}

	private int ground(int x, int z, int near) {
		if (network.climbs()) {
			return network.quickLand(x, z);
		}
		// Heights are worked out for cells of 4 by 4 blocks anyway.
		x &= ~3;
		z &= ~3;
		long key = (long) x << 32 | z & 0xffffffffL;
		int known = heights.get(key);
		if (known == Integer.MIN_VALUE) {
			known = network.land(x, z, near);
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
		/** Blocks since the last leap. */
		double sinceLeap = BETWEEN_LEAPS;
		/** About how high the road is here. It may not have caught up with the land yet. */
		double level;
		@Nullable Node parent;
		boolean done;
		/** Reached in one go, across a valley or through a mountain. */
		boolean leap;
		boolean mine;
		/** The road this route starts from or ends on. */
		@Nullable Joint joint;
		/** The street end where the road leaves or reaches a village. */
		Village.@Nullable Exit exit;

		Node(int gx, int gz) {
			this.gx = gx;
			this.gz = gz;
		}
	}

	/** A stretch that crosses a valley, or a mountain in a mine, in a straight line. */
	private record Leap(double x1, double z1, double x2, double z2, boolean mine) {
	}

	/** A place on an existing road where this one joins it. */
	private record Joint(RoadNetwork.Way way, int index) {
		float x() {
			return way.road().x[index];
		}

		float z() {
			return way.road().z[index];
		}

		int left(Village to) {
			return Math.max(1, way.left(index, to));
		}
	}

	/** Whether a road can be joined at a point: on open, dry land, away from its bridges and mines. */
	private boolean open(Road road, int index) {
		if (road.fromVillage(index) < 8) {
			return false;
		}
		for (int i = Math.max(0, index - 14); i <= Math.min(road.length - 1, index + 14); i += 2) {
			if (road.kind[i] != Road.GROUND || water(road.floor[i])) {
				return false;
			}
		}
		return true;
	}

	/** For every grid point next to a road that leads to a village, the best place to join it. */
	private Map<Long, Joint> joints(Village to) {
		Map<Long, Joint> found = new HashMap<>();
		for (RoadNetwork.Way way : ways) {
			Road road = way.road();
			if (way.left(0, to) == Integer.MAX_VALUE) {
				continue;
			}
			for (int i = 0; i < road.length; i += 4) {
				float x = road.x[i];
				float z = road.z[i];
				if (!open(road, i) || missed.stream().anyMatch(spot -> Math.hypot(spot[0] - x, spot[1] - z) < 40)) {
					continue;
				}
				Joint joint = new Joint(way, i);
				found.merge(key(Math.round(road.x[i] / GRID), Math.round(road.z[i] / GRID)), joint, (p, q) -> q.left(to) < p.left(to) ? q : p);
			}
		}
		return found;
	}

	/** Lets both ends of a line run into the roads that lead to the same village, where it first comes close to one. */
	private @Nullable List<double[]> joined(List<double[]> line) {
		line = ending(line, b, false);
		if (line == null) {
			return null;
		}
		Collections.reverse(line);
		line = ending(line, a, true);
		if (line == null) {
			return null;
		}
		Collections.reverse(line);
		List<double[]> kept = line;
		leaps.removeIf(leap -> far(kept, leap.x1, leap.z1) || far(kept, leap.x2, leap.z2));
		return line;
	}

	private static boolean far(List<double[]> line, double x, double z) {
		double[] p = line.get(nearest(line, x, z));
		return Math.hypot(p[0] - x, p[1] - z) > 20;
	}

	private @Nullable List<double[]> ending(List<double[]> line, Village to, boolean first) {
		Joint planned = first ? leaves : joins;
		// Not where the line crosses a valley or a mountain in one go.
		boolean[] busy = new boolean[line.size()];
		for (Leap leap : leaps) {
			int p = nearest(line, leap.x1, leap.z1);
			int q = nearest(line, leap.x2, leap.z2);
			Arrays.fill(busy, Math.max(0, Math.min(p, q) - 8), Math.min(line.size(), Math.max(p, q) + 9), true);
		}
		for (int i = 24; i < line.size(); i++) {
			if (busy[i]) {
				continue;
			}
			double[] at = line.get(i);
			double left = (line.size() - i + (planned == null ? 0 : planned.left(to))) * 1.6 + 60;
			double[] heading = direction(line, i);
			for (RoadNetwork.Way way : ways) {
				Road road = way.road();
				if (way.left(0, to) == Integer.MAX_VALUE) {
					continue;
				}
				IntArrayList points = road.pointsNear((int) Math.floor(at[0]) >> 4, (int) Math.floor(at[1]) >> 4);
				int near = -1;
				double distance = 13;
				for (int k = 0; points != null && k < points.size(); k++) {
					int j = points.getInt(k);
					double d = Math.hypot(road.x[j] - at[0], road.z[j] - at[1]);
					if (d < distance) {
						distance = d;
						near = j;
					}
				}
				if (near < 0) {
					continue;
				}
				// Meet it a little further on, at half a right angle, like a fork that people walked.
				int step = way.left(0, to) > way.left(1, to) ? 1 : -1;
				int target = near;
				double[] end = null;
				double reach = 0;
				// Or straight across, or a little back, if it comes from the other side.
				for (int ahead = 1; ahead >= -1 && end == null; ahead--) {
					target = near + ahead * step * (int) Math.max(6, distance);
					if (target < 0 || target >= road.length || !open(road, target) || way.left(target, to) > left) {
						continue;
					}
					reach = Math.hypot(road.x[target] - at[0], road.z[target] - at[1]);
					if (reach >= 6 && (road.x[target] - at[0]) * heading[0] + (road.z[target] - at[1]) * heading[1] > 0.1 * reach) {
						end = new double[] {road.x[target], road.z[target]};
					}
				}
				if (end == null) {
					continue;
				}
				double[] along = direction(road, target, step);
				double[] arriving = {along[0] + (end[0] - at[0]) / reach, along[1] + (end[1] - at[1]) / reach};
				double size = Math.max(0.3, Math.hypot(arriving[0], arriving[1]));
				List<double[]> out = new ArrayList<>(line.subList(0, i + 1));
				bend(out, heading, end, new double[] {arriving[0] / size, arriving[1] / size});
				out.add(end);
				Joint joint = new Joint(way, target);
				if (first) {
					leaves = joint;
				} else {
					joins = joint;
				}
				return out;
			}
		}
		if (planned != null) {
			// It was to end on that road, but there is no good place to join it.
			trouble = line.getLast();
			missed.add(trouble);
			return null;
		}
		return line;
	}

	private static double[] direction(Road road, int at, int step) {
		int p = Math.clamp(at - 3 * step, 0, road.length - 1);
		int q = Math.clamp(at + 3 * step, 0, road.length - 1);
		double size = Math.max(0.01, Math.hypot(road.x[q] - road.x[p], road.z[q] - road.z[p]));
		return new double[] {(road.x[q] - road.x[p]) / size, (road.z[q] - road.z[p]) / size};
	}

	/** What it costs to leave or reach a village here. Rather at the end of a street than at its side. */
	private double leaving(Village village, Village.Exit exit) {
		return hardship(exit) + (village.isStreetEnd(exit) ? 0 : 60);
	}

	/** The grid point in front of a street end. */
	private static long front(Village.Exit exit) {
		return key((int) Math.round((exit.x() + exit.dx() * 20) / GRID), (int) Math.round((exit.z() + exit.dz() * 20) / GRID));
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
		boolean shares = network.sharesRoads();
		boolean climbs = network.climbs();
		double hurry = climbs ? MORE_HURRY : HURRY;
		leaves = null;
		joins = null;
		Map<Long, Joint> ends = shares ? joints(b) : Map.of();
		Map<Long, Village.Exit> goals = new HashMap<>();
		if (network.persists()) {
			// From any street and to any street. Whichever suits the land, so the road does not have to go back through the village.
			for (Village.Exit exit : a.openExits()) {
				Node other = nodes.computeIfAbsent(front(exit), k -> new Node((int) (k >> 32), (int) (long) k));
				double cost = leaving(a, exit);
				if (other != start && cost < other.cost && !shut.contains(exit)) {
					other.cost = cost;
					other.exit = exit;
					open.add(new Open(other, cost, cost + Math.hypot(other.gx - goalX, other.gz - goalZ) * GRID * hurry, order++));
				}
			}
			for (Village.Exit exit : b.openExits()) {
				if (!shut.contains(exit)) {
					goals.merge(front(exit), exit, (p, q) -> leaving(b, q) < leaving(b, p) ? q : p);
				}
			}
			goals.remove(key(goalX, goalZ));
		}
		if (shares) {
			// Or along another road first, and off it where that saves some way.
			for (Joint joint : joints(a).values()) {
				Node branch = nodes.computeIfAbsent(key(Math.round(joint.x() / GRID), Math.round(joint.z() / GRID)),
					k -> new Node(Math.round(joint.x() / GRID), Math.round(joint.z() / GRID)));
				double cost = JOINING + SHARED * joint.left(a);
				if (cost < branch.cost) {
					branch.cost = cost;
					branch.joint = joint;
					branch.exit = null;
					open.add(new Open(branch, cost, cost + Math.hypot(branch.gx - goalX, branch.gz - goalZ) * GRID * hurry, order++));
				}
			}
		}
		while (!open.isEmpty()) {
			Open next = open.poll();
			Node node = next.node;
			if (node.done || next.cost > node.cost) {
				continue;
			}
			node.done = true;
			Joint end = node.parent == null ? null : ends.get(key(node.gx, node.gz));
			if (end != null && node.joint == null) {
				// Only now it is sure how far it is to here. Joining costs the rest of the way along that road.
				Node last = new Node(node.gx, node.gz);
				last.cost = node.cost + JOINING + SHARED * end.left(b);
				last.parent = node;
				last.joint = end;
				open.add(new Open(last, last.cost, last.cost, order++));
			}
			Village.Exit goal = node.exit == null && node.parent != null ? goals.get(key(node.gx, node.gz)) : null;
			if (goal != null) {
				Node last = new Node(node.gx, node.gz);
				last.cost = node.cost + leaving(b, goal);
				last.parent = node;
				last.exit = goal;
				open.add(new Open(last, last.cost, last.cost, order++));
			}
			boolean arrived = node.exit != null && node.parent != null;
			boolean joint = node.joint != null && node.parent != null;
			if (joint || arrived || node.gx == goalX && node.gz == goalZ) {
				List<double[]> route = new ArrayList<>();
				if (joint) {
					joins = node.joint;
					route.add(new double[] {joins.x(), joins.z()});
					node = node.parent;
				} else {
					if (arrived) {
						to = node.exit;
						node = node.parent;
					}
					route.add(new double[] {to.x(), to.z()});
					route.add(new double[] {to.x() + to.dx() * 8, to.z() + to.dz() * 8});
				}
				Node origin = node;
				while (origin.parent != null) {
					origin = origin.parent;
				}
				leaves = origin.joint;
				from = origin.exit != null ? origin.exit : from;
				used = new Village.Exit[] {from, to};
				for (Node n = node; n != null; n = n.parent) {
					route.add(new double[] {n.gx * GRID + 0.5, n.gz * GRID + 0.5});
					if (n.leap && n.parent != null) {
						leaps.add(new Leap(n.parent.gx * GRID + 0.5, n.parent.gz * GRID + 0.5, n.gx * GRID + 0.5, n.gz * GRID + 0.5, n.mine));
					}
				}
				if (leaves != null) {
					route.add(new double[] {leaves.x(), leaves.z()});
				} else {
					route.add(new double[] {from.x() + from.dx() * 8, from.z() + from.dz() * 8});
					route.add(new double[] {from.x(), from.z()});
				}
				Collections.reverse(route);
				return route;
			}
			if (++visited > (stubborn() ? 3 * MAX_NODES : MAX_NODES)) {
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
				double cost = length * (1 + (wander == 0 ? 0.45 : 1.8) * meander(x, z));
				double rise = Math.abs(Math.max(there, sea) - Math.max(here, sea)) / length;
				cost += length * (60 * rise * rise + (rise > 0.4 ? 40 * (rise - 0.4) : 0));
				double level = 0;
				if (climbs) {
					// The road follows the land only as fast as it can climb. Rather a longer way up than a deep cutting.
					double most = length * STEEP;
					double land = Math.max(there, sea);
					double before = node.parent == null ? Math.max(here, sea) : node.level;
					level = Math.clamp(land, before - most, before + most);
					double off = Math.abs(land - level);
					cost += manner == Manner.LEVEL ? length * (0.25 * Math.max(0, off - 4) + 2.5 * Math.max(0, off - 16))
						: length * (manner == Manner.WINDING || manner == Manner.STUBBORN ? 90 : 60) * Math.max(0, rise - STEEP);
					if (manner == Manner.STEADY) {
						cost += length * (0.5 * Math.max(0, off - 6) + 3 * Math.max(0, off - 14));
					}
				}
				if (climbs && manner != Manner.PLAIN && node.parent != null && !node.leap) {
					// Few, wide bends: a road that turns back every few blocks has no room to climb in between.
					double px = node.gx - node.parent.gx;
					double pz = node.gz - node.parent.gz;
					double straight = (px * move[0] + pz * move[1]) / Math.max(0.1, Math.hypot(px, pz) * Math.hypot(move[0], move[1]));
					cost += straight < -0.5 ? 140 : straight < 0.1 ? 40 : straight < 0.75 ? 8 : 0;
				}
				if (node.leap) {
					cost += turningBack(node, move);
				}
				if (water(there)) {
					run = node.waterRun + length;
					if (run > MAX_BRIDGE) {
						continue;
					}
					cost += length * 3 + (water(here) ? 0 : shares ? 120 : 50);
				}
				if (shares) {
					cost += detours((int) x, (int) z, node.gx * GRID, node.gz * GRID, here, there, length);
				}
				for (double[] spot : avoid) {
					cost += Math.hypot(x - spot[0], z - spot[1]) < (spot.length > 2 ? spot[2] : AVOID) ? length * 8 : 0;
				}
				if (a.covers(x, z, 6) || b.covers(x, z, 6)) {
					cost += length * (network.persists() ? 40 : 12);
				}
				// Around giant trees, not through their trunks. A move can be 36 blocks long, so look halfway too.
				if (trunkNear(x, z) || trunkNear((x + node.gx * GRID) / 2, (z + node.gz * GRID) / 2)) {
					cost += length * 12;
				}
				double total = node.cost + cost;
				if (total < to2.cost) {
					to2.joint = null;
					to2.exit = null;
					to2.cost = total;
					to2.parent = node;
					to2.leap = false;
					to2.waterRun = run;
					to2.level = level;
					to2.sinceLeap = node.sinceLeap + length;
					open.add(new Open(to2, total, total + Math.hypot(gx - goalX, gz - goalZ) * GRID * hurry, order++));
				}
			}
			if (climbs && node.sinceLeap < BETWEEN_LEAPS) {
				// The road needs room to turn after a long bridge or a mine, and must not run straight back through it.
				continue;
			}
			if (stubborn() && !water(here)) {
				for (int k = 0; k < 4; k++) {
					for (Node far : shoresFrom(node, MOVES[k], here, nodes, link)) {
						double length = Math.hypot(far.gx - node.gx, far.gz - node.gz) * GRID;
						double total = node.cost + 120 + length * 2.5 + spoiled(node, MOVES[k], length) + turningBack(node, MOVES[k]);
						if (total < far.cost) {
							order = leap(node, far, total, false, here, open, order, goalX, goalZ, hurry);
						}
					}
				}
			}
			// Along x or z only, like every bridge.
			for (int k = 0; k < 4; k++) {
				Node far = leapFrom(node, MOVES[k], here, nodes, link);
				boolean mine = far == null && network.mines();
				if (mine) {
					far = mineFrom(node, MOVES[k], here, nodes, link);
				}
				if (far == null) {
					continue;
				}
				double length = Math.hypot(far.gx - node.gx, far.gz - node.gz) * GRID;
				double total = node.cost + (shares ? 80 : 50) + length * (mine ? 1.5 : 1.7) + turningBack(node, MOVES[k]);
				if (climbs && (manner == Manner.LEVEL || manner == Manner.STEADY) && node.parent != null) {
					// A bridge or a mine starts level with the land.
					total += 20 * Math.max(0, Math.abs(Math.max(here, sea) - node.level) - 3);
				}
				if (mine) {
					total += spoiled(node, MOVES[k], length);
				}
				if (total < far.cost) {
					order = leap(node, far, total, mine, here, open, order, goalX, goalZ, hurry);
				}
			}
		}
		return null;
	}

	private int leap(Node node, Node far, double total, boolean mine, int here, PriorityQueue<Open> open, int order, int goalX, int goalZ, double hurry) {
		far.joint = null;
		far.exit = null;
		far.cost = total;
		far.parent = node;
		far.leap = true;
		far.mine = mine;
		far.waterRun = 0;
		far.sinceLeap = 0;
		far.level = Math.max(ground(far.gx * GRID, far.gz * GRID, here), sea);
		open.add(new Open(far, total, total + Math.hypot(far.gx - goalX, far.gz - goalZ) * GRID * hurry, order));
		return order + 1;
	}

	/** Extra cost of a sharp bend at the end of a bridge or a mine, where there is no room to turn. */
	private double turningBack(Node node, int[] move) {
		if (!network.persists() || node.parent == null) {
			return 0;
		}
		double px = node.gx - node.parent.gx;
		double pz = node.gz - node.parent.gz;
		double straight = (px * move[0] + pz * move[1]) / Math.max(0.1, Math.hypot(px, pz) * Math.hypot(move[0], move[1]));
		return straight < -0.1 ? 500 : straight < 0.3 ? 250 : straight < 0.5 ? 60 : 0;
	}

	/** Extra cost of a straight stretch where an earlier attempt went wrong. */
	private double spoiled(Node node, int[] move, double length) {
		double cost = 0;
		for (double[] spot : avoid) {
			double t = Math.clamp(((spot[0] - node.gx * GRID) * move[0] + (spot[1] - node.gz * GRID) * move[1]) / length, 0, 1);
			double off = Math.hypot(spot[0] - (node.gx * GRID + move[0] * t * length), spot[1] - (node.gz * GRID + move[1] * t * length));
			cost += off < 24 ? 500 : 0;
		}
		return cost;
	}

	private int maxMine() {
		return stubborn() ? LONGEST_MINE : MAX_MINE;
	}

	/** The shores that a long bridge over the sea can reach from here in some direction. */
	private List<Node> shoresFrom(Node node, int[] move, int here, Long2ObjectOpenHashMap<Node> nodes, RoadNetwork.Link link) {
		List<Node> found = new ArrayList<>();
		int before = here;
		boolean wet = false;
		for (int step = 1; step * GRID <= LONGEST_BRIDGE && found.size() < 4; step++) {
			int gx = node.gx + move[0] * step;
			int gz = node.gz + move[1] * step;
			double x = gx * GRID;
			double z = gz * GRID;
			if (!link.reaches(x, z, 64)) {
				break;
			}
			int there = ground((int) x, (int) z, before);
			before = there;
			if (water(there)) {
				wet = true;
				continue;
			}
			if (!wet && step > 1 || there - Math.max(here, sea) > 20) {
				// This way leads over land, or into a cliff.
				break;
			}
			if (wet && step > 2 && Math.abs(there - here) <= 4 + step * GRID * 0.12 && !network.giantTreeNear(x, z, TRUNK)
					&& !a.covers(x, z, 12) && !b.covers(x, z, 12)) {
				Node far = nodes.computeIfAbsent(key(gx, gz), k -> new Node(gx, gz));
				if (!far.done) {
					found.add(far);
				}
				wet = false;
			}
		}
		return found;
	}

	/** The part of {@link #detours} that comes from the land alone. */
	private double rough(int x, int z, int fromX, int fromZ, int here, int there, double length) {
		double cost = 0;
		boolean wet = water(here) || water(there);
		for (int k = 1; k <= 3; k++) {
			double t = k / 4.0;
			int px = (int) Math.round(fromX + (x - fromX) * t);
			int pz = (int) Math.round(fromZ + (z - fromZ) * t);
			int between = ground(px, pz, here);
			if (!wet && water(between)) {
				cost += 60;
			}
			cost += Math.max(0, Math.abs(Math.max(between, sea) - Math.max(here, sea) * (1 - t) - Math.max(there, sea) * t) - 5) * 4;
		}
		if (!wet) {
			for (int side = 0; side < 4; side++) {
				if (water(ground(x + (side == 0 ? 10 : side == 1 ? -10 : 0), z + (side == 2 ? 10 : side == 3 ? -10 : 0), there))) {
					cost += length * 0.4;
				}
			}
		}
		return cost;
	}

	/** What it is worth to go round: houses, the shore, and water, holes and rocks that lie between two grid points. */
	private double detours(int x, int z, int fromX, int fromZ, int here, int there, double length) {
		// Nothing about the land itself changes from one attempt to the next.
		long edge = ((x / GRID & 0x3fffffL) << 22 | z / GRID & 0x3fffffL) * 81 + ((fromX - x) / GRID + 4) * 9L + (fromZ - z) / GRID + 4;
		double cost = rough.computeIfAbsent(edge, key -> rough(x, z, fromX, fromZ, here, there, length));
		for (RoadNetwork.Site site : sites) {
			cost += site.covers(x, z, 14) || site.covers((x + fromX) / 2.0, (z + fromZ) / 2.0, 10) ? length * 12 : 0;
			cost += site.wide() && site.covers(x, z, SLOPES + 8) ? length * 1.5 : 0;
		}
		for (Village village : villages) {
			cost += village.covers(x, z, 16) ? length * 3 : 0;
			cost += village != a && village != b && village.covers(x, z, 10) ? length * 10 : 0;
		}
		return cost;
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

	/** The other side of a mountain that rises right here in some direction, if a nearly level mine can reach it. */
	private @Nullable Node mineFrom(Node node, int[] move, int here, Long2ObjectOpenHashMap<Node> nodes, RoadNetwork.Link link) {
		if (water(here)) {
			return null;
		}
		int before = here;
		int highest = here;
		for (int step = 1; ; step++) {
			int gx = node.gx + move[0] * step;
			int gz = node.gz + move[1] * step;
			double x = gx * GRID;
			double z = gz * GRID;
			int length = GRID * step;
			if (length > maxMine() || !link.reaches(x, z, 64)) {
				return null;
			}
			int there = ground((int) x, (int) z, before);
			if (step == 1 && there - here < 5) {
				return null;
			}
			if (network.persists() && (a.covers(x, z, 12) || b.covers(x, z, 12))) {
				// Under the village it leads to, only to come back up on the other side.
				return null;
			}
			if (here - 4 <= network.caveTop(x, z)) {
				return null;
			}
			before = there;
			highest = Math.max(highest, there);
			if (there - here <= length * 0.14) {
				if (here - there > length * 0.14 || highest - Math.max(here, there) < MOUNTAIN || water(there) || network.giantTreeNear(x, z, TRUNK)
						|| a.covers(x, z, 12) || b.covers(x, z, 12)) {
					return null;
				}
				Node far = nodes.computeIfAbsent(key(gx, gz), k -> new Node(gx, gz));
				return far.done ? null : far;
			}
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
		return RoadBuilder.hash(seed, x, z, 11 + 1000 * wander);
	}

	// ---------------------------------------------------------------- line

	/** Turns the grid route into a curve with a point about every block. */
	private List<double[]> smooth(List<double[]> route) {
		List<double[]> line = resample(route, 6);
		for (int round = 0; round < rounds; round++) {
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

	// ---------------------------------------------------------------- height

	/**
	 * Works out the road surface for one steepness, or null if that needs too high a bank, bridge or tunnel.
	 * Fills the list of dips that need a bridge of their own first. Without a list, dips get a high bank.
	 */
	private @Nullable Road grade(Course course, short[] floor, float grade, boolean last, List<Gap> dips) {
		List<double[]> line = course.line;
		int n = line.size();
		boolean[] bridge = new boolean[n];
		boolean[] mine = new boolean[n];
		boolean[] deep = new boolean[n];
		for (Gap gap : course.bridges) {
			Arrays.fill(gap.mine ? mine : bridge, gap.from, gap.to + 1, true);
		}
		float[] wanted = new float[n];
		for (int i = 0; i < n; i++) {
			float sum = 0;
			int count = 0;
			for (int j = Math.max(0, i - 6); j <= Math.min(n - 1, i + 6); j++) {
				// What lies under a bridge or over a mine does not pull the road along.
				if (!bridge[j] && !mine[j]) {
					sum += Math.max(floor[j], sea);
					count++;
				}
			}
			wanted[i] = count == 0 ? sea : sum / count;
		}
		// Straight from one bank to the other. The bridge itself may rise in between.
		for (Gap gap : course.bridges) {
			float from = rim(floor, gap.from - 1, -1);
			float to = rim(floor, gap.to + 1, 1);
			for (int j = gap.from; j <= gap.to; j++) {
				wanted[j] = from + (to - from) * (j - gap.from) / Math.max(1, gap.to - gap.from);
			}
			int wet = 0;
			for (int j = gap.from; j <= gap.to; j++) {
				wet += water(floor[j]) ? 1 : 0;
			}
			if (!gap.mine && wet * 2 < gap.to - gap.from) {
				Arrays.fill(deep, gap.from, gap.to + 1, true);
			}
		}

		float[] up = wanted.clone();
		float[] down = wanted.clone();
		spread(up, grade, 1);
		spread(down, grade, -1);
		short[] y = new short[n];
		float[] height = new float[n];
		for (int i = 0; i < n; i++) {
			height[i] = Math.max((up[i] + down[i]) / 2, sea);
			// Level with the roads it joins.
			if (leaves != null) {
				float room = grade * Math.max(0, i - 3);
				height[i] = Math.clamp(height[i], leaves.way.road().y[leaves.index] - room, leaves.way.road().y[leaves.index] + room);
			}
			if (joins != null) {
				float room = grade * Math.max(0, n - 4 - i);
				height[i] = Math.clamp(height[i], joins.way.road().y[joins.index] - room, joins.way.road().y[joins.index] + room);
			}
		}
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
		// The ends of a bridge meet the road without a step.
		for (Gap gap : course.bridges) {
			if (!gap.mine) {
				y[gap.from] = y[gap.from - 1];
				y[gap.to] = y[gap.to + 1];
			}
		}

		for (Gap gap : course.bridges) {
			if (!gap.mine && level(line, y, gap)) {
				Arrays.fill(bridge, gap.from, gap.to + 1, false);
				Arrays.fill(deep, gap.from, gap.to + 1, false);
				for (int i = gap.from; i <= gap.to; i++) {
					floor[i] = (short) exactLand((int) Math.floor(line.get(i)[0]), (int) Math.floor(line.get(i)[1]));
				}
			}
		}

		cuts.clear();
		if (network.climbs() && dips != null) {
			for (int i = 0; i < n; i++) {
				int from = i;
				int deepest = 0;
				while (i < n && !bridge[i] && !mine[i] && floor[i] - y[i] > SHALLOW) {
					deepest = Math.max(deepest, floor[i] - y[i]);
					i++;
				}
				if (deepest > MAX_GORGE) {
					cuts.add(new Gap(from, i - 1, true));
				}
			}
		}
		byte[] kind = new byte[n];
		int worst = 0;
		int dip = -1;
		for (int i = 0; i < n; i++) {
			int over = y[i] - floor[i];
			if (bridge[i]) {
				kind[i] = Road.BRIDGE;
				continue;
			}
			if (-over > (network.climbs() ? MAX_GORGE : network.sharesRoads() ? MAX_CUTTING : MAX_CUT)) {
				if (network.sharesRoads() && !mine[i]) {
					// Rather another way than a low tunnel.
					if (dips != null) {
						dips.clear();
					}
					trouble = line.get(i);
					return null;
				}
				kind[i] = Road.TUNNEL;
			}
			if (mine[i]) {
				if (over > MAX_BANK) {
					if (dips != null) {
						dips.clear();
					}
					trouble = line.get(i);
					return null;
				}
				continue;
			}
			// A little too deep for a bank. Close to a bridge the bank may be higher.
			boolean near = course.touches(i - 8, i + 8);
			if (over > (near ? MAX_FILL + 4 : MAX_FILL) && dips != null) {
				if (dip >= 0 && i - dips.getLast().to < 14 && !course.touches(dips.getLast().from, i)) {
					dips.set(dips.size() - 1, new Gap(dips.getLast().from, i));
				} else {
					dips.add(new Gap(i, i));
				}
				dip = i;
			}
			worst = Math.max(worst, Math.abs(over));
			if (dips == null && over > (network.climbs() ? MAX_DAM : MAX_BANK)) {
				trouble = line.get(i);
				return null;
			}
		}
		if (dips != null) {
			// Shallow or short ones are not worth a bridge.
			dips.removeIf(gap -> {
				int deepest = 0;
				for (int i = gap.from; i <= gap.to; i++) {
					deepest = Math.max(deepest, y[i] - floor[i]);
				}
				return deepest < 7 || gap.to - gap.from < 5 && deepest < 10 || level(line, y, gap);
			});
		}
		if (!last && worst > MAX_CUT + 3) {
			if (dips != null) {
				dips.clear();
			}
			return null;
		}
		if (dips != null && !dips.isEmpty()) {
			return null;
		}
		join(kind, Road.TUNNEL, network.sharesRoads() ? 10 : 6);
		// Tunnels shorter than this are just cuttings.
		dropShort(kind, Road.TUNNEL, network.sharesRoads() ? 20 : 6);
		for (Gap gap : course.bridges) {
			if (!gap.mine && bridge[gap.from]) {
				Arrays.fill(kind, gap.from, gap.to + 1, Road.BRIDGE);
			}
		}
		int tunnel = 0;
		for (int i = 0; i < n; i++) {
			tunnel = kind[i] == Road.TUNNEL && !mine[i] ? tunnel + 1 : 0;
			if (tunnel == MAX_TUNNEL / 2) {
				trouble = line.get(i);
			}
			if (tunnel > MAX_TUNNEL || y[i] - floor[i] > (deep[i] || network.climbs() && bridge[i] ? MAX_LEAP_DROP : MAX_DROP) || floor[i] - y[i] > MAX_DROP && !mine[i] || y[i] + 8 > network.maxY()
					// A river has its cave to itself.
					|| kind[i] != Road.BRIDGE && y[i] - 3 <= network.caveTop(line.get(i)[0], line.get(i)[1])) {
				trouble = line.get(i);
				return null;
			}
		}

		float[] x = new float[n];
		float[] z = new float[n];
		for (int i = 0; i < n; i++) {
			x[i] = (float) line.get(i)[0];
			z[i] = (float) line.get(i)[1];
		}
		Road road = new Road(network.half(), x, z, y, floor, kind, new byte[n]);
		BridgeDesign.choose(road, network);
		boolean mines = false;
		for (Gap gap : course.bridges) {
			if (gap.mine) {
				// Only where the road is underground. A valley on the way splits the mine in two.
				for (int i = gap.from; i <= gap.to; i++) {
					if (kind[i] == Road.TUNNEL) {
						road.look[i] = 1;
						mines = true;
					}
				}
			}
		}
		if (mines) {
			// Once more, so the road knows where each mine starts.
			road = new Road(network.half(), x, z, y, floor, kind, road.look);
			MineDesign.choose(road, network);
		}
		return road;
	}

	/** Whether a short dip is hardly one. The quick heights are off by a few blocks at times, and nobody bridges flat land. */
	private boolean level(List<double[]> line, short[] y, Gap gap) {
		if (!network.sharesRoads() || gap.to - gap.from > 14) {
			return false;
		}
		for (int i = gap.from; i <= gap.to; i += 2) {
			int ground = exactLand((int) Math.floor(line.get(i)[0]), (int) Math.floor(line.get(i)[1]));
			if (water(ground) || y[i] - ground > 6) {
				return false;
			}
		}
		return true;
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
