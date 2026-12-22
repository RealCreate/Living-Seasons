package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.deeds.Heralds;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rewards and the leaderboard when an advancement is completed, and our own message in chat. */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
	@Shadow
	private ServerPlayer player;

	@Shadow
	public abstract AdvancementProgress getOrStartProgress(AdvancementHolder holder);

	@Inject(method = "award", at = @At("RETURN"))
	private void livingseasons$completed(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && getOrStartProgress(holder).isDone()) {
			Deeds.onCompleted(player, holder);
		}
	}

	@WrapWithCondition(method = "lambda$award$0", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
	private boolean livingseasons$quiet(PlayerList players, Component message, boolean overlay) {
		return !Deeds.isQuiet();
	}

	@WrapOperation(method = "lambda$award$0", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/advancements/AdvancementType;createAnnouncement(Lnet/minecraft/advancements/AdvancementHolder;Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/network/chat/MutableComponent;"))
	private MutableComponent livingseasons$announce(AdvancementType type, AdvancementHolder holder, ServerPlayer player, Operation<MutableComponent> original,
		@Local(argsOnly = true) DisplayInfo display) {
		return SeasonsConfig.INSTANCE.advancementStyle ? Heralds.announce(holder, display, player) : original.call(type, holder, player);
	}
}
