package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.TradePayloads.TradeAsk;
import net.livingseasons.work.TradePayloads.TradePage;
import net.livingseasons.work.TradePayloads.TradePage.Ware;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** What the traders of a village may sell and what they should bring, and how the last trips went. */
public final class TradeScreen extends BookScreen {
	/** How much stays at home, and how much there should be. -1 is off. */
	private static final int[] KEEP = {-1, 0, 64, 128, 256, 512, 1024}, WANT = {0, 16, 32, 64, 128, 256, 512};
	private static final int ACROSS = 9, GRID = 64, DOWN = 7;
	private static boolean buy;
	private TradePage page;
	private int age;

	TradeScreen(TradePage page) {
		super(Component.translatable("livingseasons.trade"));
		this.page = page;
	}

	void update(TradePage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	private void turn(boolean to) {
		buy = to;
		rebuildWidgets();
	}

	@Override
	void build() {
		addRenderableWidget(new WordButton(LEFT + 1, 40, 78, Component.translatable("livingseasons.trade.sell"), buy ? Seals.FADED : Seals.GREEN, () -> turn(false)));
		addRenderableWidget(new WordButton(LEFT + 84, 40, 78, Component.translatable("livingseasons.trade.buy"), buy ? BLUE : Seals.FADED, () -> turn(true)));
		List<Ware> wares = page.wares().stream().filter(w -> w.buy() == buy).toList();
		for (int i = 0; i < Math.min(wares.size(), ACROSS * DOWN); i++) {
			addRenderableWidget(new WareButton(LEFT + i % ACROSS * 18, GRID + i / ACROSS * 18, wares.get(i)));
		}
		addRenderableWidget(new WordButton(RIGHT, 192, 78, Component.translatable("livingseasons.store"), BLUE, () -> WorkPages.ask(WorkPages.openStore()), plain(Component.translatable("livingseasons.store.about"))));
		addRenderableWidget(new WordButton(RIGHT + 84, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
	}

	@Override
	public void tick() {
		super.tick();
		if (++age % 60 == 0) {
			WorkPages.ask(new TradeAsk());
		}
	}

	private static int step(int[] all, int now, boolean down) {
		int at = 0;
		while (at < all.length - 1 && all[at] < now) {
			at++;
		}
		return all[Math.floorMod(at + (down ? -1 : 1), all.length)];
	}

	private static Component[] about(Ware w) {
		List<Component> all = new ArrayList<>();
		all.add(Component.translatable("livingseasons.store.count", w.have()));
		if (w.buy()) {
			all.add(plain(Component.translatable("livingseasons.trade.buys", w.per())));
			all.add(w.much() > 0 ? Component.translatable("livingseasons.trade.want", w.much()) : Component.translatable("livingseasons.trade.want.none"));
		} else {
			all.add(plain(Component.translatable("livingseasons.trade.sells", w.per())));
			if (w.now() < 97) {
				all.add(Component.translatable("livingseasons.trade.now", w.now()).withStyle(net.minecraft.ChatFormatting.RED));
			}
			all.add(w.much() < 0 ? Component.translatable("livingseasons.trade.keep.off") : w.much() == 0 ? Component.translatable("livingseasons.trade.keep.none") : Component.translatable("livingseasons.trade.keep", w.much()));
		}
		all.add(plain(Component.translatable("livingseasons.board.click")));
		return all.toArray(Component[]::new);
	}

	private final class WareButton extends ItemButton {
		private final Ware ware;

		WareButton(int x, int y, Ware ware) {
			super(x, y, new ItemStack(ware.item()), ware.much() <= 0 ? "" : brief(ware.much()), (right, shift) -> WorkPages.ask(new TradeAsk(ware.item(), ware.buy(), shift ? ware.buy() ? 0 : -1 : step(ware.buy() ? WANT : KEEP, ware.much(), right))), about(ware));
			this.ware = ware;
		}

		private boolean chosen() {
			return ware.buy() ? ware.much() > 0 : ware.much() >= 0;
		}

		@Override
		int edge() {
			return chosen() ? ware.buy() ? BLUE : Seals.GREEN : TROUGH_EDGE;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			super.drawInBook(g);
			if (chosen()) {
				g.outline(bookX + 1, bookY + 1, 16, 16, edge());
			} else if (!lit()) {
				g.fill(bookX + 1, bookY + 1, bookX + 17, bookY + 17, 0x70D8C49A);
			}
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.trade"), LEFT);
		text(g, Component.translatable(buy ? "livingseasons.trade.buy.how" : "livingseasons.trade.sell.how"), LEFT + 2, 193, PAGE_W - 4, Seals.FADED, 2);
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.trade.trips"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		int y = 43;
		if (!page.store() || !page.trader()) {
			y = text(g, Component.translatable(page.store() ? "livingseasons.trade.no_trader" : "livingseasons.board.no_store"), RIGHT + 4, y, PAGE_W - 8, Seals.RED, 4) + 4;
		}
		if (page.news().isEmpty()) {
			text(g, Component.translatable("livingseasons.trade.how"), RIGHT + 4, y, PAGE_W - 8, Seals.INK, 13);
			return;
		}
		for (Component line : page.news()) {
			if (y > 170) {
				break;
			}
			y = text(g, line, RIGHT + 4, y, PAGE_W - 8, Seals.INK, 3) + 4;
		}
	}
}
