package net.livingseasons.client.dragonarmor;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Runes;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonPayloads;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.dragonarmor.Work;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The book of the dragon forge. The left page holds your armor and the four things the craft teaches, the right page what
 * the chosen work does for the chosen piece and what it takes. The colors are those of the skills book: gold is done, blue is
 * your choice, green is there, red is missing and faded is still locked.
 */
public class DragonForgeScreen extends DrawnScreen {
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

	private static final int BOOK_W = 400;
	private static final int BOOK_H = 228;
	private static final int LEFT = 20;
	private static final int RIGHT = 217;
	private static final int PAGE_W = 162;
	private static final int GEAR_Y = 44;
	private static final int GEAR_COLUMNS = 6;
	private static final int GEAR_SHOWN = 12;
	private static final int CRAFT_Y = 106;
	private static final int WORKS_Y = 38;
	private static final int LINES_Y = 72;
	private static final int PRICE_Y = 152;
	private static final int BUTTON_Y = 180;

	private final DragonPayloads.Open forge;
	private final List<Hint> hints = new ArrayList<>();
	private int slot = -1;
	private Work work = Work.SCALES;
	private int seen;
	private long flashed;
	private float scale = 1f;
	private int originX;
	private int originY;

	private record Hint(int x, int y, int w, int h, List<Component> lines) {
	}

	public DragonForgeScreen(DragonPayloads.Open forge) {
		super(Component.translatable("block.livingseasons.dragon_forge"));
		this.forge = forge;
	}

	void flash(Work done) {
		if (done != Work.SPLIT) {
			flashed = Util.getMillis();
		}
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

	private boolean isChest() {
		return DragonGear.slot(gear()) == EquipmentSlot.CHEST;
	}

	private int count(net.minecraft.world.item.Item item) {
		return Runes.count(inventory(), DragonArmor.plain(item));
	}

	private boolean open(Work work, int level) {
		return creative() || Dragoncraft.open(data(), forge.step(work, level));
	}

	private boolean affordable(DragonConfig.Step price, Work work) {
		return creative() || count(DragonArmor.part(work)) >= price.parts() && count(DragonArmor.glue()) >= price.glue() && minecraft.player.experienceLevel >= price.xp();
	}

	/** How far the chosen kind of work has come on the chosen piece. */
	private int done() {
		DragonGear g = DragonGear.of(gear());
		return switch (work) {
			case SCALES -> g.scales();
			case WINGS -> g.wings() ? 1 : 0;
			case SHARDS -> g.shards();
			case SPLIT -> 0;
		};
	}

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
		// What is worn first, from head to feet, then the rest.
		for (int i = inventory().getContainerSize() - 1; i >= 0; i--) {
			if (i >= Inventory.INVENTORY_SIZE && DragonGear.slot(inventory().getItem(i)) != null) {
				slots.add(i);
			}
		}
		slots.sort(java.util.Comparator.comparing((Integer i) -> DragonGear.slot(inventory().getItem(i))).reversed());
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (DragonGear.slot(inventory().getItem(i)) != null) {
				slots.add(i);
			}
		}
		if (!slots.contains(slot)) {
			int hand = inventory().getSelectedSlot();
			slot = slots.contains(hand) ? hand : slots.isEmpty() ? -1 : slots.getFirst();
			work = Work.SCALES;
		}
		for (int i = 0; i < Math.min(slots.size(), GEAR_SHOWN); i++) {
			addRenderableWidget(new GearButton(slots.get(i), LEFT + 1 + i % GEAR_COLUMNS * 27, GEAR_Y + i / GEAR_COLUMNS * 27));
		}
		Work[] craft = {Work.SCALES, Work.SPLIT, Work.WINGS, Work.SHARDS};
		for (int i = 0; i < craft.length; i++) {
			hints.add(new Hint(LEFT, CRAFT_Y + i * 22, craft[i] == Work.SPLIT ? 116 : PAGE_W, 21, List.of(
				Component.translatable("livingseasons.dragon_forge." + key(craft[i])).withStyle(ChatFormatting.GOLD),
				Component.translatable("livingseasons.dragon_forge." + key(craft[i]) + ".about", forge.shardsPerScale()).withStyle(ChatFormatting.WHITE))));
		}
		addRenderableWidget(new SplitButton());
		hints.add(new Hint(LEFT + 2, 21, 13, 13, List.of(gold("How dragon armor works"),
			text("Defeat the Ender Dragon for scales. Now and then it leaves its wings. Living dragons lose a scale once in a while."),
			text("Your armor keeps its runes and its name, and diamond can still become netherite."),
			text("Everything is held by " + new ItemStack(DragonArmor.glue()).getHoverName().getString() + ", which you find by exploring the End."),
			plain("All four pieces with scales shrug off dragon's breath, and roar when you are in danger."))));
		if (slot >= 0) {
			if (!isChest()) {
				work = Work.SCALES;
			}
			Work[] works = isChest() ? new Work[]{Work.SCALES, Work.WINGS, Work.SHARDS} : new Work[]{Work.SCALES};
			for (int i = 0; i < works.length; i++) {
				addRenderableWidget(new WorkButton(works[i], RIGHT + i * 55));
			}
			int next = work.next(gear());
			if (next > 0) {
				DragonConfig.Step price = Dragoncraft.price(forge.step(work, next), work, data());
				addPriceHints(price);
				addRenderableWidget(new GraftButton(next, price));
			}
		}
		addRenderableWidget(new CloseRibbon());
	}

	private static String key(Work work) {
		return work.name().toLowerCase(java.util.Locale.ROOT);
	}

	private void addPriceHints(DragonConfig.Step price) {
		int i = 0;
		for (Object[] p : new Object[][]{{DragonArmor.part(work), price.parts()}, {DragonArmor.glue(), price.glue()}}) {
			net.minecraft.world.item.Item item = (net.minecraft.world.item.Item) p[0];
			if ((int) p[1] > 0) {
				hints.add(new Hint(RIGHT + i++ * 41, PRICE_Y, 40, 20, List.of(gold(new ItemStack(item).getHoverName().getString()), text("Takes " + p[1] + ", you have " + count(item) + "."))));
			}
		}
		if (price.xp() > 0) {
			hints.add(new Hint(RIGHT + i * 41, PRICE_Y, 40, 20, List.of(gold("Experience levels"), text("Takes " + price.xp() + ", you have " + minecraft.player.experienceLevel + "."),
				plain("Your Dragoncraft level makes this cheaper."))));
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
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		push(g);
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, BOOK_W, BOOK_H, 512, 256);
		centered(g, Component.literal("Dragon Forge").withStyle(HEADING), LEFT + PAGE_W / 2, 23, RED);
		part(g, LEFT + 1, 33, 0, 160, 160, 7);
		part(g, LEFT + 2, 20, 36, 134, 13, 13);
		g.text(font, "?", LEFT + 6, 23, INK, false);
		drawCraft(g);
		if (slot < 0) {
			wrapped(g, Component.literal("Bring armor to put dragon scales on."), LEFT + PAGE_W / 2, 60, PAGE_W - 20, FADED);
		} else {
			drawRight(g);
		}
		g.pose().popMatrix();
	}

	/** The four things the craft teaches, in the order they are learned. */
	private void drawCraft(GuiGraphicsExtractor g) {
		Work[] craft = {Work.SCALES, Work.SPLIT, Work.WINGS, Work.SHARDS};
		for (int i = 0; i < craft.length; i++) {
			int y = CRAFT_Y + i * 22;
			boolean open = open(craft[i], 1);
			g.fill(LEFT, y, LEFT + (craft[i] == Work.SPLIT ? 116 : PAGE_W), y + 20, 0x24785020);
			g.item(new ItemStack(craft[i] == Work.SPLIT ? DragonArmor.SHARD : craft[i] == Work.SHARDS ? DragonArmor.SHARD : DragonArmor.part(craft[i])), LEFT + 3, y + 2);
			if (!open) {
				g.fill(LEFT + 3, y + 2, LEFT + 19, y + 18, VEIL);
			}
			g.text(font, Component.translatable("livingseasons.dragon_forge." + key(craft[i])), LEFT + 24, y + 6, open ? INK : FADED, false);
			int right = LEFT + (craft[i] == Work.SPLIT ? 116 : PAGE_W) - 4;
			if (!open) {
				String level = String.valueOf(forge.step(craft[i], 1).level());
				g.text(font, level, right - font.width(level), y + 6, RED, false);
				part(g, right - font.width(level) - 12, y + 5, 74, 54, 9, 10);
			} else if (craft[i] != Work.SPLIT) {
				part(g, right - 9, y + 5, 84, 54, 9, 9);
			}
		}
	}

	private void drawRight(GuiGraphicsExtractor g) {
		ItemStack gear = gear();
		String name = gear.getHoverName().getString();
		Component fancy = Component.literal(name).withStyle(HEADING);
		boolean fits = font.width(fancy) <= 144 && name.chars().allMatch(c -> c < 127);
		g.text(font, fits ? fancy : Component.literal(font.plainSubstrByWidth(name, 144)), RIGHT, 21, INK, false);

		int done = done();
		int most = work == Work.WINGS ? 1 : DragonGear.MAX;
		int next = work.next(gear);
		int y = LINES_Y;
		for (int i = 1; i <= DragonGear.MAX; i++) {
			// Wings come in one step but can do three things.
			int step = Math.min(i, most);
			boolean has = step <= done;
			boolean chosen = step == done + 1;
			if (chosen) {
				g.fill(RIGHT, y - 2, RIGHT + PAGE_W, y + 21, 0x40F6D676);
			}
			g.fill(RIGHT + 2, y + 4, RIGHT + 13, y + 15, has ? 0xFF805416 : chosen ? BLUE : TROUGH_EDGE);
			g.fill(RIGHT + 3, y + 5, RIGHT + 12, y + 14, has ? GOLD : chosen ? 0xFFC8D4E4 : TROUGH);
			if (has) {
				g.fill(RIGHT + 3, y + 5, RIGHT + 12, y + 6, GOLD_LIGHT);
			}
			if (most > 1) {
				centered(g, Component.literal(DragonArmorClient.roman(i)), RIGHT + 8, y + 6, has ? INK : chosen ? BLUE : FADED);
			}
			List<FormattedCharSequence> lines = font.split(line(i), PAGE_W - 20);
			int ty = lines.size() > 1 ? y : y + 5;
			for (FormattedCharSequence line : lines.subList(0, Math.min(2, lines.size()))) {
				g.text(font, line, RIGHT + 18, ty, has ? GOLD_INK : chosen ? INK : FADED, false);
				ty += 10;
			}
			y += 25;
		}
		if (next == 0) {
			centered(g, Component.literal(work == Work.WINGS ? "The wings are part of it" : "Nothing left to add"), RIGHT + PAGE_W / 2, PRICE_Y + 6, GOLD_INK);
			return;
		}
		String no = !work.ready(gear) ? work == Work.WINGS ? "Needs dragon scales first" : "Needs dragon wings first"
			: !open(work, next) ? "Needs Dragoncraft level " + forge.step(work, next).level() : null;
		if (no != null) {
			centered(g, Component.literal(no), RIGHT + PAGE_W / 2, PRICE_Y + 6, RED);
			return;
		}
		DragonConfig.Step price = Dragoncraft.price(forge.step(work, next), work, data());
		int i = 0;
		price(g, i++, new ItemStack(DragonArmor.part(work)), price.parts(), count(DragonArmor.part(work)));
		if (price.glue() > 0) {
			price(g, i++, new ItemStack(DragonArmor.glue()), price.glue(), count(DragonArmor.glue()));
		}
		if (price.xp() > 0) {
			price(g, i, new ItemStack(Items.EXPERIENCE_BOTTLE), price.xp(), minecraft.player.experienceLevel);
		}
	}

	private Component line(int i) {
		return switch (work) {
			case WINGS, SPLIT -> Component.translatable("livingseasons.dragon_armor.wings." + i);
			case SHARDS -> Component.translatable("livingseasons.dragon_armor.shards." + i, DragonConfig.INSTANCE.guard[i]);
			case SCALES -> DragonArmorClient.perk(DragonGear.slot(gear()), i);
		};
	}

	private void price(GuiGraphicsExtractor g, int i, ItemStack icon, int n, int have) {
		int x = RIGHT + i * 41;
		g.fill(x, PRICE_Y, x + 39, PRICE_Y + 20, 0x24785020);
		g.item(icon, x + 2, PRICE_Y + 2);
		g.text(font, String.valueOf(n), x + 21, PRICE_Y + 6, have >= n || creative() ? GREEN : RED, false);
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		long since = Util.getMillis() - flashed;
		int done = work == Work.WINGS ? 1 : done();
		if (since < 700 && slot >= 0 && done > 0) {
			push(g);
			int alpha = (int) (200 * (1 - since / 700f));
			g.fill(RIGHT, LINES_Y - 2 + (done - 1) * 25, RIGHT + PAGE_W, LINES_Y + 21 + (work == Work.WINGS ? 2 : done - 1) * 25, alpha << 24 | 0xFFF0C0);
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
				if (!b.lines().isEmpty()) {
					tooltip(g, b.lines(), b.isHovered() ? mouseX : b.getX(), b.isHovered() ? mouseY : b.getY());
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

	private void wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int color) {
		for (FormattedCharSequence line : font.split(text, w)) {
			g.text(font, line, x - font.width(line) / 2, y, color, false);
			y += 11;
		}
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

		/** A flat button with its name in the middle. */
		void plate(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 18, !active ? 0x24785020 : lit() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(bookX, bookY, bookW, 18, active ? BLUE : TROUGH_EDGE);
			centered(g, getMessage(), bookX + bookW / 2, bookY + 5, active ? BLUE : FADED);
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
				rebuildWidgets();
			}
		}

		@Override
		List<Component> lines() {
			ItemStack s = inventory().getItem(at);
			DragonGear gear = DragonGear.of(s);
			List<Component> lines = new ArrayList<>();
			lines.add(gold(s.getHoverName().getString()));
			lines.add(gear.scales() == 0 ? plain("No scales yet") : Component.translatable("livingseasons.dragon_armor.scales", DragonArmorClient.roman(gear.scales())).withStyle(ChatFormatting.LIGHT_PURPLE));
			if (gear.wings()) {
				lines.add(Component.translatable(gear.shards() > 0 ? "livingseasons.dragon_armor.wings.shards" : "livingseasons.dragon_armor.wings", DragonArmorClient.roman(gear.shards())).withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			if (at >= Inventory.INVENTORY_SIZE) {
				lines.add(plain("You are wearing it"));
			}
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

	private final class WorkButton extends BookButton {
		private final Work which;

		WorkButton(Work which, int x) {
			super(x, WORKS_Y, 52, 26, Component.translatable("livingseasons.dragon_forge.tab." + key(which)));
			this.which = which;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (work != which) {
				work = which;
				rebuildWidgets();
			}
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			boolean chosen = work == which;
			g.fill(bookX, bookY, bookX + bookW, bookY + 26, chosen ? 0x90F6D676 : lit() ? 0x60F6D676 : 0x24785020);
			if (chosen) {
				g.outline(bookX, bookY, bookW, 26, BLUE);
			}
			g.item(new ItemStack(DragonArmor.part(which)), bookX + 18, bookY + 1);
			if (!which.ready(gear())) {
				g.fill(bookX + 18, bookY + 1, bookX + 34, bookY + 17, VEIL);
			}
			centered(g, getMessage(), bookX + bookW / 2, bookY + 17, chosen ? BLUE : which.ready(gear()) ? INK : FADED);
		}
	}

	private final class GraftButton extends BookButton {
		private final int level;

		GraftButton(int level, DragonConfig.Step price) {
			super(RIGHT, BUTTON_Y, PAGE_W, 18, Component.translatable("livingseasons.dragon_forge.do." + key(work), DragonArmorClient.roman(level)));
			this.level = level;
			this.active = work.ready(gear()) && open(work, level) && affordable(price, work);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ClientPlayNetworking.send(new DragonPayloads.Graft(forge.forge(), work, slot, level));
			active = false; // until the server answers
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			plate(g);
		}
	}

	private final class SplitButton extends BookButton {
		SplitButton() {
			super(LEFT + 119, CRAFT_Y + 23, 43, 18, Component.literal("Split"));
			this.active = open(Work.SPLIT, 1) && affordable(forge.step(Work.SPLIT, 1), Work.SPLIT);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ClientPlayNetworking.send(new DragonPayloads.Graft(forge.forge(), Work.SPLIT, 0, 1));
			active = false;
		}

		@Override
		List<Component> lines() {
			return Arrays.asList(gold("Split a dragon scale"), text("1 scale gives " + forge.shardsPerScale() + " shards. You have " + count(DragonArmor.SCALE) + " scales and " + count(DragonArmor.SHARD) + " shards."));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			plate(g);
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
	public void tick() {
		super.tick();
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		if (minecraft.player.distanceToSqr(forge.forge().getX() + 0.5, forge.forge().getY() + 0.5, forge.forge().getZ() + 0.5) > 64) {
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
