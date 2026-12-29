package net.livingseasons.client.book;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.book.OpenBooks;
import net.livingseasons.book.Waypoints;
import net.livingseasons.book.Waypoints.Waypoint;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.PaintedTexture;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.hud.Pin;
import net.livingseasons.client.hud.PlaceNames;
import net.livingseasons.client.runes.LandPainter;
import net.livingseasons.config.SeasonsConfig;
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
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The map: on the left the land you know with your runestones, the places you marked and where the quest line leads,
 * on the right the names of them. With enough Exploration the book takes you there, and the compass ring leads there on foot.
 */
public final class MapPages {
	private static final Identifier SHEET = LivingSeasons.id("textures/gui/runes/map.png");
	private static final int MAP_Y = 34, MAP_H = 146;
	private static final int LIST_Y = 47, ROWS = 5, ROW_H = 16;

	/** The last the server told, kept for the next time the book opens. */
	private static List<Entry> stones = List.of();
	private static int age;
	private static int zoom = 2;
	/** Whether the right page lists the marked places instead of the stones. */
	private static boolean marks;
	private static RunePayloads.@Nullable Land land;
	private static @Nullable PaintedTexture texture;

	private final OpenBook book;
	private @Nullable ResourceKey<Level> shown;
	private double centerX;
	private double centerZ;
	private @Nullable UUID picked;
	private int page;
	/** The next click on the map marks a place. */
	private boolean placing;
	/** The name being written for the marked place that is picked. */
	private @Nullable String naming;
	/** A place that was just marked, until the server has it. */
	private @Nullable Waypoint fresh;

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
		texture.paint(LandPainter.paint(newer, true));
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

	private boolean isShownHere() {
		return shown == book.player().level().dimension();
	}

	private List<Entry> list() {
		return stones.stream().filter(s -> s.dimension() == shown).sorted(Comparator.comparingDouble((Entry s) -> distance(s)).thenComparing(Entry::name)).toList();
	}

	/** The marked places of the dimension on the map, the closest first. */
	private List<Waypoint> points() {
		return Waypoints.of(book.player()).points().stream().filter(p -> p.dimension() == shown)
			.sorted(Comparator.comparingDouble((Waypoint p) -> distance(p.dimension(), p.pos())).thenComparing(Waypoint::name)).toList();
	}

	private double distance(Entry stone) {
		return distance(stone.dimension(), stone.pos());
	}

	private double distance(ResourceKey<Level> dimension, BlockPos pos) {
		return book.player().level().dimension() != dimension ? -1 : Math.hypot(pos.getX() + 0.5 - book.player().getX(), pos.getZ() + 0.5 - book.player().getZ());
	}

	private @Nullable Entry picked() {
		return stones.stream().filter(s -> s.id().equals(picked)).findFirst().orElse(null);
	}

	private @Nullable Waypoint point() {
		Waypoint point = Waypoints.of(book.player()).get(picked);
		return point == null && fresh != null && fresh.id().equals(picked) ? fresh : point;
	}

	private List<ResourceKey<Level>> dimensions() {
		List<ResourceKey<Level>> out = new ArrayList<>(List.of(book.player().level().dimension()));
		for (Entry stone : stones) {
			if (!out.contains(stone.dimension())) {
				out.add(stone.dimension());
			}
		}
		for (GlobalPos place : book.places()) {
			if (!out.contains(place.dimension())) {
				out.add(place.dimension());
			}
		}
		for (Waypoint point : Waypoints.of(book.player()).points()) {
			if (!out.contains(point.dimension())) {
				out.add(point.dimension());
			}
		}
		out.sort(Comparator.comparingInt(d -> d == Level.OVERWORLD ? 0 : d == Level.NETHER ? 1 : d == Level.END ? 2 : 3));
		return out;
	}

	/** The level that the picked kind of trip asks for. */
	private int level() {
		return marks ? book.waypointLevel() : book.travelLevel();
	}

	private boolean isUnlocked() {
		return book.player().isCreative() || Skills.data(book.player()).bestLevel(OpenBooks.TRAVEL_SKILL) >= level();
	}

	private boolean isResting() {
		return book.player().getCooldowns().isOnCooldown(new ItemStack(Runestones.TABLET));
	}

	private boolean canPay(int cost) {
		return cost >= 0 && cost <= Math.max(0, book.player().experienceLevel);
	}

	private int cost(Waypoint point) {
		return point.dimension() != book.player().level().dimension() ? Runestones.OTHER_WORLD : Runestones.price(book.player(), point.dimension(), point.pos(), book.waypointPrice());
	}

	/** What the trip to the picked place costs, or less than 0 if nothing is picked or the book does not lead there. */
	private int cost() {
		Waypoint point = point();
		Entry stone = picked();
		return marks ? point == null ? -1 : cost(point) : stone == null ? -1 : stone.cost();
	}

	private boolean canTravel() {
		return isUnlocked() && !isResting() && canPay(cost());
	}

	private void askLand() {
		if (shown != null) {
			ClientPlayNetworking.send(RunePayloads.AskLand.around(shown, centerX, centerZ, blocksPerCell()));
		}
	}

	private static int blocksPerCell() {
		return LandSketch.ZOOMS[zoom];
	}

	private void show(ResourceKey<Level> dimension) {
		shown = dimension;
		page = 0;
		unpick();
		centerX = book.player().getX();
		centerZ = book.player().getZ();
		if (!isShownHere()) {
			book.places().stream().filter(place -> place.dimension() == dimension).map(GlobalPos::pos).findFirst()
				.or(() -> list().stream().map(Entry::pos).findFirst()).or(() -> points().stream().map(Waypoint::pos).findFirst()).ifPresent(this::center);
		}
		askLand();
	}

	private void center(BlockPos pos) {
		centerX = pos.getX();
		centerZ = pos.getZ();
	}

	private void pick(Entry stone) {
		if (stone.id().equals(picked) && canTravel()) {
			travel();
			return;
		}
		pick(stone.id(), stone.pos(), false);
	}

	private void pick(Waypoint point) {
		if (point.id().equals(picked)) {
			unpick();
			book.rebuild();
			return;
		}
		pick(point.id(), point.pos(), true);
	}

	private void unpick() {
		finishName();
		picked = null;
	}

	private void pick(UUID id, BlockPos pos, boolean mark) {
		finishName();
		if (marks != mark) {
			marks = mark;
			page = 0;
		}
		picked = id;
		// A place that is off the map moves into its middle.
		double x = placeX(pos.getX()), y = placeY(pos.getZ());
		if (x < Page.X + 8 || y < MAP_Y + 14 || x > Page.X + Page.W - 8 || y > MAP_Y + MAP_H - 6) {
			center(pos);
			askLand();
		}
		book.rebuild();
	}

	// --- Marking places ---

	/** Marks a place and asks for its name. */
	private void mark(BlockPos pos) {
		placing = false;
		int number = Waypoints.of(book.player()).points().size() + 1;
		if (shown == null || number > Waypoints.MOST) {
			return;
		}
		finishName();
		fresh = new Waypoint(UUID.randomUUID(), Component.translatable("livingseasons.waypoint.name", number).getString(), number - 1, shown, pos, true);
		change(fresh);
		pick(fresh.id(), pos, true);
		naming = "";
		page = Math.max(0, points().stream().map(Waypoint::id).toList().indexOf(picked)) / ROWS;
	}

	private void markHere() {
		if (!isShownHere()) {
			show(book.player().level().dimension());
		}
		mark(book.player().blockPosition());
	}

	/** Where on the land a click on the map is. Close to the player it means where they stand. */
	private void markAt(float x, float y) {
		if (isShownHere() && Math.hypot(placeX(book.player().getX() - 0.5) - x, placeY(book.player().getZ() - 0.5) - y) < 5) {
			markHere();
			return;
		}
		mark(new BlockPos((int) Math.floor(centerX + (x - Page.MIDDLE) * blocksPerCell()), Waypoints.UNKNOWN_HEIGHT,
			(int) Math.floor(centerZ + (y - MAP_Y - MAP_H / 2.0) * blocksPerCell())));
	}

	private void change(Waypoint point) {
		if (fresh != null && fresh.id().equals(point.id())) {
			fresh = point;
		}
		ClientPlayNetworking.send(new Waypoints.Put(point));
	}

	private void finishName() {
		Waypoint point = point();
		if (naming != null && !naming.isBlank() && point != null) {
			change(point.named(naming));
		}
		naming = null;
	}

	private void follow(Waypoint point) {
		boolean already = Waypoints.of(book.player()).follows(point.id());
		ClientPlayNetworking.send(new Waypoints.Follow(already ? Optional.empty() : Optional.of(point)));
		if (!already && !SeasonsConfig.INSTANCE.compassRing) {
			toggleRing();
		}
	}

	private static void toggleRing() {
		SeasonsConfig.INSTANCE.compassRing = !SeasonsConfig.INSTANCE.compassRing;
		SeasonsConfig.INSTANCE.save();
	}

	private void travel() {
		if (picked != null && canTravel()) {
			ClientPlayNetworking.send(new RunePayloads.Travel(RunePayloads.BOOK, picked));
			book.onClose();
		}
	}

	private double placeX(double x) {
		return Page.MIDDLE + (x + 0.5 - centerX) / blocksPerCell();
	}

	private double placeY(double z) {
		return MAP_Y + MAP_H / 2.0 + (z + 0.5 - centerZ) / blocksPerCell();
	}

	private Component price(Entry stone) {
		return stone.cost() < 0 ? Component.translatable("livingseasons.runes.other_world") : stone.cost() == 0 ? Component.translatable("livingseasons.runes.free")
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
			add(new Rose());
			add(new Marker());
			add(new Sign(X + W - 16, MAP_Y + MAP_H - 31, 0, "livingseasons.runes.closer", -1));
			add(new Sign(X + W - 16, MAP_Y + MAP_H - 16, 1, "livingseasons.runes.further", 1));
			// Longer names get more room.
			List<ResourceKey<Level>> dimensions = dimensions();
			int names = dimensions.stream().mapToInt(d -> font.width(PlaceNames.dimension(d))).sum();
			int spare = W - 2 * (dimensions.size() - 1) - names;
			int x = X;
			for (int i = 0; i < dimensions.size(); i++) {
				int w = i + 1 == dimensions.size() ? X + W - x : font.width(PlaceNames.dimension(dimensions.get(i))) + spare / dimensions.size();
				add(new Tab(dimensions.get(i), x, w));
				x += w + 2;
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.book.map"));
			g.fill(X - 1, MAP_Y - 1, X + W + 1, MAP_Y + MAP_H + 1, Art.TROUGH_EDGE);
			g.fill(X, MAP_Y, X + W, MAP_Y + MAP_H, LandPainter.FOG);
			Bent.clipped(X, MAP_Y, X + W, MAP_Y + MAP_H, () -> {
				drawLand(g);
				drawMarks(g);
			});
			if (placing) {
				g.outline(X - 1, MAP_Y - 1, W + 2, MAP_H + 2, Art.BLUE);
				g.outline(X, MAP_Y, W, MAP_H, Art.BLUE);
			}
		}

		private void drawLand(GuiGraphicsExtractor g) {
			RunePayloads.Land drawn = land;
			if (drawn == null || texture == null || shown != drawn.dimension()) {
				return;
			}
			// Until the new land arrives, the old one moves and grows with the map.
			float grow = (float) drawn.blocksPerCell() / blocksPerCell();
			g.pose().pushMatrix();
			g.pose().translate((float) placeX(drawn.centerX() - 0.5), (float) placeY(drawn.centerZ() - 0.5));
			g.pose().scale(grow, grow);
			ClientCompat.blit(g, texture.id, -LandSketch.WIDTH / 2, -LandSketch.HEIGHT / 2, 0, 0, LandSketch.WIDTH, LandSketch.HEIGHT, LandSketch.WIDTH, LandSketch.HEIGHT);
			g.pose().popMatrix();
		}

		private void drawMarks(GuiGraphicsExtractor g) {
			Entry stoneChosen = picked();
			Waypoint pointChosen = point();
			BlockPos chosen = stoneChosen != null ? stoneChosen.pos() : pointChosen != null ? pointChosen.pos() : null;
			double meX = placeX(player().getX() - 0.5), meY = placeY(player().getZ() - 0.5);
			if (isShownHere() && chosen != null) {
				double toX = placeX(chosen.getX()), toY = placeY(chosen.getZ());
				int dots = (int) Math.min(200, Math.hypot(toX - meX, toY - meY) / 6);
				for (int i = 1; i < dots; i++) {
					Pin.on(g, meX + (toX - meX) * i / dots, meY + (toY - meY) * i / dots, () -> g.fill(-1, -1, 1, 1, Seals.RED));
				}
			}
			for (RunePayloads.Village village : villages()) {
				Pin.on(g, placeX(village.x()), placeY(village.z()), () -> Pin.village(g));
			}
			if (shown == Level.OVERWORLD) {
				goals().forEach(goal -> flag(g, goal));
			}
			for (Entry stone : list().reversed()) {
				Pin.on(g, placeX(stone.pos().getX()), placeY(stone.pos().getZ()), () -> part(g, -7, -14, stone.id().equals(picked) ? 418 : 402, stone.kind().ordinal() * 18, 14, 16));
			}
			Waypoints.Marks all = Waypoints.of(player());
			for (Waypoint point : points().reversed()) {
				Pin.on(g, placeX(point.pos().getX()), placeY(point.pos().getZ()), () -> Pin.pin(g, 0, 0, point.color(), point.id().equals(picked) || all.follows(point.id())));
			}
			if (isShownHere()) {
				Pin.on(g, meX, meY, () -> Pin.head(g, player(), meX > X + 12 && meX < X + W - 12 && meY > MAP_Y + 12 && meY < MAP_Y + MAP_H - 12));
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
			Pin.on(g, Math.clamp(placeX(pos.getX()), X + 5, X + W - 12), Math.clamp(placeY(pos.getZ()), MAP_Y + 14, MAP_Y + MAP_H - 4), () -> {
				g.fill(-1, -12, 1, 0, Seals.INK);
				for (int i = 0; i < 4; i++) {
					g.fill(1, -12 + i, 9 - i * 2, -11 + i, i == 0 ? 0xFF5A82CC : Art.BLUE);
					g.fill(1, -5 - i, 9 - i * 2, -4 - i, Art.BLUE);
				}
			});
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

		private @Nullable Waypoint markAt(float x, float y) {
			Waypoint best = null;
			double closest = 100;
			for (Waypoint point : isOnMap(x, y) ? points() : List.<Waypoint>of()) {
				double dx = Math.abs(placeX(point.pos().getX()) - x), dy = Math.abs(placeY(point.pos().getZ()) - 5 - y);
				if (dx < 6 && dy < 7 && dx + dy < closest) {
					closest = dx + dy;
					best = point;
				}
			}
			return best;
		}

		private List<RunePayloads.Village> villages() {
			RunePayloads.Land drawn = land;
			return drawn == null || shown != drawn.dimension() ? List.of() : drawn.villages();
		}

		private static boolean isOnMap(float x, float y) {
			return x >= X && y >= MAP_Y && x < X + W && y < MAP_Y + MAP_H;
		}

		@Override
		boolean marked(float x, float y) {
			if (isOnMap(x, y)) {
				MapPages.this.markAt(x, y);
				return true;
			}
			return false;
		}

		@Override
		boolean pressed(float x, float y) {
			if (placing && isOnMap(x, y)) {
				MapPages.this.markAt(x, y);
				return true;
			}
			Waypoint point = markAt(x, y);
			if (point != null) {
				pick(point);
				return true;
			}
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
				centerX -= dx * blocksPerCell();
				centerZ -= dy * blocksPerCell();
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
			Waypoint point = markAt(x, y);
			if (point != null) {
				return List.of(Art.gold(Component.literal(point.name())), Art.plain(where(point.dimension(), point.pos())), Art.plain(place(point)));
			}
			Entry stone = pinAt(x, y);
			if (stone == null) {
				return isOnMap(x, y) ? villages().stream().filter(v -> Math.abs(placeX(v.x()) - x) < 11 && Math.abs(placeY(v.z()) - y) < 7).findFirst()
					.map(v -> List.<Component>of(Art.gold(Component.literal(v.name())), Art.plain(where(shown, new BlockPos(v.x(), 0, v.z()))))).orElse(List.of()) : List.of();
			}
			return List.of(Art.gold(Component.literal(stone.name())),
				Art.plain(Runestones.BLOCKS.get(stone.kind()).get(stone.rock()).getName()), isUnlocked() && !canPay(stone.cost()) ? Art.red(price(stone)) : Art.plain(price(stone)));
		}

		/** Turns the compass ring at the top of the screen on and off. */
		private final class Rose extends Spot {
			Rose() {
				super(X + 3, MAP_Y + 3, 22, 22, Component.translatable("livingseasons.waypoint.ring"));
			}

			@Override
			public void onPress(InputWithModifiers input) {
				toggleRing();
			}

			@Override
			List<Component> lines() {
				return List.of(Art.gold(getMessage()), Art.plain(Component.translatable(SeasonsConfig.INSTANCE.compassRing ? "options.on" : "options.off")));
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				if (lit()) {
					g.fill(x + 2, y + 2, x + 20, y + 20, 0x60F6D676);
				}
				part(g, x, y, 448, 0, 22, 22);
				if (SeasonsConfig.INSTANCE.compassRing) {
					Art.check(g, x + 14, y + 14);
				}
			}
		}

		/** The next click on the map marks a place. */
		private final class Marker extends Spot {
			Marker() {
				super(X + 3, MAP_Y + MAP_H - 16, 13, 13, Component.translatable("livingseasons.waypoint.mark"));
			}

			@Override
			public void onPress(InputWithModifiers input) {
				placing = !placing;
			}

			@Override
			List<Component> lines() {
				return List.of(Art.gold(getMessage()), Art.plain(Component.translatable("livingseasons.waypoint.mark.how")));
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				part(g, x, y, lit() || placing ? 417 : 402, 86, 13, 13);
				g.fill(x + 3, y + 3, x + 10, y + 10, lit() || placing ? Art.GOLD_LIGHT : 0xFFCCBA94);
				Pin.pin(g, x + 6, y + 12, 5, false);
			}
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
				super(x, MAP_Y + MAP_H + 4, w, 13, PlaceNames.dimension(dimension), Seals.GOLD_INK);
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

	private Component where(ResourceKey<Level> dimension, BlockPos pos) {
		double distance = distance(dimension, pos);
		return distance < 0 ? PlaceNames.dimension(dimension) : Component.translatable("livingseasons.runes.blocks", String.format(Locale.ROOT, "%,d", Math.round(distance)));
	}

	private static Component place(Waypoint point) {
		BlockPos pos = point.pos();
		return Component.literal(pos.getY() == Waypoints.UNKNOWN_HEIGHT ? pos.getX() + ", " + pos.getZ() : pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
	}

	// --- Right ---

	private final class Names extends Page {
		Names() {
			super(MapPages.this.book);
		}

		@Override
		int state() {
			return ((book.contentsAge() * 4 + (isUnlocked() ? 1 : 0) + (isResting() ? 2 : 0)) * 31 + Waypoints.of(player()).hashCode()) * 31 + Objects.hashCode(picked);
		}

		private int pages() {
			return Math.max(1, ((marks ? points() : list()).size() + ROWS - 1) / ROWS);
		}

		@Override
		void build() {
			page = Math.clamp(page, 0, pages() - 1);
			add(new Kind(X + 17, false));
			add(new Kind(X + 82, true));
			if (pages() > 1) {
				add(new Arrow(X, true));
				add(new Arrow(X + W - 14, false));
			}
			int y = LIST_Y;
			if (marks) {
				for (Waypoint point : points().stream().skip((long) page * ROWS).limit(ROWS).toList()) {
					add(new PointRow(point, y));
					y += ROW_H;
				}
			} else {
				for (Entry stone : list().stream().skip((long) page * ROWS).limit(ROWS).toList()) {
					add(new Row(stone, y));
					y += ROW_H;
				}
			}
			Waypoint point = point();
			Entry stone = picked();
			if (marks && point != null) {
				add(new Quill());
				for (int color = 0; color < Waypoints.COLORS; color++) {
					add(new Color(color));
				}
				add(new Choice(X, 62, "follow", Seals.GOLD_INK));
				add(new Choice(X + 64, 50, "on_ring", Art.BLUE));
				add(new Choice(X + 116, 46, "remove", Seals.RED));
			} else if (marks) {
				add(new Here());
			} else if (stone != null) {
				add(new Choice(MIDDLE - 35, 70, "follow", Seals.GOLD_INK));
			}
			if (isUnlocked() && (!marks || point != null) && cost() != Runestones.OTHER_WORLD) {
				add(new Go());
			}
		}

		@Override
		void closed() {
			finishName();
		}

		@Override
		boolean scrolled(float x, float y, double up) {
			if (y > LIST_Y + ROWS * ROW_H || pages() < 2) {
				return false;
			}
			page = Math.clamp(page + (up > 0 ? -1 : 1), 0, pages() - 1);
			book.rebuild();
			return true;
		}

		@Override
		boolean typed(String letter) {
			if (naming == null) {
				return false;
			}
			if (naming.length() + letter.length() <= Waypoints.NAME_LENGTH) {
				naming += letter;
			}
			return true;
		}

		@Override
		boolean pressed(KeyEvent key) {
			if (naming == null) {
				return false;
			}
			if (key.isConfirmation()) {
				finishName();
			} else if (key.isEscape()) {
				naming = null;
			} else if (key.key() == InputConstants.KEY_BACKSPACE && !naming.isEmpty()) {
				naming = naming.substring(0, naming.offsetByCodePoints(naming.length(), -1));
			}
			// Letters come as typed letters, and must not close the book or turn a page.
			return true;
		}

		@Override
		boolean pressed(float x, float y) {
			finishName();
			return false;
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.waypoint.places"));
			if (!marks && list().isEmpty()) {
				writeCentered(g, Component.translatable("livingseasons.book.map.none"), 74, W - 20, Seals.FADED);
			} else if (marks && points().isEmpty()) {
				writeCentered(g, Component.translatable("livingseasons.waypoint.none"), 66, W - 16, Seals.FADED);
			}
			Entry stone = picked();
			Waypoint point = point();
			if (marks && point != null) {
				String name = naming == null ? point.name() : naming + (Util.getMillis() / 400 % 2 == 0 ? "_" : " ");
				Component shownName = naming != null && naming.isEmpty() ? Component.literal(point.name()) : cut(Component.literal(name), W - 36);
				if (naming != null) {
					g.fill(X + 16, 127, X + W - 16, 138, 0x30785020);
					g.fill(X + 16, 138, X + W - 16, 139, Seals.GOLD_INK);
				}
				Seals.centered(g, font, shownName, MIDDLE, 129, naming != null && naming.isEmpty() ? Seals.FADED : Seals.INK);
				Seals.centered(g, font, where(point.dimension(), point.pos()), MIDDLE, 140, Seals.FADED);
			} else if (!marks && stone != null) {
				Seals.centered(g, font, cut(Component.literal(stone.name()), W - 10), MIDDLE, 131, Seals.INK);
				Seals.centered(g, font, where(stone.dimension(), stone.pos()), MIDDLE, 142, Seals.FADED);
			}
			if (!isUnlocked() && (!marks || point != null)) {
				int level = Skills.data(player()).bestLevel(OpenBooks.TRAVEL_SKILL);
				String of = level + "/" + level();
				int right = X + W - 4 - font.width(of);
				Art.part(g, X + 4, 188, 74, 54, 9, 10);
				Component skill = Component.literal(OpenBooks.TRAVEL_SKILL.displayName);
				g.text(font, skill, X + 17, 189, Seals.INK, false);
				int from = X + 22 + font.width(skill);
				Art.bar(g, from, 189, right - from - 5, 7, level / (float) level(), Seals.GREEN);
				g.text(font, of, right, 189, Seals.INK, false);
				Seals.centered(g, font, Component.translatable("livingseasons.book.map.locked"), MIDDLE, 178, Seals.FADED);
			} else if (cost() == Runestones.OTHER_WORLD) {
				writeCentered(g, Component.translatable("livingseasons.runes.other_world"), 178, W - 16, Seals.FADED);
			}
		}

		/** Stones or marked places. */
		private final class Kind extends WordSpot {
			private final boolean mine;

			Kind(int x, boolean mine) {
				super(x, 33, 63, 12, Component.translatable(mine ? "livingseasons.waypoint.mine" : "livingseasons.waypoint.stones"), mine ? Art.BLUE : Seals.GOLD_INK);
				this.mine = mine;
			}

			@Override
			boolean isOn() {
				return marks == mine;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				if (marks != mine) {
					unpick();
					marks = mine;
					page = 0;
					book.rebuild();
				}
			}
		}

		private abstract class AnyRow extends Spot {
			private final UUID id;
			private final String name;

			AnyRow(UUID id, String name, int y) {
				super(X, y, W, ROW_H, Component.literal(name));
				this.id = id;
				this.name = name;
			}

			abstract void icon(GuiGraphicsExtractor g, boolean chosen);

			abstract Component end();

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				boolean chosen = id.equals(picked);
				if (chosen || lit()) {
					g.fill(x, y, x + w, y + h, chosen ? 0x60CE982C : 0x24785020);
				}
				icon(g, chosen);
				Component end = end();
				int right = x + w - 4 - font.width(end);
				g.text(font, end, right, y + 4, Seals.FADED, false);
				g.text(font, Seals.cut(font, name, right - x - 26), x + 20, y + 4, Seals.INK, false);
				if (Waypoints.of(player()).follows(id)) {
					// A gold line under the one that the ring leads to.
					g.fill(x + 20, y + h - 3, x + 20 + Math.min(font.width(name), right - x - 26), y + h - 2, Art.GOLD);
				}
			}
		}

		private final class Row extends AnyRow {
			private final Entry stone;

			Row(Entry stone, int y) {
				super(stone.id(), stone.name(), y);
				this.stone = stone;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				pick(stone);
			}

			@Override
			void icon(GuiGraphicsExtractor g, boolean chosen) {
				// A little smaller than on the map, or the stones of all rows would stand on each other.
				g.pose().pushMatrix();
				g.pose().translate(x + 3, y + 1.5f);
				g.pose().scale(0.8f, 0.8f);
				part(g, 0, 0, chosen ? 418 : 402, stone.kind().ordinal() * 18, 14, 16);
				g.pose().popMatrix();
			}

			@Override
			Component end() {
				return isUnlocked() && stone.cost() >= 0 ? Component.literal(String.valueOf(stone.cost())).withColor((canPay(stone.cost()) ? Seals.GREEN : Seals.RED) & 0xFFFFFF) : Component.empty();
			}
		}

		private final class PointRow extends AnyRow {
			private final Waypoint point;

			PointRow(Waypoint point, int y) {
				super(point.id(), point.name(), y);
				this.point = point;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				pick(point);
			}

			@Override
			void icon(GuiGraphicsExtractor g, boolean chosen) {
				Pin.pin(g, x + 9, y + 14, point.color(), chosen);
			}

			@Override
			Component end() {
				double distance = distance(point.dimension(), point.pos());
				return distance < 0 ? Component.empty() : Component.literal(String.format(Locale.ROOT, "%,d", Math.round(distance)));
			}
		}

		private final class Arrow extends Spot {
			private final boolean back;

			Arrow(int x, boolean back) {
				super(x, 34, 14, 11, Component.translatable(back ? "livingseasons.runes.back" : "livingseasons.runes.next"));
				this.back = back;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				page = Math.floorMod(page + (back ? -1 : 1), pages());
				book.rebuild();
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				Seals.part(g, x, y, back ? 84 : 100, lit() ? 123 : 110, 14, 11);
			}
		}

		/** Writes another name. */
		private final class Quill extends Spot {
			Quill() {
				super(X + W - 14, 127, 13, 13, Component.translatable("livingseasons.waypoint.rename"));
			}

			@Override
			public void onPress(InputWithModifiers input) {
				Waypoint point = point();
				if (naming != null) {
					finishName();
				} else if (point != null) {
					naming = point.name();
				}
			}

			@Override
			List<Component> lines() {
				return List.of(Art.gold(getMessage()));
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				part(g, x, y, lit() || naming != null ? 417 : 402, 86, 13, 13);
			}
		}

		private final class Color extends Spot {
			private final int color;

			Color(int color) {
				super(X + 6 + color * 19, 151, 17, 8, Component.translatable("livingseasons.waypoint.color"));
				this.color = color;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				finishName();
				Waypoint point = point();
				if (point != null) {
					change(point.colored(color));
				}
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				Waypoint point = point();
				boolean on = point != null && point.color() == color;
				g.fill(x, y, x + w, y + h, on ? Seals.INK : lit() ? Art.GOLD_LIGHT : Art.TROUGH_EDGE);
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, on ? Art.GOLD_LIGHT : Pin.color(color));
				g.fill(x + 2, y + 2, x + w - 2, y + h - 2, Pin.color(color));
			}
		}

		/** What to do with the picked place. */
		private final class Choice extends WordSpot {
			private final String what;

			Choice(int x, int w, String what, int color) {
				super(x, 162, w, 12, Component.translatable("livingseasons.waypoint." + what), color);
				this.what = what;
			}

			@Override
			boolean isOn() {
				Waypoint point = point();
				return what.equals("follow") ? Waypoints.of(player()).follows(picked) : what.equals("on_ring") && point != null && point.onRing();
			}

			@Override
			public void onPress(InputWithModifiers input) {
				finishName();
				Waypoint point = point();
				Entry stone = picked();
				if (stone != null) {
					follow(new Waypoint(stone.id(), stone.name(), 4, stone.dimension(), stone.pos(), true));
				} else if (point == null) {
					return;
				} else if (what.equals("follow")) {
					follow(point);
				} else if (what.equals("on_ring")) {
					change(point.onRing(!point.onRing()));
				} else {
					ClientPlayNetworking.send(new Waypoints.Remove(point.id()));
					fresh = null;
					picked = null;
				}
			}
		}

		private final class Here extends WordSpot {
			Here() {
				super(MIDDLE - 62, 146, 124, 14, Component.translatable("livingseasons.waypoint.here"), Art.BLUE);
			}

			@Override
			public void onPress(InputWithModifiers input) {
				markHere();
			}
		}

		private final class Go extends Spot {
			Go() {
				super(MIDDLE - 52, 178, 104, 18, Component.translatable("livingseasons.runes.travel"));
			}

			@Override
			public void onPress(InputWithModifiers input) {
				travel();
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				int cost = cost();
				boolean ready = canTravel();
				part(g, x, y, 402, 104 + (ready ? lit() ? 20 : 0 : 40), 104, 18);
				Component text = isResting() ? Component.translatable("livingseasons.book.map.resting") : cost < 0 ? Component.translatable("livingseasons.runes.pick")
					: cost > 0 ? Component.translatable(cost == 1 ? "livingseasons.runes.travel_level" : "livingseasons.runes.travel_levels", cost) : getMessage();
				Seals.centered(g, font, text, x + 52, y + 5, ready ? 0xFFFFF0C8 : 0xFF6A5434);
			}
		}
	}
}
