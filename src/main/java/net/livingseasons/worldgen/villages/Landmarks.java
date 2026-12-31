package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Draws what a village has only one or two of: halls, chapels, towers, barns, wells and stalls. */
class Landmarks extends Homes {
	Landmarks(HousePlan plan, HouseStyle style, Trade trade) {
		super(plan, style, trade);
	}

	/** The largest house. */
	void hall() {
		switch (style.form()) {
			case COURTYARD -> courtyard(2);
			case PUEBLO -> pueblo(2);
			case ROUND, ICE -> council();
			case JAPAN, CHINA -> temple();
			case TURF, STILT -> sloped(2);
			default -> manor();
		}
	}

	/** Where people go for quiet, and for healing. */
	void chapel() {
		switch (style.form()) {
			case COURTYARD, PUEBLO -> domed();
			case ROUND, ICE -> huts(1);
			case JAPAN -> shrine();
			case CHINA -> pagoda();
			case STILT -> sloped(1);
			default -> nave();
		}
	}

	void tower() {
		if (style.form() == Form.CHINA) {
			pagoda();
		} else {
			lookout();
		}
	}

	/** The largest house: a long hall with a tower, for the innkeeper or the elder. */
	private void manor() {
		Box main = new Box(0, 0, 16, 8);
		Box tower = new Box(-3, -1, 2, 4);
		Box front = new Box(7, -2, 11, 2);
		base(main);
		base(front);
		base(tower);
		storey(main, 1, 4, style.lower(), true);
		storey(front, 1, 4, style.lower(), true);
		jetty(new Box(-1, 0, 17, 8), 5);
		Box upper = new Box(3, 0, 16, 8);
		storey(upper, 6, 2, style.upper(), false);
		storey(front, 6, 2, style.upper(), false);
		beam(front, 5);
		storey(tower, 1, 11, style.lower(), true);
		beam(tower, 5);
		beam(tower, 9);
		plan.air(-2, 1, 0, 1, 10, 3);
		floor(new Box(-3, -1, 2, 4), 5);
		floor(new Box(-3, -1, 2, 4), 9);
		roofs.add(new Roof(new Box(2, 0, 16, 8), 8, true, false, true));
		roofs.add(new Roof(front, 8, false, true, false));
		roof();
		close(3, 1, 3, 7, 9);
		// The roof of the hall ends at the tower and does not come in through its wall.
		storey(tower, 6, 3, style.lower(), true);
		storey(tower, 10, 2, style.lower(), true);
		plan.air(-2, 6, 0, 1, 8, 3);
		plan.air(-2, 10, 0, 1, 10, 3);
		spire(tower, 12);
		// Between the front wing and the hall there is no wall.
		for (int x = 8; x <= 10; x++) {
			for (int y = 1; y <= 8; y++) {
				if (y != 5) {
					plan.air(x, y, 0, x, y, 2);
				}
			}
		}
		for (int x = 8; x <= 10; x++) {
			plan.set(x, 5, -1, style.planks());
		}
		opening(2, 1, 2, 3);
		door(9, -2, Direction.NORTH);
		doorArch(9, -2);
		lampBy(7, 2, -2, Direction.NORTH);
		lampBy(11, 2, -2, Direction.NORTH);
		window(4, 2, 0, Direction.NORTH, 2, true);
		window(13, 2, 0, Direction.NORTH, 2, true);
		for (int x : new int[] {4, 8, 12}) {
			window(x, 2, 8, Direction.SOUTH, 2, true);
			window(x, 6, 8, Direction.SOUTH, 1, true);
		}
		window(16, 2, 3, Direction.EAST, 2, true);
		window(16, 6, 4, Direction.EAST, 1, true);
		window(5, 6, 0, Direction.NORTH, 1, true);
		window(14, 6, 0, Direction.NORTH, 1, true);
		window(9, 6, -2, Direction.NORTH, 1, true);
		gable(9, -2, Direction.NORTH, 9);
		gable(16, 4, Direction.EAST, 9);
		for (int y : new int[] {2, 6, 10}) {
			window(0, y, -1, Direction.NORTH, 1, false);
			window(-3, y, 1, Direction.WEST, 1, false);
		}
		window(-1, 10, 4, Direction.SOUTH, 1, false);
		window(2, 10, 1, Direction.EAST, 1, false);
		chimney(17, 6, Direction.EAST, roofTop(15, 6) + 3);
		hearth(16, 6, Direction.WEST);
		ladder(-2, 3, 1, 10);
		plan.dwellers.put(new BlockPos(9, 1, 2), EntityTypes.VILLAGER);
		plan.dwellers.put(new BlockPos(6, 1, 2), EntityTypes.VILLAGER);
		for (int x = 5; x <= 13; x += 4) {
			table(x, 5);
			hang(x, 4, 4);
			hang(x, 7, 4);
		}
		for (int z = 1; z <= 2; z++) {
			plan.set(14, 1, z, HousePlan.slab(style.plankSlab(), true));
			plan.set(15, 1, z, log(style.wood().stripped(), Direction.Axis.X));
			plan.set(15, 2, z, log(style.wood().stripped(), Direction.Axis.X));
		}
		stairs(13, 7, -1, 1, 5);
		// The elder's papers in the middle of the tower, and a lamp at the top of it.
		plan.set(1, 6, 0, Blocks.BOOKSHELF);
		plan.set(1, 7, 0, Blocks.BOOKSHELF);
		plan.set(1, 6, 1, Blocks.BOOKSHELF);
		plan.set(0, 6, 3, HousePlan.stair(style.plankStairs(), Direction.WEST, false));
		plan.set(1, 6, 3, HousePlan.slab(style.plankSlab(), true));
		plan.set(1, 10, 3, Blocks.LANTERN);
		shelf(4, 1);
		treasure(5, 1, 7, Direction.NORTH, "hall");
		if (trade.block != null) {
			plan.set(7, 1, 7, facing(trade.block, Direction.NORTH));
		}
		for (int x : new int[] {4, 6, 15}) {
			bedUp(x, 6, 6);
		}
		treasure(13, 6, 1, Direction.SOUTH, "home");
		rugAt(5, 6, 3, 13, 4);
	}
	/** One large round room for meetings. */
	private void council() {
		Hut hut = new Hut(6, 6, 6);
		hut(hut, 3);
		boolean ice = style.form() == Form.ICE;
		for (int[] at : new int[][] {{3, 3}, {9, 3}, {3, 9}, {9, 9}}) {
			for (int y = 1; y <= (ice ? 5 : 4); y++) {
				if (plan.open(at[0], y, at[1])) {
					plan.set(at[0], y, at[1], style.trim().stripped());
				}
			}
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (side != Direction.NORTH) {
				for (int i = -1; i <= 1; i++) {
					plan.set(6 + side.getStepX() * 2 + side.getClockWise().getStepX() * i, 1, 6 + side.getStepZ() * 2 + side.getClockWise().getStepZ() * i,
						HousePlan.stair(style.plankStairs(), side, false));
				}
			}
		}
		plan.set(6, 1, 6, style.foot().at(0.5));
		plan.set(6, 2, 6, Blocks.LANTERN);
		Room room = inside(hut);
		keep(6, 1, 2);
		if (trade.block != null) {
			put(room, in -> facing(trade.block, in), null);
		}
		BlockPos chest = put(room, in -> chest(in), null);
		if (chest != null) {
			plan.loot.put(chest, "hall");
		}
		int beds = 0;
		for (int i = 0; i < 3; i++) {
			beds += bed(room) ? 1 : 0;
		}
		settle(room, beds);
		rest(room);
	}

	/** A hall of two tiers with wide roofs, on a stone terrace. */
	private void temple() {
		int w = 13, d = 9;
		Box main = new Box(0, 0, w - 1, d - 1), top = new Box(3, 2, w - 4, d - 3);
		base(main);
		storey(main, 1, 3, style.lower(), true);
		storey(top, 5, 4, style.upper(), false);
		floor(top, 5);
		beam(top, 5);
		roofs.add(new Roof(main, 4, true, true, true, Shape.HIP));
		roof();
		// The upper tier stands in the lower roof.
		storey(top, 6, 3, style.upper(), false);
		roofs.clear();
		roofs.add(new Roof(top, 9, true, true, true, Shape.HIP));
		roof();
		for (int x = top.x0() + 1; x < top.x1(); x++) {
			for (int z = top.z0() + 1; z < top.z1(); z++) {
				for (int y = 5; y <= 9; y++) {
					plan.set(x, y, z, Blocks.AIR);
				}
			}
		}
		for (int x = 1; x < w - 1; x++) {
			for (int z = 1; z < d - 1; z++) {
				if (!top.has(x, z)) {
					plan.set(x, 4, z, style.planks());
				} else if (!top.inside(x, z)) {
					plan.set(x, 5, z, style.planks());
					plan.set(x, 4, z, log(style.beam(), Direction.Axis.X));
				}
			}
		}
		windows(top, 7, null);
		int door = w / 2;
		for (int dx = -1; dx <= 1; dx += 2) {
			plan.set(door + dx, 1, 0, style.trim().stripped());
			plan.set(door + dx, 2, 0, style.trim().stripped());
		}
		door(door, 0, Direction.NORTH);
		keep(door, 1, 1);
		keep(door, 1, 2);
		windows(main, 2, null);
		for (int y : new int[] {8, 7}) {
			plan.set(door, y, d / 2, y == 8 ? Blocks.IRON_CHAIN.defaultBlockState() : Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		plan.set(door, 9, d / 2, log(style.beam(), Direction.Axis.X));
		if (style.form() == Form.CHINA) {
			columns(w);
		}
		// Candles on a stone table at the back.
		plan.set(door, 1, d - 2, HousePlan.slab(style.lintelSlab(), true));
		plan.set(door, 2, d - 2, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true));
		plan.set(door - 1, 1, d - 2, style.pots()[0]);
		plan.set(door + 1, 1, d - 2, style.pots()[0]);
		Room room = new Room(1, 1, w - 2, d - 2, 1);
		put(room, in -> facing(trade.block == null ? Blocks.CRAFTING_TABLE : trade.block, in), null);
		BlockPos chest = put(room, in -> chest(in), null);
		if (chest != null) {
			plan.loot.put(chest, "hall");
		}
		int beds = 0;
		for (int i = 0; i < 3; i++) {
			beds += bed(room) ? 1 : 0;
		}
		settle(room, beds);
		rest(room);
		if (style.form() == Form.JAPAN) {
			veranda(main, null, door);
		} else {
			plan.set(door, 0, -3, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
			plan.foot(door, -3);
		}
		for (int side : new int[] {-3, 3}) {
			if (style.form() == Form.CHINA) {
				stoneLantern(door + side, 0, -4);
			}
		}
	}

	/** A tower of shrinking floors, each under a roof of its own. */
	private void pagoda() {
		int y = 1;
		Box box = new Box(0, 0, 8, 8);
		base(box);
		for (int x = -1; x <= 9; x++) {
			for (int z = -1; z <= 9; z++) {
				plan.foot(x, z);
				plan.add(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
			}
		}
		for (int tier = 0; tier < 4; tier++) {
			storey(box, y, 3, tier == 0 ? style.lower() : style.upper(), tier == 0);
			for (int up = y; up < y + 3; up++) {
				for (int c : new int[] {box.x0(), box.x1()}) {
					for (int e : new int[] {box.z0(), box.z1()}) {
						plan.set(c, up, e, style.trim().stripped());
					}
				}
			}
			windows(box, y + 1, null);
			Box ring = box;
			int at = y + 3;
			// Two rows of tiles all round, the corners turned up.
			for (int out = 2; out >= 1; out--) {
				int o = out, rise = 2 - out;
				around(ring.grow(o), (x, z, i, length, side) -> {
					boolean corner = i == 0 || i == length - 1;
					plan.set(x, at + rise, z, o == 2 && corner ? style.roof().at(0.3) : o == 2 ? HousePlan.slab(style.roofSlabs()[0], i == 1 || i == length - 2) : HousePlan.stair(style.roofStairs()[0], side.getOpposite(), false));
					if (corner && o == 2) {
						plan.set(x, at + rise + 1, z, HousePlan.slab(style.roofSlabs()[0], false));
					}
				});
			}
			for (int side : new int[] {ring.x0() - 2, ring.x1() + 2}) {
				plan.set(side, at - 1, ring.z0() - 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			}
			int next = y + 4;
			if (tier < 3) {
				Box smaller = box.grow(-1);
				for (int x = box.x0(); x <= box.x1(); x++) {
					for (int z = box.z0(); z <= box.z1(); z++) {
						if (!smaller.inside(x, z) || tier > 0) {
							plan.set(x, next, z, smaller.has(x, z) ? style.planks().defaultBlockState() : HousePlan.slab(style.roofSlabs()[0], false));
						}
						if (box.inside(x, z)) {
							plan.set(x, next, z, style.planks());
						}
					}
				}
				box = smaller;
				y = next + 1;
			} else {
				y = next;
			}
		}
		// The top.
		int cx = 4, cz = 4;
		for (int r = box.x1() - cx; r >= 0; r--) {
			int at = y++;
			Box ring = new Box(cx - r, cz - r, cx + r, cz + r);
			if (r == 0) {
				plan.set(cx, at, cz, style.roof().at(0.2));
			} else {
				around(ring, (x, z, i, length, side) -> plan.set(x, at, z, HousePlan.stair(style.roofStairs()[0], side.getOpposite(), false)));
			}
		}
		plan.set(cx, y, cz, Blocks.GILDED_BLACKSTONE);
		plan.set(cx, y + 1, cz, Blocks.LIGHTNING_ROD.weathering().pick(net.minecraft.world.level.block.WeatheringCopper.WeatherState.UNAFFECTED));
		door(4, 0, Direction.NORTH);
		keep(4, 1, 1);
		keep(4, 1, 2);
		Room room = new Room(1, 1, 7, 7, 1);
		work(room, null, false);
		int beds = bed(room) ? 1 : 0;
		settle(room, beds);
		rest(room);
		stoneLantern(1, 0, -3);
		stoneLantern(7, 0, -3);
	}

	/** A small house for a spirit, behind a red gate. */
	private void shrine() {
		Box box = new Box(0, 0, 6, 6);
		base(box);
		storey(box, 1, 3, style.upper(), true);
		roofs.add(new Roof(box, 4, false, true, true));
		roof();
		door(3, 0, Direction.NORTH);
		keep(3, 1, 1);
		keep(3, 1, 2);
		windows(box, 2, null);
		Room room = new Room(1, 1, 5, 5, 1);
		work(room, null, false);
		settle(room, bed(room) ? 1 : 0);
		rest(room);
		veranda(box, null, 3);
		for (int z = -8; z <= -4; z++) {
			for (int x = 2; x <= 4; x++) {
				plan.set(x, 0, z, style.paving().at(plan.patch(x, 0, z, 4)));
				plan.foot(x, z);
			}
		}
		torii(3, -7);
		stoneLantern(0, 0, -5);
		stoneLantern(6, 0, -5);
	}

	/** A red gate of two posts and two beams. */
	void torii(int x, int z) {
		torii(x, z, 2, 0);
	}

	/** @param half from the middle to a post, and how much taller than a small one it is */
	void torii(int x, int z, int half, int more) {
		Block red = Blocks.CONCRETE.pick(DyeColor.RED), post = red;
		for (int side : new int[] {-half, half}) {
			plan.set(x + side, 0, z, style.foot().at(0.2));
			plan.foot(x + side, z);
			plan.set(x + side, 1, z, Blocks.POLISHED_BLACKSTONE);
			for (int y = 2; y <= 5 + more; y++) {
				plan.set(x + side, y, z, post);
			}
		}
		for (int dx = -half; dx <= half; dx++) {
			plan.set(x + dx, 4 + more, z, Math.abs(dx) == half ? post : red);
		}
		plan.set(x - half - 1, 4 + more, z, HousePlan.slab(Blocks.CONCRETE_SLAB.pick(DyeColor.RED), true));
		plan.set(x + half + 1, 4 + more, z, HousePlan.slab(Blocks.CONCRETE_SLAB.pick(DyeColor.RED), true));
		plan.set(x, 5 + more, z, red);
		for (int dx = -half - 1; dx <= half + 1; dx++) {
			plan.set(x + dx, 6 + more, z, log(post, Direction.Axis.X));
			plan.set(x + dx, 7 + more, z, HousePlan.slab(Blocks.POLISHED_BLACKSTONE_SLAB, false));
		}
		for (int side : new int[] {-half - 2, half + 2}) {
			plan.set(x + side, 6 + more, z, HousePlan.stair(Blocks.CONCRETE_STAIRS.pick(DyeColor.RED), side < 0 ? Direction.EAST : Direction.WEST, true));
			plan.set(x + side, 7 + more, z, HousePlan.stair(Blocks.POLISHED_BLACKSTONE_STAIRS, side < 0 ? Direction.WEST : Direction.EAST, false));
		}
	}

	/** A long room with a tower before it. */
	private void nave() {
		Box nave = new Box(0, 4, 8, 16), tower = new Box(2, 0, 6, 4);
		base(nave);
		base(tower);
		storey(nave, 1, 5, style.lower(), true);
		storey(tower, 1, 10, style.lower(), true);
		roofs.add(new Roof(nave, 6, false, true, true));
		roof();
		storey(tower, 1, 10, style.lower(), true);
		floor(tower, 7);
		beam(tower, 7);
		for (int y = 8; y <= 10; y++) {
			for (int[] gap : new int[][] {{4, 0}, {4, 4}, {2, 2}, {6, 2}}) {
				if (y < 10 && (gap[1] != 4 || y > 8)) {
					plan.set(gap[0], y, gap[1], y == 8 ? style.fence().defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
		spire(tower, 11);
		for (int y = 1; y <= 3; y++) {
			for (int x = 3; x <= 5; x++) {
				if (y < 3 || x == 4) {
					plan.set(x, y, 4, Blocks.AIR);
				}
			}
		}
		for (int x = 3; x <= 5; x++) {
			plan.set(x, 0, 4, style.planks());
		}
		door(4, 0, Direction.NORTH);
		doorArch(4, 0);
		window(4, 4, 0, Direction.NORTH, 1, false);
		for (int z = 7; z <= 14; z += 3) {
			for (int x : new int[] {0, 8}) {
				for (int y = 2; y <= 4; y++) {
					plan.set(x, y, z, Blocks.STAINED_GLASS_PANE.pick(y == 3 ? style.color2() : style.color()));
				}
			}
		}
		for (int y = 3; y <= 5; y++) {
			plan.set(4, y, 16, Blocks.STAINED_GLASS_PANE.pick(y == 4 ? DyeColor.YELLOW : style.color()));
		}
		for (int z = 6; z <= 12; z += 2) {
			for (int x : new int[] {2, 3, 5, 6}) {
				plan.set(x, 1, z, HousePlan.stair(style.plankStairs(), Direction.NORTH, false));
			}
		}
		for (int z = 5; z <= 15; z++) {
			plan.set(4, 1, z, style.carpet());
		}
		if (trade.block != null) {
			plan.set(4, 1, 15, facing(trade.block, Direction.NORTH));
		}
		treasure(1, 1, 15, Direction.NORTH, trade.loot);
		plan.set(7, 1, 14, style.bed().defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH));
		plan.set(7, 1, 15, style.bed().defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH)
			.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
		plan.dwellers.put(new BlockPos(4, 1, 13), EntityTypes.VILLAGER);
		for (int z = 8; z <= 14; z += 6) {
			hang(4, 5, z);
			for (int x = 1; x <= 7; x++) {
				plan.set(x, 6, z, log(style.beam(), Direction.Axis.X));
			}
		}
	}

	/** A square room under a dome, with a slim tower beside it. */
	private void domed() {
		Box box = new Box(0, 0, 10, 10);
		base(box);
		plain(box, 1, 5, style.lower());
		flat(box, 6);
		dome(5, 5, 4.3, 7, HouseStyle.Mix.of(style.color2() == DyeColor.CYAN ? "cyan_terracotta 60 light_blue_terracotta 25 dark_prismarine 15" : "white_terracotta 60 terracotta 20 orange_terracotta 20"));
		for (int x = 2; x <= 8; x++) {
			for (int z = 2; z <= 8; z++) {
				if (Math.hypot(x - 5, z - 5) < 3.4) {
					plan.set(x, 6, z, Blocks.AIR);
				}
			}
		}
		plan.set(5, 12, 5, Blocks.LIGHTNING_ROD.weathering().pick(net.minecraft.world.level.block.WeatheringCopper.WeatherState.UNAFFECTED));
		for (int dx = -2; dx <= 2; dx++) {
			for (int y = 1; y <= 7; y++) {
				plan.set(5 + dx, y, -1, Math.abs(dx) < 2 && y < 5 && (Math.abs(dx) == 0 || y < 4) ? Blocks.AIR.defaultBlockState()
					: y == 6 ? Blocks.DYED_TERRACOTTA.pick(style.color2()).defaultBlockState() : style.upper().at(plan.patch(dx, y, 0, 3)));
			}
			plan.set(5 + dx, 8, -1, HousePlan.slab(style.vergeSlab(), false));
			plan.set(5 + dx, 0, -1, style.foot().at(0.5));
			plan.foot(5 + dx, -1);
		}
		door(5, 1, 0, Direction.NORTH);
		plan.set(5, 0, 0, style.planks());
		plan.set(5, 0, -2, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
		plan.foot(5, -2);
		keep(5, 1, 1);
		keep(5, 1, 2);
		small(box, 3);
		for (int y = 0; y <= 15; y++) {
			for (int dx = 0; dx <= 2; dx++) {
				for (int dz = 0; dz <= 2; dz++) {
					boolean balcony = y == 12, open = y == 13 || y == 14, corner = dx != 1 && dz != 1;
					plan.set(11 + dx, y, 8 + dz, open && !(dx == 1 && dz == 1) && !corner ? Blocks.AIR.defaultBlockState()
						: y == 15 || balcony ? style.lower().at(0.2) : style.upper().at(plan.patch(dx, y, dz, 3)));
					plan.foot(11 + dx, 8 + dz);
				}
			}
			if (y == 12) {
				around(new Box(10, 7, 14, 11), (x, z, i, length, out) -> plan.set(x, 12, z, HousePlan.stair(style.vergeStairs(), out.getOpposite(), true)));
			}
		}
		plan.set(12, 16, 9, Blocks.DYED_TERRACOTTA.pick(style.color2()));
		plan.set(12, 17, 9, HousePlan.slab(style.vergeSlab(), false));
		Room room = new Room(1, 1, 9, 9, 1);
		work(room, null, false);
		settle(room, bed(room) ? 1 : 0);
		rest(room);
	}

	/** Room for hay and animals behind a wide door. */
	void barn() {
		int w = 9, d = 11;
		Box box = new Box(0, 0, w - 1, d - 1);
		base(box);
		for (int x = 1; x < w - 1; x++) {
			for (int z = 1; z < d - 1; z++) {
				plan.set(x, 0, z, plan.patch(x, 0, z, 4) < 0.5 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD);
			}
		}
		storey(box, 1, 4, HouseStyle.Mix.wood(style.wood().planks()), true);
		around(box, (x, z, i, length, out) -> plan.set(x, 1, z, i == 0 || i == length - 1 ? style.post().defaultBlockState() : style.lower().at(plan.patch(x, 1, z, 3))));
		roofs.add(new Roof(box, 5, false, true, true));
		roof();
		for (int x = 3; x <= 5; x++) {
			for (int y = 1; y <= 3; y++) {
				plan.set(x, y, 0, Blocks.AIR);
			}
			plan.set(x, 0, 0, Blocks.COARSE_DIRT);
		}
		plan.set(3, 4, 0, log(style.beam(), Direction.Axis.X));
		plan.set(4, 4, 0, log(style.beam(), Direction.Axis.X));
		plan.set(5, 4, 0, log(style.beam(), Direction.Axis.X));
		// Doors that stand open.
		for (int y = 1; y <= 3; y++) {
			plan.set(2, y, -1, HousePlan.shutter(style.trapdoor(), Direction.NORTH));
			plan.set(6, y, -1, HousePlan.shutter(style.trapdoor(), Direction.NORTH));
		}
		for (int z = 3; z <= 8; z++) {
			for (int x : new int[] {3, 5}) {
				plan.set(x, 1, z, z == 5 ? style.wood().gate().defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST) : style.fence().defaultBlockState());
			}
		}
		for (int x : new int[] {1, 2, 6, 7}) {
			plan.set(x, 1, 3, style.fence());
			for (int y = 1; y <= 1 + pick(x, 3); y++) {
				plan.set(x, y, 9, Blocks.HAY_BLOCK);
			}
		}
		plan.set(1, 1, 8, Blocks.HAY_BLOCK);
		treasure(4, 1, 9, Direction.NORTH, "pantry");
		hang(4, 4, 5);
		for (int x = 1; x < w - 1; x++) {
			plan.set(x, 5, 5, log(style.beam(), Direction.Axis.X));
		}
		EntityType<?> one = animal(1);
		plan.dwellers.put(new BlockPos(1, 1, 6), one);
		plan.dwellers.put(new BlockPos(2, 1, 5), one);
		plan.dwellers.put(new BlockPos(7, 1, 6), animal(2));
		plan.dwellers.put(new BlockPos(6, 1, 5), animal(2));
		window(1, 2, 0, Direction.NORTH, 1, false);
		window(7, 2, 0, Direction.NORTH, 1, false);
	}

	/** What stands over the shaft of a mine: a roof on posts, with a railing around the hole. Its middle is at 5, 5, and the floor is as high as the ground. */
	void mine() {
		Box box = new Box(1, 1, 9, 9);
		for (int x = 1; x <= 9; x++) {
			for (int z = 1; z <= 9; z++) {
				plan.foot(x, z);
				int r = Math.max(Math.abs(x - 5), Math.abs(z - 5));
				if (r > 2) {
					plan.set(x, -1, z, style.foot().at(plan.patch(x, -1, z, 1)));
				}
				if (r == 3 && !(x == 3 && z == 2)) {
					plan.set(x, 0, z, style.fence());
				}
			}
		}
		around(box, (x, z, i, length, out) -> {
			if (i == 0 || i == length - 1) {
				plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
				for (int y = 1; y <= 4; y++) {
					plan.set(x, y, z, log(style.post(), Direction.Axis.Y));
				}
			} else {
				plan.set(x, 4, z, log(style.beam(), out.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z));
				if (i == 1 || i == length - 2) {
					Direction side = out.getAxis() == Direction.Axis.Z ? i == 1 ? Direction.WEST : Direction.EAST : i == 1 ? Direction.NORTH : Direction.SOUTH;
					plan.set(x, 3, z, HousePlan.stair(style.vergeStairs(), side, true));
				}
			}
		});
		roofs.add(new Roof(box, 4, false, true, true));
		roof();
		for (int x = 1; x <= 9; x++) {
			plan.set(x, 4, 5, log(style.beam(), Direction.Axis.X));
		}
		// The rope for the baskets hangs from the beam, all the way down.
		for (int y = 0; y <= 3; y++) {
			plan.set(5, y, 5, Blocks.IRON_CHAIN);
		}
		hang(3, 3, 5);
		hang(7, 3, 5);
		plan.set(7, 0, 1, net.livingseasons.work.Work.POST.defaultBlockState().setValue(net.livingseasons.work.WorkPostBlock.FACING, Direction.NORTH).setValue(net.livingseasons.work.WorkPostBlock.JOB, net.livingseasons.work.Job.MINER));
	}

	/** A forge that is open to the street: furnaces under a chimney, an anvil in the middle, tools along the walls. */
	void smithy() {
		Box box = new Box(0, 0, 8, 6);
		base(box);
		storey(box, 1, 3, style.lower(), true);
		for (int x = 1; x <= 7; x++) {
			for (int z = 1; z <= 5; z++) {
				plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
			}
			if (x != 4) {
				for (int y = 1; y <= 3; y++) {
					plan.set(x, y, 0, y == 1 && x != 3 && x != 5 ? style.fence().defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			} else {
				for (int y = 1; y <= 3; y++) {
					plan.set(x, y, 0, Blocks.AIR);
				}
			}
		}
		roofs.add(new Roof(box, 4, true, true, true));
		roof();
		for (int x = 3; x <= 5; x++) {
			plan.set(x, 0, 0, style.foot().at(plan.patch(x, 0, 0, 1)));
			plan.set(x, 0, -1, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
			plan.foot(x, -1);
		}
		chimney(3, 7, Direction.SOUTH, 9);
		for (int x = 2; x <= 4; x++) {
			for (int y = 1; y <= 3; y++) {
				plan.set(x, y, 6, style.chimney().at(plan.patch(x, y, 6, 5)));
			}
		}
		plan.set(2, 1, 5, Blocks.BLAST_FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.FACING, Direction.NORTH));
		plan.set(3, 1, 5, style.chimney().at(0.5));
		plan.set(4, 1, 5, Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.FACING, Direction.NORTH));
		for (int x = 2; x <= 4; x++) {
			plan.set(x, 2, 5, HousePlan.slab(style.lintelSlab(), false));
		}
		plan.set(5, 1, 3, Blocks.ANVIL.defaultBlockState().setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.NORTH));
		plan.set(7, 1, 5, Blocks.SMITHING_TABLE);
		plan.set(6, 1, 5, Blocks.CRAFTING_TABLE);
		plan.set(7, 1, 3, Blocks.GRINDSTONE.defaultBlockState().setValue(net.minecraft.world.level.block.GrindstoneBlock.FACING, Direction.WEST)
			.setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
		plan.set(1, 1, 3, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
		window(0, 2, 3, Direction.WEST, 1, true);
		window(8, 2, 3, Direction.EAST, 1, true);
		hang(4, 3, 2);
		plan.set(7, 1, 1, net.livingseasons.work.Work.POST.defaultBlockState().setValue(net.livingseasons.work.WorkPostBlock.FACING, Direction.NORTH).setValue(net.livingseasons.work.WorkPostBlock.JOB, net.livingseasons.work.Job.SMITH));
	}

	/** A place for dragons to sleep: a wide bed of hay under the open sky, two fires on pillars at the way in, and a roof for the keeper at the back. */
	void roost() {
		int w = 15, bed = 9;
		for (int x = 0; x < w; x++) {
			for (int z = 0; z <= 12; z++) {
				plan.foot(x, z);
				double r = Math.hypot(x - 7, z - 4.5);
				boolean hay = r < 3.6, rim = !hay && r < 4.7 && z > 0;
				plan.set(x, 0, z, hay ? Blocks.HAY_BLOCK.defaultBlockState() : x == 0 || x == w - 1 || z == 0 || z == 12 || plan.patch(x, 0, z, 4) > 0.45 ? style.foot().at(plan.patch(x, 0, z, 1)) : Blocks.PACKED_MUD.defaultBlockState());
				if (rim && z < bed && z > 1) {
					plan.set(x, 1, z, HousePlan.slab(style.plankSlab(), false));
				}
			}
		}
		for (int x : new int[] {0, w - 1}) {
			for (int z = 1; z < bed; z++) {
				plan.set(x, 1, z, style.fence());
			}
			for (int y = 1; y <= 4; y++) {
				plan.set(x, y, 0, style.foot().at(plan.patch(x, y, 0, 1)));
			}
			plan.set(x, 5, 0, Blocks.CAMPFIRE);
		}
		for (int x = 4; x <= 10; x++) {
			plan.set(x, 0, -1, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
			plan.foot(x, -1);
		}
		Box back = new Box(0, bed, w - 1, 12);
		for (int x = 0; x < w; x++) {
			boolean post = x % 7 == 0;
			for (int z : new int[] {bed, 12}) {
				for (int y = 1; y <= 3; y++) {
					if (post) {
						plan.set(x, y, z, log(style.post(), Direction.Axis.Y));
					} else if (z == 12) {
						plan.set(x, y, z, y == 1 ? style.lower().at(plan.patch(x, y, z, 3)) : style.planks().defaultBlockState());
					}
				}
				plan.set(x, 4, z, log(style.beam(), Direction.Axis.X));
			}
		}
		for (int x : new int[] {0, w - 1}) {
			for (int z : new int[] {10, 11}) {
				for (int y = 1; y <= 3; y++) {
					plan.set(x, y, z, y == 1 ? style.lower().at(plan.patch(x, y, z, 3)) : style.planks().defaultBlockState());
				}
				plan.set(x, 4, z, log(style.beam(), Direction.Axis.Z));
			}
		}
		roofs.add(new Roof(back, 4, true, true, true));
		roof();
		for (int x : new int[] {1, 2, 12, 13}) {
			plan.set(x, 1, 11, Blocks.HAY_BLOCK);
		}
		plan.set(1, 2, 11, Blocks.HAY_BLOCK);
		plan.set(13, 2, 11, Blocks.HAY_BLOCK);
		for (int x : new int[] {5, 6}) {
			plan.set(x, 1, 11, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
		}
		for (int x : new int[] {8, 9}) {
			plan.set(x, 1, 11, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
		}
		hang(3, 3, 10);
		hang(11, 3, 10);
		plan.set(12, 1, 10, net.livingseasons.work.Work.POST.defaultBlockState().setValue(net.livingseasons.work.WorkPostBlock.FACING, Direction.NORTH).setValue(net.livingseasons.work.WorkPostBlock.JOB, net.livingseasons.work.Job.DRAGON_KEEPER));
	}

	/** A school: one large room with rows of benches, and in front of them the teacher's lectern between shelves of books. */
	void school() {
		int w = 9, d = 12;
		Box box = new Box(0, 0, w - 1, d - 1);
		base(box);
		storey(box, 1, 4, style.lower(), true);
		beam(box, 4);
		roofs.add(new Roof(box, 5, false, true, true));
		roof();
		door(4, 0, Direction.NORTH);
		lampBy(2, 2, 0, Direction.NORTH);
		lampBy(6, 2, 0, Direction.NORTH);
		for (int z : new int[] {3, 6, 9}) {
			window(0, 2, z, Direction.WEST, 1, true);
			window(w - 1, 2, z, Direction.EAST, 1, true);
		}
		window(3, 2, d - 1, Direction.SOUTH, 3, true);
		gable(4, 0, Direction.NORTH, 6);
		// Two rows of benches with desks, and in front of them the teacher.
		for (int z : new int[] {2, 4, 6}) {
			for (int x : new int[] {1, 2, 6, 7}) {
				plan.set(x, 1, z, HousePlan.stair(style.lintel(), Direction.NORTH, false));
				plan.set(x, 1, z + 1, HousePlan.slab(style.plankSlab(), true));
			}
		}
		plan.set(4, 1, 9, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.NORTH));
		for (int x : new int[] {1, 7}) {
			for (int y = 1; y <= 2; y++) {
				plan.set(x, y, d - 2, Blocks.BOOKSHELF);
			}
		}
		hang(4, 4, 4);
		hang(4, 4, 8);
		// An open turret on the ridge. It has a light and no bell, as people gather around bells.
		Block cover = style.roofSlabs().length == 0 ? style.plankSlab() : style.roofSlabs()[0];
		int top = 5;
		for (int y = 5; y < 24; y++) {
			if (plan.get(4, y, 4) != null && !plan.get(4, y, 4).isAir()) {
				top = y;
			}
		}
		for (int x = 3; x <= 5; x++) {
			for (int z = 3; z <= 5; z++) {
				for (int y = top; y > 5 && (plan.get(x, y, z) == null || plan.get(x, y, z).isAir()); y--) {
					plan.set(x, y, z, style.planks());
				}
				plan.set(x, top + 1, z, style.planks());
				if (x != 4 && z != 4) {
					plan.set(x, top + 2, z, style.fence());
					plan.set(x, top + 3, z, style.fence());
				}
				plan.set(x, top + 4, z, x == 4 && z == 4 ? style.planks().defaultBlockState() : HousePlan.slab(cover, false));
			}
		}
		plan.set(4, top + 5, 4, HousePlan.slab(cover, false));
		plan.set(4, top + 3, 4, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
	}

	/** A storehouse: the walls of a barn, with shelves of barrels on one side, chests on the other and a desk at the end. */
	void store() {
		int w = 9, d = 11;
		Box box = new Box(0, 0, w - 1, d - 1);
		base(box);
		storey(box, 1, 4, HouseStyle.Mix.wood(style.wood().planks()), true);
		around(box, (x, z, i, length, out) -> plan.set(x, 1, z, i == 0 || i == length - 1 ? style.post().defaultBlockState() : style.lower().at(plan.patch(x, 1, z, 3))));
		roofs.add(new Roof(box, 5, false, true, true));
		roof();
		for (int x = 3; x <= 5; x++) {
			for (int y = 1; y <= 3; y++) {
				plan.set(x, y, 0, Blocks.AIR);
			}
			plan.set(x, 0, 0, style.planks());
			plan.set(x, 4, 0, log(style.beam(), Direction.Axis.X));
			// A step in front, as wide as the way in.
			plan.set(x, 0, -1, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
			plan.foot(x, -1);
		}
		for (int y = 1; y <= 3; y++) {
			plan.set(2, y, -1, HousePlan.shutter(style.trapdoor(), Direction.NORTH));
			plan.set(6, y, -1, HousePlan.shutter(style.trapdoor(), Direction.NORTH));
		}
		for (int x = 1; x < w - 1; x++) {
			plan.set(x, 5, 5, log(style.beam(), Direction.Axis.X));
		}
		// Barrels on the left, two high, and pairs of chests on the right.
		for (int z = 2; z <= 8; z++) {
			for (int y = 1; y <= 2 && z != 5; y++) {
				plan.set(1, y, z, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.EAST));
			}
		}
		for (int z : new int[] {1, 3, 6, 8}) {
			BlockState chest = chest(Direction.WEST);
			plan.set(7, 1, z, chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
			plan.set(7, 1, z + 1, chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
			plan.set(7, 3, z, HousePlan.slab(style.plankSlab(), true));
			plan.set(7, 3, z + 1, HousePlan.slab(style.plankSlab(), true));
		}
		window(0, 2, 5, Direction.WEST, 1, true);
		window(8, 2, 5, Direction.EAST, 1, true);
		window(3, 2, d - 1, Direction.SOUTH, 3, true);
		plan.set(4, 1, 8, net.livingseasons.work.Work.DESK.defaultBlockState().setValue(net.livingseasons.work.StoreDeskBlock.FACING, Direction.NORTH));
		plan.set(2, 1, 9, Blocks.HAY_BLOCK);
		plan.set(6, 1, 9, Blocks.DECORATED_POT);
		rug(3, 4, 5, 6);
		hang(4, 4, 5);
		lampBy(2, 4, -1, Direction.NORTH);
	}

	/** What is kept in this climate. */
	EntityType<?> animal(int salt) {
		EntityType<?>[] kinds = switch (style.form()) {
			case TURF, ICE -> new EntityType<?>[] {EntityTypes.SHEEP, EntityTypes.GOAT};
			case CHALET -> new EntityType<?>[] {EntityTypes.GOAT, EntityTypes.COW, EntityTypes.COW};
			case STONE -> new EntityType<?>[] {EntityTypes.SHEEP, EntityTypes.SHEEP, EntityTypes.COW};
			case COURTYARD -> new EntityType<?>[] {EntityTypes.CAMEL, EntityTypes.GOAT};
			case PUEBLO -> new EntityType<?>[] {EntityTypes.SHEEP, EntityTypes.DONKEY, EntityTypes.CHICKEN};
			case ROUND -> new EntityType<?>[] {EntityTypes.HORSE, EntityTypes.COW, EntityTypes.SHEEP};
			case STILT, CHINA -> new EntityType<?>[] {EntityTypes.PIG, EntityTypes.CHICKEN};
			case JAPAN -> new EntityType<?>[] {EntityTypes.CHICKEN, EntityTypes.COW};
			default -> new EntityType<?>[] {EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.CHICKEN};
		};
		return kinds[pick(200 + salt, kinds.length)];
	}

	/** A tower to see far, and to be seen. */
	private void lookout() {
		int high = 9 + pick(1, 4);
		boolean flat = style.form().flat() || style.form().round();
		Box box = new Box(0, 0, 4, 4);
		base(box);
		if (flat) {
			plain(box, 1, high, style.lower());
		} else {
			storey(box, 1, high, style.lower(), true);
		}
		int top = high + 1;
		// The platform leans out on brackets.
		Box deck = box.grow(1);
		for (int x = deck.x0(); x <= deck.x1(); x++) {
			for (int z = deck.z0(); z <= deck.z1(); z++) {
				if (!box.inside(x, z)) {
					plan.set(x, top, z, style.planks());
				} else {
					plan.set(x, top, z, style.planks());
				}
			}
		}
		around(deck, (x, z, i, length, out) -> {
			boolean corner = i == 0 || i == length - 1;
			if (i % 2 == 0) {
				plan.set(x, top - 1, z, HousePlan.stair(style.vergeStairs(), out.getOpposite(), true));
			}
			plan.set(x, top + 1, z, corner ? style.post().defaultBlockState() : flat ? i % 2 == 0 ? style.upper().at(0.5) : HousePlan.slab(style.vergeSlab(), false) : style.fence().defaultBlockState());
			if (corner) {
				plan.set(x, top + 2, z, flat ? style.upper().at(0.5) : style.fence().defaultBlockState());
				plan.set(x, top + 3, z, flat ? HousePlan.slab(style.vergeSlab(), false) : style.fence().defaultBlockState());
			}
		});
		if (!flat) {
			if (style.form().eastern()) {
				roofs.add(new Roof(deck, top + 4, true, true, true, Shape.HIP));
				roof();
			} else {
				pyramid(deck, top + 4);
			}
			// A beam from side to side carries the lamp.
			for (int x = deck.x0(); x <= deck.x1(); x++) {
				plan.set(x, top + 4, 2, log(style.beam(), Direction.Axis.X));
			}
			hang(2, top + 3, 2);
		} else {
			for (int x = 1; x <= 3; x++) {
				for (int z = 1; z <= 3; z++) {
					plan.set(x, top + 4, z, HousePlan.slab(Blocks.WOOL_SLAB.pick((x + z & 1) == 0 ? style.color() : style.color2()), false));
				}
			}
			for (int[] c : new int[][] {{1, 1}, {3, 1}, {1, 3}, {3, 3}}) {
				for (int y = 1; y <= 3; y++) {
					plan.set(c[0], top + y, c[1], style.fence());
				}
			}
		}
		door(2, 0, Direction.NORTH);
		lampBy(3, 2, 0, Direction.NORTH);
		ladder(2, 3, 1, top);
		for (int y = 4; y < high; y += 4) {
			plan.set(0, y, 2, style.glass());
			plan.set(4, y, 2, style.glass());
			plan.set(2, y + 1, 0, style.glass());
		}
		treasure(1, 1, 1, Direction.SOUTH, "workshop");
	}

	/** A roofed well with a stone rim. */
	void well() {
		Box rim = new Box(0, 0, 4, 4);
		for (int x = -1; x <= 5; x++) {
			for (int z = -1; z <= 5; z++) {
				boolean corner = (x == -1 || x == 5) && (z == -1 || z == 5);
				if (!corner) {
					plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
					plan.foot(x, z);
				}
			}
		}
		for (int x = 0; x <= 4; x++) {
			for (int z = 0; z <= 4; z++) {
				boolean edge = !rim.inside(x, z), corner = (x == 0 || x == 4) && (z == 0 || z == 4);
				for (int y = -3; y <= 0; y++) {
					plan.set(x, y, z, edge || y == -3 ? style.foot().at(plan.patch(x, y, z, 1)) : Blocks.WATER.defaultBlockState());
				}
				if (corner) {
					plan.set(x, 1, z, style.lower().at(plan.patch(x, 1, z, 1)));
					for (int y = 2; y <= 3; y++) {
						plan.set(x, y, z, y == 2 && style.form() == Form.PLASTER ? style.chimneyWall().defaultBlockState() : style.fence().defaultBlockState());
					}
				} else if (edge) {
					Direction in = x == 0 ? Direction.EAST : x == 4 ? Direction.WEST : z == 0 ? Direction.SOUTH : Direction.NORTH;
					plan.set(x, 1, z, HousePlan.stair(style.lintel(), in, false));
				}
			}
		}
		if (style.form().flat() || style.form() == Form.ICE) {
			for (int x = 0; x <= 4; x++) {
				for (int z = 0; z <= 4; z++) {
					plan.set(x, 4, z, HousePlan.slab(style.form() == Form.ICE ? Blocks.SNOW_BRICK_SLAB : Blocks.WOOL_SLAB.pick((x + z & 1) == 0 ? style.color() : style.color2()), false));
				}
			}
			// The chain needs more than a slab to hang from.
			plan.set(2, 4, 2, style.beam());
		} else {
			pyramid(rim, 4);
			// A beam from side to side rests on the lowest ring of the roof and carries the chain.
			for (int x = 0; x <= 4; x++) {
				plan.set(x, 4, 2, log(style.beam(), Direction.Axis.X));
			}
		}
		plan.set(2, 3, 2, Blocks.IRON_CHAIN);
		plan.set(2, 2, 2, Blocks.IRON_CHAIN);
		plan.set(2, 1, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	/** A market stall under striped cloth. */
	void stall() {
		DyeColor[] cloths = {style.color(), style.color2(), DyeColor.RED, DyeColor.GREEN, DyeColor.BLUE};
		DyeColor one = cloths[pick(1, cloths.length)];
		for (int x : new int[] {0, 4}) {
			for (int z : new int[] {0, 2}) {
				plan.foot(x, z);
				plan.set(x, 0, z, style.foot().at(plan.roll(x, 0, z, 1)));
				for (int y = 1; y <= (z == 0 ? 2 : 3); y++) {
					plan.set(x, y, z, style.fence());
				}
			}
		}
		for (int x = 0; x <= 4; x++) {
			Block cloth = Blocks.WOOL.pick(x % 2 == 0 ? one : DyeColor.WHITE);
			plan.set(x, 3, 0, cloth);
			plan.set(x, 3, -1, HousePlan.slab(Blocks.WOOL_SLAB.pick(x % 2 == 0 ? one : DyeColor.WHITE), false));
			plan.set(x, 4, 1, cloth);
			plan.set(x, 4, 2, cloth);
			if (x > 0 && x < 4) {
				plan.set(x, 1, 0, x == 2 ? HousePlan.slab(style.plankSlab(), true) : log(style.wood().stripped(), Direction.Axis.Z));
			}
		}
		plan.set(0, 1, 1, Blocks.HAY_BLOCK);
		plan.set(4, 1, 1, new Block[] {Blocks.MELON, Blocks.PUMPKIN, Blocks.HAY_BLOCK}[(int) (plan.roll(1, 0, 0, 40) * 3)]);
		plan.set(4, 1, 2, Blocks.DECORATED_POT);
		pot(2, 2, 0);
		plan.set(2, 3, 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}}
