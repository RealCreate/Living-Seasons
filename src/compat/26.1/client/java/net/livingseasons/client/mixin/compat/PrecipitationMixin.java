package net.livingseasons.client.mixin.compat;

import net.livingseasons.world.Climate;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Rain or snow over a river follows the land around it. */
@Mixin(WeatherEffectRenderer.class)
public abstract class PrecipitationMixin {
	@Redirect(method = "getPrecipitationAt", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation livingseasons$localPrecipitation(Biome biome, BlockPos pos, int seaLevel, Level level, BlockPos original) {
		return Climate.precipitation(level, pos);
	}
}
