package net.livingseasons.client.book;

import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.deeds.Seals;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/** One side of a leaf. It is drawn flat in its own coordinates, and the book bends it. */
abstract class Page {
	/** Where the writing begins, and how wide it may be. */
	static final int X = 10, W = 162, MIDDLE = X + W / 2;

	final OpenBook book;
	final Font font;
	final List<Spot> spots = new ArrayList<>();
	/** Set by the book once it knows on which side the page lies. */
	boolean left;

	Page(OpenBook book) {
		this.book = book;
		this.font = book.font();
	}

	/** Adds what can be clicked. Called again whenever something changed. */
	void build() {
	}

	abstract void draw(GuiGraphicsExtractor g);

	boolean isTorn() {
		return false;
	}

	/** Changes when the page has to be built again. */
	int state() {
		return 0;
	}

	/** The book opened here, or turned to it. */
	void shown() {
	}

	/** The book is put away. */
	void closed() {
	}

	/** The mouse did something on the page, outside of all spots. Returns whether the page cares. */
	boolean pressed(float x, float y) {
		return false;
	}

	/** The same with the right button. */
	boolean marked(float x, float y) {
		return false;
	}

	/** A letter was typed. Returns whether the page writes it down. */
	boolean typed(String letter) {
		return false;
	}

	/** A key was pressed. Returns whether the page takes it, so that the book does nothing with it. */
	boolean pressed(KeyEvent key) {
		return false;
	}

	void dragged(float dx, float dy) {
	}

	void released() {
	}

	boolean scrolled(float x, float y, double up) {
		return false;
	}

	/** What to tell about a place that is no spot. */
	List<Component> linesAt(float x, float y) {
		return List.of();
	}

	Player player() {
		return book.player();
	}

	// --- Writing ---

	void title(GuiGraphicsExtractor g, Component text) {
		// A long title is written smaller.
		Component heading = Seals.heading(font, text, W * 2);
		float size = Math.min(1f, (W - 8) / (float) font.width(heading));
		g.pose().pushMatrix();
		g.pose().translate(MIDDLE, 17 - 4 * size);
		g.pose().scale(size, size);
		Seals.centered(g, font, heading, 0, 0, Seals.RED);
		g.pose().popMatrix();
		Art.divider(g, X + 1, 25);
	}

	/** Writes a text over as many lines as it needs. Returns where the next line would be. */
	int write(GuiGraphicsExtractor g, Component text, int x, int y, int width, int color) {
		for (FormattedCharSequence line : font.split(text, width)) {
			g.text(font, line, x, y, color, false);
			y += 10;
		}
		return y;
	}

	int writeCentered(GuiGraphicsExtractor g, Component text, int y, int width, int color) {
		for (FormattedCharSequence line : font.split(text, width)) {
			g.text(font, line, MIDDLE - font.width(line) / 2, y, color, false);
			y += 10;
		}
		return y;
	}

	Component cut(Component text, int width) {
		return font.width(text) <= width ? text : Component.literal(Seals.cut(font, text.getString(), width));
	}

	<T extends Spot> T add(T spot) {
		spots.add(spot);
		return spot;
	}

	/** Something on the page that can be clicked. For the game it is a button around the place where the bent page shows it. */
	abstract class Spot extends DrawnButton {
		final int x;
		final int y;
		final int w;
		final int h;

		Spot(int x, int y, int w, int h, Component message) {
			this(book.around(left, x, y, w, h), x, y, w, h, message);
		}

		private Spot(int[] box, int x, int y, int w, int h, Component message) {
			super(box[0], box[1], box[2], box[3], message);
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
		}

		abstract void drawOnPage(GuiGraphicsExtractor g);

		List<Component> lines() {
			return List.of();
		}

		boolean lit() {
			return isHovered() || isFocused();
		}

		@Override
		protected boolean areCoordinatesInRectangle(double mouseX, double mouseY) {
			float[] at = book.onPage(left, mouseX, mouseY);
			return at != null && at[0] >= x && at[1] >= y && at[0] < x + w && at[1] < y + h;
		}

		/** The page draws it, bent. */
		@Override
		protected final void draw(GuiGraphicsExtractor g) {
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** A button with a word on it. */
	abstract class WordSpot extends Spot {
		final int color;

		WordSpot(int x, int y, int w, int h, Component message, int color) {
			super(x, y, w, h, message);
			this.color = color;
		}

		boolean isOn() {
			return false;
		}

		@Override
		void drawOnPage(GuiGraphicsExtractor g) {
			int ink = active ? color : Seals.FADED;
			g.fill(x, y, x + w, y + h, !active ? 0x18785020 : lit() ? 0xB0F6D676 : ink & 0xFFFFFF | (isOn() ? 0x60000000 : 0x20000000));
			g.outline(x, y, w, h, ink);
			Seals.centered(g, font, cut(getMessage().plainCopy(), w - 2), x + w / 2, y + (h - 8) / 2, ink);
		}
	}
}
