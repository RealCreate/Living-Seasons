package net.livingseasons.mixin;

import net.livingseasons.chat.NameColors;
import net.livingseasons.paths.Paths;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The list of players (Tab) shows the title of everyone's main path, and names in their colors. */
@Mixin(ServerPlayer.class)
public abstract class PlayerListNameMixin {
	@Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
	private void livingseasons$title(CallbackInfoReturnable<Component> cir) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		String title = cir.getReturnValue() == null ? Paths.title(self) : null;
		if (title != null) {
			cir.setReturnValue(Component.empty().append(self.getDisplayName()).append(Component.literal(", " + title).withStyle(ChatFormatting.GRAY)));
		} else if (cir.getReturnValue() == null && NameColors.of(self) != NameColors.Shade.WHITE) {
			cir.setReturnValue(self.getDisplayName());
		}
	}
}
