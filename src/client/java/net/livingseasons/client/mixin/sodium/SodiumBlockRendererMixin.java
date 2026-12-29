package net.livingseasons.client.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.livingseasons.client.SeasonalColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** With fast leaves, Sodium must not fill the gaps between bare branches with black. */
@Pseudo
@Mixin(BlockRenderer.class)
public abstract class SodiumBlockRendererMixin extends AbstractBlockRenderContext {
	@WrapOperation(method = "renderModel", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;forceOpaque(ZLnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean livingseasons$bareNotOpaque(boolean cutoutLeaves, BlockState state, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
		return !SeasonalColors.isBare(state, this.slice, pos) && original.call(cutoutLeaves, state);
	}
}
