package net.livingseasons.client.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.RecipeToast$Entry")
public interface RecipeEntryAccessor {
	@Accessor("unlockedItem")
	ItemStack livingseasons$unlockedItem();
}
