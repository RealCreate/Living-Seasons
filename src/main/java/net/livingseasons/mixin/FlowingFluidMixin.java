package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.world.WaterSim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.FlowingFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Flood water doesn't make new water sources, so all of it can drain away again. */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
	@ModifyExpressionValue(method = "getNewLiquid", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/material/FlowingFluid;canConvertToSource(Lnet/minecraft/server/level/ServerLevel;)Z"))
	private boolean livingseasons$floodsMakeNoSources(boolean original, @Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos) {
		return original && !WaterSim.touchesFlood(level, pos);
	}
}
