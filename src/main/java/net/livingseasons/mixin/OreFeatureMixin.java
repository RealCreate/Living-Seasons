package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ores replace plain stone wherever it is, also in the walls of our villages. There they find air instead. */
@Mixin(OreFeature.class)
public abstract class OreFeatureMixin {
	@ModifyExpressionValue(method = "doPlace", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState livingseasons$notInWalls(BlockState there, @Local BlockPos.MutableBlockPos pos) {
		return VillagePieces.keepsOreOut(pos) ? Blocks.AIR.defaultBlockState() : there;
	}
}
