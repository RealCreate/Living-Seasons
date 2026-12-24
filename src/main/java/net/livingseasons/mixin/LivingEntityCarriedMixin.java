package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.carts.Cargo;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No golem and no monster goes for someone who is carried on a cart or in a cage. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityCarriedMixin {
	@ModifyReturnValue(method = "canBeSeenAsEnemy", at = @At("RETURN"))
	private boolean livingseasons$leaveAlone(boolean seen) {
		return seen && !Cargo.isCarried((LivingEntity) (Object) this);
	}
}
