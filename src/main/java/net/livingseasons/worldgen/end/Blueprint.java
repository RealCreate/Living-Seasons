package net.livingseasons.worldgen.end;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * A building of the End, drawn around its own middle: x and z from there, and y 0 for the first block above the ground. Its
 * front looks north (-z). What is drawn later replaces what was there.
 */
final class Blueprint {
	/** Someone or something that is put into the building once. */
	record Guest(BlockPos pos, String who) {
	}

	record Chest(BlockPos pos, Direction facing, String loot) {
	}

	final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
	final List<Guest> guests = new ArrayList<>();
	final List<Chest> chests = new ArrayList<>();
	/** Columns that reach down to solid rock, and what they are made of. */
	final Map<BlockPos, BlockState> footings = new LinkedHashMap<>();

	void set(int x, int y, int z, BlockState state) {
		blocks.put(new BlockPos(x, y, z), state);
	}

	void set(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
	}

	BlockState get(int x, int y, int z) {
		return blocks.get(new BlockPos(x, y, z));
	}

	void air(int x, int y, int z) {
		set(x, y, z, Blocks.AIR);
	}

	void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					set(x, y, z, block);
				}
			}
		}
	}

	/** Goes over a round or eight-sided floor. The last number is how far inside the edge a place is, 0 for the edge itself. */
	interface Spot {
		void at(int x, int z, double inside);
	}

	static void disc(double r, Spot spot) {
		int reach = (int) Math.ceil(r);
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				double d = Math.hypot(x, z);
				if (d <= r + 0.4) {
					spot.at(x, z, r + 0.4 - d);
				}
			}
		}
	}

	static boolean octagon(int x, int z, int r) {
		return Math.max(Math.abs(x), Math.abs(z)) <= r && Math.abs(x) + Math.abs(z) <= Math.round(r * 1.5);
	}

	/** A footing under every block of the lowest layer. */
	void footings(int y, BlockState state) {
		blocks.keySet().stream().filter(p -> p.getY() == y).toList().forEach(p -> {
			if (!blocks.get(p).isAir()) {
				footings.put(p.below(), state);
			}
		});
	}

	void chest(int x, int y, int z, Direction facing, String loot) {
		chests.add(new Chest(new BlockPos(x, y, z), facing, loot));
		air(x, y, z);
	}

	void guest(int x, int y, int z, String who) {
		guests.add(new Guest(new BlockPos(x, y, z), who));
	}

	static BlockState stairs(Block block, Direction facing, boolean upsideDown) {
		return block.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	static BlockState slab(Block block, boolean top) {
		return block.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	/** A beam from one place to another. */
	void line(double x0, double y0, double z0, double x1, double y1, double z1, double thick, BiFunction<BlockPos, Direction.Axis, BlockState> block) {
		double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, most = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
		Direction.Axis axis = most == Math.abs(dy) ? Direction.Axis.Y : most == Math.abs(dx) ? Direction.Axis.X : Direction.Axis.Z;
		int steps = Math.max(1, (int) Math.ceil(most * 1.5)), reach = (int) Math.ceil(thick);
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps, x = x0 + dx * t, y = y0 + dy * t, z = z0 + dz * t;
			for (int a = -reach; a <= reach; a++) {
				for (int b = -reach; b <= reach; b++) {
					for (int c = -reach; c <= reach; c++) {
						if (a * a + b * b + c * c <= thick * thick) {
							BlockPos p = new BlockPos((int) Math.round(x) + a, (int) Math.round(y) + b, (int) Math.round(z) + c);
							blocks.put(p, block.apply(p, axis));
						}
					}
				}
			}
		}
	}

	BoundingBox box(BlockPos at, Rotation turn) {
		int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		for (BlockPos p : blocks.keySet()) {
			BlockPos q = p.rotate(turn);
			b[0] = Math.min(b[0], q.getX());
			b[1] = Math.min(b[1], q.getY());
			b[2] = Math.min(b[2], q.getZ());
			b[3] = Math.max(b[3], q.getX());
			b[4] = Math.max(b[4], q.getY());
			b[5] = Math.max(b[5], q.getZ());
		}
		return new BoundingBox(at.getX() + b[0], at.getY() + b[1], at.getZ() + b[2], at.getX() + b[3], at.getY() + b[4], at.getZ() + b[5]);
	}
}
