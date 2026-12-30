package net.livingseasons.client.ships;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.CartTier.Cost;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.ships.Crew;
import net.livingseasons.ships.Ship;
import net.livingseasons.ships.ShipLook;
import net.livingseasons.ships.ShipMenu;
import net.livingseasons.ships.ShipPayloads;
import net.livingseasons.ships.ShipTier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The book of a ship, like that of a cart: bookmarks at the side lead to the pages of its load, to the workshop where it gets
 * to the next level, to its looks and to its crew. Gold is reached, green is there, red is missing and blue is your choice, as in the skills book.
 */
public class ShipScreen extends AbstractContainerScreen<ShipMenu> {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/carts/book.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	private static final int W = 196;
	private static final int H = 232;
	private static final int X = 17;
	private static final int PAGE_W = 162;
	private static final int BLUE = 0xFF2C4E8E;
	private static final int GOLD = 0xFFCE982C;
	private static final int GOLD_LIGHT = 0xFFF6D676;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_EDGE = 0xFF80643C;
	private static final int VEIL = 0xB0D4BC90;
	private static final int WOODS = 18;
	/** Where the slots, animals and seats of a level stand. */
	private static final int[] STATS = {2, 74, 120};
	/** The colors of wool, in the order of the dyes. */
	private static final int[] DYES = {0xFFE9ECEC, 0xFFF07613, 0xFFBD44B3, 0xFF3AAFD9, 0xFFF8C627, 0xFF70B919, 0xFFED8DAC, 0xFF3E4447,
		0xFF8E8E86, 0xFF158991, 0xFF792AAC, 0xFF35399D, 0xFF724728, 0xFF546D1B, 0xFFA12722, 0xFF141519};

	/** After a new level the book opens anew, on the page where it was. */
	private static int lastPage;
	private static long closed;

	private int page;
	private ShipLook look;
	private int woodsFrom;
	private float turn = 215;
	private long turned = Util.getMillis();
	private int seen;
	private boolean trying;
	private @Nullable EditBox name;

	public ShipScreen(ShipMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, W, H);
		look = menu.ship == null ? ShipLook.DEFAULT : menu.ship.look();
		page = Util.getMillis() - closed < 1500 && lastPage >= 100 ? lastPage : 0;
	}

	private static final int WORKSHOP = 100;
	private static final int LOOKS = 101;
	private static final int CREW = 102;
	private static final int CREW_ROWS = 7;

	@Override
	protected void init() {
		menu.page = page < WORKSHOP ? page : -1;
		menu.inventoryShown = page < WORKSHOP;
		super.init();
		seen = state();
		trying = false;
		String typed = name == null ? null : name.getValue();
		name = null;
		int y = topPos + 12;
		for (int i = 0; i < menu.pages(); i++) {
			addRenderableWidget(new Tab(i, y, new ItemStack(Items.CHEST), Component.translatable("livingseasons.cart.page.load", i + 1, menu.pages())));
			y += 27;
		}
		if (menu.ship == null) {
			return;
		}
		addRenderableWidget(new Tab(WORKSHOP, y + 6, new ItemStack(Items.SMITHING_TABLE), Component.translatable("livingseasons.cart.page.workshop")));
		addRenderableWidget(new Tab(LOOKS, y + 33, new ItemStack(Items.PAINTING), Component.translatable("livingseasons.cart.page.looks")));
		addRenderableWidget(new Tab(CREW, y + 60, new ItemStack(Items.PLAYER_HEAD), Component.translatable("livingseasons.ship.page.crew")));
		if (page == CREW) {
			crew();
		} else if (page == WORKSHOP) {
			if (look.tier().next() != null) {
				addRenderableWidget(new Upgrade());
			}
			if (!menu.ship.cargo().isEmpty()) {
				addRenderableWidget(new Wide(X, 203, PAGE_W, 16, Component.translatable("livingseasons.cart.unload"),
					() -> ClientPlayNetworking.send(new ShipPayloads.Work(ShipPayloads.Ask.UNLOAD.ordinal()))));
			}
		} else if (page == LOOKS) {
			looks();
			name = new EditBox(font, leftPos + X + 4, topPos + 208, PAGE_W - 6, 10, Component.translatable("livingseasons.ship.name"));
			name.setMaxLength(ShipPayloads.LONGEST_NAME);
			name.setBordered(false);
			name.setTextColor(Seals.INK);
			name.setTextShadow(false);
			name.setHint(Component.translatable("livingseasons.ship.name").withStyle(ChatFormatting.DARK_GRAY));
			name.setValue(typed != null ? typed : menu.ship.hasCustomName() ? menu.ship.getCustomName().getString() : "");
			name.setResponder(s -> ClientPlayNetworking.send(new ShipPayloads.Rename(s)));
			addRenderableWidget(name);
		}
	}

	/** Everyone in the crew and everyone who is in the game, with a tick for those who may use the ship. */
	private void crew() {
		Crew crew = menu.ship.crew();
		List<Crew.Mate> all = new ArrayList<>(crew.mates());
		minecraft.getConnection().getOnlinePlayers().stream().map(p -> new Crew.Mate(p.getProfile().id(), p.getProfile().name())).filter(m -> !crew.has(m.id()))
			.sorted(java.util.Comparator.comparing(Crew.Mate::name)).forEach(all::add);
		boolean mine = crew.isOwner(minecraft.player);
		crewFrom = Math.clamp(crewFrom, 0, Math.max(0, all.size() - CREW_ROWS));
		for (int i = 0; i < Math.min(CREW_ROWS, all.size() - crewFrom); i++) {
			Crew.Mate mate = all.get(crewFrom + i);
			boolean owner = !crew.mates().isEmpty() && crew.mates().getFirst().id().equals(mate.id());
			Component name = owner ? Component.translatable("livingseasons.ship.crew.owner", mate.name()) : Component.literal(crew.has(mate.id()) ? "\u2714 " + mate.name() : mate.name());
			Wide row = new Wide(X, 74 + i * 19, PAGE_W, 17, name, () -> ClientPlayNetworking.send(new ShipPayloads.Enlist(mate.id())));
			row.active = mine && !owner;
			addRenderableWidget(row);
		}
	}

	private int crewFrom;

	/** Only the slots on this page. The others would catch the clicks on the buttons. */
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

	private void looks() {
		List<Block> woods = new ArrayList<>();
		for (Holder<Block> wood : BuiltInRegistries.BLOCK.getTagOrEmpty(BlockTags.PLANKS)) {
			if (wood.value().asItem() != Items.AIR) {
				woods.add(wood.value());
			}
		}
		woodsFrom = Math.clamp(woodsFrom, 0, Math.max(0, (woods.size() - 1) / 9 - 1) * 9);
		for (int i = 0; i < Math.min(WOODS, woods.size() - woodsFrom); i++) {
			Block wood = woods.get(woodsFrom + i);
			addRenderableWidget(new Pick(X + i % 9 * 18, 98 + i / 9 * 18, 18, 18, wood.getName(), look.wood() == wood, null, look.withWood(wood), item(wood.asItem())));
		}
		int i = 0;
		for (DyeColor color : DyeColor.values()) {
			int x = X + 1 + i++ * 10;
			addRenderableWidget(new Pick(x, 138, 10, 11, colorName(color), look.sail() == color, null, look.withSail(color), dye(color)));
			addRenderableWidget(new Pick(x, 150, 10, 11, colorName(color), look.stripes() == color, null, look.withStripes(color), dye(color)));
		}
		int x = X;
		x += 36;
		for (CartLook.Pattern pattern : CartLook.Pattern.values()) {
			x = pick(x, 164, pattern, look.pattern(), look.withPattern(pattern), b -> pattern(b, pattern));
		}
		x = X;
		for (CartLook.Lamp lamp : CartLook.Lamp.values()) {
			x = pick(x, 185, lamp, look.lamp(), look.withLamp(lamp), lamp == CartLook.Lamp.NONE ? b -> b.g.fill(b.x + 6, b.y + 9, b.x + 13, b.y + 10, Seals.FADED)
				: item(lamp == CartLook.Lamp.SOUL ? Items.SOUL_LANTERN : Items.LANTERN));
		}
		x += 35;
		for (CartLook.Metal metal : CartLook.Metal.values()) {
			x = pick(x, 185, metal, look.metal(), look.withMetal(metal), item(switch (metal) {
				case IRON -> Items.IRON_INGOT;
				case COPPER -> Items.COPPER_INGOT;
				case GOLD -> Items.GOLD_INGOT;
				case NETHERITE -> Items.NETHERITE_INGOT;
			}));
		}
	}

	private int pick(int x, int y, CartLook.Choice choice, CartLook.Choice now, ShipLook then, Consumer<Brush> art) {
		addRenderableWidget(new Pick(x, y, 18, 18, choice.title(), choice == now, choice.from(), then, art));
		return x + 18;
	}

	private static Component colorName(DyeColor color) {
		return Component.translatable("color.minecraft." + color.getName());
	}

	private record Brush(GuiGraphicsExtractor g, int x, int y) {
	}

	private static Consumer<Brush> item(Item item) {
		return b -> b.g.item(new ItemStack(item), b.x + 1, b.y + 1);
	}

	private static Consumer<Brush> dye(DyeColor color) {
		return b -> b.g.fill(b.x + 1, b.y + 1, b.x + 9, b.y + 10, DYES[color.getId()]);
	}

	private void pattern(Brush b, CartLook.Pattern pattern) {
		int one = DYES[look.sail().getId()];
		int two = DYES[look.stripes().getId()];
		for (int i = 0; i < 5; i++) {
			for (int j = 0; j < 5; j++) {
				boolean second = switch (pattern) {
					case PLAIN -> false;
					case BANDS -> i % 2 == 1;
					case STRIPES -> j % 2 == 1;
					case CHECKS -> (i + j) % 2 == 1;
					case BORDER -> i == 0 || j == 0 || i == 4 || j == 4;
				};
				b.g.fill(b.x + 4 + i * 2, b.y + 4 + j * 2, b.x + 6 + i * 2, b.y + 6 + j * 2, second ? two : one);
			}
		}
	}

	// --- Drawing ---

	/** A number that changes whenever something here has to be built anew. */
	private int state() {
		if (menu.ship == null) {
			return 0;
		}
		int hash = menu.ship.crew().hashCode() * 31 + menu.ship.cargo().size() * 961 + menu.ship.look().hashCode();
		if (page == CREW) {
			hash = hash * 31 + minecraft.getConnection().getOnlinePlayers().size();
		}
		if (page == WORKSHOP && look.tier().next() != null) {
			for (Cost cost : look.tier().next().costs) {
				hash = hash * 31 + cost.owned(minecraft.player);
			}
		}
		return hash;
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		if (menu.ship != null && (menu.ship.isRemoved() || minecraft.player.isSpectator())) {
			onClose();
			return;
		}
		if (state() != seen) {
			look = menu.ship.look();
			rebuildWidgets();
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		super.extractBackground(g);
		g.pose().pushMatrix();
		g.pose().translate(leftPos, topPos);
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, W, H, 256, 256);
		Component title = menu.ship != null && menu.ship.hasCustomName() ? menu.ship.getCustomName() : look.tier().title();
		Seals.centered(g, font, Seals.heading(font, title, PAGE_W - 8), W / 2, 12, Seals.RED);
		if (page < WORKSHOP) {
			for (Slot slot : menu.slots) {
				if (slot.isActive()) {
					frame(g, slot.x - 1, slot.y - 1, 18, 18, 0xFFCDB486);
				}
			}
		} else if (page == WORKSHOP) {
			workshop(g);
		} else if (page == CREW) {
			int y = 27;
			for (FormattedCharSequence line : font.split(Component.translatable("livingseasons.ship.crew.about"), PAGE_W)) {
				g.text(font, line, X, y, Seals.INK, false);
				y += 10;
			}
		} else {
			portrait(g, look, 24, 70);
			frame(g, X, 204, PAGE_W, 15, name != null && name.isFocused() ? 0xFFF0DEB8 : 0xFFCDB486);
		}
		g.pose().popMatrix();
	}

	private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
		g.fill(x, y, x + w, y + h, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w, y + h, 0xFFE8D4A8);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
	}

	private void workshop(GuiGraphicsExtractor g) {
		ShipTier tier = look.tier();
		ShipTier next = tier.next();
		portrait(g, trying && next != null ? look.withTier(next) : look, 24, 80);
		int n = ShipTier.values().length;
		for (int i = 0; i < n; i++) {
			int x0 = X + i * PAGE_W / n;
			int x1 = X + (i + 1) * PAGE_W / n - 2;
			boolean on = i <= tier.ordinal();
			boolean blue = trying && i == tier.ordinal() + 1;
			g.fill(x0, 109, x1, 117, on ? 0xFF805416 : blue ? BLUE : TROUGH_EDGE);
			g.fill(x0 + 1, 110, x1 - 1, 116, on ? GOLD : blue ? 0xFFC8D4E4 : TROUGH);
			if (on) {
				g.fill(x0 + 1, 110, x1 - 1, 111, GOLD_LIGHT);
			}
		}
		stat(g, 0, Items.CHEST, tier.slots, next == null ? tier.slots : next.slots);
		stat(g, 1, Items.LEAD, tier.animals, next == null ? tier.animals : next.animals);
		stat(g, 2, Items.OAK_STAIRS, tier.seats.size(), next == null ? tier.seats.size() : next.seats.size());
		if (next == null) {
			Seals.centered(g, font, Component.translatable("livingseasons.ship.best"), W / 2, 162, Seals.GOLD_INK);
			return;
		}
		Seals.centered(g, font, next.title(), W / 2, 146, BLUE);
		int w = PAGE_W / next.costs.size();
		for (int i = 0; i < next.costs.size(); i++) {
			Cost cost = next.costs.get(i);
			int x = X + i * w;
			g.fill(x, 158, x + w - 2, 178, 0x24785020);
			g.pose().pushMatrix();
			g.pose().translate(x, 158);
			g.item(new ItemStack(cost.item()), 0, 2);
			g.pose().popMatrix();
			g.text(font, String.valueOf(cost.count()), x + (cost.count() > 99 ? 15 : 17), 164, cost.owned(minecraft.player) >= cost.count() ? Seals.GREEN : Seals.RED, false);
		}
	}

	private void stat(GuiGraphicsExtractor g, int i, Item icon, int now, int then) {
		int x = X + STATS[i];
		g.item(new ItemStack(icon), x, 122);
		String s = String.valueOf(now);
		g.text(font, s, x + 17, 127, Seals.INK, false);
		if (then > now) {
			g.text(font, "\u2192" + then, x + 17 + font.width(s) + 1, 127, Seals.GREEN, false);
		}
	}

	/** The ship under sail, turning slowly. */
	private void portrait(GuiGraphicsExtractor g, ShipLook shown, int y, int h) {
		frame(g, X, y, PAGE_W, h, 0xFFCDB486);
		Ship ship = menu.ship;
		if (ship == null) {
			return;
		}
		long now = Util.getMillis();
		turn += (now - turned) * 0.012f;
		turned = now;
		EntityRenderer<? super Ship, ?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(ship);
		if (!(renderer.createRenderState(ship, 1f) instanceof ShipRenderState state)) {
			return;
		}
		ShipRenderer.skins(state, shown);
		state.shadowPieces.clear();
		state.nameTag = null;
		state.outlineColor = 0;
		state.hurtTime = 0;
		state.yaw = 0;
		state.pitch = 0;
		state.roll = 0;
		state.lift = 0;
		state.rowed = false;
		state.sails = 1;
		state.down = 0;
		state.carrying = false;
		state.far = false;
		float high = (float) shown.tier().masts.stream().mapToDouble(ShipTier.Mast::top).max().orElse(1.4);
		float size = Math.max(high * 1.15f, shown.tier().length * 0.8f);
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-14)).rotateY((float) Math.toRadians(turn));
		g.entity(state, h / size, new Vector3f(0, high / 2, 0), rotation, null, leftPos + X + 1, topPos + y + 1, leftPos + X + PAGE_W - 1, topPos + y + h - 1);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		int mouseX = g.mouseX();
		int mouseY = g.mouseY();
		boolean over = false;
		for (var child : children()) {
			if (child instanceof BookButton b && b.isHovered()) {
				over |= b instanceof Upgrade;
				List<Component> lines = b.lines();
				if (!lines.isEmpty()) {
					tooltip(g, lines, mouseX, mouseY);
				}
			}
		}
		trying = over;
		if (page == WORKSHOP) {
			int x = mouseX - leftPos - X;
			int y = mouseY - topPos;
			ShipTier next = look.tier().next();
			if (x >= 0 && x < PAGE_W && y >= 120 && y < 140) {
				tooltip(g, List.of(Component.translatable("livingseasons.ship.stat." + (x < STATS[1] ? 0 : x < STATS[2] ? 1 : 2)).withStyle(ChatFormatting.WHITE)), mouseX, mouseY);
			} else if (x >= 0 && x < PAGE_W && y >= 109 && y < 118) {
				ShipTier tier = ShipTier.values()[Math.min(ShipTier.values().length - 1, x * ShipTier.values().length / PAGE_W)];
				tooltip(g, List.of(tier.title().copy().withStyle(ChatFormatting.GOLD), Component.translatable("livingseasons.cart.tip.level", tier.level(), tier.slots).withStyle(ChatFormatting.WHITE)), mouseX, mouseY);
			} else if (next != null && x >= 0 && x < PAGE_W && y >= 158 && y < 178) {
				Cost cost = next.costs.get(Math.min(next.costs.size() - 1, x / (PAGE_W / next.costs.size())));
				Component what = cost.tag() != null ? Component.translatable(cost.tag() == ItemTags.WOOL ? "livingseasons.ship.any_wool" : "livingseasons.cart.any_planks") : new ItemStack(cost.item()).getHoverName();
				tooltip(g, List.of(what.copy().withStyle(ChatFormatting.GOLD),
					Component.translatable("livingseasons.cart.cost", cost.count(), cost.owned(minecraft.player)).withStyle(ChatFormatting.WHITE)), mouseX, mouseY);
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

	private void turnTo(int to) {
		page = to;
		lastPage = to;
		rebuildWidgets();
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (page == LOOKS) {
			woodsFrom += dy < 0 ? 9 : -9;
			rebuildWidgets();
			return true;
		}
		if (page == CREW) {
			crewFrom += dy < 0 ? 1 : -1;
			rebuildWidgets();
			return true;
		}
		if (page < WORKSHOP && menu.pages() > 1 && dy != 0) {
			turnTo(Math.clamp(page + (dy < 0 ? 1 : -1), 0, menu.pages() - 1));
			return true;
		}
		return super.mouseScrolled(x, y, dx, dy);
	}

	@Override
	protected boolean hasClickedOutside(double x, double y) {
		return super.hasClickedOutside(x, y) && !(x >= leftPos - 26 && x < leftPos && y >= topPos && y < topPos + H);
	}

	@Override
	public void removed() {
		super.removed();
		lastPage = page;
		closed = Util.getMillis();
	}

	// --- Buttons ---

	private abstract class BookButton extends DrawnButton {
		final int x;
		final int y;
		final int w;
		final int h;

		BookButton(int x, int y, int w, int h, Component message) {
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
	private final class Tab extends BookButton {
		private final int to;
		private final ItemStack icon;

		Tab(int to, int y, ItemStack icon, Component message) {
			super(-23, y - topPos, 26, 25, message);
			this.to = to;
			this.icon = icon;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (page != to) {
				turnTo(to);
			}
		}

		@Override
		List<Component> lines() {
			return List.of(getMessage().copy().withStyle(ChatFormatting.GOLD));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			boolean on = page == to;
			int out = on || isHovered() ? 0 : 3;
			ClientCompat.blit(g, BOOK, x + out, y, 200, on ? 0 : 26, 26 - out, 25, 256, 256);
			g.item(icon, x + out + 5, y + 4);
			if (to < WORKSHOP && menu.pages() > 1) {
				String n = to == 3 ? "IV" : "I".repeat(to + 1);
				g.text(font, n, x + out + 21 - font.width(n), y + 14, 0xFFFFFFFF, true);
			}
		}
	}

	private class Wide extends BookButton {
		private final Runnable action;

		Wide(int x, int y, int w, int h, Component message, Runnable action) {
			super(x, y, w, h, message);
			this.action = action;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			action.run();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + h, !active ? 0x24785020 : isHovered() || isFocused() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(x, y, w, h, active ? BLUE : TROUGH_EDGE);
			Seals.centered(g, font, getMessage(), x + w / 2, y + (h - 8) / 2, active ? BLUE : Seals.FADED);
		}
	}

	private final class Upgrade extends Wide {
		Upgrade() {
			super(X, 181, PAGE_W, 18, Component.translatable("livingseasons.cart.upgrade", look.tier().level() + 1),
				() -> ClientPlayNetworking.send(new ShipPayloads.Work(ShipPayloads.Ask.UPGRADE.ordinal())));
			active = minecraft.player.isCreative() || look.tier().next().costs.stream().allMatch(c -> c.owned(minecraft.player) >= c.count());
		}
	}

	/** One choice for the looks. */
	private final class Pick extends BookButton {
		private final boolean on;
		private final @Nullable CartTier from;
		private final ShipLook then;
		private final Consumer<Brush> art;

		Pick(int x, int y, int w, int h, Component message, boolean on, @Nullable CartTier from, ShipLook then, Consumer<Brush> art) {
			super(x, y, w, h, message);
			this.on = on;
			this.from = from;
			this.then = then;
			this.art = art;
			active = open();
		}

		private boolean open() {
			return from == null || from.ordinal() <= look.tier().ordinal();
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ClientPlayNetworking.send(new ShipPayloads.Paint(then));
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(getMessage().copy().withStyle(ChatFormatting.GOLD));
			if (!open()) {
				lines.add(Component.translatable("livingseasons.cart.locked", from.level()).withStyle(ChatFormatting.RED));
			}
			return lines;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			if (on || active && (isHovered() || isFocused())) {
				g.fill(x, y, x + w, y + h, on ? BLUE : GOLD);
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFF0DEB8);
			}
			art.accept(new Brush(g, x, y));
			if (!open()) {
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, VEIL);
			}
		}
	}
}
