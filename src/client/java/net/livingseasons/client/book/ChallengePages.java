package net.livingseasons.client.book;

import net.livingseasons.LivingSeasons;
import net.livingseasons.challenges.Challenge;
import net.livingseasons.challenges.ChallengeLog;
import net.livingseasons.challenges.ChallengeLog.Open;
import net.livingseasons.challenges.Challenges;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** The challenges of this season behind the quest line: what to do on the left, what there is for it on the right. */
final class ChallengePages {
	private static final int TOP = 38, CARD = 54;

	private ChallengePages() {
	}

	static void add(OpenBook book, List<Page> pages) {
		if (Challenges.on()) {
			pages.add(new Todo(book));
			pages.add(new Prizes(book));
		}
	}

	private static final class Todo extends Page {
		Todo(OpenBook book) {
			super(book);
		}

		private ChallengeLog log() {
			return Challenges.log(player());
		}

		@Override
		int state() {
			return log().hashCode();
		}

		@Override
		void build() {
			ChallengeLog log = log();
			for (int i = 0; i < log.open().size() && !log.swapped(); i++) {
				if (!log.open().get(i).isDone(log.rank())) {
					add(new Swap(i));
				}
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			ChallengeLog log = log();
			title(g, Component.translatable("livingseasons.challenge.title." + log.name()));
			for (int i = 0; i < log.open().size(); i++) {
				Open open = log.open().get(i);
				Challenge what = open.what();
				if (what == null) {
					continue;
				}
				int y = TOP + i * CARD;
				int amount = what.amount(log.rank());
				boolean done = open.isDone(log.rank());
				Art.part(g, X + 1, y + 4, done ? 0 : 28, 26, 26, 26);
				g.item(new ItemStack(what.icon()), X + 6, y + 9);
				if (done) {
					Art.check(g, X + 19, y + 22);
				}
				Component text = Component.translatable(what.text(), what.told(amount));
				int below = write(g, text, X + 34, y + (font.split(text, W - 54).size() > 1 ? 2 : 7), W - 54, done ? Seals.FADED : Seals.INK);
				String told = what.told(Math.min(open.progress(), amount), amount);
				int right = X + W - 4 - font.width(told);
				Art.bar(g, X + 34, below + 3, right - X - 40, 7, open.progress() / (float) amount, done ? Art.GOLD : Seals.GREEN);
				g.text(font, told, right, below + 3, done ? Seals.FADED : Seals.INK, false);
			}
		}

		@Override
		List<Component> linesAt(float x, float y) {
			ChallengeLog log = log();
			int i = (int) Math.floor((y - TOP) / CARD);
			Challenge what = i < 0 || i >= log.open().size() ? null : log.open().get(i).what();
			if (what == null || !net.minecraft.locale.Language.getInstance().has(what.text() + ".about")) {
				return List.of();
			}
			return List.of(Art.plain(Component.translatable(what.text() + ".about")));
		}

		/** Another challenge instead of this one. */
		private final class Swap extends Spot {
			private final int slot;

			Swap(int slot) {
				super(X + W - 16, TOP + slot * CARD + 2, 14, 14, Component.translatable("livingseasons.challenge.swap"));
				this.slot = slot;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				var player = Minecraft.getInstance().player;
				if (player != null) {
					player.connection.sendCommand("challenges swap " + (slot + 1));
				}
			}

			@Override
			List<Component> lines() {
				return List.of(Art.gold(getMessage()), Art.plain(Component.translatable("livingseasons.challenge.swap.about")));
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				int ink = lit() ? Art.BLUE : Seals.FADED;
				// Two arrows, there and back.
				for (int row = 0; row < 2; row++) {
					int line = y + 4 + row * 5;
					g.fill(x + 2, line, x + 12, line + 1, ink);
					int tip = row == 0 ? x + 11 : x + 2;
					int back = row == 0 ? -1 : 1;
					for (int i = 1; i <= 2; i++) {
						g.fill(tip + back * i, line - i, tip + back * i + 1, line + i + 1, ink);
					}
				}
			}
		}
	}

	private static final class Prizes extends Page {
		Prizes(OpenBook book) {
			super(book);
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			ChallengeLog log = Challenges.log(player());
			title(g, Component.translatable("livingseasons.challenge.prizes"));
			heading(g, "each", 40);
			row(g, Challenges.reward(log.which(), log.rank()), 54);
			heading(g, "three", 86);
			row(g, Challenges.grandReward(log.rank()), 100);
			Art.divider(g, X + 1, 128);
			int left = Math.max(1, SeasonsConfig.INSTANCE.daysPerSeason - SeasonClock.dayOfSeason() + 1);
			fact(g, Items.CLOCK, "left", left, 142);
			fact(g, Items.WRITABLE_BOOK, "total", log.done(), 160);
			fact(g, Items.NETHER_STAR, "streak", log.streak(), 178);
		}

		private void heading(GuiGraphicsExtractor g, String name, int y) {
			Seals.centered(g, font, Component.translatable("livingseasons.challenge." + name), MIDDLE, y, Seals.GOLD_INK);
		}

		private void fact(GuiGraphicsExtractor g, net.minecraft.world.item.Item icon, String name, int n, int y) {
			Art.item(g, new ItemStack(icon), X + 6, y - 3, 0.8f);
			g.text(font, Component.translatable("livingseasons.challenge." + name), X + 24, y, Seals.INK, false);
			String told = String.valueOf(n);
			g.text(font, told, X + W - 6 - font.width(told), y, Seals.INK, false);
		}

		private void row(GuiGraphicsExtractor g, List<String> rewards, int y) {
			int gap = 10, wide = -gap;
			for (String line : rewards) {
				wide += 18 + font.width(count(line)) + gap;
			}
			int x = MIDDLE - wide / 2;
			for (String line : rewards) {
				String name = line.split(" x ")[0];
				Identifier id = name.equals("rune") ? LivingSeasons.id("rune") : name.equals("greater") ? LivingSeasons.id("greater_rune") : Identifier.withDefaultNamespace(name);
				g.item(new ItemStack(BuiltInRegistries.ITEM.getValue(id)), x, y);
				g.text(font, count(line), x + 18, y + 5, Seals.INK, false);
				x += 18 + font.width(count(line)) + gap;
			}
		}

		private static String count(String line) {
			String[] parts = line.split(" x ");
			return parts.length > 1 ? parts[1] : "1";
		}
	}
}
