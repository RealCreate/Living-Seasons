package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.SpawnUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Iron golems need air above the ground. Our snow and leaves also fall where Minecraft has none, and would stop every
 * iron farm under the open sky for a season, so for golems they count as air.
 */
@Mixin(SpawnUtil.class)
public abstract class SpawnUtilMixin {
	@WrapOperation(method = "moveToPossibleSpawnPosition", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/util/SpawnUtil$Strategy;canSpawnOn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
	private static boolean livingseasons$golemsInSnow(SpawnUtil.Strategy strategy, ServerLevel level, BlockPos pos, BlockState ground, BlockPos abovePos, BlockState above, Operation<Boolean> original) {
		if (strategy == SpawnUtil.Strategy.LEGACY_IRON_GOLEM && (above.is(Blocks.SNOW) || above.is(ModBlocks.LEAF_PILE))) {
			above = Blocks.AIR.defaultBlockState();
		}
		return original.call(strategy, level, pos, ground, abovePos, above);
	}
}
