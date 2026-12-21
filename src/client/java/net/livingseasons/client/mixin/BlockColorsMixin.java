package net.livingseasons.client.mixin;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.client.SeasonalColors;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Set;

/** Wrap the vanilla leaf tints with seasonal colors, and color the leaf piles. */
@Mixin(BlockColors.class)
public abstract class BlockColorsMixin {
	@Inject(method = "createDefault", at = @At("RETURN"))
	private static void livingseasons$seasonalTints(CallbackInfoReturnable<BlockColors> cir) {
		BlockColors colors = cir.getReturnValue();
		for (Block leaves : new Block[]{Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.DARK_OAK_LEAVES}) {
			BlockTintSource original = colors.getTintSource(leaves.defaultBlockState(), 0);
			if (original == null) {
				continue;
			}
			colors.register(List.of(new BlockTintSource() {
				@Override
				public int color(BlockState state) {
					return original.color(state);
				}

				@Override
				public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
					return SeasonalColors.leaves(state, level, pos, original.colorInWorld(state, level, pos));
				}

				@Override
				public Set<Property<?>> relevantProperties() {
					return original.relevantProperties();
				}
			}), leaves);
		}
		colors.register(List.of(new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return 0xFFDB6A1C;
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return SeasonalColors.leafPile(pos);
			}
		}), ModBlocks.LEAF_PILE);
	}
}
