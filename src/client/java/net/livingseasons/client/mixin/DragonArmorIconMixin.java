package net.livingseasons.client.mixin;

import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A row of small scales in the corner of armor with dragon scales, one for each level. They are gold once it has wings. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class DragonArmorIconMixin {
	@Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void livingseasons$scales(Font font, ItemStack stack, int x, int y, @Nullable String count, CallbackInfo ci) {
		DragonGear gear = DragonGear.of(stack);
		if (gear.scales() > 0) {
			GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
			int light = gear.wings() ? 0xFFFFE08C : 0xFFE0B4FF;
			int dark = gear.wings() ? 0xFFC88420 : 0xFF8A46C8;
			for (int i = 0; i < gear.scales(); i++) {
				int left = x + i * 4;
				g.fill(left, y, left + 4, y + 4, 0xFF1C0E28);
				g.fill(left + 1, y, left + 3, y + 1, light);
				g.fill(left, y + 1, left + 3, y + 2, dark);
				g.fill(left + 1, y + 1, left + 3, y + 3, dark);
			}
		}
	}
}
