package net.livingseasons.halls;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One hall, drawn around its entrance: x and z from there, and y 0 for the top block of the ground. The same house, size and seed always
 * give the same hall, so the world only has to keep those three. Under the entrance lie one to three floors of rooms on a grid, joined
 * by passages, and below the last one the keeper waits.
 */
public final class HallPlan {
	/** Blocks from the middle of one room to the next, and from one floor to the next. */
	static final int CELL = 20, FLOOR = 12;
	/** How deep the first floor lies. */
	static final int DEEP = 2 * FLOOR;
	/** The keeper's room. */
	static final int ARENA = 15, ARENA_HIGH = 13;
	/** The most that a hall can be: how far its size goes. */
	public static final int LARGEST = 10;

	public enum Kind {
		/** Where the stairs from above end. */
		ENTRY,
		GUARDS, PILLARS, TRAPS,
		/** Dials that open the bars of the treasure room, and the wall that shows how they have to stand. */
		DIALS, MURAL,
		/** Stones that light up one after another, and have to be touched in the same order. */
		ECHO,
		TREASURE, SHRINE,
		/** The way down. */
		STAIRS,
		KEEPER
	}

	/** @param x middle, @param y the floor block, @param half from the middle to the last free block, @param high free blocks above the floor */
	public record Room(int index, Kind kind, int x, int y, int z, int half, int high) {
		public BoundingBox inside() {
			return new BoundingBox(x - half, y + 1, z - half, x + half, y + high, z + half);
		}

		BlockPos middle() {
			return new BlockPos(x, y + 1, z);
		}
	}

	/** Bars that a riddle opens, or the keeper's fall. */
	public record Bars(int room, List<BlockPos> blocks) {
	}

	/** Something on the floor that strikes in a beat. */
	public record Trap(int room, BlockPos at, int beat) {
	}

	public final House house;
	public final int size;
	public final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
	/** Like blocks, but y counts from the ground wherever they stand: 0 is its top block. */
	public final Map<BlockPos, BlockState> grounded = new LinkedHashMap<>();
	public final List<Room> rooms = new ArrayList<>();
	public final Map<BlockPos, Direction> coffers = new LinkedHashMap<>();
	/** The coffers that belong to rooms behind bars hold more. */
	public final Set<BlockPos> rich = new HashSet<>();
	public final List<Bars> bars = new ArrayList<>();
	public final List<Trap> traps = new ArrayList<>();
	/** By the room they are in. Dials and echo stones, from left to right. */
	public final Map<Integer, List<BlockPos>> stones = new HashMap<>();
	/** How the dials of a room have to stand, and in which order the stones of the other riddle light up. */
	public final Map<Integer, int[]> answers = new HashMap<>();
	/** Which room a riddle opens. */
	public final Map<Integer, Integer> opens = new HashMap<>();
	/** Room to room, for tests and the way through. */
	public final List<int[]> ways = new ArrayList<>();
	private final HallStyle style;
	private final RandomSource random;

	public HallPlan(House house, int size, long seed) {
		this.house = house;
		this.size = Math.clamp(size, 0, LARGEST);
		random = RandomSource.create(seed);
		style = new HallStyle(house, random);
		draw();
	}

	public Room keeper() {
		return rooms.getLast();
	}

	// ---------------------------------------------------------------- where everything is

	private record Cell(int x, int z) {
		Cell next(Direction d) {
			return new Cell(x + d.getStepX(), z + d.getStepZ());
		}
	}

	private void draw() {
		int floors = house == House.CLOSED ? 2 : size >= 7 ? 3 : size >= 3 ? 2 : 1;
		int many = house == House.CLOSED ? 10 : Math.min(11, 7 + size / 3);
		Cell at = new Cell(0, 0);
		List<int[]> wells = new ArrayList<>();
		List<Runnable> after = new ArrayList<>();
		for (int f = 0; f < floors; f++) {
			int y = -DEEP - f * FLOOR;
			at = floor(f, y, at, many, after);
			wells.add(new int[]{at.x * CELL, y, at.z * CELL});
		}
		// The keeper's room, away from the stairs that lead down to it.
		int[] last = wells.getLast();
		int y = last[1] - 2 * FLOOR;
		Direction to = Direction.Plane.HORIZONTAL.getRandomDirection(random);
		Room landing = new Room(rooms.size(), Kind.SHRINE, last[0], y, last[2], 5, 7);
		rooms.add(landing);
		Room keeper = new Room(rooms.size(), Kind.KEEPER, last[0] + to.getStepX() * 30, y, last[2] + to.getStepZ() * 30, ARENA, ARENA_HIGH);
		rooms.add(keeper);
		ways.add(new int[]{landing.index, keeper.index});
		for (Room room : rooms) {
			shell(room);
		}
		for (int[] way : ways) {
			passage(rooms.get(way[0]), rooms.get(way[1]));
		}
		for (Room room : rooms) {
			floorOf(room);
		}
		after.forEach(Runnable::run);
		for (Room room : rooms) {
			furnish(room);
		}
		stairs(0, 0, 0, 2);
		for (int i = 0; i < wells.size(); i++) {
			int[] w = wells.get(i);
			stairs(w[0], w[1], w[2], i == wells.size() - 1 ? 2 : 1);
		}
		new HallGate(this, style, random).draw();
	}

	/** The rooms of one floor. Gives the cell with the stairs down. */
	private Cell floor(int f, int y, Cell from, int many, List<Runnable> after) {
		Map<Cell, Cell> parent = new LinkedHashMap<>();
		Map<Cell, Integer> far = new HashMap<>();
		List<Cell> open = new ArrayList<>();
		parent.put(from, from);
		far.put(from, 0);
		open.add(from);
		int reach = 2;
		while (parent.size() < many && !open.isEmpty()) {
			// Mostly goes on from the newest room, so that there are long ways as well as branches.
			Cell c = open.get(random.nextFloat() < 0.55f ? open.size() - 1 : random.nextInt(open.size()));
			List<Direction> ways = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
			Collections.shuffle(ways, new java.util.Random(random.nextLong()));
			Cell next = null;
			for (Direction d : ways) {
				Cell n = c.next(d);
				if (!parent.containsKey(n) && Math.abs(n.x) <= reach && Math.abs(n.z) <= reach) {
					next = n;
					break;
				}
			}
			if (next == null) {
				open.remove(c);
				continue;
			}
			parent.put(next, c);
			far.put(next, far.get(c) + 1);
			open.add(next);
		}
		List<Cell> cells = new ArrayList<>(parent.keySet());
		Set<Cell> inner = new HashSet<>(parent.values());
		Cell down = cells.stream().max(java.util.Comparator.comparingInt((Cell c) -> far.get(c) * 100 + cells.indexOf(c))).orElse(from);
		// Rooms with one door only can be locked.
		List<Cell> ends = new ArrayList<>(cells.stream().filter(c -> !inner.contains(c) && !c.equals(down)).toList());
		Collections.shuffle(ends, new java.util.Random(random.nextLong()));
		Map<Cell, Kind> kinds = new HashMap<>();
		kinds.put(from, Kind.ENTRY);
		kinds.put(down, Kind.STAIRS);
		Cell locked = ends.isEmpty() ? null : ends.removeFirst();
		List<Cell> rest = new ArrayList<>(cells.stream().filter(c -> !kinds.containsKey(c) && !c.equals(locked)).toList());
		Collections.shuffle(rest, new java.util.Random(random.nextLong()));
		boolean dials = (f + (int) (random.nextInt(2))) % 2 == 0;
		Cell riddle = null;
		if (locked != null) {
			kinds.put(locked, Kind.TREASURE);
			riddle = rest.isEmpty() ? null : rest.removeFirst();
			if (riddle != null) {
				kinds.put(riddle, dials ? Kind.DIALS : Kind.ECHO);
			}
			if (dials && !rest.isEmpty()) {
				kinds.put(rest.removeFirst(), Kind.MURAL);
			}
		}
		Kind[] usual = {Kind.GUARDS, Kind.TRAPS, Kind.PILLARS, Kind.GUARDS, Kind.SHRINE, Kind.TRAPS, Kind.GUARDS, Kind.PILLARS};
		for (int i = 0; i < rest.size(); i++) {
			kinds.put(rest.get(i), usual[i % usual.length]);
		}
		Map<Cell, Room> made = new HashMap<>();
		for (Cell c : cells) {
			Kind kind = kinds.get(c);
			int half = switch (kind) {
				case ENTRY, STAIRS, PILLARS -> 7;
				case TREASURE, SHRINE -> 5;
				default -> 6 + random.nextInt(2);
			};
			Room room = new Room(rooms.size(), kind, c.x * CELL, y, c.z * CELL, half, kind == Kind.TREASURE ? 5 : 6 + random.nextInt(3));
			rooms.add(room);
			made.put(c, room);
		}
		for (Cell c : cells) {
			if (!c.equals(from)) {
				ways.add(new int[]{made.get(parent.get(c)).index, made.get(c).index});
			}
		}
		// One way around, so that nobody has to walk everything twice.
		for (Cell c : cells) {
			Cell n = c.next(random.nextBoolean() ? Direction.EAST : Direction.SOUTH);
			if (made.containsKey(n) && !n.equals(locked) && !c.equals(locked) && !parent.get(n).equals(c) && !parent.get(c).equals(n)) {
				ways.add(new int[]{made.get(c).index, made.get(n).index});
				break;
			}
		}
		if (locked != null) {
			Room treasure = made.get(locked), before = made.get(parent.get(locked));
			after.add(() -> lock(treasure, before));
			if (riddle != null) {
				opens.put(made.get(riddle).index, treasure.index);
				int[] answer = new int[4];
				for (int i = 0; i < 4; i++) {
					answer[i] = random.nextInt(4);
				}
				if (!dials) {
					answer = new int[4 + Math.min(2, size / 4)];
					for (int i = 0; i < answer.length; i++) {
						answer[i] = random.nextInt(4);
					}
				} else if (answer[0] == 0 && answer[1] == 0 && answer[2] == 0 && answer[3] == 0) {
					answer[2] = 3; // that is how they stand at first
				}
				answers.put(made.get(riddle).index, answer);
			}
		}
		return down;
	}

	// ---------------------------------------------------------------- building

	void set(int x, int y, int z, BlockState state) {
		blocks.put(new BlockPos(x, y, z), state);
	}

	void set(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
	}

	void onGround(int x, int y, int z, BlockState state) {
		grounded.put(new BlockPos(x, y, z), state);
	}

	BlockState get(int x, int y, int z) {
		return blocks.get(new BlockPos(x, y, z));
	}

	boolean isAir(int x, int y, int z) {
		BlockState s = get(x, y, z);
		return s != null && s.isAir();
	}

	/** Walls, floor and ceiling two blocks thick, so that no water comes in, and air inside. */
	private void shell(Room r) {
		int out = r.half + 2;
		for (int x = -out; x <= out; x++) {
			for (int z = -out; z <= out; z++) {
				int edge = Math.max(Math.abs(x), Math.abs(z));
				boolean cut = r.kind == Kind.KEEPER && Math.abs(x) + Math.abs(z) > r.half * 1.5;
				if (r.kind == Kind.KEEPER && Math.abs(x) + Math.abs(z) > r.half * 1.5 + 3) {
					continue;
				}
				for (int y = -1; y <= r.high + 2; y++) {
					boolean free = edge <= r.half && !cut && y > 0 && y <= r.high;
					// Ceilings are vaulted: lower along the walls.
					if (free && y > r.high - (edge == r.half ? 2 : edge == r.half - 1 ? 1 : 0)) {
						free = false;
					}
					if (free) {
						set(r.x + x, r.y + y, r.z + z, Blocks.AIR);
					} else if (get(r.x + x, r.y + y, r.z + z) == null) {
						set(r.x + x, r.y + y, r.z + z, y == 0 ? style.floor(r.x + x, r.z + z) : style.wall(y));
					}
				}
			}
		}
	}

	private void floorOf(Room r) {
		for (int x = -r.half; x <= r.half; x++) {
			for (int z = -r.half; z <= r.half; z++) {
				if (isAir(r.x + x, r.y + 1, r.z + z)) {
					int edge = Math.max(Math.abs(x), Math.abs(z));
					set(r.x + x, r.y, r.z + z, edge == r.half || edge == r.half - 3 && r.kind != Kind.TRAPS ? style.trim() : style.floor(r.x + x, r.z + z));
				}
			}
		}
	}

	/** Three wide and four high, with an arch at each end and a light in the middle. */
	private void passage(Room a, Room b) {
		int dx = Integer.signum(b.x - a.x), dz = Integer.signum(b.z - a.z), long_ = Math.abs(b.x - a.x) + Math.abs(b.z - a.z);
		for (int i = a.half; i <= long_ - b.half; i++) {
			for (int s = -3; s <= 3; s++) {
				for (int y = -1; y <= 6; y++) {
					int x = a.x + dx * i + dz * s, z = a.z + dz * i + dx * s;
					boolean free = Math.abs(s) <= 1 && y > 0 && y <= (s == 0 ? 4 : 3);
					if (free) {
						set(x, a.y + y, z, Blocks.AIR);
					} else if (get(x, a.y + y, z) == null) {
						set(x, a.y + y, z, y == 0 ? style.floor(x, z) : style.wall(y));
					}
				}
			}
		}
		for (int end : new int[]{a.half + 1, long_ - b.half - 1}) {
			for (int s = -2; s <= 2; s += 4) {
				for (int y = 1; y <= 4; y++) {
					set(a.x + dx * end + dz * s, a.y + y, a.z + dz * end + dx * s, style.pillar());
				}
			}
		}
		int mid = long_ / 2;
		if (long_ - a.half - b.half > 4) {
			style.hangLight(this, a.x + dx * mid, a.y + 4, a.z + dz * mid);
		}
	}

	/** Bars in the way to a treasure. */
	private void lock(Room treasure, Room before) {
		int dx = Integer.signum(before.x - treasure.x), dz = Integer.signum(before.z - treasure.z), i = treasure.half + 1;
		List<BlockPos> all = new ArrayList<>();
		for (int s = -1; s <= 1; s++) {
			for (int y = 1; y <= (s == 0 ? 4 : 3); y++) {
				BlockPos p = new BlockPos(treasure.x + dx * i + dz * s, treasure.y + y, treasure.z + dz * i + dx * s);
				set(p.getX(), p.getY(), p.getZ(), HallBlocks.bars(house, dx != 0));
				all.add(p);
			}
		}
		bars.add(new Bars(treasure.index, List.copyOf(all)));
	}

	/** The stairs go around a pillar, clockwise, with a landing in each corner. They begin in the northwest. */
	private void stairs(int cx, int y, int cz, int turns) {
		int down = turns * FLOOR;
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				int edge = Math.max(Math.abs(x), Math.abs(z));
				for (int d = 0; d < down; d++) {
					BlockState now = get(cx + x, y - d, cz + z);
					if (edge == 4) {
						if (now == null) {
							set(cx + x, y - d, cz + z, style.wall(d));
						}
					} else if (edge <= 1) {
						set(cx + x, y - d, cz + z, edge == 0 || Math.abs(x) + Math.abs(z) == 2 ? style.pillar() : style.wall(d));
					} else {
						set(cx + x, y - d, cz + z, Blocks.AIR);
					}
				}
			}
		}
		for (int t = 0; t < turns * 4; t++) {
			int top = y - 3 * t;
			Direction go = Direction.from2DDataValue(Math.floorMod(3 + t, 4)); // east, south, west, north
			Direction side = go.getClockWise();
			// The corner that this flight begins in: against the way it goes, and on the outer side.
			for (int a = 2; a <= 3; a++) {
				for (int b = 2; b <= 3; b++) {
					int x = -go.getStepX() * a - side.getStepX() * b, z = -go.getStepZ() * a - side.getStepZ() * b;
					set(cx + x, top, cz + z, style.trim());
					if (t > 0) {
						set(cx + x, top - 1, cz + z, style.wall(0));
					}
				}
			}
			for (int k = 0; k < 3; k++) {
				for (int b = 2; b <= 3; b++) {
					int along = k - 1, x = go.getStepX() * along - side.getStepX() * b, z = go.getStepZ() * along - side.getStepZ() * b;
					set(cx + x, top - k, cz + z, style.stairs(go.getOpposite(), false));
					set(cx + x, top - k - 1, cz + z, style.stairs(go, true));
				}
			}
			if (t % 2 == 1) {
				// A light in the pillar.
				set(cx - side.getStepX(), top - 1 + 2, cz - side.getStepZ(), style.glow());
			}
		}
		// A low wall around the hole, open where the stairs begin.
		if (y < 0) {
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) == 4 && !(x <= -1 && z == -4) && !(z <= -2 && x == -4)) {
						set(cx + x, y + 1, cz + z, style.rail());
					}
				}
			}
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					set(cx + x, y + 1, cz + z, x == 0 && z == 0 ? style.pillar() : style.slab(false));
				}
			}
			set(cx, y + 2, cz, style.brazier());
		}
	}

	private void furnish(Room r) {
		style.dress(this, r);
		int h = r.half;
		switch (r.kind) {
			case PILLARS -> {
				for (int x = -1; x <= 1; x += 2) {
					for (int z = -1; z <= 1; z += 2) {
						style.column(this, r.x + x * 4, r.y + 1, r.z + z * 4, r.high);
					}
				}
				coffer(r, r.x + (random.nextBoolean() ? h : -h), r.z + random.nextInt(5) - 2 + (random.nextBoolean() ? 4 : -4), false);
			}
			case GUARDS -> {
				if (random.nextFloat() < 0.7f) {
					coffer(r, r.x + random.nextInt(5) - 2 + (random.nextBoolean() ? 4 : -4), r.z + (random.nextBoolean() ? h : -h), false);
				}
			}
			case TRAPS -> {
				// Three rows that strike one after another, with a safe tile here and there.
				int turn = random.nextInt(2);
				for (int a = -h; a <= h; a++) {
					for (int row = -1; row <= 1; row++) {
						for (int w = 0; w < 2; w++) {
							int b = row * 4 + w;
							if (Math.floorMod(a * 5 + row * 3 + (int) (style.seed & 7), 6) == 0) {
								continue;
							}
							int x = r.x + (turn == 0 ? a : b), z = r.z + (turn == 0 ? b : a);
							set(x, r.y, z, HallBlocks.vent(house));
							traps.add(new Trap(r.index, new BlockPos(x, r.y + 1, z), row + 1));
						}
					}
				}
				coffer(r, r.x + (random.nextBoolean() ? 4 : -4), r.z + (random.nextBoolean() ? h : -h), false);
			}
			case DIALS, ECHO -> {
				List<BlockPos> all = new ArrayList<>();
				for (int i = 0; i < 4; i++) {
					int x = r.kind == Kind.DIALS ? -3 + 2 * i : i % 2 == 0 ? -3 : 3, z = r.kind == Kind.DIALS ? 0 : i / 2 == 0 ? -3 : 3;
					set(r.x + x, r.y + 1, r.z + z, style.pillar());
					BlockPos p = new BlockPos(r.x + x, r.y + 2, r.z + z);
					set(p.getX(), p.getY(), p.getZ(), HallBlocks.dial(r.kind == Kind.DIALS ? 0 : i, false));
					all.add(p);
				}
				stones.put(r.index, List.copyOf(all));
			}
			case MURAL -> {
				// On the wall, in the same order as the dials.
				Room riddle = rooms.stream().filter(o -> o.kind == Kind.DIALS && o.y == r.y).findFirst().orElse(null);
				if (riddle != null) {
					int side = random.nextBoolean() ? 1 : -1;
					int up = get(r.x, r.y + 2, r.z + side * (h + 1)).isAir() ? 5 : 3; // above the doorway if there is one
					for (int i = 0; i < 4; i++) {
						// Seen from inside the room, the first is on the left.
						int x = r.x + (-3 + 2 * i) * -side, z = r.z + side * (h + 1);
						for (int y = 1; y <= 4; y++) {
							set(x, r.y + y, z, style.wall(y));
							set(x + 1, r.y + y, z, style.trim());
							set(x - 1, r.y + y, z, style.trim());
						}
						set(x, r.y + up, z, HallBlocks.mural(answers.get(riddle.index)[i]));
					}
					for (int s = -1; s <= 1; s++) {
						for (int y = 1; y <= (s == 0 ? 4 : 3); y++) {
							if (doorway(r, side)) {
								set(r.x + s, r.y + y, r.z + side * (h + 1), Blocks.AIR);
							}
						}
					}
				}
			}
			case TREASURE -> {
				// On the side away from the bars.
				List<BlockPos> bar = bars.stream().filter(b -> b.room == r.index).findFirst().map(Bars::blocks).orElse(List.of());
				int dx = 0, dz = 1;
				if (!bar.isEmpty()) {
					dx = -Integer.signum(Math.abs(bar.getFirst().getX() - r.x) > h ? bar.getFirst().getX() - r.x : 0);
					dz = dx != 0 ? 0 : -Integer.signum(bar.getFirst().getZ() - r.z);
				}
				for (int s = -2; s <= 2; s += 2) {
					int x = r.x + dx * (h - 1) + dz * s, z = r.z + dz * (h - 1) + dx * s;
					set(x, r.y + 1, z, style.trim());
					coffers.put(new BlockPos(x, r.y + 2, z), Direction.getNearest(-dx, 0, -dz, Direction.NORTH));
					rich.add(new BlockPos(x, r.y + 2, z));
				}
				style.hoard(this, r);
			}
			case SHRINE -> style.shrine(this, r);
			case KEEPER -> style.throne(this, r);
			default -> {
			}
		}
		for (Map.Entry<BlockPos, Direction> c : coffers.entrySet()) {
			BlockPos p = c.getKey();
			set(p.getX(), p.getY(), p.getZ(), HallBlocks.coffer(house, c.getValue()));
		}
	}

	private boolean doorway(Room r, int side) {
		for (int[] way : ways) {
			Room o = way[0] == r.index ? rooms.get(way[1]) : way[1] == r.index ? rooms.get(way[0]) : null;
			if (o != null && o.x == r.x && Integer.signum(o.z - r.z) == side) {
				return true;
			}
		}
		return false;
	}

	/** Against a wall, looking into the room. */
	private void coffer(Room r, int x, int z, boolean good) {
		if (!isAir(x, r.y + 1, z)) {
			return;
		}
		Direction look = Math.abs(x - r.x) >= r.half ? x > r.x ? Direction.WEST : Direction.EAST : z > r.z ? Direction.NORTH : Direction.SOUTH;
		coffers.put(new BlockPos(x, r.y + 1, z), look);
	}

	/** What the whole hall takes up. */
	public BoundingBox box() {
		int[] b = {0, 0, 0, 0, 0, 0};
		for (BlockPos p : blocks.keySet()) {
			b[0] = Math.min(b[0], p.getX());
			b[1] = Math.min(b[1], p.getY());
			b[2] = Math.min(b[2], p.getZ());
			b[3] = Math.max(b[3], p.getX());
			b[4] = Math.max(b[4], p.getY());
			b[5] = Math.max(b[5], p.getZ());
		}
		return new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]);
	}

	/** The blocks of each chunk, for a hall that stands here. */
	public Map<Long, List<BlockPos>> byChunk(BlockPos at) {
		Map<Long, List<BlockPos>> out = new HashMap<>();
		for (BlockPos p : blocks.keySet()) {
			out.computeIfAbsent(net.minecraft.world.level.ChunkPos.pack(at.getX() + p.getX() >> 4, at.getZ() + p.getZ() >> 4), k -> new ArrayList<>()).add(p);
		}
		return out;
	}
}
