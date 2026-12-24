package net.livingseasons.client.book;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.band.FighterRenderer;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.story.Lore;
import net.livingseasons.story.Stories;
import net.livingseasons.story.Story;
import net.livingseasons.story.StoryBook;
import net.livingseasons.story.StoryBook.Chapter;
import net.livingseasons.story.StoryBook.Step;
import net.livingseasons.wishes.Breed;
import net.livingseasons.wishes.VillageDragons;
import net.livingseasons.wishes.Wish;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The first part: the road through the chapters of the quest line on the left, and what to do now on the right. */
final class JourneyPages {
	/** Chapters in the upper row of the road. */
	private static final int UPPER = 5;

	/** The chapter whose steps are shown, or -1 for the one the player is in. */
	private int shown = -1;
	/** Whether the right page is about the dragon that a village wishes for. */
	private boolean wishing;
	/** A second click gives up looking for the dragon. */
	private boolean sure;

	private final OpenBook book;

	private JourneyPages(OpenBook book) {
		this.book = book;
	}

	static void add(OpenBook book, List<Page> pages) {
		JourneyPages both = new JourneyPages(book);
		pages.add(both.new Road());
		pages.add(both.new Now());
	}

	private Story story() {
		return Stories.of(book.player());
	}

	private @Nullable Wish wish() {
		return VillageDragons.wish(book.player());
	}

	private static String key(Chapter chapter) {
		return "livingseasons.story." + chapter.id();
	}

	/** An arrow that points to where something is, as seen by the player, and how far it is. */
	static void way(Page page, GuiGraphicsExtractor g, BlockPos target, int x, int y) {
		var player = page.player();
		double dx = target.getX() + 0.5 - player.getX();
		double dz = target.getZ() + 0.5 - player.getZ();
		int far = (int) Math.round(Math.hypot(dx, dz) / 10) * 10;
		String[] winds = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};
		double yaw = Math.toDegrees(Math.atan2(-dx, dz));
		String wind = winds[Math.floorMod(Math.round((float) yaw / 45), 8)];
		int turn = Math.floorMod(Math.round((float) (yaw - player.getYRot()) / 45), 8);
		g.pose().pushMatrix();
		g.pose().translate(x + 4, y + 4);
		g.pose().rotate((float) (turn * Math.PI / 4));
		g.fill(-1, -2, 1, 5, Art.BLUE);
		for (int i = 0; i < 3; i++) {
			g.fill(-1 - i, -4 + i, 1 + i, -3 + i, Art.BLUE);
		}
		g.pose().popMatrix();
		g.text(page.font, Component.translatable("livingseasons.story.way", far, Component.translatable("livingseasons.wind." + wind)), x + 12, y, Art.BLUE, false);
	}

	// --- Left ---

	private final class Road extends Page {
		Road() {
			super(JourneyPages.this.book);
		}

		@Override
		int state() {
			Component hint = Lore.hint(player());
			return story().hashCode() * 31 + (hint == null ? 0 : hint.getString().hashCode());
		}

		private int roadX(int chapter) {
			// The lower row goes on where the upper one ends, like a road that turns.
			return chapter < UPPER ? X + 2 + chapter * 33 : X + 18 + (StoryBook.CHAPTERS.size() - 1 - chapter) * 33;
		}

		private int roadY(int chapter) {
			return chapter < UPPER ? 36 : 69;
		}

		@Override
		void build() {
			for (int i = 0; i < StoryBook.CHAPTERS.size(); i++) {
				add(new ChapterSpot(i));
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.story"));
			int at = story().chapter();
			for (int i = 0; i + 1 < StoryBook.CHAPTERS.size(); i++) {
				int ax = roadX(i) + 13, ay = roadY(i) + 13, bx = roadX(i + 1) + 13, by = roadY(i + 1) + 13;
				int steps = Math.max(Math.abs(bx - ax), Math.abs(by - ay)) / 4;
				for (int s = 0; s <= steps; s++) {
					int x = ax + (bx - ax) * s / steps, y = ay + (by - ay) * s / steps;
					g.fill(x - 1, y - 1, x + 1, y + 1, i < at ? Art.GOLD : Art.TROUGH);
				}
			}
			Art.divider(g, X + 1, 101);
			Component hint = Lore.hint(player());
			int found = (int) Lore.PAGES.stream().filter(p -> Lore.has(player(), p)).count();
			if (hint != null) {
				Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.book.hint"), W), MIDDLE, 111, Seals.INK);
				writeCentered(g, hint, 128, W - 12, Seals.INK);
			}
			// How much of everything is done.
			tally(g, new ItemStack(Items.COMPASS), Math.min(at, StoryBook.CHAPTERS.size()), StoryBook.CHAPTERS.size(), hint == null ? 118 : 172);
			if (!Lore.PAGES.isEmpty()) {
				tally(g, new ItemStack(Items.FEATHER), found, Lore.PAGES.size(), hint == null ? 138 : 187);
			}
		}

		private void tally(GuiGraphicsExtractor g, ItemStack icon, int have, int of, int y) {
			Art.item(g, icon, X + 4, y - 2, 0.8f);
			String text = have + "/" + of;
			int right = X + W - 6 - font.width(text);
			Art.bar(g, X + 22, y + 1, right - X - 28, 7, have / (float) of, Art.GOLD);
			g.text(font, text, right, y + 1, Seals.INK, false);
		}

		private final class ChapterSpot extends Spot {
			private final int n;
			private final Chapter chapter;

			ChapterSpot(int n) {
				super(roadX(n), roadY(n), 26, 26, Component.translatable(key(StoryBook.CHAPTERS.get(n))));
				this.n = n;
				this.chapter = StoryBook.CHAPTERS.get(n);
			}

			@Override
			public void onPress(InputWithModifiers input) {
				if (n <= story().chapter()) {
					shown = n == story().chapter() ? -1 : n;
					wishing = false;
					book.rebuild();
				}
			}

			@Override
			List<Component> lines() {
				List<Component> lines = new ArrayList<>();
				lines.add(Art.gold(getMessage()));
				if (n > story().chapter()) {
					lines.add(Art.plain(Component.translatable("livingseasons.story.ahead")));
				} else if (chapter.who() != null) {
					lines.add(Art.plain(Component.translatable("livingseasons.story.with", chapter.who().title())));
				}
				return lines;
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				int at = story().chapter();
				Art.part(g, x, y, n < at ? 0 : n == at ? 28 : 56, 26, 26, 26);
				g.item(new ItemStack(chapter.icon()), x + 5, y + 5);
				if (n > at) {
					g.fill(x + 3, y + 3, x + 23, y + 23, Art.VEIL);
					Art.part(g, x + 17, y + 16, 74, 54, 9, 10);
				} else if (n < at) {
					Art.check(g, x + 18, y + 18);
				}
				if (n <= at && (lit() || shown == n)) {
					g.outline(x - 1, y - 1, 28, 28, shown == n ? Art.BLUE : Art.GOLD);
				}
			}
		}
	}

	// --- Right ---

	private final class Now extends Page {
		Now() {
			super(JourneyPages.this.book);
		}

		@Override
		int state() {
			return Objects.hashCode(wish());
		}

		@Override
		void build() {
			wishing &= wish() != null;
			if (wish() != null) {
				add(new WishTag());
				if (wishing) {
					add(new GiveUp());
				}
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			if (wishing && wish() != null) {
				drawWish(g, wish());
				return;
			}
			Story story = story();
			int n = shown >= 0 && shown <= story.chapter() ? shown : story.chapter();
			Chapter chapter = StoryBook.chapter(n);
			if (chapter == null) {
				title(g, Component.translatable("livingseasons.story"));
				writeCentered(g, Component.translatable("livingseasons.story.over"), 80, W - 24, Seals.GOLD_INK);
				return;
			}
			boolean done = n < story.chapter();
			title(g, Component.translatable(key(chapter)));
			int y = 40;
			if (chapter.who() != null) {
				// Whom it is about. Nobody knows a face before they met it.
				boolean met = done || story.step() > findStep(chapter);
				portrait(g, chapter, met);
				Component who = met ? chapter.who().title() : Component.translatable("livingseasons.band.unknown");
				if (!met) {
					write(g, who, X + 46, 46, W - 50, Seals.INK);
				} else {
					g.text(font, cut(who.copy(), W - 50), X + 46, 44, Seals.INK, false);
					int line = 55;
					for (var part : font.split(chapter.who().about(), W - 50).stream().limit(2).toList()) {
						g.text(font, part, X + 46, line, Seals.FADED, false);
						line += 9;
					}
				}
				y = 82;
			}
			for (int i = 0; i < chapter.steps().size(); i++) {
				y = drawStep(g, chapter, story, i, done, y);
			}
			Art.divider(g, X + 1, 170);
			rewards(g, chapter.rewards(), done);
		}

		private static int findStep(Chapter chapter) {
			for (int i = 0; i < chapter.steps().size(); i++) {
				if (chapter.steps().get(i).kind() == StoryBook.Kind.FIND) {
					return i;
				}
			}
			return -1;
		}

		private void portrait(GuiGraphicsExtractor g, Chapter chapter, boolean met) {
			int x = X + 4, y = 38;
			g.fill(x, y, x + 36, y + 36, Seals.INK);
			g.fill(x + 1, y + 1, x + 35, y + 35, met ? Art.GOLD : Art.TROUGH);
			g.fill(x + 2, y + 2, x + 34, y + 34, met ? 0xFF5E4A34 : 0xFFBFA57A);
			if (met) {
				FighterRenderer.face(g, chapter.who(), 0, x + 2, y + 2, 4);
			} else {
				Seals.centered(g, font, Seals.heading(font, Component.literal("?"), 30), x + 18, y + 14, Seals.FADED);
			}
		}

		private int drawStep(GuiGraphicsExtractor g, Chapter chapter, Story story, int i, boolean done, int y) {
			boolean past = done || i < story.step();
			boolean current = !done && i == story.step();
			Step step = chapter.steps().get(i);
			Component text = Component.translatable(key(chapter) + "." + (i + 1));
			if (past) {
				Art.check(g, X + 3, y - 1);
			} else {
				Art.item(g, new ItemStack(step.item()), X + 1, y - 2, 0.8f);
				if (!current) {
					g.fill(X + 1, y - 2, X + 14, y + 11, Art.VEIL);
				}
			}
			if (!current) {
				g.text(font, cut(text, W - 19), X + 18, y, Seals.FADED, false);
				return y + 14;
			}
			y = write(g, text, X + 18, y, W - 19, Seals.INK);
			if (step.amount() > 1) {
				String of = story.progress() + "/" + step.amount();
				int right = X + W - 4 - font.width(of);
				Art.bar(g, X + 18, y + 1, right - X - 22, 6, story.progress() / (float) step.amount(), Seals.GREEN);
				g.text(font, of, right, y, Seals.INK, false);
				y += 11;
			} else if (story.target().isPresent() && player().level().dimension() == Level.OVERWORLD) {
				way(this, g, story.target().get().pos(), X + 18, y);
				y += 12;
			}
			return y + 4;
		}

		/** What there is for it. */
		private void rewards(GuiGraphicsExtractor g, List<String> rewards, boolean done) {
			int x = X + 6;
			for (String line : rewards) {
				String[] words = line.split(" x ");
				ItemStack icon = switch (words[0]) {
					case "rune", "greater" -> new ItemStack(BuiltInRegistries.ITEM.getValue(LivingSeasons.id("rune_tablet")));
					default -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(words[0])));
				};
				g.item(icon, x, 181);
				String amount = words.length > 1 ? words[1] : "1";
				g.text(font, amount, x + 18, 186, done ? Seals.FADED : Seals.INK, false);
				if (done) {
					Art.check(g, x + 9, 189);
				}
				x += 18 + font.width(amount) + 9;
			}
		}

		/** The dragon that a village wishes for: find it, win it over, bring it home. */
		private void drawWish(GuiGraphicsExtractor g, Wish wish) {
			Breed breed = VillageDragons.breed(wish.breed());
			if (breed == null) {
				return;
			}
			boolean known = wish.certain() || wish.isFound();
			title(g, Component.translatable("livingseasons.wish"));
			Component who = known ? Component.literal(breed.title().getString()) : Component.translatable("livingseasons.wish.any_kind");
			int y = writeCentered(g, Component.translatable("livingseasons.wish.for", who, wish.townName()), 40, W - 24, Seals.GOLD_INK) + 8;
			int at = wish.isLed() ? 2 : wish.isFound() ? 1 : 0;
			for (int i = 0; i < 3; i++) {
				if (i < at) {
					Art.check(g, X + 3, y - 1);
				} else {
					g.fill(X + 5, y + 1, X + 10, y + 6, i == at ? Art.GOLD : Art.TROUGH);
				}
				g.text(font, cut(Component.translatable("livingseasons.wish.step." + (i + 1)), W - 19), X + 18, y, i == at ? Seals.INK : Seals.FADED, false);
				y += 13;
				if (i != at) {
					continue;
				}
				if (i == 1) {
					String of = wish.trust() + "/" + Wish.TRUSTS;
					int right = X + W - 4 - font.width(of);
					Art.bar(g, X + 18, y, right - X - 22, 6, wish.trust() / (float) Wish.TRUSTS, Seals.GREEN);
					g.text(font, of, right, y - 1, Seals.INK, false);
					y += 12;
					int x = X + 18;
					for (ItemStack food : breed.foods(player().level()).stream().limit(16).toList()) {
						if (x > X + W - 17) {
							x = X + 18;
							y += 18;
						}
						g.item(food, x, y);
						x += 18;
					}
					y += 24;
				} else if (player().level().dimension() == Level.OVERWORLD) {
					// One that was left behind has to be fetched before it can go anywhere.
					boolean behind = i == 2 && player().distanceToSqr(wish.where().getX(), player().getY(), wish.where().getZ()) > 80 * 80;
					if (behind) {
						g.text(font, Component.translatable("livingseasons.wish.waits"), X + 18, y, Seals.RED, false);
						y += 11;
					}
					way(this, g, i == 0 || behind ? wish.where() : wish.center(), X + 18, y);
					y += 15;
				}
			}
			Art.divider(g, X + 1, 170);
			rewards(g, VillageDragons.REWARDS, false);
		}

		/** Turns the page to the dragon that a village wishes for, and back. */
		private final class WishTag extends Spot {
			WishTag() {
				super(X + W - 24, 36, 22, 22, Component.translatable("livingseasons.wish"));
			}

			@Override
			public void onPress(InputWithModifiers input) {
				wishing = !wishing;
				sure = false;
				book.rebuild();
			}

			@Override
			List<Component> lines() {
				Wish wish = wish();
				return wish == null ? List.of() : List.of(Art.gold(getMessage()), Art.plain(Component.translatable("livingseasons.wish.tag", wish.townName())));
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				Wish wish = wish();
				Breed breed = wish == null ? null : VillageDragons.breed(wish.breed());
				g.fill(x, y, x + w, y + h, Seals.INK);
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, wishing ? Art.BLUE : lit() ? Art.GOLD_LIGHT : Art.GOLD);
				g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFFE4CC9C);
				if (breed != null) {
					g.item(wish.certain() || wish.isFound() ? breed.icon() : new ItemStack(Items.LEAD), x + 3, y + 3);
				}
			}
		}

		private final class GiveUp extends WordSpot {
			GiveUp() {
				super(X + W - 54, 186, 50, 14, Component.translatable("livingseasons.wish.give_up"), Seals.RED);
			}

			@Override
			public void onPress(InputWithModifiers input) {
				if (!sure) {
					sure = true;
				} else if (ClientPlayNetworking.canSend(VillageDragons.GiveUp.TYPE)) {
					ClientPlayNetworking.send(new VillageDragons.GiveUp());
					sure = false;
				}
			}

			@Override
			List<Component> lines() {
				return List.of(sure ? Art.red(Component.translatable("livingseasons.wish.sure")) : Art.plain(Component.translatable("livingseasons.wish.give_up.about")));
			}
		}
	}
}
