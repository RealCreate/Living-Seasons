package net.livingseasons.client;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A seasonal color for a leaf block, on top of its vanilla tint. */
@FunctionalInterface
public interface LeafTint {
	int color(BlockState state, BlockAndTintGetter level, BlockPos pos, int base);
}
