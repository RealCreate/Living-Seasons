package net.livingseasons.worldgen.villages;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.livingseasons.worldgen.villages.Buildings.Design;
import net.livingseasons.worldgen.villages.Buildings.Kind;
import net.livingseasons.worldgen.villages.Homes.Trade;
import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.IntBinaryOperator;

/**
 * Where everything in a village goes. It grows from its square: streets leave where the land is gentlest, bend with it and stop at
 * water and cliffs, houses line up along them at the height of the street, and fields and barns fill in behind.
 *
 * <p>Everything follows from the seed and the heights of the untouched land, so a village looks the same however often it is asked for.
 */
final class VillageLayout {
	/** No building reaches further from the square than this. Chunks only see structures that start 8 chunks away or nearer. */
	private static final int RADIUS = 76, CITY_RADIUS = 100;
	private static final int HALF = 124, WIDE = 2 * HALF + 1;
	/** The generator is only asked for the height of every fourth column, because that is slow. */
	private static final int STEP = 4;
	private static final byte STREET = 1, HOUSE = 2, THING = 3;

	enum Size {
		FARMSTEAD(7, 1, 20, 2.5), HAMLET(7, 2, 34, 2.5), VILLAGE(9, 3, 50, 2.6), TOWN(12, 4, 64, 3.5), CITY(14, 4, 90, 3.5);

		final int square, streets, length;
		final double half;

		Size(int square, int streets, int length, double half) {
			this.square = square;
			this.streets = streets;
			this.length = length;
			this.half = half;
		}

		boolean over(Size other) {
			return compareTo(other) > 0;
		}
	}

	/** One building, with the place of its plan's corner. */
	record Part(Design design, BlockPos origin, Rotation rotation, boolean mirrored) {
	}

	/** The end of a street, where a road may go on. */
	record End(int x, int z, Direction out) {
	}

	private record Rect(int x0, int z0, int x1, int z1) {
	}

	private record Point(double x, double z, int y) {
	}

	private static final class Street {
		final List<Point> points = new ArrayList<>();
		final Direction out;
		final double half;
		/** Up to where each side is built. */
		final int[] built = new int[2];
		boolean water;

		Street(Direction out, double half) {
			this.out = out;
			this.half = half;
		}
	}

	private static final Set<Kind> LIVED_IN = EnumSet.of(Kind.SMALL, Kind.HOME, Kind.LARGE, Kind.HALL);

	final List<Part> parts = new ArrayList<>();
	final List<End> ends = new ArrayList<>();
	/** The paved columns with the height of their paving. */
	final Long2IntOpenHashMap paved = new Long2IntOpenHashMap();
	final BlockPos centre, stone, bell, golem;
	final Size size;

	private final String style;
	private final Form form;
	private final Random random;
	private final long seed;
	private final int sea;
	private final IntBinaryOperator height;
	private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();
	private final byte[] used = new byte[WIDE * WIDE];
	private final List<Street> streets = new ArrayList<>();
	/** No building reaches further from the square than a little more than this. */
	private final int radius;
	/** Whether to look at the slopes for the size and the street ends, as since 1.45. */
	private final boolean choosy;
	private int drawn;

	/**
	 * @param height highest block of the ground in a column
	 * @param size   or null to let the dice decide
	 * @param every  whether every style comes in every size, or only as up to 1.44
	 */
	VillageLayout(String style, long seed, int x, int z, int sea, IntBinaryOperator height, @Nullable Size size, boolean every) {
		this.style = style;
		this.seed = seed;
		this.sea = sea;
		this.height = height;
		form = VillageStyles.get(style).form();
		random = new Random(seed);
		int dice = random.nextInt(100);
		boolean small = form == Form.ICE || form == Form.TURF || form == Form.STILT || form == Form.ROUND;
		Size drawn = size != null ? size : every ? dice < 12 ? Size.FARMSTEAD : dice < 35 ? Size.HAMLET : dice < 67 ? Size.VILLAGE : dice < 88 ? Size.TOWN : Size.CITY
			: dice < 32 ? Size.HAMLET : dice < 76 || small ? Size.VILLAGE : Size.TOWN;
		choosy = every;
		if (size == null && every) {
			// Many streets need a lot of gentle land, so on a mountainside there is something smaller.
			if (drawn == Size.CITY && !room(x, z, 90)) {
				drawn = Size.TOWN;
			}
			if (drawn == Size.TOWN && !room(x, z, 66)) {
				drawn = Size.VILLAGE;
			}
		}
		this.size = drawn;
		radius = this.size == Size.CITY ? CITY_RADIUS : RADIUS;
		centre = new BlockPos(x, square(x, z), z);
		int s = this.size.square / 2 + 1;
		stone = centre.offset(s, 0, s - 1);
		bell = centre.offset(s, 0, 1 - s);
		golem = centre.offset(-s, 0, s + 1);
		streets();
		things();
		houses();
		surroundings();
		lamps();
	}

	// ---------------------------------------------------------------- the land

	private int known(int gx, int gz) {
		long key = BlockPos.asLong(gx, 0, gz);
		if (!known.containsKey(key)) {
			known.put(key, height.applyAsInt(gx * STEP, gz * STEP));
		}
		return known.get(key);
	}

	/** Whether the land is dry and gentle nearly all around, out to a distance. */
	private boolean room(int x, int z, int out) {
		double middle = land(x, z);
		int bad = 0;
		for (int i = 0; i < 12; i++) {
			double angle = i * Math.PI / 6, before = middle;
			for (int far = out / 3; far <= out; far += out / 3) {
				double land = land(x + Math.cos(angle) * far, z + Math.sin(angle) * far);
				if (wet(land) || Math.abs(land - before) > out * 0.13) {
					bad++;
				}
				before = land;
			}
		}
		return bad <= 6;
	}

	private double land(double x, double z) {
		double fx = x / STEP, fz = z / STEP;
		int gx = (int) Math.floor(fx), gz = (int) Math.floor(fz);
		fx -= gx;
		fz -= gz;
		return (known(gx, gz) * (1 - fx) + known(gx + 1, gz) * fx) * (1 - fz) + (known(gx, gz + 1) * (1 - fx) + known(gx + 1, gz + 1) * fx) * fz;
	}

	/** How deep the water may be where something still gets built. */
	private int wade() {
		return form == Form.STILT ? 5 : 2;
	}

	private boolean wet(double land) {
		return land < sea - wade();
	}

	private static int column(int dx, int dz) {
		return (dx + HALF) * WIDE + dz + HALF;
	}

	private int at(int x, int z) {
		int dx = x - centre.getX(), dz = z - centre.getZ();
		return Math.abs(dx) > HALF || Math.abs(dz) > HALF ? -1 : column(dx, dz);
	}

	private byte use(int x, int z) {
		int at = at(x, z);
		return at < 0 ? HOUSE : used[at];
	}

	private void pave(int x, int z, int y) {
		int at = at(x, z);
		if (at >= 0 && used[at] == 0) {
			used[at] = STREET;
			paved.put(BlockPos.asLong(x, 0, z), y);
		}
	}

	private int square(int x, int z) {
		List<Double> heights = new ArrayList<>();
		int r = size.square;
		for (int dx = -r; dx <= r; dx += 3) {
			for (int dz = -r; dz <= r; dz += 3) {
				heights.add(land(x + dx, z + dz));
			}
		}
		Collections.sort(heights);
		return Math.max(sea, (int) Math.round(heights.get(heights.size() / 2)));
	}

	/** Whether the frame of the bell stands on a column. */
	boolean carriesBell(int x, int z) {
		return z == bell.getZ() && Math.abs(x - bell.getX()) <= 1;
	}

	/** Whether there is a higher place to step up to, so that half a step goes here. */
	boolean climbs(int x, int z, int y) {
		return use(x, z) == STREET && Direction.Plane.HORIZONTAL.stream()
			.anyMatch(to -> paved.getOrDefault(BlockPos.asLong(x + to.getStepX(), 0, z + to.getStepZ()), y) == y + 1);
	}

	// ---------------------------------------------------------------- streets

	private void streets() {
		int r = size.square;
		double phase = random.nextDouble() * 6;
		for (int dx = -r - 2; dx <= r + 2; dx++) {
			for (int dz = -r - 2; dz <= r + 2; dz++) {
				double edge = r + 0.9 * Math.sin(Math.atan2(dz, dx) * 5 + phase);
				if (Math.hypot(dx, dz) <= edge) {
					pave(centre.getX() + dx, centre.getZ() + dz, centre.getY());
				}
			}
		}
		record Way(Direction to, double hard) {
		}
		List<Way> ways = new ArrayList<>();
		for (Direction to : Direction.Plane.HORIZONTAL) {
			double hard = random.nextDouble() * 3, before = centre.getY();
			for (int far = r + 8; far <= r + 40; far += 8) {
				double land = land(centre.getX() + to.getStepX() * far, centre.getZ() + to.getStepZ() * far);
				hard += Math.abs(land - before) + (wet(land) ? 25 : 0);
				before = land;
			}
			ways.add(new Way(to, hard));
		}
		ways.sort(Comparator.comparingDouble(Way::hard));
		for (Way way : ways.subList(0, size.streets)) {
			Street street = walk(centre.getX() + way.to.getStepX() * (r - 1.0), centre.getZ() + way.to.getStepZ() * (r - 1.0), centre.getY(), way.to, size.length, size.half);
			if (street != null) {
				streets.add(street);
			}
		}
		if (size == Size.TOWN) {
			for (Street main : List.copyOf(streets)) {
				if (main.points.size() > 40) {
					Point from = main.points.get(30 + random.nextInt(6));
					Direction to = random.nextBoolean() ? main.out.getClockWise() : main.out.getCounterClockWise();
					Street side = walk(from.x, from.z, from.y, to, 34, 2.5);
					if (side != null) {
						streets.add(side);
					}
				}
			}
		} else if (size == Size.CITY) {
			// Side streets to both sides, and again further out.
			for (Street main : List.copyOf(streets)) {
				for (int at = 26 + random.nextInt(5); at < main.points.size() - 8; at += 30 + random.nextInt(5)) {
					Point from = main.points.get(at);
					for (Direction to : new Direction[] {main.out.getClockWise(), main.out.getCounterClockWise()}) {
						Street side = walk(from.x, from.z, from.y, to, 40, 2.5);
						if (side != null) {
							streets.add(side);
						}
					}
				}
			}
		}
		List<End> steep = new ArrayList<>();
		for (Street street : streets) {
			Point last = street.points.getLast();
			if (street.water) {
				BlockPos origin = BlockPos.containing(last.x + street.out.getStepX(), 0, last.z + street.out.getStepZ()).atY(sea);
				Design design = new Design(Kind.DOCK, Trade.NONE, style, next());
				Rotation rotation = rotation(street.out.getOpposite());
				Rect rect = rect(design, origin, rotation, false);
				if (free(rect, 0, STREET)) {
					add(design, origin, rotation, false, rect, HOUSE);
				}
			} else {
				// Where roads have a choice of streets, none has to start at the foot of a cliff.
				boolean cliff = choosy && Math.abs(land(last.x + street.out.getStepX() * 14, last.z + street.out.getStepZ() * 14) - last.y) > 8;
				(cliff ? steep : ends).add(new End((int) Math.floor(last.x), (int) Math.floor(last.z), street.out));
			}
		}
		if (ends.isEmpty()) {
			ends.addAll(steep);
		}
	}

	private @Nullable Street walk(double x, double z, int from, Direction out, int length, double half) {
		Street street = new Street(out, half);
		double main = Math.atan2(out.getStepZ(), out.getStepX()), angle = main, y = from, phase = random.nextDouble() * 6.3, bend = 0.15 + random.nextDouble() * 0.25;
		int start = 9;
		for (int i = 0; i < length + size.square; i++) {
			double best = Double.MAX_VALUE, turn = angle, wish = main + bend * Math.sin(i / 14.0 + phase);
			for (double a = angle - 0.1; a < angle + 0.15; a += 0.1) {
				double ahead = land(x + Math.cos(a) * 9, z + Math.sin(a) * 9);
				double cost = Math.abs(ahead - y) + Math.abs(a - wish) * 7 + (Math.abs(a - main) > 0.55 ? 50 : 0) + (wet(ahead) ? 6 : 0);
				if (cost < best) {
					best = cost;
					turn = a;
				}
			}
			angle = turn;
			x += Math.cos(angle);
			z += Math.sin(angle);
			double ground = land(x, z);
			if (wet(ground)) {
				street.water = true;
				break;
			}
			ground = Math.max(sea, ground);
			y += Math.clamp(ground - y, -0.5, 0.5);
			if (Math.abs(ground - y) > 5 || Math.hypot(x - centre.getX(), z - centre.getZ()) > radius - 4) {
				break;
			}
			if (i > start + 4) {
				// Not into another street.
				int ax = (int) Math.floor(x + Math.cos(angle) * 6), az = (int) Math.floor(z + Math.sin(angle) * 6);
				if (use(ax, az) != 0) {
					break;
				}
			}
			street.points.add(new Point(x, z, (int) Math.round(y)));
		}
		if (street.points.size() < 14) {
			return null;
		}
		Long2IntOpenHashMap cells = new Long2IntOpenHashMap();
		Long2IntOpenHashMap near = new Long2IntOpenHashMap();
		near.defaultReturnValue(Integer.MAX_VALUE);
		for (Point p : street.points) {
			int reach = (int) Math.ceil(half);
			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					int cx = (int) Math.floor(p.x) + dx, cz = (int) Math.floor(p.z) + dz;
					int away = (int) (100 * Math.hypot(cx + 0.5 - p.x, cz + 0.5 - p.z));
					long key = BlockPos.asLong(cx, 0, cz);
					if (away <= half * 100 && away < near.get(key)) {
						near.put(key, away);
						cells.put(key, p.y);
					}
				}
			}
		}
		cells.forEach((key, height) -> pave(BlockPos.getX(key), BlockPos.getZ(key), height));
		street.built[0] = street.built[1] = start;
		return street;
	}

	// ---------------------------------------------------------------- buildings

	private long next() {
		return seed * 31 + 7919L * ++drawn;
	}

	static Rotation rotation(Direction front) {
		return switch (front) {
			case EAST -> Rotation.CLOCKWISE_90;
			case SOUTH -> Rotation.CLOCKWISE_180;
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	private static Rect rect(Design design, BlockPos origin, Rotation rotation, boolean mirrored) {
		int[] b = Buildings.get(design).bounds();
		BlockPos one = HousePlan.turn(new BlockPos(b[0], 0, b[2]), rotation, mirrored), two = HousePlan.turn(new BlockPos(b[3], 0, b[5]), rotation, mirrored);
		return new Rect(origin.getX() + Math.min(one.getX(), two.getX()), origin.getZ() + Math.min(one.getZ(), two.getZ()),
			origin.getX() + Math.max(one.getX(), two.getX()), origin.getZ() + Math.max(one.getZ(), two.getZ()));
	}

	/** Whether nothing is there but what may be. */
	private boolean free(Rect r, int margin, byte allowed) {
		for (int x = r.x0 - margin; x <= r.x1 + margin; x++) {
			for (int z = r.z0 - margin; z <= r.z1 + margin; z++) {
				byte use = use(x, z);
				if (use != 0 && use != allowed) {
					return false;
				}
			}
		}
		return inside(r);
	}

	private boolean inside(Rect r) {
		int dx = Math.max(Math.abs(r.x0 - centre.getX()), Math.abs(r.x1 - centre.getX())), dz = Math.max(Math.abs(r.z0 - centre.getZ()), Math.abs(r.z1 - centre.getZ()));
		return Math.max(dx, dz) <= radius + 14 && Math.hypot(dx, dz) <= radius + 22;
	}

	private void add(Design design, BlockPos origin, Rotation rotation, boolean mirrored, Rect r, byte use) {
		parts.add(new Part(design, origin, rotation, mirrored));
		for (int x = r.x0; x <= r.x1; x++) {
			for (int z = r.z0; z <= r.z1; z++) {
				int at = at(x, z);
				if (at >= 0) {
					used[at] = use;
				}
			}
		}
	}

	/** The height for a floor, near one that is wished for, or MIN_VALUE where the land is too rough or too wet. */
	private int floor(Rect r, boolean piles, int wish, int near, int rough) {
		double low = 999, high = -999, sum = 0;
		int n = 0;
		for (int i = 0; i <= 2; i++) {
			for (int j = 0; j <= 2; j++) {
				double land = land(r.x0 + (r.x1 - r.x0) * i / 2.0, r.z0 + (r.z1 - r.z0) * j / 2.0);
				low = Math.min(low, land);
				high = Math.max(high, land);
				sum += land;
				n++;
			}
		}
		if (high - low > rough || low < sea - (piles ? 6 : 2)) {
			return Integer.MIN_VALUE;
		}
		double middle = Math.max(sea, piles ? high : sum / n);
		int floor = (int) Math.round(Math.clamp(middle, wish - near, wish + near));
		return Math.abs(floor - middle) > Math.max(4, rough / 2.0) ? Integer.MIN_VALUE : Math.max(sea, floor);
	}

	/** Plans of houses begin one step above the ground, everything else in it. */
	static int raised(Kind kind) {
		return switch (kind) {
			case SMALL, HOME, LARGE, HALL, CHAPEL, TOWER, BARN, STORE, SCHOOL -> 1;
			default -> 0;
		};
	}

	private void houses() {
		List<Trade> trades = new ArrayList<>(EnumSet.complementOf(EnumSet.of(Trade.NONE, Trade.CLERIC, Trade.FARMER)));
		Collections.shuffle(trades, random);
		if (size.over(Size.HAMLET)) {
			// Every larger place has someone who reads and someone who forges.
			Trade forge = trades.stream().filter(t -> t == Trade.SMITH || t == Trade.TOOLS || t == Trade.WEAPONS).findFirst().orElseThrow();
			trades.remove(forge);
			trades.remove(Trade.LIBRARIAN);
			trades.addAll(0, List.of(Trade.LIBRARIAN, forge));
		}
		trades.addFirst(Trade.FARMER);
		int count = switch (size) {
			case FARMSTEAD -> 2 + random.nextInt(2);
			case HAMLET -> 5 + random.nextInt(2);
			case VILLAGE -> 9 + random.nextInt(4);
			case TOWN -> 17 + random.nextInt(6);
			case CITY -> 32 + random.nextInt(9);
		};
		if (!size.over(Size.HAMLET)) {
			onSquare(Kind.LARGE, trades.remove(1));
		} else {
			onSquare(Kind.HALL, Trade.MAPS);
			onSquare(Kind.CHAPEL, Trade.CLERIC);
			onSquare(Kind.LARGE, Trade.NONE);
		}
		int lane = 0;
		for (int i = 0, trade = 0; i < count; i++) {
			// One in four only lives here.
			Trade work = i % 4 == 2 ? Trade.NONE : trades.get(trade++ % trades.size());
			int dice = random.nextInt(100), small = !size.over(Size.HAMLET) ? 55 : size == Size.VILLAGE ? 38 : 26;
			Kind kind = dice < small ? Kind.SMALL : dice < 84 ? Kind.HOME : Kind.LARGE;
			Design design = design(kind, work);
			boolean mirrored = random.nextBoolean();
			int lanes = streets.size() * 2;
			boolean built = false;
			for (int tries = 0; tries < lanes * 2 && !built; tries++) {
				int at = lane++ % lanes;
				// On steep land the second round digs in deeper.
				built = alongStreet(design, mirrored, streets.get(at / 2), at % 2, tries < lanes ? 8 : 15);
			}
			if (!built) {
				onSquare(design, mirrored);
			}
		}
		// On a steep coast or a peak nothing may have found room: then dig in deep, right at the square.
		int fewest = size == Size.FARMSTEAD ? 3 : 5;
		for (int i = 0; i < 8 && parts.stream().filter(p -> LIVED_IN.contains(p.design().kind())).count() < fewest; i++) {
			onSquare(design(Kind.SMALL, i % 3 == 2 ? Trade.NONE : trades.get(i % trades.size())), random.nextBoolean(), 26);
		}
	}

	private Design design(Kind kind, Trade trade) {
		long seed = next();
		return new Design(kind, trade, VillageStyles.guest(style, new Random(seed).nextDouble()), seed);
	}

	private boolean alongStreet(Design design, boolean mirrored, Street street, int side, int rough) {
		Direction d = street.out, n = side == 0 ? d.getClockWise() : d.getCounterClockWise();
		Rotation rotation = rotation(n.getOpposite());
		Rect r = rect(design, BlockPos.ZERO, rotation, mirrored);
		// The same box, measured along the street and away from it.
		double a0 = Math.min(along(r.x0, r.z0, d), along(r.x1, r.z1, d)), a1 = Math.max(along(r.x0, r.z0, d), along(r.x1, r.z1, d));
		double n0 = Math.min(along(r.x0, r.z0, n), along(r.x1, r.z1, n));
		double half = (a1 - a0) / 2;
		boolean piles = !Buildings.get(design).piles.isEmpty();
		int gap = 2 + random.nextInt(3) / 2;
		for (int i = street.built[side]; i < street.points.size(); i += 2) {
			Point p = street.points.get(i);
			double middle = along(p.x, p.z, d), edge = -1e9;
			for (Point q : street.points) {
				if (Math.abs(along(q.x, q.z, d) - middle) <= half + 1) {
					edge = Math.max(edge, along(q.x, q.z, n));
				}
			}
			int oa = (int) Math.round(middle - (a0 + a1) / 2), on = (int) Math.round(edge + street.half + gap - n0);
			BlockPos origin = new BlockPos(d.getStepX() * oa + n.getStepX() * on, 0, d.getStepZ() * oa + n.getStepZ() * on);
			Rect box = rect(design, origin, rotation, mirrored);
			if (!free(box, 1, (byte) 0)) {
				continue;
			}
			int floor = floor(box, piles, p.y, 2, rough);
			if (floor == Integer.MIN_VALUE) {
				continue;
			}
			add(design, origin.atY(floor + raised(design.kind())), rotation, mirrored, box, HOUSE);
			path(design, origin.atY(floor), rotation, mirrored, n.getOpposite());
			int next = i;
			while (next < street.points.size() && along(street.points.get(next).x, street.points.get(next).z, d) < middle + half + 1) {
				next++;
			}
			street.built[side] = next + random.nextInt(4);
			return true;
		}
		return false;
	}

	private static double along(double x, double z, Direction d) {
		return x * d.getStepX() + z * d.getStepZ();
	}

	/** The large buildings look onto the square. */
	private void onSquare(Kind kind, Trade trade) {
		onSquare(design(kind, trade), random.nextBoolean());
	}

	private void onSquare(Design design, boolean mirrored) {
		onSquare(design, mirrored, 11);
	}

	/** @param rough how much the land under the building may go up and down */
	private void onSquare(Design design, boolean mirrored, int rough) {
		List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
		Collections.shuffle(sides, random);
		// Best where no street leaves.
		sides.sort(Comparator.comparingInt(side -> streets.stream().anyMatch(s -> s.out == side) ? 1 : 0));
		boolean piles = !Buildings.get(design).piles.isEmpty();
		for (int shift : new int[] {0, 4, -4, 8, -8, 12, -12, 16, -16}) {
			for (Direction n : sides) {
				Rotation rotation = rotation(n.getOpposite());
				Rect r = rect(design, BlockPos.ZERO, rotation, mirrored);
				Direction d = n.getClockWise();
				double a = (along(r.x0, r.z0, d) + along(r.x1, r.z1, d)) / 2, n0 = Math.min(along(r.x0, r.z0, n), along(r.x1, r.z1, n));
				int oa = (int) Math.round(along(centre.getX(), centre.getZ(), d) + shift - a), on = (int) Math.round(along(centre.getX(), centre.getZ(), n) + size.square + 3 - n0);
				BlockPos origin = new BlockPos(d.getStepX() * oa + n.getStepX() * on, 0, d.getStepZ() * oa + n.getStepZ() * on);
				Rect box = rect(design, origin, rotation, mirrored);
				if (free(box, 1, (byte) 0)) {
					int floor = floor(box, piles, centre.getY(), 2, rough);
					if (floor != Integer.MIN_VALUE) {
						add(design, origin.atY(floor + raised(design.kind())), rotation, mirrored, box, HOUSE);
						path(design, origin.atY(floor), rotation, mirrored, n.getOpposite());
						return;
					}
				}
			}
		}
	}

	/** From a front door to the street. */
	private void path(Design design, BlockPos ground, Rotation rotation, boolean mirrored, Direction to) {
		HousePlan plan = Buildings.get(design);
		int[] b = plan.bounds();
		int door = plan.blocks().entrySet().stream().filter(e -> e.getValue().getBlock() instanceof DoorBlock)
			.min(Comparator.comparingInt(e -> e.getKey().getZ() * 100 + e.getKey().getY())).map(e -> e.getKey().getX()).orElse((b[0] + b[3]) / 2);
		BlockPos start = ground.offset(HousePlan.turn(new BlockPos(door, 0, b[2] - 1), rotation, mirrored));
		int far = 0;
		while (far < 14 && use(start.getX() + to.getStepX() * far, start.getZ() + to.getStepZ() * far) == 0) {
			far++;
		}
		BlockPos end = start.relative(to, far);
		if (use(end.getX(), end.getZ()) != STREET) {
			return;
		}
		int street = paved.get(BlockPos.asLong(end.getX(), 0, end.getZ()));
		for (int i = 0; i < far; i++) {
			BlockPos at = start.relative(to, i);
			pave(at.getX(), at.getZ(), (int) Math.round(ground.getY() + (street - ground.getY()) * (i + 1.0) / (far + 1)));
		}
	}

	// ---------------------------------------------------------------- what stands on the square

	private void things() {
		for (BlockPos spot : new BlockPos[] {stone, bell, golem}) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					used[at(spot.getX() + dx, spot.getZ() + dz)] = THING;
				}
			}
		}
		int s = size.square / 2 - 1;
		onPaving(Kind.WELL, size.over(Size.VILLAGE) ? centre : centre.offset(-s, 0, -s + 1), Direction.NORTH);
		int stalls = !size.over(Size.HAMLET) ? 0 : size == Size.VILLAGE ? 1 + random.nextInt(2) : 3 + random.nextInt(2);
		double turn = random.nextDouble() * 6.3;
		for (int i = 0; i < 12 && stalls > 0; i++) {
			double angle = turn + i * Math.PI / 6;
			BlockPos spot = centre.offset((int) Math.round(Math.cos(angle) * (size.square - 3)), 0, (int) Math.round(Math.sin(angle) * (size.square - 3)));
			Direction in = Direction.getApproximateNearest(-Math.cos(angle), 0, -Math.sin(angle));
			boolean street = streets.stream().anyMatch(way -> along(spot.getX() - centre.getX(), spot.getZ() - centre.getZ(), way.out) > 0
				&& Math.abs(along(spot.getX() - centre.getX(), spot.getZ() - centre.getZ(), way.out.getClockWise())) < 4);
			if (!street && onPaving(Kind.STALL, spot, in)) {
				stalls--;
			}
		}
	}

	private boolean onPaving(Kind kind, BlockPos middle, Direction front) {
		Design design = new Design(kind, Trade.NONE, style, next());
		Rotation rotation = rotation(front);
		Rect r = rect(design, BlockPos.ZERO, rotation, false);
		BlockPos origin = middle.offset(-(r.x0 + r.x1) / 2, 0, -(r.z0 + r.z1) / 2);
		Rect box = rect(design, origin, rotation, false);
		for (int x = box.x0; x <= box.x1; x++) {
			for (int z = box.z0; z <= box.z1; z++) {
				if (use(x, z) != STREET) {
					return false;
				}
			}
		}
		add(design, origin.atY(centre.getY()), rotation, false, box, THING);
		return true;
	}

	// ---------------------------------------------------------------- around the houses

	private void surroundings() {
		if (size.over(Size.HAMLET) || form == Form.JAPAN || form == Form.CHINA) {
			for (Street street : streets.subList(0, Math.min(streets.size(), size.over(Size.VILLAGE) ? 4 : 1))) {
				gate(street);
			}
		}
		if (size != Size.FARMSTEAD || random.nextBoolean()) {
			scatter(Kind.TOUCH, 5);
		}
		if (size == Size.CITY) {
			scatter(Kind.TOUCH, 5);
			scatter(Kind.TOWER, 6);
		}
		if (size.over(Size.VILLAGE) || size == Size.VILLAGE && random.nextInt(10) < 5) {
			scatter(Kind.TOWER, 6);
		}
		int fields = size == Size.FARMSTEAD ? 2 : size == Size.CITY ? 5 + random.nextInt(3) : size == Size.HAMLET ? 1 + random.nextInt(2) : size == Size.VILLAGE ? 2 + random.nextInt(2) : 3 + random.nextInt(3);
		int pens = !size.over(Size.HAMLET) ? 1 : 1 + random.nextInt(2);
		for (int i = 0; i < Math.max(fields, pens); i++) {
			if (i < fields) {
				scatter(Kind.FIELD, 4);
			}
			if (i < pens) {
				scatter(Kind.PEN, 4);
			}
			if (i == 0 && size.over(Size.HAMLET) || i == 2 && size == Size.CITY) {
				scatter(Kind.BARN, 5);
			}
		}
	}

	private void gate(Street street) {
		int i = street.points.size() - 5;
		if (street.water || i < 20) {
			return;
		}
		Point p = street.points.get(i);
		Design design = new Design(Kind.GATE, Trade.NONE, style, next());
		BlockPos origin = BlockPos.containing(p.x, p.y, p.z);
		Rotation rotation = rotation(street.out);
		Rect box = rect(design, origin, rotation, false);
		if (free(box, 0, STREET)) {
			parts.add(new Part(design, origin, rotation, false));
			// The street goes on under it.
			for (int x = box.x0; x <= box.x1; x++) {
				for (int z = box.z0; z <= box.z1; z++) {
					int at = at(x, z);
					if (at >= 0 && used[at] == 0) {
						used[at] = THING;
					}
				}
			}
		}
	}

	/** Somewhere behind the houses, but close to them. */
	private void scatter(Kind kind, int rough) {
		Design design = design(kind, Trade.NONE);
		boolean piles = !Buildings.get(design).piles.isEmpty();
		for (int tries = 0; tries < 90; tries++) {
			double angle = random.nextDouble() * 2 * Math.PI, far = size.square + 10 + random.nextDouble() * (Math.min(radius, size.square + size.length + 6) - size.square - 10) * (0.4 + tries / 90.0 * 0.6);
			Rotation rotation = Rotation.values()[random.nextInt(4)];
			BlockPos origin = centre.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)).atY(0);
			Rect box = rect(design, origin, rotation, false);
			if (!free(box, 2, (byte) 0) || !near(box)) {
				continue;
			}
			int floor = floor(box, piles, (int) Math.round(land((box.x0 + box.x1) / 2.0, (box.z0 + box.z1) / 2.0)), 3, rough);
			if (floor != Integer.MIN_VALUE) {
				add(design, origin.atY(floor + raised(kind)), rotation, false, box, HOUSE);
				return;
			}
		}
	}

	private boolean near(Rect r) {
		for (int x = r.x0 - 9; x <= r.x1 + 9; x += 3) {
			for (int z = r.z0 - 9; z <= r.z1 + 9; z += 3) {
				if (use(x, z) != 0 && at(x, z) >= 0) {
					return true;
				}
			}
		}
		return false;
	}

	private void lamps() {
		int side = 1;
		for (Street street : streets) {
			for (int i = 9; i < street.points.size(); i += 9) {
				Point p = street.points.get(i);
				for (int tries = 0; tries < 2; tries++) {
					side = -side;
					Direction n = side > 0 ? street.out.getClockWise() : street.out.getCounterClockWise();
					int x = (int) Math.floor(p.x + n.getStepX() * (street.half + 1.7)), z = (int) Math.floor(p.z + n.getStepZ() * (street.half + 1.7));
					if (use(x, z) == 0) {
						Design design = new Design(Kind.LAMP, Trade.NONE, style, seed);
						BlockPos origin = new BlockPos(x, p.y, z);
						add(design, origin, rotation(street.out.getCounterClockWise()), false, new Rect(x, z, x, z), THING);
						break;
					}
				}
			}
		}
	}
}
