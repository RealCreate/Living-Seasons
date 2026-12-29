package net.livingseasons.client.book;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.book.OpenBooks;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.runes.RuneKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The book behind the B key. It is held open in front of you, half open like a real one, and its pages turn. Every page is drawn
 * flat and then bent, see {@link Bent}. Bookmarks at its sides lead to the parts, a click on the lower corners, the arrow keys
 * and the mouse wheel turn a page.
 */
public final class OpenBook extends DrawnScreen {
	public static final int PAGE_W = 182, PAGE_H = 214;
	/** Each half lies this much above flat, so that the book is open by 157 degrees. */
	private static final float REST = (float) Math.toRadians((180 - 157) / 2.0);
	private static final float ALMOST_SHUT = (float) Math.toRadians(74);
	private static final int OPEN_MS = 420, TURN_MS = 430, NEXT_LEAF_MS = 85;
	private static final int MOST_LEAVES = 4;
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");

	/** The parts of the book, in the order of their bookmarks. */
	public enum Part {
		JOURNEY, STORY, GUIDE, BAND, MAP, RECIPES;

		Component title() {
			return Component.translatable("livingseasons.book." + name().toLowerCase(java.util.Locale.ROOT));
		}
	}

	record Spread(Part part, Page left, Page right) {
	}

	/** What the server told about it the last time, and how often. */
	private static OpenBooks.@Nullable Contents contents;
	private static int age;
	private boolean asked;
	private int found;

	/** Where it was open the last time. */
	private static Part lastPart = Part.JOURNEY;
	private static int lastPage;

	private final List<Spread> spreads = new ArrayList<>();
	private int at;
	private int seen;
	private final long opened = Util.getMillis();

	/** While pages turn: from which spread, since when, and how many leaves. */
	private int from;
	private long turning;
	private int leaves;

	private Leaf.Eye eye = new Leaf.Eye(0, 0, 1);
	private Leaf restingLeft = Leaf.page(eye, REST, 6, 6, 1);
	private Leaf restingRight = Leaf.page(eye, REST, 6, 6, 0);
	private @Nullable Page held;
	private float heldX;
	private float heldY;

	public OpenBook() {
		this(null);
	}

	/** @param part where to open it, or null for where it was open the last time */
	public OpenBook(@Nullable Part part) {
		super(Component.translatable("livingseasons.book"));
		if (part != null && part != lastPart) {
			lastPart = part;
			lastPage = 0;
		}
	}

	static void contents(OpenBooks.@Nullable Contents newer) {
		contents = newer;
		age++;
	}

	/** Asks the server for the recipes and the runestones. They arrive a moment later. */
	void ask() {
		if (ClientPlayNetworking.canSend(OpenBooks.Ask.TYPE)) {
			ClientPlayNetworking.send(new OpenBooks.Ask());
		}
	}

	List<OpenBooks.Entry> recipes() {
		return contents == null ? List.of() : contents.recipes();
	}

	/** The level of the skill that lets the book travel. */
	int travelLevel() {
		return contents == null ? SeasonsConfig.INSTANCE.bookTravelLevel : contents.travelLevel();
	}

	/** The level from which it also travels to places without a stone. */
	int waypointLevel() {
		return contents == null ? SeasonsConfig.INSTANCE.waypointTravelLevel : contents.waypointLevel();
	}

	float waypointPrice() {
		return contents == null ? SeasonsConfig.INSTANCE.runestoneCost * RuneKind.WAYPOINT_PRICE : contents.waypointPrice();
	}

	/** Where the player was last in every dimension they know. */
	List<GlobalPos> places() {
		return contents == null ? List.of() : contents.places();
	}

	int contentsAge() {
		return age;
	}

	Font font() {
		return Minecraft.getInstance().font;
	}

	Player player() {
		return java.util.Objects.requireNonNull(Minecraft.getInstance().player);
	}

	// --- Its pages ---

	private void bind() {
		spreads.clear();
		List<Page> pages = new ArrayList<>();
		for (Part part : Part.values()) {
			pages.clear();
			switch (part) {
				case JOURNEY -> {
					JourneyPages.add(this, pages);
					ChallengePages.add(this, pages);
				}
				case STORY -> StoryPages.add(this, pages);
				case GUIDE -> GuidePages.add(this, pages);
				case BAND -> BandPages.add(this, pages);
				case MAP -> MapPages.add(this, pages);
				case RECIPES -> RecipePages.add(this, pages);
			}
			for (int i = 0; i < pages.size(); i += 2) {
				Page left = pages.get(i);
				Page right = i + 1 < pages.size() ? pages.get(i + 1) : new BlankPage(this);
				left.left = true;
				spreads.add(new Spread(part, left, right));
			}
		}
		found = StoryPages.found(this);
		at = first(lastPart);
		for (int more = lastPage; more > 0 && at + 1 < spreads.size() && spreads.get(at + 1).part == lastPart; more--) {
			at++;
		}
		lastPage = at - first(lastPart);
	}

	private int first(Part part) {
		for (int i = 0; i < spreads.size(); i++) {
			if (spreads.get(i).part == part) {
				return i;
			}
		}
		return 0;
	}

	public Part part() {
		return spreads.isEmpty() ? lastPart : spreads.get(at).part;
	}

	/** How many times it can be opened at a part, for tests. */
	public int spreadsOf(Part part) {
		return (int) spreads.stream().filter(s -> s.part == part).count();
	}

	private int state() {
		int state = 1;
		for (Spread s : spreads) {
			state = (state * 31 + s.left.state()) * 31 + s.right.state();
		}
		return state;
	}

	@Override
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		if (!asked) {
			asked = true;
			ask();
		}
		if (spreads.isEmpty()) {
			bind();
			spreads.get(at).left.shown();
			spreads.get(at).right.shown();
		}
		seen = state();
		// As large as fits, with room for the bookmarks at the sides.
		float scale = Math.min(1.5f, Math.min((width - 4) / 432f, (height - 4) / 246f));
		eye = new Leaf.Eye(width / 2f, height / 2f + 16 * scale, scale);
		restingLeft = Leaf.page(eye, REST, thick(false), thick(true), 1);
		restingRight = Leaf.page(eye, REST, thick(false), thick(true), 0);
		for (Spread s : spreads) {
			for (Page page : List.of(s.left, s.right)) {
				page.spots.clear();
				page.build();
				if (s == spreads.get(at)) {
					page.spots.forEach(this::addRenderableWidget);
				}
			}
		}
		for (Part part : Part.values()) {
			if (spreads.stream().anyMatch(s -> s.part == part)) {
				addRenderableWidget(new Tab(part));
			}
		}
		if (at > 0) {
			addRenderableWidget(new Corner(true));
		}
		if (at + 1 < spreads.size()) {
			addRenderableWidget(new Corner(false));
		}
	}

	/** Otherwise whoever turns pages with the arrow keys would always see the name of the first bookmark. */
	@Override
	protected void setInitialFocus() {
	}

	void rebuild() {
		rebuildWidgets();
	}

	/** Pages came or went, for example a recipe that you just learned. */
	void bindAgain() {
		spreads.clear();
		rebuildWidgets();
	}

	/** Turns to a part of the book. */
	public void turnTo(Part part) {
		turn(first(part));
	}

	void turn(int to) {
		to = Math.clamp(to, 0, spreads.size() - 1);
		if (to == at) {
			return;
		}
		from = at;
		at = to;
		leaves = Math.min(MOST_LEAVES, Math.abs(at - from));
		turning = Util.getMillis();
		lastPart = spreads.get(at).part;
		lastPage = at - first(lastPart);
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
		spreads.get(at).left.shown();
		spreads.get(at).right.shown();
		rebuildWidgets();
	}

	private boolean isTurning() {
		return turning != 0 && Util.getMillis() - turning < TURN_MS + (leaves - 1L) * NEXT_LEAF_MS;
	}

	/** For pictures and tests: shows the book as if a page had been turning for so long, or for good with a negative time. */
	public void freeze(int ms) {
		frozen = ms;
	}

	private int frozen = -1;

	// --- Places ---

	/** The box on the screen around a place on a resting page. */
	int[] around(boolean left, int x, int y, int w, int h) {
		Surface surface = left ? restingLeft.verso() : restingRight.recto();
		float[] out = new float[3];
		float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
		for (int i = 0; i <= 4; i++) {
			for (int j = 0; j < 2; j++) {
				surface.at(x + w * i / 4f, y + h * j, out);
				x0 = Math.min(x0, out[0]);
				x1 = Math.max(x1, out[0]);
				y0 = Math.min(y0, out[1]);
				y1 = Math.max(y1, out[1]);
			}
		}
		return new int[]{Math.round(x0), Math.round(y0), Math.max(1, Math.round(x1 - x0)), Math.max(1, Math.round(y1 - y0))};
	}

	/** Which place on a page the mouse is over, or null if it is not there. */
	float @Nullable [] onPage(boolean left, double mouseX, double mouseY) {
		if (isTurning()) {
			return null;
		}
		float[] at = Leaf.find(left ? restingLeft.verso() : restingRight.recto(), mouseX, mouseY);
		return at[0] < -900 ? null : at;
	}

	/** The place on the screen of something on a page, for tests. */
	public double[] screenPlace(boolean left, float x, float y) {
		float[] out = new float[3];
		(left ? restingLeft.verso() : restingRight.recto()).at(x, y, out);
		return new double[]{out[0], out[1]};
	}

	private float thick(boolean left) {
		return thick(left, at);
	}

	private float thick(boolean left, float at) {
		float read = spreads.size() < 2 ? 0.5f : at / (spreads.size() - 1);
		return 3 + 9 * (left ? read : 1 - read);
	}

	// --- Drawing ---

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		if (minecraft == null || minecraft.player == null || spreads.isEmpty()) {
			return;
		}
		long now = Util.getMillis();
		float open = Math.clamp((now - opened) / (float) OPEN_MS, 0f, 1f);
		open = 1 - (1 - open) * (1 - open) * (1 - open);
		float rest = ALMOST_SHUT + (REST - ALMOST_SHUT) * open;
		Leaf.Eye eye = open >= 1 ? this.eye : new Leaf.Eye(this.eye.middleX(), this.eye.middleY() + (1 - open) * 60, this.eye.scale() * (0.8f + 0.2f * open));
		long since = frozen >= 0 ? frozen : now - turning;
		boolean moving = turning != 0 && (frozen >= 0 || isTurning());
		float whole = moving ? Math.clamp(since / (float) (TURN_MS + (leaves - 1) * NEXT_LEAF_MS), 0f, 1f) : 1f;
		float place = moving ? from + (at - from) * whole : at;
		float left = thick(true, place), right = thick(false, place);

		Leaf leftBoard = Leaf.board(eye, rest, true), rightBoard = Leaf.board(eye, rest, false);
		on(g, rightBoard.recto(), () -> Art.board(g, false, 0, -7));
		on(g, leftBoard.verso(), () -> Art.board(g, true, PAGE_W - Art.BOARD_W, -7));
		Leaf leftPage = Leaf.page(eye, rest, right, left, 1), rightPage = Leaf.page(eye, rest, right, left, 0);
		edges(g, leftPage, leftBoard, true, left);
		edges(g, rightPage, rightBoard, false, right);

		boolean forward = at > from;
		Spread here = spreads.get(at);
		Spread before = moving ? spreads.get(from) : here;
		tabs(g, leftPage.verso(), true, place);
		tabs(g, rightPage.recto(), false, place);
		page(g, leftPage.verso(), (forward ? before : here).left, moving ? forward ? 0.35f * whole : 0.35f * (1 - whole) : 0);
		page(g, rightPage.recto(), (forward ? here : before).right, moving ? forward ? 0.35f * (1 - whole) : 0.35f * whole : 0);
		if (moving) {
			turnLeaves(g, eye, rest, right, left, forward, since, before, here);
		} else {
			on(g, leftPage.verso(), () -> corner(g, true));
			on(g, rightPage.recto(), () -> corner(g, false));
		}
	}

	private void turnLeaves(GuiGraphicsExtractor g, Leaf.Eye eye, float rest, float right, float left, boolean forward, long since, Spread before, Spread here) {
		float[] turned = new float[leaves];
		for (int i = 0; i < leaves; i++) {
			float t = Math.clamp((since - (long) i * NEXT_LEAF_MS) / (float) TURN_MS, 0f, 1f);
			turned[i] = forward ? t : 1 - t;
		}
		// The first leaf lies on top on the side it leaves, and below the others where it lands.
		for (int pass = 0; pass < 2; pass++) {
			for (int n = 0; n < leaves; n++) {
				int i = pass == 0 ? leaves - 1 - n : n;
				boolean leaving = forward ? turned[i] < 0.5f : turned[i] > 0.5f;
				if (leaving != (pass == 0)) {
					continue;
				}
				Leaf leaf = Leaf.page(eye, rest, right, left, turned[i]);
				Page front = forward ? i == 0 ? before.right : null : i == leaves - 1 ? here.right : null;
				Page back = forward ? i == leaves - 1 ? here.left : null : i == 0 ? before.left : null;
				page(g, leaf.recto(), front, 0);
				if (back == null) {
					on(g, leaf.verso(), () -> Art.page(g, true, false));
				} else {
					page(g, leaf.verso(), back, 0);
				}
			}
		}
	}

	private void on(GuiGraphicsExtractor g, Surface surface, Runnable drawing) {
		g.nextStratum();
		Bent.on(surface, drawing);
	}

	private void page(GuiGraphicsExtractor g, Surface surface, @Nullable Page page, float shadow) {
		on(g, surface, () -> {
			if (page == null) {
				Art.page(g, false, false);
			} else {
				Art.page(g, page.left, page.isTorn());
				page.draw(g);
				page.spots.forEach(spot -> spot.drawOnPage(g));
				number(g, page);
			}
			if (shadow > 0.01f) {
				g.fill(0, 0, PAGE_W, PAGE_H, (int) (shadow * 255) << 24 | 0x2A180C);
			}
		});
	}

	private void number(GuiGraphicsExtractor g, Page page) {
		for (int i = 0; i < spreads.size(); i++) {
			if (spreads.get(i).left == page || spreads.get(i).right == page) {
				Seals.centered(g, font, Component.literal(String.valueOf(i * 2 + (page.left ? 1 : 2))), PAGE_W / 2 + 1, PAGE_H - 11, Seals.FADED);
			}
		}
	}

	/** The edges of all the other pages, below and beside the one on top. */
	private void edges(GuiGraphicsExtractor g, Leaf page, Leaf board, boolean verso, float thick) {
		on(g, Leaf.below(page, board, verso), () -> layers(g, PAGE_W, true, thick));
		on(g, Leaf.beside(page, board, verso), () -> layers(g, PAGE_H, false, thick));
	}

	private static void layers(GuiGraphicsExtractor g, int length, boolean below, float thick) {
		g.pose().pushMatrix();
		int n = Math.max(3, Math.round(thick * 1.2f));
		if (below) {
			g.pose().scale(1f, 1f / n);
		} else {
			g.pose().scale(1f / n, 1f);
		}
		for (int i = 0; i < n; i++) {
			int color = i % 2 == 0 ? 0xFFEBD8B0 : 0xFFB4966A;
			g.fill(below ? 0 : i, below ? i : 0, below ? length : i + 1, below ? i + 1 : length, color);
		}
		g.pose().popMatrix();
	}

	private boolean isBehind(Part part, float place) {
		return first(part) <= place + 0.5f;
	}

	private static int tabY(Part part) {
		return 9 + part.ordinal() * 30;
	}

	private void tabs(GuiGraphicsExtractor g, Surface surface, boolean left, float place) {
		on(g, surface, () -> {
			for (var child : children()) {
				if (!(child instanceof Tab tab) || isBehind(tab.part, place) != left) {
					continue;
				}
				boolean here = spreads.get(at).part == tab.part;
				int out = here ? 28 : tab.lit() ? 26 : 22;
				int x = left ? -out : PAGE_W + out - Art.TAB_W;
				Art.tab(g, x, tabY(tab.part), tab.part.ordinal(), here || tab.lit());
				Art.item(g, tab.icon, left ? x + 5 : x + Art.TAB_W - 21, tabY(tab.part) + 5, 1);
			}
		});
	}

	private void corner(GuiGraphicsExtractor g, boolean left) {
		for (var child : children()) {
			if (child instanceof Corner c && c.left == left) {
				Art.curl(g, left ? 0 : PAGE_W - Art.CURL, PAGE_H - Art.CURL, left, c.isHovered() || c.isFocused());
			}
		}
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (spreads.isEmpty() || isTurning()) {
			return;
		}
		for (var child : children()) {
			List<Component> lines = child instanceof Page.Spot spot && (spot.isHovered() || spot.isFocused()) ? spot.lines()
				: child instanceof BookButton b && (b.isHovered() || b.isFocused()) ? List.of(Art.gold(b.getMessage())) : List.of();
			if (!lines.isEmpty()) {
				DrawnButton button = (DrawnButton) child;
				tooltip(g, lines, button.isHovered() ? mouseX : button.getX(), button.isHovered() ? mouseY : button.getY());
				return;
			}
		}
		for (boolean left : new boolean[]{true, false}) {
			float[] place = onPage(left, mouseX, mouseY);
			if (place != null && place[0] >= 0 && place[0] < PAGE_W && held == null) {
				List<Component> lines = side(left).linesAt(place[0], place[1]);
				if (!lines.isEmpty()) {
					tooltip(g, lines, mouseX, mouseY);
				}
			}
		}
	}

	private void tooltip(GuiGraphicsExtractor g, List<Component> lines, int x, int y) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		lines.forEach(line -> wrapped.addAll(font.split(line, 180)));
		g.setTooltipForNextFrame(font, wrapped, x, y, TOOLTIP);
	}

	private Page side(boolean left) {
		Spread here = spreads.get(at);
		return left ? here.left : here.right;
	}

	// --- Input ---

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (super.mouseClicked(event, twice)) {
			return true;
		}
		if (event.isRightMouse()) {
			for (boolean left : new boolean[]{true, false}) {
				float[] place = onPage(left, event.x(), event.y());
				if (place != null && side(left).marked(place[0], place[1])) {
					return true;
				}
			}
		}
		if (!event.isLeftMouse()) {
			return false;
		}
		for (boolean left : new boolean[]{true, false}) {
			float[] place = onPage(left, event.x(), event.y());
			if (place != null && place[0] >= 0 && place[0] < PAGE_W && side(left).pressed(place[0], place[1])) {
				held = side(left);
				heldX = place[0];
				heldY = place[1];
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (held == null) {
			return super.mouseDragged(event, dx, dy);
		}
		float[] place = onPage(held.left, event.x(), event.y());
		if (place != null) {
			held.dragged(place[0] - heldX, place[1] - heldY);
			heldX = place[0];
			heldY = place[1];
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (held != null) {
			held.released();
			held = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double sideways, double up) {
		for (boolean left : new boolean[]{true, false}) {
			float[] place = onPage(left, mouseX, mouseY);
			if (place != null && side(left).scrolled(place[0], place[1], up)) {
				return true;
			}
		}
		if (up != 0 && !isTurning()) {
			turn(at + (up > 0 ? -1 : 1));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, sideways, up);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!spreads.isEmpty() && (side(true).pressed(event) || side(false).pressed(event))) {
			return true;
		}
		if (minecraft.options.keyInventory.matches(event) || BookKey.matches(event)) {
			onClose();
			return true;
		}
		if (event.isLeft() || event.isRight()) {
			turn(at + (event.isLeft() ? -1 : 1));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		return !spreads.isEmpty() && event.isAllowedChatCharacter() && (side(true).typed(event.codepointAsString()) || side(false).typed(event.codepointAsString())) || super.charTyped(event);
	}

	// --- Buttons of the book itself ---

	private abstract class BookButton extends DrawnButton {
		final boolean left;
		private final int x;
		private final int y;
		private final int w;
		private final int h;

		BookButton(boolean left, int x, int y, int w, int h, Component message) {
			this(around(left, x, y, w, h), left, x, y, w, h, message);
		}

		private BookButton(int[] box, boolean left, int x, int y, int w, int h, Component message) {
			super(box[0], box[1], box[2], box[3], message);
			this.left = left;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
		}

		boolean lit() {
			return isHovered() || isFocused();
		}

		@Override
		protected boolean areCoordinatesInRectangle(double mouseX, double mouseY) {
			float[] at = onPage(left, mouseX, mouseY);
			return at != null && at[0] >= x && at[1] >= y && at[0] < x + w && at[1] < y + h;
		}

		@Override
		protected final void draw(GuiGraphicsExtractor g) {
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	private final class Tab extends BookButton {
		private final Part part;
		private final ItemStack icon;

		Tab(Part part) {
			super(isBehind(part, at), isBehind(part, at) ? -26 : PAGE_W, tabY(part), 26, Art.TAB_H, part.title());
			this.part = part;
			this.icon = new ItemStack(icon(part));
		}

		private static ItemLike icon(Part part) {
			return switch (part) {
				case JOURNEY -> net.minecraft.world.item.Items.COMPASS;
				case STORY -> net.minecraft.world.item.Items.FEATHER;
				case GUIDE -> net.minecraft.world.item.Items.LANTERN;
				case BAND -> net.minecraft.world.item.Items.SHIELD;
				case MAP -> net.minecraft.world.item.Items.FILLED_MAP;
				case RECIPES -> net.minecraft.world.item.Items.CRAFTING_TABLE;
			};
		}

		@Override
		public void onPress(InputWithModifiers input) {
			turnTo(part);
		}
	}

	private final class Corner extends BookButton {
		Corner(boolean left) {
			super(left, left ? 0 : PAGE_W - Art.CURL, PAGE_H - Art.CURL, Art.CURL, Art.CURL, Component.translatable(left ? "livingseasons.runes.back" : "livingseasons.runes.next"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			turn(at + (left ? -1 : 1));
		}
	}

	// --- Screen ---

	@Override
	public void tick() {
		super.tick();
		if (minecraft == null || minecraft.player == null || spreads.isEmpty()) {
			return;
		}
		if (StoryPages.found(this) != found) {
			bindAgain();
		} else if (state() != seen) {
			rebuildWidgets();
		}
	}

	@Override
	public void removed() {
		super.removed();
		spreads.forEach(s -> s.right.closed());
		MapPages.closed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static final class BlankPage extends Page {
		BlankPage(OpenBook book) {
			super(book);
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
		}
	}
}
