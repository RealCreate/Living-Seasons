package net.livingseasons.client.deeds;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.compat.Compat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.DeedBook;
import net.livingseasons.deeds.Heralds;
import net.livingseasons.deeds.Standings;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The Chronicle, which opens instead of the game's advancements screen (L). The left page lists the chapters with their progress, the right page shows the seals of one chapter:
 * a coin for a deed, a shield for a feat, a star for a legend, in metal once you earned it. Details are in tooltips.
 * After our own chapters come those of the game and of data packs. The last page is the leaderboard.
 */
public class DeedsScreen extends DrawnScreen {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/skills/book.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");

	private static final int BOOK_W = 400;
	private static final int BOOK_H = 228;
	private static final int LEFT = 20;
	private static final int RIGHT = 217;
	private static final int PAGE_W = 162;
	private static final int ROWS = 7;
	private static final int ROWS_Y = 39;
	private static final int ROW_STEP = 22;
	private static final int COLUMNS = 6;
	private static final int CELL = 27;
	private static final int GRID_Y = 63;
	private static final int PER_PAGE = COLUMNS * 5;
	private static final int FOOT_Y = 197;
	/** Laid over an item to fade it into its seal. */
	private static final int VEIL = 0x90D4BC90;

	private record Seal(AdvancementType type, ItemStack icon, Component title, Component description, List<DeedBook.Reward> reward,
		@Nullable AdvancementProgress progress) {
		boolean done() {
			return progress != null && progress.isDone();
		}

		boolean started() {
			return progress != null && progress.hasProgress();
		}
	}

	private record Chapter(Component title, Component description, ItemStack icon, List<Seal> seals) {
		int done() {
			return (int) seals.stream().filter(Seal::done).count();
		}
	}

	private static int selected;
	private static int leftPage;
	private static int rightPage;
	private static boolean hall;

	private List<Chapter> chapters = List.of();
	private float scale = 1f;
	private int originX;
	private int originY;

	/** Where to go back to, such as the pause menu. */
	private final @Nullable Screen parent;

	public DeedsScreen(@Nullable Screen parent) {
		super(Component.literal("Chronicle"));
		this.parent = parent;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft != null && minecraft.options.keyAdvancements.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		if (minecraft != null) {
			ClientCompat.setScreen(minecraft, parent);
		}
	}

	// --- Reading ---

	private List<Chapter> read() {
		List<Chapter> out = new ArrayList<>();
		if (minecraft == null || minecraft.player == null) {
			return out;
		}
		AdvancementsView view = (AdvancementsView) minecraft.player.connection.getAdvancements();
		Map<Identifier, AdvancementProgress> progress = new HashMap<>();
		view.livingseasons$progress().forEach((holder, p) -> progress.put(holder.id(), p));
		// The server only tells about the next few advancements, so our own come from the book in the mod.
		for (DeedBook.Chapter c : DeedBook.CHAPTERS) {
			List<Seal> seals = new ArrayList<>();
			for (DeedBook.Deed d : c.deeds()) {
				seals.add(new Seal(AdvancementType.valueOf(d.frame().toUpperCase(Locale.ROOT)), new ItemStack(DeedBook.item(d.icon())), Component.literal(d.title()),
					Component.literal(d.description()), d.reward(), progress.get(DeedBook.id(c, d))));
			}
			out.add(new Chapter(Component.literal(c.title()), Component.literal(c.description()), new ItemStack(DeedBook.item(c.icon())), seals));
		}
		for (AdvancementNode root : view.livingseasons$tree().roots()) {
			AdvancementHolder holder = root.holder();
			Optional<DisplayInfo> display = holder.value().display();
			if (display.isEmpty() || holder.id().getNamespace().equals(LivingSeasons.MOD_ID)) {
				continue;
			}
			List<Seal> seals = new ArrayList<>();
			collect(root, progress, seals);
			out.add(new Chapter(Compat.title(display.get()), Compat.description(display.get()), Compat.icon(display.get()), seals));
		}
		return out;
	}

	private static void collect(AdvancementNode node, Map<Identifier, AdvancementProgress> progress, List<Seal> seals) {
		for (AdvancementNode child : node.children()) {
			child.holder().value().display().ifPresent(d -> seals.add(new Seal(Compat.frame(d), Compat.icon(d), Compat.title(d), Compat.description(d), List.of(),
				progress.get(child.holder().id()))));
			collect(child, progress, seals);
		}
	}

	private @Nullable Chapter chapter() {
		return hall || chapters.isEmpty() ? null : chapters.get(selected);
	}

	private static int pages(int things, int perPage) {
		return Math.max(1, (things + perPage - 1) / perPage);
	}

	// --- Building ---

	@Override
	protected void init() {
		chapters = read();
		selected = Math.clamp(selected, 0, Math.max(0, chapters.size() - 1));
		scale = Math.min(1f, Math.min((width - 4) / (float) BOOK_W, (height - 4) / (float) BOOK_H));
		originX = Math.round((width - BOOK_W * scale) / 2f);
		originY = Math.round((height - BOOK_H * scale) / 2f);

		int leftPages = pages(chapters.size(), ROWS);
		leftPage = Math.clamp(leftPage, 0, leftPages - 1);
		for (int i = 0; i < ROWS && leftPage * ROWS + i < chapters.size(); i++) {
			addRenderableWidget(new Row(leftPage * ROWS + i, ROWS_Y + i * ROW_STEP));
		}
		if (leftPages > 1) {
			addRenderableWidget(new Arrow(LEFT + 4, FOOT_Y, true, () -> leftPage = (leftPage + leftPages - 1) % leftPages));
			addRenderableWidget(new Arrow(LEFT + PAGE_W - 18, FOOT_Y, false, () -> leftPage = (leftPage + 1) % leftPages));
		}
		addRenderableWidget(new HallButton());
		Chapter chapter = chapter();
		if (chapter == null) {
			addRenderableWidget(new Pin());
		} else {
			int rightPages = pages(chapter.seals.size(), PER_PAGE);
			rightPage = Math.clamp(rightPage, 0, rightPages - 1);
			if (rightPages > 1) {
				addRenderableWidget(new Arrow(RIGHT + 50, 200, true, () -> rightPage = (rightPage + rightPages - 1) % rightPages));
				addRenderableWidget(new Arrow(RIGHT + PAGE_W - 64, 200, false, () -> rightPage = (rightPage + 1) % rightPages));
			}
		}
	}

	// --- Drawing ---

	private void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		push(g);
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, BOOK_W, BOOK_H, 512, 256);
		Seals.centered(g, font, Seals.heading(font, Component.literal("Chronicle"), PAGE_W), LEFT + PAGE_W / 2, 21, Seals.RED);
		part(g, LEFT + 1, 31, 0, 160, 160, 7);
		Chapter chapter = chapter();
		if (chapter == null) {
			drawHall(g);
		} else {
			drawChapter(g, chapter);
		}
		g.pose().popMatrix();
	}

	private void drawChapter(GuiGraphicsExtractor g, Chapter chapter) {
		int middle = RIGHT + PAGE_W / 2;
		Seals.centered(g, font, Seals.heading(font, chapter.title, PAGE_W), middle, 21, Seals.RED);
		// Data packs like long descriptions. One line is enough here.
		Seals.centered(g, font, Component.literal(Seals.cut(font, chapter.description.getString(), PAGE_W)), middle, 36, Seals.FADED);
		int done = chapter.done();
		int all = chapter.seals.size();
		String count = done + " / " + all;
		int bar = PAGE_W - font.width(count) - 5;
		bar(g, RIGHT, 50, bar, 7, all == 0 ? 0 : done / (float) all, done == all);
		g.text(font, count, RIGHT + bar + 5, 50, done == all ? Seals.GOLD_INK : Seals.INK, false);

		for (int i = 0; i < PER_PAGE && rightPage * PER_PAGE + i < all; i++) {
			Seal seal = chapter.seals.get(rightPage * PER_PAGE + i);
			int x = RIGHT + i % COLUMNS * CELL;
			int y = GRID_Y + i / COLUMNS * CELL;
			Seals.seal(g, x, y, seal.type, seal.done() ? Seals.State.EARNED : seal.started() ? Seals.State.STARTED : Seals.State.NOT_YET);
			g.item(seal.icon, x + 5, y + 5);
			if (!seal.done()) {
				g.fill(x + 5, y + 5, x + 21, y + 21, VEIL);
				if (seal.started()) {
					bar(g, x + 3, y + 21, 20, 4, seal.progress.getPercent(), false);
				}
			}
		}
		int pages = pages(all, PER_PAGE);
		if (pages > 1) {
			Seals.centered(g, font, Component.literal((rightPage + 1) + " / " + pages), middle, 202, Seals.FADED);
		}
	}

	private void drawHall(GuiGraphicsExtractor g) {
		Seals.centered(g, font, Seals.heading(font, Component.literal("Hall of Renown"), PAGE_W), RIGHT + PAGE_W / 2, 21, Seals.RED);
		Seals.centered(g, font, Component.literal("Deed 1, feat 3, legend 10"), RIGHT + PAGE_W / 2, 36, Seals.FADED);
		List<Standings.Entry> entries = Leaderboard.entries();
		String me = minecraft == null || minecraft.player == null ? "" : minecraft.player.getScoreboardName();
		for (int i = 0; i < Math.min(9, entries.size()); i++) {
			Leaderboard.row(g, font, entries.get(i), i + 1, RIGHT + 2, 50 + i * 15, PAGE_W - 4, entries.get(i).name().equals(me));
		}
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Chapter chapter = chapter();
		if (chapter == null) {
			return;
		}
		int x = (int) Math.floor((mouseX - originX) / scale) - RIGHT;
		int y = (int) Math.floor((mouseY - originY) / scale) - GRID_Y;
		if (y >= 34 - GRID_Y && y < 47 - GRID_Y && x >= 0 && x < PAGE_W && font.width(chapter.description) > PAGE_W) {
			g.setTooltipForNextFrame(font, font.split(chapter.description, 180), mouseX, mouseY, TOOLTIP);
			return;
		}
		if (x < 0 || y < 0 || x >= COLUMNS * CELL || y >= PER_PAGE / COLUMNS * CELL) {
			return;
		}
		int i = rightPage * PER_PAGE + y / CELL * COLUMNS + x / CELL;
		if (i < chapter.seals.size()) {
			List<FormattedCharSequence> lines = new ArrayList<>();
			for (Component line : explain(chapter.seals.get(i))) {
				lines.addAll(font.split(line, 180));
			}
			g.setTooltipForNextFrame(font, lines, mouseX, mouseY, TOOLTIP);
		}
	}

	private static List<Component> explain(Seal seal) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.empty().append(seal.title).withStyle(s -> s.withColor(Heralds.color(seal.type))));
		lines.add(Component.empty().append(seal.description).withStyle(ChatFormatting.WHITE));
		for (DeedBook.Reward r : seal.reward) {
			lines.add(Component.literal("+ ").append(r.text()).withStyle(ChatFormatting.GREEN));
		}
		String kind = Heralds.kind(seal.type) + ", " + Standings.renown(seal.type) + " renown";
		if (seal.done()) {
			lines.add(Component.literal("Earned").withStyle(ChatFormatting.GOLD).append(Component.literal("  " + kind).withStyle(ChatFormatting.GRAY)));
		} else {
			String percent = seal.started() ? Math.round(seal.progress.getPercent() * 100) + "% done  " : "";
			lines.add(Component.literal(percent).withStyle(ChatFormatting.GREEN).append(Component.literal(kind).withStyle(ChatFormatting.GRAY)));
		}
		return lines;
	}

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float frac, boolean gold) {
		g.fill(x, y, x + w, y + h, 0xFF80643C);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFB89C6C);
		int fill = frac <= 0f ? 0 : Math.max(1, Math.round((w - 2) * Math.min(1f, frac)));
		if (fill > 0) {
			g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, gold ? 0xFFCE982C : 0xFF5C8434);
			g.fill(x + 1, y + 1, x + 1 + fill, y + 2, gold ? 0xFFF6D676 : 0xFF8EB254);
		}
	}

	// --- Buttons ---

	/** A button placed in book coordinates, which draws itself in book coordinates too. */
	private abstract class BookButton extends DrawnButton {
		final int bookX;
		final int bookY;

		BookButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			bookX = x;
			bookY = y;
		}

		abstract void drawInBook(GuiGraphicsExtractor g);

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

	private final class Row extends BookButton {
		private final int index;

		Row(int index, int y) {
			super(LEFT, y, 164, ROW_STEP, chapters.get(index).title);
			this.index = index;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			selected = index;
			rightPage = 0;
			hall = false;
			rebuildWidgets();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			Chapter chapter = chapters.get(index);
			if (index == selected && !hall) {
				part(g, bookX, bookY, 0, 86, 164, 23);
			} else if (lit()) {
				part(g, bookX, bookY, 0, 110, 164, 23);
			}
			g.item(chapter.icon, bookX + 4, bookY + 3);
			int done = chapter.done();
			int all = chapter.seals.size();
			String count = done + "/" + all;
			g.text(font, count, bookX + 154 - font.width(count), bookY + 4, Seals.GOLD_INK, false);
			g.text(font, Seals.cut(font, chapter.title.getString(), 126 - font.width(count)), bookX + 25, bookY + 4, Seals.INK, false);
			bar(g, bookX + 25, bookY + 14, 129, 5, all == 0 ? 0 : done / (float) all, all > 0 && done == all);
		}
	}

	private final class HallButton extends BookButton {
		HallButton() {
			super(LEFT + 24, FOOT_Y - 2, PAGE_W - 48, 14, Component.literal("Hall of Renown"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			hall = true;
			rebuildWidgets();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			if (lit() || hall) {
				g.fill(bookX, bookY, bookX + PAGE_W - 48, bookY + 14, hall ? 0x50CE982C : 0x24785020);
			}
			Seals.centered(g, font, getMessage(), bookX + (PAGE_W - 48) / 2, bookY + 3, hall ? Seals.RED : Seals.GOLD_INK);
		}
	}

	private final class Arrow extends BookButton {
		private final boolean back;
		private final Runnable turn;

		Arrow(int x, int y, boolean back, Runnable turn) {
			super(x, y, 14, 11, Component.literal(back ? "Previous page" : "Next page"));
			this.back = back;
			this.turn = turn;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			turn.run();
			rebuildWidgets();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			Seals.part(g, bookX, bookY, back ? 84 : 100, lit() ? 123 : 110, 14, 11);
		}
	}

	/** Keeps the leaderboard on screen while you play. */
	private final class Pin extends BookButton {
		Pin() {
			super(RIGHT + 2, FOOT_Y - 2, PAGE_W - 4, 14, Component.literal("Keep it on screen"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			SeasonsConfig.INSTANCE.leaderboardPinned = !SeasonsConfig.INSTANCE.leaderboardPinned;
			SeasonsConfig.INSTANCE.save();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			boolean in = SeasonsConfig.INSTANCE.leaderboardPinned;
			if (lit()) {
				g.fill(bookX, bookY, bookX + PAGE_W - 4, bookY + 14, 0x24785020);
			}
			Seals.part(g, bookX + 2, bookY + 2, in ? 97 : 84, 138, 11, 11);
			g.text(font, in ? "Always on screen" : "Pin it to the screen", bookX + 18, bookY + 3, in ? Seals.RED : Seals.FADED, false);
		}
	}
}
