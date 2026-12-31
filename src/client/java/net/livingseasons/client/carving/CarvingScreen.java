package net.livingseasons.client.carving;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.bosses.BossPowers;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.CarvingPayloads;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.Runes;
import net.livingseasons.client.workshop.WorkshopScreen;
import net.livingseasons.skills.Prestige;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The rune table. The gear lies in the middle of a circle carved in stone, and the runes that fit it stand around it, each with
 * how far it is carved. What is carved already shines over to the gear. The parchment says what the chosen rune does, how far
 * it goes, and what the next step takes, or several steps in one go. The question mark explains it all in pictures, which is
 * also what a player sees first who never carved anything.
 */
public class CarvingScreen extends WorkshopScreen {
	private static final int CENTER_X = MIDDLE - 1;
	private static final int CENTER_Y = 110;
	private static final int CIRCLE = 55;
	private static final int RUNES_SHOWN = 12;
	private static final int SLOTS_Y = 191;
	private static final int LADDER_Y = 104;
	private static final int ROAD_Y = 44;
	private static final int LIGHT = 0xFFA8DCFF;

	/** Whether the explanation was read since the game started. */
	private static boolean explained;

	private final CarvingPayloads.Open table;
	private @Nullable Holder<Enchantment> rune;
	/** The first rune shown, for gear that more runes fit on than there is room for. */
	private int scrolled;
	private boolean scraping;
	/** The step to carve up to. It is never below the next one. */
	private int target;
	/** The level it had when the target was chosen. With any other level the choice is void. */
	private int aimedFrom = -1;
	private boolean explaining;
	private boolean opened;
	private int runeCount;
	private long flashed;
	private List<Price> prices = List.of();

	/** Everything about carving the chosen rune on the chosen piece from the level it has up to the target. */
	private record Next(int now, int to, Runes.Bill bill, boolean unlocked, boolean slot, boolean compatible, boolean known) {
		boolean allowed() {
			return unlocked && slot && compatible && known;
		}
	}

	public CarvingScreen(CarvingPayloads.Open table) {
		super(Component.translatable("block.minecraft.enchanting_table"), "rune_table", true);
		this.table = table;
	}

	void flash() {
		flashed = Util.getMillis();
	}

	/** What an enchantment does, in a few words, or null if it is one of another mod. */
	static @Nullable Component about(Holder<Enchantment> rune) {
		String key = rune.unwrapKey().map(k -> "livingseasons.rune.about." + k.identifier().getPath()).orElse("");
		return Language.getInstance().has(key) ? Component.translatable(key) : null;
	}

	// --- State ---

	@Override
	protected BlockPos block() {
		return table.table();
	}

	@Override
	protected List<Integer> gearSlots() {
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < inventory().getContainerSize(); i++) {
			if (Runes.carvable(inventory().getItem(i))) {
				slots.add(i);
			}
		}
		return slots;
	}

	@Override
	protected void chosen() {
		rune = null;
		scrolled = 0;
		scraping = false;
		target = 0;
	}

	@Override
	protected List<Component> about(ItemStack s) {
		List<Component> lines = new ArrayList<>();
		ItemEnchantments on = EnchantmentHelper.getEnchantmentsForCrafting(s);
		for (var e : on.entrySet()) {
			lines.add(text(name(e.getKey()).getString() + (e.getIntValue() > 1 || Runes.top(e.getKey()) > 1 ? " " + roman(e.getIntValue()) : "")));
		}
		lines.add(plain(Runes.used(s) + " of " + Runes.slots(s, data()) + " runes"));
		return lines;
	}

	private static int level(ItemStack stack, Holder<Enchantment> rune) {
		return EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(rune);
	}

	private @Nullable Next next() {
		ItemStack gear = gear();
		if (rune == null || gear.isEmpty()) {
			return null;
		}
		int now = level(gear, rune);
		if (now >= Runes.top(rune)) {
			return null;
		}
		if (now != aimedFrom) {
			aimedFrom = now;
			target = 0;
		}
		target = Math.clamp(target, now + 1, Math.max(now + 1, reachable(now)));
		SkillData data = data();
		int runes = Runes.count(inventory(), Carving.isRune(rune, false));
		int greater = Runes.count(inventory(), Carving.isRune(rune, true));
		return new Next(now, target, Runes.bill(table.steps(), table.dustPerRune(), data, rune, now, target, runes, greater), creative() || Runes.unlocked(data, step(now + 1)),
			now > 0 || Runes.hasRoom(rune, gear, data), Runes.compatible(rune, EnchantmentHelper.getEnchantmentsForCrafting(gear)),
			creative() || now > 0 || (step(1).greater() ? greater : runes) > 0 || !Runes.fromChambers(rune));
	}

	/** What a level of the chosen rune asks for. */
	private RuneConfig.Step step(int level) {
		return table.steps().get(Runes.step(rune, level) - 1);
	}

	/** The highest level of the chosen rune that the player's Enchanting allows. */
	private int reachable(int now) {
		int level = now;
		while (level < Runes.top(rune) && (creative() || Runes.unlocked(data(), step(level + 1)))) {
			level++;
		}
		return level;
	}

	private int have(Predicate<ItemStack> what) {
		return Runes.count(inventory(), what);
	}

	private int owned(Holder<Enchantment> rune) {
		return Runes.count(inventory(), Carving.isRune(rune, false)) + Runes.count(inventory(), Carving.isRune(rune, true));
	}

	// --- Building ---

	@Override
	protected void build() {
		if (!opened) {
			opened = true;
			explaining = !explained && data().xp(Skill.ENCHANTING) == 0 && data().prestige(Skill.ENCHANTING) == 0;
		}
		addRenderableWidget(new HelpButton());
		prices = List.of();
		runeCount = 0;
		if (slot < 0) {
			if (explaining) {
				addRenderableWidget(new GotItButton());
			}
			return;
		}
		List<Holder<Enchantment>> choices = Runes.choices(minecraft.player.registryAccess(), gear());
		// What is on it already but fits nothing we know of, such as from another mod's gear.
		for (Holder<Enchantment> e : EnchantmentHelper.getEnchantmentsForCrafting(gear()).keySet()) {
			if (!choices.contains(e) && !Runes.isCurse(e)) {
				choices.add(e);
			}
		}
		if (rune == null || !choices.contains(rune)) {
			// The one carved furthest, or one there are runes for.
			rune = choices.isEmpty() ? null : choices.stream().max(Comparator.comparingInt(e -> level(gear(), e) * 1000 + Math.min(999, owned(e)))).orElseThrow();
		}
		runeCount = choices.size();
		scrolled = Math.clamp(scrolled, 0, Math.max(0, (runeCount - 1) / RUNES_SHOWN * RUNES_SHOWN));
		int shown = Math.min(RUNES_SHOWN, runeCount - scrolled);
		for (int i = 0; i < shown; i++) {
			float a = (i / (float) shown - 0.25f) * Mth.TWO_PI;
			addRenderableWidget(new RuneButton(choices.get(scrolled + i), CENTER_X + Math.round(CIRCLE * Mth.cos(a)), CENTER_Y + Math.round(CIRCLE * Mth.sin(a))));
		}
		if (runeCount > RUNES_SHOWN) {
			addRenderableWidget(new PageButton(-1, 107));
			addRenderableWidget(new PageButton(1, 223));
		}
		int slots = Math.max(Runes.slots(gear(), data()), Runes.used(gear()));
		hint(CENTER_X - slots * 11 / 2, SLOTS_Y, slots * 11, 9, gold(Runes.used(gear()) + " of " + Runes.slots(gear(), data()) + " runes"),
			text("How many different runes this holds. Leather, wood and stone hold 2, iron 3, gold 4, diamond 5 and netherite 7."));
		if (explaining) {
			addRenderableWidget(new GotItButton());
			return;
		}
		Next next = next();
		boolean carved = rune != null && level(gear(), rune) > 0;
		if (next != null) {
			if (next.allowed()) {
				prices = prices(next.bill);
				priceHints(prices);
			}
			addRenderableWidget(new StepButton(-1, next));
			addRenderableWidget(new StepButton(1, next));
			int top = Runes.top(rune);
			for (int i = next.now; i < top; i++) {
				addRenderableWidget(new LadderButton(i + 1, top, next));
			}
			addRenderableWidget(new CarveButton(next, carved ? 74 : SHEET_W));
		}
		if (carved) {
			addRenderableWidget(new ScrapeButton(next == null ? SHEET + 38 : SHEET + 77));
		}
	}

	/** Whether all that the work takes is there. */
	private boolean affordable(Runes.Bill bill) {
		return have(s -> s.is(Carving.DUST)) >= bill.runes().dust() && have(s -> s.is(Carving.GREATER_DUST)) >= bill.greater().dust()
			&& bill.materials().entrySet().stream().allMatch(e -> have(Runes.material(e.getKey())) >= e.getValue()) && minecraft.player.experienceLevel >= bill.xp();
	}

	private List<Price> prices(Runes.Bill bill) {
		List<Price> out = new ArrayList<>();
		runePrices(out, bill.runes(), false);
		runePrices(out, bill.greater(), true);
		bill.materials().forEach((item, amount) -> {
			ItemStack material = new ItemStack(item);
			int have = have(Runes.material(item));
			out.add(new Price(material, amount, have >= amount ? GREEN : RED, List.of(gold(material.getHoverName().getString()), text("Takes " + amount + ", you have " + have + "."))));
		});
		if (bill.xp() > 0) {
			int have = minecraft.player.experienceLevel;
			out.add(new Price(new ItemStack(Items.EXPERIENCE_BOTTLE), bill.xp(), have >= bill.xp() ? GREEN : RED, List.of(gold("Experience levels"),
				text("Takes " + bill.xp() + ", you have " + have + "."), plain("Your Enchanting level makes this cheaper."))));
		}
		return out;
	}

	private void runePrices(List<Price> out, Runes.Bill.Part part, boolean greater) {
		String kind = greater ? "greater runes" : "runes";
		boolean legendary = Runes.isLegendary(rune);
		int dust = legendary ? 0 : have(s -> s.is(Carving.dust(greater)));
		if (part.wanted() > 0) {
			int runes = have(Carving.isRune(rune, greater));
			out.add(new Price(Carving.stack(rune, greater, 1), part.wanted(), part.dust() == 0 ? GREEN : part.dust() <= dust ? GOLD_INK : RED,
				List.of(gold((greater ? "Greater runes of " : "Runes of ") + name(rune).getString()), text("Takes " + part.wanted() + " " + kind + ". You have " + runes + "."),
					plain(legendary ? "Left by the " + BossPowers.bossOf(rune).title().getString() + ". Nothing stands in for it." : greater ? "Found far from the start." : "Found in chests and on monsters you fight."))));
		}
		if (part.dust() > 0 && !legendary) {
			ItemStack stack = new ItemStack(Carving.dust(greater));
			out.add(new Price(stack, part.dust(), dust >= part.dust() ? GREEN : RED, List.of(gold(stack.getHoverName().getString()),
				text("Stands in for the runes you miss. Takes " + part.dust() + ", you have " + dust + "."), plain("Crush any " + kind + " in the crafting grid."))));
		}
	}

	private static Component name(Holder<Enchantment> rune) {
		return rune.value().description();
	}

	static String roman(int n) {
		String[] ones = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
		return n > 39 ? String.valueOf(n) : "X".repeat(n / 10) + ones[n % 10];
	}

	private static String needs(RuneConfig.Step step) {
		return step.prestige() > 0 ? "Enchanting Prestige " + Prestige.roman(step.prestige()) : "Enchanting " + step.level();
	}

	/** How far the player is in what a step needs. */
	private static String has(SkillData data, RuneConfig.Step step) {
		return data.prestige(Skill.ENCHANTING) >= step.prestige() ? String.valueOf(data.bestLevel(Skill.ENCHANTING))
			: data.prestige(Skill.ENCHANTING) == 0 ? "none" : Prestige.roman(data.prestige(Skill.ENCHANTING));
	}

	private static int ladder(int i, int top) {
		return SHEET + i * SHEET_W / top;
	}

	// --- Drawing ---

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		centered(g, Component.literal("Rune Table").withStyle(HEADING), CENTER_X, 20, 0xFFE8C468);
		if (slot < 0) {
			wrapped(g, Component.literal("Bring a tool, a weapon or armor to carve runes into."), CENTER_X, 90, 84, 0xFFE6DCC8);
			if (explaining) {
				paintExplanation(g);
			}
			return;
		}
		for (var child : children()) {
			if (child instanceof RuneButton b && b.now > 0) {
				beam(g, b.x, b.y, b.which.equals(rune));
			}
		}
		large(g, gear(), CENTER_X, CENTER_Y);
		int slots = Runes.slots(gear(), data());
		int used = Runes.used(gear());
		int all = Math.max(slots, used);
		for (int i = 0; i < all; i++) {
			// A small stone for every rune there is room for.
			int x = CENTER_X - all * 11 / 2 + i * 11 + 1;
			g.fill(x, SLOTS_Y, x + 9, SLOTS_Y + 9, i < used ? GOLD_EDGE : 0xFF58647A);
			g.fill(x + 1, SLOTS_Y + 1, x + 8, SLOTS_Y + 8, i < used ? GOLD : 0xFF1A2030);
			if (i < used) {
				g.fill(x + 1, SLOTS_Y + 1, x + 8, SLOTS_Y + 2, GOLD_LIGHT);
			}
		}
		if (explaining) {
			paintExplanation(g);
		} else if (rune != null) {
			paintSheet(g);
		}
	}

	/** The way of a rune in four pictures. */
	private void paintExplanation(GuiGraphicsExtractor g) {
		title(g, "Runes");
		Holder<Enchantment> shown = minecraft.player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
		explain(g, 0, Carving.stack(shown, false, 1), "Found in chests and fights");
		explain(g, 1, new ItemStack(Items.IRON_SWORD), "Carve one into your gear");
		explain(g, 2, new ItemStack(Items.EXPERIENCE_BOTTLE), "More of the same raise it to V");
		explain(g, 3, Carving.stack(shown, true, 1), "Greater runes go on, up to XX");
		explain(g, 4, new ItemStack(Carving.DUST), table.dustPerRune() + " dust stand in for one rune");
	}

	private void explain(GuiGraphicsExtractor g, int i, ItemStack icon, String text) {
		int y = 44 + i * 29;
		g.fill(SHEET - 2, y + 1, SHEET + 18, y + 21, 0x24785020);
		g.item(icon, SHEET, y + 3);
		lines(g, Component.literal(text), SHEET + 22, y + 2, INK);
	}

	/** A line of light from a carved rune to the gear. */
	private static void beam(GuiGraphicsExtractor g, int x, int y, boolean chosen) {
		float run = Util.getMillis() % 1200 / 1200f;
		for (int i = 0; i < 5; i++) {
			float t = (i + run) / 5f;
			int px = Math.round(Mth.lerp(0.25f + t * 0.4f, x, CENTER_X));
			int py = Math.round(Mth.lerp(0.25f + t * 0.4f, y, CENTER_Y));
			g.fill(px - 1, py - 1, px + 1, py + 1, ARGB.color(Math.round(255 * Mth.sin(t * Mth.PI)), chosen ? GOLD_LIGHT : LIGHT));
		}
	}

	private void paintSheet(GuiGraphicsExtractor g) {
		int now = level(gear(), rune);
		int top = Runes.top(rune);
		title(g, name(rune).getString());
		Next next = next();
		String road = (now > 0 ? roman(now) : "-") + (next != null ? " \u2192 " + roman(next.to) : "");
		centered(g, Component.literal(road), SHEET + SHEET_W / 2, ROAD_Y + 3, now < top ? BLUE : GOLD_INK);
		Component about = about(rune);
		if (about != null) {
			wrapped(g, about, SHEET + SHEET_W / 2, 62, SHEET_W, INK);
		}
		SkillData data = data();
		// One mark for every step there is: gold is carved, blue is what you are about to carve.
		for (int i = 0; i < top; i++) {
			int a = ladder(i, top);
			int b = ladder(i + 1, top) - (top > 1 ? 1 : 0);
			boolean open = creative() || Runes.unlocked(data, step(i + 1));
			boolean chosen = next != null && i >= now && i < next.to;
			g.fill(a, LADDER_Y, b, LADDER_Y + 8, chosen ? BLUE : i < now ? GOLD_EDGE : TROUGH_EDGE);
			g.fill(a + 1, LADDER_Y + 1, b - 1, LADDER_Y + 7, i < now ? GOLD : chosen ? 0xFFC8D4E4 : open ? 0xFFDCC898 : TROUGH);
		}
		if (next == null) {
			centered(g, Component.literal("Nothing left to carve"), SHEET + SHEET_W / 2, PRICE_Y + 22, GOLD_INK);
		} else if (!next.allowed()) {
			String why = !next.compatible ? "Doesn't go with another rune" : !next.slot ? "No room for another rune" : !next.unlocked ? "Needs " + needs(step(next.now + 1)) + ". You have " + has(data, step(next.now + 1)) + "." : "First rune: trial chambers";
			wrapped(g, Component.literal(why), SHEET + SHEET_W / 2, PRICE_Y + 18, SHEET_W, RED);
		} else {
			prices(g, prices);
		}
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		long since = Util.getMillis() - flashed;
		if (since < 700 && rune != null) {
			// The circle lights up, and so does the step that was just carved.
			push(g);
			float left = 1 - since / 700f;
			int alpha = (int) (200 * left);
			g.fill(SHEET - 2, LADDER_Y - 2, SHEET + SHEET_W + 2, LADDER_Y + 10, alpha << 24 | 0xFFF0C0);
			for (int i = 0; i < 48; i++) {
				float a = i / 48f * Mth.TWO_PI;
				float far = 20 + 47 * since / 700f;
				int x = CENTER_X + Math.round(Mth.cos(a) * far);
				int y = CENTER_Y + Math.round(Mth.sin(a) * far);
				g.fill(x - 1, y - 1, x + 1, y + 1, ARGB.color((int) (255 * left), i % 2 == 0 ? LIGHT : GOLD_LIGHT));
			}
			g.pose().popMatrix();
		}
		super.drawFront(g, mouseX, mouseY);
	}

	// --- Buttons ---

	/** A rune in the circle, with how far it is carved below it. */
	private final class RuneButton extends WorkButton {
		private final Holder<Enchantment> which;
		private final int now;
		private final boolean possible;

		/** Its middle. */
		private final int x;
		private final int y;

		RuneButton(Holder<Enchantment> which, int x, int y) {
			super(x - 11, y - 14, 22, 28, name(which));
			this.x = x;
			this.y = y;
			this.which = which;
			this.now = level(gear(), which);
			this.possible = now > 0 || Runes.compatible(which, EnchantmentHelper.getEnchantmentsForCrafting(gear())) && Runes.hasRoom(which, gear(), data())
				&& (creative() || Runes.unlocked(data(), table.steps().get(Runes.step(which, 1) - 1)));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!which.equals(rune) || explaining) {
				rune = which;
				target = 0;
				scraping = false;
				explaining = false;
				explained = true;
				rebuildWidgets();
			}
		}

		@Override
		protected List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(gold(name(which).getString() + (now > 0 ? " " + roman(now) : "")));
			Component about = about(which);
			if (about != null) {
				lines.add(about.copy().withStyle(ChatFormatting.WHITE));
			}
			if (owned(which) > 0) {
				lines.add(Component.literal("You have " + owned(which) + (owned(which) == 1 ? " rune" : " runes") + " of it").withStyle(ChatFormatting.GREEN));
			}
			if (Runes.isLegendary(which)) {
				lines.add(gold("Legendary: a place of its own, one on each piece"));
				lines.add(plain("Left by the " + BossPowers.bossOf(which).title().getString()));
			} else if (Runes.fromChambers(which)) {
				lines.add(plain("Found in trial chambers"));
			}
			lines.add(plain(Runes.top(which) == 1 ? "Has one step" : "Goes up to " + roman(Runes.top(which))));
			for (Holder<Enchantment> other : EnchantmentHelper.getEnchantmentsForCrafting(gear()).keySet()) {
				if (Runes.rivals(which, other)) {
					lines.add(Component.literal("Doesn't go with " + name(other).getString()).withStyle(ChatFormatting.RED));
				}
			}
			if (now == 0) {
				RuneConfig.Step first = table.steps().get(Runes.step(which, 1) - 1);
				if (!creative() && !Runes.unlocked(data(), first)) {
					lines.add(Component.literal("Needs " + needs(first)).withStyle(ChatFormatting.RED));
				}
			}
			return lines;
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			boolean chosen = which.equals(rune);
			g.fill(left, top, left + 22, top + 28, chosen ? 0xF02C4E8E : lit() ? 0xF0384868 : 0xE0161C2C);
			g.outline(left, top, 22, 28, chosen ? 0xFFA8DCFF : now > 0 ? GOLD : possible ? 0xFF58647A : 0xFF323A4E);
			g.item(Carving.stack(which, now >= 5 && Runes.top(which) > 5, 1), left + 3, top + 2);
			if (!possible) {
				g.fill(left + 3, top + 2, left + 19, top + 18, 0xB0161C2C);
			}
			if (owned(which) > 0) {
				g.fill(left + 16, top + 1, left + 21, top + 6, 0xFF2C4418);
				g.fill(left + 17, top + 2, left + 20, top + 5, 0xFF8CC84C);
			}
			centered(g, Component.literal(now > 0 ? roman(now) : "-"), left + 11, top + 18, now > 0 ? GOLD_LIGHT : 0xFF6E7A92);
		}
	}

	/** Turns to the runes that there is no room for in the circle. */
	private final class PageButton extends WorkButton {
		private final int way;

		PageButton(int way, int x) {
			super(x, 186, 18, 18, Component.literal(way < 0 ? "<" : ">"));
			this.way = way;
			this.active = way < 0 ? scrolled > 0 : scrolled + RUNES_SHOWN < runeCount;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			scrolled += way * RUNES_SHOWN;
			rebuildWidgets();
		}

		@Override
		protected List<Component> lines() {
			return List.of(plain("All " + runeCount + " runes that fit this"));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			plate(g, false);
		}
	}

	/** Explains runes on the parchment, or goes back to the chosen rune. */
	private final class HelpButton extends WorkButton {
		HelpButton() {
			super(82, 18, 13, 13, Component.literal("How runes work"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			explaining = !explaining;
			explained = true;
			rebuildWidgets();
		}

		@Override
		protected List<Component> lines() {
			return List.of(gold("How runes work"), text("Every step takes runes, experience, and iron, gold or better."),
				text("Better gear holds more kinds of runes. Higher steps need a higher Enchanting level."),
				text("Click a step in the bar, or + and -, to carve several steps in one go. It costs the same."),
				Component.literal(explaining ? "Click to go back" : "Click for the short version in pictures").withStyle(ChatFormatting.AQUA));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			bookPart(g, left, top, explaining || lit() ? 51 : 36, 134, 13, 13);
			g.text(font, "?", left + 4, top + 3, INK, false);
		}
	}

	private final class GotItButton extends WorkButton {
		GotItButton() {
			super(SHEET, BUTTON_Y, SHEET_W, 18, Component.literal("Got it"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			explaining = false;
			explained = true;
			rebuildWidgets();
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			flat(g);
		}
	}

	private Component stepsTip(int to, int now) {
		return text(to == now + 1 ? "Carve only the next step" : "Carve " + (to - now) + " steps in one go, up to " + roman(to));
	}

	private void aim(int to) {
		target = to;
		scraping = false;
		rebuildWidgets();
	}

	/** One step more or less in one go. */
	private final class StepButton extends WorkButton {
		private final int way;
		private final Next next;

		StepButton(int way, Next next) {
			super(way < 0 ? SHEET : SHEET + SHEET_W - 14, ROAD_Y, 14, 14, Component.literal(way < 0 ? "-" : "+"));
			this.way = way;
			this.next = next;
			this.active = next.allowed() && (way < 0 ? next.to > next.now + 1 : next.to < reachable(next.now));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			aim(next.to + way);
		}

		@Override
		protected List<Component> lines() {
			if (active) {
				return List.of(stepsTip(next.to + way, next.now));
			}
			return way < 0 || next.to >= Runes.top(rune) ? List.of() : List.of(plain(roman(next.to + 1) + " needs " + needs(step(next.to + 1))));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			g.fill(left, top, left + 14, top + 14, !active ? 0x18785020 : lit() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(left, top, 14, 14, active ? BLUE : TROUGH);
			g.fill(left + 4, top + 6, left + 10, top + 8, active ? BLUE : TROUGH);
			if (way > 0) {
				g.fill(left + 6, top + 4, left + 8, top + 10, active ? BLUE : TROUGH);
			}
		}
	}

	/** A step in the bar that is not carved yet. */
	private final class LadderButton extends WorkButton {
		private final int level;
		private final Next next;

		LadderButton(int level, int of, Next next) {
			super(ladder(level - 1, of), LADDER_Y - 2, ladder(level, of) - ladder(level - 1, of), 12, Component.literal("Step " + roman(level)));
			this.level = level;
			this.next = next;
			this.active = next.allowed() && level <= reachable(next.now);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			aim(level);
		}

		@Override
		protected List<Component> lines() {
			RuneConfig.Step step = step(level);
			return List.of(gold("Step " + roman(level)), level <= reachable(next.now) ? stepsTip(level, next.now) : Component.literal("Needs " + needs(step)).withStyle(ChatFormatting.RED));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			if (lit() && active) {
				g.fill(left, LADDER_Y, left + wide - 1, LADDER_Y + 8, 0x80F6D676);
			}
		}
	}

	private final class CarveButton extends WorkButton {
		private final Next next;

		CarveButton(Next next, int w) {
			super(SHEET, BUTTON_Y, w, 18, Component.literal((next.to > next.now + 1 ? "Carve to " : "Carve ") + roman(next.to)));
			this.next = next;
			this.active = next.allowed() && (creative() || affordable(next.bill));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (rune != null) {
				ClientPlayNetworking.send(new CarvingPayloads.Carve(table.table(), slot, rune, next.now, next.to));
				active = false; // until the server answers
			}
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			flat(g);
		}
	}

	/** Takes a second click, because the rune is gone then. */
	private final class ScrapeButton extends WorkButton {
		ScrapeButton(int x) {
			super(x, BUTTON_Y, 41, 18, Component.literal(scraping ? "Sure?" : "Scrape"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!scraping) {
				scraping = true;
				rebuildWidgets();
			} else if (rune != null) {
				scraping = false;
				ClientPlayNetworking.send(new CarvingPayloads.Carve(table.table(), slot, rune, level(gear(), rune), 0));
				active = false;
			}
		}

		@Override
		protected List<Component> lines() {
			return List.of(gold("Scrape it off"), text("Takes " + (rune == null ? "it" : name(rune).getString()) + " off to make room for another rune."),
				Component.literal(scraping ? "Click again. Nothing comes back." : "Nothing comes back.").withStyle(ChatFormatting.RED));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			danger(g, scraping);
		}
	}

	// --- Screen ---

	@Override
	protected boolean scroll(float x, float y, int way) {
		if (runeCount <= RUNES_SHOWN) {
			return false;
		}
		scrolled += way * RUNES_SHOWN;
		return true;
	}
}
