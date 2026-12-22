package net.livingseasons.mixin;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.world.Avalanches;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** One snowball on a loaded slope can set off an avalanche. */
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
	@Inject(method = "onHitBlock", at = @At("HEAD"))
	private void livingseasons$snowballAvalanche(BlockHitResult hit, CallbackInfo ci) {
		Projectile self = (Projectile) (Object) this;
		if (self instanceof Snowball && self.level() instanceof ServerLevel level) {
			if (Avalanches.disturb(level, hit.getBlockPos()) && self.getOwner() instanceof ServerPlayer player) {
				Deeds.add(player, "avalanche_start", 1);
			}
		}
	}
}
