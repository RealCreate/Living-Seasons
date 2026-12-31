package net.livingseasons.client.mixin;

import net.livingseasons.client.bars.BossBars;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public class BossOverlayMixin {
	/** Only when one of the bars is ours. All others stay with the game. */
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void livingseasons$bars(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (BossBars.draw((BossOverlayAccessor) this, g)) {
			ci.cancel();
		}
	}
}
