package net.livingseasons.client.mixin;

import net.livingseasons.client.deeds.RecipeNote;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** New recipes come on a small scroll in our own style. */
@Mixin(RecipeToast.class)
public abstract class RecipeToastMixin implements Toast {
	@Shadow
	@Final
	private List<?> recipeItems;
	@Shadow
	private int displayedRecipeIndex;

	@Override
	public int width() {
		return SeasonsConfig.INSTANCE.advancementStyle ? RecipeNote.WIDTH : DEFAULT_WIDTH;
	}

	@Override
	public int height() {
		return SeasonsConfig.INSTANCE.advancementStyle ? RecipeNote.HEIGHT : SLOT_HEIGHT;
	}

	/** Still one slot, so that it does not keep others waiting. */
	@Override
	public int occcupiedSlotCount() {
		return 1;
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void livingseasons$note(GuiGraphicsExtractor g, Font font, long visibleFor, CallbackInfo ci) {
		if (SeasonsConfig.INSTANCE.advancementStyle && !recipeItems.isEmpty()) {
			var entry = (RecipeEntryAccessor) recipeItems.get(displayedRecipeIndex);
			RecipeNote.extract(g, font, entry.livingseasons$unlockedItem(), recipeItems.size(), visibleFor);
			ci.cancel();
		}
	}
}
