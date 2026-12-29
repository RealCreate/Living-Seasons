package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.villagers.VillageJobs;
import net.livingseasons.people.FamilyPayloads.FamilyAsk;
import net.livingseasons.people.PeoplePayloads.HomeAsk;
import net.livingseasons.people.PeoplePayloads.HomePage;
import net.livingseasons.people.PeoplePayloads.HomePage.Dweller;
import net.livingseasons.people.PeoplePayloads.HomePage.May;
import net.livingseasons.people.Person;
import net.livingseasons.work.BuildPayloads.GrowAsk;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** A village as a place to live: how it is doing on the left page, with moving in and out, and its people on the right. */
public final class HomeScreen extends BookScreen {
	private static final int ROW = 21, SHOWN = 7, TOP = 42;
	private HomePage page;
	private int first;
	/** Moving out takes a second click. */
	private boolean leaving;

	HomeScreen(HomePage page) {
		super(Component.translatable("livingseasons.home"));
		this.page = page;
	}

	void update(HomePage fresh) {
		page = fresh;
		leaving = false;
		rebuildWidgets();
	}

	@Override
	void build() {
		first = Math.clamp(first, 0, Math.max(0, page.people().size() - SHOWN));
		if (!page.mayor().isEmpty() && page.may() != May.NOT_HERE && page.may() != May.LIVES_HERE) {
			addRenderableWidget(new WordButton(LEFT + 21, 186, 120, Component.translatable("livingseasons.home.find_mayor"), Seals.GREEN, () -> {
				onClose();
				PeopleClient.ask(HomeAsk.Wish.FIND_MAYOR);
			}, plain(Component.translatable("livingseasons.home.find_mayor.about", page.mayor()))));
		} else if (page.may() == May.MOVE_IN || page.may() == May.MOVE_HERE) {
			addRenderableWidget(new WordButton(LEFT + 21, 186, 120, Component.translatable("livingseasons.home." + (page.may() == May.MOVE_IN ? "move_in" : "move_here")), Seals.GREEN, () -> PeopleClient.ask(HomeAsk.Wish.MOVE_IN),
				plain(page.may() == May.MOVE_IN ? Component.translatable("livingseasons.home.move_in.about") : Component.translatable("livingseasons.home.move_here.about", page.home()))));
		} else if (page.may() == May.LIVES_HERE) {
			addRenderableWidget(new WordButton(LEFT + 1, 164, 78, Component.translatable("livingseasons.store"), BLUE, () -> WorkPages.ask(WorkPages.openStore()), plain(Component.translatable("livingseasons.store.about"))));
			addRenderableWidget(new WordButton(LEFT + 84, 164, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
			addRenderableWidget(new WordButton(LEFT + 1, 186, 51, Component.translatable("livingseasons.grow"), Seals.GREEN, () -> WorkPages.ask(new GrowAsk(GrowAsk.Wish.OPEN)), plain(Component.translatable("livingseasons.grow.about"))));
			addRenderableWidget(new WordButton(LEFT + 56, 186, 51, Component.translatable("livingseasons.families"), Seals.RED, () -> WorkPages.ask(new FamilyAsk(FamilyAsk.Wish.OPEN, -1, -1)), plain(Component.translatable("livingseasons.families.about"))));
			addRenderableWidget(new WordButton(LEFT + 111, 186, 51, Component.translatable("livingseasons.home." + (leaving ? "sure" : "move_out")), leaving ? Seals.RED : Seals.FADED, () -> {
				if (leaving) {
					PeopleClient.ask(HomeAsk.Wish.MOVE_OUT);
				} else {
					leaving = true;
					rebuildWidgets();
				}
			}, plain(Component.translatable("livingseasons.home.move_out.about"))));
		}
		for (int i = 0; i < Math.min(SHOWN, page.people().size() - first); i++) {
			Dweller d = page.people().get(first + i);
			Component state = d.rests() ? Component.translatable("livingseasons.home.rests") : Component.translatable("livingseasons.feeling." + Person.feeling(d.mood()));
			hint(RIGHT, TOP + i * ROW, PAGE_W, ROW - 1, gold(Component.literal(d.name() + " " + d.family())), plain(PeopleClient.job(d.child() ? "child" : d.job())), plain(state));
		}
	}

	private long families() {
		return page.people().stream().map(Dweller::family).distinct().count();
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		if (page.may() == May.NOT_HERE) {
			title(g, Component.translatable("livingseasons.home"), LEFT);
			text(g, Component.translatable("livingseasons.home.none"), LEFT + 6, 46, PAGE_W - 12, Seals.INK, 12);
			title(g, Component.translatable("livingseasons.home.own"), RIGHT);
			text(g, Component.translatable("livingseasons.home.own.about"), RIGHT + 6, 46, PAGE_W - 12, Seals.INK, 12);
			return;
		}
		title(g, Component.literal(page.town()), LEFT);
		List<Dweller> people = page.people();
		int mood = people.isEmpty() ? 0 : (int) Math.round(people.stream().mapToInt(Dweller::mood).average().orElse(0));
		long children = people.stream().filter(Dweller::child).count();
		Seals.centered(g, font, Component.translatable(page.step().key()), LEFT + PAGE_W / 2, 41, Seals.INK);
		int y = 55;
		y = row(g, y, new ItemStack(Items.OAK_DOOR), Component.translatable("livingseasons.home.homes", page.homes()));
		y = row(g, y, new ItemStack(Items.BREAD), Component.translatable("livingseasons.home.people", people.size(), families()));
		y = row(g, y, new ItemStack(Items.COOKIE), Component.translatable("livingseasons.home.children", children));
		mood(g, LEFT + 9, y + 3, Person.feeling(mood));
		g.text(font, Component.translatable("livingseasons.home.mood"), LEFT + 26, y + 1, Seals.INK, false);
		bar(g, LEFT + 26, y + 11, 120, mood);
		y += 24;
		part(g, LEFT + 1, y - 2, 0, 160, 160, 7);
		y += 9;
		Component note = switch (page.may()) {
			case LIVES_HERE -> page.residents().size() > 1 ? Component.translatable("livingseasons.home.shared", String.join(", ", page.residents())) : Component.translatable("livingseasons.home.yours");
			case NEEDS_FRIEND -> Component.translatable("livingseasons.home.needs_friend");
			case NEEDS_HERO -> Component.translatable("livingseasons.home.needs_hero");
			default -> page.residents().isEmpty() ? Component.translatable("livingseasons.home.free") : Component.translatable("livingseasons.home.shared", String.join(", ", page.residents()));
		};
		if (!page.mayor().isEmpty()) {
			y = text(g, Component.translatable("livingseasons.home.mayor", page.mayor()), LEFT + 6, y, PAGE_W - 12, Seals.GOLD_INK, 1);
		}
		if (page.may() == May.LIVES_HERE) {
			// The buttons begin right below.
			g.text(font, Seals.cut(font, note.getString(), PAGE_W - 12), LEFT + 6, y, Seals.GREEN, false);
		} else {
			text(g, note, LEFT + 6, y, PAGE_W - 12, page.may() == May.NEEDS_FRIEND || page.may() == May.NEEDS_HERO ? Seals.RED : Seals.FADED, 4);
		}

		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.home.list"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		if (people.isEmpty()) {
			text(g, Component.translatable("livingseasons.home.empty"), RIGHT + 6, 50, PAGE_W - 12, Seals.FADED, 6);
		}
		for (int i = 0; i < Math.min(SHOWN, people.size() - first); i++) {
			Dweller d = people.get(first + i);
			int top = TOP + i * ROW;
			g.pose().pushMatrix();
			g.pose().translate(RIGHT + 4, top + 1);
			g.pose().scale(2, 2);
			PeopleClient.face(g, d.woman(), d.child(), d.look(), 0, 0);
			g.pose().popMatrix();
			g.text(font, Seals.cut(font, d.name() + " " + d.family(), PAGE_W - 60), RIGHT + 24, top + 2, d.listed() || page.may() != May.LIVES_HERE ? Seals.INK : Seals.FADED, false);
			Component job = d.rests() ? Component.translatable("livingseasons.home.rests") : PeopleClient.job(d.child() ? "child" : d.job());
			g.text(font, Seals.cut(font, job.getString(), PAGE_W - 60), RIGHT + 24, top + 11, d.rests() ? Seals.RED : Seals.FADED, false);
			mood(g, RIGHT + PAGE_W - 30, top + 5, Person.feeling(d.mood()));
			if (!d.child() && !d.job().equals("none") && !d.job().equals("nitwit")) {
				g.item(new ItemStack(VillageJobs.icon(d.job())), RIGHT + PAGE_W - 18, top + 1);
			}
		}
		if (people.size() > SHOWN) {
			int track = SHOWN * ROW - 2, bar = Math.max(8, track * SHOWN / people.size()), at = (track - bar) * first / (people.size() - SHOWN);
			g.fill(RIGHT + PAGE_W + 1, TOP, RIGHT + PAGE_W + 3, TOP + track, TROUGH);
			g.fill(RIGHT + PAGE_W + 1, TOP + at, RIGHT + PAGE_W + 3, TOP + at + bar, TROUGH_EDGE);
		}
	}

	private int row(GuiGraphicsExtractor g, int y, ItemStack icon, Component text) {
		g.item(icon, LEFT + 5, y);
		g.text(font, text, LEFT + 26, y + 5, Seals.INK, false);
		return y + 18;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		first += dy < 0 ? 1 : -1;
		rebuildWidgets();
		return true;
	}
}
