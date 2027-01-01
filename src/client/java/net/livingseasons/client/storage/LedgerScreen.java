package net.livingseasons.client.storage;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.storage.LedgerMenu;
import net.livingseasons.storage.LedgerMenu.Entry;
import net.livingseasons.storage.StoragePayloads;
import net.livingseasons.storage.StoragePayloads.Ask;
import net.livingseasons.storage.Vaults;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The ledger: everything in the storage on the left page, and crafting, orders and the inventory on the right one. */
public final class LedgerScreen extends StorageScreen<LedgerMenu> {
	public static final int ACROSS = 9, DOWN = 9, GRID_Y = 43;
	private static final int PANEL_X = SECOND + X, PANEL_Y = 85;

	private enum Page {
		THINGS, WORK, KEYS
	}

	private enum Order {
		NAME, COUNT, MOD
	}

	private static Order order = Order.COUNT;
	private static boolean smelt;
	private static String wanted = "";

	private Page page = Page.THINGS;
	private int first, seen = -1;
	private List<Entry> shown = List.of();
	private @Nullable EditBox search;
	private StoragePayloads.@Nullable State state;
	/** What the panel is about, and how many. */
	private @Nullable Entry chosen;
	private long many = 1;
	private boolean pulling, pressed;
	private int age;

	public LedgerScreen(LedgerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, true);
	}

	private void ask(Ask ask, int id, long count) {
		ClientPlayNetworking.send(new StoragePayloads.Do(menu.containerId, ask, id, count));
	}

	private void go(Page to) {
		page = to;
		first = 0;
		rebuildWidgets();
	}

	@Override
	protected void init() {
		super.init();
		state = menu.state;
		addRenderableWidget(new Tab(12, new ItemStack(Items.CHEST), t("page.things"), () -> page == Page.THINGS, () -> go(Page.THINGS)));
		addRenderableWidget(new Tab(39, new ItemStack(Items.CRAFTING_TABLE), t("page.work"), () -> page == Page.WORK, () -> go(Page.WORK)));
		addRenderableWidget(new Tab(66, new ItemStack(Vaults.KEY), t("page.keys"), () -> page == Page.KEYS, () -> go(Page.KEYS)));
		search = null;
		if (page == Page.THINGS) {
			things();
		} else if (page == Page.WORK) {
			work();
		} else {
			keys();
		}
		addRenderableWidget(new Wide(PANEL_X, 27, 22, 14, Component.literal("\u2716"), Seals.RED, () -> ask(Ask.CLEAR, 0, 0), plain(t("clear"))));
		addRenderableWidget(new Wide(PANEL_X, 45, 22, 14, Component.literal("\u270e"), BLUE, () -> ask(smelt ? Ask.WRITE_SMELT : Ask.WRITE, 0, 0), gold(t("write")), plain(t(smelt ? "write.smelt" : "write.craft"))));
		addRenderableWidget(new Flame(PANEL_X, 63));
		if (chosen != null) {
			panel();
		}
	}

	private void things() {
		search = new EditBox(font, leftPos + X + 4, topPos + 29, PAGE_W - 26, 10, t("search"));
		search.setMaxLength(50);
		search.setBordered(false);
		search.setTextColor(Seals.INK);
		search.setTextShadow(false);
		search.setHint(t("search").copy().withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(wanted);
		search.setResponder(s -> {
			wanted = s;
			first = 0;
			seen = -1;
		});
		addRenderableWidget(search);
		setInitialFocus(search);
		addRenderableWidget(new Sort());
	}

	private void work() {
		if (state == null) {
			return;
		}
		for (int i = 0; i < Math.min(8, state.orders().size()); i++) {
			StoragePayloads.Order o = state.orders().get(i);
			addRenderableWidget(new Wide(X + PAGE_W - 16, 32 + i * 22, 14, 14, Component.literal("\u2716"), Seals.RED, () -> ClientPlayNetworking.send(new StoragePayloads.About(menu.containerId, o.id(), true, false)), plain(t("order.cancel"))));
		}
	}

	private void keys() {
		if (state == null || !state.mine()) {
			return;
		}
		for (int i = 0; i < Math.min(6, state.friends().size()); i++) {
			StoragePayloads.Friend f = state.friends().get(i);
			addRenderableWidget(new Wide(X + PAGE_W - 62, 104 + i * 17, 60, 14, t(f.key() ? "key.take" : "key.give"), f.key() ? Seals.RED : Seals.GREEN,
				() -> ClientPlayNetworking.send(new StoragePayloads.About(menu.containerId, f.id(), false, !f.key()))));
		}
	}

	/** Asks how many of something. */
	private void panel() {
		int[] steps = {-64, -8, -1, 1, 8, 64};
		int x = PANEL_X;
		for (int step : steps) {
			int w = Math.abs(step) == 64 ? 24 : 18;
			addRenderableWidget(new Wide(x, PANEL_Y + 20, w, 13, Component.literal(step > 0 ? "+" + step : String.valueOf(step)), BLUE, () -> {
				many = Math.clamp(many == 1 && step > 1 ? step : many + step, 1, 100000);
				plan();
			}));
			x += w + (step == -1 ? 6 : 2);
		}
		addRenderableWidget(new Wide(PANEL_X + PAGE_W - 12, PANEL_Y, 12, 12, Component.literal("\u2716"), Seals.FADED, () -> choose(null), plain(t("back"))));
		int buttons = PANEL_Y + 35;
		boolean both = menu.sends && chosen.makes;
		if (menu.sends) {
			addRenderableWidget(new Wide(PANEL_X, buttons, both ? 79 : PAGE_W, 15, t("send"), Seals.GREEN, () -> {
				ask(Ask.QUICK, chosen.id, many);
				choose(null);
			}, plain(t("send.about"))));
		}
		if (chosen.makes) {
			addRenderableWidget(new Wide(both ? PANEL_X + 83 : PANEL_X, buttons, both ? 79 : PAGE_W, 15, t("make"), Seals.RED, () -> {
				ask(Ask.ORDER, chosen.id, many);
				choose(null);
			}, plain(t("make.about"))));
		}
	}

	private void choose(@Nullable Entry entry) {
		chosen = entry;
		many = 1;
		menu.planned = null;
		if (entry != null) {
			plan();
		}
		rebuildWidgets();
	}

	private void plan() {
		if (chosen != null && chosen.makes) {
			ask(Ask.PLAN, chosen.id, many);
		}
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		age++;
		// While shift is held nothing moves away under the mouse.
		if (menu.news != seen && !(minecraft.hasShiftDown() && seen >= 0)) {
			seen = menu.news;
			sort();
		}
		if (menu.state != null && !menu.state.equals(state)) {
			boolean anew = page != Page.THINGS && (state == null || !state.orders().equals(menu.state.orders()) || !state.friends().equals(menu.state.friends()));
			state = menu.state;
			if (anew) {
				rebuildWidgets();
			}
		}
	}

	private void sort() {
		String words = wanted.toLowerCase(Locale.ROOT).strip();
		List<Entry> out = new ArrayList<>();
		for (Entry e : menu.entries.values()) {
			if ((e.count > 0 || e.makes) && matches(e, words)) {
				out.add(e);
			}
		}
		Comparator<Entry> name = Comparator.comparing(e -> e.stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
		out.sort(switch (order) {
			case NAME -> name;
			case COUNT -> Comparator.<Entry>comparingLong(e -> -e.count).thenComparing(name);
			case MOD -> Comparator.<Entry, String>comparing(LedgerScreen::mod).thenComparing(name);
		});
		shown = out;
		first = Math.clamp(first, 0, last());
	}

	private static String mod(Entry e) {
		return BuiltInRegistries.ITEM.getKey(e.stack.getItem()).getNamespace();
	}

	/** Every word must be there: in the name, or after an @ in the name of the mod, or after a # in what the tooltip says. */
	private boolean matches(Entry e, String words) {
		if (words.isEmpty()) {
			return true;
		}
		String name = e.stack.getHoverName().getString().toLowerCase(Locale.ROOT);
		for (String word : words.split("\\s+")) {
			boolean has = word.startsWith("@") ? mod(e).contains(word.substring(1))
				: word.startsWith("#") ? getTooltipFromItem(minecraft, e.stack).stream().anyMatch(l -> l.getString().toLowerCase(Locale.ROOT).contains(word.substring(1)))
				: name.contains(word);
			if (!has) {
				return false;
			}
		}
		return true;
	}

	private int last() {
		return Math.max(0, (shown.size() + ACROSS - 1) / ACROSS - DOWN);
	}

	/** The thing under the mouse. */
	public @Nullable Entry at(double mouseX, double mouseY) {
		int x = (int) Math.floor(mouseX) - leftPos - X, y = (int) Math.floor(mouseY) - topPos - GRID_Y;
		if (page != Page.THINGS || x < 0 || y < 0 || x >= ACROSS * 18 || y >= DOWN * 18) {
			return null;
		}
		int i = (first + y / 18) * ACROSS + x / 18;
		return i < shown.size() ? shown.get(i) : null;
	}

	private boolean onGrid(double mouseX, double mouseY) {
		double x = mouseX - leftPos - X, y = mouseY - topPos - GRID_Y;
		return page == Page.THINGS && x >= 0 && y >= 0 && x < ACROSS * 18 && y < DOWN * 18;
	}

	// --- Drawing ---

	@Override
	void page(GuiGraphicsExtractor g) {
		heading(g, page == Page.THINGS ? title : t("page." + page.name().toLowerCase(Locale.ROOT)), W / 2, PAGE_W);
		switch (page) {
			case THINGS -> {
				g.fill(X, 26, X + PAGE_W, 40, 0x50B89C6C);
				g.outline(X, 26, PAGE_W, 14, TROUGH_EDGE);
				for (int i = 0; i < ACROSS * DOWN; i++) {
					frame(g, X - 1 + i % ACROSS * 18, GRID_Y - 1 + i / ACROSS * 18, 18, 18, SHEET);
				}
				if (shown.isEmpty()) {
					g.fill(X + 8, GRID_Y + 52, X + PAGE_W - 8, GRID_Y + 108, 0xFFE8D4A8);
					text(g, t(state == null ? "loading" : menu.entries.isEmpty() ? "empty" : "nothing"), X + 14, GRID_Y + 58, PAGE_W - 28, Seals.FADED, 5);
				}
				if (last() > 0) {
					int track = DOWN * 18, bar = Math.max(10, track * DOWN / (last() + DOWN)), at = (track - bar) * first / last();
					g.fill(X + PAGE_W + 1, GRID_Y, X + PAGE_W + 5, GRID_Y + track, TROUGH);
					g.fill(X + PAGE_W + 1, GRID_Y + at, X + PAGE_W + 5, GRID_Y + at + bar, TROUGH_EDGE);
				}
				if (state != null) {
					bar(g, X, 208, PAGE_W, state.room() == 0 ? 0 : (double) state.used() / state.room());
				}
			}
			case WORK -> {
				if (state == null || state.orders().isEmpty()) {
					text(g, t("order.none"), X + 2, 34, PAGE_W - 4, Seals.FADED, 14);
					return;
				}
				for (int i = 0; i < Math.min(8, state.orders().size()); i++) {
					StoragePayloads.Order o = state.orders().get(i);
					int y = 30 + i * 22;
					frame(g, X, y, 18, 18, SHEET);
					g.item(o.what().toStack(), X + 1, y + 1);
					g.text(font, t("order.left", brief(o.count() - o.left()), brief(o.count())), X + 22, y, Seals.INK, false);
					if (o.stuck()) {
						g.text(font, t("order.waits"), X + 22, y + 10, Seals.RED, false);
					} else {
						bar(g, X + 22, y + 11, 110, 0.79 * (o.count() - o.left()) / o.count());
					}
				}
				if (state.orders().size() > 8) {
					Seals.centered(g, font, t("order.more", state.orders().size() - 8), W / 2, 208, Seals.FADED);
				}
			}
			case KEYS -> {
				if (state == null) {
					return;
				}
				int y = 30;
				g.text(font, t("space.coffers", state.coffers()), X, y, Seals.INK, false);
				g.text(font, t("space.chests", state.chests()), X, y + 11, Seals.INK, false);
				g.text(font, t("space.used", String.format("%,d", state.used()), String.format("%,d", state.room())), X, y + 22, Seals.INK, false);
				bar(g, X, y + 34, PAGE_W, state.room() == 0 ? 0 : (double) state.used() / state.room());
				if (!state.mine()) {
					text(g, t("key.not_yours"), X, 78, PAGE_W, Seals.FADED, 4);
					return;
				}
				text(g, t(state.friends().isEmpty() ? "key.nobody" : "key.about"), X, 78, PAGE_W, Seals.FADED, state.friends().isEmpty() ? 6 : 2);
				for (int i = 0; i < Math.min(6, state.friends().size()); i++) {
					StoragePayloads.Friend f = state.friends().get(i);
					g.text(font, font.plainSubstrByWidth(f.name(), 94), X, 107 + i * 17, f.key() ? Seals.GREEN : Seals.INK, false);
				}
			}
		}
		right(g);
	}

	private void right(GuiGraphicsExtractor g) {
		heading(g, t(menu.sends ? "bring" : "craft"), SECOND + W / 2, PAGE_W);
		// An arrow to the result.
		int ax = SECOND + 106, ay = 49;
		g.fill(ax, ay + 3, ax + 14, ay + 6, TROUGH_EDGE);
		for (int i = 0; i < 5; i++) {
			g.fill(ax + 14 + i, ay + i, ax + 15 + i, ay + 9 - i, TROUGH_EDGE);
		}
		if (chosen == null) {
			text(g, t(menu.sends ? "hint.send" : "hint"), PANEL_X, PANEL_Y + 2, PAGE_W, Seals.FADED, 5);
			return;
		}
		g.item(chosen.stack, PANEL_X, PANEL_Y);
		Component name = Seals.heading(font, Component.empty().append(many + " ").append(chosen.stack.getHoverName()), PAGE_W);
		g.text(font, font.plainSubstrByWidth(name.getString(), PAGE_W - 36), PANEL_X + 20, PANEL_Y + 4, Seals.INK, false);
	}

	/** What an order takes goes above the button, as small things in a row. */
	private void needs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		StoragePayloads.Planned plan = menu.planned;
		if (chosen == null || !chosen.makes || plan == null || plan.id() != chosen.id || plan.count() != many) {
			return;
		}
		List<Component> lines = new ArrayList<>();
		lines.add(gold(t(plan.works() ? "plan.works" : "plan.lacks")));
		for (StoragePayloads.Need need : plan.needs()) {
			if (lines.size() > 12) {
				lines.add(plain(Component.literal("...")));
				break;
			}
			lines.add(Component.literal(brief(need.count()) + " ").append(need.what().toStack().getHoverName()).withStyle(need.lacks() ? ChatFormatting.RED : ChatFormatting.GREEN));
		}
		int x = mouseX - leftPos - PANEL_X, y = mouseY - topPos - PANEL_Y;
		if (x >= 0 && x < PAGE_W - 14 && y >= 0 && y < 52) {
			tooltip(g, lines, mouseX, mouseY);
		}
	}

	@Override
	public void extractContents(GuiGraphicsExtractor g) {
		if (page == Page.THINGS) {
			for (int i = 0; i < ACROSS * DOWN && first * ACROSS + i < shown.size(); i++) {
				Entry e = shown.get(first * ACROSS + i);
				int x = leftPos + X + i % ACROSS * 18, y = topPos + GRID_Y + i / ACROSS * 18;
				g.fakeItem(e.stack, x, y);
				g.itemDecorations(font, e.stack, x, y, "");
				if (e.count > 1 || e.count == 0) {
					amount(g, e.count == 0 ? "+" : brief(e.count), x, y, e.count == 0 ? 0xFFFFD060 : 0xFFFFFFFF);
				}
				if (e == chosen) {
					g.outline(x - 1, y - 1, 18, 18, Seals.RED);
				}
			}
			Entry over = at(g.mouseX(), g.mouseY());
			if (over != null || onGrid(g.mouseX(), g.mouseY())) {
				int x = leftPos + X + (g.mouseX() - leftPos - X) / 18 * 18, y = topPos + GRID_Y + (g.mouseY() - topPos - GRID_Y) / 18 * 18;
				g.fill(x, y, x + 16, y + 16, 0x60FFFFFF);
			}
		}
		super.extractContents(g);
	}

	@Override
	void hints(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Entry over = at(mouseX, mouseY);
		if (over != null && menu.getCarried().isEmpty()) {
			List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, over.stack));
			lines.add(gold(t("there", String.format("%,d", over.count))));
			if (over.makes) {
				lines.add(plain(t(over.count == 0 ? "can_make.click" : "can_make")));
			}
			g.setTooltipForNextFrame(font, lines, over.stack.getTooltipImage(), mouseX, mouseY);
			return;
		}
		int x = mouseX - leftPos, y = mouseY - topPos;
		if (page == Page.THINGS && state != null && x >= X && x < X + PAGE_W && y >= 206 && y < 216) {
			tooltip(g, List.of(t("space.used", String.format("%,d", state.used()), String.format("%,d", state.room())).copy().withStyle(ChatFormatting.WHITE)), mouseX, mouseY);
			return;
		}
		needs(g, mouseX, mouseY);
	}

	// --- Input ---

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (page == Page.THINGS) {
			double x = event.x() - leftPos - X, y = event.y() - topPos - GRID_Y;
			if (last() > 0 && x >= PAGE_W && x < PAGE_W + 7 && y >= 0 && y < DOWN * 18) {
				pulling = true;
				pull(event.y());
				return true;
			}
			if (search != null && event.isRightMouse() && x >= 0 && x < PAGE_W - 18 && y >= -17 && y < -3) {
				search.setValue("");
				setFocused(search);
				return true;
			}
			if (onGrid(event.x(), event.y())) {
				pressed = true;
				click(event);
				return true;
			}
		}
		return super.mouseClicked(event, twice);
	}

	private void click(MouseButtonEvent event) {
		Entry e = at(event.x(), event.y());
		if (!menu.getCarried().isEmpty() && !event.isMiddleMouse()) {
			// A right click on more of the same takes one more, everything else puts things in.
			if (event.isRightMouse() && e != null && e.what.matches(menu.getCarried()) && event.hasShiftDown()) {
				ask(Ask.ONE, e.id, 1);
			} else {
				ask(event.isRightMouse() ? Ask.PUT_ONE : Ask.PUT, 0, 0);
			}
			return;
		}
		if (e == null) {
			return;
		}
		if (event.isMiddleMouse() || e.count == 0 || menu.sends && !event.hasShiftDown()) {
			if (e.makes || menu.sends) {
				choose(e);
			}
		} else if (event.hasShiftDown()) {
			ask(Ask.QUICK, e.id, e.stack.getMaxStackSize());
		} else {
			ask(event.isRightMouse() ? Ask.HALF : Ask.STACK, e.id, 1);
		}
	}

	private void pull(double y) {
		first = Math.clamp(Math.round((y - topPos - GRID_Y - 5) / (DOWN * 18 - 10) * last()), 0, last());
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (pulling) {
			pull(event.y());
			return true;
		}
		return pressed || super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (pulling) {
			pulling = false;
			return true;
		}
		if (pressed) {
			// The click that took something must not drop it again.
			pressed = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (page == Page.THINGS && x < leftPos + SECOND) {
			first = Math.clamp(first - (int) Math.signum(dy), 0, last());
			return true;
		}
		return super.mouseScrolled(x, y, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// While someone writes, the key for the inventory is only a letter.
		if (search != null && search.isFocused() && !event.isEscape()) {
			return search.keyPressed(event) || true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		return search != null && search.isFocused() ? search.charTyped(event) : super.charTyped(event);
	}

	// --- Buttons ---

	private final class Sort extends PageButton {
		Sort() {
			super(X + PAGE_W - 17, 27, 16, 12, t("sort"));
			tell();
		}

		private void tell() {
			about = List.of(gold(t("sort")), plain(t("sort." + order.name().toLowerCase(Locale.ROOT))));
		}

		@Override
		public void onPress(net.minecraft.client.input.InputWithModifiers input) {
			order = Order.values()[(order.ordinal() + 1) % Order.values().length];
			tell();
			seen = -1;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + h, lit() ? 0xB0F6D676 : 0x302C4E8E);
			if (order == Order.COUNT) {
				for (int i = 0; i < 3; i++) {
					g.fill(x + 3, y + 2 + i * 3, x + 13 - i * 3, y + 4 + i * 3, BLUE);
				}
			} else {
				Seals.centered(g, font, Component.literal(order == Order.NAME ? "Az" : "@"), x + w / 2, y + 2, BLUE);
			}
		}
	}

	/** Whether a scroll is written for a crafting table or for a furnace. */
	private final class Flame extends PageButton {
		Flame(int x, int y) {
			super(x, y, 22, 16, t("write.where"));
			about = List.of(gold(t("write.where")), plain(t(smelt ? "write.smelt" : "write.craft")));
		}

		@Override
		public void onPress(net.minecraft.client.input.InputWithModifiers input) {
			smelt = !smelt;
			rebuildWidgets();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + h, lit() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(x, y, w, h, BLUE);
			g.item(new ItemStack(smelt ? Items.FURNACE : Items.CRAFTING_TABLE), x + 3, y);
		}
	}
}
