package net.livingseasons.client.dragonarmor;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Runes;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.workshop.WorkshopScreen;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonPayloads;
import net.livingseasons.dragonarmor.DragonTools;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.dragonarmor.Tempering;
import net.livingseasons.dragonarmor.Work;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The dragon forge. The gear lies on the anvil in the middle, and the seven kinds of dragons are sockets in an arch above it:
 * scales for armor, dust for tools and weapons. What has been forged in shines over to the gear. The elder dragon waits in the
 * fire below, and opens once all seven are there, on a tool each at III. A second page is the mill, which splits scales and grinds shards.
 */
public class DragonForgeScreen extends WorkshopScreen {
	private static final Identifier FIRE = LivingSeasons.id("textures/gui/workshop/fire.png");
	private static final int EMBER = 0xFFE8C468;
	private static final int ANVIL_Y = 100;
	private static final int ARCH_Y = 104;
	private static final int ARCH = 57;
	private static final int ELDER_Y = 160;
	private static final int TABS_Y = 187;
	private static final int MILL_Y = 38;
	private static final int MILL_ROW = 20;

	private final DragonPayloads.Open forge;
	private Work work = Work.SCALES;
	private @Nullable DragonKind kind;
	private boolean mill;
	private boolean scraping;
	private long flashed;
	private List<Price> prices = List.of();

	public DragonForgeScreen(DragonPayloads.Open forge) {
		super(Component.translatable("block.livingseasons.dragon_forge"), "forge", false);
		this.forge = forge;
	}

	void flash(Work done) {
		if (!done.isMill() && done != Work.SCRAPE) {
			flashed = Util.getMillis();
		}
	}

	// --- State ---

	@Override
	protected BlockPos block() {
		return forge.forge();
	}

	@Override
	protected int rackRows() {
		return 5;
	}

	@Override
	protected List<Integer> gearSlots() {
		List<Integer> slots = new ArrayList<>();
		// What is worn first, from head to feet, then the rest.
		for (int i = Inventory.INVENTORY_SIZE; i < inventory().getContainerSize(); i++) {
			if (DragonGear.slot(inventory().getItem(i)) != null) {
				slots.add(i);
			}
		}
		slots.sort(Comparator.comparing((Integer i) -> DragonGear.slot(inventory().getItem(i))).reversed());
		for (int i = 0; i < inventory().getContainerSize(); i++) {
			ItemStack s = inventory().getItem(i);
			if (!slots.contains(i) && (DragonGear.slot(s) != null || DragonTools.fits(s))) {
				slots.add(i);
			}
		}
		return slots;
	}

	private boolean isArmor() {
		return DragonGear.slot(gear()) != null;
	}

	/** Goes to the next step that the chosen gear is ready for. */
	@Override
	protected void chosen() {
		mill = false;
		scraping = false;
		kind = null;
		ItemStack gear = gear();
		DragonEssence essence = DragonEssence.of(gear);
		if (isArmor()) {
			work = DragonGear.of(gear).scales() < DragonGear.MAX ? Work.SCALES : essence.elder() && Tempering.netherite(gear) ? Work.TEMPER : essence.whole() ? Work.ELDER : Work.ELEMENT;
			if (work == Work.ELEMENT) {
				kind = likely(essence, false);
			}
		} else {
			work = essence.mastered() ? Work.ELDER : Work.INFUSE;
			kind = work == Work.ELDER ? null : essence.isEmpty() ? likely(essence, true) : essence.kinds().getFirst();
		}
	}

	/** A kind that is not on the gear yet, one the player has something of if there is any. */
	private DragonKind likely(DragonEssence essence, boolean dust) {
		DragonKind first = null;
		for (DragonKind k : DragonKind.values()) {
			if (!essence.has(k)) {
				if (count((dust ? DragonArmor.DUSTS : DragonArmor.SCALES).get(k)) > 0) {
					return k;
				}
				first = first == null ? k : first;
			}
		}
		return first == null ? DragonKind.VOID : first;
	}

	private int count(Item item) {
		return Runes.count(inventory(), DragonArmor.plain(item));
	}

	private DragonConfig.Step step(int level) {
		return forge.step(work, level, work == Work.INFUSE ? DragonArmor.others(gear(), kind) : 0);
	}

	private boolean open(DragonConfig.Step step) {
		return creative() || Dragoncraft.open(data(), step);
	}

	/** Why the chosen work can't be done yet, whatever the player has with them, or null. */
	private @Nullable String missing(int next) {
		ItemStack gear = gear();
		if (!work.ready(gear, kind)) {
			return switch (work) {
				case WINGS -> "Needs dragon scales first";
				case SHARDS -> "Needs dragon wings first";
				case ELEMENT -> "Needs dragon scales III first";
				default -> isArmor() ? "Needs all seven kinds first" : "Needs all seven kinds at III first";
			};
		}
		DragonConfig.Step step = step(next);
		return open(step) ? null : "Needs Dragoncraft " + step.level();
	}

	@Override
	protected List<Component> about(ItemStack stack) {
		List<Component> lines = new ArrayList<>();
		DragonGear gear = DragonGear.of(stack);
		DragonEssence essence = DragonEssence.of(stack);
		if (gear.scales() > 0) {
			lines.add(Component.translatable("livingseasons.dragon_armor.scales", DragonArmorClient.roman(gear.scales())).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		if (gear.wings()) {
			lines.add(Component.translatable(gear.shards() > 0 ? "livingseasons.dragon_armor.wings.shards" : "livingseasons.dragon_armor.wings", DragonArmorClient.roman(gear.shards())).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		boolean armor = DragonGear.slot(stack) != null;
		for (DragonKind k : essence.kinds()) {
			lines.add(DragonArmorClient.name(k).append(armor ? "" : " " + DragonArmorClient.roman(essence.level(k))).withColor(EssenceLook.color(k)));
		}
		if (Tempering.steps(stack) > 0) {
			lines.addFirst(Component.translatable("livingseasons.temper", Tempering.steps(stack)).withStyle(ChatFormatting.GOLD));
		}
		if (essence.elder()) {
			lines.add(Component.translatable("livingseasons.essence.elder").withStyle(ChatFormatting.GOLD));
		}
		if (lines.isEmpty()) {
			lines.add(plain("Nothing from dragons on it yet"));
		}
		return lines;
	}

	// --- Building ---

	private static int socketX(DragonKind kind) {
		return MIDDLE - 1 + Math.round(ARCH * Mth.cos((180 + 30 * kind.ordinal()) * Mth.DEG_TO_RAD));
	}

	private static int socketY(DragonKind kind) {
		return ARCH_Y + Math.round(ARCH * Mth.sin((180 + 30 * kind.ordinal()) * Mth.DEG_TO_RAD));
	}

	@Override
	protected void build() {
		help(82, 18, gold("How the dragon forge works"),
			text("Armor climbs step by step: scales of the Ender Dragon I to III, then a scale of each of the seven kinds, then those of the elder dragon."),
			text("The dragons you raise give scales when they are grown. Brush yours now and then for more."),
			text("Split scales into shards and grind them to dust at the mill. Dust goes into tools and weapons, each kind up to III. All seven of them open the scales of the elder dragon."),
			plain("Everything is held by " + new ItemStack(DragonArmor.glue()).getHoverName().getString() + ", which you find by exploring the End."));
		addRenderableWidget(new MillButton());
		prices = List.of();
		if (mill) {
			buildMill();
			return;
		}
		if (slot < 0) {
			return;
		}
		for (DragonKind k : DragonKind.values()) {
			addRenderableWidget(new Socket(k));
		}
		addRenderableWidget(new ElderSocket());
		if (Tempering.netherite(gear())) {
			addRenderableWidget(new TemperSocket());
		}
		if (isArmor()) {
			boolean chest = DragonGear.slot(gear()) == EquipmentSlot.CHEST;
			Work[] tabs = chest ? new Work[]{Work.SCALES, Work.WINGS, Work.SHARDS} : new Work[]{Work.SCALES};
			for (int i = 0; i < tabs.length; i++) {
				addRenderableWidget(new TabButton(tabs[i], MIDDLE - 1 - tabs.length * 22 + i * 44));
			}
		}
		int next = work.next(gear(), kind);
		boolean dusted = work == Work.INFUSE && DragonEssence.of(gear()).has(kind) && !DragonEssence.of(gear()).elder();
		if (next > 0) {
			boolean possible = missing(next) == null;
			if (possible) {
				prices = prices(Dragoncraft.price(step(next), work, data()), next);
				priceHints(prices);
			}
			boolean affordable = creative() || prices.stream().allMatch(p -> p.color() == GREEN);
			addRenderableWidget(new ForgeButton(next, dusted ? 74 : SHEET_W, possible && affordable));
		}
		if (dusted) {
			addRenderableWidget(new ScrapeButton(next > 0 ? SHEET + 77 : SHEET + 38));
		}
	}

	private List<Price> prices(DragonConfig.Step price, int next) {
		List<Price> out = new ArrayList<>();
		if (work == Work.TEMPER) {
			Tempering.cost(next, DragonGear.slot(gear()), forge.stepCost()).forEach(c -> add(out, c.item(), c.count()));
		}
		add(out, DragonArmor.part(work, kind), price.parts());
		add(out, DragonArmor.glue(), price.glue());
		if (price.xp() > 0) {
			int have = minecraft.player.experienceLevel;
			out.add(new Price(new ItemStack(Items.EXPERIENCE_BOTTLE), price.xp(), have >= price.xp() || creative() ? GREEN : RED, List.of(gold("Experience levels"),
				text("Takes " + price.xp() + ", you have " + have + "."), plain("Your Dragoncraft level makes this cheaper."))));
		}
		return out;
	}

	private void add(List<Price> out, Item item, int n) {
		if (n > 0) {
			int have = count(item);
			out.add(new Price(new ItemStack(item), n, have >= n || creative() ? GREEN : RED, List.of(gold(new ItemStack(item).getHoverName().getString()), text("Takes " + n + ", you have " + have + "."))));
		}
	}

	/** The mill has a row for the Ender Dragon and one for each kind: scales on the left, then shards, then dust. */
	private void buildMill() {
		for (int i = 0; i <= DragonKind.values().length; i++) {
			DragonKind k = i == 0 ? null : DragonKind.of(i - 1);
			int y = MILL_Y + i * MILL_ROW;
			addRenderableWidget(new ArrowButton(Work.SPLIT, k, 140, y + 3));
			if (k != null) {
				addRenderableWidget(new ArrowButton(Work.GRIND, k, 191, y + 3));
			}
		}
	}

	// --- Drawing ---

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		if (mill) {
			paintMill(g);
			return;
		}
		int frame = (int) (Util.getMillis() / 110 % 8);
		ClientCompat.blit(g, FIRE, 107, 168, 0, frame * 40, 134, 40, 256, 320);
		centered(g, Component.literal("Dragon Forge").withStyle(HEADING), MIDDLE, 20, EMBER);
		if (slot < 0) {
			wrapped(g, Component.literal("Bring armor, a tool or a weapon to the anvil."), MIDDLE, 70, 92, PALE);
			return;
		}
		DragonEssence essence = DragonEssence.of(gear());
		for (DragonKind k : DragonKind.values()) {
			if (essence.has(k)) {
				beam(g, socketX(k), socketY(k), EssenceLook.color(k), k.ordinal());
			}
		}
		if (essence.elder()) {
			beam(g, MIDDLE - 1, ELDER_Y - 8, EssenceLook.elder(0), 3);
		}
		large(g, gear(), MIDDLE - 1, ANVIL_Y);
		Component name = isArmor() ? null : DragonArmorClient.blend(essence);
		if (name != null) {
			g.fill(MIDDLE - 58, TABS_Y - 1, MIDDLE + 56, TABS_Y + 17, 0xC8120E18);
			centered(g, name.copy().withStyle(HEADING), MIDDLE - 1, TABS_Y + 2, EMBER);
		}
		paintSheet(g);
	}

	/** Sparks that run from a socket to the gear. */
	private static void beam(GuiGraphicsExtractor g, int x, int y, int color, int late) {
		float run = (Util.getMillis() + late * 170) % 900 / 900f;
		for (int i = 0; i < 6; i++) {
			float t = (i + run) / 6f;
			int px = Math.round(Mth.lerp(0.2f + t * 0.55f, x, MIDDLE - 1));
			int py = Math.round(Mth.lerp(0.2f + t * 0.55f, y, ANVIL_Y));
			int alpha = Math.round(255 * Mth.sin(t * Mth.PI));
			g.fill(px - 1, py - 1, px + 1, py + 1, ARGB.color(alpha, ARGB.linearLerp(0.25f, color, 0xFFFFFFFF)));
		}
	}

	private void paintSheet(GuiGraphicsExtractor g) {
		int next = work.next(gear(), kind);
		int end = switch (work) {
			case ELEMENT -> paintElement(g);
			case ELDER -> paintElder(g);
			case TEMPER -> paintTemper(g, next);
			case INFUSE, SCRAPE -> paintDust(g, next);
			default -> paintLevels(g);
		};
		if (next == 0) {
			String done = switch (work) {
				case WINGS -> "The wings are part of it";
				case ELEMENT -> "Its scale is on here";
				case ELDER -> "Nothing beats this";
				default -> "Nothing left to add";
			};
			centered(g, Component.literal(done), SHEET + SHEET_W / 2, PRICE_Y + 22, GOLD_INK);
			return;
		}
		String no = missing(next);
		if (no != null) {
			wrapped(g, Component.literal(no), SHEET + SHEET_W / 2, PRICE_Y + 18, SHEET_W, RED);
			return;
		}
		prices(g, prices);
	}

	/** The three levels of what comes from the Ender Dragon. */
	private int paintLevels(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.dragon_forge.tab." + key(work)).getString());
		DragonGear gear = DragonGear.of(gear());
		int most = work == Work.WINGS ? 1 : DragonGear.MAX;
		int done = work == Work.SCALES ? gear.scales() : work == Work.WINGS ? gear.wings() ? 1 : 0 : gear.shards();
		int y = 46;
		for (int i = 1; i <= DragonGear.MAX; i++) {
			// Wings come in one step but can do three things.
			int step = Math.min(i, most);
			boolean has = step <= done;
			boolean chosen = step == done + 1;
			List<FormattedCharSequence> lines = font.split(line(i), SHEET_W - 18);
			int h = Math.max(1, lines.size()) * 10 + 4;
			if (chosen) {
				g.fill(SHEET - 2, y - 2, SHEET + SHEET_W + 2, y + h - 2, 0x40F6D676);
			}
			step(g, SHEET, y, 13, 11, has, chosen);
			if (most > 1) {
				centered(g, Component.literal(DragonArmorClient.roman(i)), SHEET + 7, y + 2, has ? INK : chosen ? BLUE : FADED);
			}
			for (int l = 0; l < lines.size(); l++) {
				g.text(font, lines.get(l), SHEET + 18, y + 2 + l * 10, has ? GOLD_INK : chosen ? INK : FADED, false);
			}
			y += h + 2;
		}
		return y;
	}

	private Component line(int i) {
		return switch (work) {
			case WINGS -> Component.translatable("livingseasons.dragon_armor.wings." + i);
			case SHARDS -> Component.translatable("livingseasons.dragon_armor.shards." + i, DragonConfig.INSTANCE.guard[i]);
			default -> DragonArmorClient.perk(DragonGear.slot(gear()), i);
		};
	}

	private int paintElement(GuiGraphicsExtractor g) {
		title(g, new ItemStack(DragonArmor.SCALES.get(kind)).getHoverName().getString());
		boolean has = DragonEssence.of(gear()).has(kind);
		int y = lines(g, Component.translatable("livingseasons.essence.guard." + kind.getSerializedName(), percent(kind)), SHEET, 47, has ? GOLD_INK : INK);
		y = lines(g, Component.literal("1% less from anything else"), SHEET, y + 2, has ? GOLD_INK : INK);
		int worn = DragonEssence.worn(minecraft.player, kind);
		y += 5;
		// Four marks: on how many pieces that are worn it is.
		for (int i = 0; i < 4; i++) {
			step(g, SHEET + i * 11, y, 9, 9, i < worn, false);
		}
		g.text(font, "all four:", SHEET + 48, y + 1, FADED, false);
		return lines(g, Component.translatable("livingseasons.essence.whole." + kind.getSerializedName()), SHEET, y + 13, worn == 4 ? GOLD_INK : INK);
	}

	/** How much less harm a piece lets through of what its kind guards against, as in DragonElements. */
	private static int percent(DragonKind kind) {
		return switch (kind) {
			case VOID -> 10;
			case SUN -> 15;
			case EMBER, BLOOM -> 20;
			case FROST, SOUL, TIDE -> 25;
		};
	}

	private int paintElder(GuiGraphicsExtractor g) {
		title(g, "Elder Scales");
		DragonEssence essence = DragonEssence.of(gear());
		int color = essence.elder() ? GOLD_INK : INK;
		int y = 47;
		for (String use : isArmor() ? List.of("elder.1", "elder.2") : DragonTools.elderUses(gear())) {
			y = lines(g, Component.translatable("livingseasons.essence." + use), SHEET, y, color) + 4;
		}
		y++;
		for (DragonKind k : DragonKind.values()) {
			boolean there = isArmor() ? essence.has(k) : essence.level(k) == DragonEssence.MAX;
			step(g, SHEET + 21 + k.ordinal() * 11, y, 9, 9, there, false);
			if (there) {
				g.fill(SHEET + 23 + k.ordinal() * 11, y + 2, SHEET + 28 + k.ordinal() * 11, y + 7, EssenceLook.color(k));
			}
		}
		return y + 12;
	}

	/** What the next step brings, and which boss it asks for. */
	private int paintTemper(GuiGraphicsExtractor g, int next) {
		title(g, "Step +" + next);
		int worn = Tempering.worn(minecraft.player);
		int y = lines(g, Component.translatable("livingseasons.temper.set", less(worn)), SHEET, 47, INK);
		y = lines(g, Component.translatable("livingseasons.temper.about", less(worn + 1)), SHEET, y + 3, FADED);
		int left = Tempering.LOOK - (next - 1) % Tempering.LOOK;
		y = lines(g, left == 1 ? Component.translatable("livingseasons.temper.look.now") : Component.translatable("livingseasons.temper.look", next - 1 + left), SHEET, y + 3, left == 1 ? GOLD_INK : BLUE);
		return lines(g, Component.translatable("livingseasons.temper.boss", Tempering.boss(DragonGear.slot(gear())).title()), SHEET, y + 3, INK);
	}

	private String less(int steps) {
		return String.format(Locale.ROOT, "%.1f", 100 - 100 * Tempering.through(steps, forge.guardPerStep()));
	}

	private int paintDust(GuiGraphicsExtractor g, int next) {
		title(g, new ItemStack(DragonArmor.DUSTS.get(kind)).getHoverName().getString());
		int level = DragonEssence.of(gear()).level(kind);
		for (int i = 1; i <= DragonEssence.MAX; i++) {
			int x = SHEET + 32 + (i - 1) * 19;
			step(g, x, 46, 16, 12, i <= level, i == next);
			centered(g, Component.literal(DragonArmorClient.roman(i)), x + 8, 48, i <= level ? INK : i == next ? BLUE : FADED);
		}
		int y = 64;
		for (String use : DragonTools.uses(gear(), kind)) {
			y = lines(g, Component.translatable("livingseasons.essence." + use), SHEET, y, level > 0 ? GOLD_INK : INK) + 3;
		}
		if (DragonTools.isWeapon(gear()) && DragonEssence.of(gear()).size() > 1) {
			y = lines(g, Component.translatable("livingseasons.essence.burst"), SHEET, y, GOLD_INK);
		} else if (DragonArmor.others(gear(), kind) == 1) {
			y = lines(g, Component.translatable("livingseasons.essence.fusion", Component.translatable("livingseasons.essence.fusion." + DragonEssence.of(gear()).with(kind, 1).fusion())), SHEET, y, BLUE);
		}
		return y;
	}

	private void paintMill(GuiGraphicsExtractor g) {
		centered(g, Component.literal("Dragon Mill").withStyle(HEADING), MIDDLE, 20, EMBER);
		for (int i = 0; i <= DragonKind.values().length; i++) {
			DragonKind k = i == 0 ? null : DragonKind.of(i - 1);
			int y = MILL_Y + i * MILL_ROW;
			g.fill(108, y, 241, y + 18, 0xC8120E18);
			g.fill(108, y, 110, y + 18, k == null ? 0xFFB060E8 : EssenceLook.color(k));
			heap(g, k == null ? DragonArmor.SCALE : DragonArmor.SCALES.get(k), 114, y + 1);
			heap(g, k == null ? DragonArmor.SHARD : DragonArmor.SHARDS.get(k), 167, y + 1);
			if (k != null) {
				heap(g, DragonArmor.DUSTS.get(k), 218, y + 1);
			}
		}
		title(g, "Mill");
		int y = lines(g, Component.literal("A scale gives " + forge.shardsPerScale() + " shards."), SHEET, 47, INK);
		y = lines(g, Component.literal("A shard gives " + forge.dustPerShard() + " dust."), SHEET, y, INK);
		y = lines(g, Component.literal("Hold shift to turn all of it."), SHEET, y + 6, FADED) + 8;
		for (Work w : new Work[]{Work.SPLIT, Work.GRIND}) {
			DragonConfig.Step step = forge.step(w, 1, 0);
			if (!open(step)) {
				y = lines(g, Component.literal((w == Work.SPLIT ? "Splitting" : "Grinding") + " needs Dragoncraft " + step.level()), SHEET, y, RED) + 4;
			}
		}
		lines(g, Component.literal("Shards of the Ender Dragon go on wings. Dust goes into tools and weapons."), SHEET, y, FADED);
	}

	private void heap(GuiGraphicsExtractor g, Item item, int x, int y) {
		int have = count(item);
		ItemStack one = new ItemStack(item);
		g.item(one, x, y);
		if (have == 0) {
			g.fill(x, y, x + 16, y + 16, 0xB0120E18);
		} else {
			g.itemDecorations(font, one, x, y, String.valueOf(have));
		}
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		long since = Util.getMillis() - flashed;
		if (since < 800 && !mill) {
			// The hearth flares up.
			push(g);
			float left = 1 - since / 800f;
			g.fill(108, 32, 241, 207, ARGB.color((int) (150 * left * left), 0xFFFFD890));
			for (int i = 0; i < 26; i++) {
				float a = i * 2.4f;
				float far = (0.35f + i % 5 * 0.16f) * since / 9f;
				int x = MIDDLE - 1 + Math.round(Mth.cos(a) * Math.min(far, 62));
				int y = ANVIL_Y + Math.round(Mth.sin(a) * Math.min(far, 62));
				g.fill(x, y, x + 2, y + 2, ARGB.color((int) (255 * left), kind == null ? 0xFFE0A0FF : EssenceLook.color(kind)));
			}
			g.pose().popMatrix();
		}
		super.drawFront(g, mouseX, mouseY);
	}

	private static String key(Work work) {
		return work.name().toLowerCase(Locale.ROOT);
	}

	// --- Buttons ---

	private void choose(Work work, @Nullable DragonKind kind) {
		this.work = work;
		this.kind = kind;
		scraping = false;
		rebuildWidgets();
	}

	/** One of the seven kinds, as a scale for armor or as dust for tools. */
	private final class Socket extends WorkButton {
		private final DragonKind which;
		private final Item item;
		private final int level;
		private final boolean ready;

		Socket(DragonKind which) {
			super(socketX(which) - 12, socketY(which) - 12, 24, 24, DragonArmorClient.name(which));
			this.which = which;
			this.item = (isArmor() ? DragonArmor.SCALES : DragonArmor.DUSTS).get(which);
			this.level = DragonEssence.of(gear()).level(which);
			this.ready = level > 0 || (isArmor() ? Work.ELEMENT : Work.INFUSE).ready(gear(), which);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			choose(isArmor() ? Work.ELEMENT : Work.INFUSE, which);
		}

		@Override
		protected List<Component> lines() {
			int have = count(item);
			List<Component> lines = new ArrayList<>();
			lines.add(new ItemStack(item).getHoverName().copy().append(level > 0 && !isArmor() ? " " + DragonArmorClient.roman(level) : "").withColor(EssenceLook.color(which)));
			lines.add(level > 0 ? gold(isArmor() ? "It is on here" : "It is in here") : have > 0 ? text("You have " + have) : plain("You have none"));
			return lines;
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			boolean chosen = which == kind;
			part(g, left, top, level > 0 ? 26 : 0, 28, 24, 24);
			g.item(new ItemStack(item), left + 4, top + 4);
			if (level == 0) {
				// Asleep until it is forged in.
				g.fill(left + 4, top + 4, left + 20, top + 20, ready ? 0x70181320 : 0xB8181320);
				if (count(item) > 0 && ready) {
					g.fill(left + 17, top + 2, left + 22, top + 7, 0xFF2C4418);
					g.fill(left + 18, top + 3, left + 21, top + 6, 0xFF8CC84C);
				}
			}
			if (chosen || lit()) {
				part(g, left - 2, top - 2, 52, 28, 28, 28, chosen ? 0xFF000000 | EssenceLook.color(which) : 0x90FFFFFF);
			}
			if (!isArmor() && level > 0) {
				for (int i = 0; i < DragonEssence.MAX; i++) {
					g.fill(left + 5 + i * 5, top + 21, left + 9 + i * 5, top + 25, 0xFF140C1C);
					g.fill(left + 6 + i * 5, top + 22, left + 8 + i * 5, top + 24, i < level ? EssenceLook.color(which) : 0xFF4A4458);
				}
			}
		}
	}

	private final class ElderSocket extends WorkButton {
		private final boolean has;
		private final boolean ready;

		ElderSocket() {
			super(MIDDLE - 17, ELDER_Y - 16, 32, 32, Component.literal("Elder Scales"));
			this.has = DragonEssence.of(gear()).elder();
			this.ready = has || Work.ELDER.ready(gear(), null);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			choose(Work.ELDER, null);
		}

		@Override
		protected List<Component> lines() {
			int have = count(DragonArmor.ELDER_SCALE);
			return List.of(gold("Elder Scales"), has ? gold("They are on here") : have > 0 ? text("You have " + have) : plain("From the elder dragon, for its friends"));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			part(g, left, top, has ? 34 : 0, 58, 32, 32);
			g.item(new ItemStack(DragonArmor.ELDER_SCALE), left + 8, top + 8);
			if (!ready) {
				g.fill(left + 8, top + 8, left + 24, top + 24, 0x90140F1A);
				bookPart(g, left + 12, top + 11, 74, 54, 9, 10);
			} else if (!has) {
				g.fill(left + 8, top + 8, left + 24, top + 24, 0x20140F1A);
			}
			if (work == Work.ELDER || lit()) {
				part(g, left - 2, top - 2, 68, 58, 36, 36, work == Work.ELDER ? EssenceLook.elder(0) : 0x90FFFFFF);
			}
		}
	}

	/** The steps of netherite armor, beside the fire. */
	private final class TemperSocket extends WorkButton {
		private final int steps = Tempering.steps(gear());

		TemperSocket() {
			super(MIDDLE + 29, ELDER_Y - 12, 24, 24, Component.translatable("livingseasons.dragon_forge.temper"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			choose(Work.TEMPER, null);
		}

		@Override
		protected List<Component> lines() {
			int have = count(DragonArmor.BATTLE_SCRAP);
			return List.of(getMessage().copy().withStyle(ChatFormatting.GOLD), Component.translatable("livingseasons.dragon_forge.temper.about").withStyle(ChatFormatting.WHITE),
				have > 0 ? text("You have " + have + " battle scrap") : plain("You have no battle scrap"));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			part(g, left, top, steps > 0 ? 26 : 0, 28, 24, 24);
			g.item(new ItemStack(DragonArmor.BATTLE_SCRAP), left + 4, top + 4);
			if (steps > 0) {
				centered(g, Component.literal("+" + steps), left + 12, top + 25, EMBER);
			}
			if (work == Work.TEMPER || lit()) {
				part(g, left - 2, top - 2, 52, 28, 28, 28, work == Work.TEMPER ? EMBER : 0x90FFFFFF);
			}
		}
	}

	/** What comes from the Ender Dragon: scales, wings and shards. */
	private final class TabButton extends WorkButton {
		private final Work which;

		TabButton(Work which, int x) {
			super(x, TABS_Y, 43, 18, Component.translatable("livingseasons.dragon_forge.tab." + key(which)));
			this.which = which;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			choose(which, null);
		}

		@Override
		protected List<Component> lines() {
			return List.of(Component.translatable("livingseasons.dragon_forge." + key(which)).withStyle(ChatFormatting.GOLD),
				Component.translatable("livingseasons.dragon_forge." + key(which) + ".about").withStyle(ChatFormatting.WHITE));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			plate(g, work == which);
		}
	}

	private final class MillButton extends WorkButton {
		MillButton() {
			super(15, 184, 80, 18, Component.literal("Mill"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			mill = !mill;
			rebuildWidgets();
		}

		@Override
		protected List<Component> lines() {
			return List.of(gold("The mill"), text("Splits scales into shards, and grinds shards to dust."));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			plate(g, mill);
		}
	}

	private final class ArrowButton extends WorkButton {
		private final Work which;
		private final @Nullable DragonKind of;

		ArrowButton(Work which, @Nullable DragonKind of, int x, int y) {
			super(x, y, 20, 14, Component.translatable("livingseasons.dragon_forge.do." + key(which)));
			this.which = which;
			this.of = of;
			this.active = open(forge.step(which, 1, 0)) && (creative() || count(DragonArmor.part(which, of)) > 0);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ClientPlayNetworking.send(new DragonPayloads.Graft(forge.forge(), which, of, 0, input.hasShiftDown() ? 64 : 1));
		}

		@Override
		protected List<Component> lines() {
			Item from = DragonArmor.part(which, of);
			return List.of(getMessage().copy().withStyle(ChatFormatting.GOLD), text(which == Work.SPLIT ? "1 scale gives " + forge.shardsPerScale() + " shards." : "1 shard gives " + forge.dustPerShard() + " dust."),
				plain("You have " + count(from) + ". Hold shift for all of it."));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			part(g, left, top, !active ? 44 : lit() ? 22 : 0, 138, 20, 14);
		}
	}

	private final class ForgeButton extends WorkButton {
		private final int level;

		ForgeButton(int level, int w, boolean possible) {
			super(SHEET, BUTTON_Y, w, 18, Component.translatable("livingseasons.dragon_forge.do." + key(work), work == Work.ELEMENT ? DragonArmorClient.name(kind) : work == Work.TEMPER ? String.valueOf(level) : DragonArmorClient.roman(level)));
			this.level = level;
			this.active = possible;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ClientPlayNetworking.send(new DragonPayloads.Graft(forge.forge(), work, kind, slot, level));
			active = false; // until the server answers
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			flat(g);
		}
	}

	/** Takes a second click, because the dust is gone then. */
	private final class ScrapeButton extends WorkButton {
		ScrapeButton(int x) {
			super(x, BUTTON_Y, 41, 18, Component.literal(scraping ? "Sure?" : "Scrape"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (scraping) {
				ClientPlayNetworking.send(new DragonPayloads.Graft(forge.forge(), Work.SCRAPE, kind, slot, DragonEssence.of(gear()).level(kind)));
			}
			scraping = !scraping;
			rebuildWidgets();
		}

		@Override
		protected List<Component> lines() {
			return List.of(gold("Scrape it off"), text("Takes this dragon out of the blade again."), Component.literal(scraping ? "Click again. Nothing comes back." : "Nothing comes back.").withStyle(ChatFormatting.RED));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			danger(g, scraping);
		}
	}
}
