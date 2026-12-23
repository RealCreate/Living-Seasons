package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.skills.Riding;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Riding: a proud mount turns you away before it eats your food. Name tags, leads and spawn eggs work as always. */
@Mixin(Mob.class)
public abstract class MobInteractMixin {
	@WrapOperation(method = "interact", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/Mob;mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
	private InteractionResult livingseasons$tame(Mob mob, Player player, InteractionHand hand, Operation<InteractionResult> original) {
		return Riding.interact(mob, player, hand, () -> original.call(mob, player, hand));
	}
}
