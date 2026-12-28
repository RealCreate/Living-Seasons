package net.livingseasons.client.workshop;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What the screens of the dragon forge and the rune table share: a rack with your gear on the left, the place where the work
 * is done in the middle, and a sheet of parchment on the right that says what the chosen work does and takes. The pictures come
 * from tools/ui/build_workshops.py. The colors are those of the skills book: gold is done, blue is your choice, green is
 * there, red is missing and faded is still locked.
 */
public abstract class WorkshopScreen extends DrawnScreen {
	private static final Identifier BOOK_PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/workshop/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	protected static final Style HEADING = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("heading")));

	protected static final int INK = 0xFF3B2716;
	protected static final int FADED = 0xFF7A6040;
	protected static final int RED = 0xFF9E2A1E;
	protected static final int BLUE = 0xFF2C4E8E;
	protected static final int GREEN = 0xFF4C7428;
	protected static final int GOLD = 0xFFCE982C;
	protected static final int GOLD_LIGHT = 0xFFF6D676;
	protected static final int GOLD_INK = 0xFF7A4E10;
	protected static final int GOLD_EDGE = 0xFF805416;
	protected static final int TROUGH = 0xFFB89C6C;
	protected static final int TROUGH_EDGE = 0xFF80643C;
	/** Text on iron and slate. */
	protected static final int PALE = 0xFFE6DCC8;
	protected static final int DIM = 0xFF8C8698;

	protected static final int WIDTH = 400;
	protected static final int HEIGHT = 228;
	/** The middle of the place where the work is done. */
	protected static final int MIDDLE = 175;
	/** The text on the parchment. */
	protected static final int SHEET = 262;
	protected static final int SHEET_W = 118;
	protected static final int PRICE_Y = 144;
	protected static final int BUTTON_Y = 188;
	private static final int RACK_X = 15;
	private static final int RACK_Y = 38;
	private static final int RACK_COLUMNS = 3;

	private final Identifier background;
	private final boolean slate;
	private final List<Hint> hints = new ArrayList<>();
	/** The chosen place in the inventory, or -1. */
	protected int slot = -1;
	/** The first piece of gear shown, when there is more than there is room for. */
	private int racked;
	private int gearCount;
	private int seen;
	private float scale = 1f;
	private int originX;
	private int originY;
	private int helpX;
	private int helpY;

	private record Hint(int x, int y, int w, int h, List<Component> lines) {
	}

	/** One thing that the work takes. */
	protected record Price(ItemStack icon, int count, int color, List<Component> lines) {
		public Price {
		}
	}

	protected WorkshopScreen(Component title, String background, boolean slate) {
		super(title);
		this.background = LivingSeasons.id("textures/gui/workshop/" + background + ".png");
		this.slate = slate;
	}

	// --- What each workshop does ---

	/** Where the block stands. The screen closes when the player walks away from it. */
	protected abstract BlockPos block();

	/** The places in the inventory with gear that can be worked on, in the order they hang on the rack. */
	protected abstract List<Integer> gearSlots();

	/** What the rack says about a piece of gear below its name. */
	protected abstract List<Component> about(ItemStack gear);

	/** Another piece of gear was chosen. */
	protected abstract void chosen();

	protected abstract void build();

	protected abstract void paint(GuiGraphicsExtractor g);

	/** How many pieces of gear fit on the rack below each other. */
	protected int rackRows() {
		return 6;
	}

	/** Whether scrolling here did something. x and y are places on the drawn screen. */
	protected boolean scroll(float x, float y, int way) {
		return false;
	}

	// --- State ---

	protected Inventory inventory() {
		return minecraft.player.getInventory();
	}

	protected SkillData data() {
		return Skills.data(minecraft.player);
	}

	protected boolean creative() {
		return minecraft.player.isCreative();
	}

	protected ItemStack gear() {
		return slot < 0 ? ItemStack.EMPTY : inventory().getItem(slot);
	}

	/** A number that changes whenever something here has to be drawn anew. */
	private int state() {
		int hash = data().hashCode() * 31 + minecraft.player.experienceLevel;
		for (int i = 0; i < inventory().getContainerSize(); i++) {
			ItemStack s = inventory().getItem(i);
			hash = hash * 31 + (s.isEmpty() ? 0 : ItemStack.hashItemAndComponents(s) * 31 + s.getCount());
		}
		return hash;
	}

	// --- Building ---

	@Override
	protected final void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		seen = state();
		scale = Math.min(1f, Math.min((width - 4) / (float) WIDTH, (height - 4) / (float) HEIGHT));
		originX = Math.round((width - WIDTH * scale) / 2f);
		originY = Math.round((height - HEIGHT * scale) / 2f);
		hints.clear();
		List<Integer> slots = gearSlots();
		if (!slots.contains(slot)) {
			// What is in the hand first: that is what the player came with.
			int hand = inventory().getSelectedSlot();
			slot = slots.contains(hand) ? hand : slots.isEmpty() ? -1 : slots.getFirst();
			chosen();
		}
		gearCount = slots.size();
		int shown = rackRows() * RACK_COLUMNS;
		racked = Math.clamp(racked, 0, Math.max(0, (gearCount - shown + RACK_COLUMNS - 1) / RACK_COLUMNS * RACK_COLUMNS));
		for (int i = 0; i < Math.min(shown, gearCount - racked); i++) {
			addRenderableWidget(new GearButton(slots.get(racked + i), RACK_X + i % RACK_COLUMNS * 27, RACK_Y + i / RACK_COLUMNS * 27));
		}
		build();
		addRenderableWidget(new CloseRibbon());
	}

	protected void hint(int x, int y, int w, int h, Component... lines) {
		hints.add(new Hint(x, y, w, h, List.of(lines)));
	}

	/** Shows what the work takes: next to each other, or two by two if there are many. The hints belong to it. */
	protected void priceHints(List<Price> prices) {
		for (int i = 0; i < prices.size(); i++) {
			hints.add(new Hint(priceX(prices, i), priceY(prices, i), 38, rowStep(prices) - 1, prices.get(i).lines));
		}
	}

	private static int columns(List<Price> prices) {
		return prices.size() == 4 ? 2 : 3;
	}

	private static int rows(List<Price> prices) {
		return (prices.size() + columns(prices) - 1) / columns(prices);
	}

	/** From one row to the next. Many rows move closer together. */
	private static int rowStep(List<Price> prices) {
		return rows(prices) > 3 ? 18 : 21;
	}

	private static int priceX(List<Price> prices, int i) {
		int row = i / columns(prices) * columns(prices);
		int inRow = Math.min(columns(prices), prices.size() - row);
		return SHEET + (SHEET_W - inRow * 40 + 2) / 2 + (i - row) * 40;
	}

	private static int priceY(List<Price> prices, int i) {
		int row = i / columns(prices);
		// One or two rows start at the usual place, and more of them reach further up.
		return switch (rows(prices)) {
			case 1 -> PRICE_Y + 17;
			case 2 -> PRICE_Y + row * 21;
			default -> BUTTON_Y - 2 - (rows(prices) - row) * rowStep(prices);
		};
	}

	// --- Drawing ---

	protected void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	@Override
	protected final void drawBehind(GuiGraphicsExtractor g) {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		push(g);
		ClientCompat.blit(g, background, 0, 0, 0, 0, WIDTH, HEIGHT, 512, 256);
		centered(g, Component.literal("Gear").withStyle(HEADING), 48, 20, 0xFFE8C468);
		int shown = rackRows() * RACK_COLUMNS;
		if (gearCount > shown) {
			// A bar beside the rack shows that there is more.
			int all = (gearCount + RACK_COLUMNS - 1) / RACK_COLUMNS;
			int h = rackRows() * 27 - 1;
			g.fill(97, RACK_Y, 98, RACK_Y + h, 0x60FFFFFF);
			int top = RACK_Y + h * (racked / RACK_COLUMNS) / all;
			g.fill(96, top, 98, top + h * rackRows() / all, 0xFFE8C468);
		}
		if (gearCount == 0) {
			wrapped(g, Component.literal("Nothing here to work on"), 55, 60, 76, DIM);
		}
		paint(g);
		if (helpX > 0) {
			bookPart(g, helpX, helpY, 36, 134, 13, 13);
			g.text(font, "?", helpX + 4, helpY + 3, INK, false);
		}
		g.pose().popMatrix();
	}

	/** The gear in the middle, three times as large as in the inventory. */
	protected void large(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		g.pose().pushMatrix();
		g.pose().translate(x - 24, y - 24);
		g.pose().scale(3, 3);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	protected void prices(GuiGraphicsExtractor g, List<Price> prices) {
		for (int i = 0; i < prices.size(); i++) {
			int x = priceX(prices, i);
			int y = priceY(prices, i);
			Price p = prices.get(i);
			int h = rowStep(prices) - 1;
			g.fill(x, y, x + 38, y + h, 0x24785020);
			g.item(p.icon, x + 1, y + h / 2 - 8);
			g.text(font, String.valueOf(p.count), x + 20, y + h / 2 - 4, p.color, false);
		}
	}

	/** The name at the top of the parchment, in old letters if there is room for them, and a line below it. */
	protected void title(GuiGraphicsExtractor g, String name) {
		Component fancy = Component.literal(name).withStyle(HEADING);
		boolean fits = font.width(fancy) <= SHEET_W && name.chars().allMatch(c -> c < 127);
		centered(g, fits ? fancy : Component.literal(font.plainSubstrByWidth(name, SHEET_W - 8)), SHEET + SHEET_W / 2, 26, RED);
		g.fill(SHEET + 8, 39, SHEET + SHEET_W - 8, 40, 0x80BA6042);
		g.fill(SHEET + SHEET_W / 2 - 2, 38, SHEET + SHEET_W / 2 + 2, 41, GOLD_EDGE);
		g.fill(SHEET + SHEET_W / 2 - 1, 39, SHEET + SHEET_W / 2 + 1, 40, GOLD_LIGHT);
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
			if (child instanceof WorkButton b && (b.isHovered() || b.isFocused())) {
				List<Component> lines = b.lines();
				if (!lines.isEmpty()) {
					tooltip(g, lines, b.isHovered() ? mouseX : b.getX(), b.isHovered() ? mouseY : b.getY());
				}
				return;
			}
		}
	}

	private void tooltip(GuiGraphicsExtractor g, List<Component> lines, int x, int y) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		for (Component line : lines) {
			wrapped.addAll(font.split(line, 180));
		}
		g.setTooltipForNextFrame(font, wrapped, x, y, TOOLTIP);
	}

	/** Centered lines. Returns where the next one would go. */
	protected int wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int color) {
		for (FormattedCharSequence line : font.split(text, w)) {
			g.text(font, line, x - font.width(line) / 2, y, color, false);
			y += 10;
		}
		return y;
	}

	/** Lines on the parchment. Returns where the next one would go. */
	protected int lines(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
		for (FormattedCharSequence line : font.split(text, SHEET + SHEET_W - x)) {
			g.text(font, line, x, y, color, false);
			y += 10;
		}
		return y;
	}

	protected static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	protected static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h, int color) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256, color);
	}

	/** A part of the skills book, such as its padlock. */
	protected static void bookPart(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, BOOK_PARTS, x, y, u, v, w, h, 256, 256);
	}

	protected void centered(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
		g.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	/** One mark for a step: gold when it is done, blue when it is next. */
	protected void step(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean done, boolean next) {
		g.fill(x, y, x + w, y + h, done ? GOLD_EDGE : next ? BLUE : TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, done ? GOLD : next ? 0xFFC8D4E4 : TROUGH);
		if (done) {
			g.fill(x + 1, y + 1, x + w - 1, y + 2, GOLD_LIGHT);
		}
	}

	protected static MutableComponent gold(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GOLD);
	}

	protected static MutableComponent text(String s) {
		return Component.literal(s).withStyle(ChatFormatting.WHITE);
	}

	protected static MutableComponent plain(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GRAY);
	}

	// --- Buttons ---

	/** A button placed and drawn in the coordinates of the drawn screen. */
	protected abstract class WorkButton extends DrawnButton {
		protected final int left;
		protected final int top;
		protected final int wide;

		protected WorkButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			left = x;
			top = y;
			wide = w;
		}

		protected abstract void paint(GuiGraphicsExtractor g);

		protected List<Component> lines() {
			return List.of();
		}

		protected boolean lit() {
			return isHovered() || isFocused();
		}

		/** A flat button on the parchment with its name in the middle. */
		protected void flat(GuiGraphicsExtractor g) {
			g.fill(left, top, left + wide, top + 18, !active ? 0x24785020 : lit() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(left, top, wide, 18, active ? BLUE : TROUGH_EDGE);
			centered(g, getMessage(), left + wide / 2, top + 5, active ? BLUE : FADED);
		}

		/** The same for what can't be undone. */
		protected void danger(GuiGraphicsExtractor g, boolean sure) {
			g.fill(left, top, left + wide, top + 18, sure ? 0x60CC523A : lit() ? 0x40CC523A : 0x18785020);
			g.outline(left, top, wide, 18, sure || lit() ? RED : TROUGH_EDGE);
			centered(g, getMessage(), left + wide / 2, top + 5, sure || lit() ? RED : FADED);
		}

		/** A plate of iron or slate with its name in the middle, 18 high. */
		protected void plate(GuiGraphicsExtractor g, boolean chosen) {
			int u = !active ? 138 : chosen ? 92 : lit() ? 46 : 0;
			int v = slate ? 116 : 96;
			part(g, left, top, u, v, wide / 2, 18);
			part(g, left + wide / 2, top, u + 44 - (wide - wide / 2), v, wide - wide / 2, 18);
			centered(g, getMessage(), left + wide / 2, top + 5, !active ? DIM : chosen ? GOLD_LIGHT : PALE);
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			push(g);
			paint(g);
			g.pose().popMatrix();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	private final class GearButton extends WorkButton {
		private final int at;

		GearButton(int at, int x, int y) {
			super(x, y, 26, 26, inventory().getItem(at).getHoverName());
			this.at = at;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			slot = at;
			chosen();
			rebuildWidgets();
		}

		@Override
		protected List<Component> lines() {
			ItemStack s = inventory().getItem(at);
			List<Component> lines = new ArrayList<>();
			lines.add(gold(s.getHoverName().getString()));
			lines.addAll(about(s));
			if (at >= Inventory.INVENTORY_SIZE) {
				lines.add(plain("You are wearing it"));
			}
			return lines;
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			part(g, left, top, (slate ? 56 : 0) + (slot == at ? 28 : 0), 0, 26, 26);
			if (lit() && slot != at) {
				g.fill(left + 4, top + 4, left + 22, top + 22, 0x40F6D676);
			}
			ItemStack s = inventory().getItem(at);
			g.item(s, left + 5, top + 5);
			g.itemDecorations(font, s, left + 5, top + 5);
		}
	}

	private final class CloseRibbon extends WorkButton {
		CloseRibbon() {
			super(374, 3, 15, 24, Component.literal("Close"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			onClose();
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			bookPart(g, left, top, lit() ? 17 : 0, 134, 15, 24);
		}
	}

	/** The round button with a question mark, which explains the workshop. */
	protected void help(int x, int y, Component... lines) {
		helpX = x;
		helpY = y;
		hint(x, y, 13, 13, lines);
	}

	// --- Screen ---

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		float at = (float) ((x - originX) / scale);
		int way = dy < 0 ? 1 : -1;
		if (at < 102) {
			racked += way * RACK_COLUMNS;
			rebuildWidgets();
			return true;
		}
		if (scroll(at, (float) ((y - originY) / scale), way)) {
			rebuildWidgets();
			return true;
		}
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		BlockPos block = block();
		if (minecraft.player.distanceToSqr(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5) > 64) {
			onClose();
		} else if (state() != seen) {
			rebuildWidgets();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
