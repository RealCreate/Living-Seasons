package net.livingseasons.client.mixin.maps;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.client.maps.MapColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Xaero's World Map draws a region again when this number has changed, as it does after a change in its color settings. */
@Pseudo
@Mixin(targets = "xaero.map.settings.ModSettings", remap = false)
public abstract class XaeroCacheMixin {
	@ModifyReturnValue(method = "getRegionCacheHashCode", at = @At("RETURN"))
	private int livingseasons$season(int hash) {
		return hash + MapColors.step() * 0x9E3779B1;
	}
}
