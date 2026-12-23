package net.livingseasons.mixin;

import net.livingseasons.dragon.Dragon;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** On a dragon in the air, sneaking flies down. You get off once it stands. */
@Mixin(Player.class)
public abstract class DragonRiderMixin {
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void livingseasons$stayOn(CallbackInfoReturnable<Boolean> cir) {
		Player self = (Player) (Object) this;
		if (self.getVehicle() instanceof Dragon dragon && dragon.holdsRider(self)) {
			cir.setReturnValue(false);
		}
	}
}
