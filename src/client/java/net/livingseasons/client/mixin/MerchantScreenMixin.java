package net.livingseasons.client.mixin;

import net.livingseasons.client.villagers.CounterButton;
import net.livingseasons.client.villagers.TradingPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffers;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the trading screen as a page of our book. What it does stays the game's own. */
@Mixin(MerchantScreen.class)
public abstract class MerchantScreenMixin extends AbstractContainerScreen<MerchantMenu> {
	@Shadow
	private int selectedOfferIndex;
	@Shadow
	private static Identifier SCROLLER_SPRITE;
	@Shadow
	private static Identifier SCROLLER_DISABLED_SPRITE;

	private MerchantScreenMixin(MerchantMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void livingseasons$page(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (TradingPage.on()) {
			super.extractBackground(g);
			MerchantOffers offers = menu.getOffers();
			TradingPage.background(g, leftPos, topPos, selectedOfferIndex >= 0 && selectedOfferIndex < offers.size() ? offers.get(selectedOfferIndex) : null);
			ci.cancel();
		}
	}

	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
	private void livingseasons$headings(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (TradingPage.on()) {
			TradingPage.headings(g, font, title, menu, children().stream().anyMatch(CounterButton.class::isInstance));
			ci.cancel();
		}
	}

	@Inject(method = "extractProgressBar", at = @At("HEAD"), cancellable = true)
	private void livingseasons$noProgress(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (TradingPage.on()) {
			ci.cancel(); // the heading has it
		}
	}

	@Redirect(method = "createScrollableLayout", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/MerchantScreen;SCROLLER_SPRITE:Lnet/minecraft/resources/Identifier;", opcode = Opcodes.GETSTATIC))
	private Identifier livingseasons$scroller() {
		return TradingPage.on() ? TradingPage.SCROLLER : SCROLLER_SPRITE;
	}

	@Redirect(method = "createScrollableLayout", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/MerchantScreen;SCROLLER_DISABLED_SPRITE:Lnet/minecraft/resources/Identifier;", opcode = Opcodes.GETSTATIC))
	private Identifier livingseasons$scrollerOff() {
		return TradingPage.on() ? TradingPage.SCROLLER_DISABLED : SCROLLER_DISABLED_SPRITE;
	}

	/** The rim of the book belongs to it: a click there must not throw away what you hold. */
	@Override
	protected boolean hasClickedOutside(double x, double y) {
		return super.hasClickedOutside(x, y) && !(TradingPage.on() && x >= leftPos - TradingPage.LEFT && x < leftPos + imageWidth + TradingPage.LEFT
			&& y >= topPos - TradingPage.TOP && y < topPos + imageHeight + TradingPage.LEFT);
	}
}
