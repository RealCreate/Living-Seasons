package net.livingseasons.mixin;

import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Seasons change the temperature of every biome everywhere in the world. Everything vanilla derives
 * from temperature follows automatically: rain turning into snow, water freezing, snow rendering on clients.
 */
@Mixin(Biome.class)
public abstract class BiomeMixin {
	@Shadow
	public abstract float getBaseTemperature();

	@Shadow
	public abstract boolean hasPrecipitation();

	@Inject(method = "getTemperature", at = @At("RETURN"), cancellable = true)
	private void livingseasons$seasonalTemperature(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
		// Biomes without weather (deserts, the Nether, the End) are left alone.
		if (SeasonClock.isActive() && this.hasPrecipitation()) {
			cir.setReturnValue(cir.getReturnValueF() + SeasonClock.temperatureOffset(this.getBaseTemperature(), pos.getY(), seaLevel));
		}
	}
}
