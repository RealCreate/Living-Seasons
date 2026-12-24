package net.livingseasons.mixin;

import net.livingseasons.paths.Paths;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every trade counts for the Trader path. */
@Mixin(AbstractVillager.class)
public abstract class TradeMixin {
	@Shadow
	public abstract @Nullable Player getTradingPlayer();

	@Inject(method = "notifyTrade", at = @At("TAIL"))
	private void livingseasons$traded(MerchantOffer offer, CallbackInfo ci) {
		if (getTradingPlayer() instanceof ServerPlayer player) {
			Paths.traded(player, offer);
		}
	}
}
