package net.livingseasons.mixin;

import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Rain or snow over a river follows the land around it. */
@Mixin(Level.class)
public abstract class LevelMixin {
	@Redirect(method = "precipitationAt", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation livingseasons$localPrecipitation(Biome biome, BlockPos pos, int seaLevel) {
		return Climate.precipitation((Level) (Object) this, pos);
	}
}
