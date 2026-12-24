package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.carts.Cargo;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever is carried on a cart or in a cage keeps still, and the sun does not set them on fire. */
@Mixin(Mob.class)
public abstract class MobCarriedMixin {
	@ModifyReturnValue(method = "isEffectiveAi", at = @At("RETURN"))
	private boolean livingseasons$still(boolean thinks) {
		return thinks && !Cargo.isCarried((Mob) (Object) this);
	}

	@ModifyReturnValue(method = "isSunBurnTick", at = @At("RETURN"))
	private boolean livingseasons$shade(boolean burns) {
		return burns && !Cargo.isCarried((Mob) (Object) this);
	}
}
