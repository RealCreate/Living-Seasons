package net.livingseasons.client.book;

import net.livingseasons.book.OpenBooks;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** The recipes of the mod: those you have discovered on the left, and on the right how to make the one you picked. */
final class RecipePages {
	private static final int COLUMNS = 6;

	/** What belongs together, each on two pages. */
	private enum Kind {
		ROAD("runestone", "great_runestone", "wayshrine", "rune_tablet", "cart", "cage", "war_horn", "settlers_banner", "work_post", "storekeeper_desk", "storehouse_plans", "mine_plans", "smithy_plans", "builders_book", "rune_dust", "greater_rune_dust", "rune_mill", "wreath", "bow_wreath", "warm_lights", "colored_lights"),
		END("dragon_forge", "elder_chart", "star_compass", "void_charm", "star_lamp"),
		STORE("vault", "oak_coffer", "ledger", "recipe_scroll", "pipe_key", "rune_gate", "great_rune_gate", "cask"),
		PIPES("wooden_pipe", "copper_pipe", "dragon_pipe", "golden_pipe", "iron_pipe", "amethyst_pipe", "lapis_pipe", "spout_pipe", "ember_pipe", "rune_pipe", "offer_pipe", "request_pipe", "stock_pipe", "match_pipe", "storage_pipe", "craft_pipe",
			"fluid_pipe", "fluid_pull_pipe", "fluid_guide_pipe", "fluid_sort_pipe", "fluid_fill_pipe", "fluid_spout_pipe", "fluid_drain_pipe"),
		WOOD;

		private final List<String> first;

		Kind(String... first) {
			this.first = Arrays.asList(first);
		}

		static Kind of(String id) {
			return ROAD.first.contains(id) ? ROAD : STORE.first.contains(id) ? STORE : PIPES.first.contains(id) ? PIPES : id.contains("amberwood") || id.contains("duskwood") ? WOOD : END;
		}

		int order(String id) {
			int at = first.indexOf(id);
			return at < 0 ? first.size() : at;
		}
	}

	/** A recipe with all its looks: a runestone can be made of twelve kinds of rock. */
	private record Family(String id, List<OpenBooks.Entry> looks) {
		boolean isKnown() {
			return looks.stream().anyMatch(OpenBooks.Entry::known);
		}

		OpenBooks.Entry first() {
			return looks.stream().filter(OpenBooks.Entry::known).findFirst().orElse(looks.getFirst());
		}
	}

	private final OpenBook book;
	private final Kind kind;
	private @Nullable String picked;
	private int look = -1;

	private RecipePages(OpenBook book, Kind kind) {
		this.book = book;
		this.kind = kind;
	}

	static void add(OpenBook book, List<Page> pages) {
		for (Kind kind : Kind.values()) {
			RecipePages both = new RecipePages(book, kind);
			pages.add(both.new Shelf());
			pages.add(both.new Recipe());
		}
	}

	private static String family(String id) {
		for (RuneKind kind : RuneKind.values()) {
			for (RuneRock rock : RuneRock.values()) {
				if (rock.name(kind).equals(id)) {
					return kind.id;
				}
			}
		}
		return id;
	}

	private List<Family> families() {
		List<Family> out = new ArrayList<>();
		for (OpenBooks.Entry entry : book.recipes()) {
			String id = family(entry.id().getPath());
			if (Kind.of(id) != kind) {
				continue;
			}
			Family same = out.stream().filter(f -> f.id.equals(id)).findFirst().orElse(null);
			if (same == null) {
				same = new Family(id, new ArrayList<>());
				out.add(same);
			}
			// The plain one first.
			same.looks.add(entry.id().getPath().equals(id) ? 0 : same.looks.size(), entry);
		}
		out.sort(java.util.Comparator.comparingInt(f -> kind.order(f.id)));
		return out;
	}

	private @Nullable Family picked() {
		List<Family> all = families();
		return all.stream().filter(f -> f.id.equals(picked)).findFirst().orElse(all.isEmpty() ? null : all.stream().filter(Family::isKnown).findFirst().orElse(all.getFirst()));
	}

	private final class Shelf extends Page {
		Shelf() {
			super(RecipePages.this.book);
		}

		@Override
		int state() {
			return book.contentsAge();
		}

		@Override
		void build() {
			int n = 0;
			for (Family family : families()) {
				add(new Slot(family, X + 1 + n % COLUMNS * 27, 36 + n / COLUMNS * 27));
				n++;
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.book.recipes." + kind.name().toLowerCase(Locale.ROOT)));
			List<Family> all = families();
			long known = all.stream().filter(Family::isKnown).count();
			String of = known + "/" + all.size();
			int right = X + W - 4 - font.width(of);
			Art.bar(g, X + 4, 188, right - X - 10, 7, known / (float) Math.max(1, all.size()), Art.GOLD);
			g.text(font, of, right, 188, Seals.INK, false);
		}

		private final class Slot extends Spot {
			private final Family family;

			Slot(Family family, int x, int y) {
				super(x, y, 26, 26, family.isKnown() ? family.first().result().getHoverName() : Component.translatable("livingseasons.book.recipes.unknown"));
				this.family = family;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				picked = family.id;
				look = -1;
				book.rebuild();
			}

			@Override
			List<Component> lines() {
				List<Component> lines = new ArrayList<>();
				lines.add(family.isKnown() ? Art.gold(getMessage()) : Art.plain(getMessage()));
				return lines;
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				Family open = picked();
				boolean chosen = open != null && open.id.equals(family.id);
				Art.slot(g, x, y);
				g.item(family.first().result().copyWithCount(1), x + 5, y + 5);
				if (!family.isKnown()) {
					g.fill(x + 3, y + 3, x + 23, y + 23, 0xD0C4A878);
					Seals.centered(g, font, Component.literal("?"), x + 13, y + 9, Seals.FADED);
				}
				if (chosen || lit()) {
					g.outline(x, y, 26, 26, chosen ? Art.BLUE : Art.GOLD);
				}
			}
		}
	}

	private final class Recipe extends Page {
		private static final int GRID_X = X + 3, GRID_Y = 38, RESULT_X = X + 126, RESULT_Y = 64;

		Recipe() {
			super(RecipePages.this.book);
		}

		private OpenBooks.@Nullable Entry entry() {
			Family family = picked();
			return family == null ? null : look >= 0 && look < family.looks.size() ? family.looks.get(look) : family.first();
		}

		@Override
		void build() {
			Family family = picked();
			if (family != null && family.looks.size() > 1 && family.isKnown()) {
				for (int i = 0; i < family.looks.size(); i++) {
					add(new Look(family, i, X + 9 + i % COLUMNS * 25, 132 + i / COLUMNS * 25));
				}
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			OpenBooks.Entry entry = entry();
			if (entry == null) {
				return;
			}
			title(g, entry.known() ? entry.result().getHoverName() : Component.translatable("livingseasons.book.recipes.unknown"));
			for (int i = 0; i < 9; i++) {
				int x = GRID_X + i % 3 * 26, y = GRID_Y + i / 3 * 26;
				Art.slot(g, x, y);
				if (entry.known()) {
					ItemStack part = part(entry, i);
					if (!part.isEmpty()) {
						g.item(part, x + 5, y + 5);
					}
				} else {
					Seals.centered(g, font, Component.literal("?"), x + 13, y + 9, Seals.FADED);
				}
			}
			Art.arrow(g, X + 91, RESULT_Y + 4);
			Art.slot(g, RESULT_X, RESULT_Y);
			g.item(entry.result().copyWithCount(1), RESULT_X + 5, RESULT_Y + 5);
			if (!entry.known()) {
				g.fill(RESULT_X + 3, RESULT_Y + 3, RESULT_X + 23, RESULT_Y + 23, 0xD0C4A878);
				Seals.centered(g, font, Component.literal("?"), RESULT_X + 13, RESULT_Y + 9, Seals.FADED);
			} else if (entry.result().getCount() > 1) {
				Seals.centered(g, font, Component.literal("x" + entry.result().getCount()), RESULT_X + 13, RESULT_Y + 29, Seals.INK);
			}
			Art.divider(g, X + 1, 120);
			if (!entry.known() && !entry.hint().isEmpty()) {
				Seals.centered(g, font, Component.translatable("livingseasons.book.recipes.find"), MIDDLE, 133, Seals.FADED);
				Art.slot(g, MIDDLE - 13, 145);
				g.item(entry.hint(), MIDDLE - 8, 150);
				writeCentered(g, entry.hint().getHoverName(), 176, W, Seals.INK);
			}
		}

		/** What lies in one of the nine places. Where several things will do, they take turns. */
		private static ItemStack part(OpenBooks.Entry entry, int place) {
			int column = place % 3, row = place / 3;
			int rows = (entry.grid().size() + entry.width() - 1) / Math.max(1, entry.width());
			// Small recipes lie in the middle.
			int left = entry.width() == 1 ? 1 : 0, top = rows == 1 ? 1 : 0;
			int at = (row - top) * entry.width() + column - left;
			if (column < left || column - left >= entry.width() || row < top || at >= entry.grid().size()) {
				return ItemStack.EMPTY;
			}
			Optional<Ingredient> wanted = entry.grid().get(at);
			List<Holder<Item>> items = wanted.map(i -> i.items().toList()).orElse(List.of());
			return items.isEmpty() ? ItemStack.EMPTY : new ItemStack(items.get((int) (Util.getMillis() / 1200 % items.size())));
		}

		@Override
		List<Component> linesAt(float x, float y) {
			OpenBooks.Entry entry = entry();
			if (entry == null || !entry.known()) {
				return List.of();
			}
			if (x >= GRID_X && y >= GRID_Y && x < GRID_X + 78 && y < GRID_Y + 78) {
				ItemStack part = part(entry, (int) (x - GRID_X) / 26 + (int) (y - GRID_Y) / 26 * 3);
				return part.isEmpty() ? List.of() : List.of(part.getHoverName());
			}
			return x >= RESULT_X && y >= RESULT_Y && x < RESULT_X + 26 && y < RESULT_Y + 26 ? List.of(Art.gold(entry.result().getHoverName())) : List.of();
		}

		private final class Look extends Spot {
			private final OpenBooks.Entry entry;
			private final int n;

			Look(Family family, int n, int x, int y) {
				super(x, y, 20, 20, family.looks.get(n).result().getHoverName());
				this.entry = family.looks.get(n);
				this.n = n;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				look = n;
			}

			@Override
			List<Component> lines() {
				return List.of(Art.gold(getMessage()));
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				boolean chosen = entry() == entry;
				if (chosen || lit()) {
					g.fill(x, y, x + 20, y + 20, chosen ? 0x60CE982C : 0x24785020);
					g.outline(x, y, 20, 20, chosen ? Art.BLUE : Art.GOLD);
				}
				g.item(entry.result().copyWithCount(1), x + 2, y + 2);
				if (!entry.known()) {
					g.fill(x + 1, y + 1, x + 19, y + 19, Art.VEIL);
				}
			}
		}
	}
}
