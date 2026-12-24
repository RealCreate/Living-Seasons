package net.livingseasons.client.book;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.book.OpenBooks;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.PaintedTexture;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.runes.LandPainter;
import net.livingseasons.runes.LandSketch;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.runes.RunePayloads.Entry;
import net.livingseasons.runes.Runestones;
import net.livingseasons.skills.Skills;
import net.livingseasons.story.Stories;
import net.livingseasons.wishes.VillageDragons;
import net.livingseasons.wishes.Wish;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The map: on the left the land you know with your runestones and where the quest line leads, on the right the names of the stones.
 * With enough Exploration the book takes you there.
 */
public final class MapPages {
	private static final Identifier SHEET = LivingSeasons.id("textures/gui/runes/map.png");
	private static final int MAP_Y = 34, MAP_H = 146;
	private static final int ROWS = 6, ROW_H = 18;

	/** The last the server told, kept for the next time the book opens. */
	private static List<Entry> stones = List.of();
	private static int age;
	private static int zoom = 2;
	private static RunePayloads.@Nullable Land land;
	private static @Nullable PaintedTexture texture;

	private final OpenBook book;
	private @Nullable ResourceKey<Level> shown;
	private double centerX;
	private double centerZ;
	private @Nullable UUID picked;
	private int page;

	private MapPages(OpenBook book) {
		this.book = book;
	}

	static void add(OpenBook book, List<Page> pages) {
		MapPages both = new MapPages(book);
		pages.add(both.new Sheet());
		pages.add(both.new Names());
	}

	public static void stones(RunePayloads.OpenMap map) {
		stones = map.stones();
		age++;
	}

	public static void land(RunePayloads.Land newer) {
		if (texture == null) {
			texture = new PaintedTexture(LivingSeasons.id("book_map"), LandSketch.WIDTH, LandSketch.HEIGHT);
		}
		texture.paint(LandPainter.paint(newer));
		land = newer;
	}

	/** The book was closed. */
	static void closed() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
		land = null;
	}

	/** Another world. */
	static void forget() {
		stones = List.of();
		age++;
	}

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, SHEET, x, y, u, v, w, h, 512, 256);
	}

	private static Component name(ResourceKey<Level> dimension) {
		String path = dimension.identifier().getPath();
		return path.equals("overworld") || path.equals("the_nether") || path.equals("the_end") ? Component.translatable("livingseasons.runes." + path)
			: Component.literal(Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' '));
	}

	private boolean isShownHere() {
		return shown == book.player().level().dimension();
	}

	private List<Entry> list() {
		return stones.stream().filter(s -> s.dimension() == shown).sorted(Comparator.comparingDouble(this::distance).thenComparing(Entry::name)).toList();
	}

	private double distance(Entry stone) {
		return book.player().level().dimension() != stone.dimension() ? -1
			: Math.hypot(stone.pos().getX() + 0.5 - book.player().getX(), stone.pos().getZ() + 0.5 - book.player().getZ());
	}

	private @Nullable Entry picked() {
		return stones.stream().filter(s -> s.id().equals(picked)).findFirst().orElse(null);
	}

	private List<ResourceKey<Level>> dimensions() {
		List<ResourceKey<Level>> out = new ArrayList<>(List.of(book.player().level().dimension()));
		for (Entry stone : stones) {
			if (!out.contains(stone.dimension())) {
				out.add(stone.dimension());
			}
		}
		out.sort(Comparator.comparingInt(d -> d == Level.OVERWORLD ? 0 : d == Level.NETHER ? 1 : d == Level.END ? 2 : 3));
		return out;
	}

	private boolean isUnlocked() {
		return book.player().isCreative() || Skills.data(book.player()).bestLevel(OpenBooks.TRAVEL_SKILL) >= book.travelLevel();
	}

	private boolean isResting() {
		return book.player().getCooldowns().isOnCooldown(new ItemStack(Runestones.TABLET));
	}

	private boolean canPay(Entry stone) {
		return stone.cost() >= 0 && stone.cost() <= Math.max(0, book.player().experienceLevel);
	}

	private boolean canTravel(@Nullable Entry stone) {
		return stone != null && isUnlocked() && !isResting() && canPay(stone);
	}

	private void askLand() {
		if (shown == Level.OVERWORLD && isShownHere()) {
			ClientPlayNetworking.send(new RunePayloads.AskLand((int) Math.round(centerX), (int) Math.round(centerZ), blocksPerCell()));
		}
	}

	private static int blocksPerCell() {
		return LandSketch.ZOOMS[zoom];
	}

	private void show(ResourceKey<Level> dimension) {
		shown = dimension;
		page = 0;
		picked = null;
		centerX = book.player().getX();
		centerZ = book.player().getZ();
		if (!isShownHere()) {
			list().stream().findFirst().ifPresent(this::center);
		}
		askLand();
	}

	private void center(Entry stone) {
		centerX = stone.pos().getX();
		centerZ = stone.pos().getZ();
	}

	private void pick(Entry stone) {
		if (stone.id().equals(picked) && canTravel(stone)) {
			travel();
			return;
		}
		picked = stone.id();
		// A stone that is off the map moves into its middle.
		double x = placeX(stone.pos().getX()), y = placeY(stone.pos().getZ());
		if (x < Page.X + 8 || y < MAP_Y + 14 || x > Page.X + Page.W - 8 || y > MAP_Y + MAP_H - 6) {
			center(stone);
			askLand();
		}
	}

	private void travel() {
		Entry stone = picked();
		if (canTravel(stone)) {
			ClientPlayNetworking.send(new RunePayloads.Travel(RunePayloads.BOOK, stone.id()));
			book.onClose();
		}
	}

	private double placeX(double x) {
		return Page.MIDDLE + (x + 0.5 - centerX) / blocksPerCell() * 2;
	}

	private double placeY(double z) {
		return MAP_Y + MAP_H / 2.0 + (z + 0.5 - centerZ) / blocksPerCell() * 2;
	}

	private Component price(Entry stone) {
		return stone.cost() <= 0 ? Component.translatable("livingseasons.runes.free")
			: Component.translatable(stone.cost() == 1 ? "livingseasons.runes.level" : "livingseasons.runes.levels", stone.cost());
	}

	// --- Left ---

	private final class Sheet extends Page {
		private boolean dragging;

		Sheet() {
			super(MapPages.this.book);
		}

		@Override
		int state() {
			return age;
		}

		@Override
		void shown() {
			// Prices and names may be old, and so may the land.
			book.ask();
			show(player().level().dimension());
		}

		@Override
		void build() {
			add(new Sign(X + W - 16, MAP_Y + MAP_H - 31, 0, "livingseasons.runes.closer", -1));
			add(new Sign(X + W - 16, MAP_Y + MAP_H - 16, 1, "livingseasons.runes.further", 1));
			int x = X;
			List<ResourceKey<Level>> dimensions = dimensions();
			for (ResourceKey<Level> dimension : dimensions) {
				int w = (W - 2 * (dimensions.size() - 1)) / dimensions.size();
				add(new Tab(dimension, x, dimensions.size() == 1 ? W : w));
				x += w + 2;
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.book.map"));
			g.fill(X - 1, MAP_Y - 1, X + W + 1, MAP_Y + MAP_H + 1, Art.TROUGH_EDGE);
			g.fill(X, MAP_Y, X + W, MAP_Y + MAP_H, 0xFFE4CEA0);
			Bent.clipped(X, MAP_Y, X + W, MAP_Y + MAP_H, () -> {
				drawLand(g);
				drawMarks(g);
			});
			part(g, X + 3, MAP_Y + 3, 448, 0, 22, 22);
		}

		private void drawLand(GuiGraphicsExtractor g) {
			RunePayloads.Land drawn = land;
			if (drawn == null || texture == null || shown != Level.OVERWORLD) {
				return;
			}
			// Until the new land arrives, the old one moves and grows with the map.
			float grow = 2f * drawn.blocksPerCell() / blocksPerCell();
			g.pose().pushMatrix();
			g.pose().translate((float) placeX(drawn.centerX() - 0.5), (float) placeY(drawn.centerZ() - 0.5));
			g.pose().scale(grow, grow);
			ClientCompat.blit(g, texture.id, -LandSketch.WIDTH / 2, -LandSketch.HEIGHT / 2, 0, 0, LandSketch.WIDTH, LandSketch.HEIGHT, LandSketch.WIDTH, LandSketch.HEIGHT);
			g.pose().popMatrix();
		}

		private void drawMarks(GuiGraphicsExtractor g) {
			Entry chosen = picked();
			int meX = (int) Math.round(placeX(player().getX() - 0.5)), meY = (int) Math.round(placeY(player().getZ() - 0.5));
			if (isShownHere() && chosen != null && chosen.dimension() == shown) {
				double toX = placeX(chosen.pos().getX()), toY = placeY(chosen.pos().getZ());
				int dots = (int) Math.min(200, Math.hypot(toX - meX, toY - meY) / 6);
				for (int i = 1; i < dots; i++) {
					int x = (int) Math.round(meX + (toX - meX) * i / dots), y = (int) Math.round(meY + (toY - meY) * i / dots);
					g.fill(x - 1, y - 1, x + 1, y + 1, Seals.RED);
				}
			}
			if (shown == Level.OVERWORLD) {
				goals().forEach(goal -> flag(g, goal));
			}
			for (Entry stone : list().reversed()) {
				int x = (int) Math.round(placeX(stone.pos().getX())), y = (int) Math.round(placeY(stone.pos().getZ()));
				part(g, x - 7, y - 14, stone.id().equals(picked) ? 418 : 402, stone.kind().ordinal() * 18, 14, 16);
			}
			if (isShownHere()) {
				part(g, meX - 5, meY - 5, 436, 0, 10, 10);
			}
		}

		/** Where the quest line and a village's wish lead. */
		private List<BlockPos> goals() {
			List<BlockPos> out = new ArrayList<>();
			Stories.of(player()).target().ifPresent(target -> out.add(target.pos()));
			Wish wish = VillageDragons.wish(player());
			if (wish != null) {
				out.add(wish.isFound() ? wish.center() : wish.where());
			}
			return out;
		}

		/** A blue flag, at the edge of the map if the place is further away. */
		private void flag(GuiGraphicsExtractor g, BlockPos pos) {
			int x = (int) Math.round(Math.clamp(placeX(pos.getX()), X + 5, X + W - 12)), y = (int) Math.round(Math.clamp(placeY(pos.getZ()), MAP_Y + 14, MAP_Y + MAP_H - 4));
			g.fill(x - 1, y - 12, x + 1, y, Seals.INK);
			for (int i = 0; i < 4; i++) {
				g.fill(x + 1, y - 12 + i, x + 9 - i * 2, y - 11 + i, i == 0 ? 0xFF5A82CC : Art.BLUE);
				g.fill(x + 1, y - 5 - i, x + 9 - i * 2, y - 4 - i, Art.BLUE);
			}
		}

		private @Nullable Entry pinAt(float x, float y) {
			if (!isOnMap(x, y)) {
				return null;
			}
			Entry best = null;
			double closest = 100;
			for (Entry stone : list()) {
				double dx = Math.abs(placeX(stone.pos().getX()) - x), dy = Math.abs(placeY(stone.pos().getZ()) - 7 - y);
				if (dx < 9 && dy < 10 && dx + dy < closest) {
					closest = dx + dy;
					best = stone;
				}
			}
			return best;
		}

		private static boolean isOnMap(float x, float y) {
			return x >= X && y >= MAP_Y && x < X + W && y < MAP_Y + MAP_H;
		}

		@Override
		boolean pressed(float x, float y) {
			Entry stone = pinAt(x, y);
			if (stone != null) {
				pick(stone);
				return true;
			}
			dragging = isOnMap(x, y);
			return dragging;
		}

		@Override
		void dragged(float dx, float dy) {
			if (dragging) {
				centerX -= dx / 2 * blocksPerCell();
				centerZ -= dy / 2 * blocksPerCell();
			}
		}

		@Override
		void released() {
			if (dragging) {
				dragging = false;
				askLand();
			}
		}

		@Override
		boolean scrolled(float x, float y, double up) {
			if (!isOnMap(x, y)) {
				return false;
			}
			zoom(up > 0 ? -1 : 1);
			return true;
		}

		private void zoom(int by) {
			int next = Math.clamp(zoom + by, 0, LandSketch.ZOOMS.length - 1);
			if (next != zoom) {
				zoom = next;
				askLand();
			}
		}

		@Override
		List<Component> linesAt(float x, float y) {
			Entry stone = pinAt(x, y);
			return stone == null ? List.of() : List.of(Art.gold(Component.literal(stone.name())),
				Art.plain(Runestones.BLOCKS.get(stone.kind()).get(stone.rock()).getName()), isUnlocked() && !canPay(stone) ? Art.red(price(stone)) : Art.plain(price(stone)));
		}

		private final class Sign extends Spot {
			private final int sign;
			private final int by;

			Sign(int x, int y, int sign, String name, int by) {
				super(x, y, 13, 13, Component.translatable(name));
				this.sign = sign;
				this.by = by;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				zoom(by);
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				part(g, x, y, lit() ? 417 : 402, 56 + sign * 15, 13, 13);
			}
		}

		private final class Tab extends WordSpot {
			private final ResourceKey<Level> dimension;

			Tab(ResourceKey<Level> dimension, int x, int w) {
				super(x, MAP_Y + MAP_H + 4, w, 13, name(dimension), Seals.GOLD_INK);
				this.dimension = dimension;
			}

			@Override
			boolean isOn() {
				return dimension == shown;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				MapPages.this.show(dimension);
				book.rebuild();
			}
		}
	}

	// --- Right ---

	private final class Names extends Page {
		Names() {
			super(MapPages.this.book);
		}

		@Override
		int state() {
			return book.contentsAge() * 4 + (isUnlocked() ? 1 : 0) + (isResting() ? 2 : 0);
		}

		@Override
		void build() {
			List<Entry> list = list();
			int pages = Math.max(1, (list.size() + ROWS - 1) / ROWS);
			page = Math.clamp(page, 0, pages - 1);
			for (int i = 0; i < ROWS && page * ROWS + i < list.size(); i++) {
				add(new Row(list.get(page * ROWS + i), 34 + i * ROW_H));
			}
			if (pages > 1) {
				add(new Arrow(X + 2, true, pages));
				add(new Arrow(X + W - 16, false, pages));
			}
			if (isUnlocked()) {
				add(new Go());
			}
		}

		@Override
		boolean scrolled(float x, float y, double up) {
			int pages = Math.max(1, (list().size() + ROWS - 1) / ROWS);
			if (y > 34 + ROWS * ROW_H || pages < 2) {
				return false;
			}
			page = Math.clamp(page + (up > 0 ? -1 : 1), 0, pages - 1);
			book.rebuild();
			return true;
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.runes.map"));
			if (list().isEmpty()) {
				writeCentered(g, Component.translatable("livingseasons.book.map.none"), 74, W - 20, Seals.FADED);
			}
			Entry stone = picked();
			if (stone != null) {
				double distance = distance(stone);
				Component where = distance < 0 ? name(stone.dimension()) : Component.translatable("livingseasons.runes.blocks", String.format(Locale.ROOT, "%,d", Math.round(distance)));
				Seals.centered(g, font, cut(Component.literal(stone.name()), W - 40), MIDDLE, 149, Seals.INK);
				Seals.centered(g, font, where, MIDDLE, 159, Seals.FADED);
			}
			if (!isUnlocked()) {
				int level = Skills.data(player()).bestLevel(OpenBooks.TRAVEL_SKILL);
				String of = level + "/" + book.travelLevel();
				int right = X + W - 4 - font.width(of);
				Art.part(g, X + 4, 185, 74, 54, 9, 10);
				Component skill = Component.literal(OpenBooks.TRAVEL_SKILL.displayName);
				g.text(font, skill, X + 17, 186, Seals.INK, false);
				int from = X + 22 + font.width(skill);
				Art.bar(g, from, 186, right - from - 5, 7, level / (float) book.travelLevel(), Seals.GREEN);
				g.text(font, of, right, 186, Seals.INK, false);
				Seals.centered(g, font, Component.translatable("livingseasons.book.map.locked"), MIDDLE, 172, Seals.FADED);
			}
		}

		private final class Row extends Spot {
			private final Entry stone;

			Row(Entry stone, int y) {
				super(X, y, W, ROW_H, Component.literal(stone.name()));
				this.stone = stone;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				pick(stone);
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				boolean chosen = stone.id().equals(picked);
				if (chosen || lit()) {
					g.fill(x, y, x + w, y + h, chosen ? 0x60CE982C : 0x24785020);
				}
				part(g, x + 2, y + 1, chosen ? 418 : 402, stone.kind().ordinal() * 18, 14, 16);
				String cost = isUnlocked() ? String.valueOf(stone.cost()) : "";
				int right = x + w - 4 - font.width(cost);
				g.text(font, cost, right, y + 5, canPay(stone) ? Seals.GREEN : Seals.RED, false);
				g.text(font, Seals.cut(font, stone.name(), right - x - 26), x + 20, y + 5, Seals.INK, false);
			}
		}

		private final class Arrow extends Spot {
			private final boolean back;
			private final int pages;

			Arrow(int x, boolean back, int pages) {
				super(x, 151, 14, 11, Component.translatable(back ? "livingseasons.runes.back" : "livingseasons.runes.next"));
				this.back = back;
				this.pages = pages;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				page = Math.floorMod(page + (back ? -1 : 1), pages);
				book.rebuild();
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				Seals.part(g, x, y, back ? 84 : 100, lit() ? 123 : 110, 14, 11);
			}
		}

		private final class Go extends Spot {
			Go() {
				super(MIDDLE - 52, 174, 104, 18, Component.translatable("livingseasons.runes.travel"));
			}

			@Override
			public void onPress(InputWithModifiers input) {
				travel();
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				Entry stone = picked();
				boolean ready = canTravel(stone);
				part(g, x, y, 402, 104 + (ready ? lit() ? 20 : 0 : 40), 104, 18);
				Component text = isResting() ? Component.translatable("livingseasons.book.map.resting") : stone == null ? Component.translatable("livingseasons.runes.pick")
					: stone.cost() > 0 ? Component.translatable(stone.cost() == 1 ? "livingseasons.runes.travel_level" : "livingseasons.runes.travel_levels", stone.cost()) : getMessage();
				Seals.centered(g, font, text, x + 52, y + 5, ready ? 0xFFFFF0C8 : 0xFF6A5434);
			}
		}
	}
}
