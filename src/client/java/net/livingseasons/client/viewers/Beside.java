package net.livingseasons.client.viewers;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.livingseasons.client.villagers.TradingPage;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.renderer.Rect2i;

import java.util.ArrayList;
import java.util.List;

/** What our screens draw outside the window that the game knows of, so that the item list of a viewer keeps clear of it. */
public final class Beside {
	private static final int TRADING_WIDTH = 276, TRADING_HEIGHT = 166;

	private Beside() {
	}

	public static List<Rect2i> areas(Screen screen) {
		List<Rect2i> out = new ArrayList<>();
		if (screen instanceof MerchantScreen && TradingPage.on()) {
			out.add(new Rect2i((screen.width - TRADING_WIDTH) / 2 - TradingPage.LEFT, (screen.height - TRADING_HEIGHT) / 2 - TradingPage.TOP, TradingPage.WIDTH, TradingPage.HEIGHT));
		}
		// Bookmarks, tags and the like.
		for (AbstractWidget widget : Screens.getWidgets(screen)) {
			if (widget.isVisible() && widget.getClass().getName().startsWith("net.livingseasons.")) {
				out.add(new Rect2i(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()));
			}
		}
		return out;
	}
}
