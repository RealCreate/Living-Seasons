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
public final class Seals {
	private static final Identifier TEXTURE = LivingSeasons.id("textures/gui/skills/scroll.png");
	private static final Style HEADING = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("heading")));

	public static final int INK = 0xFF3B2716;
	public static final int FADED = 0xFF7A6040;
	public static final int RED = 0xFF9E2A1E;
	public static final int GREEN = 0xFF5C8434;
	public static final int GOLD_INK = 0xFF7A4E10;

	static final int SCROLL_W = 208;
	static final int SCROLL_H = 46;
	/** The smaller scroll, for recipes. */
	static final int NOTE_W = 176;
	static final int NOTE_H = 36;
	private static final int NOTE_V = 180;
	public static final int BOARD_W = 132;

	private static final int OPEN_MS = 450;

	enum State {
		EARNED, STARTED, NOT_YET
	}

	private Seals() {
	}

	public static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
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

	/**
	 * A pop-up scroll that has been open for this long, and rolls out from its middle. What is written on it is cut off
	 * until {@code disableScissor}.
	 */
	static void unroll(GuiGraphicsExtractor g, boolean note, long openFor) {
		float t = 1f - Math.clamp(openFor / (float) OPEN_MS, 0f, 1f);
		int w = note ? NOTE_W : SCROLL_W;
		int h = note ? NOTE_H : SCROLL_H;
		int v = note ? NOTE_V : 0;
		// In steps of two, the size of a pixel in this art.
		int half = Math.round((20 + (w / 2f - 20) * (1f - t * t * t)) / 2f) * 2;
		int left = w / 2 - half;
		int right = w / 2 + half;
		part(g, left + 4, 0, left + 4, v, half * 2 - 8, h);
		part(g, left, 0, 0, v, 6, h);
		part(g, right - 6, 0, w - 6, v, 6, h);
		g.enableScissor(left + 6, 0, right - 6, h);
	}

	/** A hanging parchment, as tall as asked. */
	public static void board(GuiGraphicsExtractor g, int x, int y, int height) {
		for (int at = 6; at < height - 6; at += 30) {
			part(g, x, y + at, 0, 54, BOARD_W, Math.min(30, height - 6 - at));
		}
		part(g, x, y, 0, 48, BOARD_W, 6);
		part(g, x, y + height - 6, 0, 84, BOARD_W, 6);
	}

	/** Place 1 to 3 as a medal, 13x14. */
	static void medal(GuiGraphicsExtractor g, int x, int y, int place) {
		part(g, x, y, 84 + (place - 1) * 14, 92, 13, 14);
	}

	/** Blackletter when it fits and the font has every letter, the normal font otherwise. */
	public static Component heading(Font font, Component text, int width) {
		Component fancy = Component.literal(text.getString()).withStyle(HEADING);
		return font.width(fancy) <= width && text.getString().chars().allMatch(c -> c < 127) ? fancy : font.width(text) <= width ? text : Component.literal(cut(font, text.getString(), width));
	}

	public static void centered(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		g.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	/** Cuts a text that is too long and ends it with dots. */
	public static String cut(Font font, String text, int width) {
		return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("...")) + "...";
	}
}
