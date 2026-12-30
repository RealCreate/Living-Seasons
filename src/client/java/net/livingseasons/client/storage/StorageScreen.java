package net.livingseasons.client.storage;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.deeds.Seals;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** The parchment on which everything about the storage is written: the same book as that of a cart or a backpack. */
abstract class StorageScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
	static final Identifier BOOK = LivingSeasons.id("textures/gui/carts/book.png");
	static final Identifier TOOLTIP = LivingSeasons.id("skills");
	static final int W = 196, H = 232, X = 17, PAGE_W = 162, SECOND = 190, TABS = 24;
	static final int BLUE = 0xFF2C4E8E, TROUGH = 0xFFB89C6C, TROUGH_EDGE = 0xFF80643C, SHEET = 0xFFCDB486, LIGHT = 0xFFE8D4A8;

	private final boolean two;

	StorageScreen(T menu, Inventory inventory, Component title, boolean two) {
		super(menu, inventory, title, two ? SECOND + W : W, H);
		this.two = two;
	}

	@Override
	protected void init() {
		super.init();
		if (two && leftPos < TABS) {
			// On a small screen the bookmarks come first.
			leftPos = TABS;
			updateSlotWidgets();
		}
	}

	@Override
	protected void updateSlotWidgets() {
		List<SlotWidget> widgets = new ArrayList<>();
		for (Slot slot : menu.slots) {
			if (slot.isActive()) {
				widgets.add(new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, SlotWidget.defaultTooltip(minecraft)));
			}
		}
		setSlotWidgets(widgets);
	}

	/** What is on the page behind the slots, from its top left corner. */
	abstract void page(GuiGraphicsExtractor g);

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		super.extractBackground(g);
		g.pose().pushMatrix();
		g.pose().translate(leftPos, topPos);
		if (two) {
			ClientCompat.blit(g, BOOK, SECOND, 0, 0, 0, W, H, 256, 256);
		}
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, W, H, 256, 256);
		page(g);
		for (Slot slot : menu.slots) {
			if (slot.isActive()) {
				frame(g, slot.x - 1, slot.y - 1, 18, 18, SHEET);
			}
		}
		g.pose().popMatrix();
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g) {
	}

	/** What appears under the mouse, besides what a button says. */
	void hints(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		for (var child : children()) {
			if (child instanceof StorageScreen<?>.PageButton b && b.isHovered() && !b.about.isEmpty()) {
				tooltip(g, b.about, g.mouseX(), g.mouseY());
				return;
			}
		}
		hints(g, g.mouseX(), g.mouseY());
	}

	static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
		g.fill(x, y, x + w, y + h, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w, y + h, LIGHT);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
	}

	void heading(GuiGraphicsExtractor g, Component text, int middle, int w) {
		Seals.centered(g, font, Seals.heading(font, text, w), middle, 12, Seals.RED);
	}

	/** Text over several lines. Returns where the next line would be. */
	int text(GuiGraphicsExtractor g, Component text, int x, int y, int w, int color, int most) {
		int n = 0;
		for (FormattedCharSequence line : font.split(text, w)) {
			if (n++ == most) {
				break;
			}
			g.text(font, line, x, y, color, false);
			y += 10;
		}
		return y;
	}

	void tooltip(GuiGraphicsExtractor g, List<Component> lines, int x, int y) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		lines.forEach(line -> wrapped.addAll(font.split(line, 180)));
		g.setTooltipForNextFrame(font, wrapped, x, y, TOOLTIP);
	}

	/** A bar that shows how full something is: green, orange when it gets tight, red when there is no room left. */
	static void bar(GuiGraphicsExtractor g, int x, int y, int w, double full) {
		g.fill(x, y, x + w, y + 6, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + 5, TROUGH);
		int to = full <= 0 ? 0 : (int) Math.clamp(Math.round((w - 2) * full), 1, w - 2);
		int color = full >= 1 ? 0xFFC23A2C : full >= 0.8 ? 0xFFD98A24 : 0xFF6C9A3C;
		g.fill(x + 1, y + 1, x + 1 + to, y + 5, color);
		g.fill(x + 1, y + 1, x + 1 + to, y + 2, 0x50FFFFFF);
	}

	/** 1234 becomes 1.2k. */
	static String brief(long n) {
		if (n < 1000) {
			return String.valueOf(n);
		}
		String[] units = {"k", "M", "G", "T"};
		double d = n;
		int u = -1;
		while (d >= 999.5 && u < units.length - 1) {
			d /= 1000;
			u++;
		}
		return (d < 10 ? String.format(Locale.ROOT, "%.1f", Math.floor(d * 10) / 10) : String.valueOf((long) d)) + units[u];
	}

	/** A small number in the corner of a thing, so that long ones fit. */
	void amount(GuiGraphicsExtractor g, String s, int x, int y, int color) {
		boolean small = font.width(s) > 16;
		g.pose().pushMatrix();
		g.pose().translate(x + 17, y + 17);
		float scale = small ? Math.max(0.5f, 16f / font.width(s)) : 1f;
		scale = small ? Math.min(scale, 0.67f) : scale;
		g.pose().scale(scale, scale);
		g.text(font, s, -font.width(s), -8, color, true);
		g.pose().popMatrix();
	}

	static Component gold(Component text) {
		return text.copy().withStyle(ChatFormatting.GOLD);
	}

	static Component plain(Component text) {
		return text.copy().withStyle(ChatFormatting.GRAY);
	}

	static Component t(String key, Object... with) {
		return Component.translatable("livingseasons.storage." + key, with);
	}

	// --- Buttons ---

	abstract class PageButton extends DrawnButton {
		final int x, y, w, h;
		List<Component> about = List.of();

		PageButton(int x, int y, int w, int h, Component message) {
			super(leftPos + x, topPos + y, w, h, message);
			this.x = leftPos + x;
			this.y = topPos + y;
			this.w = w;
			this.h = h;
		}

		boolean lit() {
			return active && (isHovered() || isFocused());
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** A button with a word on it. */
	class Wide extends PageButton {
		private final Runnable action;
		private final int color;

		Wide(int x, int y, int w, int h, Component message, int color, Runnable action, Component... about) {
			super(x, y, w, h, message);
			this.action = action;
			this.color = color;
			this.about = List.of(about);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			action.run();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + h, !active ? 0x24785020 : lit() ? 0xB0F6D676 : 0x30000000 | color & 0xFFFFFF);
			g.outline(x, y, w, h, active ? color : TROUGH_EDGE);
			Seals.centered(g, font, getMessage(), x + w / 2, y + (h - 8) / 2, active ? color : Seals.FADED);
		}
	}

	/** A switch: a small box that is ticked or not, and what it means. */
	final class Tick extends PageButton {
		private final BooleanSupplier on;
		private final Runnable action;

		Tick(int x, int y, int w, Component message, BooleanSupplier on, Runnable action, Component... about) {
			super(x, y, w, 12, message);
			this.on = on;
			this.action = action;
			this.about = List.of(about);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			action.run();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			frame(g, x, y + 1, 10, 10, lit() ? 0xFFF6D676 : SHEET);
			if (on.getAsBoolean()) {
				g.fill(x + 3, y + 4, x + 7, y + 8, Seals.GREEN);
			}
			g.text(font, getMessage(), x + 14, y + 2, Seals.INK, false);
		}
	}

	/** A bookmark at the side. */
	final class Tab extends PageButton {
		private final BooleanSupplier on;
		private final Runnable action;
		private final ItemStack icon;

		Tab(int y, ItemStack icon, Component message, BooleanSupplier on, Runnable action) {
			super(-23, y, 26, 25, message);
			this.on = on;
			this.icon = icon;
			this.action = action;
			about = List.of(gold(message));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!on.getAsBoolean()) {
				action.run();
			}
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			boolean now = on.getAsBoolean();
			int out = now || isHovered() ? 0 : 3;
			ClientCompat.blit(g, BOOK, x + out, y, 200, now ? 0 : 26, 26 - out, 25, 256, 256);
			g.item(icon, x + out + 5, y + 4);
		}
	}

	@Override
	protected boolean hasClickedOutside(double x, double y) {
		return super.hasClickedOutside(x, y) && !(two && x >= leftPos - 26 && x < leftPos && y >= topPos && y < topPos + H);
	}
}
