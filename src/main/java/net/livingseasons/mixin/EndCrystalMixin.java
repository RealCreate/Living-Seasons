package net.livingseasons.mixin;

import net.livingseasons.dragonfight.DragonFights;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Crystals on the pillars crack before they break while the dragon lives. */
@Mixin(EndCrystal.class)
public abstract class EndCrystalMixin {
	/** After the game has thrown out what can't hurt it, such as the fire it stands in. */
	@Inject(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/boss/enderdragon/EndCrystal;isRemoved()Z"), cancellable = true)
	private void livingseasons$crack(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
		EndCrystal self = (EndCrystal) (Object) this;
		if (!self.isRemoved() && DragonFights.holds(self, level, source)) {
			cir.setReturnValue(true);
		}
	}
}
