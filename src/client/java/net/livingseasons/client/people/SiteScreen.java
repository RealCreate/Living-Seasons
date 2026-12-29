package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.BuildPayloads.SiteAsk;
import net.livingseasons.work.BuildPayloads.SitePage;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The builder's chest: how far a building is, and what it still needs. */
public final class SiteScreen extends BookScreen {
	private SitePage page;
	private int age;
	/** To stop takes a second click. */
	private boolean stopping;

	SiteScreen(SitePage page) {
		super(Component.translatable("block.livingseasons.builders_chest"));
		this.page = page;
	}

	void update(SitePage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	@Override
	void build() {
		addRenderableWidget(new WordButton(RIGHT + 6, 168, 150, Component.translatable("livingseasons.build.give"), Seals.GREEN, () -> WorkPages.ask(new SiteAsk(page.chest(), SiteAsk.Wish.GIVE)),
			plain(Component.translatable("livingseasons.build.give.about"))));
		addRenderableWidget(new WordButton(RIGHT + 6, 190, 150, Component.translatable("livingseasons.build." + (stopping ? "stop_sure" : "stop")), stopping ? Seals.RED : Seals.FADED, () -> {
			if (stopping) {
				WorkPages.ask(new SiteAsk(page.chest(), SiteAsk.Wish.STOP));
				onClose();
			} else {
				stopping = true;
				rebuildWidgets();
			}
		}, plain(Component.translatable("livingseasons.build.stop.about"))));
		for (int i = 0; i < page.given().size(); i++) {
			Stuff stuff = Stuff.values()[page.given().get(i).stuff()];
			hint(RIGHT, 42 + i * 23, PAGE_W, 22, gold(Component.translatable(stuff.key())), plain(Component.translatable(stuff.key() + ".about")),
				plain(Component.translatable("livingseasons.build.in_store", count(stuff, page.given().get(i).store()))));
		}
	}

	private static int count(Stuff stuff, int n) {
		return stuff == Stuff.WOOD ? (n + 3) / 4 : n;
	}

	@Override
	public void tick() {
		super.tick();
		if (++age % 40 == 0) {
			WorkPages.ask(new SiteAsk(page.chest(), SiteAsk.Wish.OPEN));
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable(page.print().model().key()), LEFT);
		PlansScreen.picture(g, BuildPages.picture(page.print()).id, LEFT, 38, PAGE_W, PAGE_W * BuildPages.PICTURE_H / BuildPages.PICTURE_W);
		Seals.centered(g, font, Component.translatable("livingseasons.build.progress", page.done()), LEFT + PAGE_W / 2, 146, Seals.INK);
		g.fill(LEFT + 8, 158, LEFT + 154, 166, TROUGH_EDGE);
		g.fill(LEFT + 9, 159, LEFT + 153, 165, TROUGH);
		g.fill(LEFT + 9, 159, LEFT + 9 + 144 * page.done() / 100, 165, Seals.GREEN);
		text(g, page.workers().isEmpty() ? Component.translatable("livingseasons.build.nobody") : Component.translatable("livingseasons.build.workers", String.join(", ", page.workers())), LEFT + 6, 174, PAGE_W - 12,
			page.workers().isEmpty() ? Seals.RED : Seals.FADED, 4);
		title(g, Component.translatable("livingseasons.build.needs"), RIGHT);
		for (int i = 0; i < page.given().size(); i++) {
			SitePage.Need need = page.given().get(i);
			Stuff stuff = Stuff.values()[need.stuff()];
			int y = 42 + i * 23, have = Math.min(need.have(), need.all());
			boolean enough = have >= need.all();
			g.item(new ItemStack(stuff.icon), RIGHT + 4, y + 1);
			g.text(font, Component.translatable(stuff.key()), RIGHT + 25, y, Seals.INK, false);
			Component count = Component.literal(count(stuff, have) + " / " + count(stuff, need.all()));
			g.text(font, count, RIGHT + PAGE_W - 6 - font.width(count), y, enough ? Seals.GREEN : have + need.store() >= need.all() ? Seals.INK : Seals.RED, false);
			bar(g, RIGHT + 25, y + 11, PAGE_W - 31, need.all() == 0 ? 100 : have * 100 / need.all());
		}
	}

	@Override
	public void removed() {
		super.removed();
		BuildPages.closed();
	}
}
