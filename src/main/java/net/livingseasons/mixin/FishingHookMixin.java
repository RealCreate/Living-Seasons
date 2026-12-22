package net.livingseasons.mixin;

import net.livingseasons.skills.Adventuring;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fishing: fish bite sooner as your level grows. */
@Mixin(FishingHook.class)
public abstract class FishingHookMixin {
	@Shadow
	private int nibble;
	@Shadow
	private int timeUntilLured;
	@Shadow
	private int timeUntilHooked;

	@Shadow
	public abstract Player getPlayerOwner();

	@Inject(method = "catchingFish", at = @At("HEAD"))
	private void livingseasons$fasterBite(BlockPos pos, CallbackInfo ci) {
		if (nibble <= 0 && timeUntilHooked <= 0 && timeUntilLured > 1 && getPlayerOwner() instanceof ServerPlayer player) {
			timeUntilLured = Math.max(1, timeUntilLured - Adventuring.fasterBite(player, player.getRandom()));
		}
	}
}
