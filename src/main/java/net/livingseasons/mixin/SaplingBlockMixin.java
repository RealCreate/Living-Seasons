package net.livingseasons.mixin;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SaplingBlock.class)
public abstract class SaplingBlockMixin {
	@Shadow
	public abstract void advanceTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random);

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void livingseasons$seasonalSaplings(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (!Climate.canGrow(level, pos)) {
			ci.cancel();
			return;
		}
		// Ash-rich burned ground: trees grow back fastest there.
		if (level.getBlockState(pos.below()).is(ModBlocks.SCORCHED_EARTH) && level.getMaxLocalRawBrightness(pos.above()) >= 9 && random.nextInt(3) == 0) {
			this.advanceTree(level, pos, state, random);
			ci.cancel();
		}
	}
}
