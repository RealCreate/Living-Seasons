package net.livingseasons.client.book;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.voice.Narrator;
import net.livingseasons.story.Lore;
import net.livingseasons.voice.VoiceBook;
import net.livingseasons.voice.Voices;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The story of the world. A page that the player has not found yet is torn, and only tells where to look for it. */
final class StoryPages {
	private static final int TOP = 58, LINES = 14;

	private StoryPages() {
	}

	static void add(OpenBook book, List<Page> pages) {
		List<VoiceBook.Moment> told = VoiceBook.MOMENTS.values().stream().filter(m -> Voices.heard(book.player(), m.id())).toList();
		for (int from = 0; from == 0 || from < told.size(); from += Told.ROWS) {
			pages.add(new Told(book, told.subList(from, Math.min(told.size(), from + Told.ROWS)), told.size()));
		}
		for (Lore.Page lore : Lore.PAGES) {
			if (!Lore.has(book.player(), lore) && lore != Lore.PAGES.getFirst()) {
				pages.add(new Torn(book, lore));
				continue;
			}
			List<FormattedCharSequence> lines = book.font().split(lore.text(), Page.W - 8);
			for (int from = 0; from < lines.size(); ) {
				// Without the title there is room for more.
				int most = from == 0 ? LINES : LINES + 3;
				pages.add(new Written(book, lore, lines.subList(from, Math.min(lines.size(), from + most)), from == 0));
				from += most;
			}
		}
	}

	/** Changes when a page came back, because the pages after it may move. */
	static int found(OpenBook book) {
		return (int) (Lore.PAGES.stream().filter(p -> Lore.has(book.player(), p)).count()
			+ VoiceBook.MOMENTS.keySet().stream().filter(id -> Voices.heard(book.player(), id)).count());
	}

	/** What the voice has told so far. A click puts the book away and lets it speak again. */
	private static final class Told extends Page {
		static final int ROWS = 10;
		private final List<VoiceBook.Moment> moments;
		private final int all;

		Told(OpenBook book, List<VoiceBook.Moment> moments, int all) {
			super(book);
			this.moments = moments;
			this.all = all;
		}

		@Override
		void build() {
			int y = 62;
			for (VoiceBook.Moment moment : moments) {
				add(new WordSpot(X + 6, y, W - 12, 13, moment.title(), Seals.INK) {
					@Override
					public void onPress(InputWithModifiers input) {
						book.onClose();
						Narrator.tell(moment.id());
					}
				});
				y += 15;
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.book.voice"));
			writeCentered(g, Component.translatable("livingseasons.book.voice.count", all, VoiceBook.MOMENTS.size()), 38, W - 20, Seals.INK);
			writeCentered(g, Component.translatable("livingseasons.book.voice.tip"), 49, W - 4, Seals.FADED);
		}
	}

	private static final class Written extends Page {
		private final Lore.Page lore;
		private final List<FormattedCharSequence> lines;
		private final boolean first;

		Written(OpenBook book, Lore.Page lore, List<FormattedCharSequence> lines, boolean first) {
			super(book);
			this.lore = lore;
			this.lines = lines;
			this.first = first;
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			int y = 24;
			if (first) {
				title(g, lore.title());
				Art.item(g, new ItemStack(lore.icon()), MIDDLE - 8, 36, 1);
				y = TOP;
			}
			for (FormattedCharSequence line : lines) {
				g.text(font, line, X + 4, y, Seals.INK, false);
				y += 10;
			}
		}
	}

	private static final class Torn extends Page {
		private final Lore.Page lore;

		Torn(OpenBook book, Lore.Page lore) {
			super(book);
			this.lore = lore;
		}

		@Override
		boolean isTorn() {
			return true;
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			Art.item(g, new ItemStack(lore.icon()), MIDDLE - 8, 134, 1);
			g.fill(MIDDLE - 9, 133, MIDDLE + 9, 151, Art.VEIL);
			writeCentered(g, lore.lost(), 158, W - 36, Seals.INK);
		}
	}
}
