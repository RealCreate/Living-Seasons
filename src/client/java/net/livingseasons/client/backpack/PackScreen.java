package net.livingseasons.client.backpack;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackLook;
import net.livingseasons.backpack.PackMenu;
import net.livingseasons.backpack.PackPayloads;
import net.livingseasons.backpack.PackPayloads.Ask;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.backpack.PackWork;
import net.livingseasons.carts.CartTier.Cost;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.storage.Vaults;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The page of a backpack, made like the book of a cart: one bookmark leads to what is in it, the other to the workshop, where
 * it gets to the next level and takes the scales of dragons. Large ones have a second page beside it for the rest of the slots. Gold is reached, green is there, red is missing and blue is next.
 */
public class PackScreen extends AbstractContainerScreen<PackMenu> {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/carts/book.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	private static final int W = 196, H = 232, X = PackMenu.LEFT, PAGE_W = 162;
	private static final int BLUE = 0xFF2C4E8E, GOLD = 0xFFCE982C, GOLD_LIGHT = 0xFFF6D676, GOLD_EDGE = 0xFF805416, TROUGH = 0xFFB89C6C, TROUGH_EDGE = 0xFF80643C, SHEET = 0xFFCDB486;
	private static final int TABS = 24;
	private static final int KINDS_Y = 142, KIND = 23, COST = 32;
	private static final int[] STATS = {8, 88};

	/** After a new level the book opens anew, on the page where it was. */
	private static boolean lastWorkshop;
	private static long closed;

	private boolean workshop = lastWorkshop && Util.getMillis() - closed < 1500;
	private PackLook look;
	private boolean forge;
	private int seen;
	private int age;
	/** What the mouse is over: the step to the next level, or a scale. */
	private boolean trying;
	private @Nullable DragonKind over;

	public PackScreen(PackMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, menu.hasSecondPage() ? PackMenu.SECOND + W : W, H);
		look = Backpacks.look(inventory.player);
	}

	private SkillData data() {
		return Skills.data(minecraft.player);
	}

	/** The work that the page is about, or null when there is none left. */
	private @Nullable PackWork work() {
		if (look.tier() == PackTier.DRAGONSCALE && !look.scales().whole()) {
			return PackWork.sew(look.scales(), kind(), data());
		}
		return PackWork.up(look.tier(), data());
	}

	/** The scale that the mouse is over, or the first that is missing. */
	private DragonKind kind() {
		if (over != null && !look.scales().has(over)) {
			return over;
		}
		for (DragonKind kind : DragonKind.values()) {
			if (!look.scales().has(kind)) {
				return kind;
			}
		}
		return DragonKind.EMBER;
	}

	@Override
	protected void init() {
		menu.shown = !workshop;
		super.init();
		if (leftPos < TABS) {
			// On a small screen the bookmarks come first.
			leftPos = TABS;
			updateSlotWidgets();
		}
		PackLook now = Backpacks.look(minecraft.player);
		if (now != null) {
			look = now;
		}
		if (look == null) {
			return;
		}
		forge = PackWork.nearForge(minecraft.player);
		seen = state();
		addRenderableWidget(new Tab(false, 12, PackClient.icon(look), Component.translatable("livingseasons.backpack.page.load")));
		addRenderableWidget(new Tab(true, 39, new ItemStack(look.tier().ordinal() >= PackTier.BLACKFORGED.ordinal() ? DragonArmor.FORGE : Items.SMITHING_TABLE), Component.translatable("livingseasons.backpack.page.workshop")));
		if (Vaults.hasLedger(minecraft.player)) {
			addRenderableWidget(new Reach(66, new ItemStack(Vaults.LEDGER), "open", Ask.LEDGER));
			if (!workshop) {
				addRenderableWidget(new Reach(93, new ItemStack(Items.HOPPER), "unload", Ask.UNLOAD));
				addRenderableWidget(new Reach(120, new ItemStack(Items.BUNDLE), "refill", Ask.REFILL));
			}
		}
		if (!workshop) {
			addRenderableWidget(new Sort());
			return;
		}
		if (look.tier().scaled()) {
			for (DragonKind kind : DragonKind.values()) {
				addRenderableWidget(new Scale(kind));
			}
		}
		PackTier next = look.tier().next();
		if (next != null && (look.tier() != PackTier.DRAGONSCALE || look.scales().whole())) {
			PackWork work = work();
			PackWork.Missing missing = work.missing(minecraft.player, forge);
			Wide button = new Wide(X, 183, PAGE_W, 17, why(work, missing, Component.translatable("livingseasons.backpack.upgrade", next.title())), () -> send(new PackPayloads.Do(Ask.UPGRADE, next.level())));
			button.active = missing == null;
			button.upgrade = true;
			button.lines = List.of(next.title().copy().withStyle(ChatFormatting.GOLD), about(next, next).withStyle(ChatFormatting.WHITE));
			addRenderableWidget(button);
		}
		addRenderableWidget(new Wide(X, 204, PAGE_W, 15, Component.translatable("livingseasons.backpack.take_off"), () -> send(PackPayloads.Do.of(Ask.TAKE_OFF))));
	}

	/** What a button says: what it does, or what is missing if that can't be seen in the row of what it takes. */
	private static Component why(PackWork work, PackWork.@Nullable Missing missing, Component otherwise) {
		return missing == PackWork.Missing.SKILL ? Component.translatable("livingseasons.backpack.needs.skill", Skill.DRAGONCRAFT.displayName, work.level())
			: missing == PackWork.Missing.FORGE ? Component.translatable("livingseasons.backpack.needs.forge") : otherwise;
	}

	private static void send(PackPayloads.Do ask) {
		ClientPlayNetworking.send(ask);
	}

	/** Only when they show. Otherwise they would catch the clicks on the buttons. */
	@Override
	protected void updateSlotWidgets() {
		List<SlotWidget> widgets = new ArrayList<>();
		for (Slot slot : menu.slots) {
			if (slot.isActive()) {
				widgets.add(new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, SlotWidget.defaultTooltip(minecraft)));
			}
		}
		setSlotWidgets(widgets);
	}

	/** A number that changes whenever something here has to be built anew. */
	private int state() {
		PackLook now = Backpacks.look(minecraft.player);
		int hash = (now == null ? 0 : now.hashCode()) * 31 + (forge ? 1 : 0);
		if (workshop) {
			hash = hash * 31 + minecraft.player.experienceLevel;
			hash = hash * 31 + data().hashCode();
			for (int i = 0; i < minecraft.player.getInventory().getContainerSize(); i++) {
				ItemStack stack = minecraft.player.getInventory().getItem(i);
				hash = hash * 31 + (stack.isEmpty() ? 0 : stack.getItem().hashCode() * 31 + stack.getCount());
			}
		}
		return hash;
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		if (workshop && ++age % 10 == 0) {
			forge = PackWork.nearForge(minecraft.player);
		}
		if (state() != seen) {
			rebuildWidgets();
		}
	}

	// --- Drawing ---

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		super.extractBackground(g);
		if (look == null) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(leftPos, topPos);
		if (menu.hasSecondPage()) {
			ClientCompat.blit(g, BOOK, PackMenu.SECOND, 0, 0, 0, W, H, 256, 256);
			int below = PackMenu.TOP + (menu.size - PackMenu.PAGE) / 9 * 18 + 6;
			portrait(g, workshop && trying ? look.up() : look, PackMenu.SECOND + X, below, 218 - below);
		}
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, W, H, 256, 256);
		Seals.centered(g, font, Seals.heading(font, title, PAGE_W - 36), W / 2, 12, Seals.RED);
		if (workshop) {
			workshop(g);
		} else {
			int below = PackMenu.TOP + menu.size / 9 * 18 + 3, room = PackMenu.INVENTORY_Y - 6 - below;
			if (room >= 50) {
				portrait(g, look, X, below, room);
			}
		}
		for (Slot slot : menu.slots) {
			if (slot.isActive()) {
				frame(g, slot.x - 1, slot.y - 1, 18, 18, SHEET);
			}
		}
		g.pose().popMatrix();
	}

	private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
		g.fill(x, y, x + w, y + h, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w, y + h, 0xFFE8D4A8);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
	}

	private void workshop(GuiGraphicsExtractor g) {
		PackTier tier = look.tier(), next = tier.next();
		portrait(g, trying ? look.up() : look, X, 24, 80);
		int n = PackTier.values().length;
		for (int i = 0; i < n; i++) {
			int x0 = X + i * PAGE_W / n, x1 = X + (i + 1) * PAGE_W / n - 2;
			boolean on = i <= tier.ordinal(), blue = trying && i == tier.ordinal() + 1;
			g.fill(x0, 109, x1, 117, on ? GOLD_EDGE : blue ? BLUE : TROUGH_EDGE);
			g.fill(x0 + 1, 110, x1 - 1, 116, on ? GOLD : blue ? 0xFFC8D4E4 : TROUGH);
			if (on) {
				g.fill(x0 + 1, 110, x1 - 1, 111, GOLD_LIGHT);
			}
		}
		stat(g, 0, Items.CHEST, tier.slots, next == null ? tier.slots : next.slots, "");
		stat(g, 1, Items.SHIELD, Math.round(tier.guard * 100), Math.round((next == null ? tier : next).guard * 100), "%");
		PackWork work = work();
		if (work == null) {
			Seals.centered(g, font, Component.translatable("livingseasons.backpack.best"), W / 2, 176, Seals.GOLD_INK);
			return;
		}
		boolean sewing = tier == PackTier.DRAGONSCALE && !look.scales().whole();
		if (!tier.scaled()) {
			Seals.centered(g, font, Component.translatable("livingseasons.backpack.gains." + next.id), W / 2, 147, BLUE);
		} else if (sewing) {
			PackWork.Missing missing = work.missing(minecraft.player, forge);
			Seals.centered(g, font, why(work, missing, Component.translatable("livingseasons.backpack.sew")), W / 2, 188, missing == null ? BLUE : missing == PackWork.Missing.PARTS || missing == PackWork.Missing.XP ? Seals.FADED : Seals.RED);
		}
		List<Price> prices = prices(work);
		int left = X + (PAGE_W + 2 - prices.size() * COST) / 2;
		for (int i = 0; i < prices.size(); i++) {
			Price p = prices.get(i);
			int x = left + i * COST;
			g.fill(x, 162, x + COST - 2, 180, 0x24785020);
			g.item(p.icon, x, 163);
			g.text(font, String.valueOf(p.count), x + 17, 167, p.there ? Seals.GREEN : Seals.RED, false);
		}
	}

	/** What a level adds to those before it, for someone who wears a certain one. */
	private static MutableComponent about(PackTier tier, PackTier worn) {
		return Component.translatable("livingseasons.backpack.about." + tier.id, Math.round(worn.speed() * 100));
	}

	private record Price(ItemStack icon, int count, boolean there, Component name) {
	}

	private List<Price> prices(PackWork work) {
		List<Price> out = new ArrayList<>();
		for (Cost cost : work.costs()) {
			ItemStack icon = new ItemStack(cost.item());
			out.add(new Price(icon, cost.count(), cost.owned(minecraft.player) >= cost.count(), icon.getHoverName()));
		}
		if (work.xp() > 0) {
			out.add(new Price(new ItemStack(Items.EXPERIENCE_BOTTLE), work.xp(), minecraft.player.experienceLevel >= work.xp(), Component.translatable("livingseasons.backpack.xp")));
		}
		return out;
	}

	private void stat(GuiGraphicsExtractor g, int i, Item icon, int now, int then, String unit) {
		int x = X + STATS[i];
		g.item(new ItemStack(icon), x, 120);
		String s = now + unit;
		g.text(font, s, x + 18, 125, Seals.INK, false);
		if (then > now) {
			g.text(font, "\u2192" + then + unit, x + 19 + font.width(s), 125, Seals.GREEN, false);
		}
	}

	/** The player from behind, with this on their back, turning a little from side to side. */
	private void portrait(GuiGraphicsExtractor g, PackLook shown, int x, int y, int h) {
		frame(g, x, y, PAGE_W, h, SHEET);
		if (!(minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player).createRenderState(minecraft.player, 1f) instanceof LivingEntityRenderState state)) {
			return;
		}
		state.shadowPieces.clear();
		state.leashStates = null;
		state.nameTag = null;
		state.outlineColor = 0;
		state.bodyRot = 38 * (float) Math.sin(Util.getMillis() % 100000 * Math.TAU / 10000);
		state.yRot = 0;
		state.xRot = 0;
		PackClient.show(state, shown);
		// Closer than the whole player: it is about the back.
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8));
		g.entity(state, h * 0.62f, new Vector3f(0, 1.2f, 0), rotation, null, leftPos + x + 1, topPos + y + 1, leftPos + x + PAGE_W - 1, topPos + y + h - 1);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		if (look == null) {
			return;
		}
		int mouseX = g.mouseX(), mouseY = g.mouseY();
		boolean up = false;
		DragonKind scale = null;
		for (var child : children()) {
			if (child instanceof PageButton b && b.isHovered()) {
				up |= b instanceof Wide w && w.upgrade;
				scale = b instanceof Scale s ? s.kind : scale;
				if (!b.lines().isEmpty()) {
					tooltip(g, b.lines(), mouseX, mouseY);
				}
			}
		}
		trying = up;
		over = scale;
		if (!workshop) {
			return;
		}
		int x = mouseX - leftPos - X, y = mouseY - topPos;
		if (x < 0 || x >= PAGE_W) {
			return;
		}
		PackTier tier = look.tier();
		if (y >= 109 && y < 118) {
			PackTier at = PackTier.of(x * PackTier.values().length / PAGE_W);
			List<Component> lines = new ArrayList<>(List.of(at.title().copy().withStyle(ChatFormatting.GOLD), Component.translatable("livingseasons.backpack.level", at.slots, Math.round(at.guard * 100)).withStyle(ChatFormatting.WHITE)));
			for (int i = 0; i <= at.ordinal(); i++) {
				lines.add(about(PackTier.of(i), at).withStyle(i == at.ordinal() ? ChatFormatting.GOLD : ChatFormatting.GRAY));
			}
			tooltip(g, lines, mouseX, mouseY);
		} else if (y >= 119 && y < 138) {
			boolean guard = x >= STATS[1] - 4;
			tooltip(g, List.of(Component.translatable("livingseasons.backpack.stat." + (guard ? "guard" : "slots"), Math.round(tier.guard * 200)).withStyle(ChatFormatting.WHITE)), mouseX, mouseY);
		} else if (y >= 162 && y < 180 && work() != null) {
			List<Price> prices = prices(work());
			int i = Math.floorDiv(x - (PAGE_W + 2 - prices.size() * COST) / 2, COST);
			if (i >= 0 && i < prices.size()) {
				Price p = prices.get(i);
				tooltip(g, List.of(p.name.copy().withStyle(ChatFormatting.GOLD), Component.translatable(p.there ? "livingseasons.backpack.there" : "livingseasons.backpack.missing").withStyle(p.there ? ChatFormatting.GREEN : ChatFormatting.RED)), mouseX, mouseY);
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

	// --- Input ---

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (PackClient.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected boolean hasClickedOutside(double x, double y) {
		return super.hasClickedOutside(x, y) && !(x >= leftPos - 26 && x < leftPos && y >= topPos && y < topPos + H);
	}

	@Override
	public void removed() {
		super.removed();
		lastWorkshop = workshop;
		closed = Util.getMillis();
	}

	// --- Buttons ---

	private abstract class PageButton extends DrawnButton {
		final int x, y, w, h;

		PageButton(int x, int y, int w, int h, Component message) {
			super(leftPos + x, topPos + y, w, h, message);
			this.x = leftPos + x;
			this.y = topPos + y;
			this.w = w;
			this.h = h;
		}

		List<Component> lines() {
			return List.of();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** A bookmark at the side. */
	private final class Tab extends PageButton {
		private final boolean to;
		private final ItemStack icon;

		Tab(boolean to, int y, ItemStack icon, Component message) {
			super(-23, y, 26, 25, message);
			this.to = to;
			this.icon = icon;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (workshop != to) {
				workshop = to;
				rebuildWidgets();
			}
		}

		@Override
		List<Component> lines() {
			return List.of(getMessage().copy().withStyle(ChatFormatting.GOLD));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			boolean on = workshop == to;
			int out = on || isHovered() ? 0 : 3;
			ClientCompat.blit(g, BOOK, x + out, y, 200, on ? 0 : 26, 26 - out, 25, 256, 256);
			g.item(icon, x + out + 5, y + 4);
		}
	}

	/** A bookmark that reaches out to the storage. */
	private final class Reach extends PageButton {
		private final ItemStack icon;
		private final Ask ask;

		Reach(int y, ItemStack icon, String what, Ask ask) {
			super(-23, y, 26, 25, Component.translatable("livingseasons.storage.backpack." + what));
			this.icon = icon;
			this.ask = ask;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			send(PackPayloads.Do.of(ask));
		}

		@Override
		List<Component> lines() {
			return List.of(getMessage().copy().withStyle(ChatFormatting.GOLD));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			int out = isHovered() ? 0 : 3;
			ClientCompat.blit(g, BOOK, x + out, y, 200, 26, 26 - out, 25, 256, 256);
			g.item(icon, x + out + 5, y + 4);
		}
	}

	private final class Wide extends PageButton {
		private final Runnable action;
		private boolean upgrade;
		private List<Component> lines = List.of();

		Wide(int x, int y, int w, int h, Component message, Runnable action) {
			super(x, y, w, h, message);
			this.action = action;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			action.run();
		}

		@Override
		List<Component> lines() {
			return lines;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + h, !active ? 0x24785020 : isHovered() || isFocused() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(x, y, w, h, active ? BLUE : TROUGH_EDGE);
			Seals.centered(g, font, getMessage(), x + w / 2, y + (h - 8) / 2, active ? BLUE : Seals.FADED);
		}
	}

	/** Three lines that get shorter. */
	private final class Sort extends PageButton {
		Sort() {
			super(X + PAGE_W - 14, 9, 14, 13, Component.translatable("livingseasons.backpack.sort"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			send(PackPayloads.Do.of(Ask.SORT));
		}

		@Override
		List<Component> lines() {
			return List.of(getMessage().copy().withStyle(ChatFormatting.GOLD));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + h, isHovered() || isFocused() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(x, y, w, h, BLUE);
			for (int i = 0; i < 3; i++) {
				g.fill(x + 3, y + 3 + i * 3, x + 11 - i * 2, y + 4 + i * 3, BLUE);
			}
		}
	}

	/** The scales of one kind: sewn on with a click, and after that the click puts their power to rest and wakes it. */
	private final class Scale extends PageButton {
		private final DragonKind kind;

		Scale(DragonKind kind) {
			super(X + 1 + kind.ordinal() * KIND, KINDS_Y, 20, 18, new ItemStack(DragonArmor.SCALES.get(kind)).getHoverName());
			this.kind = kind;
			active = look.scales().has(kind) || PackWork.sew(look.scales(), kind, data()).missing(minecraft.player, forge) == null;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			send(PackPayloads.Do.of(look.scales().has(kind) ? Ask.TURN : Ask.SEW, kind));
		}

		@Override
		List<Component> lines() {
			boolean has = look.scales().has(kind);
			return List.of(getMessage().copy().withColor(kind.color), Component.translatable("livingseasons.backpack.power." + kind.getSerializedName()).withStyle(ChatFormatting.WHITE),
				Component.translatable("livingseasons.backpack.power." + (!has ? "missing" : look.scales().works(kind) ? "awake" : "resting")).withStyle(has ? ChatFormatting.GOLD : ChatFormatting.GRAY));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			boolean has = look.scales().has(kind), awake = look.scales().works(kind);
			g.fill(x, y, x + w, y + h, has ? GOLD_EDGE : active ? BLUE : TROUGH_EDGE);
			g.fill(x + 1, y + 1, x + w - 1, y + h - 1, awake ? GOLD_LIGHT : has ? TROUGH : isHovered() ? 0xFFF0DEB8 : SHEET);
			g.item(new ItemStack(DragonArmor.SCALES.get(kind)), x + 2, y + 1);
			if (!awake) {
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, has ? 0x70402818 : 0x90D4BC90);
			}
		}
	}
}
