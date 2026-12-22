package net.livingseasons.client.deeds;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** The art in scroll.png, which tools/ui/build_ui.py draws at the same positions. */
final class Seals {
	private static final Identifier TEXTURE = LivingSeasons.id("textures/gui/skills/scroll.png");
	private static final Style HEADING = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("heading")));

	static final int INK = 0xFF3B2716;
	static final int FADED = 0xFF7A6040;
	static final int RED = 0xFF9E2A1E;
	static final int GREEN = 0xFF5C8434;
	static final int GOLD_INK = 0xFF7A4E10;

	static final int SCROLL_W = 208;
	static final int SCROLL_H = 46;
	static final int BOARD_W = 132;

	enum State {
		EARNED, STARTED, NOT_YET
	}

	private Seals() {
	}

	static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, TEXTURE, x, y, u, v, w, h, 256, 256);
	}

	/** A coin, a shield or a star, 26x26. */
	static void seal(GuiGraphicsExtractor g, int x, int y, AdvancementType type, State state) {
		int row = switch (type) {
			case TASK -> 0;
			case GOAL -> 1;
			case CHALLENGE -> 2;
		};
		part(g, x, y, state.ordinal() * 28, 92 + row * 28, 26, 26);
	}

	/** The pop-up scroll, rolled out this wide around its middle. */
	static void scroll(GuiGraphicsExtractor g, int width) {
		int half = Math.clamp(width / 2, 7, SCROLL_W / 2);
		int middle = SCROLL_W / 2;
		part(g, middle - half + 3, 0, middle - half + 3, 0, half * 2 - 6, SCROLL_H);
		part(g, middle - half, 0, 0, 0, 7, SCROLL_H);
		part(g, middle + half - 7, 0, SCROLL_W - 7, 0, 7, SCROLL_H);
	}

	/** A hanging parchment, as tall as asked. */
	static void board(GuiGraphicsExtractor g, int x, int y, int height) {
		for (int at = 6; at < height - 6; at += 30) {
			part(g, x, y + at, 0, 54, BOARD_W, Math.min(30, height - 6 - at));
		}
		part(g, x, y, 0, 48, BOARD_W, 6);
		part(g, x, y + height - 6, 0, 84, BOARD_W, 6);
	}

	/** Place 1 to 3 as a medal, 12x15. */
	static void medal(GuiGraphicsExtractor g, int x, int y, int place) {
		part(g, x, y, 84 + (place - 1) * 14, 92, 12, 15);
	}

	/** Blackletter when it fits and the font has every letter, the normal font otherwise. */
	static Component heading(Font font, Component text, int width) {
		Component fancy = Component.literal(text.getString()).withStyle(HEADING);
		return font.width(fancy) <= width && text.getString().chars().allMatch(c -> c < 127) ? fancy : font.width(text) <= width ? text : Component.literal(cut(font, text.getString(), width));
	}

	static void centered(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		g.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	/** Cuts a text that is too long and ends it with dots. */
	static String cut(Font font, String text, int width) {
		return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("...")) + "...";
	}
}
