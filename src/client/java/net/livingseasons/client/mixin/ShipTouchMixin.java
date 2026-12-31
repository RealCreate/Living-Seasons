package net.livingseasons.client.mixin;

import net.livingseasons.client.ships.ShipTouch;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clicks on the bow and the stern of a ship reach it. */
@Mixin(Minecraft.class)
public abstract class ShipTouchMixin {
	@Shadow
	private int rightClickDelay;

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void livingseasons$touchShip(CallbackInfo ci) {
		if (ShipTouch.click((Minecraft) (Object) this, false)) {
			rightClickDelay = 8;
			ci.cancel();
		}
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void livingseasons$hitShip(CallbackInfoReturnable<Boolean> cir) {
		if (ShipTouch.click((Minecraft) (Object) this, true)) {
			cir.setReturnValue(false);
		}
	}
}
