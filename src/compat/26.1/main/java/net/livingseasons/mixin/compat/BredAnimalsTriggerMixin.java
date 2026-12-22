package net.livingseasons.mixin.compat;

import net.livingseasons.skills.Adventuring;
import net.minecraft.advancements.criterion.BredAnimalsTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Husbandry: the game fires this trigger for every animal a player breeds, whatever its way of having babies. */
@Mixin(BredAnimalsTrigger.class)
public abstract class BredAnimalsTriggerMixin {
	@Inject(method = "trigger", at = @At("TAIL"))
	private void livingseasons$bred(ServerPlayer player, Animal parent, Animal partner, @Nullable AgeableMob child, CallbackInfo ci) {
		Adventuring.onBred(player, parent, partner, child);
	}
}
