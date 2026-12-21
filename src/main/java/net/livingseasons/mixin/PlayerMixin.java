package net.livingseasons.mixin;

import net.livingseasons.world.SeasonServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Blizzards make you burn through food twice as fast. */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float livingseasons$blizzardHunger(float amount) {
		if ((Object) this instanceof ServerPlayer player && SeasonServer.isInBlizzard(player)) {
			return amount * 2f;
		}
		return amount;
	}
}
