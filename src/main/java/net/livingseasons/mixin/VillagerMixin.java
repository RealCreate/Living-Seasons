package net.livingseasons.mixin;

import net.livingseasons.villagers.Trading;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Villagers trade by what their village thinks of you. */
@Mixin(Villager.class)
public abstract class VillagerMixin {
	@Inject(method = "startTrading", at = @At("HEAD"), cancellable = true)
	private void livingseasons$begin(Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer p && !Trading.begin((Villager) (Object) this, p)) {
			ci.cancel();
		}
	}

	@Inject(method = "startTrading", at = @At("TAIL"))
	private void livingseasons$opened(Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer p) {
			Trading.opened((Villager) (Object) this, p);
		}
	}

	/** Before the new prices are sent. */
	@Inject(method = "updateSpecialPrices", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/npc/villager/Villager;getTradingPlayer()Lnet/minecraft/world/entity/player/Player;"))
	private void livingseasons$price(Player player, CallbackInfo ci) {
		Trading.price((Villager) (Object) this, player);
	}

	@Inject(method = "setTradingPlayer", at = @At("TAIL"))
	private void livingseasons$putAway(@Nullable Player player, CallbackInfo ci) {
		Villager self = (Villager) (Object) this;
		if (player == null && !self.level().isClientSide()) {
			Trading.putAway(self);
		}
	}

	@Inject(method = "restock", at = @At("HEAD"))
	private void livingseasons$restock(CallbackInfo ci) {
		Trading.restocked((Villager) (Object) this);
	}

	@Inject(method = "updateTrades", at = @At("TAIL"))
	private void livingseasons$noBooks(ServerLevel level, CallbackInfo ci) {
		Trading.sellNoBooks((Villager) (Object) this);
	}
}
