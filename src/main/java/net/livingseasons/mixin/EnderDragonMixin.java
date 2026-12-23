package net.livingseasons.mixin;

import net.livingseasons.dragonfight.DragonFights;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The dragon's stages and attacks, and what its fighters get. */
@Mixin(EnderDragon.class)
public abstract class EnderDragonMixin {
	@Inject(method = "aiStep", at = @At("TAIL"))
	private void livingseasons$fight(CallbackInfo ci) {
		EnderDragon self = (EnderDragon) (Object) this;
		if (!self.level().isClientSide() && !self.isNoAi()) {
			DragonFights.tick(self);
		}
	}

	/** Where the dragon calls this and not inside it: YUNG's island replaces the method. */
	@Inject(method = {"tickDeath", "kill"}, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/dimension/end/EnderDragonFight;setDragonKilled(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;)V"))
	private void livingseasons$won(CallbackInfo ci) {
		EnderDragon self = (EnderDragon) (Object) this;
		if (self.getUUID().equals(self.getDragonFight().dragonUUID())) {
			DragonFights.onKilled(self);
		}
	}
}
