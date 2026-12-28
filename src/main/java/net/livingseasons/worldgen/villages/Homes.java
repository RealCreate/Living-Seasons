package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.livingseasons.worldgen.villages.HouseStyle.Mix;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws homes and workshops from dice: how wide and deep, how many floors, with or without a wing, a shed, a porch or a balcony, which way
 * the roof runs, where the chimney stands. So two houses of a village rarely look the same, although they come from one tradition.
 */
class Homes extends HouseArchitect {
	/** What someone does for a living. Each has the block that the game knows the trade by, and things around it. */
	enum Trade {
		NONE("home", null), SMITH("smith", Blocks.BLAST_FURNACE), TOOLS("smith", Blocks.SMITHING_TABLE), WEAPONS("smith", Blocks.GRINDSTONE), BUTCHER("pantry", Blocks.SMOKER),
		FARMER("pantry", Blocks.COMPOSTER), FISHER("pantry", Blocks.BARREL), FLETCHER("workshop", Blocks.FLETCHING_TABLE), LIBRARIAN("study", Blocks.LECTERN),
		MAPS("study", Blocks.CARTOGRAPHY_TABLE), CLERIC("study", Blocks.BREWING_STAND), LEATHER("workshop", Blocks.CAULDRON), MASON("workshop", Blocks.STONECUTTER),
		SHEPHERD("workshop", Blocks.LOOM);

		final String loot;
		final @Nullable Block block;

		Trade(String loot, @Nullable Block block) {
			this.loot = loot;
			this.block = block;
		}

		/** Trades that need air and room, and so have an open shed. */
		boolean shed() {
			return this == SMITH || this == TOOLS || this == WEAPONS || this == MASON || this == LEATHER || this == FLETCHER || this == FISHER;
		}
	}

	/** The inside of a room: its lowest and highest free column, and the height that people stand at. */
	record Room(int x0, int z0, int x1, int z1, int y) {
	}

	final Trade trade;
	/** Places inside that must stay free. */
	final Set<BlockPos> kept = new HashSet<>();

	Homes(HousePlan plan, HouseStyle style, Trade trade) {
		super(plan, style);
		this.trade = trade;
	}

	/** @param size 0 for the smallest homes to 2 for the largest */
	void home(int size) {
		switch (style.form()) {
			case COURTYARD -> {
				if (size == 0) {
					cube();
				} else {
					courtyard(size);
				}
			}
			case PUEBLO -> pueblo(size);
			case ROUND, ICE -> huts(size);
			default -> sloped(size);
		}
	}

	// ---------------------------------------------------------------- houses with sloped roofs

	void sloped(int size) {
		Form form = style.form();
		int w = size == 0 ? 7 + 2 * pick(0, 2) : 9 + 2 * pick(0, 2) + (size == 2 ? 2 * pick(20, 2) : 0), d = size == 0 ? 7 : 7 + 2 * pick(1, 2);
		boolean alongX = chance(2, form.eastern() || form == Form.TURF ? 1 : form == Form.STILT || form == Form.CHALET ? 0.25 : 0.55);
		if (form == Form.TURF) {
			w += 2 + 2 * pick(3, 2);
			d = 7;
		}
		if (!alongX) {
			w = Math.min(w, 9);
			d = Math.max(d, 9);
		}
		boolean two = form != Form.TURF && form != Form.STILT && (size == 2 || size == 1 && chance(4, form == Form.CHALET || form == Form.TIMBER ? 0.75 : form == Form.JAPAN ? 0.25 : 0.45));
		boolean jetty = two && form == Form.TIMBER && chance(5, 0.75);
		boolean balcony = two && form == Form.CHALET;
		Box main = new Box(0, 0, w - 1, d - 1), upper = jetty ? new Box(0, -1, w - 1, d - 1) : main;
		Room ground = new Room(1, 1, w - 2, d - 2, 1), above = two ? new Room(1, jetty ? 0 : 1, w - 2, d - 2, 5) : null, side = null;

		// A wing or a shed on one side.
		boolean left = chance(6, 0.5), shed = trade.shed() && !form.eastern() || form == Form.LOG && chance(7, 0.4) || form == Form.STILT && trade != Trade.NONE;
		boolean wing = shed || size > 0 && chance(8, form == Form.TURF ? 0.3 : form == Form.JAPAN || form == Form.STILT ? 0.35 : 0.55);
		Box extra = null;
		if (wing) {
			int ww = 5 + pick(9, 2), wd = d > 7 && chance(10, 0.6) ? 7 : 5;
			int z0 = Math.min(d - wd, chance(11, 0.35) ? 0 : 1 + pick(12, d - wd + 1));
			extra = left ? new Box(-ww, z0, 0, z0 + wd - 1) : new Box(w - 1, z0, w - 1 + ww, z0 + wd - 1);
		}

		base(main);
		if (extra != null) {
			base(extra);
		}
		storey(main, 1, 3, style.lower(), true);
		if (extra != null) {
			if (shed) {
				open(extra, left);
			} else {
				storey(extra, 1, 3, chance(13, 0.7) ? style.lower() : style.upper(), true);
				side = new Room(extra.x0() + 1, extra.z0() + 1, extra.x1() - 1, extra.z1() - 1, 1);
			}
		}
		if (two) {
			jetty(upper, 4);
			storey(upper, 5, 3, style.upper(), false);
		}
		int eave = two ? 8 : 4;
		Shape shape = switch (form) {
			case JAPAN -> style.roofStairs()[0] == Blocks.BAMBOO_STAIRS && chance(14, 0.6) ? Shape.GABLE : Shape.HIP;
			case CHINA -> chance(14, 0.5) ? Shape.STEPPED : Shape.HIP;
			case PLASTER -> chance(14, 0.45) ? Shape.HIP : Shape.GABLE;
			case STILT -> chance(14, 0.3) ? Shape.HIP : Shape.GABLE;
			case TIMBER, STONE -> chance(14, 0.12) ? Shape.HIP : Shape.GABLE;
			default -> Shape.GABLE;
		};
		roofs.add(new Roof(upper, eave, alongX, true, true, shape));
		if (extra != null) {
			boolean same = alongX || two || chance(15, 0.5);
			roofs.add(same ? new Roof(extra, 4, true, left, !left, shape == Shape.STEPPED ? Shape.GABLE : shape) : new Roof(extra, 4, false, true, true));
		}
		// The door, and what is over it.
		int dx = form == Form.CHINA ? w / 2 : alongX ? 2 + pick(16, w - 4) : chance(17, 0.6) ? w / 2 : 2 + pick(16, w - 4);
		boolean porch = !two && alongX && !form.eastern() && form != Form.STILT && form != Form.TURF && chance(18, 0.6);
		if (porch) {
			dx = Math.clamp(dx, 2, w - 3);
			roofs.add(new Roof(new Box(dx - 1, -2, dx + 1, 2), 4, false, true, false));
		} else if (alongX && size > 0 && !form.eastern() && form != Form.TURF && form != Form.STILT && chance(19, 0.45)) {
			// A gable in the middle of a long roof.
			int gx = w / 2, z = jetty ? -1 : 0;
			roofs.add(new Roof(new Box(gx - 2, z, gx + 2, z + 3), eave, false, true, false));
		}
		roof();
		if (shed) {
			close(left ? 0 : w - 1, extra.z0(), left ? 0 : w - 1, extra.z1(), 5);
		}
		if (porch) {
			close(dx - 2, 0, dx + 2, 0, 5);
			porch(dx - 1, dx + 1, -2, 3);
		}
		if (balcony) {
			balcony(upper);
		}
		if (form == Form.CHINA) {
			columns(w);
		}
		if (side != null) {
			int x = left ? 0 : w - 1, z = extra.z0() + (extra.z1() - extra.z0()) / 2;
			opening(x, 1, z, z);
			keep(x - 1, 1, z);
			keep(x + 1, 1, z);
		} else if (extra != null) {
			// A back door into the shed.
			int x = left ? 0 : w - 1, z = extra.z0() + (extra.z1() - extra.z0()) / 2;
			door(x, 1, z, left ? Direction.WEST : Direction.EAST);
			keep(x - 1, 1, z);
			keep(x + 1, 1, z);
		}
		door(dx, 0, Direction.NORTH);
		keep(dx, 1, 1);
		keep(dx, 1, 2);
		if (!porch && !balcony && !form.eastern() && form != Form.STILT) {
			switch (pick(21, 3)) {
				case 0 -> doorArch(dx, 0);
				case 1 -> canopy(dx);
				default -> lampBy(dx + (dx > w / 2 ? -1 : 1), 2, 0, Direction.NORTH);
			}
		}

		// Warmth: a hearth and a chimney where it gets cold, on the side without a wing.
		boolean cold = form == Form.TURF || form == Form.LOG || form == Form.CHALET || form == Form.STONE || form == Form.TIMBER || form == Form.PLASTER && chance(22, 0.5);
		int cz = d / 2 + (alongX ? 0 : 1);
		if (cold) {
			boolean east = extra != null ? left : chance(23, 0.5);
			int wall = east ? w - 1 : 0, out = east ? w : -1;
			int top = 0;
			for (int in = 0; in <= (alongX ? 0 : 3); in++) {
				top = Math.max(top, roofTop(east ? w - 1 - in : in, cz));
			}
			chimney(out, cz, east ? Direction.EAST : Direction.WEST, top + (alongX ? 2 : 1));
			hearth(wall, cz, east ? Direction.WEST : Direction.EAST);
			keep(east ? wall - 1 : wall + 1, 1, cz);
		}
		if (two) {
			stairs(w, d, dx > w / 2);
		}
		windows(main, 2, extra);
		if (two) {
			windows(upper, 6, null);
		}
		if (side != null) {
			windows(extra, 2, main);
		}
		if (alongX && shape == Shape.GABLE) {
			gable(0, d / 2, Direction.WEST, eave + 1);
			gable(w - 1, d / 2, Direction.EAST, eave + 1);
		} else if (shape == Shape.GABLE) {
			gable(w / 2, upper.z0(), Direction.NORTH, eave + 1);
			gable(w / 2, d - 1, Direction.SOUTH, eave + 1);
		}

		// The rooms.
		int beds = size == 0 ? 2 : size == 1 ? 2 + pick(24, 2) : 3 + pick(24, 2);
		work(shed ? null : side != null ? side : ground, extra, left);
		Room sleep = two ? above : side != null && trade == Trade.NONE ? side : ground;
		int put = 0;
		for (int i = 0; i < beds; i++) {
			put += bed(sleep) || sleep != ground && bed(ground) ? 1 : 0;
		}
		settle(ground, put);
		live(ground);
		if (above != null) {
			rest(above);
		}
		if (side != null && side != sleep) {
			rest(side);
		}

		switch (form) {
			case STILT -> stilts(main, extra, dx, 2 + pick(25, 3));
			case JAPAN -> veranda(main, extra, dx);
			case CHINA -> {
				if (size == 2 || size == 1 && chance(26, 0.35)) {
					forecourt(w, dx);
				}
			}
			default -> {
			}
		}
	}

	/** A roof on posts beside the house, to work under. */
	private void open(Box box, boolean left) {
		for (int x = box.x0() + (left ? 0 : 1); x <= box.x1() - (left ? 1 : 0); x++) {
			for (int z = box.z0(); z <= box.z1(); z++) {
				plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
				for (int y = 1; y <= 3; y++) {
					plan.set(x, y, z, Blocks.AIR);
				}
				boolean outer = x == box.x0() && left || x == box.x1() && !left, edge = z == box.z0() || z == box.z1();
				if (outer && edge) {
					plan.set(x, 1, z, style.foot().at(plan.patch(x, 1, z, 1)));
					plan.set(x, 2, z, style.post());
					plan.set(x, 3, z, style.post());
				}
				if (outer || edge) {
					plan.set(x, 4, z, log(style.beam(), outer && !edge ? Direction.Axis.Z : Direction.Axis.X));
				}
				if (z == box.z1() && !outer) {
					// Boards against the wind at the back.
					for (int y = 1; y <= 3; y++) {
						plan.set(x, y, z, y == 1 ? wall(style.lower(), x, y, z, Direction.Axis.X) : style.planks().defaultBlockState());
					}
				}
			}
		}
	}

	/** Carved boards over a door. */
	private void canopy(int x) {
		for (int side = -1; side <= 1; side++) {
			plan.set(x + side, 3, -1, HousePlan.slab(style.vergeSlab(), true));
			if (side != 0) {
				plan.add(x + side, 2, -1, HousePlan.stair(style.vergeStairs(), Direction.SOUTH, true));
			}
		}
		plan.set(x, 2, -1, Blocks.AIR);
	}

	/** Across the front under the eaves, with flowers on the rail. */
	private void balcony(Box box) {
		for (int x = box.x0(); x <= box.x1(); x++) {
			plan.set(x, 4, -1, HousePlan.slab(style.plankSlab(), true));
			plan.set(x, 5, -1, x % 3 == 1 ? HousePlan.shutter(style.trapdoor(), Direction.SOUTH) : style.fence().defaultBlockState());
			if (x == box.x0() || x == box.x1() || x == (box.x0() + box.x1()) / 2) {
				plan.set(x, 3, -1, HousePlan.stair(style.vergeStairs(), Direction.SOUTH, true));
			}
			if (x % 3 == 1) {
				plan.set(x, 5, -1, style.fence());
				plan.set(x, 6, -1, style.pots()[pick(30 + x, style.pots().length)]);
			}
		}
		int door = (box.x0() + box.x1()) / 2;
		door(door, 5, 0, Direction.NORTH);
		keep(door, 5, 1);
	}

	/** Red columns along the front, with lanterns between them. */
	void columns(int w) {
		for (int x = -1; x <= w; x++) {
			plan.set(x, 0, -1, style.foot().at(plan.patch(x, 0, -1, 1)));
			plan.set(x, 0, -2, HousePlan.slab(style.lintelSlab(), false));
			plan.foot(x, -1);
			plan.foot(x, -2);
		}
		for (int x : new int[] {0, w / 3, w - 1 - w / 3, w - 1}) {
			plan.set(x, 1, -1, style.trim().stripped());
			plan.set(x, 2, -1, style.trim().stripped());
			plan.add(x, 3, -1, log(style.trim().stripped(), Direction.Axis.Y));
		}
	}

	/** Stairs along the back wall up to the next floor. */
	private void stairs(int w, int d, boolean fromLeft) {
		stairs(fromLeft ? 1 : w - 2, d - 2, fromLeft ? 1 : -1, 1, 4);
	}

	/** @param rise how much higher the next floor is */
	void stairs(int x, int z, int step, int y0, int rise) {
		Direction up = step > 0 ? Direction.EAST : Direction.WEST;
		int next = y0 + rise;
		for (int i = 0; i < rise; i++) {
			int at = x + i * step;
			plan.set(at, y0 + i, z, HousePlan.stair(style.plankStairs(), up, false));
			for (int y = y0; y < y0 + i; y++) {
				// A slope below the steps, with free room under it. Furniture stays out of there, it would only be half visible.
				plan.set(at, y, z, style.planks());
				plan.setLast(at, y, z, y == y0 + i - 1 ? HousePlan.stair(style.plankStairs(), up.getOpposite(), true) : Blocks.AIR.defaultBlockState());
			}
			for (int y = y0 + i + 1; y <= next + 1; y++) {
				plan.set(at, y, z, Blocks.AIR);
			}
			keep(at, next, z);
			if (i < rise - 1) {
				// A rail round the hole.
				plan.set(at, next, z - 1, style.fence());
			}
		}
		keep(x, y0, z - 1);
		keep(x + rise * step, next, z);
		keep(x + rise * step, next, z - 1);
	}

	/** Windows in every wall that has room, evenly spread. */
	void windows(Box box, int y, @Nullable Box other) {
		Form form = style.form();
		int high = form == Form.TURF ? 1 : 2;
		boolean dressed = !form.eastern() && form != Form.TURF && form != Form.STILT;
		for (Direction out : Direction.Plane.HORIZONTAL) {
			boolean front = out.getAxis() == Direction.Axis.Z;
			int from = front ? box.x0() : box.z0(), to = front ? box.x1() : box.z1();
			int length = to - from - 1, n = length < 1 ? 0 : Math.max(1, length / (form == Form.TURF || form == Form.STONE ? 4 : 3));
			for (int i = 0; i < n; i++) {
				double middle = from + 1 + (i + 0.5) * length / n;
				int wide = form.eastern() ? 2 : form == Form.TURF ? 1 : 1 + pick(40 + i + out.ordinal() * 7 + y, 2);
				wide = Math.min(wide, length);
				int at = (int) Math.floor(middle - wide / 2.0 + 0.5);
				at = Math.clamp(at, from + 1, to - wide);
				int x = front ? at : out == Direction.WEST ? box.x0() : box.x1(), z = front ? out == Direction.NORTH ? box.z0() : box.z1() : at;
				if (roomFor(x, y, z, out, wide, high, other)) {
					window(x, y, z, out, wide, high, dressed);
				}
			}
		}
	}

	private boolean roomFor(int x, int y, int z, Direction out, int wide, int high, @Nullable Box other) {
		int ax = out.getAxis() == Direction.Axis.Z ? 1 : 0, az = 1 - ax;
		for (int i = 0; i < wide; i++) {
			int wx = x + ax * i, wz = z + az * i, ox = wx + out.getStepX(), oz = wz + out.getStepZ();
			if (other != null && other.has(ox, oz)) {
				return false;
			}
			for (int up = 0; up < high; up++) {
				BlockState wall = plan.get(wx, y + up, wz);
				if (wall == null || wall.isAir() || !wall.isSolidRender() || !plan.open(ox, y + up, oz)) {
					return false;
				}
				// Not behind stairs or in the back of a hearth.
				if (!plan.open(wx - out.getStepX(), y + up, wz - out.getStepZ())) {
					return false;
				}
			}
			BlockState beside = plan.get(wx + ax, y, wz + az), before = plan.get(wx - ax, y, wz - az);
			if (beside != null && beside.is(style.door()) || before != null && before.is(style.door())) {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------- raised houses

	/** Puts a finished house on posts, with a veranda in front and steps down from it. */
	private void stilts(Box main, @Nullable Box extra, int door, int high) {
		int front = -3;
		for (int x = main.x0() - 1; x <= main.x1() + 1; x++) {
			for (int z = front; z < 0; z++) {
				plan.set(x, 0, z, style.planks());
				boolean rail = z == front || x == main.x0() - 1 || x == main.x1() + 1;
				if (rail && x != door) {
					plan.set(x, 1, z, style.fence());
				}
			}
		}
		// The door's own step is part of the floor now.
		for (int x : new int[] {main.x0() - 1, main.x1() + 1}) {
			for (int y = 1; y <= 2; y++) {
				plan.set(x, y, front, style.fence());
			}
			plan.set(x, 3, front, HousePlan.slab(style.vergeSlab(), false));
		}
		for (int x = main.x0() - 1; x <= main.x1() + 1; x++) {
			plan.set(x, 3, front, HousePlan.slab(style.vergeSlab(), true));
			plan.add(x, 4, -2, HousePlan.slab(style.vergeSlab(), false));
		}
		plan.set(main.x0(), 1, -1, HousePlan.stair(style.plankStairs(), Direction.SOUTH, false));
		plan.add(main.x1(), 1, -1, style.pots()[0].defaultBlockState());
		plan.set(door, 2, front + 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		plan.set(door, 3, front + 1, style.planks());
		plan.raise(high);
		plan.feet.clear();
		for (Box box : extra == null ? new Box[] {main} : new Box[] {main, extra}) {
			for (int x = box.x0(); x <= box.x1(); x++) {
				for (int z = box.z0(); z <= box.z1(); z++) {
					boolean corner = (x == box.x0() || x == box.x1() || x == (box.x0() + box.x1()) / 2) && (z == box.z0() || z == box.z1() || z == (box.z0() + box.z1()) / 2);
					if (corner) {
						pile(x, z, high, style.trim().log());
					}
				}
			}
		}
		for (int x : new int[] {main.x0() - 1, (main.x0() + main.x1()) / 2, main.x1() + 1}) {
			pile(x, front, high, style.fence());
		}
		for (int i = 0; i < high; i++) {
			int z = front - 1 - i, y = high - i;
			for (int x = door; x <= door + (door < main.x1() ? 1 : 0); x++) {
				plan.set(x, y, z, HousePlan.stair(style.plankStairs(), Direction.SOUTH, false));
				if (i == high - 1) {
					plan.set(x, 0, z, style.foot().at(0.5));
					plan.foot(x, z);
				} else {
					plan.set(x, y - 1, z, HousePlan.stair(style.plankStairs(), Direction.NORTH, true));
				}
			}
			plan.remove(door + 1, high + 1, front);
		}
	}

	private void pile(int x, int z, int high, Block post) {
		for (int y = 0; y < high; y++) {
			plan.set(x, y, z, post);
		}
		plan.piles.put(new BlockPos(x, 0, z), post.defaultBlockState());
	}

	/** A low wooden floor all round, one step above the garden, to sit on. */
	void veranda(Box main, @Nullable Box extra, int door) {
		plan.raise(1);
		Box all = main.grow(1);
		for (int x = all.x0(); x <= all.x1(); x++) {
			for (int z = all.z0(); z <= all.z1(); z++) {
				boolean house = main.has(x, z) || extra != null && extra.has(x, z);
				plan.foot(x, z);
				if (house) {
					plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
					continue;
				}
				plan.set(x, 1, z, HousePlan.slab(style.plankSlab(), true));
				boolean corner = (x == all.x0() || x == all.x1()) && (z == all.z0() || z == all.z1());
				if (corner || z == all.z0() && (x == main.x0() + 2 || x == main.x1() - 2) && x != door) {
					for (int y = 2; y <= 3; y++) {
						plan.set(x, y, z, style.fence());
					}
					plan.set(x, 0, z, style.foot().at(0.5));
				}
			}
		}
		if (extra != null) {
			for (int x = extra.x0(); x <= extra.x1(); x++) {
				for (int z = extra.z0(); z <= extra.z1(); z++) {
					plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
				}
			}
		}
		plan.set(door, 0, -2, HousePlan.slab(style.lintelSlab(), false));
		plan.set(door, 1, -2, Blocks.AIR);
		plan.set(door, 0, -3, style.foot().at(0.7));
		plan.foot(door, -2);
		plan.foot(door, -3);
		stoneLantern(door + (door > (main.x0() + main.x1()) / 2 ? -3 : 3), 0, -3);
	}

	void stoneLantern(int x, int y, int z) {
		plan.foot(x, z);
		plan.set(x, y, z, style.foot().at(0.5));
		plan.set(x, y + 1, z, style.chimneyWall());
		plan.set(x, y + 2, z, Blocks.LANTERN);
	}

	/** A walled yard before the house, with a round gate. */
	private void forecourt(int w, int door) {
		int deep = 6, z1 = -2 - deep;
		for (int x = -2; x <= w + 1; x++) {
			for (int z = z1; z <= -3; z++) {
				plan.foot(x, z);
				boolean wall = z == z1 || x == -2 || x == w + 1;
				if (wall) {
					for (int y = 0; y <= 3; y++) {
						plan.set(x, y, z, y == 0 ? style.foot().at(plan.patch(x, 0, z, 1)) : style.upper().at(plan.patch(x, y, z, 3)));
					}
					plan.set(x, 4, z, HousePlan.slab(style.roofSlabs()[0], false));
				} else {
					plan.set(x, 0, z, style.paving().at(plan.patch(x, 0, z, 4)));
					for (int y = 1; y <= 4; y++) {
						plan.add(x, y, z, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		moonGate(door, z1);
		stoneLantern(door > w / 2 ? 1 : w - 2, 0, z1 + 2);
		int tree = door > w / 2 ? w - 1 : 0;
		plan.set(tree, 0, z1 + 2, Blocks.MOSS_BLOCK);
		for (int y = 1; y <= 5; y++) {
			plan.set(tree, y, z1 + 2, Blocks.BAMBOO.defaultBlockState().setValue(BlockStateProperties.BAMBOO_LEAVES,
				y == 5 ? net.minecraft.world.level.block.state.properties.BambooLeaves.LARGE : y == 4 ? net.minecraft.world.level.block.state.properties.BambooLeaves.SMALL
					: net.minecraft.world.level.block.state.properties.BambooLeaves.NONE));
		}
	}

	/** A round opening in a wall to the north, with a little roof of its own. */
	void moonGate(int x, int z) {
		String[] round = {"#sss#", "s...s", "s...s", "s...s", "#sss#"};
		for (int dx = -2; dx <= 2; dx++) {
			plan.foot(x + dx, z);
			for (int row = 0; row < 5; row++) {
				int y = 4 - row;
				char c = round[row].charAt(dx + 2);
				plan.set(x + dx, y, z, c == '.' ? Blocks.AIR.defaultBlockState() : c == 's' ? style.foot().at(0.8) : style.upper().at(0.4));
			}
			plan.set(x + dx, 5, z, style.roof().at(0.3));
			plan.set(x + dx, 6, z, HousePlan.slab(style.roofSlabs()[0], false));
			for (int side : new int[] {-1, 1}) {
				plan.set(x + dx, 5, z + side, HousePlan.stair(style.roofStairs()[0], side < 0 ? Direction.SOUTH : Direction.NORTH, false));
			}
		}
		for (int side : new int[] {-3, 3}) {
			plan.set(x + side, 5, z, HousePlan.stair(style.roofStairs()[0], side < 0 ? Direction.EAST : Direction.WEST, false));
		}
		plan.set(x - 1, 3, z, HousePlan.stair(style.lintel(), Direction.WEST, true));
		plan.set(x + 1, 3, z, HousePlan.stair(style.lintel(), Direction.EAST, true));
		plan.set(x, 0, z, style.foot().at(0.6));
		plan.set(x, 0, z - 1, HousePlan.slab(style.lintelSlab(), false));
		plan.foot(x, z - 1);
	}

	// ---------------------------------------------------------------- flat roofs

	/** One thick-walled room, sometimes under a dome. */
	private void cube() {
		int w = 7 + 2 * pick(0, 2);
		Box box = new Box(0, 0, w - 1, 6);
		base(box);
		plain(box, 1, 4, style.lower());
		flat(box, 5);
		door(w / 2, 0, Direction.NORTH);
		keep(w / 2, 1, 1);
		keep(w / 2, 1, 2);
		if (chance(1, 0.45)) {
			dome(w / 2, 3, 2.6, 6, style.upper());
		} else {
			roofLife(new Box(0, 0, w - 1, 6), 6);
			ladderUp(w, 2, 1, 6);
		}
		if (chance(2, 0.6)) {
			awning(w / 2 + 1, w / 2 + 1, 3, -1, Blocks.WOOL.pick(style.color()), Blocks.WOOL.pick(style.color2()));
		} else {
			lampBy(w / 2 - 1, 2, 0, Direction.NORTH);
		}
		small(box, 2);
		Room room = new Room(1, 1, w - 2, 5, 1);
		work(room, null, false);
		int beds = 0;
		for (int i = 0; i < 1 + pick(3, 2); i++) {
			beds += bed(room) ? 1 : 0;
		}
		settle(room, beds);
		live(room);
	}

	/** Narrow slits, because light is heat. */
	void small(Box box, int y) {
		around(box, (x, z, i, length, out) -> {
			if (i > 1 && i < length - 2 && i % 3 == 2 && plan.open(x + out.getStepX(), y, z + out.getStepZ()) && plan.open(x - out.getStepX(), y, z - out.getStepZ())) {
				BlockState wall = plan.get(x, y, z), next = plan.get(x + 1, 1, z), before = plan.get(x - 1, 1, z);
				boolean door = next != null && next.is(style.door()) || before != null && before.is(style.door());
				if (wall != null && wall.isSolidRender() && !door) {
					plan.set(x, y, z, style.glass());
					if (i % 2 == 0) {
						plan.set(x, y + 1, z, HousePlan.shutter(style.trapdoor(), out).setValue(TrapDoorBlock.OPEN, false).setValue(TrapDoorBlock.HALF, Half.TOP));
					}
				}
			}
		});
	}

	/** Half a ball of brick. */
	void dome(int cx, int cz, double radius, int y0, Mix mix) {
		int r = (int) Math.ceil(radius);
		for (int y = 0; y <= r; y++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					double far = Math.sqrt(dx * dx + dz * dz + y * y * 1.15);
					if (far <= radius + 0.35 && far > radius - 0.85) {
						plan.set(cx + dx, y0 + y, cz + dz, mix.at(plan.patch(dx, y, dz, 3)));
					} else if (far <= radius - 0.85) {
						plan.set(cx + dx, y0 + y, cz + dz, Blocks.AIR);
					}
				}
			}
		}
	}

	/** What people keep and do on a flat roof. */
	private void roofLife(Box box, int y) {
		int x0 = box.x0() + 1, x1 = box.x1() - 1, z0 = box.z0() + 1, z1 = box.z1() - 1;
		boolean left = chance(50 + y, 0.5);
		int sx = left ? x0 : Math.max(x0, x1 - 3), ex = Math.min(x1, sx + 3), ez = Math.min(z1, z1 - 2);
		if (ex - sx >= 2 && z1 - z0 >= 3) {
			// Cloth on poles for shade.
			for (int x : new int[] {sx, ex}) {
				for (int z : new int[] {ez, z1}) {
					plan.set(x, y, z, style.fence());
					plan.set(x, y + 1, z, style.fence());
				}
			}
			for (int x = sx; x <= ex; x++) {
				for (int z = ez; z <= z1; z++) {
					plan.set(x, y + 2, z, HousePlan.slab(Blocks.WOOL_SLAB.pick((x + z & 1) == 0 ? style.color() : style.color2()), false));
				}
			}
			plan.set(sx + 1, y, z1, HousePlan.stair(style.plankStairs(), Direction.SOUTH, false));
		}
		plan.add(left ? x1 : x0, y, z0, Blocks.DECORATED_POT.defaultBlockState());
		plan.add(left ? x1 : x0, y, z0 + 1, style.pots()[pick(51, style.pots().length)].defaultBlockState());
		plan.add(left ? x1 : x0, y, z1, Blocks.HAY_BLOCK.defaultBlockState());
	}

	/** A ladder on the outside of the east wall, x being the column it hangs in. */
	private void ladderUp(int x, int z, int y0, int y1) {
		for (int y = y0; y < y1; y++) {
			plan.set(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
		}
		plan.foot(x, z);
		plan.set(x, 0, z, style.foot().at(0.5));
		plan.set(x - 1, y1, z, Blocks.AIR);
	}

	/** Rooms on two or three sides of a yard with water or a tree, behind one plain wall. A tower lets the wind down into the rooms. */
	void courtyard(int size) {
		int w = 13 + 2 * pick(0, 2), d = 13 + 2 * pick(1, 2);
		boolean third = size == 2, tower = size == 2 || chance(2, 0.5), left = chance(3, 0.5);
		Box all = new Box(0, 0, w - 1, d - 1), back = new Box(0, d - 6, w - 1, d - 1);
		Box side = left ? new Box(0, 0, 5, d - 6) : new Box(w - 6, 0, w - 1, d - 6);
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				plan.foot(x, z);
				plan.set(x, 0, z, style.paving().at(plan.patch(x, 0, z, 4)));
			}
		}
		// The wall towards the street.
		around(all, (x, z, i, length, out) -> {
			for (int y = 0; y <= 4; y++) {
				plan.set(x, y, z, y == 0 ? style.foot().at(plan.patch(x, 0, z, 1)) : style.lower().at(plan.patch(x, y, z, 3)));
			}
			plan.set(x, 5, z, i % 2 == 0 ? style.lower().at(0.2) : HousePlan.slab(style.vergeSlab(), false));
		});
		for (Box box : new Box[] {side, back}) {
			base(box);
			plain(box, 1, 4, style.lower());
			flat(box, 5);
		}
		int gate = left ? w - 5 : 4, cx0 = left ? 6 : 1, cx1 = left ? w - 2 : w - 7, cz0 = 1, cz1 = d - 7;
		// A tall gate with an arch, left open for guests.
		for (int dx = -2; dx <= 2; dx++) {
			for (int y = 1; y <= 6; y++) {
				boolean gap = Math.abs(dx) <= 1 && y <= 3 && !(Math.abs(dx) == 1 && y == 3);
				plan.set(gate + dx, y, 0, gap ? Blocks.AIR.defaultBlockState() : y == 5 && Math.abs(dx) < 2 ? Blocks.DYED_TERRACOTTA.pick(style.color2()).defaultBlockState()
					: style.upper().at(plan.patch(dx, y, 0, 3)));
			}
			plan.set(gate + dx, 7, 0, HousePlan.slab(style.vergeSlab(), false));
		}
		for (int dx = -1; dx <= 1; dx++) {
			plan.set(gate + dx, 0, 0, style.foot().at(0.5));
			plan.set(gate + dx, 0, -1, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
			plan.foot(gate + dx, -1);
		}
		lampBy(gate - 2, 2, 0, Direction.NORTH);
		lampBy(gate + 2, 2, 0, Direction.NORTH);
		// Shade along the rooms at the back.
		for (int x = cx0; x <= cx1; x++) {
			plan.set(x, 4, cz1, HousePlan.slab(style.plankSlab(), true));
			if ((x - cx0) % 3 == 0) {
				for (int y = 1; y <= 3; y++) {
					plan.set(x, y, cz1 - 1, y == 1 ? style.lower().at(0.2) : style.fence().defaultBlockState());
				}
			}
			plan.set(x, 4, cz1 - 1, HousePlan.slab(style.plankSlab(), true));
		}
		// Water, or a tree, in the middle.
		int mx = (cx0 + cx1) / 2, mz = (cz0 + cz1) / 2;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				boolean middle = dx == 0 && dz == 0;
				plan.set(mx + dx, -1, mz + dz, style.foot().at(0.5));
				plan.set(mx + dx, 0, mz + dz, middle || chance(4, 0.6) && (dx == 0 || dz == 0) ? Blocks.WATER.defaultBlockState() : Blocks.DYED_TERRACOTTA.pick(style.color2()).defaultBlockState());
			}
		}
		for (int[] c : new int[][] {{cx0, cz0}, {cx1, cz0}}) {
			if (Math.abs(c[0] - gate) > 1) {
				plan.set(c[0], 0, c[1], Blocks.GRASS_BLOCK);
				plan.set(c[0], 1, c[1], Blocks.FLOWERING_AZALEA);
			}
		}
		// Doors to the yard.
		int door = left ? w - 4 : 3;
		door(door, d - 6, Direction.NORTH);
		plan.set(door, 0, d - 7, style.foot().at(0.5));
		keep(door, 1, d - 5);
		keep(door, 1, d - 4);
		int sx = left ? 5 : w - 6, sz = 3;
		door(sx, 1, sz, left ? Direction.EAST : Direction.WEST);
		plan.set(sx, 0, sz, style.planks());
		keep(left ? sx - 1 : sx + 1, 1, sz);
		// The rooms meet at the back.
		int ox = left ? 3 : w - 4;
		for (int y = 1; y <= 2; y++) {
			plan.set(ox, y, d - 6, Blocks.AIR);
		}
		plan.set(ox, 0, d - 6, style.planks());
		keep(ox, 1, d - 7);
		keep(ox, 1, d - 5);
		small(new Box(0, 0, w - 1, d - 1), 3);
		if (tower) {
			windTower(left ? w - 5 : 0, d - 5, third ? 6 : 4);
		}
		roofLife(side, 6);
		Room big = new Room(1, d - 5, w - 2, d - 2, 1), other = new Room(side.x0() + 1, 1, side.x1() - 1, d - 7, 1);
		work(other, null, false);
		int beds = 0;
		for (int i = 0; i < (size == 2 ? 4 : 2 + pick(5, 2)); i++) {
			beds += bed(big) || bed(other) ? 1 : 0;
		}
		settle(big, beds);
		live(big);
		rest(other);
	}

	/** Catches the wind above the roofs. */
	void windTower(int x0, int z0, int high) {
		Box box = new Box(x0, z0, x0 + 4, z0 + 4);
		for (int y = 6; y < 6 + high + 3; y++) {
			int at = y;
			boolean slits = y >= 6 + high - 1 && y < 6 + high + 2;
			around(box, (x, z, i, length, out) -> plan.set(x, at, z, slits && i % 2 == 1 ? HousePlan.shutter(style.trapdoor(), out) : style.upper().at(plan.patch(x, at, z, 3))));
		}
		int top = 6 + high + 3;
		for (int x = box.x0(); x <= box.x1(); x++) {
			for (int z = box.z0(); z <= box.z1(); z++) {
				plan.set(x, top, z, style.upper().at(0.5));
				boolean corner = (x == box.x0() || x == box.x1()) && (z == box.z0() || z == box.z1());
				if (corner || box.inside(x, z) && x == x0 + 2 && z == z0 + 2) {
					plan.set(x, top + 1, z, corner ? HousePlan.slab(style.vergeSlab(), false) : style.chimneyWall().defaultBlockState());
				}
			}
		}
		for (int x = x0 - 1; x <= x0 + 5; x += 6) {
			beamEnd(x, 6 + high - 2, z0 + 1, Direction.Axis.X);
			beamEnd(x, 6 + high - 2, z0 + 3, Direction.Axis.X);
		}
	}

	/** Rooms stacked in steps, the roof of one being the yard of the next. */
	void pueblo(int size) {
		int w = 9 + 2 * pick(0, 2) + (size == 2 ? 4 : 0), d = size == 0 ? 7 : 9;
		boolean left = chance(1, 0.5);
		Box first = new Box(0, 0, w - 1, d - 1);
		base(first);
		plain(first, 1, 4, style.lower());
		flat(first, 5);
		int sw = 7 + (size == 2 ? 2 : 0);
		Box second = size == 0 ? null : left ? new Box(0, d - 6, sw - 1, d - 1) : new Box(w - sw, d - 6, w - 1, d - 1), third = null;
		beams(first, 4);
		if (second != null) {
			plain(second, 6, 3, style.upper());
			flat(second, 9);
			beams(second, 8);
			if (size == 2) {
				third = left ? new Box(0, d - 5, 4, d - 1) : new Box(w - 5, d - 5, w - 1, d - 1);
				plain(third, 10, 3, style.lower());
				flat(third, 13);
				beams(third, 12);
			}
		}
		int dx = 2 + pick(2, w - 4);
		door(dx, 0, Direction.NORTH);
		keep(dx, 1, 1);
		keep(dx, 1, 2);
		if (chance(3, 0.5)) {
			doorArch(dx, 0);
		} else {
			lampBy(dx > w / 2 ? dx - 1 : dx + 1, 2, 0, Direction.NORTH);
		}
		buttresses(first);
		// Up the outside, as it was done to be able to pull the ladder in.
		int lx = left ? w : -1;
		for (int y = 1; y <= 5; y++) {
			plan.set(lx, y, 2, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, left ? Direction.EAST : Direction.WEST));
		}
		plan.set(left ? w - 1 : 0, 6, 2, Blocks.AIR);
		plan.set(left ? w - 1 : 0, 7, 2, Blocks.AIR);
		plan.set(lx, 0, 2, style.foot().at(0.5));
		plan.foot(lx, 2);
		small(first, 3);
		Room ground = new Room(1, 1, w - 2, d - 2, 1), above = null;
		stairsIn(w, d, left);
		if (second != null) {
			int door = left ? 4 : w - 5;
			door(door, 6, second.z0(), Direction.NORTH);
			small(second, 8);
			above = new Room(second.x0() + 1, second.z0() + 1, second.x1() - 1, second.z1() - 1, 6);
			keep(door, 6, second.z0() + 1);
			if (third != null) {
				int tx = left ? 3 : w - 4;
				// A ladder from the terrace to the topmost one.
				for (int y = 6; y <= 9; y++) {
					plan.set(left ? second.x1() + 1 : second.x0() - 1, y, second.z1() - 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, left ? Direction.EAST : Direction.WEST));
				}
				plan.set(left ? second.x1() : second.x0(), 10, second.z1() - 1, Blocks.AIR);
				plan.set(left ? second.x1() : second.x0(), 11, second.z1() - 1, Blocks.AIR);
				plan.set(third.x0() + (left ? 4 : 0), 10, d - 3, Blocks.AIR);
				plan.set(third.x0() + (left ? 4 : 0), 11, d - 3, Blocks.AIR);
				treasure(left ? 1 : w - 2, 10, d - 2, Direction.NORTH, "home");
				plan.set(tx, 11, second.z0(), Blocks.AIR);
			}
			roofLife(left ? new Box(sw - 1, 0, w - 1, d - 1) : new Box(0, 0, w - sw, d - 1), 6);
		} else {
			roofLife(first, 6);
		}
		oven(left ? -3 : w + 1, 1);
		work(ground, null, false);
		int beds = 0;
		for (int i = 0; i < 1 + size + pick(4, 2); i++) {
			beds += above != null && bed(above) || bed(ground) ? 1 : 0;
		}
		settle(ground, beds);
		live(ground);
		if (above != null) {
			rest(above);
		}
	}

	private void stairsIn(int w, int d, boolean left) {
		if (style.form() != Form.PUEBLO || d < 9) {
			return;
		}
		// Clay steps inside, along the back wall, into the room above.
		int z = d - 2, x = left ? 1 : w - 2, step = left ? 1 : -1;
		for (int i = 0; i < 5; i++) {
			int at = x + i * step;
			plan.set(at, 1 + i, z, HousePlan.stair(style.vergeStairs(), left ? Direction.EAST : Direction.WEST, false));
			for (int y = 1; y < 1 + i; y++) {
				plan.set(at, y, z, style.lower().at(0.5));
			}
			for (int y = 2 + i; y <= 7; y++) {
				plan.set(at, y, z, Blocks.AIR);
			}
			keep(at, 6, z);
		}
		keep(x, 1, z - 1);
		keep(x + 5 * step, 6, z);
		keep(x + 4 * step, 6, z - 1);
	}

	private void beams(Box box, int y) {
		for (int x = box.x0() + 1; x < box.x1(); x += 2) {
			beamEnd(x, y, box.z0() - 1, Direction.Axis.Z);
			if (plan.open(x, y, box.z1() + 1)) {
				beamEnd(x, y, box.z1() + 1, Direction.Axis.Z);
			}
		}
	}

	/** Corners that look like they were shaped by hand. */
	private void buttresses(Box box) {
		for (int cx : new int[] {box.x0(), box.x1()}) {
			for (int side : new int[] {-1, 1}) {
				int z = side < 0 ? box.z0() - 1 : box.z1() + 1;
				int high = 1 + pick(60 + cx + side, 3);
				for (int y = 0; y <= high; y++) {
					plan.set(cx, y, z, style.lower().at(plan.patch(cx, y, z, 3)));
				}
				plan.set(cx, high + 1, z, HousePlan.stair(style.vergeStairs(), side < 0 ? Direction.SOUTH : Direction.NORTH, false));
				plan.foot(cx, z);
			}
		}
	}

	/** A clay oven shaped like a beehive. */
	void oven(int x, int z) {
		for (int dx = 0; dx <= 1; dx++) {
			for (int dz = 0; dz <= 1; dz++) {
				plan.foot(x + dx, z + dz);
				plan.set(x + dx, 0, z + dz, style.foot().at(0.5));
				plan.set(x + dx, 1, z + dz, HousePlan.stair(style.lintel(), dx == 0 ? Direction.EAST : Direction.WEST, false));
			}
		}
		plan.set(x, 1, z, Blocks.FURNACE);
		plan.set(x, 2, z, HousePlan.slab(style.lintelSlab(), false));
		plan.set(x + 1, 1, z + 1, style.foot().at(0.2));
	}

	// ---------------------------------------------------------------- round houses

	record Hut(int x, int z, int r) {
	}

	/** One to three round huts that open towards each other. */
	void huts(int size) {
		int r = size == 0 ? 3 : 4;
		Hut first = new Hut(4, 4, r);
		List<Hut> huts = new ArrayList<>(List.of(first));
		if (size > 0) {
			huts.add(new Hut(4 + 2 * r + 2 + pick(1, 2), 3 + pick(2, 3), 3));
		}
		if (size == 2) {
			huts.add(new Hut(-(r + 3) + 1 - pick(3, 2), 4 + pick(4, 3), 3));
		}
		for (Hut hut : huts) {
			hut(hut, hut == first ? 3 : 2 + pick(hut.x + 9, 2));
		}
		// A low wall ties the huts together.
		for (int i = 1; i < huts.size(); i++) {
			Hut a = huts.get(i);
			int from = Math.min(a.x, first.x), to = Math.max(a.x, first.x), z = 5;
			for (int x = from; x <= to; x++) {
				int at = x;
				boolean inside = huts.stream().anyMatch(h -> Math.hypot(at - h.x, z - h.z) <= h.r + 0.6);
				if (!inside) {
					plan.set(x, 0, z, style.foot().at(0.5));
					plan.set(x, 1, z, style.form() == Form.ICE ? Blocks.SNOW_BRICKS.defaultBlockState() : style.fence().defaultBlockState());
					plan.foot(x, z);
				}
			}
		}
		Room main = inside(first);
		if (huts.size() > 1) {
			work(inside(huts.get(1)), null, false);
		} else {
			work(main, null, false);
		}
		int beds = 0, wanted = 2 + size;
		for (int i = 0; i < wanted; i++) {
			boolean done = false;
			for (int h = huts.size() - 1; h >= 0 && !done; h--) {
				done = bed(inside(huts.get((h + i) % huts.size())));
			}
			beds += done ? 1 : 0;
		}
		settle(main, beds);
		live(main);
		for (Hut hut : huts.subList(1, huts.size())) {
			rest(inside(hut));
		}
	}

	static Room inside(Hut hut) {
		return new Room(hut.x - hut.r + 1, hut.z - hut.r + 1, hut.x + hut.r - 1, hut.z + hut.r - 1, 1);
	}

	void hut(Hut hut, int high) {
		boolean ice = style.form() == Form.ICE, tent = style.name().equals("steppe");
		int r = hut.r;
		for (int dx = -r - 1; dx <= r + 1; dx++) {
			for (int dz = -r - 1; dz <= r + 1; dz++) {
				double far = Math.hypot(dx, dz);
				int x = hut.x + dx, z = hut.z + dz;
				if (far <= r + 0.4) {
					boolean wall = far > r - 0.6;
					plan.foot(x, z);
					plan.set(x, 0, z, wall ? style.foot().at(plan.patch(x, 0, z, 1)) : ice || tent ? style.wool().defaultBlockState() : style.planks().defaultBlockState());
					for (int y = 1; y <= high; y++) {
						if (!wall) {
							plan.set(x, y, z, Blocks.AIR);
						} else {
							boolean band = !ice && y == high && !tent, stripe = tent && y == high;
							plan.set(x, y, z, stripe ? Blocks.WOOL.pick(style.color()).defaultBlockState() : band && (dx + dz & 1) == 0 ? Blocks.DYED_TERRACOTTA.pick(style.color2()).defaultBlockState()
								: style.lower().at(plan.patch(x, y, z, 3)));
						}
					}
				}
			}
		}
		if (ice) {
			dome(hut.x, hut.z, r + 0.1, high, style.lower());
		} else {
			cone(hut.x, hut.z, r + 1, high + 1, tent);
		}
		// The way in. Snow houses have a short tunnel against the wind.
		door(hut.x, hut.z - r, Direction.NORTH);
		if (ice) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int z = hut.z - r - 2; z < hut.z - r; z++) {
					plan.foot(hut.x + dx, z);
					plan.set(hut.x + dx, 0, z, style.foot().at(0.5));
					for (int y = 1; y <= 2; y++) {
						plan.set(hut.x + dx, y, z, dx == 0 ? Blocks.AIR.defaultBlockState() : style.lower().at(plan.patch(dx, y, z, 3)));
					}
					plan.set(hut.x + dx, 3, z, dx == 0 ? HousePlan.slab(Blocks.SNOW_BRICK_SLAB, false) : HousePlan.stair(Blocks.SNOW_BRICK_STAIRS, dx < 0 ? Direction.EAST : Direction.WEST, false));
				}
			}
			plan.set(hut.x, 0, hut.z - r - 1, style.foot().at(0.5));
		} else {
			lampBy(hut.x + 1, 2, hut.z - r, Direction.NORTH);
		}
		keep(hut.x, 1, hut.z - r + 1);
		for (int side : new int[] {-1, 1}) {
			plan.set(hut.x + side * r, 2, hut.z, ice ? Blocks.ICE : style.glass());
		}
		plan.set(hut.x, 2, hut.z + r, ice ? Blocks.ICE : style.glass());
		hang(hut.x, ice ? high + r - 1 : high + (tent ? 1 : r - 1), hut.z);
	}

	/** A pointed round roof. Tents have a flatter one with a hole for the smoke. */
	void cone(int cx, int cz, int r, int y0, boolean flat) {
		int y = y0;
		for (int ring = r; ring >= 0; ring--) {
			for (int dx = -ring; dx <= ring; dx++) {
				for (int dz = -ring; dz <= ring; dz++) {
					double far = Math.hypot(dx, dz);
					if (far > ring + 0.4 || far <= ring - 0.9 && ring > 0) {
						if (far <= ring - 0.9 && plan.open(cx + dx, y, cz + dz)) {
							plan.set(cx + dx, y, cz + dz, Blocks.AIR);
						}
						continue;
					}
					Direction in = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.WEST : Direction.EAST : dz > 0 ? Direction.NORTH : Direction.SOUTH;
					int kind = (int) (plan.patch(cx + dx, y, cz + dz, 8) * style.roofStairs().length);
					plan.set(cx + dx, y, cz + dz, ring == 0 ? style.roof().at(0.2) : HousePlan.stair(style.roofStairs()[kind], in, false));
					// Close the gaps that round shapes leave between two rings.
					if (ring < r && far > ring - 0.4) {
						plan.add(cx + dx, y - 1, cz + dz, style.roof().at(plan.patch(cx + dx, y, cz + dz, 8)));
					}
				}
			}
			y += flat && ring % 2 == 1 && ring < r ? 0 : 1;
		}
		plan.set(cx, y, cz, flat ? HousePlan.slab(style.plankSlab(), false) : style.fence().defaultBlockState());
	}

	// ---------------------------------------------------------------- furnishing

	void keep(int x, int y, int z) {
		kept.add(new BlockPos(x, y, z));
	}

	/** Beds and workplaces, which must stay within reach. */
	private final Set<BlockPos> needed = new HashSet<>();

	private boolean free(int x, int y, int z) {
		BlockState here = plan.get(x, y, z), floor = plan.get(x, y - 1, z);
		return here != null && here.isAir() && plan.open(x, y + 1, z) && floor != null && !floor.isAir() && !(floor.getBlock() instanceof StairBlock);
	}

	/** Whether one can still walk everywhere in a room. */
	private boolean connected(Room room) {
		List<BlockPos> open = new ArrayList<>();
		for (int x = room.x0; x <= room.x1; x++) {
			for (int z = room.z0; z <= room.z1; z++) {
				if (free(x, room.y, z)) {
					open.add(new BlockPos(x, room.y, z));
				}
			}
		}
		if (open.isEmpty()) {
			return false;
		}
		Set<BlockPos> all = new HashSet<>(open);
		List<BlockPos> reached = new ArrayList<>(List.of(open.getFirst()));
		all.remove(open.getFirst());
		for (int i = 0; i < reached.size(); i++) {
			for (Direction to : Direction.Plane.HORIZONTAL) {
				BlockPos next = reached.get(i).relative(to);
				if (all.remove(next)) {
					reached.add(next);
				}
			}
		}
		return all.isEmpty() && needed.stream().allMatch(pos -> pos.getY() != room.y || Direction.Plane.HORIZONTAL.stream().map(pos::relative)
			.anyMatch(to -> free(to.getX(), to.getY(), to.getZ())));
	}

	/** Puts things down if the room stays walkable, or leaves it as it was. */
	private boolean put(Room room, Map<BlockPos, BlockState> things) {
		Map<BlockPos, @Nullable BlockState> before = new HashMap<>();
		for (BlockPos pos : things.keySet()) {
			if (kept.contains(pos) || pos.getY() == room.y && !free(pos.getX(), pos.getY(), pos.getZ()) || !plan.open(pos.getX(), pos.getY(), pos.getZ())) {
				return false;
			}
		}
		things.forEach((pos, state) -> {
			before.put(pos, plan.get(pos.getX(), pos.getY(), pos.getZ()));
			plan.set(pos.getX(), pos.getY(), pos.getZ(), state);
		});
		if (connected(room)) {
			return true;
		}
		before.forEach((pos, state) -> {
			if (state == null) {
				plan.remove(pos.getX(), pos.getY(), pos.getZ());
			} else {
				plan.set(pos.getX(), pos.getY(), pos.getZ(), state);
			}
		});
		return false;
	}

	private record Spot(BlockPos pos, Direction in) {
	}

	/** Free places against a wall, in a different order in every house. */
	private List<Spot> spots(Room room) {
		List<Spot> spots = new ArrayList<>();
		for (int x = room.x0; x <= room.x1; x++) {
			for (int z = room.z0; z <= room.z1; z++) {
				if (!free(x, room.y, z)) {
					continue;
				}
				for (Direction in : Direction.Plane.HORIZONTAL) {
					BlockState wall = plan.get(x - in.getStepX(), room.y, z - in.getStepZ());
					if (wall != null && wall.isSolidRender() && free(x + in.getStepX(), room.y, z + in.getStepZ())) {
						spots.add(new Spot(new BlockPos(x, room.y, z), in));
					}
				}
			}
		}
		Collections.shuffle(spots, new java.util.Random(plan.seed * 31 + kept.size() + plan.blocks().size()));
		return spots;
	}

	interface Thing {
		BlockState facing(Direction in);
	}

	/** Puts something against a wall, and something else on top of it if there is anything. */
	@Nullable BlockPos put(@Nullable Room room, Thing thing, @Nullable BlockState on) {
		if (room == null) {
			return null;
		}
		for (Spot spot : spots(room)) {
			Map<BlockPos, BlockState> things = new HashMap<>();
			things.put(spot.pos, thing.facing(spot.in));
			if (on != null) {
				things.put(spot.pos.above(), on);
			}
			if (put(room, things)) {
				return spot.pos;
			}
		}
		return null;
	}

	/** Stacks what a trade works with as close to its workplace as there is room, and never beside a fire. */
	private void stock(Room room, @Nullable BlockPos job, BlockState below, @Nullable BlockState above) {
		List<Spot> spots = spots(room);
		spots.removeIf(spot -> BlockPos.betweenClosedStream(spot.pos.offset(-2, 0, -2), spot.pos.offset(2, 0, 2))
			.anyMatch(pos -> pos.distManhattan(spot.pos) <= 2 && plan.blocks().getOrDefault(pos, below).getBlock() instanceof CampfireBlock));
		if (job != null) {
			spots.sort(java.util.Comparator.comparingInt(spot -> spot.pos.distManhattan(job)));
		}
		for (Spot spot : spots) {
			if (put(room, above == null ? Map.of(spot.pos, below) : Map.of(spot.pos, below, spot.pos.above(), above))) {
				return;
			}
		}
	}

	@Nullable BlockPos put(@Nullable Room room, Block block) {
		return put(room, in -> facing(block, in), null);
	}

	static BlockState facing(Block block, Direction to) {
		BlockState state = block.defaultBlockState();
		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			return state.setValue(BlockStateProperties.HORIZONTAL_FACING, to);
		}
		return block == Blocks.BARREL ? state.setValue(BarrelBlock.FACING, Direction.UP) : state;
	}

	/** A bed that stands somewhere: its pillow, and which way its foot points. */
	private record Placed(BlockPos head, Direction foot) {
	}

	private final List<Placed> beds = new ArrayList<>();

	/** A bed in line with the others in the room, or nothing if it would only fit in a muddle. */
	boolean bed(@Nullable Room room) {
		if (room == null) {
			return false;
		}
		record Choice(Placed bed, double cost) {
		}
		List<Choice> choices = new ArrayList<>();
		for (Spot spot : spots(room)) {
			for (Direction foot : new Direction[] {spot.in, spot.in.getClockWise(), spot.in.getCounterClockWise()}) {
				Placed bed = new Placed(spot.pos, foot);
				// Best with the pillow against the wall and in a corner.
				double cost = (foot == spot.in ? 0 : 3) + (corner(room, spot.pos) ? 0 : 1);
				for (Placed other : beds) {
					if (other.head.getY() == room.y) {
						cost += beside(bed, other);
					}
				}
				if (cost < 100) {
					choices.add(new Choice(bed, cost));
				}
			}
		}
		choices.sort(java.util.Comparator.comparingDouble(Choice::cost));
		for (Choice choice : choices) {
			BlockPos head = choice.bed.head;
			Direction foot = choice.bed.foot;
			BlockState bed = style.bed().defaultBlockState().setValue(BedBlock.FACING, foot.getOpposite());
			if (put(room, Map.of(head, bed.setValue(BedBlock.PART, BedPart.HEAD), head.relative(foot), bed.setValue(BedBlock.PART, BedPart.FOOT)))) {
				needed.add(head);
				beds.add(choice.bed);
				return true;
			}
		}
		return false;
	}

	private static boolean corner(Room room, BlockPos pos) {
		return (pos.getX() == room.x0 || pos.getX() == room.x1) && (pos.getZ() == room.z0 || pos.getZ() == room.z1);
	}

	/** How untidy two beds look together: 0 for a row with a step between them, 100 and more where they run into each other. */
	private static double beside(Placed one, Placed two) {
		int near = 99;
		for (BlockPos a : List.of(one.head, one.head.relative(one.foot))) {
			for (BlockPos b : List.of(two.head, two.head.relative(two.foot))) {
				near = Math.min(near, a.distManhattan(b));
			}
		}
		boolean row = one.foot == two.foot && one.head.get(one.foot.getAxis()) == two.head.get(one.foot.getAxis());
		if (row) {
			return near == 1 ? 1.5 : (near - 2) * 0.2;
		}
		return near == 1 ? 100 : one.foot.getAxis() == two.foot.getAxis() ? 2 : 4;
	}

	/** Those who live here stand in the room when the village appears. */
	void settle(Room room, int beds) {
		// A couple in every home, and a child here and there. Who has only one bed lives alone.
		int children = beds <= 1 ? 0 : chance(70, beds == 2 ? 0.2 : 0.45) ? 1 : 0;
		int people = Math.min(beds, 2) + children;
		for (int x = room.x0; x <= room.x1 && people > 0; x++) {
			for (int z = room.z0; z <= room.z1 && people > 0; z++) {
				if (kept.contains(new BlockPos(x, room.y, z)) && free(x, room.y, z)) {
					BlockPos at = new BlockPos(x, room.y, z);
					plan.dwellers.put(at, EntityTypes.VILLAGER);
					plan.more.put(at, people - 1);
					plan.children.put(at, children);
					people = 0;
				}
			}
		}
	}

	/** The trade's own block and what goes with it, inside or in the shed. */
	void work(@Nullable Room room, @Nullable Box shed, boolean left) {
		if (trade == Trade.NONE) {
			if (shed != null && room == null) {
				stack(shed, left);
			}
			return;
		}
		if (room == null && shed != null) {
			bench(shed, left);
			return;
		}
		BlockPos job = put(room, trade.block);
		if (job != null) {
			needed.add(job);
		}
		BlockPos chest = put(room, in -> chest(in), null);
		if (chest != null) {
			plan.loot.put(chest, trade.loot);
		}
		switch (trade) {
			case LIBRARIAN, MAPS, CLERIC -> {
				for (int i = 0; i < 5; i++) {
					put(room, in -> Blocks.BOOKSHELF.defaultBlockState(), i < 3 ? Blocks.BOOKSHELF.defaultBlockState() : style.pots()[0].defaultBlockState());
				}
			}
			case SHEPHERD -> {
				stock(room, job, style.wool().defaultBlockState(), Blocks.WOOL.pick(style.color2()).defaultBlockState());
				stock(room, job, Blocks.WOOL.pick(style.color2()).defaultBlockState(), style.carpet().defaultBlockState());
			}
			case BUTCHER, FARMER, FISHER -> {
				BlockPos hay = put(room, in -> Blocks.HAY_BLOCK.defaultBlockState(), Blocks.HAY_BLOCK.defaultBlockState());
				if (hay != null) {
					stock(room, hay, Blocks.HAY_BLOCK.defaultBlockState(), null);
				}
				put(room, in -> Blocks.DECORATED_POT.defaultBlockState(), null);
			}
			default -> {
				put(room, in -> Blocks.CRAFTING_TABLE.defaultBlockState(), null);
				// What the work is made of, lying by the wall.
				BlockPos pile = trade == Trade.FLETCHER ? put(room, in -> log(style.wood().log(), in.getAxis()), null) : trade == Trade.MASON ? put(room, in -> style.foot().at(0.2), null) : null;
				if (pile != null) {
					stock(room, pile, plan.get(pile.getX(), pile.getY(), pile.getZ()), null);
				}
			}
		}
	}

	/** A pile of wood in a shed that nobody works in. */
	private void stack(Box shed, boolean left) {
		int x0 = shed.x0() + 1, x1 = shed.x1() - 1, z = shed.z1() - 1;
		for (int x = x0; x <= x1; x++) {
			for (int y = 1; y <= 1 + pick(80 + x, 3); y++) {
				plan.set(x, y, z, log(style.wood().log(), Direction.Axis.Z));
			}
		}
		plan.set(left ? x0 : x1, 1, z - 1, Blocks.HAY_BLOCK);
	}

	/** Work under the shed, against its back wall. */
	private void bench(Box shed, boolean left) {
		int x0 = shed.x0() + 1, x1 = shed.x1() - 1, z = shed.z1() - 1, out = left ? x0 : x1, in = left ? x1 : x0, step = left ? 1 : -1;
		BlockState block = facing(trade.block, Direction.NORTH);
		plan.set(out, 1, z, block);
		treasure(out + step, 1, z, Direction.NORTH, trade.loot);
		switch (trade) {
			case SMITH, TOOLS, WEAPONS -> {
				// A forge with a hood, and a trough to cool the iron in.
				int mx = out + 2 * step;
				plan.set(mx, 1, z, Blocks.MAGMA_BLOCK);
				plan.set(mx, 2, z, HousePlan.stair(style.lintel(), Direction.SOUTH, true));
				plan.set(mx, 3, z, style.chimney().at(0.5));
				plan.set(mx, 1, z - 1, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
				plan.set(out, 1, z - 2, facing(Blocks.ANVIL, Direction.WEST));
				plan.set(out, 1, z - 1, Blocks.AIR);
			}
			case MASON -> {
				plan.set(out + 2 * step, 1, z, style.foot().at(0.2));
				plan.set(out + 2 * step, 2, z, style.foot().at(0.8));
				plan.set(out, 1, z - 2, Blocks.POLISHED_ANDESITE);
				plan.set(out, 2, z - 2, HousePlan.slab(style.lintelSlab(), false));
				plan.set(out, 1, z - 1, style.foot().at(0.6));
			}
			case FLETCHER -> {
				plan.set(out + 2 * step, 1, z, Blocks.TARGET);
				plan.set(out + 2 * step, 2, z, Blocks.TARGET);
				plan.set(out, 1, z - 1, log(style.wood().log(), Direction.Axis.X));
			}
			case FISHER -> {
				plan.set(out + 2 * step, 1, z, Blocks.DECORATED_POT);
				plan.set(out, 1, z - 1, style.fence());
				plan.set(out, 2, z - 1, style.fence());
				plan.set(out, 1, z - 2, Blocks.DRIED_KELP_BLOCK);
			}
			default -> {
				// Bark, which hides are tanned with.
				plan.set(out + 2 * step, 1, z, log(style.wood().log(), Direction.Axis.Z));
				plan.set(out + 2 * step, 2, z, log(style.wood().log(), Direction.Axis.Z));
				plan.set(out, 1, z - 1, style.fence());
				plan.set(out, 2, z - 1, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN));
				plan.set(out, 1, z - 2, Blocks.HAY_BLOCK);
			}
		}
		hang((shed.x0() + shed.x1()) / 2, 3, (shed.z0() + shed.z1()) / 2);
		plan.set((shed.x0() + shed.x1()) / 2, 4, (shed.z0() + shed.z1()) / 2, log(style.beam(), Direction.Axis.X));
		for (int z2 = shed.z0() + 1; z2 < shed.z1(); z2++) {
			plan.set((shed.x0() + shed.x1()) / 2, 4, z2, log(style.beam(), Direction.Axis.Z));
		}
	}

	/** What everyone has: a table, a chest, somewhere to cook. */
	void live(Room room) {
		BlockPos chest = trade == Trade.NONE ? put(room, in -> chest(in), null) : null;
		if (chest != null) {
			plan.loot.put(chest, "home");
		}
		put(room, Blocks.CRAFTING_TABLE);
		put(room, in -> Blocks.BOOKSHELF.defaultBlockState(), style.pots()[pick(71, style.pots().length)].defaultBlockState());
		if (chance(72, 0.5)) {
			put(room, Blocks.FURNACE);
		}
		if (chance(73, 0.6)) {
			put(room, in -> Blocks.DECORATED_POT.defaultBlockState(), null);
		}
		// A table with a chair or two, where there is space.
		search:
		for (int x = room.x0 + 1; x < room.x1; x++) {
			for (int z = room.z0 + 1; z < room.z1; z++) {
				Map<BlockPos, BlockState> set = new HashMap<>();
				set.put(new BlockPos(x, room.y, z), style.fence().defaultBlockState());
				set.put(new BlockPos(x, room.y + 1, z), style.carpet().defaultBlockState());
				set.put(new BlockPos(x + 1, room.y, z), HousePlan.stair(style.plankStairs(), Direction.EAST, false));
				if (chance(74, 0.5) && x > room.x0 + 1) {
					set.put(new BlockPos(x - 1, room.y, z), HousePlan.stair(style.plankStairs(), Direction.WEST, false));
				}
				if (free(x, room.y, z - 1) && put(room, set)) {
					break search;
				}
			}
		}
		carpet(room);
		lamp(room);
	}

	/** Other rooms: a few shelves and a rug. */
	void rest(Room room) {
		put(room, in -> Blocks.BOOKSHELF.defaultBlockState(), chance(75, 0.5) ? Blocks.BOOKSHELF.defaultBlockState() : style.pots()[0].defaultBlockState());
		BlockPos chest = chance(76, 0.35) ? put(room, in -> chest(in), null) : null;
		if (chest != null) {
			plan.loot.put(chest, "home");
		}
		put(room, in -> Blocks.DECORATED_POT.defaultBlockState(), null);
		carpet(room);
		lamp(room);
	}

	void carpet(Room room) {
		int cx = (room.x0 + room.x1) / 2, cz = (room.z0 + room.z1) / 2;
		Block other = Blocks.CARPET.pick(style.color2());
		for (int x = cx - 1; x <= cx + 1; x++) {
			for (int z = cz - 1; z <= cz + 1; z++) {
				if (free(x, room.y, z)) {
					plan.set(x, room.y, z, x == cx && z == cz ? other : style.carpet());
				}
			}
		}
	}

	void lamp(Room room) {
		int cx = (room.x0 + room.x1) / 2, cz = (room.z0 + room.z1) / 2;
		for (int y = room.y + 2; y <= room.y + 8; y++) {
			BlockState there = plan.get(cx, y, cz);
			if (there != null && there.getBlock() instanceof LanternBlock) {
				return;
			}
		}
		for (int y = room.y + 2; y <= room.y + 3; y++) {
			BlockState over = plan.get(cx, y + 1, cz);
			if (over != null && !over.isAir() && !(over.getBlock() instanceof SlabBlock) && !(over.getBlock() instanceof StairBlock) && plan.open(cx, y, cz)) {
				hang(cx, y, cz);
				return;
			}
		}
		// Under an open roof a beam carries the lamp.
		if (plan.open(cx, room.y + 2, cz) && plan.open(cx, room.y + 3, cz)) {
			for (int x = room.x0; x <= room.x1; x++) {
				if (plan.open(x, room.y + 3, cz)) {
					plan.set(x, room.y + 3, cz, log(style.beam(), Direction.Axis.X));
				}
			}
			hang(cx, room.y + 2, cz);
		}
	}
}
