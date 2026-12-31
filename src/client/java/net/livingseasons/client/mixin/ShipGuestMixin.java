package net.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.ships.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** On the ship of someone else the inventory key opens your own bags, not the ship's book, which is not for you. */
@Mixin(MultiPlayerGameMode.class)
public abstract class ShipGuestMixin {
	@ModifyReturnValue(method = "isServerControlledInventory", at = @At("RETURN"))
	private boolean livingseasons$ownBags(boolean vehicle) {
		var player = Minecraft.getInstance().player;
		return vehicle && !(player != null && player.getVehicle() instanceof Ship ship && !ship.crew().allows(player));
	}
}
