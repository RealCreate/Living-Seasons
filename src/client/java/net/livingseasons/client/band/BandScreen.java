package net.livingseasons.client.band;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Band;
import net.livingseasons.band.BandPayloads.Tell;
import net.livingseasons.band.BandPayloads.Tell.Command;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Member;
import net.livingseasons.band.Role;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.story.Stories;
import net.livingseasons.story.Story;
import net.livingseasons.story.StoryBook;
import net.livingseasons.story.StoryBook.Chapter;
import net.livingseasons.story.StoryBook.Step;
import net.livingseasons.wishes.Breed;
import net.livingseasons.wishes.VillageDragons;
import net.livingseasons.wishes.Wish;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The book of the quest line and of everyone who goes with you. Left: the road through the chapters and what to do now. Right:
 * the companions, the soldiers and the orders. Same book and colors as the skills: gold is done, blue is your choice, green is
 * progress, red is harm, faded is still ahead.
 */
public class BandScreen extends DrawnScreen {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/skills/book.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	private static final int BLUE = 0xFF2C4E8E;
	private static final int GOLD = 0xFFCE982C;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_EDGE = 0xFF80643C;
	private static final int VEIL = 0xA8D4BC90;

	private static final int BOOK_W = 400;
	private static final int BOOK_H = 228;
	private static final int LEFT = 20;
	private static final int RIGHT = 217;
	private static final int PAGE_W = 162;
	/** Chapters in the upper row of the road, and the soldiers in a row. */
	private static final int UPPER = 5;
	private static final int ROW = 8;
	private static final int MOST_SHOWN = 16;

	/** The chapter whose steps are shown, or -1 for the one the player is in. */
	private int shown = -1;
	/** The member that orders go to, or 0 for everyone. */
	private int chosen;
	/** The soldier to send away at a second click. */
	private int leaving;
	/** Whether the page is about the dragon that a village wishes for. */
	private boolean wishing;
	/** A second click gives up looking for the dragon. */
	private boolean sure;
	private int seen;
	private float scale = 1f;
	private int originX;
	private int originY;

	public BandScreen() {
		super(Component.translatable("livingseasons.band.title"));
	}

	// --- Building ---

	private Story story() {
		return Stories.of(minecraft.player);
	}

	private Band band() {
		return Bands.of(minecraft.player);
	}

	private @Nullable Wish wish() {
		return VillageDragons.wish(minecraft.player);
	}

	private long now() {
		return minecraft.level.getGameTime();
	}

	private int state() {
		return (story().hashCode() * 31 + band().hashCode()) * 31 + Objects.hashCode(wish());
	}

	private static String key(Chapter chapter) {
		return "livingseasons.story." + chapter.id();
	}

	@Override
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		seen = state();
		scale = Math.min(1f, Math.min((width - 4) / (float) BOOK_W, (height - 4) / (float) BOOK_H));
		originX = Math.round((width - BOOK_W * scale) / 2f);
		originY = Math.round((height - BOOK_H * scale) / 2f);
		for (int i = 0; i < StoryBook.CHAPTERS.size(); i++) {
			addRenderableWidget(new ChapterButton(i));
		}
		wishing &= wish() != null;
		if (wish() != null) {
			addRenderableWidget(new WishTag());
			if (wishing) {
				addRenderableWidget(new GiveUpButton());
			}
		}
		Band band = band();
		if (chosen != 0 && band.get(chosen) == null) {
			chosen = 0;
		}
		int n = 0;
		for (Role role : Role.values()) {
			if (role.companion) {
				addRenderableWidget(new CompanionButton(role, band.companion(role), RIGHT + n % 3 * 55, 38 + n / 3 * 43));
				n++;
			}
		}
		n = 0;
		for (Member m : band.members()) {
			if (!m.role().companion && n < MOST_SHOWN) {
				addRenderableWidget(new SoldierButton(m, RIGHT + 1 + n % ROW * 20, 145 + n / ROW * 20));
				n++;
			}
		}
		if (!band.members().isEmpty()) {
			Member one = band.get(chosen);
			List<Command> commands = one == null ? List.of(Command.FOLLOW, Command.HOLD, Command.CHARGE)
				: one.role().companion ? List.of(Command.FOLLOW, Command.HOLD, Command.REST) : List.of(Command.FOLLOW, Command.HOLD, Command.REST, Command.DISMISS);
			int w = (PAGE_W - 2 - 3 * (commands.size() - 1)) / commands.size();
			for (int i = 0; i < commands.size(); i++) {
				addRenderableWidget(new OrderButton(commands.get(i), RIGHT + 1 + i * (w + 3), 188, w));
			}
		}
		addRenderableWidget(new CloseRibbon());
	}

	// --- Drawing ---

	private void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	private static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float size) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		push(g);
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, BOOK_W, BOOK_H, 512, 256);
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.story"), 116), LEFT + PAGE_W / 2, 20, Seals.RED);
		part(g, LEFT + 1, 31, 0, 160, 160, 7);
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.band"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		drawRoad(g);
		part(g, LEFT + 1, 98, 0, 160, 160, 7);
		if (wishing && wish() != null) {
			drawWish(g, wish());
		} else {
			drawChapter(g);
		}
		drawSoldiers(g);
		g.pose().popMatrix();
	}

	private static int roadX(int chapter) {
		// The lower row goes on where the upper one ends, like a road that turns.
		return chapter < UPPER ? LEFT + 1 + chapter * 34 : LEFT + 1 + 17 + (StoryBook.CHAPTERS.size() - 1 - chapter) * 34;
	}

	private static int roadY(int chapter) {
		return chapter < UPPER ? 39 : 70;
	}

	private void drawRoad(GuiGraphicsExtractor g) {
		int at = story().chapter();
		for (int i = 0; i + 1 < StoryBook.CHAPTERS.size(); i++) {
			int ax = roadX(i) + 13;
			int ay = roadY(i) + 13;
			int bx = roadX(i + 1) + 13;
			int by = roadY(i + 1) + 13;
			int steps = Math.max(Math.abs(bx - ax), Math.abs(by - ay)) / 4;
			for (int s = 0; s <= steps; s++) {
				int x = ax + (bx - ax) * s / steps;
				int y = ay + (by - ay) * s / steps;
				g.fill(x - 1, y - 1, x + 1, y + 1, i < at ? GOLD : TROUGH);
			}
		}
	}

	private void drawChapter(GuiGraphicsExtractor g) {
		Story story = story();
		int n = shown >= 0 && shown <= story.chapter() ? shown : story.chapter();
		Chapter chapter = StoryBook.chapter(n);
		if (chapter == null) {
			int y = 124;
			for (FormattedCharSequence line : font.split(Component.translatable("livingseasons.story.over"), PAGE_W - 24)) {
				g.text(font, line, LEFT + (PAGE_W - font.width(line)) / 2, y, Seals.GOLD_INK, false);
				y += 11;
			}
			return;
		}
		boolean done = n < story.chapter();
		Seals.centered(g, font, Seals.heading(font, Component.translatable(key(chapter)), PAGE_W), LEFT + PAGE_W / 2, 108, done ? Seals.GOLD_INK : Seals.INK);
		int y = 122;
		for (int i = 0; i < chapter.steps().size(); i++) {
			boolean past = done || i < story.step();
			boolean current = !done && i == story.step();
			Step step = chapter.steps().get(i);
			Component text = Component.translatable(key(chapter) + "." + (i + 1));
			if (past) {
				part(g, LEFT + 2, y - 1, 84, 54, 9, 9);
			} else {
				item(g, new ItemStack(step.item()), LEFT + 1, y - 1, 0.65f);
				if (!current) {
					g.fill(LEFT + 1, y - 1, LEFT + 12, y + 10, VEIL);
				}
			}
			if (!current) {
				g.text(font, Seals.cut(font, text.getString(), PAGE_W - 15), LEFT + 15, y, Seals.FADED, false);
				y += 12;
				continue;
			}
			for (FormattedCharSequence line : font.split(text, PAGE_W - 15)) {
				g.text(font, line, LEFT + 15, y, Seals.INK, false);
				y += 9;
			}
			if (step.amount() > 1) {
				String of = story.progress() + "/" + step.amount();
				int right = LEFT + PAGE_W - 5 - font.width(of);
				bar(g, LEFT + 15, y + 1, right - LEFT - 15, 6, story.progress() / (float) step.amount(), Seals.GREEN);
				g.text(font, of, right + 3, y, Seals.INK, false);
				y += 10;
			} else if (story.target().isPresent() && minecraft.level.dimension() == Level.OVERWORLD) {
				way(g, story.target().get().pos(), LEFT + 15, y);
				y += 11;
			}
			y += 3;
		}
		rewards(g, chapter.rewards(), done);
	}

	/** What there is for it. */
	private void rewards(GuiGraphicsExtractor g, List<String> rewards, boolean done) {
		int x = LEFT + 2;
		for (String line : rewards) {
			String[] words = line.split(" x ");
			ItemStack icon = switch (words[0]) {
				case "rune", "greater" -> new ItemStack(BuiltInRegistries.ITEM.getValue(LivingSeasons.id("rune_tablet")));
				default -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(words[0])));
			};
			item(g, icon, x, 196, 0.75f);
			String amount = words.length > 1 ? words[1] : "1";
			g.text(font, amount, x + 14, 199, done ? Seals.FADED : Seals.INK, false);
			x += 14 + font.width(amount) + 8;
		}
	}

	/** The dragon that a village wishes for: find it, win it over, bring it home. */
	private void drawWish(GuiGraphicsExtractor g, Wish wish) {
		Breed breed = VillageDragons.breed(wish.breed());
		if (breed == null) {
			return;
		}
		boolean known = wish.certain() || wish.isFound();
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.wish"), PAGE_W), LEFT + PAGE_W / 2, 108, Seals.INK);
		Component who = known ? breed.title() : Component.translatable("livingseasons.wish.any_kind");
		Seals.centered(g, font, Component.literal(Seals.cut(font, Component.translatable("livingseasons.wish.for", who, wish.townName()).getString(), PAGE_W)), LEFT + PAGE_W / 2, 121, Seals.GOLD_INK);
		int at = wish.isLed() ? 2 : wish.isFound() ? 1 : 0;
		int y = 135;
		for (int i = 0; i < 3; i++) {
			if (i < at) {
				part(g, LEFT + 2, y - 1, 84, 54, 9, 9);
			} else {
				g.fill(LEFT + 4, y + 1, LEFT + 9, y + 6, i == at ? GOLD : TROUGH);
			}
			g.text(font, Seals.cut(font, Component.translatable("livingseasons.wish.step." + (i + 1)).getString(), PAGE_W - 15), LEFT + 15, y, i == at ? Seals.INK : Seals.FADED, false);
			y += 11;
			if (i != at) {
				continue;
			}
			if (i == 1) {
				String of = wish.trust() + "/" + Wish.TRUSTS;
				int right = LEFT + PAGE_W - 5 - font.width(of);
				bar(g, LEFT + 15, y, right - LEFT - 15, 6, wish.trust() / (float) Wish.TRUSTS, Seals.GREEN);
				g.text(font, of, right + 3, y - 1, Seals.INK, false);
				y += 9;
				int x = LEFT + 15;
				for (ItemStack food : breed.foods(minecraft.level).stream().limit(9).toList()) {
					item(g, food, x, y, 0.85f);
					x += 16;
				}
				y += 16;
			} else if (minecraft.level.dimension() == Level.OVERWORLD) {
				// One that was left behind has to be fetched before it can go anywhere.
				boolean behind = i == 2 && minecraft.player.distanceToSqr(wish.where().getX(), minecraft.player.getY(), wish.where().getZ()) > 80 * 80;
				if (behind) {
					g.text(font, Component.translatable("livingseasons.wish.waits"), LEFT + 15, y, Seals.RED, false);
					y += 10;
				}
				way(g, i == 0 || behind ? wish.where() : wish.center(), LEFT + 15, y);
				y += 12;
			}
		}
		rewards(g, VillageDragons.REWARDS, false);
	}

	/** An arrow that points to where someone is, as seen by the player, and how far it is. */
	private void way(GuiGraphicsExtractor g, BlockPos target, int x, int y) {
		double dx = target.getX() + 0.5 - minecraft.player.getX();
		double dz = target.getZ() + 0.5 - minecraft.player.getZ();
		int far = (int) Math.round(Math.hypot(dx, dz) / 10) * 10;
		String[] winds = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};
		double yaw = Math.toDegrees(Math.atan2(-dx, dz));
		String wind = winds[Math.floorMod(Math.round((float) yaw / 45), 8)];
		int turn = Math.floorMod(Math.round((float) (yaw - minecraft.player.getYRot()) / 45), 8);
		g.pose().pushMatrix();
		g.pose().translate(x + 4, y + 4);
		g.pose().rotate((float) (turn * Math.PI / 4));
		g.fill(-1, -2, 1, 5, BLUE);
		for (int i = 0; i < 3; i++) {
			g.fill(-1 - i, -4 + i, 1 + i, -3 + i, BLUE);
		}
		g.pose().popMatrix();
		g.text(font, Component.translatable("livingseasons.story.way", far, Component.translatable("livingseasons.wind." + wind)), x + 12, y, BLUE, false);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float full, int color) {
		g.fill(x, y, x + w, y + h, TROUGH_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, TROUGH);
		g.fill(x + 1, y + 1, x + 1 + Math.round((w - 2) * Math.clamp(full, 0f, 1f)), y + h - 1, color);
	}

	private void drawSoldiers(GuiGraphicsExtractor g) {
		part(g, RIGHT + 1, 125, 0, 160, 160, 7);
		long have = band().soldiers();
		g.text(font, Component.translatable("livingseasons.band.soldiers"), RIGHT + 2, 134, Seals.INK, false);
		String of = have + "/" + Bands.mostSoldiers(minecraft.player);
		g.text(font, of, RIGHT + PAGE_W - 2 - font.width(of), 134, Seals.INK, false);
		if (have == 0) {
			int y = 151;
			for (FormattedCharSequence line : font.split(Component.translatable("livingseasons.band.no_soldiers"), PAGE_W - 16)) {
				g.text(font, line, RIGHT + (PAGE_W - font.width(line)) / 2, y, Seals.FADED, false);
				y += 10;
			}
		}
	}

	/** The face of someone, eight pixels wide, and what they wear around it. */
	private static void face(GuiGraphicsExtractor g, Role role, int look, int x, int y, int size) {
		Identifier texture = FighterRenderer.texture(role, look);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		ClientCompat.blit(g, texture, 0, 0, 8, 8, 8, 8, 128, 64);
		ClientCompat.blit(g, texture, 0, 0, 40, 8, 8, 8, 128, 64);
		g.pose().popMatrix();
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		for (var child : children()) {
			if (child instanceof BookButton b && (b.isHovered() || b.isFocused())) {
				List<FormattedCharSequence> wrapped = new ArrayList<>();
				for (Component line : b.lines()) {
					wrapped.addAll(font.split(line, 180));
				}
				if (!wrapped.isEmpty()) {
					g.setTooltipForNextFrame(font, wrapped, b.isHovered() ? mouseX : b.getX(), b.isHovered() ? mouseY : b.getY(), TOOLTIP);
				}
				return;
			}
		}
	}

	private static MutableComponent gold(Component c) {
		return c.copy().withStyle(ChatFormatting.GOLD);
	}

	private static MutableComponent plain(Component c) {
		return c.copy().withStyle(ChatFormatting.GRAY);
	}

	// --- Buttons ---

	/** A button placed and drawn in book coordinates. */
	private abstract class BookButton extends DrawnButton {
		final int bookX;
		final int bookY;
		final int bookW;
		final int bookH;

		BookButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			bookX = x;
			bookY = y;
			bookW = w;
			bookH = h;
		}

		abstract void drawInBook(GuiGraphicsExtractor g);

		List<Component> lines() {
			return List.of();
		}

		boolean lit() {
			return isHovered() || isFocused();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			push(g);
			drawInBook(g);
			g.pose().popMatrix();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	private final class ChapterButton extends BookButton {
		private final int n;
		private final Chapter chapter;

		ChapterButton(int n) {
			super(roadX(n), roadY(n), 26, 26, Component.translatable(key(StoryBook.CHAPTERS.get(n))));
			this.n = n;
			this.chapter = StoryBook.CHAPTERS.get(n);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (n <= story().chapter()) {
				shown = n == story().chapter() ? -1 : n;
				if (wishing) {
					wishing = false;
					rebuildWidgets();
				}
			}
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(gold(getMessage()));
			if (n > story().chapter()) {
				lines.add(plain(Component.translatable("livingseasons.story.ahead")));
			} else if (chapter.who() != null) {
				lines.add(plain(Component.translatable("livingseasons.story.with", chapter.who().title())));
			}
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int at = story().chapter();
			part(g, bookX, bookY, n < at ? 0 : n == at ? 28 : 56, 26, 26, 26);
			g.item(new ItemStack(chapter.icon()), bookX + 5, bookY + 5);
			if (n > at) {
				g.fill(bookX + 3, bookY + 3, bookX + 23, bookY + 23, VEIL);
				part(g, bookX + 17, bookY + 16, 74, 54, 9, 10);
			} else if (n < at) {
				part(g, bookX + 18, bookY + 18, 84, 54, 9, 9);
			}
			if (n <= at && (lit() || shown == n)) {
				g.outline(bookX - 1, bookY - 1, 28, 28, shown == n ? BLUE : GOLD);
			}
		}
	}

	/** Someone whom orders can go to. */
	private abstract class MemberButton extends BookButton {
		final @Nullable Member member;

		MemberButton(@Nullable Member member, int x, int y, int w, int h, Component name) {
			super(x, y, w, h, name);
			this.member = member;
		}

		boolean isChosen() {
			return member != null && member.id() == chosen;
		}

		int frame() {
			return isChosen() ? BLUE : lit() && member != null ? 0xFFF6D676 : member != null && member.isOut(now()) ? GOLD : TROUGH;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (member != null) {
				chosen = isChosen() ? 0 : member.id();
				leaving = 0;
				rebuildWidgets();
			}
		}

		List<Component> about(Member m) {
			List<Component> lines = new ArrayList<>();
			lines.add(gold(m.title()));
			lines.add(plain(m.role().about()));
			lines.add(Component.translatable("livingseasons.band.at_level", m.level(), Member.MAX_LEVEL).withStyle(ChatFormatting.WHITE));
			if (m.isHurt(now())) {
				lines.add(Component.translatable("livingseasons.band.hurt", minutes(m)).withStyle(ChatFormatting.RED));
			} else {
				lines.add(plain(Component.translatable("livingseasons.band.order." + m.order().getSerializedName())));
			}
			return lines;
		}

		long minutes(Member m) {
			return Math.max(1, (m.back() - now() + 1199) / 1200);
		}
	}

	private final class CompanionButton extends MemberButton {
		private final Role role;

		CompanionButton(Role role, @Nullable Member member, int x, int y) {
			super(member, x, y, 52, 42, member == null ? Component.translatable("livingseasons.band.unknown") : role.title());
			this.role = role;
		}

		@Override
		List<Component> lines() {
			if (member != null) {
				return about(member);
			}
			List<Component> lines = new ArrayList<>();
			lines.add(gold(getMessage()));
			for (Chapter chapter : StoryBook.CHAPTERS) {
				if (chapter.who() == role) {
					lines.add(plain(Component.translatable("livingseasons.band.unknown.about", Component.translatable(key(chapter)))));
				}
			}
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int x = bookX + 2;
			g.fill(x, bookY, x + 28, bookY + 28, Seals.INK);
			g.fill(x + 1, bookY + 1, x + 27, bookY + 27, frame());
			g.fill(x + 2, bookY + 2, x + 26, bookY + 26, 0xFF5E4A34);
			if (member == null) {
				g.fill(x + 2, bookY + 2, x + 26, bookY + 26, 0xFFBFA57A);
				Seals.centered(g, font, Component.literal("?"), x + 14, bookY + 10, Seals.FADED);
				Seals.centered(g, font, Component.literal("..."), x + 14, bookY + 30, Seals.FADED);
				return;
			}
			face(g, role, 0, x + 2, bookY + 2, 3);
			boolean hurt = member.isHurt(now());
			if (hurt) {
				g.fill(x + 2, bookY + 2, x + 26, bookY + 26, 0x90681814);
				Seals.centered(g, font, Component.literal(minutes(member) + "m"), x + 14, bookY + 10, 0xFFFFF4D2);
			} else if (member.order() == Member.Order.REST) {
				g.fill(x + 2, bookY + 2, x + 26, bookY + 26, VEIL);
			}
			Component name = Component.literal(Seals.cut(font, role.title().getString(), 50));
			g.text(font, name, x, bookY + 30, isChosen() ? BLUE : hurt ? Seals.RED : Seals.INK, false);
			// How far they have come, and how well they are.
			Seals.centered(g, font, Component.literal(String.valueOf(member.level())), x + 39, bookY + 4, Seals.GOLD_INK);
			bar(g, x + 30, bookY + 15, 19, 5, member.level() >= Member.MAX_LEVEL ? 1 : member.xp() / (float) member.need(), Seals.GREEN);
			bar(g, x + 30, bookY + 21, 19, 5, hurt ? 0 : member.health(), Seals.RED);
		}
	}

	private final class SoldierButton extends MemberButton {
		SoldierButton(Member member, int x, int y) {
			super(member, x, y, 18, 18, member.title());
		}

		@Override
		List<Component> lines() {
			return about(member);
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX - 1, bookY - 1, bookX + 19, bookY + 19, Seals.INK);
			g.fill(bookX, bookY, bookX + 18, bookY + 18, frame());
			face(g, member.role(), member.look(), bookX + 1, bookY + 1, 2);
			if (!member.isOut(now())) {
				g.fill(bookX + 1, bookY + 1, bookX + 17, bookY + 17, VEIL);
			} else if (member.health() < 0.99f) {
				g.fill(bookX + 1, bookY + 15, bookX + 17, bookY + 17, 0xFF681814);
				g.fill(bookX + 1, bookY + 15, bookX + 1 + Math.round(16 * member.health()), bookY + 17, 0xFFCC523A);
			}
		}
	}

	private final class OrderButton extends BookButton {
		private final Command command;

		OrderButton(Command command, int x, int y, int w) {
			super(x, y, w, 18, Component.translatable("livingseasons.band.command." + command.name().toLowerCase(Locale.ROOT)));
			this.command = command;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (command == Command.DISMISS && leaving != chosen) {
				leaving = chosen;
				return;
			}
			leaving = 0;
			if (ClientPlayNetworking.canSend(Tell.TYPE)) {
				ClientPlayNetworking.send(new Tell(chosen, command));
			}
		}

		@Override
		List<Component> lines() {
			Member one = band().get(chosen);
			String key = "livingseasons.band.command." + command.name().toLowerCase(Locale.ROOT);
			return command == Command.DISMISS && leaving == chosen ? List.of(Component.translatable("livingseasons.band.sure").withStyle(ChatFormatting.RED))
				: List.of(gold(one == null ? Component.translatable("livingseasons.band.everyone") : one.title()), plain(Component.translatable(key + ".about")));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int color = command == Command.DISMISS || command == Command.CHARGE ? Seals.RED : BLUE;
			Member one = band().get(chosen);
			boolean on = one != null && (one.order() == Member.Order.FOLLOW && command == Command.FOLLOW || one.order() == Member.Order.HOLD && command == Command.HOLD || one.order() == Member.Order.REST && command == Command.REST);
			g.fill(bookX, bookY, bookX + bookW, bookY + bookH, lit() ? 0xB0F6D676 : on ? 0x602C4E8E : 0x202C4E8E);
			g.outline(bookX, bookY, bookW, bookH, color);
			Seals.centered(g, font, Component.literal(Seals.cut(font, getMessage().getString(), bookW - 2)), bookX + bookW / 2, bookY + 5, color);
		}
	}

	/** Turns the page to the dragon that a village wishes for, and back. */
	private final class WishTag extends BookButton {
		WishTag() {
			super(LEFT + 141, 9, 20, 20, Component.translatable("livingseasons.wish"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			wishing = !wishing;
			sure = false;
			rebuildWidgets();
		}

		@Override
		List<Component> lines() {
			Wish wish = wish();
			return wish == null ? List.of() : List.of(gold(getMessage()), plain(Component.translatable("livingseasons.wish.tag", wish.townName())));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			Wish wish = wish();
			Breed breed = wish == null ? null : VillageDragons.breed(wish.breed());
			g.fill(bookX, bookY, bookX + 20, bookY + 20, Seals.INK);
			g.fill(bookX + 1, bookY + 1, bookX + 19, bookY + 19, wishing ? BLUE : lit() ? 0xFFF6D676 : GOLD);
			g.fill(bookX + 2, bookY + 2, bookX + 18, bookY + 18, 0xFFE4CC9C);
			if (breed != null) {
				g.item(wish.certain() || wish.isFound() ? breed.icon() : new ItemStack(Items.LEAD), bookX + 2, bookY + 2);
			}
		}
	}

	private final class GiveUpButton extends BookButton {
		GiveUpButton() {
			super(LEFT + 118, 194, 43, 14, Component.translatable("livingseasons.wish.give_up"));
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
			return List.of(sure ? Component.translatable("livingseasons.wish.sure").withStyle(ChatFormatting.RED) : plain(Component.translatable("livingseasons.wish.give_up.about")));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + bookH, lit() ? 0xB0F6D676 : 0x18CC523A);
			g.outline(bookX, bookY, bookW, bookH, Seals.RED);
			Seals.centered(g, font, Component.literal(Seals.cut(font, getMessage().getString(), bookW - 2)), bookX + bookW / 2, bookY + 3, Seals.RED);
		}
	}

	private final class CloseRibbon extends BookButton {
		CloseRibbon() {
			super(RIGHT + 150, 5, 15, 24, Component.translatable("gui.close"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			onClose();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, lit() ? 17 : 0, 134, 15, 24);
		}
	}

	// --- Screen ---

	@Override
	public void tick() {
		super.tick();
		if (minecraft != null && minecraft.player != null && state() != seen) {
			rebuildWidgets();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
