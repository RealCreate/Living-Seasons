package net.livingseasons.world;

import net.livingseasons.worldgen.roads.VillageRoads;
import net.livingseasons.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * A column of snow layers on top of the ground. Snow layers never count for the motion-blocking
 * heightmap, so the heightmap position is always where the first layer sits.
 *
 * Depth is counted in layers: 8 layers = one block. Stacks can be up to {@link #MAX_LAYERS} deep.
 */
public final class SnowColumn {
	public static final int MAX_LAYERS = 24;

	/** Where the first snow layer is (or would go). */
	public final BlockPos base;
	/** Total snow layers in the stack. */
	public final int layers;

	/** Snow slides off glass before it gets this deep: a greenhouse stays light and does not cave in. */
	private static final int ON_GLASS = 2;

	private SnowColumn(BlockPos base, int layers) {
		this.base = base;
		this.layers = layers;
	}

	/** How many layers may lie here at most: roads are kept clear, and glass is slippery. */
	public static int most(ServerLevel level, BlockPos base) {
		int most = VillageRoads.snowLimit(level, base);
		return most > ON_GLASS && level.getBlockState(base.below()).is(BlockTags.IMPERMEABLE) ? ON_GLASS : most;
	}

	public static SnowColumn at(ServerLevel level, int x, int z) {
		BlockPos base = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
		return at(level, base);
	}

	/**
	 * The forest floor under a tree canopy, or null if nothing is above the ground here
	 * (or the space under the leaves can't hold snow).
	 */
	public static SnowColumn floorUnderCanopy(ServerLevel level, int x, int z, BlockPos canopyBase) {
		BlockPos floor = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		if (floor.getY() >= canopyBase.getY()) {
			return null;
		}
		SnowColumn col = at(level, floor);
		if (col.layers == 0 && !canHoldSnow(level, floor)) {
			return null;
		}
		return col;
	}

	public static SnowColumn at(ServerLevel level, BlockPos base) {
		int total = 0;
		BlockPos.MutableBlockPos p = base.mutable();
		for (int i = 0; i < MAX_LAYERS / 8; i++) {
			BlockState s = level.getBlockState(p);
			if (!s.is(Blocks.SNOW)) {
				break;
			}
			int l = s.getValue(SnowLayerBlock.LAYERS);
			total += l;
			if (l < 8) {
				break;
			}
			p.move(0, 1, 0);
		}
		return new SnowColumn(base.immutable(), total);
	}

	/** The block the snow is resting on. */
	public BlockPos ground() {
		return this.base.below();
	}

	/** Top surface height in layers (8 per block), for comparing neighbours. */
	public int surfaceLayers() {
		return this.base.getY() * 8 + this.layers;
	}

	/** Can snow be placed in this column at all? */
	public static boolean canHoldSnow(ServerLevel level, BlockPos base) {
		BlockState state = level.getBlockState(base);
		if (!(state.isAir() || state.is(Blocks.SNOW) || isBuryable(state))) {
			return false;
		}
		return Blocks.SNOW.defaultBlockState().canSurvive(level, base);
	}

	/** Small plants and leaf piles that snow simply buries. */
	public static boolean isBuryable(BlockState state) {
		return state.is(ModBlocks.LEAF_PILE) || (state.canBeReplaced() && state.getFluidState().isEmpty() && !state.isAir() && !state.is(Blocks.SNOW)
			&& !state.hasBlockEntity() && state.getBlock() != Blocks.FIRE);
	}

	/**
	 * Rebuild the stack to hold exactly {@code total} layers. Returns the layer count actually placed
	 * (it stops early if something solid is in the way).
	 */
	public static int setLayers(ServerLevel level, BlockPos base, int total) {
		return setLayers(level, base, total, Block.UPDATE_ALL);
	}

	/** The same with other {@link Block} update flags. */
	public static int setLayers(ServerLevel level, BlockPos base, int total, int flags) {
		total = Math.clamp(total, 0, MAX_LAYERS);
		if (total > 0) {
			total = Math.min(total, most(level, base));
		}
		int placed = 0;
		BlockPos.MutableBlockPos p = base.mutable();
		for (int i = 0; i < MAX_LAYERS / 8; i++) {
			int want = Math.clamp(total - i * 8, 0, 8);
			BlockState current = level.getBlockState(p);
			boolean isSnow = current.is(Blocks.SNOW);
			if (want > 0) {
				if (!(isSnow || current.isAir() || isBuryable(current))) {
					break;
				}
				if (!isSnow || current.getValue(SnowLayerBlock.LAYERS) != want) {
					BlockState newState = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, want);
					if (i == 0 && !isSnow && !newState.canSurvive(level, p)) {
						break;
					}
					if (isSnow) {
						Block.pushEntitiesUp(current, newState, level, p);
					}
					level.setBlock(p, newState, flags);
				}
				placed += want;
			} else if (isSnow) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), flags);
			} else {
				break;
			}
			p.move(0, 1, 0);
		}
		return placed;
	}
}
