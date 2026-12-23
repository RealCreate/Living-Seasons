package net.livingseasons.client.mixin;

import net.livingseasons.client.deeds.ToastStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
	@Shadow
	@Final
	private List<?> visibleToasts;

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void livingseasons$arrange(GuiGraphicsExtractor g, CallbackInfo ci) {
		ToastStack.arrange(visibleToasts.stream().map(t -> ((ToastInstanceAccessor) t).livingseasons$toast()).toList());
	}
}
