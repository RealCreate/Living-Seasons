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
 * The trophy hall, which opens instead of the game's advancements screen (L): a case of dark wood and green velvet, so that nobody takes it
 * for the parchment of the skills book (K). Above hangs a pennant for each chapter, and on the shelves stand its seals: a coin for a
 * deed, a shield for a feat, a star for a legend, in metal once you earned it. Details are in tooltips.
 * After our own chapters come those of the game and of data packs. A button leads to the leaderboard.
 */
public class DeedsScreen extends DrawnScreen {
	private static final Identifier CASE = LivingSeasons.id("textures/gui/deeds/case.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/deeds/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");

	private static final int CASE_W = 400;
	private static final int CASE_H = 228;
	private static final int MIDDLE = CASE_W / 2;
	private static final int PENNANTS = 11;
	private static final int PENNANT_X = 36;
	private static final int PENNANT_Y = 33;
	private static final int PENNANT_STEP = 30;
	private static final int CLOTHS = 5;
	private static final int COLUMNS = 13;
	private static final int ROWS = 3;
	private static final int CELL_W = 27;
	private static final int CELL_H = 33;
	private static final int GRID_X = 25;
	private static final int GRID_Y = 114;
	private static final int PER_PAGE = COLUMNS * ROWS;
	private static final int SHELVES_W = 116, SHELVES_X = MIDDLE - SHELVES_W / 2, SHELVES_Y = 212;

	private static final int PALE = 0xFFEADFC4;
	private static final int DIM = 0xFF9DB8A6;
	private static final int GOLD = 0xFFF6D676;
	/** Laid over an item to fade it into the velvet. */
	private static final int VEIL = 0x90163A2E;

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
	private static int pennantPage;
	private static int shelfPage;
	private static boolean hall;

	private List<Chapter> chapters = List.of();
	private float scale = 1f;
	private int originX;
	private int originY;

	/** Where to go back to, such as the pause menu. */
	private final @Nullable Screen parent;

	public DeedsScreen(@Nullable Screen parent) {
		super(Component.literal("Trophy Hall"));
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
		scale = Math.min(1f, Math.min((width - 4) / (float) CASE_W, (height - 4) / (float) CASE_H));
		originX = Math.round((width - CASE_W * scale) / 2f);
		originY = Math.round((height - CASE_H * scale) / 2f);

		int pennantPages = pages(chapters.size(), PENNANTS);
		pennantPage = Math.clamp(pennantPage, 0, pennantPages - 1);
		for (int i = 0; i < PENNANTS && pennantPage * PENNANTS + i < chapters.size(); i++) {
			addRenderableWidget(new Pennant(pennantPage * PENNANTS + i, PENNANT_X + i * PENNANT_STEP));
		}
		if (pennantPages > 1) {
			addRenderableWidget(new Arrow(16, 46, true, "More chapters", () -> pennantPage = (pennantPage + pennantPages - 1) % pennantPages));
			addRenderableWidget(new Arrow(370, 46, false, "More chapters", () -> pennantPage = (pennantPage + 1) % pennantPages));
		}
		addRenderableWidget(new RenownButton());
		addRenderableWidget(new CloseButton());
		Chapter chapter = chapter();
		if (chapter == null) {
			addRenderableWidget(new Pin());
		} else {
			int shelfPages = pages(chapter.seals.size(), PER_PAGE);
			shelfPage = Math.clamp(shelfPage, 0, shelfPages - 1);
			if (shelfPages > 1) {
				addRenderableWidget(new SmallArrow(SHELVES_X, true, () -> shelfPage = (shelfPage + shelfPages - 1) % shelfPages));
				addRenderableWidget(new SmallArrow(SHELVES_X + SHELVES_W - 18, false, () -> shelfPage = (shelfPage + 1) % shelfPages));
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
		ClientCompat.blit(g, CASE, 0, 0, 0, 0, CASE_W, CASE_H, 512, 256);
		Seals.centered(g, font, Seals.heading(font, title, 150), MIDDLE, 7, GOLD);
		int pennantPages = pages(chapters.size(), PENNANTS);
		if (pennantPages > 1) {
			String page = "Page " + (pennantPage + 1) + " of " + pennantPages;
			g.text(font, page, 361 - font.width(page), 9, PALE, false);
		}
		Chapter chapter = chapter();
		if (chapter == null) {
			drawRenown(g);
		} else {
			drawChapter(g, chapter);
		}
		g.pose().popMatrix();
	}

	private void drawChapter(GuiGraphicsExtractor g, Chapter chapter) {
		Seals.centered(g, font, Seals.heading(font, chapter.title, 320), MIDDLE, 80, GOLD);
		int done = chapter.done();
		int all = chapter.seals.size();
		int pages = pages(all, PER_PAGE);
		// Data packs like long descriptions. One line is enough here.
		Seals.centered(g, font, Component.literal(Seals.cut(font, chapter.description.getString(), 320)), MIDDLE, 94, DIM);
		String count = done + " / " + all;
		int bar = 180;
		bar(g, MIDDLE - bar / 2, 105, bar, 6, all == 0 ? 0 : done / (float) all, all > 0 && done == all);
		g.text(font, count, MIDDLE + bar / 2 + 6, 104, done == all ? GOLD : PALE, false);
		if (pages > 1) {
			// A plate on the lower beam with its own small arrows, so that nobody takes them for those of the chapters.
			g.fill(SHELVES_X, SHELVES_Y, SHELVES_X + SHELVES_W, SHELVES_Y + 14, 0xFF110D0F);
			g.outline(SHELVES_X, SHELVES_Y, SHELVES_W, 14, 0xFF805416);
			Seals.centered(g, font, Component.literal("Shelf " + (shelfPage + 1) + " of " + pages), MIDDLE, SHELVES_Y + 3, GOLD);
		}
		for (int row = 0; row < ROWS; row++) {
			ClientCompat.blit(g, CASE, 22, GRID_Y + row * CELL_H + 25, 0, 232, 356, 6, 512, 256);
		}
		for (int i = 0; i < PER_PAGE && shelfPage * PER_PAGE + i < all; i++) {
			Seal seal = chapter.seals.get(shelfPage * PER_PAGE + i);
			int x = GRID_X + i % COLUMNS * CELL_W;
			int y = GRID_Y + i / COLUMNS * CELL_H;
			if (seal.done()) {
				Seals.seal(g, x, y, seal.type, Seals.State.EARNED);
				g.item(seal.icon, x + 5, y + 5);
				continue;
			}
			part(g, x, y, seal.started() ? 144 : 172, seal.type == AdvancementType.TASK ? 0 : seal.type == AdvancementType.GOAL ? 28 : 56, 26, 26);
			g.item(seal.icon, x + 5, y + 5);
			g.fill(x + 5, y + 5, x + 21, y + 21, VEIL);
			if (seal.started()) {
				bar(g, x + 3, y + 21, 20, 4, seal.progress.getPercent(), false);
			}
		}
	}

	private void drawRenown(GuiGraphicsExtractor g) {
		Seals.centered(g, font, Seals.heading(font, Component.literal("Hall of Renown"), 320), MIDDLE, 80, GOLD);
		Seals.centered(g, font, Component.literal("Coin 1, shield 3, star 10"), MIDDLE, 94, DIM);
		List<Standings.Entry> entries = Leaderboard.entries();
		String me = minecraft == null || minecraft.player == null ? "" : minecraft.player.getScoreboardName();
		for (int i = 0; i < Math.min(10, entries.size()); i++) {
			int x = i < 5 ? 36 : 208;
			int y = 110 + i % 5 * 17;
			g.fill(x - 2, y - 1, x + 158, y + 14, 0x50081812);
			Leaderboard.row(g, font, entries.get(i), i + 1, x, y, 156, entries.get(i).name().equals(me), PALE, GOLD);
		}
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = (int) Math.floor((mouseX - originX) / scale) - GRID_X;
		int y = (int) Math.floor((mouseY - originY) / scale) - GRID_Y;
		for (var child : children()) {
			if (child instanceof Pennant p && p.lit()) {
				Chapter c = chapters.get(p.index);
				List<FormattedCharSequence> lines = new ArrayList<>(font.split(Component.empty().append(c.title).withStyle(ChatFormatting.GOLD), 180));
				lines.addAll(font.split(Component.literal(c.done() + " of " + c.seals.size() + " earned").withStyle(ChatFormatting.WHITE), 180));
				g.setTooltipForNextFrame(font, lines, p.isHovered() ? mouseX : p.getX(), p.isHovered() ? mouseY : p.getY() + p.getHeight(), TOOLTIP);
				return;
			}
		}
		Chapter chapter = chapter();
		if (chapter == null) {
			return;
		}
		if (y >= 92 - GRID_Y && y < 104 - GRID_Y && x >= 0 && font.width(chapter.description) > 320) {
			g.setTooltipForNextFrame(font, font.split(chapter.description, 180), mouseX, mouseY, TOOLTIP);
			return;
		}
		if (x < 0 || y < 0 || x >= COLUMNS * CELL_W || y >= ROWS * CELL_H) {
			return;
		}
		int i = shelfPage * PER_PAGE + y / CELL_H * COLUMNS + x / CELL_W;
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
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 128);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float frac, boolean gold) {
		g.fill(x, y, x + w, y + h, 0xFF0A1A16);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF23493B);
		int fill = frac <= 0f ? 0 : Math.max(1, Math.round((w - 2) * Math.min(1f, frac)));
		if (fill > 0) {
			g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, gold ? 0xFFCE982C : 0xFF7CB84C);
			g.fill(x + 1, y + 1, x + 1 + fill, y + 2, gold ? 0xFFF6D676 : 0xFFB4E07C);
		}
	}

	// --- Buttons ---

	/** A button placed and drawn in the coordinates of the drawn screen. */
	private abstract class HallWidget extends DrawnButton {
		final int left;
		final int top;
		final int wide;

		HallWidget(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			left = x;
			top = y;
			wide = w;
		}

		abstract void paint(GuiGraphicsExtractor g);

		boolean lit() {
			return isHovered() || isFocused();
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

	/** A chapter: its sign on a cloth, and how much of it is done. */
	private final class Pennant extends HallWidget {
		private final int index;

		Pennant(int index, int x) {
			super(x, PENNANT_Y, 26, 44, chapters.get(index).title);
			this.index = index;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			selected = index;
			shelfPage = 0;
			hall = false;
			rebuildWidgets();
		}

		@Override
		void paint(GuiGraphicsExtractor g) {
			Chapter chapter = chapters.get(index);
			boolean here = index == selected && !hall;
			part(g, left, top, index % CLOTHS * 28, here ? 46 : 0, 26, 44);
			g.item(chapter.icon, left + 5, top + 6);
			int all = chapter.seals.size();
			bar(g, left + 4, top + 25, 18, 5, all == 0 ? 0 : chapter.done() / (float) all, all > 0 && chapter.done() == all);
			if (!here) {
				g.fill(left + 2, top + 2, left + 24, top + 32, lit() ? 0x20FFFFFF : 0x38081812);
			}
		}
	}

	/** A small plate on the beam. */
	private abstract class Plate extends HallWidget {
		Plate(int x, int y, int w, Component message) {
			super(x, y, w, 15, message);
		}

		void plate(GuiGraphicsExtractor g, boolean here) {
			g.fill(left, top, left + wide, top + 15, here ? 0xFF6E4E18 : lit() ? 0xFF4A3A34 : 0xFF1E1718);
			g.outline(left, top, wide, 15, here || lit() ? GOLD : 0xFF805416);
		}
	}

	private final class RenownButton extends Plate {
		RenownButton() {
			super(18, 5, 62, Component.literal("Renown"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			hall = true;
			rebuildWidgets();
		}

		@Override
		void paint(GuiGraphicsExtractor g) {
			plate(g, hall);
			Seals.medal(g, left + 4, top + 1, 1);
			g.text(font, getMessage(), left + 20, top + 4, hall ? GOLD : PALE, false);
		}
	}

	private final class CloseButton extends Plate {
		CloseButton() {
			super(367, 5, 15, Component.literal("Close"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			onClose();
		}

		@Override
		void paint(GuiGraphicsExtractor g) {
			plate(g, false);
			for (int i = 0; i < 7; i++) {
				g.fill(left + 4 + i, top + 4 + i, left + 5 + i, top + 5 + i, GOLD);
				g.fill(left + 10 - i, top + 4 + i, left + 11 - i, top + 5 + i, GOLD);
			}
		}
	}

	private final class Arrow extends HallWidget {
		private final boolean back;
		private final Runnable turn;

		Arrow(int x, int y, boolean back, String what, Runnable turn) {
			super(x, y, 14, 18, Component.literal(what));
			this.back = back;
			this.turn = turn;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			turn.run();
			rebuildWidgets();
		}

		@Override
		void paint(GuiGraphicsExtractor g) {
			part(g, left, top, back ? 204 : 220, lit() ? 20 : 0, 14, 18);
		}
	}

	/** Turns the shelves of one chapter. */
	private final class SmallArrow extends HallWidget {
		private final boolean back;
		private final Runnable turn;

		SmallArrow(int x, boolean back, Runnable turn) {
			super(x, SHELVES_Y, 18, 14, Component.literal(back ? "Previous shelf" : "Next shelf"));
			this.back = back;
			this.turn = turn;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			turn.run();
			rebuildWidgets();
		}

		@Override
		void paint(GuiGraphicsExtractor g) {
			if (lit()) {
				g.fill(left + 1, top + 1, left + wide - 1, top + 13, 0xFF4A3A34);
			}
			for (int i = 0; i < 4; i++) {
				int x = back ? left + 7 + i : left + 10 - i;
				g.fill(x, top + 6 - i, x + 1, top + 8 + i, lit() ? GOLD : 0xFFCE982C);
			}
		}
	}

	/** Keeps the leaderboard on screen while you play. */
	private final class Pin extends Plate {
		Pin() {
			super(MIDDLE - 65, 199, 130, Component.literal("Keep it on screen"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			SeasonsConfig.INSTANCE.leaderboardPinned = !SeasonsConfig.INSTANCE.leaderboardPinned;
			SeasonsConfig.INSTANCE.save();
		}

		@Override
		void paint(GuiGraphicsExtractor g) {
			boolean in = SeasonsConfig.INSTANCE.leaderboardPinned;
			plate(g, in);
			Seals.part(g, left + 3, top + 2, in ? 97 : 84, 138, 11, 11);
			g.text(font, in ? "Always on screen" : "Pin it to the screen", left + 19, top + 4, in ? GOLD : PALE, false);
		}
	}

	// --- Screen ---

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		Chapter chapter = chapter();
		boolean shelves = (y - originY) / scale >= PENNANT_Y + 44;
		int pages = shelves ? chapter == null ? 1 : pages(chapter.seals.size(), PER_PAGE) : pages(chapters.size(), PENNANTS);
		if (pages < 2 || dy == 0) {
			return false;
		}
		int way = dy < 0 ? 1 : pages - 1;
		if (shelves) {
			shelfPage = (shelfPage + way) % pages;
		} else {
			pennantPage = (pennantPage + way) % pages;
		}
		rebuildWidgets();
		return true;
	}
}
