package net.livingseasons.mixin;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpreadingSnowyBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Grass sleeps under the snow. In vanilla more than one layer kills it, so every deep winter would end in bare dirt. */
@Mixin(SpreadingSnowyBlock.class)
public abstract class SpreadingSnowyBlockMixin {
	@Inject(method = "canStayAlive", at = @At("HEAD"), cancellable = true)
	private static void livingseasons$sleepUnderSnow(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (SeasonClock.isActive()) {
			BlockState above = level.getBlockState(pos.above());
			if (above.is(Blocks.SNOW) || above.is(ModBlocks.LEAF_PILE)) {
				cir.setReturnValue(true);
			}
		}
	}
}
