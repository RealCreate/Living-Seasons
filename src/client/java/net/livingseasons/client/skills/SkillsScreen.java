package net.livingseasons.client.skills;

import net.livingseasons.season.SeasonClock;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Prestige;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Trial;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.skills.Upgrade;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Press K: an open book. The left page lists the skills of one chapter with their progress, the right page shows the chosen one: its
 * level, what makes it grow, the road through the five titles, the trial ahead and the perks. Details are in tooltips. The question
 * mark turns the right page to a short explanation in pictures, which is also what a new player sees first.
 *
 * <p>Colors mean the same everywhere: gold is earned, green is progress, red is a trial, blue is a choice waiting for
 * you, and faded is still locked. The art comes from tools/ui/build_ui.py, which knows the same positions in parts.png.
 */
public class SkillsScreen extends BookScreen {
	private static final int TABS_Y = 40;
	private static final int ROWS_Y = 59;
	private static final int ROW_STEP = 24;
	private static final int EFFECT_Y = 75;
	private static final int ROAD_Y = 93;
	private static final int TRIAL_Y = 119;
	private static final int PERKS_Y = 163;
	private static final int UPGRADES_Y = 128;
	private static final int EXPLAIN_Y = 44;
	private static final int EXPLAIN_STEP = 34;

	private static Skill selected = Skill.WOODCUTTING;
	/** The skill last looked at in each chapter, to come back to. */
	private static final Map<Skill.Chapter, Skill> LAST = new EnumMap<>(Skill.Chapter.class);

	private boolean opened;
	private SkillData data = SkillData.EMPTY;
	/** The perk clicked once. A perk is for good, so it takes a second click. */
	private @Nullable Perk picked;
	/** The same for an upgrade, and for starting a prestige. */
	private @Nullable Upgrade pickedUpgrade;
	private boolean prestigePicked;
	/** Whether the right page explains how skills work. */
	private boolean explaining;

	public SkillsScreen(@Nullable Screen parent) {
		super(Component.literal("Skills"), parent);
	}

	// --- Building ---

	@Override
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		data = Skills.data(minecraft.player);
		if (!opened) {
			opened = true;
			explaining = Arrays.stream(Skill.values()).allMatch(s -> data.level(s) <= 1 && data.prestige(s) == 0);
		}
		open();
		addRenderableWidget(new HelpButton());
		for (Skill.Chapter chapter : Skill.Chapter.values()) {
			addRenderableWidget(new ChapterTab(chapter));
		}
		List<Skill> skills = selected.chapter().skills();
		for (int i = 0; i < skills.size(); i++) {
			addRenderableWidget(new SkillRow(skills.get(i), ROWS_Y + i * ROW_STEP));
		}
		hints.clear();
		if (explaining) {
			return;
		}
		int open = Skills.openPerkTier(data, selected);
		for (int tier = 0; tier < 2; tier++) {
			Perk[] options = selected.perkOptions(tier);
			for (int i = 0; i < 2; i++) {
				addRenderableWidget(new PerkButton(options[i], tier, open == tier, perkCenter(tier) - 29 + i * 32, PERKS_Y + 10));
			}
		}
		if (data.prestige(selected) > 0) {
			List<Upgrade> upgrades = Upgrade.of(selected);
			for (int i = 0; i < upgrades.size(); i++) {
				addRenderableWidget(new UpgradeButton(upgrades.get(i), RIGHT + 14 + i * 54));
			}
		}
		if (Prestige.ready(data, selected)) {
			addRenderableWidget(new PrestigeButton());
		}
		addHints();
	}

	private static int perkCenter(int tier) {
		return RIGHT + 40 + tier * 82;
	}

	private void addHints() {
		boolean again = data.prestige(selected) > 0;

		boolean felling = selected == Skill.WOODCUTTING && SkillsConfig.INSTANCE.treeFelling;
		List<Component> effect = new ArrayList<>(List.of(
			gold(Skills.effectText(selected, data.power(selected))),
			text(Skills.effectHelp(selected)),
			plain(again ? "You keep this in every prestige. Mastery adds to it." : "At level 100: " + Skills.effectValue(selected, 1f))));
		if (felling) {
			boolean all = TreeFelling.fellsEverything(data);
			effect.add(Component.literal(all ? "You can fell every tree, even the giants." : "You can fell trees of up to " + TreeFelling.maxLogs(data) + " logs.").withStyle(ChatFormatting.GREEN));
			if (!all) {
				effect.add(plain("Bigger trees lose one log at a time. The shields below show when you can fell more, and giants come down from " + TreeFelling.giantsFrom() + "."));
			}
		}
		hints.add(new Hint(RIGHT, EFFECT_Y, 110, 15, effect));

		if (hasSeasonBonus()) {
			String season = selected.bonusSeason.displayName();
			hints.add(new Hint(RIGHT + 114, EFFECT_Y, 48, 15, List.of(
				gold(season + " bonus"),
				text(bonusPercent() + " XP in " + season.toLowerCase(Locale.ROOT) + ", the " + selected.bonusReason + "."),
				seasonActive() ? Component.literal("Active now").withStyle(ChatFormatting.GREEN) : plain("Not active right now"))));
		}

		for (int i = 0; i < 5; i++) {
			int at = Skill.TIER_LEVELS * (i + 1);
			List<Component> lines = new ArrayList<>();
			lines.add(gold(Skill.TITLES[i + 1]));
			if (trialsOn() && !again && i < selected.trials.size()) {
				lines.add(text("Reach level " + at + " and pass the trial:"));
				lines.add(text(selected.trials.get(i).text()));
			} else {
				lines.add(text("Reach level " + at + "."));
			}
			if (!again && (i == 1 || i == 3)) {
				lines.add(Component.literal("Unlocks a perk").withColor(TOOLTIP_BLUE));
			}
			if (felling && !again) {
				lines.add(Component.literal(i < 4 ? "Fells trees of up to " + TreeFelling.maxLogsAt(at) + " logs"
					: SkillsConfig.INSTANCE.maxPrestige == 0 ? "Fells every tree, even the giants" : "Prestige I after this fells every tree, even the giants").withStyle(ChatFormatting.GREEN));
			}
			if (milestone(i, data, selected) == Milestone.EARNED) {
				lines.add(Component.literal("Earned").withStyle(ChatFormatting.GOLD));
			}
			hints.add(new Hint(shieldCenter(i) - 11, ROAD_Y, 22, 24, lines));
		}
	}

	// --- State ---

	private enum Milestone {
		EARNED, NEXT, LOCKED
	}

	private static boolean trialsOn() {
		return SkillsConfig.INSTANCE.trials;
	}

	/** Whether title i + 1 is earned, is the one being worked on, or lies further ahead. */
	private static Milestone milestone(int i, SkillData data, Skill skill) {
		int level = data.level(skill);
		int done;
		if (level >= Skill.MAX_LEVEL) {
			done = 5;
		} else {
			done = trialsOn() && data.prestige(skill) == 0 ? data.passed(skill) : Math.min(4, level / Skill.TIER_LEVELS);
		}
		return i < done ? Milestone.EARNED : i == done ? Milestone.NEXT : Milestone.LOCKED;
	}

	/** Whether the skill has a perk to choose or points to spend. */
	static boolean waiting(SkillData data, Skill skill) {
		return Skills.openPerkTier(data, skill) >= 0 || Prestige.hasChoice(data, skill);
	}

	/** Dragoncraft has to be learned in the End before anything counts for it. */
	private static boolean unlearned(SkillData data, Skill skill) {
		return skill == Skill.DRAGONCRAFT && !net.livingseasons.dragonarmor.Dragoncraft.knows(data);
	}

	private static boolean atCap(SkillData data, Skill skill) {
		int level = data.level(skill);
		return trialsOn() && level < Skill.MAX_LEVEL && level >= Leveling.levelCap(data.passed(skill));
	}

	private static boolean hasSeasonBonus() {
		return selected.bonusSeason != null && SkillsConfig.INSTANCE.seasonalXpBonus;
	}

	private static boolean seasonActive() {
		return SeasonClock.isActive() && SeasonClock.season() == selected.bonusSeason;
	}

	private static String bonusPercent() {
		return "+" + Math.round((selected.bonusMultiplier - 1f) * 100) + "%";
	}

	// --- Drawing ---

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		push(g);
		pages(g);
		drawContents(g);
		if (explaining) {
			drawExplanation(g);
			g.pose().popMatrix();
			return;
		}
		drawHeader(g);
		drawEffect(g);
		drawRoad(g);
		drawTrial(g);
		drawPerkLabels(g);
		g.pose().popMatrix();
	}

	private void drawContents(GuiGraphicsExtractor g) {
		part(g, LEFT + 1, 33, 0, 160, 160, 7);
	}

	/** Five pictures with a line or two each: what to do, what it gives, and what comes at which level. */
	private void drawExplanation(GuiGraphicsExtractor g) {
		centered(g, Component.literal("How it works").withStyle(HEADING), RIGHT + PAGE_W / 2 - 6, 22, RED);
		part(g, RIGHT + 1, 33, 0, 160, 160, 7);
		boolean trials = trialsOn();
		explain(g, 0, "Do the work", "Whatever you do makes its skill grow.");
		g.item(SkillIcons.of(Skill.MINING), RIGHT + 5, EXPLAIN_Y + 5);
		explain(g, 1, "Get better at it", "Every level makes you a little better.");
		part(g, RIGHT, EXPLAIN_Y + EXPLAIN_STEP, 30, 54, 26, 26);
		centered(g, Component.literal("+1"), RIGHT + 13, EXPLAIN_Y + EXPLAIN_STEP + 9, INK);
		explain(g, 2, trials ? "Pass a trial" : "Earn a title", trials ? "A small task at levels 20, 40, 60 and 80." : "You get a new one every 20 levels.");
		part(g, RIGHT + 2, EXPLAIN_Y + 2 * EXPLAIN_STEP + 1, 24, 0, 22, 24);
		centered(g, Component.literal("20"), RIGHT + 14, EXPLAIN_Y + 2 * EXPLAIN_STEP + 8, 0xFFFFF0C8);
		explain(g, 3, "Choose a perk", "Pick one of two, at level 40 and again at level 80.");
		part(g, RIGHT, EXPLAIN_Y + 3 * EXPLAIN_STEP, 28, 26, 26, 26);
		g.item(SkillIcons.of(Perk.LOG_CARRIER), RIGHT + 5, EXPLAIN_Y + 3 * EXPLAIN_STEP + 5);
		explain(g, 4, "Start again", "At level 100, to earn extra upgrades.");
		part(g, RIGHT + 2, EXPLAIN_Y + 4 * EXPLAIN_STEP + 1, 0, 0, 22, 24);
		centered(g, Component.literal("100"), RIGHT + 14, EXPLAIN_Y + 4 * EXPLAIN_STEP + 8, INK);
	}

	private void explain(GuiGraphicsExtractor g, int i, String title, String text) {
		int y = EXPLAIN_Y + i * EXPLAIN_STEP;
		g.text(font, title, RIGHT + 32, y - 1, i == 2 ? RED : i == 3 ? BLUE : GOLD_INK, false);
		List<FormattedCharSequence> lines = font.split(Component.literal(text), PAGE_W - 30);
		for (int k = 0; k < Math.min(3, lines.size()); k++) {
			g.text(font, lines.get(k), RIGHT + 32, y + 9 + k * 9, INK, false);
		}
	}

	private void drawHeader(GuiGraphicsExtractor g) {
		int level = data.level(selected);
		String name = selected.displayName;
		part(g, RIGHT - 2, 17, 100, 54, 32, 30);
		centered(g, Component.literal(name.substring(0, 1)).withStyle(INITIAL), RIGHT + 14, 32, GOLD_LIGHT);
		g.text(font, Component.literal(name.substring(1)).withStyle(HEADING), RIGHT + 31, 23, INK, false);
		g.text(font, data.title(selected), RIGHT + 32, 37, RED, false);
		part(g, RIGHT + 122, 19, 30, 54, 26, 26);
		centered(g, Component.literal(String.valueOf(level)), RIGHT + 135, 28, INK);

		// What to do for it, right below the bar.
		centered(g, Component.literal(unlearned(data, selected) ? "Learn it from a scroll in the End" : Skills.howTo(selected)), RIGHT + PAGE_W / 2, 64, INK);
		if (Prestige.ready(data, selected)) {
			return; // The prestige button takes the place of the bar.
		}
		int xp = data.xp(selected);
		int prestige = data.prestige(selected);
		int from = Leveling.totalXpFor(level, prestige);
		int span = Math.max(1, Leveling.totalXpFor(level + 1, prestige) - from);
		boolean max = level >= Skill.MAX_LEVEL;
		boolean capped = atCap(data, selected);
		float frac = max || capped ? 1f : Math.clamp((xp - from) / (float) span, 0f, 1f);
		bar(g, RIGHT, 49, PAGE_W, 13, frac, max ? GOLD : capped ? RED : GREEN, max ? GOLD_LIGHT : capped ? 0xFFCC523A : GREEN_LIGHT);
		String in = max ? "Highest level" : capped ? "Pass the trial to level on" : (from + span - xp) + " XP to level " + (level + 1);
		g.text(font, in, RIGHT + (PAGE_W - font.width(in)) / 2, 52, 0xFFFFF6DC, true);
	}

	private void drawEffect(GuiGraphicsExtractor g) {
		int y = EFFECT_Y;
		g.fill(RIGHT, y, RIGHT + 110, y + 15, 0x24785020);
		g.text(font, Skills.effectName(selected), RIGHT + 4, y + 4, INK, false);
		String value = Skills.effectValue(selected, data.power(selected));
		g.text(font, value, RIGHT + 106 - font.width(value), y + 4, GREEN, false);
		if (hasSeasonBonus()) {
			boolean active = seasonActive();
			g.fill(RIGHT + 114, y, RIGHT + PAGE_W, y + 15, active ? 0x505C8434 : 0x24785020);
			g.item(SkillIcons.of(selected.bonusSeason), RIGHT + 115, y - 1);
			if (!active) {
				g.fill(RIGHT + 115, y, RIGHT + 131, y + 15, VEIL);
			}
			g.text(font, bonusPercent(), RIGHT + 134, y + 4, active ? GREEN : FADED, false);
		}
	}

	private static int shieldCenter(int i) {
		return RIGHT + 30 + i * 30;
	}

	private void drawRoad(GuiGraphicsExtractor g) {
		int level = data.level(selected);
		// The road runs from level 0 to level 100, so that every shield sits on its own level.
		bar(g, RIGHT, ROAD_Y + 8, 151, 6, level / (float) Skill.MAX_LEVEL, GREEN, GREEN_LIGHT);
		for (int i = 0; i < 5; i++) {
			Milestone m = milestone(i, data, selected);
			int x = shieldCenter(i);
			part(g, x - 11, ROAD_Y, m == Milestone.EARNED ? 0 : m == Milestone.NEXT ? 24 : 48, 0, 22, 24);
			String at = String.valueOf(Skill.TIER_LEVELS * (i + 1));
			g.text(font, at, x - (font.width(at) - 1) / 2, ROAD_Y + 7, m == Milestone.EARNED ? INK : m == Milestone.NEXT ? 0xFFFFF0C8 : FADED, false);
		}
	}

	private void drawTrial(GuiGraphicsExtractor g) {
		int level = data.level(selected);
		int passed = data.passed(selected);
		int y = TRIAL_Y;
		if (data.prestige(selected) > 0) {
			int points = data.points(selected);
			g.text(font, "Upgrades", RIGHT, y - 1, RED, false);
			String left = points + (points == 1 ? " point" : " points");
			g.text(font, left, RIGHT + PAGE_W - font.width(left), y - 1, Prestige.hasChoice(data, selected) ? BLUE : FADED, false);
			return;
		}
		if (!trialsOn() || passed >= selected.trials.size()) {
			boolean max = level >= Skill.MAX_LEVEL;
			g.item(SkillIcons.of(selected), RIGHT + 3, y + 9);
			g.text(font, max ? "Mastered" : "Road ahead", RIGHT + 26, y, max ? GOLD_INK : RED, false);
			g.text(font, max ? "You are a Grandmaster." : "Reach level 100.", RIGHT + 26, y + 10, INK, false);
			return;
		}
		Trial trial = selected.trials.get(passed);
		int count = Math.min(data.trialCount(trial), trial.goal());
		boolean done = count >= trial.goal();
		g.fill(RIGHT, y + 6, RIGHT + 22, y + 28, 0x309E2A1E);
		g.outline(RIGHT, y + 6, 22, 22, RED);
		g.item(SkillIcons.of(trial), RIGHT + 3, y + 9);
		int cap = Leveling.levelCap(passed);
		g.text(font, "Trial of the " + Skill.TITLES[passed + 1], RIGHT + 26, y, RED, false);
		List<FormattedCharSequence> lines = font.split(Component.literal(done && level < cap ? "Done! Now reach level " + cap + "." : trial.text()), PAGE_W - 26);
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			g.text(font, lines.get(i), RIGHT + 26, y + 10 + i * 9, INK, false);
		}
		String progress = amount(trial, count) + " / " + amount(trial, trial.goal());
		int barW = PAGE_W - 26 - font.width(progress) - 4;
		bar(g, RIGHT + 26, y + 30, barW, 6, count / (float) trial.goal(), GREEN, GREEN_LIGHT);
		g.text(font, progress, RIGHT + PAGE_W - font.width(progress), y + 29, done ? GREEN : FADED, false);
	}

	/** Trials that count seconds show them as minutes and seconds. */
	private static String amount(Trial trial, int n) {
		return trial.kind() == Trial.Kind.BLIZZARD ? n / 60 + ":" + (n % 60 < 10 ? "0" : "") + n % 60 : String.valueOf(n);
	}

	private void drawPerkLabels(GuiGraphicsExtractor g) {
		int open = Skills.openPerkTier(data, selected);
		for (int tier = 0; tier < 2; tier++) {
			Perk chosen = data.perk(selected, tier);
			int color = chosen != null ? GOLD_INK : open == tier ? BLUE : FADED;
			centered(g, Component.literal("Level " + (tier == 0 ? 40 : 80) + " perk"), perkCenter(tier), PERKS_Y, color);
			String label = chosen != null ? chosen.displayName : open != tier ? "Locked" : picked != null ? "Click again" : "Choose one";
			centered(g, Component.literal(label), perkCenter(tier), PERKS_Y + 38, chosen != null ? INK : color);
		}
	}

	// --- Buttons ---

	/** Each tab is as wide as its name. */
	private static int tabWidth(Font font, Skill.Chapter chapter) {
		return font.width(chapter.displayName) + 4;
	}

	public static int tabX(Font font, Skill.Chapter chapter) {
		int x = LEFT;
		for (Skill.Chapter c : Skill.Chapter.values()) {
			if (c == chapter) {
				break;
			}
			x += tabWidth(font, c) + 1;
		}
		return x;
	}

	private void select(Skill skill) {
		if (selected != skill || explaining) {
			explaining = false;
			selected = skill;
			LAST.put(skill.chapter(), skill);
			picked = null;
			pickedUpgrade = null;
			prestigePicked = false;
			rebuildWidgets();
		}
	}

	/** Explains skills on the right page, or goes back to the chosen skill. */
	private final class HelpButton extends ExplainedButton {
		HelpButton() {
			super(LEFT + 2, 20, 13, 13, Component.literal("How skills work"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			explaining = !explaining;
			rebuildWidgets();
		}

		@Override
		List<Component> lines() {
			return List.of(gold("How skills work"),
				Component.literal("Gold").withStyle(ChatFormatting.GOLD).append(plain(" earned   "))
					.append(Component.literal("Green").withStyle(ChatFormatting.GREEN)).append(plain(" progress")),
				Component.literal("Red").withStyle(ChatFormatting.RED).append(plain(" trial   "))
					.append(Component.literal("Blue").withColor(TOOLTIP_BLUE)).append(plain(" your choice")),
				Component.literal(explaining ? "Click to go back" : "Click to read more").withColor(TOOLTIP_BLUE));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, explaining || lit() ? 51 : 36, 134, 13, 13);
			g.text(font, "?", bookX + 4, bookY + 3, INK, false);
		}
	}

	/** Turns the left page to the other chapter. */
	private final class ChapterTab extends BookButton {
		private final Skill.Chapter chapter;

		ChapterTab(Skill.Chapter chapter) {
			super(tabX(font, chapter), TABS_Y, tabWidth(font, chapter), 16, Component.literal(chapter.displayName));
			this.chapter = chapter;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (selected.chapter() != chapter) {
				select(LAST.getOrDefault(chapter, chapter.skills().getFirst()));
			}
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			boolean here = selected.chapter() == chapter;
			if (!here && lit()) {
				g.fill(bookX, bookY, bookX + bookW, bookY + 14, 0x24785020);
			}
			// Blue means that something in there waits for your choice.
			boolean waiting = !here && chapter.skills().stream().anyMatch(s -> waiting(data, s));
			centered(g, getMessage(), bookX + bookW / 2, bookY + 3, here ? RED : waiting ? BLUE : FADED);
			g.fill(bookX, bookY + 14, bookX + bookW, bookY + (here || waiting ? 16 : 15), here ? GOLD : waiting ? BLUE : TROUGH);
		}
	}

	private final class SkillRow extends BookButton {
		private final Skill skill;

		SkillRow(Skill skill, int y) {
			super(LEFT, y, 164, 23, Component.literal(skill.displayName + ", level " + data.level(skill) + ", " + data.title(skill)));
			this.skill = skill;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			select(skill);
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int x = bookX;
			int y = bookY;
			if (skill == selected && !explaining) {
				part(g, x, y, 0, 86, 164, 23);
			} else if (lit()) {
				part(g, x, y, 0, 110, 164, 23);
			}
			g.item(SkillIcons.of(skill), x + 4, y + 3);
			g.text(font, skill.displayName, x + 25, y + 4, INK, false);
			if (data.prestige(skill) > 0) {
				g.text(font, Prestige.roman(data.prestige(skill)), x + 29 + font.width(skill.displayName), y + 4, RED, false);
			}
			int level = data.level(skill);
			String number = String.valueOf(level);
			if (unlearned(data, skill)) {
				part(g, x + 137, y + 3, 74, 54, 9, 10);
			} else {
				g.text(font, number, x + 145 - font.width(number), y + 4, GOLD_INK, false);
			}

			if (level <= 1 && data.xp(skill) == 0 && data.prestige(skill) == 0) {
				// Not begun: how to begin says more than an empty bar.
				g.text(font, unlearned(data, skill) ? "Learned in the End" : Skills.howTo(skill), x + 25, y + 12, FADED, false);
				return;
			}
			// Five parts, one per title: gold when earned, green while you work on it, red while its trial blocks you.
			for (int i = 0; i < 5; i++) {
				Milestone m = milestone(i, data, skill);
				float frac = m == Milestone.EARNED ? 1f : m == Milestone.LOCKED ? 0f : (level - i * Skill.TIER_LEVELS) / (float) Skill.TIER_LEVELS;
				boolean blocked = m == Milestone.NEXT && atCap(data, skill);
				bar(g, x + 25 + i * 24, y + 14, 23, 5, frac, m == Milestone.EARNED ? GOLD : blocked ? RED : GREEN,
					m == Milestone.EARNED ? GOLD_LIGHT : blocked ? 0xFFCC523A : GREEN_LIGHT);
			}
			if (waiting(data, skill)) {
				part(g, x + 148, y + 6, 62, 54, 11, 11);
			}
		}
	}

	/** Takes the place of the XP bar at level 100. */
	private final class PrestigeButton extends ExplainedButton {
		PrestigeButton() {
			super(RIGHT, 47, PAGE_W, 16, Component.literal("Begin Prestige " + Prestige.roman(data.prestige(selected) + 1)));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!prestigePicked) {
				prestigePicked = true;
			} else if (minecraft != null && minecraft.player != null) {
				prestigePicked = false;
				minecraft.player.connection.sendCommand("skills prestige " + selected.id);
			}
		}

		@Override
		List<Component> lines() {
			SkillsConfig cfg = SkillsConfig.INSTANCE;
			int next = data.prestige(selected) + 1;
			return List.of(gold("Prestige " + Prestige.roman(next)),
				text("Start again at level 1. Your bonus, perks and upgrades stay."
					+ (selected == Skill.WOODCUTTING && next == 1 && cfg.treeFelling ? " From here on you can fell every tree in one go, even the giants." : "")),
				Component.literal("+" + cfg.pointsPerPrestige + " points for upgrades").withStyle(ChatFormatting.GREEN),
				plain("Levels take " + String.format(Locale.ROOT, "%.1f", 1 + next * cfg.prestigeXpStep) + " times the XP of the first time."),
				Component.literal(prestigePicked ? "Click again to begin" : "Click to choose").withColor(TOOLTIP_BLUE));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 16, prestigePicked ? 0xB0F6D676 : lit() ? 0x60F6D676 : 0x302C4E8E);
			g.outline(bookX, bookY, bookW, 16, BLUE);
			centered(g, prestigePicked ? Component.literal("Click again to begin") : getMessage(), bookX + bookW / 2, bookY + 4, BLUE);
		}
	}

	/** One of the three upgrades of a skill, with a mark for each rank. */
	private final class UpgradeButton extends ExplainedButton {
		private final Upgrade upgrade;
		private final int rank;
		private final boolean open;

		UpgradeButton(Upgrade upgrade, int x) {
			super(x, UPGRADES_Y, 26, 31, Component.literal(upgrade.displayName() + ". " + upgrade.description()));
			this.upgrade = upgrade;
			this.rank = data.rank(upgrade);
			this.open = Prestige.canBuy(data, upgrade);
			this.active = open;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!open || minecraft == null || minecraft.player == null) {
				return;
			}
			if (pickedUpgrade != upgrade) {
				pickedUpgrade = upgrade;
				return;
			}
			pickedUpgrade = null;
			minecraft.player.connection.sendCommand("skills upgrade " + selected.id + " " + upgrade.id());
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(gold(upgrade.displayName() + (rank > 0 ? " " + Prestige.roman(rank) : "")));
			lines.add(text(upgrade.description()));
			if (rank >= Upgrade.MAX_RANK) {
				lines.add(Component.literal("Fully developed").withStyle(ChatFormatting.GOLD));
			} else {
				int cost = Upgrade.cost(rank);
				String next = "Rank " + Prestige.roman(rank + 1) + ": " + cost + (cost == 1 ? " point" : " points");
				lines.add(open ? Component.literal(next + (pickedUpgrade == upgrade ? ". Click again to take it" : ". Click to choose")).withColor(TOOLTIP_BLUE) : plain(next));
			}
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, open ? 28 : rank > 0 ? 0 : 56, 26, 26, 26);
			if (open && (pickedUpgrade == upgrade || lit())) {
				g.fill(bookX + 3, bookY + 3, bookX + 23, bookY + 23, pickedUpgrade == upgrade ? 0xB0F6D676 : 0x60F6D676);
			}
			g.item(SkillIcons.of(upgrade), bookX + 5, bookY + 5);
			if (!open && rank == 0) {
				g.fill(bookX + 4, bookY + 4, bookX + 22, bookY + 22, VEIL);
			}
			for (int i = 0; i < Upgrade.MAX_RANK; i++) {
				int x = bookX + 1 + i * 8;
				g.fill(x, bookY + 27, x + 7, bookY + 31, TROUGH_EDGE);
				g.fill(x + 1, bookY + 28, x + 6, bookY + 30, i < rank ? GOLD_LIGHT : TROUGH);
			}
		}
	}

	private final class PerkButton extends ExplainedButton {
		private final Perk perk;
		private final int tier;
		private final boolean open;

		PerkButton(Perk perk, int tier, boolean open, int x, int y) {
			super(x, y, 26, 26, Component.literal(perk.displayName + ". " + perk.description));
			this.perk = perk;
			this.tier = tier;
			this.open = open;
			this.active = open;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!open || minecraft == null || minecraft.player == null) {
				return;
			}
			if (picked != perk) {
				picked = perk;
				return;
			}
			picked = null;
			minecraft.player.connection.sendCommand("skills perk " + selected.id + " " + perk.id);
		}

		@Override
		List<Component> lines() {
			Perk chosen = data.perk(selected, tier);
			Component state;
			if (chosen == perk) {
				state = Component.literal("Your perk").withStyle(ChatFormatting.GOLD);
			} else if (chosen != null) {
				state = plain("You chose " + chosen.displayName);
			} else if (open) {
				state = Component.literal(picked == perk ? "Click again to take it for good" : "Click to choose").withColor(TOOLTIP_BLUE);
			} else {
				state = plain("Unlocks at level " + (tier == 0 ? 40 : 80) + (trialsOn() ? ", after the trial" : ""));
			}
			return List.of(gold(perk.displayName), text(perk.description), state);
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			Perk chosen = data.perk(selected, tier);
			boolean mine = chosen == perk;
			part(g, bookX, bookY, mine ? 0 : open ? 28 : chosen == null ? 56 : 84, 26, 26, 26);
			if (open && (picked == perk || lit())) {
				g.fill(bookX + 3, bookY + 3, bookX + 23, bookY + 23, picked == perk ? 0xB0F6D676 : 0x60F6D676);
			}
			g.item(SkillIcons.of(perk), bookX + 5, bookY + 5);
			if (!mine && !open) {
				g.fill(bookX + 4, bookY + 4, bookX + 22, bookY + 22, VEIL);
			}
			if (mine) {
				part(g, bookX + 18, bookY + 18, 84, 54, 9, 9);
			} else if (!open && chosen == null) {
				part(g, bookX + 17, bookY + 16, 74, 54, 9, 10);
			}
		}
	}

	// --- Screen ---

	@Override
	public void tick() {
		super.tick();
		if (minecraft != null && minecraft.player != null && !Skills.data(minecraft.player).equals(data)) {
			rebuildWidgets();
		}
	}
}
