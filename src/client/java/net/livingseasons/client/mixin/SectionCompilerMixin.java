package net.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.client.SeasonalColors;
import net.livingseasons.client.SeasonalLeaves;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Turning leaves are drawn with their brightened texture, and in winter deciduous leaves become bare branches. Nothing in the world changes:
 * it is only a different model while building chunk meshes, so it costs nothing and is fully reversible.
 */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {
	@WrapOperation(method = "compile", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"))
	private BlockStateModel livingseasons$bareBranches(BlockStateModelSet models, BlockState state, Operation<BlockStateModel> original,
		@Local(argsOnly = true) RenderSectionRegion region, @Local(ordinal = 2) BlockPos pos) {
		if (SeasonalColors.isBare(state, region, pos)) {
			return original.call(models, ModBlocks.BARE_BRANCHES.defaultBlockState());
		}
		SeasonalLeaves.Look look = SeasonalColors.seasonalLook(state, region, pos);
		if (look != null) {
			BlockStateModel model = SeasonalLeaves.model(look);
			if (model != null) {
				return model;
			}
		}
		return original.call(models, state);
	}

	@WrapOperation(method = "compile", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;forceOpaque(ZLnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean livingseasons$bareNotOpaque(boolean cutoutLeaves, BlockState state, Operation<Boolean> original, @Local(argsOnly = true) RenderSectionRegion region, @Local(ordinal = 2) BlockPos pos) {
		if (SeasonalColors.isBare(state, region, pos)) {
			return false;
		}
		return original.call(cutoutLeaves, state);
	}
}
