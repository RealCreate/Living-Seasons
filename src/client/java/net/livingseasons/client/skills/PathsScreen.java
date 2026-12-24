package net.livingseasons.client.skills;

import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.PathData;
import net.livingseasons.paths.PathGifts;
import net.livingseasons.paths.PathGoals;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.PathQuests;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The second part of the K book: the five paths on the left, and on the right the chosen one with its perks, gifts and quests. */
public class PathsScreen extends BookScreen {
	private static final int ROWS_Y = 42;
	private static final int ROW_STEP = 27;
	private static final int MAIN_Y = 180;
	private static final int PERKS_Y = 90;
	private static final int QUESTS_Y = 129;
	private static final int QUEST_STEP = 23;

	private static @Nullable Path selected;

	private PathData data = PathData.EMPTY;
	private PathQuests.Log log = new PathQuests.Log(List.of(), java.util.Map.of());
	/** The quest clicked once. Swapping it away takes a second click. */
	private int picked = -1;

	public PathsScreen(@Nullable Screen parent) {
		super(Component.literal("Paths"), parent);
	}

	/** Whether a gift or a reward waits on any path, or a main path has yet to be chosen. */
	static boolean anyWaiting(Player player) {
		PathData data = Paths.data(player);
		if (data.mainPath() == null) {
			return true;
		}
		PathQuests.Log log = PathQuests.log(player);
		for (Path path : Path.values()) {
			if (waiting(data, log, path)) {
				return true;
			}
		}
		return false;
	}

	private static boolean waiting(PathData data, PathQuests.Log log, Path path) {
		return data.waiting(path) > 0 || log.of(path).stream().anyMatch(PathQuests.Open::ready);
	}

	@Override
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		data = Paths.data(minecraft.player);
		log = PathQuests.log(minecraft.player);
		if (selected == null) {
			selected = data.mainPath() == null ? Path.FIGHTER : data.mainPath();
		}
		open();
		for (Path path : Path.values()) {
			addRenderableWidget(new PathRow(path));
		}
		addRenderableWidget(new MainButton());
		List<PathPerk> perks = PathPerk.of(selected);
		for (int i = 0; i < perks.size(); i++) {
			addRenderableWidget(new PerkFrame(perks.get(i), RIGHT + 4 + i * 36));
		}
		addRenderableWidget(new GiftButton());
		List<PathQuests.Open> quests = log.of(selected);
		for (int i = 0; i < quests.size(); i++) {
			if (quests.get(i).what() != null) {
				addRenderableWidget(new QuestRow(quests.get(i), i));
			}
		}
		addHints();
	}

	private void addHints() {
		hints.clear();
		hints.add(new Hint(LEFT + 2, 21, 13, 13, List.of(
			gold("How paths work"),
			text("What you do fills the paths by itself. You walk all five, and none of them ever ends."),
			text("Pick the one you like most as your main path. It grows " + Math.round(SkillsConfig.INSTANCE.mainPathBonus * 100) + "% faster and gives you its title."),
			text("Perks are for good. All you reached work on every path."),
			text("Every level brings a gift, and a big one comes every " + Path.TITLE_LEVELS + " levels."),
			plain("You can switch your main path whenever you like. Nothing is lost."))));
		hints.add(new Hint(RIGHT, 70, PAGE_W, 15, List.of(
			gold(selected.bonus.name() + " " + percent(selected)),
			text(selected.bonus.help()),
			plain("Grows with every level, also when this is not your main path."))));
		hints.add(new Hint(RIGHT, 49, PAGE_W, 19, List.of(
			gold(selected.displayName + " path"),
			text(selected.about),
			plain("Its skills: " + selected.skills.stream().map(s -> s.displayName).collect(Collectors.joining(", ")) + "."))));
	}

	private String percent(Path path) {
		return "+" + String.format(Locale.ROOT, "%.1f", path.bonusAt(data.level(path)) * 100) + "%";
	}

	private void send(String command) {
		if (minecraft != null && minecraft.player != null) {
			minecraft.player.connection.sendCommand("paths " + command);
		}
	}

	// --- Drawing ---

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		if (selected == null) {
			return;
		}
		push(g);
		pages(g);
		part(g, LEFT + 1, 33, 0, 160, 160, 7);
		part(g, LEFT + 2, 20, 36, 134, 13, 13);
		g.text(font, "?", LEFT + 6, 23, INK, false);
		drawHeader(g);
		g.fill(RIGHT, 70, RIGHT + PAGE_W, 85, 0x24785020);
		g.text(font, selected.bonus.name(), RIGHT + 4, 74, INK, false);
		String bonus = percent(selected);
		g.text(font, bonus, RIGHT + PAGE_W - 4 - font.width(bonus), 74, GREEN, false);
		g.text(font, "Quests", RIGHT, QUESTS_Y, RED, false);
		g.fill(RIGHT + font.width("Quests") + 4, QUESTS_Y + 4, RIGHT + PAGE_W, QUESTS_Y + 5, TROUGH);
		g.pose().popMatrix();
	}

	private void drawHeader(GuiGraphicsExtractor g) {
		int level = data.level(selected);
		String name = selected.displayName;
		part(g, RIGHT - 2, 17, 100, 54, 32, 30);
		centered(g, Component.literal(name.substring(0, 1)).withStyle(INITIAL), RIGHT + 14, 32, GOLD_LIGHT);
		g.text(font, Component.literal(name.substring(1)).withStyle(HEADING), RIGHT + 31, 23, INK, false);
		g.text(font, selected.title(level), RIGHT + 32, 37, RED, false);
		part(g, RIGHT + 122, 19, 30, 54, 26, 26);
		centered(g, Component.literal(String.valueOf(level)), RIGHT + 135, 28, INK);
		long xp = data.xp(selected) - Path.total(level);
		long need = Path.need(level);
		bar(g, RIGHT, 50, PAGE_W, 8, xp / (float) need, GREEN, GREEN_LIGHT);
		centered(g, Component.literal(xp + " / " + need + " XP to level " + (level + 1)), RIGHT + PAGE_W / 2, 60, FADED);
	}

	// --- Buttons ---

	private final class PathRow extends ExplainedButton {
		private final Path path;

		PathRow(Path path) {
			super(LEFT, ROWS_Y + path.ordinal() * ROW_STEP, 164, 23,
				Component.literal(path.displayName + ", level " + data.level(path) + ", " + data.title(path)));
			this.path = path;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (selected != path) {
				selected = path;
				picked = -1;
				rebuildWidgets();
			}
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>(List.of(gold(path.displayName + ": " + data.title(path)), text(path.about)));
			if (data.mainPath() == path) {
				lines.add(Component.literal("Your main path").withStyle(ChatFormatting.GOLD));
			}
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int x = bookX;
			int y = bookY;
			if (path == selected) {
				part(g, x, y, 0, 86, 164, 23);
			} else if (lit()) {
				part(g, x, y, 0, 110, 164, 23);
			}
			g.item(SkillIcons.of(path), x + 4, y + 3);
			boolean main = data.mainPath() == path;
			g.text(font, path.displayName, x + 25, y + 4, main ? RED : INK, false);
			if (main) {
				part(g, x + 28 + font.width(path.displayName), y + 3, 84, 54, 9, 9);
			}
			int level = data.level(path);
			String number = String.valueOf(level);
			g.text(font, number, x + 145 - font.width(number), y + 4, GOLD_INK, false);
			float frac = (data.xp(path) - Path.total(level)) / (float) Path.need(level);
			bar(g, x + 25, y + 14, 119, 5, frac, main ? GOLD : GREEN, main ? GOLD_LIGHT : GREEN_LIGHT);
			if (waiting(data, log, path)) {
				part(g, x + 148, y + 6, 62, 54, 11, 11);
			}
		}
	}

	private final class MainButton extends ExplainedButton {
		private final boolean mine = data.mainPath() == selected;

		MainButton() {
			super(LEFT, MAIN_Y, 162, 18, Component.literal(data.mainPath() == selected ? "This is your main path" : "Make " + selected.displayName + " my main path"));
			active = !mine;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!mine) {
				send("main " + selected.id);
			}
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(gold("Main path"));
			lines.add(text("It grows " + Math.round(SkillsConfig.INSTANCE.mainPathBonus * 100) + "% faster, and others see its title behind your name in the list of players."));
			lines.add(mine ? plain("Pick another path to switch.") : Component.literal("Click to choose. You can switch back whenever you like.").withColor(TOOLTIP_BLUE));
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 18, mine ? 0x60F6D676 : lit() ? 0x60F6D676 : 0x302C4E8E);
			g.outline(bookX, bookY, bookW, 18, mine ? GOLD : BLUE);
			centered(g, Component.literal(mine ? "This is your main path" : "Make " + selected.displayName + " my main path"), bookX + bookW / 2, bookY + 5, mine ? GOLD_INK : BLUE);
		}
	}

	private final class PerkFrame extends ExplainedButton {
		private final PathPerk perk;
		private final boolean reached;

		PerkFrame(PathPerk perk, int x) {
			super(x, PERKS_Y, 26, 26, Component.literal(perk.displayName + ". " + perk.description));
			this.perk = perk;
			reached = data.has(perk);
			active = false;
		}

		@Override
		public void onPress(InputWithModifiers input) {
		}

		@Override
		List<Component> lines() {
			return List.of(gold(perk.displayName), text(perk.description),
				reached ? Component.literal("Yours for good").withStyle(ChatFormatting.GOLD) : plain("Comes at level " + perk.level + " of the " + perk.path.displayName + " path"));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, reached ? 0 : 56, 26, 26, 26);
			g.item(SkillIcons.of(perk), bookX + 5, bookY + 5);
			if (!reached) {
				g.fill(bookX + 4, bookY + 4, bookX + 22, bookY + 22, VEIL);
				part(g, bookX + 17, bookY + 16, 74, 54, 9, 10);
			} else {
				part(g, bookX + 18, bookY + 18, 84, 54, 9, 9);
			}
			centered(g, Component.literal(String.valueOf(perk.level)), bookX + 13, bookY + 28, reached ? GOLD_INK : FADED);
		}
	}

	/** The gifts for new levels. Shows what the next one is. */
	private final class GiftButton extends ExplainedButton {
		private final int waiting = data.waiting(selected);

		GiftButton() {
			super(RIGHT + 126, PERKS_Y, 26, 26, Component.literal(data.waiting(selected) > 0 ? "Take your gifts" : "Next gift"));
			active = waiting > 0;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (waiting > 0) {
				send("gifts " + selected.id);
			}
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			if (minecraft == null || minecraft.player == null || minecraft.level == null) {
				return lines;
			}
			int next = data.gift(selected) + 1;
			lines.add(gold(waiting > 1 ? waiting + " gifts wait for you" : waiting == 1 ? "A gift waits for you" : "Next gift, at level " + next));
			// The first few are enough to know what waits.
			for (int level = next; level < next + Math.clamp(waiting, 1, 4); level++) {
				contents(lines, level);
			}
			if (waiting > 4) {
				lines.add(plain("and more"));
			}
			int big = (data.level(selected) / Path.TITLE_LEVELS + 1) * Path.TITLE_LEVELS;
			if (waiting == 0 && next != big) {
				lines.add(plain("Big gift at level " + big + ":"));
				contents(lines, big);
			}
			if (waiting > 0) {
				lines.add(Component.literal("Click to take").withColor(TOOLTIP_BLUE));
			}
			return lines;
		}

		private void contents(List<Component> lines, int level) {
			for (ItemStack stack : PathGifts.of(selected, level, minecraft.player.getUUID(), minecraft.level.registryAccess())) {
				lines.add(text(stack.getCount() + " ").append(stack.getHoverName()));
			}
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, waiting > 0 ? 28 : 56, 26, 26, 26);
			if (waiting > 0 && lit()) {
				g.fill(bookX + 3, bookY + 3, bookX + 23, bookY + 23, 0x60F6D676);
			}
			g.item(SkillIcons.GIFT, bookX + 5, bookY + 5);
			if (waiting == 0) {
				g.fill(bookX + 4, bookY + 4, bookX + 22, bookY + 22, VEIL);
			}
			centered(g, Component.literal(waiting > 0 ? waiting == 1 ? "Gift" : waiting + " gifts" : "Gift"), bookX + 13, bookY + 28, waiting > 0 ? BLUE : FADED);
		}
	}

	private final class QuestRow extends ExplainedButton {
		private final PathQuests.Open quest;
		private final PathGoals.Goal goal;
		private final int index;

		QuestRow(PathQuests.Open quest, int index) {
			super(RIGHT, QUESTS_Y + 11 + index * QUEST_STEP, PAGE_W, 22, Component.literal(quest.what().text(quest.amount())));
			this.quest = quest;
			this.goal = quest.what();
			this.index = index;
			active = quest.ready() || maySwap();
		}

		private boolean maySwap() {
			return minecraft != null && minecraft.player != null && PathQuests.maySwap(minecraft.player, selected);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (quest.ready()) {
				send("collect " + selected.id + " " + (index + 1));
			} else if (maySwap()) {
				if (picked != index) {
					picked = index;
				} else {
					picked = -1;
					send("swap " + selected.id + " " + (index + 1));
				}
			}
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(gold(goal.text(quest.amount())));
			String help = PathGoals.help(goal);
			if (help != null) {
				lines.add(text(help));
			}
			lines.add(Component.literal("+" + quest.pay() + " " + selected.displayName + " path XP").withStyle(ChatFormatting.GREEN));
			if (quest.ready()) {
				lines.add(Component.literal("Click to take your reward").withColor(TOOLTIP_BLUE));
			} else {
				lines.add(maySwap() ? Component.literal(picked == index ? "Click again to swap it for another" : "Don't like it? Click to swap it, once a day").withColor(TOOLTIP_BLUE)
					: plain("You can swap a quest again tomorrow"));
			}
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			boolean ready = quest.ready();
			if (ready || picked == index || lit()) {
				g.fill(bookX, bookY, bookX + bookW, bookY + 21, picked == index ? 0x90F6D676 : ready ? 0x302C4E8E : 0x24785020);
			}
			g.item(SkillIcons.stack(goal.icon()), bookX + 1, bookY + 2);
			g.text(font, goal.text(quest.amount()), bookX + 20, bookY + 2, INK, false);
			if (ready) {
				g.text(font, "Take your reward", bookX + 20, bookY + 12, BLUE, false);
				part(g, bookX + bookW - 13, bookY + 5, 62, 54, 11, 11);
				return;
			}
			int all = quest.amount();
			String progress = quest.progress() + " / " + all;
			int width = bookW - 24 - font.width(progress) - 3;
			bar(g, bookX + 20, bookY + 13, width, 6, quest.progress() / (float) all, GREEN, GREEN_LIGHT);
			g.text(font, progress, bookX + bookW - 1 - font.width(progress), bookY + 12, FADED, false);
		}
	}

	// --- Screen ---

	@Override
	public void tick() {
		super.tick();
		if (minecraft != null && minecraft.player != null && (!Paths.data(minecraft.player).equals(data) || !PathQuests.log(minecraft.player).equals(log))) {
			if (ClientCompat.screen(minecraft) == this) {
				rebuildWidgets();
			}
		}
	}
}
