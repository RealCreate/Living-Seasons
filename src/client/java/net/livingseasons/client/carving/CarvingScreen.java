package net.livingseasons.client.carving;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.CarvingPayloads;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.Runes;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.skills.Prestige;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.Holder;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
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
 * The book of the rune table. The left page holds your gear, the right page the runes that fit the chosen piece, how far
 * each one is carved, and what the next step takes. Drawn on the same book as the skills, with the same colors: gold is
 * carved, blue is your choice, green is there, red is missing and faded is still locked.
 */
public class CarvingScreen extends DrawnScreen {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/skills/book.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	private static final Style HEADING = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("heading")));

	private static final int INK = 0xFF3B2716;
	private static final int FADED = 0xFF7A6040;
	private static final int RED = 0xFF9E2A1E;
	private static final int BLUE = 0xFF2C4E8E;
	private static final int GREEN = 0xFF4C7428;
	private static final int GOLD = 0xFFCE982C;
	private static final int GOLD_LIGHT = 0xFFF6D676;
	private static final int GOLD_INK = 0xFF7A4E10;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_EDGE = 0xFF80643C;
	private static final int VEIL = 0xA8D4BC90;
	private static final int TOOLTIP_BLUE = 0x8FB4F0;

	private static final int BOOK_W = 400;
	private static final int BOOK_H = 228;
	private static final int LEFT = 20;
	private static final int RIGHT = 217;
	private static final int PAGE_W = 162;
	private static final int GEAR_Y = 46;
	private static final int GEAR_COLUMNS = 6;
	private static final int RUNES_Y = 53;
	private static final int RUNE_COLUMNS = 7;
	private static final int RUNES_SHOWN = 14;
	private static final int LADDER_Y = 134;
	private static final int PRICE_Y = 148;
	private static final int BUTTONS_Y = 178;

	private final CarvingPayloads.Open table;
	private final List<Hint> hints = new ArrayList<>();
	private int slot = -1;
	private @Nullable Holder<Enchantment> rune;
	/** The first rune shown, for gear that more runes fit on than there is room for. */
	private int scrolled;
	private boolean scraping;
	private int seen;
	private long flashed;
	private float scale = 1f;
	private int originX;
	private int originY;

	private record Hint(int x, int y, int w, int h, List<Component> lines) {
	}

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
		super(Component.translatable("block.minecraft.enchanting_table"));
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

	private Inventory inventory() {
		return minecraft.player.getInventory();
	}

	private SkillData data() {
		return Skills.data(minecraft.player);
	}

	private boolean creative() {
		return minecraft.player.isCreative();
	}

	private ItemStack gear() {
		return slot < 0 ? ItemStack.EMPTY : inventory().getItem(slot);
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
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		seen = state();
		scale = Math.min(1f, Math.min((width - 4) / (float) BOOK_W, (height - 4) / (float) BOOK_H));
		originX = Math.round((width - BOOK_W * scale) / 2f);
		originY = Math.round((height - BOOK_H * scale) / 2f);
		hints.clear();

		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < inventory().getContainerSize(); i++) {
			if (Runes.carvable(inventory().getItem(i))) {
				slots.add(i);
			}
		}
		if (!slots.contains(slot)) {
			// What is in the hand first: that is what the player came with.
			int hand = inventory().getSelectedSlot();
			slot = slots.contains(hand) ? hand : slots.isEmpty() ? -1 : slots.getFirst();
			rune = null;
			scrolled = 0;
		}
		for (int i = 0; i < Math.min(slots.size(), GEAR_COLUMNS * 6); i++) {
			addRenderableWidget(new GearButton(slots.get(i), LEFT + 1 + i % GEAR_COLUMNS * 27, GEAR_Y + i / GEAR_COLUMNS * 27));
		}
		if (slot >= 0) {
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
			scrolled = Math.clamp(scrolled, 0, Math.max(0, (choices.size() - 1) / RUNE_COLUMNS - 1) * RUNE_COLUMNS);
			for (int i = 0; i < Math.min(RUNES_SHOWN, choices.size() - scrolled); i++) {
				addRenderableWidget(new RuneButton(choices.get(scrolled + i), RIGHT + i % RUNE_COLUMNS * 23, RUNES_Y + i / RUNE_COLUMNS * 32));
			}
			if (choices.size() > RUNES_SHOWN) {
				hints.add(new Hint(RIGHT + 122, 20, 26, 26, List.of(plain("Scroll to see all " + choices.size() + " runes"))));
			}
			addSlotHint();
			Next next = next();
			boolean carved = rune != null && level(gear(), rune) > 0;
			if (next != null) {
				addPriceHints(next);
				addRenderableWidget(new CarveButton(next, carved ? 118 : PAGE_W));
			}
			if (carved) {
				addRenderableWidget(new ScrapeButton(next == null ? RIGHT + 60 : RIGHT + 122));
			}
		}
		hints.add(new Hint(LEFT + 2, 21, 13, 13, List.of(gold("How runes work"),
			text("Find runes in treasure chests, from monsters you fight, and in trial chambers."),
			text("Every step takes runes, experience, and iron, gold or better."),
			text("Better gear holds more kinds of runes. Higher steps need a higher Enchanting level."),
			text("Missing a rune? Crush others in the crafting grid. " + table.dustPerRune() + " dust stand in for any rune."),
			plain("Greater runes, for step VI and up, lie far from the start."))));
		addRenderableWidget(new CloseRibbon());
	}

	private void addSlotHint() {
		int slots = Runes.slots(gear(), data());
		hints.add(new Hint(RIGHT, 36, PAGE_W - 20, 12, List.of(gold(Runes.used(gear()) + " of " + slots + " runes"),
			text("How many different runes this holds. Leather, wood and stone hold 2, iron 3, gold 4, diamond 5 and netherite 7."))));
	}

	private void addPriceHints(Next next) {
		int i = 0;
		Runes.Price p = next.price;
		String kind = next.step.greater() ? "greater runes" : "runes";
		if (next.step.runes() > 0) {
			hints.add(new Hint(RIGHT + i++ * 41, PRICE_Y, 40, 20, List.of(gold("Runes of " + name(rune).getString()),
				text("Takes " + next.step.runes() + " " + kind + ". You have " + next.runes + "."))));
		}
		if (p.dust() > 0) {
			hints.add(new Hint(RIGHT + i++ * 41, PRICE_Y, 40, 20, List.of(gold(new ItemStack(Carving.dust(next.step.greater())).getHoverName().getString()),
				text("Stands in for the runes you miss. Takes " + p.dust() + ", you have " + next.dust + "."), plain("Crush any " + kind + " in the crafting grid."))));
		}
		if (p.amount() > 0) {
			hints.add(new Hint(RIGHT + i++ * 41, PRICE_Y, 40, 20, List.of(gold(new ItemStack(p.material()).getHoverName().getString()),
				text("Takes " + p.amount() + ", you have " + next.material + "."))));
		}
		if (p.xp() > 0) {
			hints.add(new Hint(RIGHT + i * 41, PRICE_Y, 40, 20, List.of(gold("Experience levels"),
				text("Takes " + p.xp() + ", you have " + minecraft.player.experienceLevel + "."), plain("Your Enchanting level makes this cheaper."))));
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
		return step.prestige() > 0 ? "Enchanting Prestige " + Prestige.roman(step.prestige()) : "Enchanting level " + step.level();
	}

	// --- Drawing ---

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
		centered(g, Component.literal("Your gear").withStyle(HEADING), LEFT + PAGE_W / 2, 23, RED);
		part(g, LEFT + 1, 33, 0, 160, 160, 7);
		part(g, LEFT + 2, 20, 36, 134, 13, 13);
		g.text(font, "?", LEFT + 6, 23, INK, false);
		if (slot < 0) {
			int y = 90;
			for (FormattedCharSequence line : font.split(Component.literal("Bring a tool, a weapon or armor to carve runes into."), PAGE_W - 20)) {
				g.text(font, line, LEFT + (PAGE_W - font.width(line)) / 2, y, FADED, false);
				y += 11;
			}
		} else {
			drawRight(g);
		}
		g.pose().popMatrix();
	}

	private void drawRight(GuiGraphicsExtractor g) {
		ItemStack gear = gear();
		Component fancy = Component.literal(gear.getHoverName().getString()).withStyle(HEADING);
		boolean fits = font.width(fancy) <= 144 && gear.getHoverName().getString().chars().allMatch(c -> c < 127);
		g.text(font, fits ? fancy : Component.literal(font.plainSubstrByWidth(gear.getHoverName().getString(), 144)), RIGHT, 21, INK, false);
		int slots = Runes.slots(gear, data());
		int used = Runes.used(gear);
		for (int i = 0; i < Math.max(slots, used); i++) {
			int x = RIGHT + i * 11;
			g.fill(x, 37, x + 9, 46, i < used ? 0xFF805416 : TROUGH_EDGE);
			g.fill(x + 1, 38, x + 8, 45, i < used ? GOLD : TROUGH);
			if (i < used) {
				g.fill(x + 1, 38, x + 8, 39, GOLD_LIGHT);
			}
		}
		if (rune == null) {
			return;
		}
		int now = level(gear, rune);
		int top = Runes.top(rune);
		String title = name(rune).getString();
		g.text(font, Component.literal(font.plainSubstrByWidth(title, 112)), RIGHT, 121, RED, false);
		String road = (now > 0 ? roman(now) : "-") + (now < top ? " \u2192 " + roman(now + 1) : "");
		g.text(font, road, RIGHT + PAGE_W - font.width(road), 121, now < top ? BLUE : GOLD_INK, false);
		SkillData data = data();
		// One mark for every step there is.
		for (int i = 0; i < top; i++) {
			int a = RIGHT + i * PAGE_W / top;
			int b = RIGHT + (i + 1) * PAGE_W / top - (top > 1 ? 1 : 0);
			boolean open = creative() || Runes.unlocked(data, table.steps().get(Runes.step(rune, i + 1) - 1));
			g.fill(a, LADDER_Y, b, LADDER_Y + 8, i == now ? BLUE : i < now ? 0xFF805416 : TROUGH_EDGE);
			g.fill(a + 1, LADDER_Y + 1, b - 1, LADDER_Y + 7, i < now ? GOLD : i == now ? 0xFFC8D4E4 : open ? 0xFFDCC898 : TROUGH);
		}
		Next next = next();
		if (next == null) {
			centered(g, Component.literal("Nothing left to carve"), RIGHT + PAGE_W / 2, PRICE_Y + 6, GOLD_INK);
			return;
		}
		if (!next.allowed()) {
			String why = !next.compatible ? "Doesn't go with another rune" : !next.slot ? "No room for another rune" : !next.unlocked ? "Needs " + needs(next.step) : "First rune: trial chambers";
			centered(g, Component.literal(why), RIGHT + PAGE_W / 2, PRICE_Y + 6, RED);
			return;
		}
		int i = 0;
		Runes.Price p = next.price;
		if (next.step.runes() > 0) {
			price(g, i++, Carving.stack(rune, next.step.greater(), 1), next.step.runes(), next.runes >= next.step.runes() ? GREEN : p.dust() <= next.dust ? GOLD_INK : RED);
		}
		if (p.dust() > 0) {
			price(g, i++, new ItemStack(Carving.dust(next.step.greater())), p.dust(), next.dust >= p.dust() ? GREEN : RED);
		}
		if (p.amount() > 0) {
			price(g, i++, new ItemStack(p.material()), p.amount(), next.material >= p.amount() ? GREEN : RED);
		}
		if (p.xp() > 0) {
			price(g, i, new ItemStack(Items.EXPERIENCE_BOTTLE), p.xp(), minecraft.player.experienceLevel >= p.xp() ? GREEN : RED);
		}
	}

	private void price(GuiGraphicsExtractor g, int i, ItemStack icon, int n, int color) {
		int x = RIGHT + i * 41;
		g.fill(x, PRICE_Y, x + 39, PRICE_Y + 20, 0x24785020);
		g.item(icon, x + 2, PRICE_Y + 2);
		g.text(font, String.valueOf(n), x + 21, PRICE_Y + 6, color, false);
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		long since = Util.getMillis() - flashed;
		if (since < 600 && rune != null) {
			// The step that was just carved lights up.
			push(g);
			int alpha = (int) (200 * (1 - since / 600f));
			g.fill(RIGHT - 2, LADDER_Y - 2, RIGHT + PAGE_W + 2, LADDER_Y + 10, alpha << 24 | 0xFFF0C0);
			g.pose().popMatrix();
		}
		float x = (mouseX - originX) / scale;
		float y = (mouseY - originY) / scale;
		for (Hint h : hints) {
			if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
				tooltip(g, h.lines, mouseX, mouseY);
				return;
			}
		}
		for (var child : children()) {
			if (child instanceof BookButton b && (b.isHovered() || b.isFocused())) {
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

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	private void centered(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
		g.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	private static MutableComponent gold(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GOLD);
	}

	private static MutableComponent text(String s) {
		return Component.literal(s).withStyle(ChatFormatting.WHITE);
	}

	private static MutableComponent plain(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GRAY);
	}

	// --- Buttons ---

	/** A button placed and drawn in book coordinates. */
	private abstract class BookButton extends DrawnButton {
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

		List<Component> lines() {
			return List.of();
		}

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

	private final class GearButton extends BookButton {
		private final int at;

		GearButton(int at, int x, int y) {
			super(x, y, 26, 26, inventory().getItem(at).getHoverName());
			this.at = at;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (slot != at) {
				slot = at;
				rune = null;
				scrolled = 0;
				scraping = false;
				rebuildWidgets();
			}
		}

		@Override
		List<Component> lines() {
			ItemStack s = inventory().getItem(at);
			List<Component> lines = new ArrayList<>();
			lines.add(gold(s.getHoverName().getString()));
			ItemEnchantments on = EnchantmentHelper.getEnchantmentsForCrafting(s);
			for (var e : on.entrySet()) {
				lines.add(text(name(e.getKey()).getString() + (e.getIntValue() > 1 || Runes.top(e.getKey()) > 1 ? " " + roman(e.getIntValue()) : "")));
			}
			lines.add(plain(Runes.used(s) + " of " + Runes.slots(s, data()) + " runes"));
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, slot == at ? 28 : 84, 26, 26, 26);
			if (slot == at || lit()) {
				g.fill(bookX + 3, bookY + 3, bookX + 23, bookY + 23, slot == at ? 0x80F6D676 : 0x50F6D676);
			}
			ItemStack s = inventory().getItem(at);
			g.item(s, bookX + 5, bookY + 5);
			g.itemDecorations(font, s, bookX + 5, bookY + 5);
		}
	}

	private final class RuneButton extends BookButton {
		private final Holder<Enchantment> which;
		private final int now;
		private final boolean possible;

		RuneButton(Holder<Enchantment> which, int x, int y) {
			super(x, y, 22, 31, name(which));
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
		List<Component> lines() {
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
				if (!other.equals(which) && !Enchantment.areCompatible(which, other)) {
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
		void drawInBook(GuiGraphicsExtractor g) {
			boolean chosen = which.equals(rune);
			if (chosen || lit()) {
				g.fill(bookX, bookY, bookX + 22, bookY + 31, chosen ? 0x90F6D676 : 0x40F6D676);
			}
			if (chosen) {
				g.outline(bookX, bookY, 22, 31, BLUE);
			}
			g.item(Carving.stack(which, now >= 5 && Runes.top(which) > 5, 1), bookX + 3, bookY + 3);
			if (!possible) {
				g.fill(bookX + 3, bookY + 3, bookX + 19, bookY + 19, VEIL);
			}
			if (owned(which) > 0) {
				g.fill(bookX + 16, bookY + 2, bookX + 21, bookY + 7, 0xFF2C4418);
				g.fill(bookX + 17, bookY + 3, bookX + 20, bookY + 6, 0xFF8CC84C);
			}
			centered(g, Component.literal(now > 0 ? roman(now) : "-"), bookX + 11, bookY + 21, now > 0 ? GOLD_INK : FADED);
		}
	}

	private final class CarveButton extends BookButton {
		private final Next next;

		CarveButton(Next next, int w) {
			super(RIGHT, BUTTONS_Y, w, 18, Component.literal("Carve " + roman(next.level)));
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
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 18, !active ? 0x24785020 : lit() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(bookX, bookY, bookW, 18, active ? BLUE : TROUGH_EDGE);
			centered(g, getMessage(), bookX + bookW / 2, bookY + 5, active ? BLUE : FADED);
		}
	}

	/** Takes a second click, because the rune is gone then. */
	private final class ScrapeButton extends BookButton {
		ScrapeButton(int x) {
			super(x, BUTTONS_Y, 40, 18, Component.literal(scraping ? "Sure?" : "Scrape"));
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
		List<Component> lines() {
			return List.of(gold("Scrape it off"), text("Takes " + (rune == null ? "it" : name(rune).getString()) + " off to make room for another rune."),
				Component.literal(scraping ? "Click again. Nothing comes back." : "Nothing comes back.").withStyle(ChatFormatting.RED));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 18, scraping ? 0x60CC523A : lit() ? 0x40CC523A : 0x18785020);
			g.outline(bookX, bookY, bookW, 18, scraping || lit() ? RED : TROUGH_EDGE);
			centered(g, getMessage(), bookX + bookW / 2, bookY + 5, scraping || lit() ? RED : FADED);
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
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		int before = scrolled;
		scrolled += dy < 0 ? RUNE_COLUMNS : -RUNE_COLUMNS;
		rebuildWidgets();
		return scrolled != before;
	}

	@Override
	public void tick() {
		super.tick();
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		if (minecraft.player.distanceToSqr(table.table().getX() + 0.5, table.table().getY() + 0.5, table.table().getZ() + 0.5) > 64) {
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
