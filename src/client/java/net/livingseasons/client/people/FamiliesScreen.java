package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.people.Customs;
import net.livingseasons.people.FamilyPayloads.FamilyAsk;
import net.livingseasons.people.FamilyPayloads.FamilyPage;
import net.livingseasons.people.FamilyPayloads.Pupil;
import net.livingseasons.people.FamilyPayloads.Single;
import net.livingseasons.people.Person;
import net.livingseasons.work.Job;
import net.livingseasons.work.Rank;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Love and children in the home village: how it lives on the left page, and who looks for a partner or grows up on the right. */
public final class FamiliesScreen extends BookScreen {
	private static final int ROW = 21, SHOWN = 7, TOP = 62;
	private FamilyPage page;
	private boolean children;
	private int first, pupil = -1;

	FamiliesScreen(FamilyPage page) {
		super(Component.translatable("livingseasons.families"));
		this.page = page;
	}

	void update(FamilyPage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	private static void ask(FamilyAsk.Wish wish, int one, int other) {
		WorkPages.ask(new FamilyAsk(wish, one, other));
	}

	private int count() {
		return children ? page.pupils().size() : page.singles().size();
	}

	private Pupil chosen() {
		return page.pupils().stream().filter(p -> p.id() == pupil).findFirst().orElse(null);
	}

	@Override
	void build() {
		first = Math.clamp(first, 0, Math.max(0, count() - SHOWN));
		for (Customs.Day day : Customs.Day.values()) {
			String key = "livingseasons.families.day." + day.getSerializedName();
			addRenderableWidget(new WordButton(LEFT + 1 + day.ordinal() * 55, 116, 52, Component.translatable(key), day == page.day() ? Seals.GREEN : Seals.FADED, () -> ask(FamilyAsk.Wish.DAY, day.ordinal(), 0), plain(Component.translatable(key + ".about"))));
		}
		addRenderableWidget(new WordButton(RIGHT + 1, 39, 78, Component.translatable("livingseasons.families.singles", page.singles().size()), children ? Seals.FADED : Seals.RED, () -> turn(false)));
		addRenderableWidget(new WordButton(RIGHT + 84, 39, 78, Component.translatable("livingseasons.families.children", page.pupils().size()), children ? Seals.RED : Seals.FADED, () -> turn(true)));
		for (int i = 0; i < Math.min(SHOWN, count() - first); i++) {
			addRenderableWidget(children ? new PupilRow(TOP + i * ROW, page.pupils().get(first + i)) : new SingleRow(TOP + i * ROW, page.singles().get(first + i)));
		}
		Pupil p = chosen();
		if (children && p != null && page.school()) {
			for (Job job : Job.values()) {
				addRenderableWidget(new ItemButton(LEFT + 4 + job.ordinal() % 6 * 27, 173 + job.ordinal() / 6 * 18, new ItemStack(job.icon), null, (right, shift) -> ask(FamilyAsk.Wish.LEARN, p.id(), job.ordinal()), plain(Component.translatable(job.key()))) {
					@Override
					List<Component> lines() {
						return List.of(gold(Component.translatable(job.key())));
					}

					@Override
					int edge() {
						return p.job() == job.ordinal() ? Seals.GREEN : TROUGH_EDGE;
					}
				});
			}
		}
		hint(LEFT, 42, PAGE_W, 17, plain(Component.translatable("livingseasons.families.couples.about")));
		hint(LEFT, 60, PAGE_W, 17, plain(Component.translatable("livingseasons.families.homes.about")));
		hint(LEFT, 78, PAGE_W, 17, plain(Component.translatable("livingseasons.families.school.about")));
	}

	private void turn(boolean to) {
		children = to;
		first = 0;
		pupil = -1;
		rebuildWidgets();
	}

	private int row(GuiGraphicsExtractor g, int y, ItemStack icon, Component text, int color) {
		g.item(icon, LEFT + 5, y);
		g.text(font, Seals.cut(font, text.getString(), PAGE_W - 28), LEFT + 26, y + 5, color, false);
		return y + 18;
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.families"), LEFT);
		int y = 42;
		y = row(g, y, new ItemStack(Items.POPPY), Component.translatable("livingseasons.families.couples", page.couples()), Seals.INK);
		y = row(g, y, new ItemStack(Items.OAK_DOOR), page.waiting() == 0 ? Component.translatable("livingseasons.families.housed") : Component.translatable("livingseasons.families.waiting", page.waiting()), page.waiting() == 0 ? Seals.INK : Seals.RED);
		row(g, y, new ItemStack(Items.BOOK), Component.translatable("livingseasons.families.school." + (page.school() ? "yes" : "no")), page.school() ? Seals.INK : Seals.FADED);
		Seals.centered(g, font, Component.translatable("livingseasons.families.day"), LEFT + PAGE_W / 2, 103, Seals.RED);
		mood(g, LEFT + 5, 140, Person.feeling(page.mood()));
		bar(g, LEFT + 20, 141, 138, page.mood());
		part(g, LEFT + 1, 152, 0, 160, 160, 7);
		Pupil p = children ? chosen() : null;
		if (p != null) {
			text(g, Component.translatable("livingseasons.families.learn" + (page.school() ? "" : ".school"), p.name()), LEFT + 4, page.school() ? 161 : 164, PAGE_W - 8, page.school() ? Seals.INK : Seals.FADED, page.school() ? 1 : 4);
		} else if (!page.news().getString().isEmpty()) {
			text(g, page.news(), LEFT + 4, 164, PAGE_W - 8, Seals.INK, 4);
		} else {
			text(g, Component.translatable("livingseasons.families.help." + (children ? "children" : page.picked() < 0 ? "singles" : "picked")), LEFT + 4, 164, PAGE_W - 8, Seals.FADED, 4);
		}

		Seals.centered(g, font, Seals.heading(font, Component.literal(page.town()), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		if (count() == 0) {
			text(g, Component.translatable("livingseasons.families.none." + (children ? "children" : "singles")), RIGHT + 6, 70, PAGE_W - 12, Seals.FADED, 8);
		}
		if (count() > SHOWN) {
			int track = SHOWN * ROW - 2, bar = Math.max(8, track * SHOWN / count()), at = (track - bar) * first / (count() - SHOWN);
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

	/** One of the people on the right page. */
	private abstract class Row extends BookButton {
		private final boolean woman, child;
		private final int look;
		private final String name;

		Row(int y, boolean woman, boolean child, int look, String name) {
			super(RIGHT + 1, y, PAGE_W - 2, ROW - 1, Component.literal(name));
			this.woman = woman;
			this.child = child;
			this.look = look;
			this.name = name;
		}

		void drawRow(GuiGraphicsExtractor g, boolean chosen, int ink, Component below, int color) {
			if (chosen || lit()) {
				g.fill(bookX, bookY, bookX + bookW, bookY + bookH, chosen ? 0xA0F6D676 : 0x60F6D676);
			}
			g.pose().pushMatrix();
			g.pose().translate(bookX + 3, bookY + 1);
			g.pose().scale(2, 2);
			PeopleClient.face(g, woman, child, look, 0, 0);
			g.pose().popMatrix();
			g.text(font, Seals.cut(font, name, bookW - 54), bookX + 23, bookY + 2, ink, false);
			g.text(font, Seals.cut(font, below.getString(), bookW - 54), bookX + 23, bookY + 11, color, false);
		}
	}

	private final class SingleRow extends Row {
		private final Single who;

		SingleRow(int y, Single who) {
			super(y, who.woman(), false, who.look(), who.name() + " " + who.family());
			this.who = who;
		}

		private boolean isPicked() {
			return who.id() == page.picked();
		}

		private boolean free() {
			return who.promised().isEmpty() && !who.tired();
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (page.picked() >= 0 && who.fits() > 0) {
				ask(FamilyAsk.Wish.INTRODUCE, page.picked(), who.id());
			} else {
				ask(FamilyAsk.Wish.PICK, isPicked() || !free() ? -1 : who.id(), 0);
			}
		}

		@Override
		List<Component> lines() {
			List<Component> out = new ArrayList<>(List.of(gold(getMessage()), plain(Component.translatable("livingseasons.feeling." + Person.feeling(who.mood())))));
			if (!who.promised().isEmpty()) {
				out.add(plain(Component.translatable("livingseasons.families.promised.about", who.promised())));
			} else if (who.tired()) {
				out.add(plain(Component.translatable("livingseasons.families.tired.about")));
			} else if (who.fits() > 0) {
				out.add(plain(Component.translatable("livingseasons.families.fits." + who.fits())));
			}
			return out;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			boolean other = page.picked() >= 0 && !isPicked() && who.fits() == 0;
			Component below = !who.promised().isEmpty() ? Component.translatable("livingseasons.families.promised", who.promised()) : who.tired() ? Component.translatable("livingseasons.families.tired") : Component.translatable(who.trait().key());
			drawRow(g, isPicked(), other || !free() ? Seals.FADED : Seals.INK, below, who.promised().isEmpty() ? Seals.FADED : Seals.RED);
			if (who.fits() > 0 && free()) {
				for (int i = 0; i < 3; i++) {
					g.text(font, "\u2764", bookX + bookW - 28 + i * 9, bookY + 6, i < who.fits() ? Seals.RED : 0x40705030, false);
				}
			} else {
				mood(g, bookX + bookW - 13, bookY + 5, Person.feeling(who.mood()));
			}
		}
	}

	private final class PupilRow extends Row {
		private final Pupil who;

		PupilRow(int y, Pupil who) {
			super(y, who.girl(), true, who.look(), who.name() + " " + who.family());
			this.who = who;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			pupil = pupil == who.id() ? -1 : who.id();
			rebuildWidgets();
		}

		@Override
		List<Component> lines() {
			List<Component> out = new ArrayList<>(List.of(gold(getMessage())));
			if (who.job() >= 0) {
				out.add(plain(Component.translatable("livingseasons.families.knows", Component.translatable(Rank.of(who.knows()).key()), who.knows())));
			}
			out.add(plain(Component.translatable("livingseasons.families.grown", who.days() / 10 + "." + who.days() % 10)));
			return out;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			Job job = who.job() < 0 ? null : Job.values()[who.job()];
			drawRow(g, pupil == who.id(), Seals.INK, job == null ? Component.translatable("livingseasons.families.plays") : Component.translatable("livingseasons.families.learns", Component.translatable(job.key())), Seals.FADED);
			if (job != null) {
				g.item(new ItemStack(job.icon), bookX + bookW - 19, bookY + 1);
			}
		}
	}
}
