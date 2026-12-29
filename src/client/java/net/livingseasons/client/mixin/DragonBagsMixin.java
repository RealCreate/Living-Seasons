package net.livingseasons.client.mixin;

import net.livingseasons.dragon.Dragon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** On a dragon without bags, and for a friend on the seat behind, the inventory key shows your own inventory as ever. */
@Mixin(MultiPlayerGameMode.class)
public abstract class DragonBagsMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "isServerControlledInventory", at = @At("HEAD"), cancellable = true)
	private void livingseasons$bags(CallbackInfoReturnable<Boolean> cir) {
		if (minecraft.player != null && minecraft.player.getVehicle() instanceof Dragon dragon && !dragon.opensBags(minecraft.player)) {
			cir.setReturnValue(false);
		}
	}
}
