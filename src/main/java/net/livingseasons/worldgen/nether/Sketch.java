package net.livingseasons.worldgen.nether;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One large thing in the Nether, drawn once from the shape of the land and then placed chunk by chunk, so it can be bigger
 * than what a chunk may reach.
 */
final class Sketch {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	final NetherLand land;
	private final Long2ObjectLinkedOpenHashMap<BlockState> blocks = new Long2ObjectLinkedOpenHashMap<>();
	/** These also take the place of the natural ground. */
	private final Long2ObjectLinkedOpenHashMap<BlockState> firm = new Long2ObjectLinkedOpenHashMap<>();
	private final Long2ObjectOpenHashMap<LongArrayList> byChunk = new Long2ObjectOpenHashMap<>();
	/** Where a runestone or chest goes; the ruins finish these themselves. */
	final Long2ObjectLinkedOpenHashMap<String> marks = new Long2ObjectLinkedOpenHashMap<>();

	Sketch(NetherLand land) {
		this.land = land;
	}

	/** In the air or in lava only. */
	void put(int x, int y, int z, BlockState state) {
		if (y > 4 && y < NetherLand.ROOF - 5) {
			blocks.putIfAbsent(BlockPos.asLong(x, y, z), state);
		}
	}

	/** Also into the ground. */
	void firm(int x, int y, int z, BlockState state) {
		if (y > 4 && y < NetherLand.ROOF - 5) {
			firm.put(BlockPos.asLong(x, y, z), state);
		}
	}

	void clear(int x, int y, int z) {
		firm(x, y, z, AIR);
	}

	/** From a height down to the ground. */
	void leg(int x, int y, int z, BlockState state) {
		int low = y;
		while (low > 5 && !land.solid(x, low, z)) {
			put(x, low--, z, state);
		}
		// Caves are dug after the land is known, so go on a little.
		for (int i = 0; i < 4; i++) {
			put(x, low - i, z, state);
		}
	}

	static BlockState block(String name) {
		return WorldgenBlocks.block(name);
	}

	static BlockState along(String name, double dx, double dy, double dz) {
		double ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
		return block(name).setValue(RotatedPillarBlock.AXIS, ay >= ax && ay >= az ? Direction.Axis.Y : ax >= az ? Direction.Axis.X : Direction.Axis.Z);
	}

	Sketch finish() {
		for (var map : new Long2ObjectLinkedOpenHashMap[] {blocks, firm, marks}) {
			for (long at : ((Long2ObjectLinkedOpenHashMap<?>) map).keySet()) {
				byChunk.computeIfAbsent(ChunkPos.pack(BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4), k -> new LongArrayList()).add(at);
			}
		}
		return this;
	}

	/** Places the part inside one chunk. */
	void place(WorldGenLevel level, ChunkPos chunk, java.util.function.BiConsumer<BlockPos, String> onMark) {
		LongArrayList here = byChunk.get(chunk.pack());
		if (here == null) {
			return;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (long at : here) {
			p.set(at);
			BlockState there = level.getBlockState(p), strong = firm.get(at);
			boolean open = there.isAir() || there.is(Blocks.LAVA) || there.is(BlockTags.FIRE);
			BlockState now = strong != null ? strong : blocks.get(at);
			if (now != null && (open || strong != null && isGround(there)) && !(there.isAir() && now.isAir())) {
				level.setBlock(p, now, Block.UPDATE_CLIENTS);
				if (!now.getFluidState().isEmpty()) {
					level.scheduleTick(p.immutable(), now.getFluidState().getType(), 0);
				}
			}
		}
		for (long at : here) {
			String mark = marks.get(at);
			if (mark != null) {
				onMark.accept(BlockPos.of(at), mark);
			}
		}
	}

	private static boolean isGround(BlockState state) {
		return state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.NYLIUM) || state.is(BlockTags.SOUL_FIRE_BASE_BLOCKS) || state.is(BlockTags.ICE)
				|| state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.GRAVEL) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.CALCITE) || state.is(Blocks.SNOW_BLOCK)
				|| state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.TUFF) || state.is(BlockTags.WART_BLOCKS) || state.is(Blocks.OBSIDIAN)
				|| state.is(BlockTags.CONCRETE_POWDERS) || state.is(Blocks.NETHER_QUARTZ_ORE) || state.is(Blocks.NETHER_GOLD_ORE) || state.is(Blocks.GLOWSTONE);
	}
}
