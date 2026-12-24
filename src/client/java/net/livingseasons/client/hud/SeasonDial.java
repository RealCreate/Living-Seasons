package net.livingseasons.client.hud;

import net.livingseasons.LivingSeasons;
import net.livingseasons.book.Waypoints.Waypoint;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * The lower part of a big medieval dial that hangs from the top of the screen. The golden ring stands still.
 * The wheel inside it turns with the year, so today is always in the middle and the next season comes in from
 * the right. Most of the time only the sign with the day shows. At sunrise the dial comes down, turns to the new
 * day and goes back up, unless the player keeps it down. Two medallions on the ring show this season and the next. In the middle, the sun and the moon cross a small sky.
 * Around it lies the {@link CompassRing}, which also shows where there are no seasons.
 * The art comes from tools/ui/build_dial.py, which has the same sizes.
 */
public final class SeasonDial {
	private static final Identifier WHEEL = LivingSeasons.id("textures/gui/dial/wheel.png");
	private static final Identifier RING = LivingSeasons.id("textures/gui/dial/ring.png");
	private static final Style NAMES = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("heading")));
	private static final Style DIGITS = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("dial")));

	/** The middle of the wheel is this far above the top of the screen. */
	private static final int CENTER_Y = 73;
	private static final int RING_W = 216;
	private static final int RING_H = 56;
	private static final int PLAQUE_Y = 52;
	/** Middle of the medallions, 36 degrees along the ring. */
	private static final int EMBLEM_X = 72;
	private static final int EMBLEM_Y = 27;
	private static final int HEIGHT = PLAQUE_Y + 16;
	/** The sign below the compass ring with the place you follow. */
	private static final int LABEL = 15;
	/** How far up the dial goes when only the sign shows. A little of the ring still holds it. */
	private static final int TUCKED = PLAQUE_Y - 2;
	/** When the wheel turns to the new day, and when the dial goes back up, in seconds after it began to come down. */
	private static final float TURN = 1.2f;
	private static final float LEAVE = 5.5f;
	private static final float SKY_RADIUS = 92.5f;
	private static final float NAME_RADIUS = 102.5f;
	private static final float NAME_SCALE = 0.75f;
	private static final float TRACK_INNER = 111f;
	private static final float DIGIT_RADIUS = 113.5f;
	/** Three years fit around the wheel. */
	private static final float SEASON_ANGLE = 30f;
	/** How far to each side a season name still is on the screen. */
	private static final float VISIBLE_ANGLE = 43f;
	/** Steps between the numbered days when a season has too many days to number them all. */
	private static final int[] STEPS = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000};

	private static final int BRIGHT = 0xFFFFF4D2;
	private static final int DIMMED = 0xFFD8C8A4;
	private static final int DAY = 0xFFD9B45C;
	private static final int PAST = 0xFF8A6C3A;
	private static final int INK = 0xFF3B2716;

	/** Time of day, sky at the top, sky at the horizon. */
	private static final int[][] SKY = {
		{0, 0xFF6E86C4, 0xFFF2B070}, {1600, 0xFF5A96E0, 0xFFA4D0F4}, {10400, 0xFF5A96E0, 0xFFA4D0F4},
		{12300, 0xFF5A4E94, 0xFFEE7C46}, {13800, 0xFF0E1030, 0xFF262C5A}, {22000, 0xFF0E1030, 0xFF262C5A}, {24000, 0xFF6E86C4, 0xFFF2B070}};
	/** Stars in the small sky, from its middle. */
	private static final int[][] STARS = {{-41, 3}, {-33, 7}, {-27, 2}, {-19, 11}, {-12, 5}, {-5, 14}, {3, 3}, {9, 10}, {17, 6}, {24, 12}, {30, 3}, {38, 6}, {-24, 13}, {44, 2}};

	/** Where the wheel stands, in seasons since spring began (0 to 4). Follows the clock smoothly. */
	private static float shown = -1f;
	/** 0 = hanging, 1 = pulled up out of sight. */
	private static float raised = 1f;
	/** 0 = only the sign shows, 1 = the whole dial. */
	private static float down;
	/** Seconds since the dial began to come down for a new day, or -1 when it has nothing to show. */
	private static float visit = -1f;
	/** The day the dial shows, counted through the year. */
	private static int day = -1;
	private static long lastFrame;
	/** 1 while the sign with the place you follow is out. */
	private static float leading;
	private static @Nullable Waypoint goal;

	private SeasonDial() {
	}

	public static void reset() {
		raised = 1f;
		leading = 0f;
		goal = null;
		forgetSeason();
	}

	private static void forgetSeason() {
		shown = -1f;
		down = 0f;
		visit = -1f;
		day = -1;
	}

	/** How far other things at the top of the screen, like boss bars, have to move down. */
	public static int height() {
		return Math.round(extent());
	}

	/** How much of the dial hangs into the screen, in GUI pixels. Goes in steps of one pixel of the screen, so it glides. */
	private static float extent() {
		int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		return Math.round((1f - ease(raised)) * (full() - (1f - ease(down)) * TUCKED) * scale() * gui) / (float) gui;
	}

	/** The height of all that hangs down, in its own pixels. */
	private static float full() {
		return compass() ? CompassRing.HEIGHT + LABEL * ease(leading) : HEIGHT;
	}

	private static boolean compass() {
		return SeasonsConfig.INSTANCE.compassRing;
	}

	/** True when only the sign with the day shows. */
	public static boolean tucked() {
		return raised <= 0f && down <= 0f;
	}

	/** Smaller than the rest of the interface, but always in whole pixels of the screen, so that it stays sharp. */
	private static float scale() {
		int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		float share = switch (SeasonsConfig.INSTANCE.seasonDialSize) {
			case "large" -> 1f;
			case "medium" -> 0.75f;
			default -> 0.5f;
		};
		return Math.clamp(Math.round(gui * share), Math.min(2, gui), gui) / (float) gui;
	}

	private static float ease(float t) {
		return t * t * (3f - 2f * t);
	}

	/** Whether the dial itself shows. The compass ring can hang there without it. */
	private static boolean available(Minecraft mc) {
		return SeasonsConfig.INSTANCE.seasonDial && SeasonClock.isActive() && mc.player != null && mc.level != null
			&& mc.level.dimensionType().hasSkyLight() && mc.level.dimension() != Level.END;
	}

	/** Switched off, or out of the way of the player list, the debug text and open screens. */
	private static boolean covered(Minecraft mc) {
		Screen screen = ClientCompat.screen(mc);
		return screen != null && !(screen instanceof ChatScreen) || mc.options.keyPlayerList.isDown() || mc.getDebugOverlay().showDebugScreen();
	}

	/** Moves the wheel and the dial. Called once a frame, before anything at the top of the screen is drawn. */
	public static void advance() {
		Minecraft mc = Minecraft.getInstance();
		long now = System.nanoTime();
		float seconds = Math.clamp((now - lastFrame) / 1e9f, 0f, 0.1f);
		lastFrame = now;
		boolean seasons = available(mc);
		if (mc.player == null || mc.level == null || !seasons && !compass()) {
			reset();
			return;
		}
		Waypoint followed = compass() ? CompassRing.followed(mc.player) : null;
		goal = followed == null ? goal : followed;
		leading = Math.clamp(leading + (followed == null ? -seconds : seconds) * 5f, 0f, 1f);
		boolean covered = covered(mc);
		boolean pinned = SeasonsConfig.INSTANCE.seasonDialPinned;
		raised = Math.clamp(raised + (covered ? seconds : -seconds) * 4f, 0f, 1f);
		if (!seasons) {
			forgetSeason();
			return;
		}
		int today = SeasonClock.dayOfYear();
		if (day < 0) {
			// Shows the season once when you enter a world.
			day = today;
			visit = TURN;
		}
		if (day != today && visit < 0f && !pinned) {
			visit = 0f;
		}
		if (pinned) {
			visit = -1f;
			day = today;
		} else if (visit >= 0f && !covered) {
			visit += seconds;
			if (visit >= TURN && visit < LEAVE - 2f) {
				day = today;
			}
			if (visit >= LEAVE) {
				visit = -1f;
			}
		}
		down = Math.clamp(down + (pinned || visit >= 0f ? seconds : -seconds) * 1.6f, 0f, 1f);

		// Kept down, the wheel turns slowly with the time. Otherwise it goes one day further at every sunrise.
		int days = days();
		float target = pinned ? SeasonClock.phase() * 4f : (day % (days * 4) + 0.5f) / days;
		if (shown < 0f) {
			shown = target;
		}
		// The short way around, also over the new year.
		float way = Mth.positiveModulo(target - shown + 2f, 4f) - 2f;
		shown = Mth.positiveModulo(shown + way * Math.min(1f, seconds * 3f), 4f);
	}

	private static int days() {
		return Math.max(1, SeasonsConfig.INSTANCE.daysPerSeason);
	}

	/** The season of the day on the dial. */
	private static int season() {
		return day / days() % 4;
	}

	/** While the wheel turns, the same season can be on it twice. The one that counts is the closest to the hand. */
	private static boolean isCurrent(int season) {
		return Math.floorMod(season, 4) == season() && Math.abs(season + 0.5f - shown) <= 2f;
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		boolean seasons = available(mc);
		if (raised >= 1f || mc.player == null || mc.level == null || !seasons && !compass() || seasons && day < 0) {
			return;
		}
		Font font = mc.font;
		int middle = g.guiWidth() / 2;
		var pose = g.pose();
		pose.pushMatrix();
		float scale = scale();
		pose.translate(middle, extent() - full() * scale);
		pose.scale(scale, scale);
		if (compass()) {
			if (goal != null && leading > 0f) {
				label(g, font, mc.player, goal);
			}
			CompassRing.extract(g, font, mc.player, CENTER_Y, full() - extent() / scale);
		}

		if (down > 0f) {
			sky(g, mc);
			wheel(g, font);
		}
		ClientCompat.blit(g, RING, -RING_W / 2, 0, 0, 0, RING_W, RING_H, 256, 128);
		if (!seasons) {
			sign(g, font, PlaceNames.dimension(mc.level.dimension()), PLAQUE_Y);
			pose.popMatrix();
			return;
		}
		// On the ring: this season at the left, the next one at the right.
		medallion(g, -EMBLEM_X - 1, EMBLEM_Y, season());
		medallion(g, EMBLEM_X, EMBLEM_Y, (season() + 1) % 4);
		plaque(g, font);
		pose.popMatrix();
	}

	private static void medallion(GuiGraphicsExtractor g, int x, int y, int season) {
		ClientCompat.blit(g, RING, x - 8, y - 8, 28 + season * 18, 82, 17, 17, 256, 128);
	}

	private static void wheel(GuiGraphicsExtractor g, Font font) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0f, -CENTER_Y);
		pose.pushMatrix();
		pose.rotate(shown * SEASON_ANGLE * Mth.DEG_TO_RAD);
		pose.scale(0.25f, 0.25f);
		ClientCompat.blit(g, WHEEL, -512, -512, 0, 0, 1024, 1024, 1024, 1024);
		pose.popMatrix();
		int first = Mth.floor(shown) - 2;
		for (int season = first; season <= first + 4; season++) {
			days(g, font, season);
			name(g, font, season);
		}
		pose.popMatrix();
	}

	/** Turns the drawing so that down points outward at this place of the wheel. Angles grow to the right. */
	private static void turnTo(GuiGraphicsExtractor g, float angle, float radius) {
		g.pose().pushMatrix();
		g.pose().rotate(-angle * Mth.DEG_TO_RAD);
		g.pose().translate(0f, radius);
	}

	private static void days(GuiGraphicsExtractor g, Font font, int season) {
		int days = days();
		float dayAngle = SEASON_ANGLE / days;
		float dayWidth = dayAngle * Mth.DEG_TO_RAD * DIGIT_RADIUS;
		int needed = String.valueOf(days).length() * 4 + 3;
		int step = STEPS[STEPS.length - 1];
		for (int s : STEPS) {
			if (s * dayWidth >= needed) {
				step = s;
				break;
			}
		}
		boolean current = isCurrent(season);
		int today = SeasonDial.day % days + 1;
		float start = (season - shown) * SEASON_ANGLE;
		int tick = dayWidth >= 3f ? 1 : days;
		for (int day = tick; day < days; day += tick) {
			float angle = start + day * dayAngle;
			if (Math.abs(angle) < VISIBLE_ANGLE + 6f) {
				turnTo(g, angle, TRACK_INNER);
				g.pose().scale(0.5f, 0.5f);
				g.fill(-1, 0, 1, day % step == 0 ? 11 : 5, 0xFFA87C30);
				g.pose().popMatrix();
			}
		}
		// Without room for every number: 5, 10, 15 and so on. Today always has its own.
		for (int day = step; day <= days; day += step) {
			boolean now = current && day == today;
			boolean atSpoke = step > 1 && (days - day + 0.5f) * dayWidth < needed / 2f;
			if (!now && !atSpoke && !(current && step > 1 && Math.abs(day - today) * dayWidth < needed)) {
				number(g, font, day, start + (day - 0.5f) * dayAngle, current && day < today ? PAST : DAY);
			}
		}
		if (current) {
			int half = font.width(digits(today)) + 1;
			// Stays under the hand as far as its own day reaches.
			float margin = Math.min(dayAngle / 2f, (half / 2f + 1f) / DIGIT_RADIUS * Mth.RAD_TO_DEG);
			float angle = Math.max(start + (today - 1) * dayAngle + margin, Math.min(0f, start + today * dayAngle - margin));
			turnTo(g, angle, TRACK_INNER);
			g.pose().scale(0.5f, 0.5f);
			g.fill(-half, -1, half, 12, 0xFF9E2A1E);
			g.pose().popMatrix();
			number(g, font, today, angle, 0xFFFFF0B8);
		}
	}

	private static Component digits(int number) {
		return Component.literal(String.valueOf(number)).withStyle(DIGITS);
	}

	private static void number(GuiGraphicsExtractor g, Font font, int number, float angle, int color) {
		if (Math.abs(angle) > VISIBLE_ANGLE + 6f) {
			return;
		}
		Component text = digits(number);
		turnTo(g, angle, DIGIT_RADIUS);
		g.pose().translate(-(font.width(text) - 1) / 2f, -2.5f);
		// Text starts seven pixels above the baseline.
		g.text(font, text, 0, -2, color, false);
		g.pose().popMatrix();
	}

	/** Bends the name of a season along the wheel, in the middle of the part of that season that is on the screen. */
	private static void name(GuiGraphicsExtractor g, Font font, int season) {
		String name = Season.values()[Math.floorMod(season, 4)].displayName();
		int width = 0;
		for (int i = 0; i < name.length(); i++) {
			width += font.width(letter(name, i));
		}
		// The longest name is drawn a little smaller, to fit on its season.
		float room = SEASON_ANGLE * Mth.DEG_TO_RAD * NAME_RADIUS - 8f;
		float scale = Math.min(NAME_SCALE, room / width);
		float perPixel = Mth.RAD_TO_DEG / NAME_RADIUS * scale;
		float half = (width / 2f * scale + 2f) * Mth.RAD_TO_DEG / NAME_RADIUS;
		float start = (season - shown) * SEASON_ANGLE;
		float left = Math.max(start, -VISIBLE_ANGLE);
		float right = Math.min(start + SEASON_ANGLE, VISIBLE_ANGLE);
		float missing = 2f * half - (right - left);
		if (missing > 0f) {
			return;
		}
		// Fades in and out at the edges.
		int alpha = Math.round(255 * Math.clamp(-missing / 2f, 0f, 1f));
		if (alpha < 8) {
			return;
		}
		float middle = Math.clamp(start + SEASON_ANGLE / 2f, left + half, right - half);
		boolean current = isCurrent(season);
		int color = ARGB.color(alpha, current ? BRIGHT : DIMMED);
		int outline = ARGB.color(alpha, 0xFF24140C);
		// All outlines first, so that no letter lies on its neighbour.
		for (int pass = 0; pass < 2; pass++) {
			float at = -width / 2f;
			for (int i = 0; i < name.length(); i++) {
				Component letter = letter(name, i);
				float w = font.width(letter);
				turnTo(g, middle + (at + w / 2f) * perPixel, NAME_RADIUS);
				g.pose().scale(scale, scale);
				g.pose().translate(-w / 2f, 0f);
				if (pass == 0) {
					g.text(font, letter, -1, -4, outline, false);
					g.text(font, letter, 1, -4, outline, false);
					g.text(font, letter, 0, -5, outline, false);
					g.text(font, letter, 0, -3, outline, false);
				} else {
					g.text(font, letter, 0, -4, color, false);
				}
				g.pose().popMatrix();
				at += w;
			}
		}
	}

	private static Component letter(String name, int index) {
		return Component.literal(name.substring(index, index + 1)).withStyle(NAMES);
	}

	/** The small sky behind the wheel: the sun crosses it by day, the moon by night, from left to right. */
	private static void sky(GuiGraphicsExtractor g, Minecraft mc) {
		int time = (int) Math.floorMod(mc.level.getOverworldClockTime(), SeasonClock.TICKS_PER_DAY);
		int i = 1;
		while (time > SKY[i][0]) {
			i++;
		}
		float t = (time - SKY[i - 1][0]) / (float) (SKY[i][0] - SKY[i - 1][0]);
		float rain = mc.level.getRainLevel(1f) * 0.6f;
		boolean night = time > 12300;
		int gray = night ? 0xFF1C1E2C : 0xFF6C7684;
		int top = ARGB.srgbLerp(rain, ARGB.srgbLerp(t, SKY[i - 1][1], SKY[i][1]), gray);
		int horizon = ARGB.srgbLerp(rain, ARGB.srgbLerp(t, SKY[i - 1][2], SKY[i][2]), gray);
		int depth = Mth.ceil(SKY_RADIUS - CENTER_Y);
		for (int y = 0; y < depth; y++) {
			float down = y + 0.5f + CENTER_Y;
			int half = Mth.floor(Mth.sqrt(Math.max(0f, SKY_RADIUS * SKY_RADIUS - down * down)));
			// Bands of three rows look like pixel art.
			g.fill(-half, y, half, y + 1, ARGB.srgbLerp(Math.min(1f, y / 3 * 3 / 15f), top, horizon));
		}
		float dark = Math.clamp(Math.min((time - 12600) / 1400f, (23400 - time) / 1400f), 0f, 1f) * (1f - rain);
		if (dark > 0.05f) {
			for (int[] star : STARS) {
				g.fill(star[0], star[1], star[0] + 1, star[1] + 1, ARGB.color((int) (dark * (star[1] % 2 == 0 ? 230 : 140)), 255, 255, 255));
			}
		}
		// They rise and set behind the golden rim.
		body(g, Math.floorMod(time + 900, 24000) / 14000f, 0);
		body(g, (time - 12700) / 10800f, 14);
	}

	private static void body(GuiGraphicsExtractor g, float way, int u) {
		if (way < 0f || way > 1f) {
			return;
		}
		float side = way * 2f - 1f;
		g.pose().pushMatrix();
		g.pose().translate(side * 51f - 6.5f, 2f + side * side * 2f);
		ClientCompat.blit(g, RING, 0, 0, u, 82, 13, 13, 256, 128);
		g.pose().popMatrix();
	}

	private static void plaque(GuiGraphicsExtractor g, Font font) {
		int half = sign(g, font, Component.translatable("hud.livingseasons.day", day % days() + 1, days()), PLAQUE_Y);
		medallion(g, -half - 5, PLAQUE_Y + 8, season());
	}

	/** The place you follow and how far it is. It slides out from behind the ring. */
	private static void label(GuiGraphicsExtractor g, Font font, Player player, Waypoint goal) {
		String away = String.format(Locale.ROOT, "%,d", Math.round(goal.distance(player)));
		Component text = Component.literal(Seals.cut(font, goal.name(), 134 - font.width(away))).append(Component.literal("  " + away).withColor(Seals.GOLD_INK & 0xFFFFFF));
		sign(g, font, text, CompassRing.HEIGHT - 16 + Math.round(LABEL * ease(leading)));
	}

	/** A sign with a text. Returns half its width. */
	private static int sign(GuiGraphicsExtractor g, Font font, Component text, int y) {
		int width = font.width(text);
		// Even, so that the big pixels stay whole.
		int half = Math.clamp((width / 2 + 9) / 2 * 2, 34, 80);
		ClientCompat.blit(g, RING, -half, y, 0, 64, half, 16, 256, 128);
		ClientCompat.blit(g, RING, 0, y, 160 - half, 64, half, 16, 256, 128);
		g.text(font, text, -width / 2, y + 4, INK, false);
		return half;
	}
}
