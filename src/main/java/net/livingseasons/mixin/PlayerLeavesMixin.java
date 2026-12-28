package net.livingseasons.mixin;

import net.livingseasons.together.Seats;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before a player who leaves is saved, they get off what belongs to others. */
@Mixin(PlayerList.class)
public abstract class PlayerLeavesMixin {
	@Inject(method = "remove", at = @At("HEAD"))
	private void livingseasons$getOff(ServerPlayer player, CallbackInfo ci) {
		Seats.leave(player);
	}
}
