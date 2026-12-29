package net.livingseasons.mixin;

import net.livingseasons.people.People;
import net.livingseasons.people.Talks;
import net.livingseasons.villagers.Trading;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.livingseasons.people.HomeVillages;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Villagers trade by what their village thinks of you. */
@Mixin(Villager.class)
public abstract class VillagerMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void livingseasons$live(CallbackInfo ci) {
		if (!((Villager) (Object) this).level().isClientSide()) {
			People.tick((Villager) (Object) this);
			net.livingseasons.work.Work.tick((Villager) (Object) this);
		}
	}

	@WrapWithCondition(method = "customServerAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/Brain;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
	private boolean livingseasons$think(Brain<?> brain, ServerLevel level, LivingEntity self) {
		return !HomeVillages.isDreaming(level, (Villager) self);
	}

	@Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
	private void livingseasons$talk(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (hand == InteractionHand.MAIN_HAND && Talks.meet(player, (Villager) (Object) this)) {
			cir.setReturnValue(InteractionResult.SUCCESS);
		}
	}

	/** The people of a home village have children in their own way, see Families. Those in a breeder keep to the rules of the game. */
	@Inject(method = "canBreed", at = @At("RETURN"), cancellable = true)
	private void livingseasons$family(CallbackInfoReturnable<Boolean> cir) {
		Villager self = (Villager) (Object) this;
		if (cir.getReturnValue() && net.livingseasons.people.Families.isOurs(self) && !net.livingseasons.people.Families.isShutIn(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "getBreedOffspring(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/AgeableMob;)Lnet/minecraft/world/entity/npc/villager/Villager;", at = @At("RETURN"))
	private void livingseasons$child(ServerLevel level, AgeableMob partner, CallbackInfoReturnable<Villager> cir) {
		if (cir.getReturnValue() != null && partner instanceof Villager other) {
			People.baby(cir.getReturnValue(), (Villager) (Object) this, other);
		}
	}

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
