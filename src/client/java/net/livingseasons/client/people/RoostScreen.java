package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.work.TradePayloads.RoostAsk;
import net.livingseasons.work.TradePayloads.RoostPage;
import net.livingseasons.work.TradePayloads.RoostPage.Guest;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The dragons that stay in a village: how they are, and what each of them gets to eat. */
public final class RoostScreen extends BookScreen {
	private static final int TOP = 42, ROW = 40, SHOWN = 4;
	private RoostPage page;
	private int first, age;

	RoostScreen(RoostPage page) {
		super(Component.translatable("livingseasons.roost"));
		this.page = page;
	}

	void update(RoostPage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	private static Component food(int diet) {
		return diet < 0 ? Component.translatable("livingseasons.roost.meat") : Component.translatable("livingseasons.roost.food", Component.translatable("livingseasons.roost.kind." + DragonKind.values()[diet].getSerializedName()));
	}

	@Override
	void build() {
		first = Math.clamp(first, 0, Math.max(0, page.dragons().size() - SHOWN));
		for (int i = 0; i < Math.min(SHOWN, page.dragons().size() - first); i++) {
			Guest d = page.dragons().get(first + i);
			int kinds = DragonKind.values().length + 1, next = (d.diet() + 2) % kinds - 1;
			WordButton food = new WordButton(LEFT + 60, TOP + i * ROW + 21, 100, 14, food(d.diet()), d.diet() < 0 ? Seals.INK : d.kind().ordinal() == d.diet() ? Seals.GREEN : Seals.RED, () -> WorkPages.ask(new RoostAsk(d.id(), next)),
				plain(Component.translatable(d.diet() < 0 ? "livingseasons.roost.meat.about" : d.kind().ordinal() == d.diet() ? "livingseasons.roost.same.about" : d.growth() < 1 ? "livingseasons.roost.turns.about" : "livingseasons.roost.grown.about")),
				plain(Component.translatable(d.mine() ? "livingseasons.roost.click" : "livingseasons.roost.not_yours", d.owner())));
			food.active = d.mine();
			addRenderableWidget(food);
			if (!d.mine()) {
				hint(LEFT + 60, TOP + i * ROW + 21, 100, 14, Component.translatable("livingseasons.roost.not_yours", d.owner()));
			}
			hint(LEFT, TOP + i * ROW, PAGE_W, 20, gold(Component.literal(d.name())), d.kind().title(), plain(Component.translatable("livingseasons.roost.health", d.health())),
				plain(d.growth() >= 3 ? Component.translatable("livingseasons.roost.full_size") : d.growth() >= 1 ? Component.translatable("livingseasons.roost.large", Math.round((d.growth() - 1) * 50)) : Component.translatable("livingseasons.roost.growth", Math.round(d.growth() * 100))),
				plain(d.scales() < 0 ? Component.translatable("livingseasons.roost.no_scales") : d.scales() == 0 ? Component.translatable("livingseasons.roost.loose") : Component.translatable("livingseasons.roost.scales", d.scales())));
		}
		addRenderableWidget(new WordButton(RIGHT, 192, 78, Component.translatable("livingseasons.store"), BLUE, () -> WorkPages.ask(WorkPages.openStore()), plain(Component.translatable("livingseasons.store.about"))));
		addRenderableWidget(new WordButton(RIGHT + 84, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
	}

	@Override
	public void tick() {
		super.tick();
		if (++age % 60 == 0) {
			WorkPages.ask(new RoostAsk(-1, -1));
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.roost"), LEFT);
		if (page.dragons().isEmpty()) {
			text(g, Component.translatable("livingseasons.roost.empty"), LEFT + 6, 46, PAGE_W - 12, Seals.FADED, 8);
		}
		for (int i = 0; i < Math.min(SHOWN, page.dragons().size() - first); i++) {
			Guest d = page.dragons().get(first + i);
			int y = TOP + i * ROW;
			g.fill(LEFT + 1, y + 1, LEFT + 7, y + 9, 0xFF000000 | d.kind().color);
			g.outline(LEFT + 1, y + 1, 6, 8, TROUGH_EDGE);
			g.text(font, Seals.cut(font, d.name(), PAGE_W - 14), LEFT + 11, y + 1, Seals.INK, false);
			bar(g, LEFT + 1, y + 12, 158, d.health());
			g.text(font, Component.translatable("livingseasons.roost.eats"), LEFT + 1, y + 25, Seals.FADED, false);
		}
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.roost.care"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		int y = 43;
		if (!page.roost() || !page.keeper()) {
			y = text(g, Component.translatable(page.roost() ? "livingseasons.roost.no_keeper" : "livingseasons.roost.none"), RIGHT + 4, y, PAGE_W - 8, Seals.RED, 4) + 4;
		}
		y = text(g, Component.translatable("livingseasons.roost.meals", page.food()), RIGHT + 4, y, PAGE_W - 8, page.food() < 10 ? Seals.RED : Seals.GREEN, 2) + 4;
		text(g, Component.translatable("livingseasons.roost.how"), RIGHT + 4, y, PAGE_W - 8, Seals.INK, 11);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		first += dy < 0 ? 1 : -1;
		rebuildWidgets();
		return true;
	}
}
