package net.livingseasons.client.mixin;

import net.livingseasons.client.deeds.AdvancementsView;
import net.livingseasons.client.deeds.DeedToast;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.multiplayer.ClientAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.Map;

/** Our scroll instead of the game's pop-up, and access to what the advancement book shows. */
@Mixin(ClientAdvancements.class)
public abstract class ClientAdvancementsMixin implements AdvancementsView {
	@Override
	@Accessor("progress")
	public abstract Map<AdvancementHolder, AdvancementProgress> livingseasons$progress();

	@Override
	@Accessor("tree")
	public abstract AdvancementTree livingseasons$tree();

	@ModifyArg(method = "update", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/components/toasts/ToastManager;addToast(Lnet/minecraft/client/gui/components/toasts/Toast;)V"))
	private Toast livingseasons$scroll(Toast toast) {
		return SeasonsConfig.INSTANCE.advancementStyle && toast instanceof AdvancementToast
			? DeedToast.of(((AdvancementToastAccessor) toast).livingseasons$advancement(), toast) : toast;
	}
}
