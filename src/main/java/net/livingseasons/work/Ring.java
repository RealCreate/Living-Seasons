package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.people.Step;
import net.livingseasons.worldgen.villages.VillageBuilder;
import net.livingseasons.worldgen.villages.WallStyle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * The shape of a wall around the border of a village: where every block of it goes. It lies right outside the border, so that no building
 * is ever in its way, and follows the land up and down. Everything comes from a few numbers, so only these are saved: the same numbers
 * always give the same wall, and where two of them share a line they are alike.
 *
 * <p>Columns are counted along each side, and outward from the border: 1 is a lane for the stairs, 2 and 3 the walk on top, 4 the outer face.
 */
final class Ring {
	/** What a village can have around it. */
	enum Kind implements StringRepresentable {
		FENCE(Step.HAMLET, 0, 0, 4, 150, Items.OAK_FENCE), LOGS(Step.VILLAGE, 1, 4, 4, 400, Items.SPRUCE_LOG), STONE(Step.TOWN, 2, 5, 5, 900, Items.STONE_BRICKS), TOWERS(Step.CITY, 2, 5, 5, 1200, Items.CHISELED_STONE_BRICKS);

		static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
		/** How large a village has to be for it. */
		final Step from;
		/** How good its best builder has to be, from 0 to 3. */
		final int rank;
		/** How high one walks on it over the ground, or 0 if one doesn't. */
		final int high;
		/** How high its gates are. */
		final int open;
		/** How much its gates endure. */
		final int strength;
		final Item icon;

		Kind(Step from, int rank, int high, int open, int strength, Item icon) {
			this.from = from;
			this.rank = rank;
			this.high = high;
			this.open = open;
			this.strength = strength;
			this.icon = icon;
		}

		boolean isStone() {
			return this == STONE || this == TOWERS;
		}

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	/** @param at the column in its middle */
	record Gate(int side, int at) {
		static final Codec<Gate> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.intRange(0, 3).fieldOf("side").forGetter(Gate::side),
			Codec.INT.fieldOf("at").forGetter(Gate::at)
		).apply(i, Gate::new));
	}

	enum Type {
		RUN, CORNER, GATE, TOWER
	}

	/** What builders put up in one go. For a corner the side says which one. */
	record Piece(Type type, int side, int from, int to) {
	}

	/** @param down whether it goes on downward until it stands on something, or through the water to its bed */
	record Part(BlockPos pos, BlockState state, boolean down) {
	}

	static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	/** Half of the free way through a gate, without the middle, and half of the whole gatehouse. */
	static final int HALF = 3, HOUSE = 5;
	/** The deck of a watchtower is so far above the ground. */
	static final int LOOKOUT = 6;
	/** So close to a corner there is no gate, because its stairs need room. */
	private static final int CORNER = 20;
	/** Level ground right behind a gate, and the longest steps up to it. */
	private static final int LANDING = 3, STEPS = 8, ROWS = LANDING + STEPS * 2, WIDE = HALF * 2 + 1;
	private static final int LAND = 0, WATER = 1, BLOCKED = 2;

	static final Codec<Ring> CODEC = RecordCodecBuilder.create(i -> i.group(
		Kind.CODEC.fieldOf("kind").forGetter(r -> r.kind),
		Codec.STRING.fieldOf("style").forGetter(r -> r.style),
		BoundingBox.CODEC.fieldOf("border").forGetter(r -> r.border),
		Gate.CODEC.listOf().fieldOf("gates").forGetter(r -> r.gates),
		Codec.INT_STREAM.fieldOf("ground").forGetter(r -> IntStream.of(r.ground)),
		Codec.INT_STREAM.optionalFieldOf("ways", IntStream.empty()).forGetter(r -> IntStream.of(r.ways))
	).apply(i, (kind, style, border, gates, ground, ways) -> new Ring(kind, style, border, gates, ground.toArray(), ways.toArray())));

	final Kind kind;
	final String style;
	final BoundingBox border;
	final List<Gate> gates;
	/** The height of the land under every column, and in the end under the four corners: four times that, and what kind of land it is. */
	final int[] ground;
	/** The same for the way to every gate: row by row, first inward and then outward. */
	private final int[] ways;
	private final int[] top;
	final List<Piece> pieces;
	private final WallStyle look;
	private final Map<Integer, List<Part>> drawn = new HashMap<>();
	private @Nullable Map<BlockPos, BlockState> all;

	Ring(Kind kind, String style, BoundingBox border, List<Gate> gates, int[] ground, int[] ways) {
		this.ways = ways;
		this.kind = kind;
		this.style = style;
		this.border = border;
		this.gates = List.copyOf(gates);
		this.ground = ground;
		look = WallStyle.of(style);
		pieces = List.copyOf(cut());
		top = level();
	}

	// ---------------------------------------------------------------- places

	private static int length(BoundingBox border, int side) {
		return side % 2 == 0 ? border.getXSpan() : border.getZSpan();
	}

	int length(int side) {
		return length(border, side);
	}

	private static Direction along(int side) {
		return side % 2 == 0 ? Direction.EAST : Direction.SOUTH;
	}

	/** A block over a side: which column, how far out, and how high. */
	private static BlockPos at(BoundingBox b, int side, int s, int out, int y) {
		return switch (side) {
			case 0 -> new BlockPos(b.minX() + s, y, b.minZ() - out);
			case 1 -> new BlockPos(b.maxX() + out, y, b.minZ() + s);
			case 2 -> new BlockPos(b.minX() + s, y, b.maxZ() + out);
			default -> new BlockPos(b.minX() - out, y, b.minZ() + s);
		};
	}

	BlockPos at(int side, int s, int out, int y) {
		return at(border, side, s, out, y);
	}

	/** The same for a corner, outward both ways. They are counted from northwest, clockwise. */
	static BlockPos corner(BoundingBox b, int c, int u, int v, int y) {
		return new BlockPos(c == 0 || c == 3 ? b.minX() - u : b.maxX() + u, y, c < 2 ? b.minZ() - v : b.maxZ() + v);
	}

	private int index(int side, int s) {
		int i = s;
		for (int k = 0; k < side; k++) {
			i += length(k);
		}
		return i;
	}

	private int cornerIndex(int c) {
		return index(3, length(3)) + c;
	}

	private int land(int index) {
		return ground[index] >> 2;
	}

	private boolean is(int index, int what) {
		return (ground[index] & 3) == what;
	}

	/** The ground before a gate. */
	int floor(Gate gate) {
		int most = Integer.MIN_VALUE;
		for (int k = -HALF; k <= HALF; k++) {
			most = Math.max(most, land(index(gate.side, gate.at + k)));
		}
		return most;
	}

	/** In a gateway: so far out from the middle of the gate. */
	Vec3 before(Gate gate, double out) {
		Vec3 middle = Vec3.atBottomCenterOf(at(gate.side, gate.at, 0, floor(gate) + 1));
		Direction to = SIDES[gate.side];
		return middle.add(to.getStepX() * out, 0, to.getStepZ() * out);
	}

	/** On top of the wall over this column, or null where nobody can stand. */
	@Nullable Vec3 walk(int side, int s) {
		if (kind.high == 0 || s < 0 || s >= length(side) || is(index(side, s), BLOCKED)) {
			return null;
		}
		return Vec3.atBottomCenterOf(at(side, s, 3, top[index(side, s)] + 1));
	}

	/** On the watchtower at one side of a gate, or null where the wall has a walk instead. */
	@Nullable Vec3 perch(Gate gate, int to) {
		return kind != Kind.FENCE ? null : Vec3.atBottomCenterOf(at(gate.side, gate.at + (to > 0 ? 1 : -1) * (HALF + 2), 0, floor(gate) + LOOKOUT + 1));
	}

	/** Out in the open, and not within the wall or on top of it. */
	boolean isOutside(double x, double z) {
		double by = kind == Kind.FENCE ? 2.5 : 4.5;
		return x < border.minX() - by || x > border.maxX() + 1 + by || z < border.minZ() - by || z > border.maxZ() + 1 + by;
	}

	/** The same, but the way through a gate is outside too, as far as its grate. */
	boolean isOutside(Vec3 pos) {
		if (isOutside(pos.x, pos.z)) {
			return true;
		}
		for (Gate gate : gates) {
			Vec3 middle = before(gate, 0);
			Direction to = SIDES[gate.side];
			double out = (pos.x - middle.x) * to.getStepX() + (pos.z - middle.z) * to.getStepZ(), aside = Math.abs((pos.x - middle.x) * to.getStepZ()) + Math.abs((pos.z - middle.z) * to.getStepX());
			if (out > (kind == Kind.FENCE ? 2 : 3) && aside < 3.6 && pos.y < middle.y + kind.open - 0.5) {
				return true;
			}
		}
		return false;
	}

	/** The column of the wall next to a place, or null if it is not beside one: its side and how far along. */
	static int @Nullable [] nearest(BoundingBox b, int x, int z) {
		int[] far = {Math.abs(z - b.minZ()), Math.abs(x - b.maxX()), Math.abs(z - b.maxZ()), Math.abs(x - b.minX())};
		int side = 0;
		for (int i = 1; i < 4; i++) {
			if (far[i] < far[side]) {
				side = i;
			}
		}
		int s = side % 2 == 0 ? x - b.minX() : z - b.minZ();
		return s < 0 || s >= length(b, side) ? null : new int[] {side, s};
	}

	/** Moves a gate as far from the corners as its stairs need. */
	static Gate fit(BoundingBox border, int side, int at) {
		int length = length(border, side), margin = Math.min(CORNER, length / 2 - 1);
		return new Gate(side, Math.clamp(at, margin, length - 1 - margin));
	}

	// ---------------------------------------------------------------- the land

	/** How far out a row of the way to a gate is. */
	private static int row(Kind kind, int row) {
		return row < LANDING + STEPS ? -row : row - LANDING - STEPS + (kind == Kind.FENCE ? 4 : 7);
	}

	/** How far below the gate it is. */
	private static int below(int row) {
		return row < LANDING ? 0 : row < LANDING + STEPS ? row - LANDING + 1 : row - LANDING - STEPS + 1;
	}

	/** Looks at the land before and behind the gates, for the steps up to them. */
	static int[] ways(ServerLevel level, BoundingBox border, Kind kind, List<Gate> gates, List<Ring> known) {
		Map<Long, Integer> before = before(known);
		int[] out = new int[gates.size() * ROWS * WIDE];
		int i = 0;
		for (Gate gate : gates) {
			for (int row = 0; row < ROWS; row++) {
				for (int k = -HALF; k <= HALF; k++) {
					Integer land = look(level, at(border, gate.side, gate.at + k, row(kind, row), 0), before, List.of());
					out[i++] = land == null ? BLOCKED : land;
				}
			}
		}
		return out;
	}

	/** Looks at the land around a border. Where the wall stood before, it remembers what was there. @return null while not all of it can be seen */
	static int @Nullable [] measure(ServerLevel level, BoundingBox border, Kind kind, List<Ring> known) {
		Map<Long, Integer> before = before(known);
		List<BlockPos> roads = net.livingseasons.worldgen.roads.RoadTrips.crossings(level, border);
		int[] out = new int[(border.getXSpan() + border.getZSpan()) * 2 + 4];
		int i = 0;
		for (int side = 0; side < 4; side++) {
			for (int s = 0; s < length(border, side); s++, i++) {
				int most = Integer.MIN_VALUE;
				for (int d : kind == Kind.FENCE ? new int[] {2} : new int[] {3, 4, 2}) {
					Integer one = look(level, at(border, side, s, d, 0), before, roads);
					if (one == null) {
						return null;
					}
					most = join(most, one);
				}
				out[i] = most;
			}
		}
		int wide = kind == Kind.TOWERS ? 7 : 4;
		for (int c = 0; c < 4; c++, i++) {
			int most = Integer.MIN_VALUE;
			for (int u = 1; u <= wide; u++) {
				for (int v = 1; v <= wide; v++) {
					Integer one = look(level, corner(border, c, u, v, 0), before, roads);
					if (one == null) {
						return null;
					}
					most = join(most, one);
				}
			}
			// A corner has to be there, whatever it stands on.
			out[i] = (most & 3) == BLOCKED ? most & ~3 : most;
		}
		return out;
	}

	/** Where a wall stands already, the land is what it was before that: over its whole width, or it would be in its own way. */
	private static Map<Long, Integer> before(List<Ring> known) {
		Map<Long, Integer> before = new HashMap<>();
		for (Ring ring : known) {
			for (int side = 0; side < 4; side++) {
				for (int s = 0; s < ring.length(side); s++) {
					for (int d = ring.kind == Kind.FENCE ? -2 : 1; d <= (ring.kind == Kind.FENCE ? 3 : 7); d++) {
						remember(before, ring.at(side, s, d, 0), ring.ground[ring.index(side, s)]);
					}
				}
			}
			for (int c = 0; c < 4; c++) {
				for (int u = 1; u <= 7; u++) {
					for (int v = 1; v <= 7; v++) {
						remember(before, corner(ring.border, c, u, v, 0), ring.ground[ring.cornerIndex(c)]);
					}
				}
			}
			for (int i = 0; i < ring.ways.length; i++) {
				Gate gate = ring.gates.get(i / (ROWS * WIDE));
				remember(before, ring.at(gate.side, gate.at + i % WIDE - HALF, row(ring.kind, i / WIDE % ROWS), 0), ring.ways[i]);
			}
		}
		return before;
	}
	private static void remember(Map<Long, Integer> before, BlockPos p, int ground) {
		// There was no wall where something was in its way, so one has to look again.
		if ((ground & 3) != BLOCKED) {
			before.put(BlockPos.asLong(p.getX(), 0, p.getZ()), ground);
		}
	}

	/** How many places along a side have no wall, because something is in its way. */
	int gaps(int side) {
		return (int) java.util.stream.IntStream.range(0, length(side)).filter(s -> is(index(side, s), BLOCKED)).count();
	}

	private static int join(int a, int b) {
		if (a == Integer.MIN_VALUE) {
			return b;
		}
		int kind = Math.max(a & 3, b & 3);
		return Math.max(a >> 2, b >> 2) << 2 | kind;
	}

	private static @Nullable Integer look(ServerLevel level, BlockPos column, Map<Long, Integer> before, List<BlockPos> roads) {
		Integer known = before.get(BlockPos.asLong(column.getX(), 0, column.getZ()));
		if (known != null) {
			return known;
		}
		if (!level.isLoaded(column)) {
			return null;
		}
		int y = VillageBuilder.ground(level, column.getX(), column.getZ());
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(column.getX(), y, column.getZ());
		if (!level.getFluidState(p).isEmpty()) {
			return y << 2 | WATER;
		}
		// A road may lie on a high dam or on a bridge. A gate stands there all the same.
		for (BlockPos road : roads) {
			if (Math.abs(road.getX() - column.getX()) <= 7 && Math.abs(road.getZ() - column.getZ()) <= 7 && Math.abs(road.getY() - y) <= 2) {
				return y << 2 | LAND;
			}
		}
		// Pavement is fine to stand on. Something that someone has built is not.
		int built = 0;
		while (built < 4 && !level.getBlockState(p).isAir() && !net.livingseasons.worldgen.villages.Blueprint.isLand(level, p)) {
			built++;
			p.move(Direction.DOWN);
		}
		return y << 2 | (built > 2 || level.getBlockState(p).isAir() ? BLOCKED : LAND);
	}

	/** Dry and even enough for a gate: how much the land goes up and down there, or a lot if it is no good. */
	static int uneven(int[] ground, BoundingBox border, Gate gate) {
		int from = 0;
		for (int side = 0; side < gate.side; side++) {
			from += length(border, side);
		}
		int least = Integer.MAX_VALUE, most = Integer.MIN_VALUE;
		for (int k = -HOUSE - 1; k <= HOUSE + 1; k++) {
			int s = gate.at + k;
			if (s < 0 || s >= length(border, gate.side) || (ground[from + s] & 3) != LAND) {
				return 100;
			}
			least = Math.min(least, ground[from + s] >> 2);
			most = Math.max(most, ground[from + s] >> 2);
		}
		return most - least;
	}

	// ---------------------------------------------------------------- pieces

	private List<Piece> cut() {
		List<Piece> out = new ArrayList<>();
		gates.forEach(g -> out.add(new Piece(Type.GATE, g.side, g.at - HOUSE, g.at + HOUSE)));
		for (int side = 0; side < 4; side++) {
			int length = length(side), here = side, first = side % 2 == 0 ? border.minX() : border.minZ();
			boolean[] taken = new boolean[length];
			for (Gate g : gates) {
				for (int s = g.at - HOUSE; g.side == side && s <= g.at + HOUSE; s++) {
					taken[s] = true;
				}
			}
			for (int s = 0; kind == Kind.TOWERS && s < length; s++) {
				int at = s;
				if (Math.floorMod(first + s, 48) == 24 && s >= 14 && s < length - 14 && gates.stream().noneMatch(g -> g.side == here && Math.abs(g.at - at) < 24)) {
					out.add(new Piece(Type.TOWER, side, s - 3, s + 3));
					java.util.Arrays.fill(taken, s - 3, s + 4, true);
				}
			}
			int from = -1;
			for (int s = 0; s <= length; s++) {
				boolean end = s == length || taken[s];
				if (from >= 0 && (end || Math.floorMod(first + s, 8) == 0)) {
					out.add(new Piece(Type.RUN, side, from, s - 1));
					from = -1;
				}
				if (!end && from < 0) {
					from = s;
				}
			}
			out.add(new Piece(Type.CORNER, side, 0, 0));
		}
		return out;
	}

	/** How high one walks on top of every column: over the highest land around, and never more than half a step up from one to the next. */
	private int[] level() {
		int n = ground.length;
		int[] round = new int[n];
		int k = 0;
		round[k++] = cornerIndex(0);
		for (int s = 0; s < length(0); s++) {
			round[k++] = index(0, s);
		}
		round[k++] = cornerIndex(1);
		for (int s = 0; s < length(1); s++) {
			round[k++] = index(1, s);
		}
		round[k++] = cornerIndex(2);
		for (int s = length(2) - 1; s >= 0; s--) {
			round[k++] = index(2, s);
		}
		round[k++] = cornerIndex(3);
		for (int s = length(3) - 1; s >= 0; s--) {
			round[k++] = index(3, s);
		}
		int[] twice = new int[n];
		for (int i = 0; i < n; i++) {
			int most = Integer.MIN_VALUE / 4;
			for (int near = -2; near <= 2; near++) {
				int j = round[Math.floorMod(i + near, n)];
				if (!is(j, BLOCKED)) {
					most = Math.max(most, land(j) + kind.high);
				}
			}
			twice[round[i]] = most * 2;
		}
		List<int[]> flat = new ArrayList<>();
		for (Piece piece : pieces) {
			if (piece.type == Type.GATE || piece.type == Type.TOWER) {
				int[] cells = IntStream.rangeClosed(piece.from, piece.to).map(s -> index(piece.side, s)).toArray();
				flat.add(cells);
				if (piece.type == Type.GATE) {
					int least = (floor(new Gate(piece.side, (piece.from + piece.to) / 2)) + kind.open + 1) * 2;
					for (int cell : cells) {
						twice[cell] = Math.max(twice[cell], least);
					}
				}
			}
		}
		for (int again = 0; again < 4; again++) {
			for (int i = 0; i < 2 * n; i++) {
				int here = round[i % n], last = round[Math.floorMod(i - 1, n)];
				twice[here] = Math.max(twice[here], twice[last] - 1);
			}
			for (int i = 2 * n; i > 0; i--) {
				int here = round[(i - 1) % n], last = round[i % n];
				twice[here] = Math.max(twice[here], twice[last] - 1);
			}
			for (int[] cells : flat) {
				int most = IntStream.of(cells).map(c -> twice[c]).max().orElse(0);
				for (int cell : cells) {
					twice[cell] = most + (most & 1);
				}
			}
		}
		int[] out = new int[n];
		for (int i = 0; i < n; i++) {
			out[i] = twice[i] + 1 >> 1;
		}
		return out;
	}

	// ---------------------------------------------------------------- drawing

	/** The blocks of a piece, from the ground up. */
	List<Part> parts(int piece) {
		return drawn.computeIfAbsent(piece, i -> {
			Sketch sketch = new Sketch();
			sketch.draw(pieces.get(i));
			List<Part> out = new ArrayList<>(sketch.parts.values());
			// What hangs on something or stands on it comes last.
			out.sort(java.util.Comparator.comparingInt((Part p) -> p.state.isAir() ? 0 : p.state.is(Blocks.LANTERN) || p.state.is(net.minecraft.tags.BlockTags.BANNERS) ? 2 : 1).thenComparingInt(p -> p.pos.getY()));
			return List.copyOf(out);
		});
	}

	/** Every block of it that is not only empty. */
	Map<BlockPos, BlockState> all() {
		if (all == null) {
			all = new HashMap<>();
			for (int i = 0; i < pieces.size(); i++) {
				for (Part part : parts(i)) {
					if (!part.state.isAir()) {
						all.put(part.pos, part.state);
					}
				}
			}
		}
		return all;
	}

	private final class Sketch {
		final Map<BlockPos, Part> parts = new LinkedHashMap<>();
		private final boolean stone = kind.isStone();

		private void set(BlockPos pos, BlockState state) {
			parts.put(pos, new Part(pos, state, false));
		}

		private void clear(BlockPos pos, int from, int to) {
			for (int y = from; y <= to; y++) {
				if (!parts.containsKey(pos.atY(y))) {
					set(pos.atY(y), Blocks.AIR.defaultBlockState());
				}
			}
		}

		private BlockState solid(BlockPos pos) {
			return stone ? look.rock(pos) : look.log(Direction.Axis.Y);
		}

		/** From the ground, or from the bed of the water, up to here. */
		private void column(BlockPos pos, int land, boolean wet, boolean pillar, int to) {
			int from = land + 1;
			if (wet && !pillar) {
				BlockState grate = (stone ? Blocks.IRON_BARS.defaultBlockState() : look.fence()).setValue(BlockStateProperties.WATERLOGGED, true);
				parts.put(pos.atY(land), new Part(pos.atY(land), grate, true));
			} else {
				BlockPos foot = pos.atY(from);
				parts.put(foot, new Part(foot, solid(foot), true));
			}
			for (int y = wet && !pillar ? from : from + 1; y <= to; y++) {
				set(pos.atY(y), solid(pos.atY(y)));
			}
		}

		private BlockState lantern(boolean hangs) {
			return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hangs);
		}

		void draw(Piece piece) {
			switch (piece.type) {
				case RUN -> {
					for (int s = piece.from; s <= piece.to; s++) {
						run(piece.side, s);
					}
				}
				case CORNER -> {
					if (kind == Kind.TOWERS) {
						tower(cornerIndex(piece.side), true, (u, v, y) -> corner(border, piece.side, u, v, y), piece.side == 0 || piece.side == 3 ? Direction.WEST : Direction.EAST, piece.side < 2 ? Direction.NORTH : Direction.SOUTH);
					} else {
						bend(piece.side);
					}
				}
				case GATE -> gate(new Gate(piece.side, (piece.from + piece.to) / 2));
				case TOWER -> tower(index(piece.side, piece.from + 3), false, (u, v, y) -> at(piece.side, piece.from + u - 1, v, y), along(piece.side), SIDES[piece.side]);
			}
		}

		// --- One column of the wall ---

		private void run(int side, int s) {
			int i = index(side, s);
			if (is(i, BLOCKED)) {
				return;
			}
			int way = (side % 2 == 0 ? border.minX() : border.minZ()) + s;
			if (kind == Kind.FENCE) {
				int near = land(i);
				for (int k = -1; k <= 1; k += 2) {
					if (s + k >= 0 && s + k < length(side) && !is(index(side, s + k), BLOCKED)) {
						near = Math.max(near, land(index(side, s + k)));
					}
				}
				rail(at(side, s, 2, 0), land(i), is(i, WATER), Math.min(near, land(i) + 6) + 2, Math.floorMod(way, 5) == 0, Math.floorMod(way, 15) == 0);
				return;
			}
			for (int d = 2; d <= (stone && Math.floorMod(way, 8) == 0 ? 5 : 4); d++) {
				slice(at(side, s, d, 0), i, d, way, SIDES[side]);
			}
		}

		/** A simple fence: rails between posts. */
		private void rail(BlockPos pos, int land, boolean wet, int to, boolean post, boolean light) {
			if (post) {
				for (int y = land + 2; y <= to; y++) {
					set(pos.atY(y), look.log(Direction.Axis.Y));
				}
				parts.put(pos.atY(land + 1), new Part(pos.atY(land + 1), look.log(Direction.Axis.Y), true));
				if (light) {
					set(pos.atY(to + 1), lantern(false));
				}
				return;
			}
			if (wet) {
				parts.put(pos.atY(land), new Part(pos.atY(land), look.fence().setValue(BlockStateProperties.WATERLOGGED, true), true));
			}
			for (int y = land + 1; y <= to; y++) {
				set(pos.atY(y), look.fence());
			}
		}

		/** What stands so far out. The way counts the columns, for everything that comes again and again. */
		private void slice(BlockPos pos, int i, int d, int way, Direction out) {
			int walk = top[i], land = land(i);
			boolean wet = is(i, WATER), pillar = Math.floorMod(way, 6) == 0;
			if (d == 4) {
				column(pos, land, wet, pillar, walk + 1);
				if (stone ? Math.floorMod(way, 4) < 2 : Math.floorMod(way, 2) == 0) {
					set(pos.atY(walk + 2), solid(pos.atY(walk + 2)));
				} else if (Math.floorMod(way, 8) == 3) {
					set(pos.atY(walk + 2), lantern(false));
				}
			} else if (d == 5) {
				column(pos, land, wet, true, walk - 1);
				set(pos.atY(walk), look.stairs(true, out.getOpposite(), false));
			} else if (stone) {
				if (d == 3) {
					column(pos, land, wet, pillar, walk);
				} else {
					set(pos.atY(walk), look.rock(pos.atY(walk)));
					set(pos.atY(walk - 1), look.stairs(true, out, true));
				}
				clear(pos, walk + 1, walk + 3);
			} else {
				if (d == 2 && Math.floorMod(way, 4) == 0) {
					column(pos, land, wet, true, walk - 1);
				}
				set(pos.atY(walk), look.planks());
				clear(pos, walk + 1, walk + 3);
			}
		}

		/** Where two sides meet. */
		private void bend(int c) {
			int i = cornerIndex(c);
			Direction x = c == 0 || c == 3 ? Direction.WEST : Direction.EAST, z = c < 2 ? Direction.NORTH : Direction.SOUTH;
			if (kind == Kind.FENCE) {
				rail(corner(border, c, 2, 2, 0), land(i), is(i, WATER), land(i) + 3, true, true);
				rail(corner(border, c, 1, 2, 0), land(i), is(i, WATER), land(i) + 2, false, false);
				rail(corner(border, c, 2, 1, 0), land(i), is(i, WATER), land(i) + 2, false, false);
				return;
			}
			for (int u = 1; u <= 4; u++) {
				for (int v = 1; v <= 4; v++) {
					int d = Math.max(u, v);
					if (d > 1) {
						BlockPos pos = corner(border, c, u, v, 0);
						slice(pos, i, d, u == 4 && v == 4 ? 0 : u + v, u > v ? x : z);
					}
				}
			}
		}

		// --- Towers ---

		private interface Cell {
			BlockPos at(int u, int v, int y);
		}

		/** Seven by seven, open to the walk on both sides, with a roof on posts. */
		private void tower(int i, boolean corner, Cell cell, Direction x, Direction z) {
			int walk = top[i], land = land(i);
			boolean wet = is(i, WATER);
			for (int u = 1; u <= 7; u++) {
				for (int v = 1; v <= 7; v++) {
					BlockPos pos = cell.at(u, v, 0);
					boolean edge = u == 1 || u == 7 || v == 1 || v == 7;
					if (edge) {
						column(pos, land, wet, true, walk);
					} else {
						set(pos.atY(walk), look.rock(pos.atY(walk)));
					}
					boolean parapet = v == 7 || u == 1 && v >= 4 || (corner ? u == 7 || v == 1 && u >= 4 : u == 7 && v >= 4);
					if (parapet) {
						set(pos.atY(walk + 1), look.rock(pos.atY(walk + 1)));
						if ((u + v) % 2 == 0) {
							set(pos.atY(walk + 2), look.rock(pos.atY(walk + 2)));
						}
					}
					if ((u == 1 || u == 7) && (v == 1 || v == 7)) {
						for (int y = walk + 1; y <= walk + 4; y++) {
							set(pos.atY(y), look.post(Direction.Axis.Y));
						}
					}
					clear(pos, walk + 1, walk + 4);
				}
			}
			for (int j = 0; j <= 4; j++) {
				int y = walk + 4 + j;
				for (int u = j; u <= 8 - j; u++) {
					for (int v = j; v <= 8 - j; v++) {
						boolean onX = u == j || u == 8 - j, onZ = v == j || v == 8 - j;
						if (!onX && !onZ) {
							continue;
						}
						BlockPos pos = cell.at(u, v, y);
						// The stairs go up toward the middle.
						Direction up = onX ? u == j ? x : x.getOpposite() : v == j ? z : z.getOpposite();
						set(pos, onX && onZ ? j == 0 ? look.woodSlab() : look.roof(pos) : look.eaves(up));
					}
				}
			}
			BlockPos light = cell.at(4, 4, walk + 7);
			set(light, lantern(true));
		}

		// --- Gates ---

		private void gate(Gate g) {
			int floor = floor(g), side = g.side, open = kind.open, lintel = floor + open + 1;
			// Steps up to it, where the land is lower.
			for (int i = gates.indexOf(g) * ROWS * WIDE, end = i + ROWS * WIDE; i >= 0 && i < Math.min(end, ways.length); i++) {
				int row = i / WIDE % ROWS, y = floor - below(row);
				if ((ways[i] & 3) != BLOCKED && ways[i] >> 2 < y) {
					ground(at(side, g.at + i % WIDE - HALF, row(kind, row), 0), y);
				}
			}
			Direction out = SIDES[side], along = along(side);
			BlockState pane = (stone ? Walls.PORTCULLIS : Walls.GATE).defaultBlockState().setValue(GateBlock.AXIS, along.getAxis());
			if (kind == Kind.FENCE) {
				for (int k = -HOUSE; k <= HOUSE; k++) {
					int i = index(side, g.at + k);
					BlockPos pos = at(side, g.at + k, 2, 0);
					if (Math.abs(k) > HALF) {
						if (Math.abs(k) == HALF + 1) {
							column(pos, land(i), is(i, WATER), true, lintel);
							set(pos.atY(lintel + 1), lantern(false));
						} else {
							rail(pos, land(i), is(i, WATER), Math.max(land(i), floor) + 2, false, false);
						}
						continue;
					}
					ground(pos, floor);
					for (int y = floor + 1; y <= floor + open; y++) {
						set(pos.atY(y), pane.setValue(GateBlock.TOP, y == floor + open));
					}
					set(pos.atY(lintel), look.log(along.getAxis()));
					for (int d : new int[] {1, 3}) {
						ground(at(side, g.at + k, d, 0), floor);
						clear(at(side, g.at + k, d, 0), floor + 1, floor + open);
					}
				}
				lookout(g, floor, -1);
				lookout(g, floor, 1);
				return;
			}
			int walk = top[index(side, g.at)];
			for (int k = -HOUSE; k <= HOUSE; k++) {
				int i = index(side, g.at + k);
				if (Math.abs(k) > HALF) {
					for (int d = 2; d <= 5; d++) {
						BlockPos pos = at(side, g.at + k, d, 0);
						int to = d <= 3 ? walk : walk + 3;
						column(pos, Math.min(land(i), floor), is(i, WATER), true, to);
						if (d <= 3) {
							clear(pos, walk + 1, walk + 3);
						} else if (Math.abs(k) == HOUSE) {
							set(pos.atY(to + 1), stone ? look.rock(pos.atY(to + 1)) : look.fence());
						} else {
							set(pos.atY(to + 1), d == 5 ? lantern(false) : stone ? look.rockSlab() : look.woodSlab());
						}
					}
					if (Math.abs(k) == HALF + 1) {
						set(at(side, g.at + k, 6, floor + open), look.banner(out));
					}
					continue;
				}
				for (int d = 1; d <= 6; d++) {
					BlockPos pos = at(side, g.at + k, d, 0);
					ground(pos, floor);
					if (d == 3) {
						for (int y = floor + 1; y <= floor + open; y++) {
							set(pos.atY(y), pane.setValue(GateBlock.TOP, y == floor + open));
						}
					} else {
						clear(pos, floor + 1, floor + open);
					}
					if (d >= 2 && d <= 4) {
						for (int y = lintel; y <= walk; y++) {
							set(pos.atY(y), y == lintel && !stone ? look.log(along.getAxis()) : y == walk && !stone ? look.planks() : solid(pos.atY(y)));
						}
						if (d == 4) {
							set(pos.atY(walk + 1), solid(pos.atY(walk + 1)));
							if (Math.floorMod(k, 2) == 1) {
								set(pos.atY(walk + 2), solid(pos.atY(walk + 2)));
							}
						} else {
							clear(pos, walk + 1, walk + 3);
						}
					}
				}
			}
			for (int to = -1; to <= 1; to += 2) {
				Direction up = to > 0 ? along : along.getOpposite();
				for (int step = 0; step < 14; step++) {
					int s = g.at + to * (HOUSE + 1 + step), y = floor + 1 + step;
					if (s < 0 || s >= length(side) || is(index(side, s), BLOCKED)) {
						break;
					}
					BlockPos pos = at(side, s, 1, y);
					set(pos, look.stairs(stone, up, false));
					parts.put(pos.below(), new Part(pos.below(), stone ? look.rock(pos.below()) : look.planks(), true));
					clear(pos, y + 1, y + 3);
					if (y >= top[index(side, s)]) {
						break;
					}
				}
			}
		}

		/** A little watchtower on four legs, just inside the fence beside a gate. */
		private void lookout(Gate g, int floor, int to) {
			Direction along = to > 0 ? along(g.side) : along(g.side).getOpposite();
			int deck = floor + LOOKOUT;
			for (int k = HALF + 1; k <= HALF + 3; k++) {
				int i = index(g.side, Math.clamp(g.at + to * k, 0, length(g.side) - 1));
				for (int d = -1; d <= 1; d++) {
					BlockPos pos = at(g.side, g.at + to * k, d, 0);
					boolean leg = k != HALF + 2 && d != 0, ladder = k == HALF + 2 && d == -1;
					if (leg) {
						column(pos, Math.min(land(i), floor), is(i, WATER), true, deck);
						set(pos.atY(deck + 1), look.fence());
						set(pos.atY(deck + 2), look.fence());
					} else if (ladder) {
						for (int y = floor + 1; y <= deck; y++) {
							set(pos.atY(y), Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along));
						}
					} else {
						set(pos.atY(deck), look.planks());
						if (k != HALF + 2 || d != 0) {
							set(pos.atY(deck + 1), look.fence());
						}
					}
					clear(pos, deck + 1, deck + 2);
				}
			}
			for (int k = HALF; k <= HALF + 4; k++) {
				for (int d = -2; d <= 2; d++) {
					BlockPos pos = at(g.side, g.at + to * k, d, deck + 3);
					boolean rim = k == HALF || k == HALF + 4 || d == -2 || d == 2;
					set(pos, rim ? look.woodSlab() : look.planks());
				}
			}
			set(at(g.side, g.at + to * (HALF + 2), 0, deck + 4), look.woodSlab());
		}

		/** Firm ground to walk on, where there is none. */
		private void ground(BlockPos pos, int floor) {
			parts.put(pos.atY(floor), new Part(pos.atY(floor), stone ? look.rock(pos.atY(floor)) : look.planks(), true));
		}
	}

	/** Blocks of the gate itself. */
	List<BlockPos> panes(Gate gate) {
		List<BlockPos> out = new ArrayList<>();
		int floor = floor(gate);
		for (int k = -HALF; k <= HALF; k++) {
			for (int y = floor + 1; y <= floor + kind.open; y++) {
				out.add(at(gate.side, gate.at + k, kind == Kind.FENCE ? 2 : 3, y));
			}
		}
		return out;
	}
}
