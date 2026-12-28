package net.livingseasons.mixin;

import net.livingseasons.life.SeasonalLife;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Nothing grows outdoors while it is freezing, and crops grow best in their own seasons.
 * Greenhouses (anything under a roof, also one of glass) keep working all year.
 */
@Mixin({CropBlock.class, StemBlock.class, SweetBerryBushBlock.class, CocoaBlock.class})
public abstract class GrowthMixin {
	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void livingseasons$noWinterGrowth(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (!Climate.canGrow(level, pos)) {
			ci.cancel();
			return;
		}
		// Each crop has its own seasons: out of season it grows slowly, in spring it grows faster.
		float chance = SeasonalLife.growthChance(level, pos, state);
		if (chance < 1f && random.nextFloat() >= chance) {
			ci.cancel();
		} else if (chance > 1f && random.nextFloat() < chance - 1f) {
			SeasonalLife.bonusGrowth(level, pos, state);
		}
	}
}
