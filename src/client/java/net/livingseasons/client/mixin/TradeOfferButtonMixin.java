package net.livingseasons.client.mixin;

import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.villagers.TradingPage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The rows of the list of trades. */
@Mixin(targets = "net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton")
public abstract class TradeOfferButtonMixin extends AbstractWidget {
	@Shadow
	@Final
	private MerchantOffer offer;

	private TradeOfferButtonMixin(int x, int y, int width, int height, Component message) {
		super(x, y, width, height, message);
	}

	@Shadow
	private void extractTooltip(GuiGraphicsExtractor g) {
	}

	@Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
	private void livingseasons$row(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!TradingPage.on()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean chosen = false;
		if (ClientCompat.screen(mc) instanceof MerchantScreen screen) {
			MerchantOffers offers = screen.getMenu().getOffers();
			int selected = ((MerchantScreenAccessor) screen).livingseasons$selected();
			chosen = selected >= 0 && selected < offers.size() && offers.get(selected) == offer;
		}
		TradingPage.row(g, mc.font, getX(), getY(), offer, isHovered() || isFocused(), chosen);
		extractTooltip(g);
		ci.cancel();
	}
}
