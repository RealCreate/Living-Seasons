package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.WorkPayloads.Stock;
import net.livingseasons.work.WorkPayloads.StoreAsk;
import net.livingseasons.work.WorkPayloads.StorePage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** Everything in the storehouse on one page, with a search. What the player carries is on the other, a click puts it away. */
public final class StoreScreen extends BookScreen {
	private static final int ACROSS = 9, DOWN = 7, TOP = 58;
	private StorePage page;
	private String wanted = "";
	private int first, carried;
	private boolean stale;
	private @Nullable EditBox search;

	StoreScreen(StorePage page) {
		super(Component.translatable("livingseasons.store"));
		this.page = page;
	}

	void update(StorePage fresh) {
		page = fresh;
		stale = true;
	}

	private List<Stock> shown() {
		String words = wanted.toLowerCase(Locale.ROOT).strip();
		return words.isEmpty() ? page.stock() : page.stock().stream().filter(s -> s.one().getHoverName().getString().toLowerCase(Locale.ROOT).contains(words)).toList();
	}

	@Override
	void build() {
		stale = false;
		carried = packed();
		List<Stock> all = shown();
		int rows = (all.size() + ACROSS - 1) / ACROSS;
		first = Math.clamp(first, 0, Math.max(0, rows - DOWN));
		int cursor = search == null ? wanted.length() : search.getCursorPosition();
		search = new EditBox(font, originX + Math.round((LEFT + 5) * scale), originY + Math.round(45 * scale), Math.round((PAGE_W - 10) * scale), 10, Component.translatable("livingseasons.store.search"));
		search.setMaxLength(40);
		search.setBordered(false);
		search.setTextColor(Seals.INK);
		search.setTextShadow(false);
		search.setHint(Component.translatable("livingseasons.store.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(wanted);
		search.setCursorPosition(cursor);
		search.setHighlightPos(cursor);
		search.setResponder(s -> {
			if (!s.equals(wanted)) {
				wanted = s;
				first = 0;
				stale = true;
			}
		});
		addRenderableWidget(search);
		setInitialFocus(search);
		for (int i = 0; i < Math.min(ACROSS * DOWN, all.size() - first * ACROSS); i++) {
			Stock s = all.get(first * ACROSS + i);
			addRenderableWidget(new ItemButton(LEFT + i % ACROSS * 18, TOP + i / ACROSS * 18, s.one(), brief(s.count()), (right, shift) ->
				WorkPages.ask(new StoreAsk(StoreAsk.Wish.TAKE, s.one(), Math.min(s.count(), right ? 1 : s.one().getMaxStackSize() * (shift ? 9 : 1)))),
				Component.translatable("livingseasons.store.count", s.count()), plain(Component.translatable("livingseasons.store.take"))));
		}
		pack(RIGHT, 45, place -> WorkPages.ask(new StoreAsk(StoreAsk.Wish.PUT, ItemStack.EMPTY, place)), s -> true, plain(Component.translatable("livingseasons.store.put")));
		addRenderableWidget(new WordButton(RIGHT, 192, 78, Component.translatable("livingseasons.store.put_all"), Seals.GREEN, () -> WorkPages.ask(new StoreAsk(StoreAsk.Wish.PUT_ALL, ItemStack.EMPTY, 0)),
			plain(Component.translatable("livingseasons.store.put_all.about"))));
		addRenderableWidget(new WordButton(RIGHT + 84, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
	}

	@Override
	public void tick() {
		super.tick();
		if (stale || packed() != carried) {
			rebuildWidgets();
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.literal(page.town()), LEFT);
		g.fill(LEFT, 41, LEFT + PAGE_W, 55, 0x50B89C6C);
		g.outline(LEFT, 41, PAGE_W, 14, TROUGH_EDGE);
		List<Stock> all = shown();
		int rows = (all.size() + ACROSS - 1) / ACROSS;
		if (all.isEmpty()) {
			text(g, Component.translatable(page.stock().isEmpty() ? "livingseasons.store.empty" : "livingseasons.store.nothing"), LEFT + 6, 66, PAGE_W - 12, Seals.FADED, 8);
		}
		if (rows > DOWN) {
			int track = DOWN * 18, bar = Math.max(8, track * DOWN / rows), at = (track - bar) * first / (rows - DOWN);
			g.fill(LEFT + PAGE_W + 1, TOP, LEFT + PAGE_W + 3, TOP + track, TROUGH);
			g.fill(LEFT + PAGE_W + 1, TOP + at, LEFT + PAGE_W + 3, TOP + at + bar, TROUGH_EDGE);
		}
		Seals.centered(g, font, Component.translatable("livingseasons.store.free", page.free(), page.slots()), LEFT + PAGE_W / 2, 190, page.free() < 6 ? Seals.RED : Seals.INK);

		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.store.pack"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		int y = 128;
		y = text(g, Component.translatable("livingseasons.store.how"), RIGHT + 4, y, PAGE_W - 8, Seals.FADED, 4) + 3;
		if (page.meals() >= 0) {
			text(g, Component.translatable("livingseasons.board.food", page.meals()), RIGHT + 4, y, PAGE_W - 8, page.meals() < 2 ? Seals.RED : Seals.GREEN, 2);
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		first += dy < 0 ? 1 : -1;
		rebuildWidgets();
		return true;
	}
}
