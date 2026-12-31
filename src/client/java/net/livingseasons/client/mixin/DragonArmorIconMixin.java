package net.livingseasons.client.mixin;

import net.livingseasons.client.dragonarmor.EssenceLook;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.Tempering;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A row of small scales in the corner of armor with dragon scales, one for each level. They are gold once it has wings. Below
 * them is a dot for each kind of dragon that gave its scales, and a bright rim for the elder dragon. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class DragonArmorIconMixin {
	@Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void livingseasons$scales(Font font, ItemStack stack, int x, int y, @Nullable String count, CallbackInfo ci) {
		DragonGear gear = DragonGear.of(stack);
		DragonEssence essence = gear.scales() > 0 ? DragonEssence.of(stack) : DragonEssence.NONE; // a tool shows its dragons by itself
		GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
		int steps = Tempering.steps(stack);
		if (steps > 0) {
			String text = "+" + steps;
			g.pose().pushMatrix();
			g.pose().translate(x + 15.5f - font.width(text) * 0.5f, y + 1);
			g.pose().scale(0.5f, 0.5f);
			g.text(font, text, 0, 0, 0xFFFFD866, true);
			g.pose().popMatrix();
		}
		if (essence.elder()) {
			for (int i = 0; i < 15; i++) {
				g.fill(x + i, y, x + i + 1, y + 1, EssenceLook.elder(i / 16f));
				g.fill(x, y + i, x + 1, y + i + 1, EssenceLook.elder(-i / 16f));
				g.fill(x + 1 + i, y + 15, x + i + 2, y + 16, EssenceLook.elder(0.9f - i / 16f + 0.1f));
				g.fill(x + 15, y + 1 + i, x + 16, y + i + 2, EssenceLook.elder(0.9f + i / 16f + 0.1f));
			}
			return;
		}
		int at = 0;
		for (DragonKind kind : essence.kinds()) {
			int left = x + at / 4 * 3;
			int top = y + 5 + at % 4 * 3;
			g.fill(left, top, left + 3, top + 3, 0xFF140C1C);
			g.fill(left, top, left + 2, top + 2, EssenceLook.color(kind));
			at++;
		}
		if (gear.scales() > 0) {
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
