package net.livingseasons.mixin;

import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.SurfaceSim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swap vanilla's simple ice-and-snow tick for the seasonal surface simulation. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	@Inject(method = "tickPrecipitation", at = @At("HEAD"), cancellable = true)
	private void livingseasons$seasonalSurface(BlockPos pos, CallbackInfo ci) {
		ServerLevel self = (ServerLevel) (Object) this;
		if (SeasonClock.isActive() && self.dimensionType().hasSkyLight()) {
			SurfaceSim.tickColumn(self, pos);
			ci.cancel();
		}
	}
}
