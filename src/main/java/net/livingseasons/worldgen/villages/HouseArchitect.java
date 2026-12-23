package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.HouseStyle.Pitch;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws houses. A house is made of wings, each a rectangle of walls with a roof of its own; where roofs meet, the higher one wins, so
 * corners and dormers fall into place by themselves.
 */
final class HouseArchitect {
	/** Outer walls of a part of the house, x0 to x1 and z0 to z1. */
	record Box(int x0, int z0, int x1, int z1) {
		Box grow(int by) {
			return new Box(x0 - by, z0 - by, x1 + by, z1 + by);
		}

		boolean has(int x, int z) {
			return x >= x0 && x <= x1 && z >= z0 && z <= z1;
		}

		boolean inside(int x, int z) {
			return x > x0 && x < x1 && z > z0 && z < z1;
		}
	}

	/**
	 * A gable roof.
	 *
	 * @param walls the walls it covers
	 * @param eave height of the lowest row, which hangs over the walls
	 * @param alongX whether the ridge runs along x
	 * @param low whether there is a gable at the end with the lower coordinate, and high at the other
	 */
	record Roof(Box walls, int eave, boolean alongX, boolean low, boolean high) {
	}

	private final HousePlan plan;
	private final HouseStyle style;
	private final List<Roof> roofs = new ArrayList<>();

	private HouseArchitect(HousePlan plan, HouseStyle style) {
		this.plan = plan;
		this.style = style;
	}

	enum Kind {
		COTTAGE, HOUSE, HALL, TERRACE, WELL, STALL
	}

	static HousePlan draw(Kind kind, HouseStyle style, long seed) {
		HousePlan plan = new HousePlan(seed);
		HouseArchitect architect = new HouseArchitect(plan, style);
		switch (kind) {
			case COTTAGE -> architect.cottage();
			case HOUSE -> architect.house();
			case HALL -> architect.hall();
			case TERRACE -> architect.terrace();
			case WELL -> architect.well();
			case STALL -> architect.stall();
		}
		return plan;
	}

	// ---------------------------------------------------------------- the houses

	/** One room under a big roof, with a porch and a chimney. */
	private void cottage() {
		Box body = new Box(0, 0, 8, 6);
		base(body);
		storey(body, 1, 3, style.lower(), true);
		roofs.add(new Roof(body, 4, true, true, true));
		roofs.add(new Roof(new Box(5, -2, 7, 1), 4, false, true, false));
		roof();
		porch(5, 7, -2, 3);
		door(6, 0, Direction.NORTH);
		window(2, 2, 0, Direction.NORTH, 2, true);
		window(3, 2, 6, Direction.SOUTH, 2, true);
		window(6, 2, 6, Direction.SOUTH, 1, true);
		window(8, 2, 3, Direction.EAST, 1, true);
		gable(8, 3, Direction.EAST, 5);
		chimney(-1, 3, Direction.WEST, roofTop(0, 3) + 2);
		hearth(0, 3, Direction.EAST);
		bed(7, 5, Direction.EAST);
		table(3, 4);
		shelf(1, 1);
		plan.set(1, 1, 5, chest(Direction.NORTH));
		plan.set(2, 1, 5, Blocks.CRAFTING_TABLE);
		rug(4, 2, 5, 3);
		hang(4, 3, 3);
	}

	/** Two floors and a side wing. The upper floor leans out over the street on beams. */
	private void house() {
		Box main = new Box(0, 0, 8, 8);
		Box wing = new Box(8, 3, 14, 8);
		base(main);
		base(wing);
		storey(main, 1, 3, style.lower(), true);
		storey(wing, 1, 3, style.lower(), true);
		Box upper = new Box(0, -1, 8, 8);
		jetty(upper, 4);
		storey(upper, 5, 3, style.upper(), false);
		roofs.add(new Roof(upper, 8, false, true, true));
		roofs.add(new Roof(wing, 4, true, false, true));
		roof();
		opening(8, 1, 5, 6);
		door(4, 0, Direction.NORTH);
		lampBy(6, 2, 0, Direction.NORTH);
		window(1, 2, 0, Direction.NORTH, 2, false);
		window(0, 2, 3, Direction.WEST, 1, true);
		window(3, 2, 8, Direction.SOUTH, 2, true);
		window(11, 2, 3, Direction.NORTH, 1, true);
		window(11, 2, 8, Direction.SOUTH, 1, true);
		window(2, 6, -1, Direction.NORTH, 1, true);
		window(6, 6, -1, Direction.NORTH, 1, true);
		window(0, 6, 2, Direction.WEST, 1, true);
		window(8, 6, 1, Direction.EAST, 1, true);
		window(4, 6, 8, Direction.SOUTH, 1, true);
		gable(4, -1, Direction.NORTH, 9);
		gable(4, 8, Direction.SOUTH, 9);
		gable(14, 5, Direction.EAST, 5);
		chimney(-1, 6, Direction.WEST, roofTop(3, 6) + 1);
		hearth(0, 6, Direction.EAST);
		ladder(7, 7, 1, 5);
		table(4, 5);
		shelf(1, 1);
		plan.set(1, 1, 2, chest(Direction.EAST));
		plan.set(13, 1, 4, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		plan.set(13, 1, 5, Blocks.CARTOGRAPHY_TABLE);
		plan.set(13, 1, 6, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.WEST));
		plan.set(13, 1, 7, Blocks.CRAFTING_TABLE);
		bedUp(1, 5, 1);
		bedUp(1, 5, 6);
		plan.set(7, 5, 1, chest(Direction.WEST));
		shelfUp(7, 5, 2);
		rugAt(3, 5, 2, 5, 5);
		hang(4, 3, 3);
		hang(4, 7, 4);
		hang(11, 3, 6);
	}

	/** The largest house: a long hall with a tower, for the innkeeper or the elder. */
	private void hall() {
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
		spire(tower, 12);
		// Between the front wing and the hall there is no wall.
		for (int x = 8; x <= 10; x++) {
			for (int y = 1; y <= 8; y++) {
				if (y != 5) {
					plan.set(x, y, 0, Blocks.AIR);
				}
			}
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
		for (int x = 5; x <= 13; x += 4) {
			table(x, 5);
			hang(x, 4, 4);
			hang(x, 7, 4);
		}
		for (int z = 1; z <= 2; z++) {
			plan.set(14, 1, z, HousePlan.slab(style.plankSlab(), true));
			plan.set(15, 1, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.WEST));
			plan.set(15, 2, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.WEST));
		}
		shelf(4, 7);
		plan.set(5, 1, 7, chest(Direction.NORTH));
		for (int x = 5; x <= 14; x += 3) {
			bedUp(x, 6, 6);
		}
		plan.set(4, 6, 7, chest(Direction.NORTH));
		rugAt(5, 6, 3, 13, 4);
	}

	/** A thick-walled house of hot lands, in steps, with roofs to sit on. */
	private void terrace() {
		Box main = new Box(0, 0, 12, 8);
		Box upper = new Box(0, 3, 7, 8);
		base(main);
		plain(main, 1, 4, style.lower());
		flat(main, 5);
		plain(upper, 6, 3, style.upper());
		flat(upper, 9);
		// Beams that carry the roofs stick out of the walls.
		for (int x = 2; x <= 10; x += 4) {
			beamEnd(x, 5, -1, Direction.Axis.Z);
			beamEnd(x, 5, 9, Direction.Axis.Z);
		}
		for (int x = 1; x <= 6; x += 5) {
			beamEnd(x, 9, 2, Direction.Axis.Z);
			beamEnd(x, 9, 9, Direction.Axis.Z);
		}
		for (int z = 2; z <= 6; z += 4) {
			beamEnd(13, 5, z, Direction.Axis.X);
		}
		// Buttresses make the corners look like they were shaped by hand.
		for (int[] c : new int[][] {{-1, 0}, {0, -1}, {12, -1}, {13, 0}, {13, 8}, {12, 9}, {-1, 8}, {0, 9}}) {
			for (int y = 0; y <= 2; y++) {
				plan.set(c[0], y, c[1], style.lower().at(plan.patch(c[0], y, c[1], 3)));
			}
			Direction in = c[0] < 0 ? Direction.EAST : c[0] > 12 ? Direction.WEST : c[1] < 0 ? Direction.SOUTH : Direction.NORTH;
			plan.set(c[0], 3, c[1], HousePlan.stair(style.vergeStairs(), in, false));
			plan.foot(c[0], c[1]);
		}
		door(4, 0, Direction.NORTH);
		doorArch(4, 0);
		awning(8, 10, 3, -1, Blocks.WOOL.pick(DyeColor.ORANGE), Blocks.WOOL.pick(DyeColor.WHITE));
		window(8, 2, 0, Direction.NORTH, 2, false);
		window(3, 2, 8, Direction.SOUTH, 1, true);
		window(8, 2, 8, Direction.SOUTH, 2, true);
		window(12, 2, 3, Direction.EAST, 2, true);
		window(0, 2, 4, Direction.WEST, 1, true);
		window(0, 7, 5, Direction.WEST, 2, true);
		window(3, 7, 8, Direction.SOUTH, 1, true);
		window(2, 7, 3, Direction.NORTH, 1, true);
		// The door to the lower roof, and a shady seat there.
		door(5, 6, 3, Direction.NORTH);
		for (int[] post : new int[][] {{9, 4}, {11, 4}, {9, 7}, {11, 7}}) {
			for (int y = 6; y <= 7; y++) {
				plan.set(post[0], y, post[1], style.fence());
			}
		}
		for (int x = 8; x <= 12; x++) {
			for (int z = 3; z <= 8; z++) {
				plan.set(x, 8, z, (x % 2 == 0 ? Blocks.CARPET.pick(DyeColor.ORANGE) : Blocks.CARPET.pick(DyeColor.WHITE)).defaultBlockState());
				plan.set(x, 7, z, z == 3 || z == 8 || x == 8 || x == 12 ? HousePlan.slab(style.plankSlab(), true) : style.trapdoor().defaultBlockState()
					.setValue(net.minecraft.world.level.block.TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
			}
		}
		plan.set(10, 6, 6, style.fence());
		plan.set(10, 7, 6, style.carpet());
		plan.set(10, 6, 7, HousePlan.stair(style.plankStairs(), Direction.SOUTH, false));
		pot(2, 6, 1);
		pot(11, 6, 1);
		pot(1, 6, 1);
		hearth(12, 6, Direction.WEST);
		ladder(1, 7, 1, 6);
		table(8, 5);
		shelf(1, 1);
		plan.set(2, 1, 1, chest(Direction.SOUTH));
		plan.set(10, 1, 1, Blocks.CRAFTING_TABLE);
		plan.set(11, 1, 1, Blocks.DECORATED_POT);
		rug(4, 3, 6, 5);
		bedUp(5, 6, 6);
		bedUp(3, 6, 6);
		hang(5, 4, 4);
		hang(4, 8, 5);
	}

	/** A roofed well with a stone rim. */
	private void well() {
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
						plan.set(x, y, z, y == 2 && style.pitch() == Pitch.SHALLOW ? style.chimneyWall().defaultBlockState() : style.fence().defaultBlockState());
					}
				} else if (edge) {
					Direction in = x == 0 ? Direction.EAST : x == 4 ? Direction.WEST : z == 0 ? Direction.SOUTH : Direction.NORTH;
					plan.set(x, 1, z, HousePlan.stair(style.lintel(), in, false));
				}
			}
		}
		pyramid(rim, 4);
		plan.set(2, 4, 2, style.beam());
		plan.set(2, 3, 2, Blocks.IRON_CHAIN);
		plan.set(2, 2, 2, Blocks.IRON_CHAIN);
		plan.set(2, 1, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	/** A market stall under striped cloth. */
	private void stall() {
		Block one = new Block[] {Blocks.WOOL.pick(DyeColor.RED), Blocks.WOOL.pick(DyeColor.GREEN), Blocks.WOOL.pick(DyeColor.YELLOW), Blocks.WOOL.pick(DyeColor.BLUE)}[(int) (plan.roll(0, 0, 0, 40) * 4)];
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
			Block cloth = x % 2 == 0 ? one : Blocks.WOOL.pick(DyeColor.WHITE);
			plan.set(x, 3, 0, cloth);
			plan.set(x, 3, -1, cloth == Blocks.WOOL.pick(DyeColor.WHITE) ? Blocks.CARPET.pick(DyeColor.WHITE) : carpet(one));
			plan.set(x, 4, 1, cloth);
			plan.set(x, 4, 2, cloth);
			if (x > 0 && x < 4) {
				plan.set(x, 1, 0, x == 2 ? HousePlan.slab(style.plankSlab(), true) : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
			}
		}
		plan.set(0, 1, 1, Blocks.HAY_BLOCK);
		plan.set(4, 1, 1, new Block[] {Blocks.MELON, Blocks.PUMPKIN, Blocks.HAY_BLOCK}[(int) (plan.roll(1, 0, 0, 40) * 3)]);
		plan.set(4, 1, 2, Blocks.COMPOSTER);
		pot(2, 2, 0);
		plan.set(2, 3, 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private static Block carpet(Block wool) {
		return wool == Blocks.WOOL.pick(DyeColor.RED) ? Blocks.CARPET.pick(DyeColor.RED) : wool == Blocks.WOOL.pick(DyeColor.GREEN) ? Blocks.CARPET.pick(DyeColor.GREEN) : wool == Blocks.WOOL.pick(DyeColor.YELLOW) ? Blocks.CARPET.pick(DyeColor.YELLOW) : Blocks.CARPET.pick(DyeColor.BLUE);
	}

	// ---------------------------------------------------------------- walls

	/** The footing, half a step wider than the walls, and the floor inside. */
	private void base(Box box) {
		for (int x = box.x0; x <= box.x1; x++) {
			for (int z = box.z0; z <= box.z1; z++) {
				plan.foot(x, z);
				if (box.inside(x, z)) {
					plan.set(x, 0, z, style.planks());
				} else if (plan.get(x, 0, z) == null) {
					plan.set(x, 0, z, style.foot().at(plan.patch(x, 0, z, 1)));
				}
			}
		}
	}

	private void floor(Box box, int y) {
		for (int x = box.x0 + 1; x < box.x1; x++) {
			for (int z = box.z0 + 1; z < box.z1; z++) {
				plan.set(x, y, z, style.planks());
			}
		}
	}

	private interface Wall {
		/** @param i place along the wall from 0 to length - 1 */
		void at(int x, int z, int i, int length, Direction out);
	}

	private void around(Box box, Wall wall) {
		int wide = box.x1 - box.x0 + 1, deep = box.z1 - box.z0 + 1;
		for (int i = 0; i < wide; i++) {
			wall.at(box.x0 + i, box.z0, i, wide, Direction.NORTH);
			wall.at(box.x0 + i, box.z1, i, wide, Direction.SOUTH);
		}
		for (int i = 1; i < deep - 1; i++) {
			wall.at(box.x0, box.z0 + i, i, deep, Direction.WEST);
			wall.at(box.x1, box.z0 + i, i, deep, Direction.EAST);
		}
	}

	/** Walls with posts at the corners and a beam on top. Clears the room, but not what other wings built in it. */
	private void storey(Box box, int y0, int height, HouseStyle.Mix mix, boolean stone) {
		boolean framed = style.timbered() && (!stone || mix == style.upper());
		for (int x = box.x0 + 1; x < box.x1; x++) {
			for (int z = box.z0 + 1; z < box.z1; z++) {
				for (int y = y0; y < y0 + height; y++) {
					plan.set(x, y, z, Blocks.AIR);
				}
			}
		}
		around(box, (x, z, i, length, out) -> {
			boolean corner = i == 0 || i == length - 1;
			// Posts divide the wall evenly, about every four blocks.
			int bays = Math.max(1, Math.round((length - 1) / 4f));
			boolean post = false;
			for (int b = 0; b <= bays; b++) {
				post |= i == Math.round((length - 1) * b / (float) bays);
			}
			for (int y = y0; y < y0 + height; y++) {
				BlockState state = corner || framed && post ? style.post().defaultBlockState() : mix.at(plan.patch(x, y, z, 3));
				plan.set(x, y, z, state);
			}
		});
		beam(box, y0 + height);
	}

	/** Walls without a frame, for mud. */
	private void plain(Box box, int y0, int height, HouseStyle.Mix mix) {
		plan.air(box.x0 + 1, y0, box.z0 + 1, box.x1 - 1, y0 + height - 1, box.z1 - 1);
		around(box, (x, z, i, length, out) -> {
			for (int y = y0; y < y0 + height; y++) {
				// Bricks below, smoother mud further up, and a painted band under the roof.
				double roll = plan.patch(x, y, z, 3) * 0.75 + 0.25 * (y - y0) / height;
				plan.set(x, y, z, y == y0 + height - 1 && i % 4 != 0 ? Blocks.DYED_TERRACOTTA.pick(i % 4 == 2 ? DyeColor.WHITE : DyeColor.ORANGE).defaultBlockState() : mix.at(roll));
			}
		});
	}

	private void beam(Box box, int y) {
		around(box, (x, z, i, length, out) -> {
			boolean corner = i == 0 || i == length - 1;
			if (corner) {
				plan.set(x, y, z, style.post());
			} else {
				plan.set(x, y, z, log(style.beam(), out.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z));
			}
		});
	}

	private static BlockState log(Block log, Direction.Axis axis) {
		BlockState state = log.defaultBlockState();
		return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, axis) : state;
	}

	/** The floor of a storey that leans out over the one below, on carved beam ends. */
	private void jetty(Box box, int y) {
		for (int x = box.x0; x <= box.x1; x++) {
			for (int z = box.z0; z <= box.z1; z++) {
				boolean under = plan.get(x, y - 1, z) != null;
				if (box.inside(x, z)) {
					plan.set(x, y, z, style.planks());
				} else {
					boolean northSouth = z == box.z0 || z == box.z1;
					plan.set(x, y, z, log(style.beam(), northSouth ? Direction.Axis.X : Direction.Axis.Z));
				}
				if (!under && !box.inside(x, z) && (x - box.x0) % 2 == 0) {
					Direction in = z == box.z0 ? Direction.SOUTH : z == box.z1 ? Direction.NORTH : x == box.x0 ? Direction.EAST : Direction.WEST;
					plan.set(x, y - 1, z, HousePlan.stair(style.vergeStairs(), in, true));
				}
			}
		}
	}

	private void beamEnd(int x, int y, int z, Direction.Axis axis) {
		plan.set(x, y, z, log(style.beam(), axis));
	}

	/** A gap in a wall between two rooms. */
	private void opening(int x, int y, int z0, int z1) {
		for (int z = z0; z <= z1; z++) {
			for (int up = 0; up < 2; up++) {
				plan.set(x, y + up, z, Blocks.AIR);
			}
			plan.set(x, 0, z, style.planks());
		}
	}

	// ---------------------------------------------------------------- roofs

	/** Height of the stair in a row of a roof, counted from the eave: 0 for the row outside the wall. */
	private int rise(int row) {
		return switch (style.pitch()) {
			case SHALLOW -> row / 2;
			case NORMAL -> row;
			// Flat at the eave, then steep, like roofs that let snow slide off.
			case STEEP -> row <= 1 ? row : 1 + (row - 1) * 3 / 2;
		};
	}

	private record Row(int y, int below, int row, boolean middle, Direction up, boolean verge) {
	}

	/** What a roof has in a column, or null. */
	private Row row(Roof roof, int x, int z) {
		Box all = roof.walls.grow(1);
		if (!all.has(x, z)) {
			return null;
		}
		int across = roof.alongX ? z - all.z0 : x - all.x0, width = (roof.alongX ? all.z1 - all.z0 : all.x1 - all.x0) + 1;
		int along = roof.alongX ? x - all.x0 : z - all.z0, length = (roof.alongX ? all.x1 - all.x0 : all.z1 - all.z0) + 1;
		if (along == 0 && !roof.low || along == length - 1 && !roof.high) {
			return null;
		}
		int row = Math.min(across, width - 1 - across);
		boolean middle = width % 2 == 1 && row == width / 2;
		Direction up = roof.alongX ? across < width / 2 ? Direction.SOUTH : Direction.NORTH : across < width / 2 ? Direction.EAST : Direction.WEST;
		return new Row(roof.eave + rise(row), row == 0 ? roof.eave + rise(0) : roof.eave + rise(row - 1) + 1, row, middle, up,
			along == 0 || along == length - 1);
	}

	/** Height of the topmost roof block over a column. */
	private int roofTop(int x, int z) {
		int top = 0;
		for (Roof roof : roofs) {
			Row row = row(roof, x, z);
			if (row != null) {
				top = Math.max(top, row.y);
			}
		}
		return top;
	}

	private void roof() {
		int x0 = 99, x1 = -99, z0 = 99, z1 = -99;
		for (Roof roof : roofs) {
			x0 = Math.min(x0, roof.walls.x0 - 1);
			x1 = Math.max(x1, roof.walls.x1 + 1);
			z0 = Math.min(z0, roof.walls.z0 - 1);
			z1 = Math.max(z1, roof.walls.z1 + 1);
		}
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				Row best = null;
				Roof from = null;
				for (Roof roof : roofs) {
					Row row = row(roof, x, z);
					// Where a lower roof runs under a wall of the same house, that wall stays.
					if (row != null && (best == null || row.y > best.y)) {
						best = row;
						from = roof;
					}
				}
				if (best == null) {
					continue;
				}
				boolean covered = false;
				for (Roof roof : roofs) {
					covered |= roof != from && roof.eave > best.y && roof.walls.has(x, z);
				}
				if (covered) {
					continue;
				}
				// Attic, and the gable walls that close it.
				if (from.walls.has(x, z)) {
					boolean end = from.alongX ? x == from.walls.x0 && from.low || x == from.walls.x1 && from.high : z == from.walls.z0 && from.low || z == from.walls.z1 && from.high;
					for (int y = from.eave + 1; y < best.below; y++) {
						if (end) {
							boolean post = style.timbered() && best.middle;
							plan.set(x, y, z, post ? style.post().defaultBlockState() : (style.timbered() || from.eave > 5 ? style.upper() : style.lower()).at(plan.patch(x, y, z, 3)));
						} else if (plan.get(x, y, z) == null) {
							plan.set(x, y, z, Blocks.AIR);
						}
					}
				}
				tile(x, z, best, from);
			}
		}
	}

	private void tile(int x, int z, Row row, Roof roof) {
		double roll = plan.roll(x, row.y, z, 7);
		Block stairs = row.verge ? style.vergeStairs() : style.roofStairs()[(int) (plan.patch(x, row.y, z, 8) * style.roofStairs().length)];
		Block slab = row.verge ? style.vergeSlab() : style.roofSlabs()[(int) (plan.patch(x, row.y, z, 8) * style.roofSlabs().length)];
		if (style.pitch() == Pitch.SHALLOW) {
			boolean top = row.row % 2 == 1;
			plan.set(x, row.y, z, HousePlan.slab(slab, top));
			if (row.middle && top) {
				plan.set(x, row.y + 1, z, HousePlan.slab(style.vergeSlab(), false));
			}
			return;
		}
		for (int y = Math.min(row.below, row.y); y < row.y; y++) {
			plan.set(x, y, z, row.verge ? style.verge().defaultBlockState() : style.roof().at(roll));
		}
		if (row.middle) {
			// The ridge.
			if (row.row > 0) {
				plan.set(x, row.y, z, row.verge ? log(style.beam(), roof.alongX ? Direction.Axis.X : Direction.Axis.Z) : style.roof().at(roll));
				plan.set(x, row.y + 1, z, HousePlan.slab(style.vergeSlab(), false));
			}
			return;
		}
		plan.set(x, row.y, z, HousePlan.stair(stairs, row.up, false));
		if (row.verge && row.row > 0) {
			// A second board under the edge, so that it does not look thin.
			int under = Math.min(row.below, row.y) - 1;
			if (plan.open(x, under, z)) {
				plan.set(x, under, z, HousePlan.stair(style.vergeStairs(), row.up.getOpposite(), true));
			}
		}
	}

	/** A pointed roof over a square tower. */
	private void spire(Box box, int y) {
		Box ring = box.grow(1);
		int height = y;
		while (ring.x0 <= ring.x1 && ring.z0 <= ring.z1) {
			Box now = ring;
			int at = height;
			boolean outermost = ring.x0 == box.x0 - 1;
			int steps = outermost || style.pitch() != Pitch.STEEP ? 1 : 2;
			for (int up = 0; up < steps; up++) {
				boolean last = up == steps - 1;
				for (int x = now.x0; x <= now.x1; x++) {
					for (int z = now.z0; z <= now.z1; z++) {
						boolean edgeX = x == now.x0 || x == now.x1, edgeZ = z == now.z0 || z == now.z1;
						if (!edgeX && !edgeZ) {
							plan.set(x, at + up, z, Blocks.AIR);
							continue;
						}
						Direction in = z == now.z0 ? Direction.SOUTH : z == now.z1 ? Direction.NORTH : x == now.x0 ? Direction.EAST : Direction.WEST;
						double roll = plan.patch(x, at + up, z, 8);
						Block stairs = outermost ? style.vergeStairs() : style.roofStairs()[(int) (roll * style.roofStairs().length)];
						plan.set(x, at + up, z, last ? HousePlan.stair(stairs, in, false) : style.roof().at(roll));
					}
				}
			}
			height += steps;
			ring = ring.grow(-1);
		}
		for (int x = box.x0 + 2; x <= box.x1 - 2; x++) {
			for (int z = box.z0 + 2; z <= box.z1 - 2; z++) {
				plan.set(x, height - 1, z, style.roof().at(0.2));
			}
		}
		plan.set((box.x0 + box.x1) / 2, height, (box.z0 + box.z1) / 2, style.chimneyWall());
		plan.set((box.x0 + box.x1) / 2, height + 1, (box.z0 + box.z1) / 2, Blocks.LIGHTNING_ROD.weathering().pick(net.minecraft.world.level.block.WeatheringCopper.WeatherState.UNAFFECTED));
	}

	/** A small roof with four sides. */
	private void pyramid(Box box, int y) {
		Box ring = box.grow(1);
		while (ring.x0 < ring.x1) {
			Box now = ring;
			boolean outermost = ring.x0 == box.x0 - 1;
			int at = y++;
			around(now, (x, z, i, length, out) -> plan.set(x, at, z, HousePlan.stair(outermost ? style.vergeStairs() : style.roofStairs()[0], out.getOpposite(), false)));
			ring = ring.grow(-1);
		}
		plan.set(ring.x0, y, ring.z0, HousePlan.slab(style.vergeSlab(), false));
		plan.set(ring.x0, y - 1, ring.z0, style.roof().at(0.1));
	}

	/** A flat roof with a rim. */
	private void flat(Box box, int y) {
		for (int x = box.x0; x <= box.x1; x++) {
			for (int z = box.z0; z <= box.z1; z++) {
				if (box.inside(x, z)) {
					plan.set(x, y, z, plan.patch(x, y, z, 9) < 0.4 ? Blocks.TERRACOTTA : Blocks.PACKED_MUD);
				} else {
					plan.set(x, y, z, style.upper().at(plan.patch(x, y, z, 3)));
				}
			}
		}
		around(box, (x, z, i, length, out) -> {
			boolean corner = i == 0 || i == length - 1;
			plan.set(x, y + 1, z, corner ? Blocks.MUD_BRICKS.defaultBlockState() : i % 2 == 0 ? HousePlan.slab(style.vergeSlab(), false) : style.chimneyWall().defaultBlockState());
			if (corner) {
				plan.set(x, y + 2, z, HousePlan.slab(style.vergeSlab(), false));
			}
		});
	}

	// ---------------------------------------------------------------- doors, windows, chimneys

	private void door(int x, int z, Direction out) {
		door(x, 1, z, out);
		plan.set(x, 0, z, style.planks());
		// A step in front.
		plan.set(x + out.getStepX(), 0, z + out.getStepZ(), HousePlan.stair(style.lintel(), out.getOpposite(), false));
		plan.foot(x + out.getStepX(), z + out.getStepZ());
	}

	private void door(int x, int y, int z, Direction out) {
		BlockState door = style.door().defaultBlockState().setValue(DoorBlock.FACING, out.getOpposite()).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
		plan.set(x, y, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		plan.set(x, y + 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	/** A round arch of stone around a door to the north. */
	private void doorArch(int x, int z) {
		for (int side : new int[] {-1, 1}) {
			for (int y = 1; y <= 2; y++) {
				plan.set(x + side, y, z - 1, style.foot().at(plan.patch(x + side, y, z, 1)));
			}
			plan.foot(x + side, z - 1);
			plan.set(x + side, 0, z - 1, style.foot().at(0.5));
			plan.set(x + side, 3, z - 1, HousePlan.stair(style.lintel(), side < 0 ? Direction.EAST : Direction.WEST, false));
		}
		plan.set(x, 3, z - 1, HousePlan.slab(slabOf(style.lintel()), true));
		plan.set(x, 0, z - 1, style.foot().at(0.5));
		plan.set(x, 0, z - 2, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
		plan.foot(x, z - 2);
	}

	private static Block slabOf(Block stairs) {
		return stairs == Blocks.STONE_BRICK_STAIRS ? Blocks.STONE_BRICK_SLAB : stairs == Blocks.POLISHED_ANDESITE_STAIRS ? Blocks.POLISHED_ANDESITE_SLAB
			: stairs == Blocks.DIORITE_STAIRS ? Blocks.DIORITE_SLAB : Blocks.MUD_BRICK_SLAB;
	}

	/** Posts and floor under a roof in front of the door. */
	private void porch(int x0, int x1, int z, int height) {
		for (int x = x0; x <= x1; x++) {
			for (int front = z; front < 0; front++) {
				plan.set(x, 0, front, style.foot().at(plan.patch(x, 0, front, 1)));
				plan.foot(x, front);
			}
			plan.set(x, height + 1, z, log(style.beam(), Direction.Axis.X));
		}
		for (int x : new int[] {x0, x1}) {
			plan.set(x, 1, z, style.lower().at(plan.patch(x, 1, z, 3)));
			for (int y = 2; y <= height; y++) {
				plan.set(x, y, z, style.fence());
			}
			for (int back = z + 1; back < 0; back++) {
				plan.set(x, 1, back, style.fence());
				plan.set(x, height + 1, back, log(style.beam(), Direction.Axis.Z));
			}
		}
		int middle = (x0 + x1) / 2;
		plan.set(middle, height, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		plan.set(middle, 0, z - 1, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
		plan.foot(middle, z - 1);
	}

	/**
	 * A window two blocks high, with a stone head and, if there is room, shutters and flowers.
	 *
	 * @param x the first column, going on towards higher coordinates
	 */
	private void window(int x, int y, int z, Direction out, int wide, boolean dressed) {
		int ax = out.getAxis() == Direction.Axis.Z ? 1 : 0, az = 1 - ax;
		int ox = out.getStepX(), oz = out.getStepZ();
		for (int i = 0; i < wide; i++) {
			int wx = x + ax * i, wz = z + az * i;
			plan.set(wx, y, wz, style.glass());
			plan.set(wx, y + 1, wz, style.glass());
			if (dressed) {
				plan.add(wx + ox, y - 1, wz + oz, HousePlan.stair(style.vergeStairs(), out.getOpposite(), true));
				if (plan.open(wx + ox, y, wz + oz)) {
					plan.set(wx + ox, y, wz + oz, style.pots()[(int) (plan.roll(wx, y, wz, 21) * style.pots().length)]);
				}
			}
		}
		if (dressed) {
			for (int side : new int[] {-1, wide}) {
				for (int up = 0; up < 2; up++) {
					plan.add(x + ax * side + ox, y + up, z + az * side + oz, HousePlan.shutter(style.trapdoor(), out));
				}
			}
		}
	}

	/** A small window high up under the roof. */
	private void gable(int x, int z, Direction out, int y) {
		for (int up = 0; up < (style.pitch() == Pitch.STEEP ? 2 : 1); up++) {
			BlockState there = plan.get(x, y + up, z);
			if (there != null && !there.isAir()) {
				plan.set(x, y + up, z, style.glass());
			}
		}
	}

	/** A chimney on the outside of a wall, wide at the hearth and narrow at the top. */
	private void chimney(int x, int z, Direction out, int top) {
		int ax = out.getAxis() == Direction.Axis.Z ? 1 : 0, az = 1 - ax;
		for (int y = 0; y <= top; y++) {
			for (int side = -1; side <= 1; side++) {
				int cx = x + ax * side, cz = z + az * side;
				if (side == 0 || y <= 2) {
					plan.set(cx, y, cz, style.chimney().at(plan.patch(cx, y, cz, 5)));
				} else if (y == 3) {
					Direction in = ax == 1 ? side < 0 ? Direction.EAST : Direction.WEST : side < 0 ? Direction.SOUTH : Direction.NORTH;
					plan.set(cx, y, cz, HousePlan.stair(style.lintel(), in, false));
				}
				plan.foot(cx, cz);
			}
		}
		plan.set(x, top, z, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			plan.set(x + side.getStepX(), top, z + side.getStepZ(), HousePlan.shutter(style.trapdoor(), side));
		}
	}

	/** The fire inside, in the wall next to the chimney. */
	private void hearth(int x, int z, Direction in) {
		int ax = in.getAxis() == Direction.Axis.Z ? 1 : 0, az = 1 - ax;
		for (int side = -1; side <= 1; side++) {
			for (int y = 0; y <= 3; y++) {
				if (side != 0 || y != 1) {
					plan.set(x + ax * side, y, z + az * side, style.chimney().at(plan.patch(x + side, y, z, 5)));
				}
			}
		}
		plan.set(x, 1, z, Blocks.CAMPFIRE);
		plan.set(x, 2, z, HousePlan.stair(style.lintel(), in.getOpposite(), true));
		plan.set(x + in.getStepX(), 0, z + in.getStepZ(), style.chimney().at(0.5));
	}

	/** Cloth over a window or a door to the north. */
	private void awning(int x0, int x1, int y, int z, Block one, Block two) {
		for (int x = x0 - 1; x <= x1; x++) {
			Block cloth = (x - x0 & 1) == 0 ? one : two;
			plan.set(x, y, z, cloth);
			plan.set(x, y, z - 1, cloth == Blocks.WOOL.pick(DyeColor.WHITE) ? Blocks.CARPET.pick(DyeColor.WHITE) : Blocks.CARPET.pick(DyeColor.ORANGE));
		}
		for (int x : new int[] {x0 - 1, x1}) {
			plan.set(x, y - 1, z - 1, style.fence());
			plan.set(x, y - 2, z - 1, style.fence());
			plan.set(x, 0, z - 1, style.foot().at(0.5));
			plan.set(x, y, z - 1, style.fence());
			plan.foot(x, z - 1);
		}
	}

	private void lampBy(int x, int y, int z, Direction out) {
		int ox = x + out.getStepX(), oz = z + out.getStepZ();
		if (plan.open(ox, y, oz)) {
			plan.set(ox, y + 1, oz, HousePlan.stair(style.vergeStairs(), out.getOpposite(), true));
			plan.set(ox, y, oz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
	}

	// ---------------------------------------------------------------- inside

	private void hang(int x, int y, int z) {
		plan.set(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private void bed(int x, int z, Direction head) {
		plan.set(x, 1, z, style.bed().defaultBlockState().setValue(BedBlock.FACING, head).setValue(BedBlock.PART, BedPart.HEAD));
		plan.set(x - head.getStepX(), 1, z - head.getStepZ(), style.bed().defaultBlockState().setValue(BedBlock.FACING, head).setValue(BedBlock.PART, BedPart.FOOT));
	}

	/** A bed upstairs, its foot towards the front. */
	private void bedUp(int x, int y, int z) {
		plan.set(x, y, z + 1, style.bed().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
		plan.set(x, y, z, style.bed().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT));
	}

	private void table(int x, int z) {
		plan.set(x, 1, z, style.fence());
		plan.set(x, 2, z, style.carpet());
		plan.set(x - 1, 1, z, HousePlan.stair(style.plankStairs(), Direction.WEST, false));
		plan.set(x + 1, 1, z, HousePlan.stair(style.plankStairs(), Direction.EAST, false));
	}

	private void shelf(int x, int z) {
		plan.set(x, 1, z, Blocks.BOOKSHELF);
		plan.set(x, 2, z, style.pots()[0]);
	}

	private void shelfUp(int x, int y, int z) {
		plan.set(x, y, z, Blocks.BOOKSHELF);
		plan.set(x, y + 1, z, Blocks.BOOKSHELF);
	}

	private void rug(int x0, int z0, int x1, int z1) {
		rugAt(x0, 1, z0, x1, z1);
	}

	private void rugAt(int x0, int y, int z0, int x1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				plan.add(x, y, z, style.carpet().defaultBlockState());
			}
		}
	}

	private static BlockState chest(Direction front) {
		return Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front);
	}

	/** Against the wall to the south. */
	private void ladder(int x, int z, int y0, int y1) {
		for (int y = y0; y <= y1; y++) {
			plan.set(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
		}
	}

	private void pot(int x, int y, int z) {
		plan.set(x, y, z, style.pots()[(int) (plan.roll(x, y, z, 22) * style.pots().length)]);
	}
}
