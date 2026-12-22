package net.livingseasons.mixin;

import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.ClimateZone;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Seasons change the temperature of every biome everywhere in the world. Everything vanilla derives
 * from temperature follows automatically: rain turning into snow, water freezing, snow rendering on clients.
 *
 * World generation is the exception. It asks for temperatures too (to put ice on the sea and snow on the
 * ground), and terrain must not depend on the season it happens to be explored in.
 */
@Mixin(Biome.class)
public abstract class BiomeMixin implements ClimateZone.Holding {
	@Unique
	private volatile ClimateZone livingseasons$zone;

	@Shadow
	public abstract float getBaseTemperature();

	@Shadow
	public abstract boolean hasPrecipitation();

	@Override
	public ClimateZone livingseasons$zone() {
		ClimateZone zone = this.livingseasons$zone;
		return zone != null ? zone : ClimateZone.classify(this.getBaseTemperature(), this.hasPrecipitation());
	}

	@Override
	public void livingseasons$setZone(ClimateZone zone) {
		this.livingseasons$zone = zone;
	}

	@Inject(method = "getTemperature", at = @At("RETURN"), cancellable = true)
	private void livingseasons$seasonalTemperature(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
		// Biomes without weather (deserts, the Nether, the End) are left alone.
		if (this.hasPrecipitation() && SeasonClock.onGameThread()) {
			cir.setReturnValue(cir.getReturnValueF()
				+ SeasonClock.temperatureOffset(this.livingseasons$zone(), this.getBaseTemperature(), pos.getY(), seaLevel));
		}
	}
}
