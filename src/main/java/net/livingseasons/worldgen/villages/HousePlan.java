package net.livingseasons.worldgen.villages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The blocks of one building, drawn with its front to the north. x runs along the front, z away from it, and y is 0 at the floor
 * people walk in on.
 */
final class HousePlan {
	private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
	/** Columns that stand on the ground, and so go down to it. */
	final Set<BlockPos> feet = new HashSet<>();
	/** Columns that a post goes down in, to the ground or to the bed of the water. The land under them stays as it is. */
	final Map<BlockPos, BlockState> piles = new LinkedHashMap<>();
	/** What the chests hold. */
	final Map<BlockPos, String> loot = new LinkedHashMap<>();
	/** Who lives here: a creature for each place. */
	final Map<BlockPos, net.minecraft.world.entity.EntityType<?>> dwellers = new LinkedHashMap<>();
	/** How many more of them stand in the same place. */
	final Map<BlockPos, Integer> more = new LinkedHashMap<>();
	/** How many of them are children. The first two are a couple. */
	final Map<BlockPos, Integer> children = new LinkedHashMap<>();
	/** Blocks that change once everything has found its place, so that no furniture ends up there. */
	private final Map<BlockPos, BlockState> last = new LinkedHashMap<>();
	final long seed;

	HousePlan(long seed) {
		this.seed = seed;
	}

	/** The same number from 0 to 1 whenever it is asked for a place. */
	double roll(int x, int y, int z, int salt) {
		long h = seed + salt * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + y * 0x27D4EB2F165667C5L + z * 0x165667B19E3779F9L;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
	}

	/** Like roll, but in patches of a few blocks, so that walls look worn and not like confetti. */
	double patch(int x, int y, int z, int salt) {
		double sum = 0;
		int size = 3;
		double fx = Math.floorMod(x, size) / (double) size, fy = Math.floorMod(y, size) / (double) size, fz = Math.floorMod(z, size) / (double) size;
		int cx = Math.floorDiv(x, size), cy = Math.floorDiv(y, size), cz = Math.floorDiv(z, size);
		for (int i = 0; i < 8; i++) {
			sum += ((i & 1) == 0 ? 1 - fx : fx) * ((i & 2) == 0 ? 1 - fy : fy) * ((i & 4) == 0 ? 1 - fz : fz)
				* roll(cx + (i & 1), cy + (i >> 1 & 1), cz + (i >> 2), salt);
		}
		return Math.clamp((sum - 0.5) * 1.4 + 0.5, 0, 1) * 0.6 + roll(x, y, z, salt + 1) * 0.4;
	}

	void set(int x, int y, int z, BlockState state) {
		blocks.put(new BlockPos(x, y, z), state);
	}

	void remove(int x, int y, int z) {
		blocks.remove(new BlockPos(x, y, z));
	}

	/** Lifts everything there is so far. */
	void raise(int by) {
		lift(blocks, by);
		lift(loot, by);
		lift(dwellers, by);
		lift(more, by);
		lift(children, by);
		lift(last, by);
	}

	private static <T> void lift(Map<BlockPos, T> things, int by) {
		Map<BlockPos, T> lifted = new LinkedHashMap<>();
		things.forEach((pos, thing) -> lifted.put(pos.above(by), thing));
		things.clear();
		things.putAll(lifted);
	}

	/** The lowest and highest corner of everything built, without what only hangs over at roof height. */
	int[] bounds() {
		int[] b = {99, 99, 99, -99, -99, -99};
		blocks.forEach((pos, state) -> {
			if (!state.isAir()) {
				b[0] = Math.min(b[0], pos.getX());
				b[1] = Math.min(b[1], pos.getY());
				b[2] = Math.min(b[2], pos.getZ());
				b[3] = Math.max(b[3], pos.getX());
				b[4] = Math.max(b[4], pos.getY());
				b[5] = Math.max(b[5], pos.getZ());
			}
		});
		return b;
	}

	Map<BlockPos, BlockState> blocks() {
		return blocks;
	}

	void set(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
	}

	/** Changes a block when the building is finished. Until then nothing can be put there. */
	void setLast(int x, int y, int z, BlockState state) {
		last.put(new BlockPos(x, y, z), state);
	}

	void finish() {
		blocks.putAll(last);
		last.clear();
		blocks.forEach((pos, state) -> {
			if (state.is(Blocks.DECORATED_POT)) {
				loot.putIfAbsent(pos, "pot");
			} else if (state.is(Blocks.BARREL)) {
				loot.putIfAbsent(pos, "barrel");
			}
		});
		// Lanterns under a high roof hang on a chain, not in the air.
		List<BlockPos> lamps = blocks.entrySet().stream().filter(e -> e.getValue().getBlock() instanceof LanternBlock && e.getValue().getValue(LanternBlock.HANGING)).map(Map.Entry::getKey).toList();
		for (BlockPos lamp : lamps) {
			int up = 1;
			while (up <= 8 && open(lamp.getX(), lamp.getY() + up, lamp.getZ())) {
				up++;
			}
			for (int y = 1; y < up && up <= 8; y++) {
				set(lamp.getX(), lamp.getY() + y, lamp.getZ(), Blocks.IRON_CHAIN);
			}
		}
	}

	/** Only where nothing is planned yet, or air. */
	void add(int x, int y, int z, BlockState state) {
		BlockState there = get(x, y, z);
		if (there == null || there.isAir()) {
			set(x, y, z, state);
		}
	}

	@Nullable BlockState get(int x, int y, int z) {
		return blocks.get(new BlockPos(x, y, z));
	}

	boolean open(int x, int y, int z) {
		BlockState there = get(x, y, z);
		return there == null || there.isAir();
	}

	void air(int x0, int y0, int z0, int x1, int y1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					set(x, y, z, Blocks.AIR);
				}
			}
		}
	}

	void foot(int x, int z) {
		feet.add(new BlockPos(x, 0, z));
	}

	static BlockState stair(Block stairs, Direction up, boolean upsideDown) {
		return stairs.defaultBlockState().setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	static BlockState slab(Block slab, boolean top) {
		return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	/** An open trapdoor lying flat against the wall behind it. */
	static BlockState shutter(Block trapdoor, Direction out) {
		return trapdoor.defaultBlockState().setValue(TrapDoorBlock.FACING, out).setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.HALF, Half.BOTTOM);
	}

	/** Gives every block with its place in the world. The plan's 0 0 0 goes to a corner position after turning. */
	void each(BlockPos origin, Rotation rotation, boolean mirrored, BiConsumer<BlockPos, BlockState> place) {
		blocks.forEach((pos, state) -> place.accept(origin.offset(turn(pos, rotation, mirrored)),
			(mirrored ? state.mirror(net.minecraft.world.level.block.Mirror.FRONT_BACK) : state).rotate(rotation)));
	}

	static BlockPos turn(BlockPos pos, Rotation rotation, boolean mirrored) {
		return (mirrored ? new BlockPos(-pos.getX(), pos.getY(), pos.getZ()) : pos).rotate(rotation);
	}
}
