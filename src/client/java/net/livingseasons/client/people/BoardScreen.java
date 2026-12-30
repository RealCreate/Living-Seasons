package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.WorkPayloads.BoardAsk;
import net.livingseasons.work.WorkPayloads.BoardPage;
import net.livingseasons.work.WorkPayloads.BoardPage.Order;
import net.livingseasons.work.WorkPayloads.BoardPage.Someone;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The job board: what the village should always have, and who is doing what. */
public final class BoardScreen extends BookScreen {
	private static final int[] AMOUNTS = {0, 32, 64, 128, 256, 512, 1024};
	private static final int ROW = 21, SHOWN = 7, TOP = 42, GRID = 53;
	private BoardPage page;
	private int first, age;

	BoardScreen(BoardPage page) {
		super(Component.translatable("livingseasons.board"));
		this.page = page;
	}

	void update(BoardPage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	@Override
	void build() {
		first = Math.clamp(first, 0, Math.max(0, page.workers().size() - SHOWN));
		for (int i = 0; i < page.orders().size(); i++) {
			addRenderableWidget(new Wanted(LEFT + i % 9 * 18, GRID + i / 9 * 18, page.orders().get(i)));
		}
		addRenderableWidget(new WordButton(RIGHT, 192, 64, Component.translatable("livingseasons.store"), BLUE, () -> WorkPages.ask(WorkPages.openStore()), plain(Component.translatable("livingseasons.store.about"))));
		addRenderableWidget(new WordButton(RIGHT + 67, 192, 42, Component.translatable("livingseasons.trade"), Seals.GREEN, () -> WorkPages.ask(new net.livingseasons.work.TradePayloads.TradeAsk()), plain(Component.translatable("livingseasons.trade.about"))));
		addRenderableWidget(new WordButton(RIGHT + 112, 192, 50, Component.translatable("livingseasons.roost"), Seals.RED, () -> WorkPages.ask(new net.livingseasons.work.TradePayloads.RoostAsk(-1, -1)), plain(Component.translatable("livingseasons.roost.about"))));
		for (int i = 0; i < Math.min(SHOWN, page.workers().size() - first); i++) {
			Someone w = page.workers().get(first + i);
			hint(RIGHT, TOP + i * ROW, PAGE_W, ROW - 1, gold(Component.literal(w.name())), Component.translatable("livingseasons.work.is", Component.translatable(w.rank().key()), Component.translatable(w.job().key())), plain(w.doing()));
		}
	}

	@Override
	public void tick() {
		super.tick();
		// They go on working while you look.
		if (++age % 60 == 0) {
			WorkPages.ask(WorkPages.openBoard());
		}
	}

	private static int step(int want, boolean down) {
		int at = 0;
		while (at < AMOUNTS.length - 1 && AMOUNTS[at] < want) {
			at++;
		}
		return AMOUNTS[Math.floorMod(at + (down ? -1 : 1), AMOUNTS.length)];
	}

	private final class Wanted extends ItemButton {
		private final Order order;

		Wanted(int x, int y, Order order) {
			super(x, y, new ItemStack(order.item()), order.want() == 0 ? "" : brief(order.want()), (right, shift) -> WorkPages.ask(new BoardAsk(order.item(), shift ? 0 : step(order.want(), right))),
				Component.translatable("livingseasons.store.count", order.have()), Component.translatable(order.want() == 0 ? "livingseasons.board.no_order" : "livingseasons.board.order", order.want()),
				plain(Component.translatable("livingseasons.board.by", Component.translatable(order.job().key()))), plain(Component.translatable("livingseasons.board.click")));
			this.order = order;
		}

		@Override
		int edge() {
			return order.want() == 0 ? TROUGH_EDGE : order.have() < order.want() ? Seals.RED : Seals.GREEN;
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.board"), LEFT);
		if (!page.store() || page.meals() >= 0) {
			text(g, page.store() ? Component.translatable("livingseasons.board.food", page.meals()) : Component.translatable("livingseasons.board.no_store"), LEFT + 2, 42, PAGE_W - 4,
				!page.store() || page.meals() < 2 ? Seals.RED : Seals.GREEN, 1);
		} else {
			text(g, Component.translatable("livingseasons.board.how"), LEFT + 2, 42, PAGE_W - 4, Seals.INK, 1);
		}
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.board.workers"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		if (page.workers().isEmpty()) {
			text(g, Component.translatable("livingseasons.board.nobody"), RIGHT + 6, 48, PAGE_W - 12, Seals.FADED, 8);
		}
		for (int i = 0; i < Math.min(SHOWN, page.workers().size() - first); i++) {
			Someone w = page.workers().get(first + i);
			int top = TOP + i * ROW;
			g.pose().pushMatrix();
			g.pose().translate(RIGHT + 2, top + 1);
			g.pose().scale(2, 2);
			PeopleClient.face(g, w.woman(), false, w.look(), 0, 0);
			g.pose().popMatrix();
			g.text(font, Seals.cut(font, w.name(), PAGE_W - 42), RIGHT + 22, top + 2, Seals.INK, false);
			g.text(font, Seals.cut(font, w.doing().getString(), PAGE_W - 42), RIGHT + 22, top + 11, Seals.FADED, false);
			g.item(new ItemStack(w.job().icon), RIGHT + PAGE_W - 18, top + 1);
		}
		if (page.workers().size() > SHOWN) {
			int track = SHOWN * ROW - 2, bar = Math.max(8, track * SHOWN / page.workers().size()), at = (track - bar) * first / (page.workers().size() - SHOWN);
			g.fill(RIGHT + PAGE_W + 1, TOP, RIGHT + PAGE_W + 3, TOP + track, TROUGH);
			g.fill(RIGHT + PAGE_W + 1, TOP + at, RIGHT + PAGE_W + 3, TOP + at + bar, TROUGH_EDGE);
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		first += dy < 0 ? 1 : -1;
		rebuildWidgets();
		return true;
	}
}
