package net.livingseasons.client.villagers;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.livingseasons.client.compat.DrawnButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * What else you can do with whom you trade: talk, or look at their quests. On our page these are wide buttons with a word on them, in
 * a row below the name. Beside the game's own window there is only room for a picture, and the word is in the tooltip.
 */
public abstract class CounterButton extends DrawnButton {
	private static final int ROW_X = 112, ROW_Y = 10, ROW_W = 160, ROW_H = 15, GAP = 4;
	private final int order, smallW, smallH, sideX, sideY, color;

	/**
	 * @param order  the lower one is further left
	 * @param smallW the size of the picture
	 * @param sideX  where it is beside the game's own window, from its right edge
	 * @param sideY  the same from its top
	 */
	protected CounterButton(int order, Component word, int color, int smallW, int smallH, int sideX, int sideY) {
		super(0, 0, smallW, smallH, word);
		this.order = order;
		this.color = color;
		this.smallW = smallW;
		this.smallH = smallH;
		this.sideX = sideX;
		this.sideY = sideY;
	}

	/** Draws the picture at the origin, in its own size. */
	protected abstract void picture(GuiGraphicsExtractor g, boolean lit);

	/** Something new waits behind it. */
	protected boolean waiting() {
		return false;
	}

	/** Everything moves when the window changes its size, or when another button comes along. */
	public static void placeAll(Screen screen) {
		List<CounterButton> all = Screens.getWidgets(screen).stream().filter(CounterButton.class::isInstance).map(CounterButton.class::cast)
			.sorted(java.util.Comparator.comparingInt(b -> b.order)).toList();
		int left = (screen.width - 276) / 2, top = (screen.height - 166) / 2;
		for (int i = 0; i < all.size(); i++) {
			CounterButton b = all.get(i);
			if (TradingPage.on()) {
				int w = (ROW_W - GAP * (all.size() - 1)) / all.size();
				b.setSize(w, ROW_H);
				b.setPosition(left + ROW_X + i * (w + GAP), top + ROW_Y);
				b.setTooltip(null);
			} else {
				b.setSize(b.smallW, b.smallH);
				b.setPosition(left + 276 + b.sideX, top + b.sideY);
				b.setTooltip(Tooltip.create(b.getMessage()));
			}
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g) {
		boolean lit = isHovered() || isFocused();
		if (!TradingPage.on()) {
			g.pose().pushMatrix();
			g.pose().translate(getX(), getY());
			picture(g, lit);
			g.pose().popMatrix();
			if (waiting()) {
				VillageScreen.seal(g, getX() + 19, getY() - 4);
			}
			return;
		}
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		g.fill(x, y, x + w, y + h, lit ? 0xFFF6D676 : 0xFF3B2716);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x50FFFFFF);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x50000000);
		if (lit) {
			g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x28FFFFFF);
		}
		Font font = Minecraft.getInstance().font;
		float size = (h - 3f) / smallH;
		int picture = Math.round(smallW * size), from = x + (w - picture - 4 - font.width(getMessage())) / 2;
		g.pose().pushMatrix();
		g.pose().translate(from, y + 1.5f);
		g.pose().scale(size, size);
		picture(g, lit);
		g.pose().popMatrix();
		g.text(font, getMessage(), from + picture + 4, y + (h - 7) / 2, 0xFFFFF6DC, true);
		if (waiting()) {
			VillageScreen.seal(g, x + w - 9, y - 4);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
