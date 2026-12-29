package net.livingseasons.client.skills;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The book behind the K key, with a part about skills and one about paths. Both share its pages, colors and buttons. */
abstract class BookScreen extends DrawnScreen {
	static final Identifier BOOK = LivingSeasons.id("textures/gui/skills/book.png");
	static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	static final Identifier TOOLTIP = LivingSeasons.id("skills");
	static final Style HEADING = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("heading")));
	static final Style INITIAL = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("initial")));

	static final int INK = 0xFF3B2716;
	static final int FADED = 0xFF7A6040;
	static final int RED = 0xFF9E2A1E;
	static final int BLUE = 0xFF2C4E8E;
	static final int GREEN = 0xFF5C8434;
	static final int GREEN_LIGHT = 0xFF8EB254;
	static final int GOLD = 0xFFCE982C;
	static final int GOLD_LIGHT = 0xFFF6D676;
	static final int GOLD_INK = 0xFF7A4E10;
	static final int TROUGH = 0xFFB89C6C;
	static final int TROUGH_EDGE = 0xFF80643C;
	static final int TOOLTIP_BLUE = 0x8FB4F0;
	/** Laid over an item to fade it into the page. */
	static final int VEIL = 0xA8D4BC90;

	static final int BOOK_W = 400;
	static final int BOOK_H = 228;
	static final int LEFT = 20;
	static final int RIGHT = 217;
	static final int PAGE_W = 162;

	private final @Nullable Screen parent;
	final List<Hint> hints = new ArrayList<>();
	float scale = 1f;
	int originX;
	int originY;

	/** An area of the book, in book coordinates, that explains itself when you point at it. */
	record Hint(int x, int y, int w, int h, List<Component> lines) {
	}

	BookScreen(Component title, @Nullable Screen parent) {
		super(title);
		this.parent = parent;
	}

	/** First thing in init: finds the place of the book, and adds what every page has. */
	void open() {
		// Drawn at its own size, and shrunk only when the window is too small for the whole book.
		scale = Math.min(1f, Math.min((width - 4) / (float) BOOK_W, (height - 4) / (float) BOOK_H));
		originX = Math.round((width - BOOK_W * scale) / 2f);
		originY = Math.round((height - BOOK_H * scale) / 2f);
		if (Paths.on()) {
			addRenderableWidget(new PartTitle("Skills", LEFT + 54, this instanceof SkillsScreen, true));
			addRenderableWidget(new PartTitle("Paths", LEFT + 129, this instanceof PathsScreen, true));
		} else {
			addRenderableWidget(new PartTitle("Skills", LEFT + PAGE_W / 2, true, false));
		}
		addRenderableWidget(new CloseRibbon());
	}

	// --- Drawing ---

	static void pages(GuiGraphicsExtractor g) {
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, BOOK_W, BOOK_H, 512, 256);
	}

	void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		float x = (mouseX - originX) / scale;
		float y = (mouseY - originY) / scale;
		for (Hint h : hints) {
			if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
				tooltip(g, h.lines, mouseX, mouseY);
				return;
			}
		}
		for (var child : children()) {
			if (child instanceof ExplainedButton b && (b.isHovered() || b.isFocused()) && !b.lines().isEmpty()) {
				tooltip(g, b.lines(), b.isHovered() ? mouseX : b.getX(), b.isHovered() ? mouseY : b.getY());
				return;
			}
		}
	}

	void tooltip(GuiGraphicsExtractor g, List<Component> lines, int x, int y) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		for (Component line : lines) {
			wrapped.addAll(font.split(line, 180));
		}
		g.setTooltipForNextFrame(font, wrapped, x, y, TOOLTIP);
	}

	static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	void centered(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
		g.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	/** A sunken trough with a two-tone fill. Any progress at all shows at least a sliver. */
	static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float frac, int color, int light) {
		g.fill(x, y, x + w, y + h, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, TROUGH);
		int fill = frac <= 0f ? 0 : Math.max(1, Math.round((w - 2) * Math.min(1f, frac)));
		if (fill > 0) {
			g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, color);
			g.fill(x + 1, y + 1, x + 1 + fill, y + 2, light);
		}
	}

	static MutableComponent gold(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GOLD);
	}

	static MutableComponent text(String s) {
		return Component.literal(s).withStyle(ChatFormatting.WHITE);
	}

	static MutableComponent plain(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GRAY);
	}

	// --- Buttons ---

	/** A button placed in book coordinates, which draws itself in book coordinates too. */
	abstract class BookButton extends DrawnButton {
		final int bookX;
		final int bookY;
		final int bookW;

		BookButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			bookX = x;
			bookY = y;
			bookW = w;
		}

		abstract void drawInBook(GuiGraphicsExtractor g);

		/** Pointed at, or reached with the Tab key. */
		boolean lit() {
			return isHovered() || isFocused();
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

	/** A button with a tooltip, unless it has no lines. */
	abstract class ExplainedButton extends BookButton {
		ExplainedButton(int x, int y, int w, int h, Component message) {
			super(x, y, w, h, message);
		}

		abstract List<Component> lines();
	}

	/** A part of the book, as a tab at the top of the left page: the open one lies on the paper, the other is a leather button to turn to it. */
	private final class PartTitle extends ExplainedButton {
		private static final int W = 73, TOP = 15;
		private final String name;
		private final int center;
		private final boolean here;
		/** Whether there is another part at all. */
		private final boolean tab;

		PartTitle(String name, int center, boolean here, boolean tab) {
			super(center - W / 2, TOP, W, 18, Component.literal(name));
			this.name = name;
			this.center = center;
			this.here = here;
			this.tab = tab;
			this.active = !here;
		}

		@Override
		List<Component> lines() {
			return here ? List.of() : List.of(gold(name), text(name.equals("Paths") ? "Five ways to play that never end, with quests and gifts." : "What you get better at, with trials and perks."),
				Component.literal("Click to turn there").withColor(TOOLTIP_BLUE));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!here && minecraft != null) {
				ClientCompat.setScreen(minecraft, BookScreen.this instanceof SkillsScreen ? new PathsScreen(parent) : new SkillsScreen(parent));
			}
		}

		/** Something in the other part waits for the player. */
		private boolean waiting() {
			if (here || minecraft == null || minecraft.player == null) {
				return false;
			}
			if (BookScreen.this instanceof SkillsScreen) {
				return PathsScreen.anyWaiting(minecraft.player);
			}
			SkillData data = Skills.data(minecraft.player);
			return Arrays.stream(Skill.values()).anyMatch(s -> SkillsScreen.waiting(data, s));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			// Not getMessage(), which is gray while a button is off.
			Component heading = Component.literal(name).withStyle(HEADING);
			if (!tab) {
				centered(g, heading, center, 23, RED);
				return;
			}
			int x = bookX, y = bookY;
			// The corners at the top are cut.
			g.fill(x + 1, y, x + W - 1, y + 18, here ? GOLD : lit() ? GOLD_LIGHT : 0xFF341A10);
			g.fill(x, y + 1, x + W, y + 18, here ? GOLD : lit() ? GOLD_LIGHT : 0xFF341A10);
			g.fill(x + 1, y + 1, x + W - 1, y + (here ? 18 : 17), here ? 0xFFF2E2BE : lit() ? 0xFF8A5030 : 0xFF6E3C24);
			g.fill(x + 1, y + 1, x + W - 1, y + 2, here ? 0xFFFFF6DC : 0xFF9C6440);
			int left = center - (font.width(heading) + 13) / 2;
			g.pose().pushMatrix();
			g.pose().translate(left, y + 4);
			g.pose().scale(0.7f, 0.7f);
			g.item(new ItemStack(name.equals("Paths") ? Items.COMPASS : Items.GOLDEN_PICKAXE), 0, 0);
			g.pose().popMatrix();
			g.text(font, heading, left + 14, y + 6, here ? RED : 0xFFFFF0C8, false);
			if (waiting()) {
				part(g, x + W - 8, y - 4, 62, 54, 11, 11);
			}
		}
	}

	private final class CloseRibbon extends BookButton {
		CloseRibbon() {
			super(RIGHT + 150, 5, 15, 24, Component.literal("Close"));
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

	// --- Screen ---

	@Override
	public void onClose() {
		if (minecraft != null) {
			ClientCompat.setScreen(minecraft, parent);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
