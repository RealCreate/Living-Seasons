package net.livingseasons.client.people;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.client.deeds.Seals;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The open book of the skills and the villages, for other pages. Everything on it is placed in book coordinates. */
abstract class BookScreen extends DrawnScreen {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/skills/book.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	static final int BLUE = 0xFF2C4E8E, TROUGH = 0xFFB89C6C, TROUGH_EDGE = 0xFF80643C;
	static final int BOOK_W = 400, BOOK_H = 228, LEFT = 20, RIGHT = 217, PAGE_W = 162;
	/** From miserable to very happy. */
	private static final int[] MOODS = {0xFF963C30, 0xFFC87A42, 0xFFCE982C, 0xFF7E9E40, 0xFF5C8434};

	private record Hint(int x, int y, int w, int h, List<Component> lines) {
	}

	private final List<Hint> hints = new ArrayList<>();
	float scale = 1f;
	int originX, originY;

	BookScreen(Component title) {
		super(title);
	}

	@Override
	protected void init() {
		scale = Math.min(1f, Math.min((width - 4) / (float) BOOK_W, (height - 4) / (float) BOOK_H));
		originX = Math.round((width - BOOK_W * scale) / 2f);
		originY = Math.round((height - BOOK_H * scale) / 2f);
		hints.clear();
		build();
		addRenderableWidget(new CloseRibbon());
	}

	abstract void build();

	abstract void drawPages(GuiGraphicsExtractor g);

	void hint(int x, int y, int w, int h, Component... lines) {
		hints.add(new Hint(x, y, w, h, List.of(lines)));
	}

	private void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		push(g);
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, BOOK_W, BOOK_H, 512, 256);
		drawPages(g);
		g.pose().popMatrix();
	}

	static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	void title(GuiGraphicsExtractor g, Component text, int page) {
		Seals.centered(g, font, Seals.heading(font, text, PAGE_W), page + PAGE_W / 2, 20, Seals.RED);
		part(g, page + 1, 31, 0, 160, 160, 7);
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

	static void mood(GuiGraphicsExtractor g, int x, int y, int feeling) {
		ClientCompat.blit(g, PeopleClient.PARTS, x, y, feeling * 10, 34, 9, 9, 64, 64);
	}

	static void bar(GuiGraphicsExtractor g, int x, int y, int w, int mood) {
		g.fill(x, y, x + w, y + 6, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + 5, TROUGH);
		g.fill(x + 1, y + 1, x + 1 + (w - 2) * mood / 100, y + 5, MOODS[net.livingseasons.people.Person.feeling(mood)]);
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		float x = (mouseX - originX) / scale, y = (mouseY - originY) / scale;
		for (Hint h : hints) {
			if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
				tooltip(g, h.lines, mouseX, mouseY);
				return;
			}
		}
		for (var child : children()) {
			if (child instanceof BookButton b && (b.isHovered() || b.isFocused()) && !b.lines().isEmpty()) {
				tooltip(g, b.lines(), b.isHovered() ? mouseX : b.getX(), b.isHovered() ? mouseY : b.getY());
				return;
			}
		}
	}

	private void tooltip(GuiGraphicsExtractor g, List<Component> lines, int x, int y) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		lines.forEach(line -> wrapped.addAll(font.split(line, 180)));
		g.setTooltipForNextFrame(font, wrapped, x, y, TOOLTIP);
	}

	static Component gold(Component text) {
		return text.copy().withStyle(ChatFormatting.GOLD);
	}

	static Component plain(Component text) {
		return text.copy().withStyle(ChatFormatting.GRAY);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** A button placed and drawn in book coordinates. */
	abstract class BookButton extends DrawnButton {
		final int bookX, bookY, bookW, bookH;

		BookButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			bookX = x;
			bookY = y;
			bookW = w;
			bookH = h;
		}

		abstract void drawInBook(GuiGraphicsExtractor g);

		List<Component> lines() {
			return List.of();
		}

		boolean lit() {
			return active && (isHovered() || isFocused());
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			push(g);
			drawInBook(g);
			g.pose().popMatrix();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** A plain button with a word on it. */
	class WordButton extends BookButton {
		private final int color;
		private final Runnable press;
		private final List<Component> about;

		WordButton(int x, int y, int w, Component word, int color, Runnable press, Component... about) {
			this(x, y, w, 18, word, color, press, about);
		}

		WordButton(int x, int y, int w, int h, Component word, int color, Runnable press, Component... about) {
			super(x, y, w, h, word);
			this.color = color;
			this.press = press;
			this.about = List.of(about);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.run();
		}

		@Override
		List<Component> lines() {
			return about;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int ink = active ? color : Seals.FADED;
			g.fill(bookX, bookY, bookX + bookW, bookY + bookH, lit() ? 0xB0F6D676 : color & 0xFFFFFF | 0x28000000);
			g.outline(bookX, bookY, bookW, bookH, ink);
			Seals.centered(g, font, Component.literal(Seals.cut(font, getMessage().getString(), bookW - 6)), bookX + bookW / 2, bookY + (bookH - 7) / 2, ink);
		}
	}

	/** A thing in a small frame, with how many there are. */
	class ItemButton extends BookButton {
		final ItemStack stack;
		private final String count;
		private final ItemPress press;
		private final List<Component> about;

		ItemButton(int x, int y, ItemStack stack, String count, ItemPress press, Component... about) {
			super(x, y, 18, 18, stack.isEmpty() ? Component.empty() : stack.getHoverName());
			this.stack = stack;
			this.count = count;
			this.press = press;
			this.about = List.of(about);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.with(false, input.hasShiftDown());
		}

		@Override
		List<Component> lines() {
			List<Component> all = new ArrayList<>();
			if (stack.isEmpty()) {
				return all;
			}
			all.add(gold(stack.getHoverName()));
			all.addAll(about);
			return all;
		}

		int edge() {
			return TROUGH_EDGE;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + 18, bookY + 18, lit() ? 0xB0F6D676 : 0x50B89C6C);
			g.outline(bookX, bookY, 18, 18, edge());
			if (!stack.isEmpty()) {
				g.item(stack, bookX + 1, bookY + 1);
				if (count == null || count.length() < 3) {
					g.itemDecorations(font, stack, bookX + 1, bookY + 1, count);
				} else {
					// Large numbers are written smaller, so that they don't run into the next thing.
					g.itemDecorations(font, stack, bookX + 1, bookY + 1, "");
					g.pose().pushMatrix();
					g.pose().translate(bookX + 17, bookY + 17.5f);
					g.pose().scale(0.7f, 0.7f);
					g.text(font, count, -font.width(count), -8, 0xFFFFFFFF, true);
					g.pose().popMatrix();
				}
			}
		}
	}

	interface ItemPress {
		/** @param right the right mouse button */
		void with(boolean right, boolean shift);
	}

	/** A number that fits on an item. */
	static String brief(int count) {
		return count < 1000 ? count == 1 ? "" : String.valueOf(count) : count < 10000 ? count / 1000 + "." + count / 100 % 10 + "k" : count / 1000 + "k";
	}

	/** What the player carries, as in every chest: three rows, and the hotbar below. */
	void pack(int x, int y, java.util.function.IntConsumer press, java.util.function.Predicate<ItemStack> good, Component... about) {
		for (int i = 0; i < 36; i++) {
			int place = i < 27 ? i + 9 : i - 27;
			ItemStack stack = minecraft.player.getInventory().getItem(place);
			ItemButton button = new ItemButton(x + i % 9 * 18, y + i / 9 * 18 + (i < 27 ? 0 : 4), stack, null, (right, shift) -> press.accept(place), about);
			button.active = !stack.isEmpty() && good.test(stack);
			addRenderableWidget(button);
		}
	}

	/** Changes whenever the player's things do, so that a page can be drawn again. */
	int packed() {
		int hash = 1;
		for (int i = 0; i < 36; i++) {
			ItemStack stack = minecraft.player.getInventory().getItem(i);
			hash = hash * 31 + (stack.isEmpty() ? 0 : ItemStack.hashItemAndComponents(stack) * 67 + stack.getCount());
		}
		return hash;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean twice) {
		if (!event.isLeftMouse()) {
			for (var child : children()) {
				if (child instanceof ItemButton b && b.active && b.isMouseOver(event.x(), event.y())) {
					minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK));
					b.press.with(true, event.hasShiftDown());
					return true;
				}
			}
		}
		return super.mouseClicked(event, twice);
	}

	private final class CloseRibbon extends BookButton {
		CloseRibbon() {
			super(RIGHT + 150, 5, 15, 24, Component.translatable("gui.close"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			onClose();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, lit() ? 17 : 0, 134, 15, 24);
		}
	}
}
