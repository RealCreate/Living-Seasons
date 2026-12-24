package net.livingseasons.client.book;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The art of the open book, which tools/ui/build_open_book.py draws at the same positions, and what it shares with the skills book. */
final class Art {
	private static final Identifier PAGES = LivingSeasons.id("textures/gui/book/pages.png");
	private static final Identifier COVER = LivingSeasons.id("textures/gui/book/cover.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");

	static final int BLUE = 0xFF2C4E8E;
	static final int GOLD = 0xFFCE982C;
	static final int GOLD_LIGHT = 0xFFF6D676;
	static final int TROUGH = 0xFFB89C6C;
	static final int TROUGH_EDGE = 0xFF80643C;
	/** Laid over an item to fade it into the page. */
	static final int VEIL = 0xA8D4BC90;
	static final int PAPER = 0xFFE6D1A7;
	static final int BOARD_W = 192, BOARD_H = 228;
	static final int TAB_W = 34, TAB_H = 26;
	static final int CURL = 24;

	private Art() {
	}

	private static void pages(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PAGES, x, y, u, v, w, h, 512, 512);
	}

	static void page(GuiGraphicsExtractor g, boolean left, boolean torn) {
		pages(g, 0, 0, left ? 0 : 184, torn ? 216 : 0, OpenBook.PAGE_W, OpenBook.PAGE_H);
	}

	static void board(GuiGraphicsExtractor g, boolean left, int x, int y) {
		ClientCompat.blit(g, COVER, x, y, left ? 0 : 194, 0, BOARD_W, BOARD_H, 512, 256);
	}

	static void tab(GuiGraphicsExtractor g, int x, int y, int color, boolean lit) {
		pages(g, x, y, 370 + (lit ? 36 : 0), color * 28, TAB_W, TAB_H);
	}

	static void curl(GuiGraphicsExtractor g, int x, int y, boolean left, boolean lit) {
		pages(g, x, y, 370 + (left ? 26 : 0) + (lit ? 52 : 0), 170, CURL, CURL);
	}

	/** A place for an item, 26x26. The item goes 5 further in. */
	static void slot(GuiGraphicsExtractor g, int x, int y) {
		pages(g, x, y, 370, 198, 26, 26);
	}

	/** 26x18. */
	static void arrow(GuiGraphicsExtractor g, int x, int y) {
		pages(g, x, y, 400, 200, 26, 18);
	}

	static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	/** A rule with a diamond, 160 wide. */
	static void divider(GuiGraphicsExtractor g, int x, int y) {
		part(g, x, y, 0, 160, 160, 7);
	}

	/** A small gold disc with a check mark, 9x9. */
	static void check(GuiGraphicsExtractor g, int x, int y) {
		part(g, x, y, 84, 54, 9, 9);
	}

	static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float full, int color) {
		g.fill(x, y, x + w, y + h, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, TROUGH);
		int fill = full <= 0 ? 0 : Math.max(1, Math.round((w - 2) * Math.min(1f, full)));
		if (fill > 0) {
			g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, color);
		}
	}

	static void item(GuiGraphicsExtractor g, ItemStack stack, float x, float y, float size) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	static MutableComponent gold(Component c) {
		return c.copy().withStyle(ChatFormatting.GOLD);
	}

	static MutableComponent plain(Component c) {
		return c.copy().withStyle(ChatFormatting.GRAY);
	}

	static MutableComponent red(Component c) {
		return c.copy().withStyle(ChatFormatting.RED);
	}
}
