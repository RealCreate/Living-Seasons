package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.HouseStyle.Pitch;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.BlockPos;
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
class HouseArchitect {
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

	enum Shape {
		GABLE,
		/** Slopes on all four sides, with a small gable at the top of the short ones if the roof is long enough. */
		HIP,
		/** End walls that rise above the roof in steps. */
		STEPPED
	}

	/**
	 * A roof with a ridge.
	 *
	 * @param walls the walls it covers
	 * @param eave height of the beam on those walls
	 * @param alongX whether the ridge runs along x
	 * @param low whether the roof ends at the lower coordinate, or runs on into another one, and high at the other
	 */
	record Roof(Box walls, int eave, boolean alongX, boolean low, boolean high, Shape shape) {
		Roof(Box walls, int eave, boolean alongX, boolean low, boolean high) {
			this(walls, eave, alongX, low, high, Shape.GABLE);
		}
	}

	final HousePlan plan;
	final HouseStyle style;
	final List<Roof> roofs = new ArrayList<>();

	HouseArchitect(HousePlan plan, HouseStyle style) {
		this.plan = plan;
		this.style = style;
	}

	/** The same choice, from 0 to n - 1, whenever this house is drawn. */
	int pick(int salt, int n) {
		return (int) (plan.roll(salt, 7, 1, 90) * n);
	}

	boolean chance(int salt, double share) {
		return plan.roll(salt, 9, 2, 91) < share;
	}

	// ---------------------------------------------------------------- walls

	/** The footing, half a step wider than the walls, and the floor inside. */
	void base(Box box) {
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

	void floor(Box box, int y) {
		for (int x = box.x0 + 1; x < box.x1; x++) {
			for (int z = box.z0 + 1; z < box.z1; z++) {
				plan.set(x, y, z, style.planks());
			}
		}
	}

	interface Wall {
		/** @param i place along the wall from 0 to length - 1 */
		void at(int x, int z, int i, int length, Direction out);
	}

	void around(Box box, Wall wall) {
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
	void storey(Box box, int y0, int height, HouseStyle.Mix mix, boolean stone) {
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
				Direction.Axis along = out.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
				BlockState state = wall(mix, x, y, z, along);
				if (corner && isLog(state) && style.form() == HouseStyle.Form.LOG) {
					// Logs cross here, and their ends stick out by turns.
					boolean onX = (y & 1) == 0;
					plan.set(x, y, z, log(state.getBlock(), onX ? Direction.Axis.X : Direction.Axis.Z));
					plan.add(onX ? x == box.x0 ? x - 1 : x + 1 : x, y, onX ? z : z == box.z0 ? z - 1 : z + 1, log(style.wood().log(), onX ? Direction.Axis.X : Direction.Axis.Z));
				} else {
					plan.set(x, y, z, corner || framed && post ? style.post().defaultBlockState() : state);
				}
			}
		});
		beam(box, y0 + height);
	}

	/** Walls without a frame, for mud. */
	void plain(Box box, int y0, int height, HouseStyle.Mix mix) {
		plan.air(box.x0 + 1, y0, box.z0 + 1, box.x1 - 1, y0 + height - 1, box.z1 - 1);
		around(box, (x, z, i, length, out) -> {
			for (int y = y0; y < y0 + height; y++) {
				// Bricks below, smoother mud further up, and a painted band under the roof.
				double roll = plan.patch(x, y, z, 3) * 0.75 + 0.25 * (y - y0) / height;
				plan.set(x, y, z, y == y0 + height - 1 && i % 4 != 0 ? Blocks.DYED_TERRACOTTA.pick(i % 4 == 2 ? style.color2() : style.color()).defaultBlockState() : mix.at(roll));
			}
		});
	}

	/** One block of a wall. Logs in it lie along the wall. */
	BlockState wall(HouseStyle.Mix mix, int x, int y, int z, Direction.Axis along) {
		BlockState state = mix.at(plan.patch(x, y, z, 3));
		return isLog(state) ? log(state.getBlock(), along) : state;
	}

	static boolean isLog(BlockState state) {
		return state.hasProperty(RotatedPillarBlock.AXIS) && state.is(net.minecraft.tags.BlockTags.LOGS);
	}

	void beam(Box box, int y) {
		around(box, (x, z, i, length, out) -> {
			boolean corner = i == 0 || i == length - 1;
			if (corner) {
				plan.set(x, y, z, style.post());
			} else {
				plan.set(x, y, z, log(style.beam(), out.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z));
			}
		});
	}

	static BlockState log(Block log, Direction.Axis axis) {
		BlockState state = log.defaultBlockState();
		return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, axis) : state;
	}

	/** The floor of a storey that leans out over the one below, on carved beam ends. */
	void jetty(Box box, int y) {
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

	void beamEnd(int x, int y, int z, Direction.Axis axis) {
		plan.set(x, y, z, log(style.beam(), axis));
	}

	/** A gap in a wall between two rooms. */
	void opening(int x, int y, int z0, int z1) {
		for (int z = z0; z <= z1; z++) {
			for (int up = 0; up < 2; up++) {
				plan.set(x, y + up, z, Blocks.AIR);
			}
			plan.set(x, 0, z, style.planks());
		}
	}

	// ---------------------------------------------------------------- roofs

	/** Height of a row of a roof above its lowest one. */
	private int rise(int row) {
		return switch (style.pitch()) {
			case TURF, SHALLOW -> row / 2;
			case NORMAL -> row;
			// Flat at the eave, then steep, like roofs that let snow slide off.
			case STEEP -> row <= 1 ? row : 1 + (row - 1) * 3 / 2;
			case SWEPT -> row <= 1 ? 0 : row <= 5 ? row - 1 : 4 + (row - 5) * 3 / 2;
		};
	}

	private int height(Roof roof, int row) {
		return roof.eave + rise(row) + rise(1) - rise(style.over());
	}

	/**
	 * @param y the tile itself
	 * @param below what is under it down to the next row is filled up
	 * @param end whether the wall under this column closes the attic
	 */
	private record Row(int y, int below, int row, boolean middle, Direction up, boolean verge, boolean end, boolean corner) {
	}

	/** What a roof has in a column, or null. */
	private Row row(Roof roof, int x, int z) {
		int over = style.over();
		Box all = roof.walls.grow(over);
		if (!all.has(x, z)) {
			return null;
		}
		int across = roof.alongX ? z - all.z0 : x - all.x0, width = (roof.alongX ? all.z1 - all.z0 : all.x1 - all.x0) + 1;
		int along = roof.alongX ? x - all.x0 : z - all.z0, length = (roof.alongX ? all.x1 - all.x0 : all.z1 - all.z0) + 1;
		if (along < over && !roof.low || along >= length - over && !roof.high) {
			return null;
		}
		int row = Math.min(across, width - 1 - across);
		boolean middle = width % 2 == 1 && row == width / 2;
		Direction up = roof.alongX ? across < width / 2 ? Direction.SOUTH : Direction.NORTH : across < width / 2 ? Direction.EAST : Direction.WEST;
		int fromEnd = Math.min(roof.low ? along : 99, roof.high ? length - 1 - along : 99);
		if (roof.shape == Shape.HIP) {
			int hip = Math.min(over + 2, width / 2 + 1);
			if (fromEnd < hip && fromEnd <= row) {
				Direction in = roof.alongX ? along == fromEnd ? Direction.EAST : Direction.WEST : along == fromEnd ? Direction.SOUTH : Direction.NORTH;
				boolean top = fromEnd == row && middle;
				return new Row(height(roof, fromEnd), fromEnd == 0 ? height(roof, 0) : height(roof, fromEnd - 1) + 1, fromEnd, top, in, fromEnd == 0, false, fromEnd == 0 && row == 0);
			}
			boolean gable = fromEnd == hip;
			return new Row(height(roof, row), gable ? height(roof, hip - 1) + 1 : row == 0 ? height(roof, 0) : height(roof, row - 1) + 1, row, middle, up, gable || row == 0, false, false);
		}
		if (roof.shape == Shape.STEPPED && fromEnd < over) {
			return null;
		}
		return new Row(height(roof, row), row == 0 ? height(roof, 0) : height(roof, row - 1) + 1, row, middle, up, fromEnd == 0, fromEnd == over, false);
	}

	/** Height of the topmost roof block over a column. */
	int roofTop(int x, int z) {
		int top = 0;
		for (Roof roof : roofs) {
			Row row = row(roof, x, z);
			if (row != null) {
				top = Math.max(top, row.y);
			}
		}
		return top;
	}

	void roof() {
		int over = style.over(), x0 = 99, x1 = -99, z0 = 99, z1 = -99;
		for (Roof roof : roofs) {
			x0 = Math.min(x0, roof.walls.x0 - over);
			x1 = Math.max(x1, roof.walls.x1 + over);
			z0 = Math.min(z0, roof.walls.z0 - over);
			z1 = Math.max(z1, roof.walls.z1 + over);
		}
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				Row best = null;
				Roof from = null;
				for (Roof roof : roofs) {
					Row row = row(roof, x, z);
					if (row != null && (best == null || row.y > best.y)) {
						best = row;
						from = roof;
					}
				}
				if (best == null) {
					continue;
				}
				// Where a lower roof runs under a wall of the same house, that wall stays.
				boolean covered = false;
				for (Roof roof : roofs) {
					covered |= roof != from && roof.eave > best.y && roof.walls.has(x, z);
				}
				if (covered) {
					continue;
				}
				// Attic, and the gable walls that close it.
				if (from.walls.has(x, z)) {
					for (int y = from.eave + 1; y < best.below; y++) {
						if (best.end) {
							boolean post = style.timbered() && best.middle;
							plan.set(x, y, z, post ? style.post().defaultBlockState() : wall(style.timbered() || from.eave > 5 ? style.upper() : style.lower(), x, y, z, from.alongX ? Direction.Axis.Z : Direction.Axis.X));
						} else if (plan.get(x, y, z) == null) {
							plan.set(x, y, z, Blocks.AIR);
						}
					}
				}
				// Under the overhang of a higher roof the lower one goes on up to the wall.
				if (!from.walls.has(x, z)) {
					Row next = null;
					Roof lower = null;
					for (Roof roof : roofs) {
						Row row = roof == from ? null : row(roof, x, z);
						int bottom = Math.min(best.below, best.y);
						if (row != null && row.y < bottom && (next == null || row.y > next.y)) {
							next = row;
							lower = roof;
						} else if (row != null && row.y >= bottom && !style.tiles().turf()) {
							// They touch here, so only what is under the higher one is missing.
							for (int y = row.below; y < bottom; y++) {
								plan.set(x, y, z, style.roof().at(plan.roll(x, y, z, 7)));
							}
						}
					}
					if (next != null) {
						tile(x, z, next, lower);
					}
				}
				tile(x, z, best, from);
				if (from.shape == Shape.STEPPED && best.end) {
					step(x, z, best, from);
				}
			}
		}
	}

	/** Closes a wall between the attic of a house and a roof that leans on it from outside. */
	void close(int x0, int z0, int x1, int z1, int y0) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				int top = roofTop(x, z);
				for (int y = y0; y < top && plan.open(x, y, z); y++) {
					plan.set(x, y, z, wall(style.upper(), x, y, z, x0 == x1 ? Direction.Axis.Z : Direction.Axis.X));
				}
			}
		}
	}

	/** The part of a stepped gable that stands above the roof. */
	private void step(int x, int z, Row row, Roof roof) {
		int width = (roof.alongX ? roof.walls.z1 - roof.walls.z0 : roof.walls.x1 - roof.walls.x0) / 2 + style.over();
		int level = Math.min(width, (row.row - style.over()) / 3 * 3 + 2 + style.over()), top = height(roof, level) + 1;
		for (int y = roof.eave; y <= top; y++) {
			plan.set(x, y, z, style.upper().at(plan.patch(x, y, z, 3)));
		}
		plan.set(x, top + 1, z, HousePlan.slab(style.roofSlabs()[0], false));
		Direction out = roof.alongX ? x == roof.walls.x0 ? Direction.WEST : Direction.EAST : z == roof.walls.z0 ? Direction.NORTH : Direction.SOUTH;
		plan.add(x + out.getStepX(), top, z + out.getStepZ(), HousePlan.stair(style.roofStairs()[0], out.getOpposite(), true));
		boolean outer = row.row == style.over();
		if (outer) {
			Direction side = row.up.getOpposite();
			for (int y = roof.eave; y <= top; y++) {
				plan.set(x + side.getStepX(), y, z + side.getStepZ(), style.upper().at(plan.patch(x, y, z, 3)));
			}
			plan.set(x + side.getStepX(), top + 1, z + side.getStepZ(), HousePlan.stair(style.roofStairs()[0], row.up, false));
			plan.set(x + side.getStepX(), roof.eave - 1, z + side.getStepZ(), HousePlan.stair(style.lintel(), row.up, true));
		}
	}

	private void tile(int x, int z, Row row, Roof roof) {
		double roll = plan.roll(x, row.y, z, 7);
		if (style.tiles().turf()) {
			for (int y = Math.min(row.below, row.y); y < row.y; y++) {
				plan.set(x, y, z, Blocks.DIRT);
			}
			if (row.verge || row.row == 0) {
				plan.set(x, row.y, z, log(style.verge(), row.verge == roof.alongX ? Direction.Axis.Z : Direction.Axis.X));
				return;
			}
			BlockState sod = style.roof().at(plan.patch(x, row.y, z, 8));
			plan.set(x, row.y, z, sod);
			if (sod.is(Blocks.GRASS_BLOCK) && roll < 0.3) {
				plan.add(x, row.y + 1, z, (roll < 0.2 ? Blocks.SHORT_GRASS : roll < 0.25 ? Blocks.DANDELION : Blocks.OXEYE_DAISY).defaultBlockState());
			}
			return;
		}
		Block stairs = row.verge ? style.vergeStairs() : style.roofStairs()[(int) (plan.patch(x, row.y, z, 8) * style.roofStairs().length)];
		Block slab = row.verge ? style.vergeSlab() : style.roofSlabs()[(int) (plan.patch(x, row.y, z, 8) * style.roofSlabs().length)];
		if (style.form().eastern() && row.verge) {
			// Tiles go right to the edge here.
			stairs = style.roofStairs()[0];
			slab = style.roofSlabs()[0];
		}
		boolean flat = style.pitch() == Pitch.SHALLOW || style.pitch() == Pitch.SWEPT && row.row <= 1;
		if (flat) {
			boolean top = row.row % 2 == 1;
			if (style.pitch() == Pitch.SWEPT) {
				if (row.corner) {
					// Turned up like a wing.
					plan.set(x, row.y, z, HousePlan.slab(slab, true));
					plan.set(x, row.y + 1, z, HousePlan.slab(slab, false));
					return;
				}
				plan.set(x, row.y, z, HousePlan.slab(slab, top));
				return;
			}
			plan.set(x, row.y, z, HousePlan.slab(slab, top));
			if (row.middle && top) {
				plan.set(x, row.y + 1, z, HousePlan.slab(style.vergeSlab(), false));
			}
			return;
		}
		boolean gable = row.verge && roof.shape == Shape.HIP;
		for (int y = Math.min(row.below, row.y); y < row.y; y++) {
			plan.set(x, y, z, gable ? style.upper().at(plan.patch(x, y, z, 3)) : row.verge ? style.verge().defaultBlockState() : style.roof().at(roll));
		}
		if (row.middle) {
			// The ridge.
			if (row.row > 0) {
				plan.set(x, row.y, z, row.verge && !gable ? log(style.beam(), roof.alongX ? Direction.Axis.X : Direction.Axis.Z) : style.roof().at(roll));
				Block ridge = style.form().eastern() ? style.roofSlabs()[0] : style.vergeSlab();
				plan.set(x, row.y + 1, z, HousePlan.slab(ridge, false));
				if (style.form().eastern() && gable) {
					// Something at each end of the ridge keeps fire away.
					plan.set(x, row.y + 1, z, HousePlan.stair(style.roofStairs()[0], roof.alongX ? x > (roof.walls.x0 + roof.walls.x1) / 2 ? Direction.EAST : Direction.WEST
						: z > (roof.walls.z0 + roof.walls.z1) / 2 ? Direction.SOUTH : Direction.NORTH, false));
				}
			}
			return;
		}
		plan.set(x, row.y, z, HousePlan.stair(stairs, row.up, false));
		if (row.verge && row.row > 0 && !style.form().eastern()) {
			// A second board under the edge, so that it does not look thin.
			int under = Math.min(row.below, row.y) - 1;
			if (plan.open(x, under, z)) {
				plan.set(x, under, z, HousePlan.stair(style.vergeStairs(), row.up.getOpposite(), true));
			}
		}
	}

	/** A pointed roof over a square tower. */
	void spire(Box box, int y) {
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
						Block stairs = outermost || style.tiles().turf() ? style.vergeStairs() : style.roofStairs()[(int) (roll * style.roofStairs().length)];
						plan.set(x, at + up, z, last ? HousePlan.stair(stairs, in, false) : style.tiles().turf() ? style.verge().defaultBlockState() : style.roof().at(roll));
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
	void pyramid(Box box, int y) {
		// Posts end below the lowest ring, which only runs around the box. They go on up to the roof itself.
		for (int[] c : new int[][] {{box.x0, box.z0}, {box.x1, box.z0}, {box.x0, box.z1}, {box.x1, box.z1}}) {
			BlockState post = plan.blocks().get(new BlockPos(c[0], y - 1, c[1]));
			if (post != null && (post.is(BlockTags.FENCES) || post.is(BlockTags.WALLS)) && plan.blocks().get(new BlockPos(c[0], y, c[1])) == null) {
				plan.set(c[0], y, c[1], post);
			}
		}
		Box ring = box.grow(1);
		while (ring.x0 < ring.x1) {
			Box now = ring;
			boolean outermost = ring.x0 == box.x0 - 1;
			int at = y++;
			around(now, (x, z, i, length, out) -> plan.set(x, at, z, HousePlan.stair(outermost || style.tiles().turf() ? style.vergeStairs() : style.roofStairs()[0], out.getOpposite(), false)));
			ring = ring.grow(-1);
		}
		plan.set(ring.x0, y, ring.z0, HousePlan.slab(style.vergeSlab(), false));
		plan.set(ring.x0, y - 1, ring.z0, style.roof().at(0.1));
	}

	/** A flat roof with a rim. */
	void flat(Box box, int y) {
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

	void door(int x, int z, Direction out) {
		door(x, 1, z, out);
		plan.set(x, 0, z, style.planks());
		// A step in front.
		plan.set(x + out.getStepX(), 0, z + out.getStepZ(), HousePlan.stair(style.lintel(), out.getOpposite(), false));
		plan.foot(x + out.getStepX(), z + out.getStepZ());
	}

	void door(int x, int y, int z, Direction out) {
		BlockState door = style.door().defaultBlockState().setValue(DoorBlock.FACING, out.getOpposite()).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
		plan.set(x, y, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		plan.set(x, y + 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	/** A round arch of stone around a door to the north. */
	void doorArch(int x, int z) {
		for (int side : new int[] {-1, 1}) {
			for (int y = 1; y <= 2; y++) {
				plan.set(x + side, y, z - 1, style.foot().at(plan.patch(x + side, y, z, 1)));
			}
			plan.foot(x + side, z - 1);
			plan.set(x + side, 0, z - 1, style.foot().at(0.5));
			plan.set(x + side, 3, z - 1, HousePlan.stair(style.lintel(), side < 0 ? Direction.EAST : Direction.WEST, false));
		}
		plan.set(x, 3, z - 1, HousePlan.slab(style.lintelSlab(), true));
		plan.set(x, 0, z - 1, style.foot().at(0.5));
		plan.set(x, 0, z - 2, HousePlan.stair(style.lintel(), Direction.SOUTH, false));
		plan.foot(x, z - 2);
	}

	/** Posts and floor under a roof in front of the door. */
	void porch(int x0, int x1, int z, int height) {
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
	void window(int x, int y, int z, Direction out, int wide, boolean dressed) {
		window(x, y, z, out, wide, 2, dressed);
	}

	void window(int x, int y, int z, Direction out, int wide, int high, boolean dressed) {
		int ax = out.getAxis() == Direction.Axis.Z ? 1 : 0, az = 1 - ax;
		int ox = out.getStepX(), oz = out.getStepZ();
		for (int i = 0; i < wide; i++) {
			int wx = x + ax * i, wz = z + az * i;
			for (int up = 0; up < high; up++) {
				plan.set(wx, y + up, wz, style.glass());
			}
			if (dressed) {
				plan.add(wx + ox, y - 1, wz + oz, HousePlan.stair(style.vergeStairs(), out.getOpposite(), true));
				if (plan.open(wx + ox, y, wz + oz)) {
					plan.set(wx + ox, y, wz + oz, style.pots()[(int) (plan.roll(wx, y, wz, 21) * style.pots().length)]);
				}
			}
		}
		if (dressed) {
			for (int side : new int[] {-1, wide}) {
				for (int up = 0; up < high; up++) {
					plan.add(x + ax * side + ox, y + up, z + az * side + oz, HousePlan.shutter(style.trapdoor(), out));
				}
			}
		}
	}

	/** A small window high up under the roof. */
	void gable(int x, int z, Direction out, int y) {
		for (int up = 0; up < (style.pitch() == Pitch.STEEP ? 2 : 1); up++) {
			BlockState there = plan.get(x, y + up, z);
			if (there != null && !there.isAir()) {
				plan.set(x, y + up, z, style.glass());
			}
		}
	}

	/** A chimney on the outside of a wall, wide at the hearth and narrow at the top. */
	void chimney(int x, int z, Direction out, int top) {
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
	void hearth(int x, int z, Direction in) {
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
	void awning(int x0, int x1, int y, int z, Block one, Block two) {
		for (int x = x0 - 1; x <= x1; x++) {
			Block cloth = (x - x0 & 1) == 0 ? one : two;
			plan.set(x, y, z, cloth);
			plan.set(x, y, z - 1, HousePlan.slab(Blocks.WOOL_SLAB.pick(cloth == one ? style.color() : DyeColor.WHITE), false));
		}
		for (int x : new int[] {x0 - 1, x1}) {
			plan.set(x, y - 1, z - 1, style.fence());
			plan.set(x, y - 2, z - 1, style.fence());
			plan.set(x, 0, z - 1, style.foot().at(0.5));
			plan.set(x, y, z - 1, style.fence());
			plan.foot(x, z - 1);
		}
	}

	void lampBy(int x, int y, int z, Direction out) {
		int ox = x + out.getStepX(), oz = z + out.getStepZ();
		if (plan.open(ox, y, oz)) {
			// A lantern needs something above that reaches down to it, which steps don't.
			plan.set(ox, y + 1, oz, style.fence());
			plan.set(ox, y, oz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
	}

	// ---------------------------------------------------------------- inside

	void hang(int x, int y, int z) {
		plan.set(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	void bed(int x, int z, Direction head) {
		plan.set(x, 1, z, style.bed().defaultBlockState().setValue(BedBlock.FACING, head).setValue(BedBlock.PART, BedPart.HEAD));
		plan.set(x - head.getStepX(), 1, z - head.getStepZ(), style.bed().defaultBlockState().setValue(BedBlock.FACING, head).setValue(BedBlock.PART, BedPart.FOOT));
	}

	/** A bed upstairs, its foot towards the front. */
	void bedUp(int x, int y, int z) {
		plan.set(x, y, z + 1, style.bed().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
		plan.set(x, y, z, style.bed().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT));
	}

	void table(int x, int z) {
		plan.set(x, 1, z, style.fence());
		plan.set(x, 2, z, style.carpet());
		plan.set(x - 1, 1, z, HousePlan.stair(style.plankStairs(), Direction.WEST, false));
		plan.set(x + 1, 1, z, HousePlan.stair(style.plankStairs(), Direction.EAST, false));
	}

	void shelf(int x, int z) {
		plan.set(x, 1, z, Blocks.BOOKSHELF);
		plan.set(x, 2, z, style.pots()[0]);
	}

	void shelfUp(int x, int y, int z) {
		plan.set(x, y, z, Blocks.BOOKSHELF);
		plan.set(x, y + 1, z, Blocks.BOOKSHELF);
	}

	void rug(int x0, int z0, int x1, int z1) {
		rugAt(x0, 1, z0, x1, z1);
	}

	void rugAt(int x0, int y, int z0, int x1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				plan.add(x, y, z, style.carpet().defaultBlockState());
			}
		}
	}

	/** A chest with what such a house keeps in it. */
	void treasure(int x, int y, int z, Direction front, String table) {
		plan.set(x, y, z, chest(front));
		plan.loot.put(new net.minecraft.core.BlockPos(x, y, z), table);
	}

	static BlockState chest(Direction front) {
		return Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front);
	}

	/** Against the wall to the south. */
	void ladder(int x, int z, int y0, int y1) {
		for (int y = y0; y <= y1; y++) {
			plan.set(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
		}
	}

	void pot(int x, int y, int z) {
		plan.set(x, y, z, style.pots()[(int) (plan.roll(x, y, z, 22) * style.pots().length)]);
	}
}
