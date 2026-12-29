package net.livingseasons.client.runes;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.client.compat.PaintedTexture;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.hud.Pin;
import net.livingseasons.runes.LandSketch;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.runes.Runestones;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The travel map: on the left the land you know with your runestones on it, on the right their names and prices. One
 * click picks a stone, a second one or the red button travels there. Drag the map to move it, scroll to zoom.
 */
public class TravelMapScreen extends DrawnScreen {
	private static final Identifier SHEET = LivingSeasons.id("textures/gui/runes/map.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	private static final int SHEET_W = 400;
	private static final int SHEET_H = 228;
	/** The map itself. A cell of land is one pixel wide. */
	private static final int MAP_X = 22;
	private static final int MAP_Y = 30;
	private static final int MAP_W = 244;
	private static final int MAP_H = 168;
	private static final int LIST_X = 276;
	private static final int LIST_W = 104;
	private static final int LIST_Y = 30;
	private static final int ROW_H = 17;
	private static final int ROWS = 7;

	/** Kept for the next time the map opens. */
	private static int zoom = 2;

	private RunePayloads.OpenMap map;
	private ResourceKey<Level> shown;
	private List<RunePayloads.Entry> list = List.of();
	private int page;
	private @Nullable UUID picked;
	private double centerX;
	private double centerZ;
	private boolean dragging;
	private boolean naming;

	private RunePayloads.@Nullable Land land;
	private @Nullable PaintedTexture texture;

	private float scale = 1f;
	private int originX;
	private int originY;

	public TravelMapScreen(RunePayloads.OpenMap map) {
		super(Component.translatable("livingseasons.runes.map"));
		this.map = map;
		this.shown = Level.OVERWORLD;
	}

	/** The same map with new names or prices. */
	void refresh(RunePayloads.OpenMap newer) {
		map = newer;
		naming = false;
		rebuildWidgets();
	}

	void land(RunePayloads.Land newer) {
		if (texture == null) {
			texture = new PaintedTexture(LivingSeasons.id("travel_map"), LandSketch.WIDTH, LandSketch.HEIGHT);
		}
		texture.paint(LandPainter.paint(newer, false));
		land = newer;
	}

	private void askLand() {
		if (minecraft.level != null) {
			ClientPlayNetworking.send(RunePayloads.AskLand.around(shown, centerX, centerZ, blocksPerCell()));
		}
	}

	private static int blocksPerCell() {
		return LandSketch.ZOOMS[zoom];
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		super.removed();
		if (texture != null) {
			texture.close();
			texture = null;
			land = null;
		}
	}

	// --- What is on it ---

	private RunePayloads.@Nullable Entry entry(@Nullable UUID id) {
		for (RunePayloads.Entry stone : map.stones()) {
			if (stone.id().equals(id)) {
				return stone;
			}
		}
		return null;
	}

	private boolean isHere(RunePayloads.Entry stone) {
		return stone.id().equals(map.from());
	}

	private boolean canTravel(RunePayloads.@Nullable Entry stone) {
		return stone != null && !isHere(stone) && stone.cost() >= 0 && minecraft.player != null
			&& (stone.cost() == 0 || minecraft.player.experienceLevel >= stone.cost());
	}

	private double distance(RunePayloads.Entry stone) {
		return minecraft.player == null || minecraft.player.level().dimension() != stone.dimension() ? -1
			: Math.hypot(stone.pos().getX() + 0.5 - minecraft.player.getX(), stone.pos().getZ() + 0.5 - minecraft.player.getZ());
	}

	private List<ResourceKey<Level>> dimensions() {
		List<ResourceKey<Level>> out = new ArrayList<>();
		for (RunePayloads.Entry stone : map.stones()) {
			if (!out.contains(stone.dimension())) {
				out.add(stone.dimension());
			}
		}
		out.sort(Comparator.comparingInt(d -> d == Level.OVERWORLD ? 0 : d == Level.NETHER ? 1 : d == Level.END ? 2 : 3));
		return out;
	}

	private static Component dimensionName(ResourceKey<Level> dimension) {
		String path = dimension.identifier().getPath();
		return path.equals("overworld") || path.equals("the_nether") || path.equals("the_end") ? Component.translatable("livingseasons.runes." + path)
			: Component.literal(Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' '));
	}

	private boolean first = true;

	@Override
	protected void init() {
		if (first && minecraft.player != null) {
			first = false;
			shown = minecraft.player.level().dimension();
			RunePayloads.Entry here = entry(map.from());
			centerX = here != null ? here.pos().getX() : minecraft.player.getX();
			centerZ = here != null ? here.pos().getZ() : minecraft.player.getZ();
			if (!dimensions().contains(shown) && !map.stones().isEmpty()) {
				show(dimensions().getFirst());
			}
			askLand();
		}
		list = map.stones().stream().filter(s -> s.dimension() == shown)
			.sorted(Comparator.comparing((RunePayloads.Entry s) -> !isHere(s)).thenComparingDouble(this::distance).thenComparing(RunePayloads.Entry::name)).toList();
		scale = Math.min(1f, Math.min((width - 4) / (float) SHEET_W, (height - 4) / (float) SHEET_H));
		originX = Math.round((width - SHEET_W * scale) / 2f);
		originY = Math.round((height - SHEET_H * scale) / 2f);

		int pages = Math.max(1, (list.size() + ROWS - 1) / ROWS);
		page = Math.clamp(page, 0, pages - 1);
		for (int i = 0; i < ROWS && page * ROWS + i < list.size(); i++) {
			addRenderableWidget(new Row(list.get(page * ROWS + i), LIST_Y + i * ROW_H));
		}
		if (pages > 1) {
			addRenderableWidget(new Arrow(LIST_X + 22, true, () -> page = (page + pages - 1) % pages));
			addRenderableWidget(new Arrow(LIST_X + LIST_W - 36, false, () -> page = (page + 1) % pages));
		}
		addRenderableWidget(new TravelButton());
		addRenderableWidget(new Round(MAP_X + MAP_W - 17, MAP_Y + MAP_H - 32, 0, "livingseasons.runes.closer", () -> zoom(-1)));
		addRenderableWidget(new Round(MAP_X + MAP_W - 17, MAP_Y + MAP_H - 17, 1, "livingseasons.runes.further", () -> zoom(1)));
		List<ResourceKey<Level>> dimensions = dimensions();
		if (dimensions.size() > 1) {
			int x = MAP_X + 2;
			for (ResourceKey<Level> dimension : dimensions) {
				int w = font.width(dimensionName(dimension)) + 10;
				addRenderableWidget(new Tab(dimension, x, w));
				x += w + 2;
			}
		}
		RunePayloads.Entry here = entry(map.from());
		if (here != null && here.mine()) {
			if (naming) {
				EditBox box = new EditBox(font, originX + Math.round((MAP_X + 40) * scale), originY + Math.round(12 * scale), Math.round((MAP_W - 80) * scale), 14, Component.translatable("livingseasons.runes.name"));
				box.setMaxLength(Runestones.NAME_LENGTH);
				box.setValue(here.name());
				addRenderableWidget(box);
				setInitialFocus(box);
			} else {
				int half = font.width(title(here)) / 2;
				addRenderableWidget(new Round(MAP_X + MAP_W / 2 + half + 5, 11, 2, "livingseasons.runes.name", () -> naming = true));
			}
		}
	}

	private Component title(RunePayloads.@Nullable Entry here) {
		return Seals.heading(font, here == null ? Component.translatable("item.livingseasons.rune_tablet") : Component.literal(here.name()), MAP_W - 40);
	}

	private void show(ResourceKey<Level> dimension) {
		shown = dimension;
		page = 0;
		picked = null;
		land = null;
		if (minecraft.player != null && minecraft.player.level().dimension() == dimension) {
			centerX = minecraft.player.getX();
			centerZ = minecraft.player.getZ();
			askLand();
			return;
		}
		for (RunePayloads.Entry stone : map.stones()) {
			if (stone.dimension() == dimension) {
				centerX = stone.pos().getX();
				centerZ = stone.pos().getZ();
			}
		}
		askLand();
	}

	private void zoom(int by) {
		int next = Math.clamp(zoom + by, 0, LandSketch.ZOOMS.length - 1);
		if (next != zoom) {
			zoom = next;
			askLand();
		}
	}

	private void pick(RunePayloads.Entry stone) {
		if (stone.id().equals(picked) && canTravel(stone)) {
			travel();
			return;
		}
		picked = stone.id();
		// A stone that is off the map moves into its middle.
		double x = pinX(stone), y = pinY(stone);
		if (x < MAP_X + 8 || y < MAP_Y + 12 || x > MAP_X + MAP_W - 8 || y > MAP_Y + MAP_H - 6) {
			centerX = stone.pos().getX();
			centerZ = stone.pos().getZ();
			askLand();
		}
	}

	private void travel() {
		RunePayloads.Entry stone = entry(picked);
		if (canTravel(stone)) {
			ClientPlayNetworking.send(new RunePayloads.Travel(map.from(), stone.id()));
			onClose();
		}
	}

	// --- Places on the map ---

	private double pinX(RunePayloads.Entry stone) {
		return MAP_X + MAP_W / 2.0 + (stone.pos().getX() + 0.5 - centerX) / blocksPerCell();
	}

	private double pinY(RunePayloads.Entry stone) {
		return MAP_Y + MAP_H / 2.0 + (stone.pos().getZ() + 0.5 - centerZ) / blocksPerCell();
	}

	private double sheetX(double mouseX) {
		return (mouseX - originX) / scale;
	}

	private double sheetY(double mouseY) {
		return (mouseY - originY) / scale;
	}

	private static boolean onMap(double x, double y) {
		return x >= MAP_X && y >= MAP_Y && x < MAP_X + MAP_W && y < MAP_Y + MAP_H;
	}

	/** The pin under a place on the sheet. Its foot stands on the spot. */
	private RunePayloads.@Nullable Entry pinAt(double x, double y) {
		if (!onMap(x, y)) {
			return null;
		}
		RunePayloads.Entry best = null;
		double closest = 100;
		for (RunePayloads.Entry stone : list) {
			double dx = Math.abs(pinX(stone) - x), dy = Math.abs(pinY(stone) - 7 - y);
			if (dx < 9 && dy < 10 && dx + dy < closest) {
				closest = dx + dy;
				best = stone;
			}
		}
		return best;
	}

	// --- Input ---

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (super.mouseClicked(event, twice)) {
			return true;
		}
		double x = sheetX(event.x()), y = sheetY(event.y());
		if (!event.isLeftMouse() || !onMap(x, y)) {
			return false;
		}
		RunePayloads.Entry stone = pinAt(x, y);
		if (stone != null) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
			pick(stone);
		} else {
			dragging = true;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!dragging) {
			return super.mouseDragged(event, dx, dy);
		}
		centerX -= dx / scale * blocksPerCell();
		centerZ -= dy / scale * blocksPerCell();
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;
			askLand();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double sideways, double up) {
		if (onMap(sheetX(mouseX), sheetY(mouseY)) && up != 0) {
			zoom(up > 0 ? -1 : 1);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, sideways, up);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (naming && getFocused() instanceof EditBox box) {
			if (event.isConfirmation()) {
				ClientPlayNetworking.send(new RunePayloads.Rename(map.from(), box.getValue()));
				naming = false;
				rebuildWidgets();
				return true;
			}
			if (event.isEscape()) {
				naming = false;
				rebuildWidgets();
				return true;
			}
			return super.keyPressed(event);
		}
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	// --- Drawing ---

	private void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, SHEET, x, y, u, v, w, h, 512, 256);
	}

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		push(g);
		part(g, 0, 0, 0, 0, SHEET_W, SHEET_H);
		if (!naming) {
			Seals.centered(g, font, title(entry(map.from())), MAP_X + MAP_W / 2, 13, Seals.RED);
		}
		// The scissor follows the pose.
		g.enableScissor(MAP_X, MAP_Y, MAP_X + MAP_W, MAP_Y + MAP_H);
		drawLand(g);
		drawPins(g);
		part(g, MAP_X + 4, MAP_Y + 4, 448, 0, 22, 22);
		g.disableScissor();
		drawPicked(g);
		g.pose().popMatrix();
	}

	private void drawLand(GuiGraphicsExtractor g) {
		RunePayloads.Land drawn = land;
		if (drawn == null || texture == null || shown != drawn.dimension()) {
			return;
		}
		// Until the new land arrives, the old one moves and grows with the map.
		float grow = (float) drawn.blocksPerCell() / blocksPerCell();
		g.pose().pushMatrix();
		g.pose().translate((float) (MAP_X + MAP_W / 2.0 + (drawn.centerX() - centerX) / blocksPerCell()), (float) (MAP_Y + MAP_H / 2.0 + (drawn.centerZ() - centerZ) / blocksPerCell()));
		g.pose().scale(grow, grow);
		ClientCompat.blit(g, texture.id, -LandSketch.WIDTH / 2, -LandSketch.HEIGHT / 2, 0, 0, LandSketch.WIDTH, LandSketch.HEIGHT, LandSketch.WIDTH, LandSketch.HEIGHT);
		g.pose().popMatrix();
	}

	private void drawPins(GuiGraphicsExtractor g) {
		if (land != null && land.dimension() == shown) {
			for (RunePayloads.Village v : land.villages()) {
				Pin.on(g, MAP_X + MAP_W / 2.0 + (v.x() + 0.5 - centerX) / blocksPerCell(), MAP_Y + MAP_H / 2.0 + (v.z() + 0.5 - centerZ) / blocksPerCell(), () -> Pin.village(g));
			}
		}
		RunePayloads.Entry chosen = entry(picked);
		RunePayloads.Entry here = entry(map.from());
		if (chosen != null && chosen.dimension() == shown && minecraft.player != null && minecraft.player.level().dimension() == shown) {
			// A dotted line from here to there.
			double fromX = here != null ? pinX(here) : MAP_X + MAP_W / 2.0 + (minecraft.player.getX() - centerX) / blocksPerCell();
			double fromY = here != null ? pinY(here) : MAP_Y + MAP_H / 2.0 + (minecraft.player.getZ() - centerZ) / blocksPerCell();
			double toX = pinX(chosen), toY = pinY(chosen);
			int dots = (int) Math.min(200, Math.hypot(toX - fromX, toY - fromY) / 6);
			for (int i = 1; i < dots; i++) {
				Pin.on(g, fromX + (toX - fromX) * i / dots, fromY + (toY - fromY) * i / dots, () -> g.fill(-1, -1, 1, 1, Seals.RED));
			}
		}
		for (RunePayloads.Entry stone : list.reversed()) {
			boolean lit = stone.id().equals(picked) || isHere(stone);
			Pin.on(g, pinX(stone), pinY(stone), () -> part(g, -7, -14, lit ? 418 : 402, stone.kind().ordinal() * 18, 14, 16));
		}
		if (minecraft.player != null && minecraft.player.level().dimension() == shown && here == null) {
			Pin.on(g, MAP_X + MAP_W / 2.0 + (minecraft.player.getX() - centerX) / blocksPerCell(), MAP_Y + MAP_H / 2.0 + (minecraft.player.getZ() - centerZ) / blocksPerCell(), () -> Pin.head(g, minecraft.player, true));
		}
	}

	/** The stone you picked, above the travel button. */
	private void drawPicked(GuiGraphicsExtractor g) {
		int middle = LIST_X + LIST_W / 2;
		Seals.centered(g, font, Seals.heading(font, getTitle(), LIST_W), middle, 13, Seals.RED);
		RunePayloads.Entry stone = entry(picked);
		if (stone == null) {
			Seals.centered(g, font, Component.translatable(map.stones().size() < 2 ? "livingseasons.runes.only" : "livingseasons.runes.pick"), middle, 170, Seals.FADED);
			return;
		}
		Seals.centered(g, font, Seals.heading(font, Component.literal(stone.name()), LIST_W), middle, 163, Seals.INK);
		double distance = distance(stone);
		Component where = isHere(stone) ? Component.translatable("livingseasons.runes.here") : stone.cost() == Runestones.OTHER_WORLD ? Component.translatable("livingseasons.runes.great_only")
			: stone.cost() < 0 ? Component.translatable("livingseasons.runes.far")
			: distance < 0 ? dimensionName(stone.dimension()) : Component.translatable("livingseasons.runes.blocks", String.format(Locale.ROOT, "%,d", Math.round(distance)));
		Seals.centered(g, font, where, middle, 176, Seals.FADED);
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		RunePayloads.Entry stone = dragging ? null : pinAt(sheetX(mouseX), sheetY(mouseY));
		if (stone == null) {
			return;
		}
		List<FormattedCharSequence> lines = new ArrayList<>();
		lines.add(Component.literal(stone.name()).withStyle(ChatFormatting.GOLD).getVisualOrderText());
		lines.add(Runestones.BLOCKS.get(stone.kind()).get(stone.rock()).getName().withStyle(ChatFormatting.GRAY).getVisualOrderText());
		if (!isHere(stone)) {
			lines.add(price(stone).getVisualOrderText());
		}
		g.setTooltipForNextFrame(font, lines, mouseX, mouseY, TOOLTIP);
	}

	private Component price(RunePayloads.Entry stone) {
		return stone.cost() == Runestones.OTHER_WORLD ? Component.translatable("livingseasons.runes.other_world").withStyle(ChatFormatting.RED)
			: stone.cost() < 0 ? Component.translatable("livingseasons.runes.far").withStyle(ChatFormatting.RED)
			: stone.cost() == 0 ? Component.translatable("livingseasons.runes.free").withStyle(ChatFormatting.GREEN)
			: Component.translatable(stone.cost() == 1 ? "livingseasons.runes.level" : "livingseasons.runes.levels", stone.cost()).withStyle(canTravel(stone) ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	// --- Buttons ---

	/** A button placed in the coordinates of the sheet, which draws itself in them too. */
	private abstract class SheetButton extends DrawnButton {
		final int sheetX;
		final int sheetY;
		final int w;
		final int h;

		SheetButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			this.sheetX = x;
			this.sheetY = y;
			this.w = w;
			this.h = h;
		}

		abstract void drawOnSheet(GuiGraphicsExtractor g);

		boolean lit() {
			return isHovered() || isFocused();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			push(g);
			drawOnSheet(g);
			g.pose().popMatrix();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	private final class Row extends SheetButton {
		private final RunePayloads.Entry stone;

		Row(RunePayloads.Entry stone, int y) {
			super(LIST_X, y, LIST_W, ROW_H, Component.literal(stone.name()));
			this.stone = stone;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			pick(stone);
		}

		@Override
		void drawOnSheet(GuiGraphicsExtractor g) {
			boolean chosen = stone.id().equals(picked);
			if (chosen || lit()) {
				g.fill(sheetX, sheetY, sheetX + w, sheetY + h, chosen ? 0x60CE982C : 0x24785020);
			}
			part(g, sheetX + 1, sheetY + 1, isHere(stone) || chosen ? 418 : 402, stone.kind().ordinal() * 18, 14, 16);
			String cost = isHere(stone) || stone.cost() < 0 ? "" : String.valueOf(stone.cost());
			int right = sheetX + w - 3 - font.width(cost);
			g.text(font, cost, right, sheetY + 5, canTravel(stone) ? Seals.GREEN : Seals.RED, false);
			g.text(font, Seals.cut(font, stone.name(), right - sheetX - 21), sheetX + 18, sheetY + 5, isHere(stone) ? Seals.RED : stone.cost() < 0 ? 0xFFA08A64 : Seals.INK, false);
		}
	}

	private final class TravelButton extends SheetButton {
		TravelButton() {
			super(LIST_X, 190, 104, 18, Component.translatable("livingseasons.runes.travel"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			travel();
		}

		@Override
		void drawOnSheet(GuiGraphicsExtractor g) {
			RunePayloads.Entry stone = entry(picked);
			boolean ready = canTravel(stone);
			part(g, sheetX, sheetY, 402, 104 + (ready ? lit() ? 20 : 0 : 40), 104, 18);
			Component text = getMessage();
			if (stone != null && !isHere(stone) && stone.cost() > 0) {
				text = Component.translatable(stone.cost() == 1 ? "livingseasons.runes.travel_level" : "livingseasons.runes.travel_levels", stone.cost());
			}
			Seals.centered(g, font, text, sheetX + 52, sheetY + 5, ready ? 0xFFFFF0C8 : 0xFF6A5434);
		}
	}

	private final class Arrow extends SheetButton {
		private final boolean back;
		private final Runnable turn;

		Arrow(int x, boolean back, Runnable turn) {
			super(x, 149, 14, 11, Component.translatable(back ? "livingseasons.runes.back" : "livingseasons.runes.next"));
			this.back = back;
			this.turn = turn;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			turn.run();
			rebuildWidgets();
		}

		@Override
		void drawOnSheet(GuiGraphicsExtractor g) {
			Seals.part(g, sheetX, sheetY, back ? 84 : 100, lit() ? 123 : 110, 14, 11);
		}
	}

	private final class Round extends SheetButton {
		private final int sign;
		private final Runnable action;

		Round(int x, int y, int sign, String name, Runnable action) {
			super(x, y, 13, 13, Component.translatable(name));
			this.sign = sign;
			this.action = action;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			action.run();
			if (sign == 2) {
				rebuildWidgets();
			}
		}

		@Override
		void drawOnSheet(GuiGraphicsExtractor g) {
			part(g, sheetX, sheetY, lit() ? 417 : 402, 56 + sign * 15, 13, 13);
		}
	}

	private final class Tab extends SheetButton {
		private final ResourceKey<Level> dimension;

		Tab(ResourceKey<Level> dimension, int x, int w) {
			super(x, 202, w, 12, dimensionName(dimension));
			this.dimension = dimension;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			show(dimension);
			rebuildWidgets();
		}

		@Override
		void drawOnSheet(GuiGraphicsExtractor g) {
			boolean open = dimension == shown;
			if (open || lit()) {
				g.fill(sheetX, sheetY, sheetX + w, sheetY + h, open ? 0x60CE982C : 0x24785020);
			}
			Seals.centered(g, font, getMessage(), sheetX + w / 2, sheetY + 2, open ? Seals.RED : Seals.GOLD_INK);
		}
	}
}
