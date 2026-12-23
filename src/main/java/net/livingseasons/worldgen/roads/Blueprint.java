package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Every block of one bridge, worked out once and then placed chunk by chunk.
 *
 * <p>Bridges run exactly east or south. Positions are given as {@code a}, blocks along the bridge from 0 to {@code length - 1},
 * {@code c}, blocks to the side from the centre line (positive is right when looking ahead), and the height {@code y}.
 * Players walk on {@code c} from -{@link #deck} to {@link #deck}.
 */
final class Blueprint {
	/** Furthest that anything sticks out to the side, and past the ends. */
	static final int WIDE = 7;
	static final int PAST = 12;
	/** Blocks above the deck that are kept free of wood and leaves. */
	private static final int HEADROOM = 6;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	/** A post or pier from a height down to the ground, or from the ground up to a height above it. */
	private record Leg(int a, int c, int top, int aboveGround, boolean onLand, boolean onBank, IntFunction<BlockState> of) {
	}

	/** Half the width of the deck, not counting the middle and the railings. */
	final int deck;
	final int length;
	final Direction ahead;
	final Direction right;
	/** Height of the top of the deck, in half blocks. Never changes by more than one from block to block, so nobody has to jump. */
	final int[] top;
	/** The ground or river bed under the centre line. */
	final int[] floor;
	/** Height of the highest water block. */
	final int water;
	final long seed;
	private final int x0;
	private final int z0;
	private final Long2ObjectLinkedOpenHashMap<BlockState> blocks = new Long2ObjectLinkedOpenHashMap<>();
	/** Blocks that only go where there is air. */
	private final LongOpenHashSet soft = new LongOpenHashSet();
	private final List<Leg> legs = new ArrayList<>();
	private final Long2ObjectOpenHashMap<List<Long>> blocksByChunk = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<List<Leg>> legsByChunk = new Long2ObjectOpenHashMap<>();

	Blueprint(int deck, int x0, int z0, boolean alongX, int[] top, int[] floor, int water, long seed) {
		this.deck = deck;
		this.x0 = x0;
		this.z0 = z0;
		this.length = top.length;
		this.ahead = alongX ? Direction.EAST : Direction.SOUTH;
		this.right = ahead.getClockWise();
		this.top = top;
		this.floor = floor;
		this.water = water;
		this.seed = seed;
	}

	long seed() {
		return seed;
	}

	int x(int a, int c) {
		return x0 + ahead.getStepX() * a + right.getStepX() * c;
	}

	int z(int a, int c) {
		return z0 + ahead.getStepZ() * a + right.getStepZ() * c;
	}

	/** Height of the highest whole deck block. */
	int base(int a) {
		return Math.floorDiv(top[Math.clamp(a, 0, length - 1)], 2) - 1;
	}

	/** Whether a slab lies on top of {@link #base}. */
	boolean half(int a) {
		return Math.floorMod(top[Math.clamp(a, 0, length - 1)], 2) == 1;
	}

	/** Water or ground, whichever is higher. */
	int below(int a) {
		return Math.max(water, floor[Math.clamp(a, 0, length - 1)]);
	}

	double hash(int a, int c, int y, int salt) {
		return RoadBuilder.hash(seed + y * 7919L, x(a, c), z(a, c), salt);
	}

	/** A number from 0 to 1 that changes in patches of a few blocks, with some grain. */
	double patches(int a, int c, int y) {
		double fa = (a + 200) / 3.0;
		double fy = (y + 200) / 2.6;
		int ia = (int) fa;
		int iy = (int) fy;
		double ta = fa - ia;
		double ty = fy - iy;
		int side = Integer.signum(c);
		double low = corner(ia, iy, side) * (1 - ta) + corner(ia + 1, iy, side) * ta;
		double high = corner(ia, iy + 1, side) * (1 - ta) + corner(ia + 1, iy + 1, side) * ta;
		double smooth = low * (1 - ty) + high * ty;
		// Blending pulls numbers to the middle. Spread them out again.
		smooth = Math.clamp((smooth - 0.5) * 1.5 + 0.5, 0, 1);
		return smooth * 0.55 + hash(a, c, y, 51) * 0.45;
	}

	private double corner(int a, int y, int side) {
		return RoadBuilder.hash(seed + side * 31L, x0 + a, z0 + y, 52);
	}

	// ---------------------------------------------------------------- building

	void put(int a, int c, int y, BlockState state) {
		long key = BlockPos.asLong(x(a, c), y, z(a, c));
		soft.remove(key);
		blocks.put(key, state);
	}

	/** Like put, but gives way to anything that is already there, in the plan or in the world. */
	void hang(int a, int c, int y, BlockState state) {
		long key = BlockPos.asLong(x(a, c), y, z(a, c));
		if (!blocks.containsKey(key)) {
			blocks.put(key, state);
			soft.add(key);
		}
	}

	BlockState planned(int a, int c, int y) {
		return blocks.get(BlockPos.asLong(x(a, c), y, z(a, c)));
	}

	void remove(int a, int c, int y) {
		blocks.remove(BlockPos.asLong(x(a, c), y, z(a, c)));
	}

	/** From a height down to the ground, through water. */
	void leg(int a, int c, int y, IntFunction<BlockState> of) {
		legs.add(new Leg(a, c, y, 0, false, false, of));
	}

	/** Like leg, for masonry that rests on the bank. Over the mouth of a cave it stays short, instead of standing on a stilt. */
	void bank(int a, int c, int y, IntFunction<BlockState> of) {
		legs.add(new Leg(a, c, y, 0, false, true, of));
	}

	/** From the ground up, but no higher than a limit. */
	void foot(int a, int c, int height, int highest, IntFunction<BlockState> of) {
		legs.add(new Leg(a, c, highest, height, false, false, of));
	}

	/** Like foot, but only on dry land and only in the air. */
	void plant(int a, int c, int height, int highest, IntFunction<BlockState> of) {
		legs.add(new Leg(a, c, highest, height, true, false, of));
	}

	// ---------------------------------------------------------------- turned blocks

	Direction side(int c) {
		return c > 0 ? right : right.getOpposite();
	}

	/** Towards the ends (sign 1) or back (-1). */
	Direction along(int sign) {
		return sign > 0 ? ahead : ahead.getOpposite();
	}

	/** Stairs that rise in a direction. */
	static BlockState stairs(Block block, Direction rises) {
		return block.defaultBlockState().setValue(StairBlock.FACING, rises);
	}

	/** Stairs upside down: solid on top and against that side. */
	static BlockState under(Block block, Direction against) {
		return stairs(block, against).setValue(StairBlock.HALF, Half.TOP);
	}

	static BlockState topSlab(Block block) {
		return block.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
	}

	/** An upright trapdoor flat against the block behind it. */
	static BlockState shutter(Block block, Direction faces) {
		return block.defaultBlockState().setValue(TrapDoorBlock.FACING, faces).setValue(TrapDoorBlock.OPEN, true);
	}

	/** A trapdoor lying flat in the upper or lower part of its block. */
	static BlockState lid(Block block, Direction faces, boolean high) {
		return block.defaultBlockState().setValue(TrapDoorBlock.FACING, faces).setValue(TrapDoorBlock.HALF, high ? Half.TOP : Half.BOTTOM);
	}

	static BlockState gate(Block block, Direction faces) {
		return block.defaultBlockState().setValue(FenceGateBlock.FACING, faces);
	}

	static BlockState lantern(boolean hanging) {
		return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging);
	}

	static BlockState leaves(Block block) {
		return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	}

	// ---------------------------------------------------------------- placing

	/** Call once everything is drawn. */
	Blueprint finish() {
		for (long key : blocks.keySet()) {
			BlockState state = blocks.get(key);
			// Fences, lamps and hedges would hover half a block above a slab. Make it a whole block of the same material.
			if (state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM && blocks.containsKey(BlockPos.offset(key, Direction.UP))) {
				blocks.put(key, state.setValue(SlabBlock.TYPE, SlabType.DOUBLE));
			}
			blocksByChunk.computeIfAbsent(ChunkPos.pack(BlockPos.getX(key) >> 4, BlockPos.getZ(key) >> 4), k -> new ArrayList<>()).add(key);
		}
		for (Leg leg : legs) {
			legsByChunk.computeIfAbsent(ChunkPos.pack(x(leg.a, leg.c) >> 4, z(leg.a, leg.c) >> 4), k -> new ArrayList<>()).add(leg);
		}
		return this;
	}

	/** Builds the part that lies in one chunk. */
	void build(RoadBuilder at, int chunkX, int chunkZ) {
		for (int a = 0; a < length; a++) {
			for (int c = -deck - 1; c <= deck + 1; c++) {
				int x = x(a, c);
				int z = z(a, c);
				if (x >> 4 == chunkX && z >> 4 == chunkZ) {
					at.clear(x, base(a) + 1, z, base(a) + 6);
				}
			}
		}
		stamp(at, chunkX, chunkZ);
	}

	/** Places the planned blocks that lie in one chunk, without making room for the deck first. */
	void stamp(RoadBuilder at, int chunkX, int chunkZ) {
		long chunk = ChunkPos.pack(chunkX, chunkZ);
		for (Leg leg : legsByChunk.getOrDefault(chunk, List.of())) {
			int x = x(leg.a, leg.c);
			int z = z(leg.a, leg.c);
			int ground = at.groundAt(x, z, leg.top);
			int top = leg.aboveGround > 0 ? Math.min(leg.top, ground + leg.aboveGround) : leg.top;
			if (leg.onLand && !at.get(x, ground + 1, z).getFluidState().isEmpty()) {
				continue;
			}
			int deepest = leg.onBank && ground < Math.min(top, floor[Math.clamp(leg.a, 0, length - 1)]) - 10 ? 3 : 160;
			for (int y = top; y > ground && y > top - deepest; y--) {
				if (leg.onLand) {
					at.hang(x, y, z, leg.of.apply(y));
				} else {
					at.set(x, y, z, leg.of.apply(y));
				}
			}
		}
		for (long key : blocksByChunk.getOrDefault(chunk, List.of())) {
			place(at, key);
		}
	}

	/** Puts back what a tree of a nearby chunk grew over, and takes its branches off the deck. */
	void prune(RoadBuilder at, int fromX, int fromZ, int toX, int toZ) {
		for (int a = 0; a < length; a++) {
			for (int c = -deck - 1; c <= deck + 1; c++) {
				int x = x(a, c);
				int z = z(a, c);
				if (x < fromX || x > toX || z < fromZ || z > toZ) {
					continue;
				}
				for (int y = base(a) + 1; y <= base(a) + HEADROOM; y++) {
					BlockState now = at.get(x, y, z);
					// Branches, or a boulder of the chunk next door.
					if ((grown(now) || now.isSolidRender()) && !blocks.containsKey(BlockPos.asLong(x, y, z))) {
						at.set(x, y, z, AIR);
					}
				}
			}
		}
		for (int cx = fromX >> 4; cx <= toX >> 4; cx++) {
			for (int cz = fromZ >> 4; cz <= toZ >> 4; cz++) {
				for (long key : blocksByChunk.getOrDefault(ChunkPos.pack(cx, cz), List.of())) {
					int x = BlockPos.getX(key);
					int z = BlockPos.getZ(key);
					if (x < fromX || x > toX || z < fromZ || z > toZ || soft.contains(key)) {
						continue;
					}
					BlockState now = at.get(x, BlockPos.getY(key), z);
					if ((grown(now) || now.isSolidRender()) && !now.is(blocks.get(key).getBlock())) {
						place(at, key);
					}
				}
			}
		}
	}

	/** Whether wood here would be cut away or replaced, see {@link #prune}. */
	boolean cuts(int x, int y, int z) {
		long key = BlockPos.asLong(x, y, z);
		if (blocks.containsKey(key)) {
			return !soft.contains(key);
		}
		boolean alongX = ahead == Direction.EAST;
		int a = alongX ? x - x0 : z - z0;
		int c = alongX ? z - z0 : x0 - x;
		return a >= 0 && a < length && Math.abs(c) <= deck + 1 && y > base(a) && y <= base(a) + HEADROOM;
	}

	private static boolean grown(BlockState state) {
		return state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.is(Blocks.VINE);
	}

	private void place(RoadBuilder at, long key) {
		int x = BlockPos.getX(key);
		int y = BlockPos.getY(key);
		int z = BlockPos.getZ(key);
		BlockState state = blocks.get(key);
		if (soft.contains(key) && !at.get(x, y, z).isAir()) {
			return;
		}
		Block block = state.getBlock();
		if (block instanceof FenceBlock || block instanceof WallBlock) {
			at.connected(x, y, z, block);
		} else {
			at.set(x, y, z, state);
		}
	}
}
