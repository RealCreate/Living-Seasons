package net.livingseasons.client.carving;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.CarvingPayloads;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.Runes;
import net.livingseasons.client.workshop.WorkshopScreen;
import net.livingseasons.skills.Prestige;
import net.livingseasons.skills.SkillData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The rune table. The gear lies in the middle of a circle carved in stone, and the runes that fit it stand around it, each with
 * how far it is carved. What is carved already shines over to the gear. The parchment says what the chosen rune does, how far
 * it goes, and what the next step takes.
 */
public class CarvingScreen extends WorkshopScreen {
	private static final int CENTER_X = MIDDLE - 1;
	private static final int CENTER_Y = 110;
	private static final int CIRCLE = 55;
	private static final int RUNES_SHOWN = 12;
	private static final int SLOTS_Y = 191;
	private static final int LADDER_Y = 128;
	private static final int LIGHT = 0xFFA8DCFF;

	private final CarvingPayloads.Open table;
	private @Nullable Holder<Enchantment> rune;
	/** The first rune shown, for gear that more runes fit on than there is room for. */
	private int scrolled;
	private boolean scraping;
	private int runeCount;
	private long flashed;
	private List<Price> prices = List.of();

	/** Everything about the next step of the chosen rune on the chosen piece. */
	private record Next(int level, RuneConfig.Step step, Runes.Price price, int runes, int dust, int material, boolean unlocked, boolean slot, boolean compatible, boolean known) {
		boolean affordable(int xp) {
			return dust >= price.dust() && material >= price.amount() && xp >= price.xp();
		}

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
		RuneConfig.Step step = table.steps().get(Runes.step(rune, now + 1) - 1);
		SkillData data = data();
		int runes = Runes.count(inventory(), Carving.isRune(rune, step.greater()));
		int dust = Runes.count(inventory(), s -> s.is(Carving.dust(step.greater())));
		int material = Runes.count(inventory(), s -> s.is(step.item()) && s.getComponentsPatch().isEmpty());
		return new Next(now + 1, step, Runes.price(step, table.dustPerRune(), data, runes), runes, dust, material, creative() || Runes.unlocked(data, step),
			now > 0 || Runes.used(gear) < Runes.slots(gear, data), Runes.compatible(rune, EnchantmentHelper.getEnchantmentsForCrafting(gear)),
			creative() || now > 0 || runes > 0 || !Runes.fromChambers(rune));
	}

	private int owned(Holder<Enchantment> rune) {
		return Runes.count(inventory(), Carving.isRune(rune, false)) + Runes.count(inventory(), Carving.isRune(rune, true));
	}

	// --- Building ---

	@Override
	protected void build() {
		help(82, 18, gold("How runes work"),
			text("Find runes in treasure chests, from monsters you fight, and in trial chambers."),
			text("Every step takes runes, experience, and iron, gold or better."),
			text("Better gear holds more kinds of runes. Higher steps need a higher Enchanting level."),
			text("Missing a rune? Crush others in the crafting grid. " + table.dustPerRune() + " dust stand in for any rune."),
			plain("Greater runes, for step VI and up, lie far from the start."));
		prices = List.of();
		runeCount = 0;
		if (slot < 0) {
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
		Next next = next();
		boolean carved = rune != null && level(gear(), rune) > 0;
		if (next != null) {
			if (next.allowed()) {
				prices = prices(next);
				priceHints(prices);
			}
			addRenderableWidget(new CarveButton(next, carved ? 74 : SHEET_W));
		}
		if (carved) {
			addRenderableWidget(new ScrapeButton(next == null ? SHEET + 38 : SHEET + 77));
		}
	}

	private List<Price> prices(Next next) {
		List<Price> out = new ArrayList<>();
		Runes.Price p = next.price;
		boolean greater = next.step.greater();
		String kind = greater ? "greater runes" : "runes";
		if (next.step.runes() > 0) {
			out.add(new Price(Carving.stack(rune, greater, 1), next.step.runes(), next.runes >= next.step.runes() ? GREEN : p.dust() <= next.dust ? GOLD_INK : RED,
				List.of(gold("Runes of " + name(rune).getString()), text("Takes " + next.step.runes() + " " + kind + ". You have " + next.runes + "."))));
		}
		if (p.dust() > 0) {
			ItemStack dust = new ItemStack(Carving.dust(greater));
			out.add(new Price(dust, p.dust(), next.dust >= p.dust() ? GREEN : RED, List.of(gold(dust.getHoverName().getString()),
				text("Stands in for the runes you miss. Takes " + p.dust() + ", you have " + next.dust + "."), plain("Crush any " + kind + " in the crafting grid."))));
		}
		if (p.amount() > 0) {
			ItemStack material = new ItemStack(p.material());
			out.add(new Price(material, p.amount(), next.material >= p.amount() ? GREEN : RED, List.of(gold(material.getHoverName().getString()), text("Takes " + p.amount() + ", you have " + next.material + "."))));
		}
		if (p.xp() > 0) {
			int have = minecraft.player.experienceLevel;
			out.add(new Price(new ItemStack(Items.EXPERIENCE_BOTTLE), p.xp(), have >= p.xp() ? GREEN : RED, List.of(gold("Experience levels"),
				text("Takes " + p.xp() + ", you have " + have + "."), plain("Your Enchanting level makes this cheaper."))));
		}
		return out;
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

	// --- Drawing ---

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		centered(g, Component.literal("Rune Table").withStyle(HEADING), CENTER_X, 20, 0xFFE8C468);
		if (slot < 0) {
			wrapped(g, Component.literal("Bring a tool, a weapon or armor to carve runes into."), CENTER_X, 90, 84, 0xFFE6DCC8);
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
		if (rune != null) {
			paintSheet(g);
		}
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
		String road = (now > 0 ? roman(now) : "-") + (now < top ? " \u2192 " + roman(now + 1) : "");
		centered(g, Component.literal(road), SHEET + SHEET_W / 2, 47, now < top ? BLUE : GOLD_INK);
		Component about = about(rune);
		if (about != null) {
			wrapped(g, about, SHEET + SHEET_W / 2, 62, SHEET_W, INK);
		}
		SkillData data = data();
		// One mark for every step there is.
		for (int i = 0; i < top; i++) {
			int a = SHEET + i * SHEET_W / top;
			int b = SHEET + (i + 1) * SHEET_W / top - (top > 1 ? 1 : 0);
			boolean open = creative() || Runes.unlocked(data, table.steps().get(Runes.step(rune, i + 1) - 1));
			g.fill(a, LADDER_Y, b, LADDER_Y + 8, i == now ? BLUE : i < now ? GOLD_EDGE : TROUGH_EDGE);
			g.fill(a + 1, LADDER_Y + 1, b - 1, LADDER_Y + 7, i < now ? GOLD : i == now ? 0xFFC8D4E4 : open ? 0xFFDCC898 : TROUGH);
		}
		Next next = next();
		if (next == null) {
			centered(g, Component.literal("Nothing left to carve"), SHEET + SHEET_W / 2, PRICE_Y + 22, GOLD_INK);
		} else if (!next.allowed()) {
			String why = !next.compatible ? "Doesn't go with another rune" : !next.slot ? "No room for another rune" : !next.unlocked ? "Needs " + needs(next.step) : "First rune: trial chambers";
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
			this.possible = now > 0 || Runes.compatible(which, EnchantmentHelper.getEnchantmentsForCrafting(gear())) && Runes.used(gear()) < Runes.slots(gear(), data())
				&& (creative() || Runes.unlocked(data(), table.steps().get(Runes.step(which, 1) - 1)));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!which.equals(rune)) {
				rune = which;
				scraping = false;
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
			if (Runes.fromChambers(which)) {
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

	private final class CarveButton extends WorkButton {
		private final Next next;

		CarveButton(Next next, int w) {
			super(SHEET, BUTTON_Y, w, 18, Component.literal("Carve " + roman(next.level)));
			this.next = next;
			this.active = next.allowed() && (creative() || next.affordable(minecraft.player.experienceLevel));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (rune != null) {
				ClientPlayNetworking.send(new CarvingPayloads.Carve(table.table(), slot, rune, next.level - 1, false));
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
				ClientPlayNetworking.send(new CarvingPayloads.Carve(table.table(), slot, rune, level(gear(), rune), true));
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
