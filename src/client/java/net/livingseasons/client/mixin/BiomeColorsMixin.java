package net.livingseasons.client.mixin;

import net.livingseasons.client.SeasonalColors;
import net.livingseasons.client.distant.FarTints;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Grass dries to straw in hot summers and browns in fall, starting up on the mountains. */
@Mixin(BiomeColors.class)
public abstract class BiomeColorsMixin {
	@Inject(method = "getAverageGrassColor", at = @At("RETURN"), cancellable = true)
	private static void livingseasons$seasonalGrass(BlockAndTintGetter level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		if (!FarTints.ask(level)) {
			cir.setReturnValue(SeasonalColors.grass(level, pos, cir.getReturnValueI()));
		}
	}
}
