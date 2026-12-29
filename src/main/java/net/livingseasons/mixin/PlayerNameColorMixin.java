package net.livingseasons.mixin;

import net.livingseasons.chat.NameColors;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wherever a player's name is shown, it has the color they chose. White leaves it to the game and its teams. */
@Mixin(Player.class)
public abstract class PlayerNameColorMixin {
	@Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
	private void livingseasons$color(CallbackInfoReturnable<Component> cir) {
		NameColors.Shade shade = NameColors.of((Player) (Object) this);
		if (shade != NameColors.Shade.WHITE) {
			cir.setReturnValue(cir.getReturnValue().copy().withColor(shade.color));
		}
	}
}
