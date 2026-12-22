package net.livingseasons.mixin.compat;

import net.livingseasons.skills.Adventuring;
import net.minecraft.advancements.criterion.TameAnimalTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Husbandry: the game fires this trigger for every animal a player tames. */
@Mixin(TameAnimalTrigger.class)
public abstract class TameAnimalTriggerMixin {
	@Inject(method = "trigger", at = @At("TAIL"))
	private void livingseasons$tamed(ServerPlayer player, Animal animal, CallbackInfo ci) {
		Adventuring.onTamed(player, animal);
	}
}
