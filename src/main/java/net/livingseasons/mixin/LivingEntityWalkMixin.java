package net.livingseasons.mixin;

import net.livingseasons.carts.Cart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Animals that pull a cart are its passengers, but they walk. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityWalkMixin {
	@Shadow
	protected abstract void updateWalkAnimation(float distance);

	@Inject(method = "calculateEntityAnimation", at = @At("HEAD"), cancellable = true)
	private void livingseasons$pull(boolean useY, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.getVehicle() instanceof Cart cart && Cart.isPulling(self) && self.isAlive()) {
			updateWalkAnimation((float) cart.pace());
			ci.cancel();
		}
	}
}
