package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.work.BuildPayloads.PlansAsk;
import net.livingseasons.work.Job;
import net.livingseasons.work.Rank;
import net.livingseasons.work.TradePayloads.RoostAsk;
import net.livingseasons.work.TradePayloads.TradeAsk;
import net.livingseasons.work.WorkPayloads.WorkerAsk;
import net.livingseasons.work.WorkPayloads.WorkerPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;

/** Someone as a worker: their job, how good they are at it, and what they use and wear. */
public final class WorkerScreen extends BookScreen {
	private static final int GEAR = 122, ROW = 14, FIRST = 40;
	private WorkerPage page;
	private int carried, age;
	/** To let someone go takes a second click. */
	private boolean leaving;

	WorkerScreen(WorkerPage page) {
		super(Component.translatable("livingseasons.work"));
		this.page = page;
	}

	void update(WorkerPage fresh) {
		if (fresh.villager() != page.villager() || !fresh.hired()) {
			leaving = false;
		}
		page = fresh;
		rebuildWidgets();
	}

	private void ask(WorkerAsk.Wish wish, int number) {
		WorkPages.ask(new WorkerAsk(page.villager(), wish, number));
	}

	private Rank rank(Job job) {
		return Rank.of(page.xp().get(job.ordinal()));
	}

	/** Whether they could use or wear it. */
	private boolean fits(ItemStack stack) {
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		return page.job().isTool(stack) || worn != null && (worn.slot() == EquipmentSlot.HEAD || worn.slot() == EquipmentSlot.CHEST || worn.slot() == EquipmentSlot.LEGS || worn.slot() == EquipmentSlot.FEET);
	}

	@Override
	void build() {
		carried = packed();
		if (page.hired()) {
			String[] places = {"tool", "head", "chest", "legs", "feet"};
			for (int i = 0; i < places.length; i++) {
				int place = i;
				ItemStack stack = page.gear().get(i);
				ItemButton button = new ItemButton(LEFT + 8 + i * 30 + (i > 0 ? 4 : 0), GEAR + 11, stack, null, (right, shift) -> ask(WorkerAsk.Wish.TAKE, place), plain(Component.translatable("livingseasons.work.take_back")));
				button.active = !stack.isEmpty();
				addRenderableWidget(button);
				hint(LEFT + 8 + i * 30 + (i > 0 ? 4 : 0), GEAR + 11, stack.isEmpty() ? 18 : 0, 18, Component.translatable("livingseasons.work.slot." + places[i]));
			}
			for (Job job : Job.values()) {
				addRenderableWidget(new JobButton(RIGHT + 4 + job.ordinal() % 6 * 27, 50 + job.ordinal() / 6 * 18, job));
			}
			pack(RIGHT, 97, place -> ask(WorkerAsk.Wish.GIVE, place), this::fits, plain(Component.translatable("livingseasons.work.give")));
			if (page.job() == Job.BUILDER) {
				addRenderableWidget(new WordButton(LEFT, 192, 78, Component.translatable("livingseasons.build.designs"), Seals.GREEN, () -> WorkPages.ask(new PlansAsk()), plain(Component.translatable("livingseasons.build.designs.about"))));
			} else if (page.job() == Job.TRADER) {
				addRenderableWidget(new WordButton(LEFT, 192, 78, Component.translatable("livingseasons.trade"), Seals.GREEN, () -> WorkPages.ask(new TradeAsk()), plain(Component.translatable("livingseasons.trade.about"))));
			} else if (page.job() == Job.DRAGON_KEEPER) {
				addRenderableWidget(new WordButton(LEFT, 192, 78, Component.translatable("livingseasons.roost"), Seals.GREEN, () -> WorkPages.ask(new RoostAsk(-1, -1)), plain(Component.translatable("livingseasons.roost.about"))));
			} else {
				addRenderableWidget(new WordButton(LEFT, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
			}
			addRenderableWidget(new WordButton(LEFT + 84, 192, 78, Component.translatable("livingseasons.work." + (leaving ? "sure" : "dismiss")), leaving ? Seals.RED : Seals.FADED, () -> {
				if (leaving) {
					ask(WorkerAsk.Wish.DISMISS, 0);
				} else {
					leaving = true;
					rebuildWidgets();
				}
			}, plain(Component.translatable("livingseasons.work.dismiss.about"))));
		} else {
			for (Job job : Job.values()) {
				boolean open = page.open().contains(job.ordinal());
				WordButton hire = new WordButton(RIGHT + 24, FIRST + job.ordinal() * ROW, PAGE_W - 26, ROW - 1, Component.translatable(job.key()), Seals.GREEN, () -> ask(WorkerAsk.Wish.HIRE, job.ordinal()),
					plain(Component.translatable(job.key() + ".about")), open ? page.price() == 0 ? Component.translatable("livingseasons.work.free") : Component.translatable("livingseasons.work.price", page.price()) : Component.translatable("livingseasons.work.from", Component.translatable(job.from.key())));
				hire.active = open && page.why().isEmpty();
				addRenderableWidget(hire);
				if (!hire.active) {
					hint(RIGHT, FIRST + job.ordinal() * ROW, PAGE_W, ROW - 1, plain(Component.translatable(job.key() + ".about")),
						open ? Component.translatable("livingseasons.work.refuse." + page.why(), page.price()) : Component.translatable("livingseasons.work.from", Component.translatable(job.from.key())));
				}
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (++age % 40 == 0) {
			ask(WorkerAsk.Wish.OPEN, 0);
		} else if (packed() != carried) {
			rebuildWidgets();
		}
	}

	/** One of the jobs, as its sign. */
	private final class JobButton extends ItemButton {
		private final Job job;

		JobButton(int x, int y, Job job) {
			super(x, y, new ItemStack(job.icon), null, (right, shift) -> {
				if (job != page.job()) {
					ask(WorkerAsk.Wish.HIRE, job.ordinal());
				}
			});
			this.job = job;
			active = page.open().contains(job.ordinal());
			if (!active) {
				hint(x, y, 18, 18, gold(Component.translatable(job.key())), Component.translatable("livingseasons.work.from", Component.translatable(job.from.key())));
			}
		}

		@Override
		java.util.List<Component> lines() {
			return java.util.List.of(gold(Component.translatable(job.key())), Component.translatable(rank(job).key()), plain(Component.translatable(job.key() + ".about")));
		}

		@Override
		int edge() {
			return job == page.job() ? Seals.RED : TROUGH_EDGE;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			super.drawInBook(g);
			if (job == page.job()) {
				g.outline(bookX - 1, bookY - 1, 20, 20, Seals.RED);
			} else if (!active) {
				g.fill(bookX + 1, bookY + 1, bookX + 17, bookY + 17, 0x90D8C49A);
			}
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		if (!(minecraft.level.getEntity(page.villager()) instanceof Villager villager) || People.of(villager) == null) {
			return;
		}
		Person person = People.of(villager);
		title(g, Component.literal(person.fullName()), LEFT);
		g.pose().pushMatrix();
		g.pose().translate(LEFT + 8, 46);
		g.pose().scale(4, 4);
		PeopleClient.face(g, person.woman(), false, person.look(), 0, 0);
		g.pose().popMatrix();
		int x = LEFT + 50;
		if (page.hired()) {
			Rank rank = rank(page.job());
			int xp = page.xp().get(page.job().ordinal());
			g.text(font, Component.translatable(page.job().key()), x, 46, Seals.INK, false);
			g.text(font, Component.translatable(rank.key()), x, 57, Seals.GOLD_INK, false);
			int next = rank.next();
			bar(g, x, 69, 106, next == 0 ? 100 : Math.clamp((xp - rank.from) * 100L / (next - rank.from), 0, 100));
			hint(x, 57, 106, 18, gold(Component.translatable(rank.key())), plain(Component.translatable(rank.key() + ".about")), next == 0 ? Component.translatable("livingseasons.work.xp", xp)
				: Component.translatable("livingseasons.work.xp_next", xp, next, Component.translatable(Rank.values()[rank.ordinal() + 1].key())));
			text(g, page.doing(), LEFT + 6, 90, PAGE_W - 12, page.hungry() ? Seals.RED : Seals.INK, 2);
			g.text(font, Component.translatable("livingseasons.work.gear"), LEFT + 6, GEAR, Seals.FADED, false);
			text(g, Component.translatable(page.hungry() ? "livingseasons.work.is_hungry" : page.gear().getFirst().isEmpty() && page.job().usesTool() ? "livingseasons.work.no_tool" : page.job().key() + ".about"),
				LEFT + 6, GEAR + 36, PAGE_W - 12, page.hungry() ? Seals.RED : Seals.FADED, 3);
			Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.work.job"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
			part(g, RIGHT + 1, 31, 0, 160, 160, 7);
			g.text(font, Component.translatable("livingseasons.work.change"), RIGHT + 4, 40, Seals.FADED, false);
			g.text(font, Component.translatable("livingseasons.work.give.title"), RIGHT + 4, 88, Seals.FADED, false);
			text(g, Component.translatable("livingseasons.work.give.about"), RIGHT + 4, 180, PAGE_W - 8, Seals.FADED, 2);
			return;
		}
		g.text(font, Component.translatable("livingseasons.work.none"), x, 48, Seals.INK, false);
		g.item(new ItemStack(net.minecraft.world.item.Items.EMERALD), x - 2, 60);
		g.text(font, page.price() == 0 ? Component.translatable("livingseasons.work.free") : Component.translatable("livingseasons.work.once", page.price()), x + 17, 65, Seals.INK, false);
		int y = text(g, Component.translatable("livingseasons.work.hire.about", person.name()), LEFT + 6, 94, PAGE_W - 12, Seals.INK, 9) + 4;
		if (!page.why().isEmpty()) {
			text(g, Component.translatable("livingseasons.work.refuse." + page.why(), page.price()), LEFT + 6, y, PAGE_W - 12, Seals.RED, 3);
		}
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.work.hire"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		for (Job job : Job.values()) {
			g.pose().pushMatrix();
			g.pose().translate(RIGHT + 5, FIRST + job.ordinal() * ROW);
			g.pose().scale(0.8f, 0.8f);
			g.item(new ItemStack(job.icon), 0, 0);
			g.pose().popMatrix();
		}
	}
}
