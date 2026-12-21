package net.livingseasons.mixin;

import net.livingseasons.life.SeasonalLife;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.bee.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bees stay home in the hive through the winter and on cold days. */
@Mixin(Bee.class)
public abstract class BeeMixin {
	@Shadow
	private int stayOutOfHiveCountdown;

	@Shadow
	public abstract boolean hasStung();

	@Inject(method = "wantsToEnterHive", at = @At("RETURN"), cancellable = true)
	private void livingseasons$stayHomeInWinter(CallbackInfoReturnable<Boolean> cir) {
		Bee self = (Bee) (Object) this;
		if (!cir.getReturnValueZ() && this.stayOutOfHiveCountdown <= 0 && !this.hasStung() && self.getTarget() == null
			&& self.level() instanceof ServerLevel level && SeasonalLife.beesStayHome(level, self.blockPosition())) {
			cir.setReturnValue(true);
		}
	}
}
