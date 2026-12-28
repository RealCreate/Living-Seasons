package net.livingseasons.client.hud;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.book.Waypoints;
import net.livingseasons.book.Waypoints.Marks;
import net.livingseasons.book.Waypoints.Waypoint;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.story.Stories;
import net.livingseasons.story.Story;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * The outer ring of the season dial, around the same middle. It turns with the player: what they look at is at the hand below. It has
 * the winds, the degrees and the waypoints that they chose. The one they follow is larger, and waits at the edge while it is out of sight.
 */
final class CompassRing {
	private static final Identifier FRAME = LivingSeasons.id("textures/gui/dial/compass.png");
	private static final Style DIGITS = Style.EMPTY.withFont(new FontDescription.Resource(LivingSeasons.id("dial")));
	private static final int W = 292, H = 90;
	/** How far the ring reaches below the top of the dial. */
	static final int HEIGHT = 89;
	private static final float BAND = 144f, RIM = 159f;
	/** One turn of the player is half a turn of the ring, so that more of the land around fits on it. */
	private static final float RATIO = 0.5f;
	private static final String[] WINDS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
	private static final int NORTH = 0xFFFF7A58, WIND = 0xFFFFF4D2, NUMBER = 0xFFD9B45C, TICK = 0xFFA87C30, OUTLINE = 0xFF10142C;

	private CompassRing() {
	}

	static @Nullable Waypoint followed(Player player) {
		return Waypoints.of(player).followed().filter(point -> point.dimension() == player.level().dimension()).orElse(null);
	}

	/**
	 * @param center how far the middle of the ring is above the top of the dial
	 * @param hidden how much of the dial is above the top of the screen
	 */
	static void extract(GuiGraphicsExtractor g, Font font, Player player, int center, float hidden) {
		ClientCompat.blit(g, FRAME, -W / 2, 0, 0, 0, W, H, 512, 128);
		// Straight ahead, clockwise from north.
		float ahead = player.getYRot() + 180f;
		float sight = (float) Math.acos(Math.min(1f, (center + hidden + 7f) / RIM)) * Mth.RAD_TO_DEG;
		Marks marks = Waypoints.of(player);
		Waypoint followed = followed(player);
		g.pose().pushMatrix();
		g.pose().translate(0f, -center);
		for (int degrees = Mth.ceil((ahead - sight / RATIO - 6) / 5) * 5; degrees <= ahead + sight / RATIO + 6; degrees += 5) {
			mark(g, font, Math.floorMod(degrees, 360), (degrees - ahead) * RATIO);
		}
		for (Waypoint point : marks.points()) {
			if (point.onRing() && point.dimension() == player.level().dimension() && !marks.follows(point.id())) {
				float angle = angle(player, point, ahead);
				if (Math.abs(angle) < sight) {
					turnTo(g, angle, RIM);
					Pin.gem(g, point.color(), false);
					g.pose().popMatrix();
				}
			}
		}
		BlockPos quest = quest(player);
		if (quest != null) {
			float angle = angle(player, quest, ahead);
			turnTo(g, Math.clamp(angle, -sight, sight), RIM);
			sign(g, 1, OUTLINE);
			sign(g, 0, 0xFFF6D676);
			g.pose().popMatrix();
		}
		if (followed != null) {
			float angle = angle(player, followed, ahead);
			turnTo(g, Math.clamp(angle, -sight, sight), RIM);
			if (Math.abs(angle) > sight) {
				// It lies further around: an arrow shows which way to turn.
				int way = angle > 0 ? 1 : -1;
				for (int i = 0; i < 4; i++) {
					int x = -way * (9 + 3 - i);
					g.fill(Math.min(x, x + 1), -4 + i, Math.max(x, x + 1), 5 - i, 0xFFF6D676);
				}
			}
			Pin.gem(g, followed.color(), true);
			g.pose().popMatrix();
		}
		g.pose().popMatrix();
	}

	/** Whom the quest line sends you to: someone who waits near, or the village where they are said to be. */
	private static @Nullable BlockPos quest(Player player) {
		if (player.level().dimension() != Level.OVERWORLD || !(player.level() instanceof ClientLevel level)) {
			return null;
		}
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof Ally ally && ally.isMarked()) {
				return ally.blockPosition();
			}
		}
		return Stories.of(player).target().map(Story.Target::pos).orElse(null);
	}

	/** An exclamation mark. */
	private static void sign(GuiGraphicsExtractor g, int around, int color) {
		g.fill(-1 - around, -5 - around, 2 + around, 2 + around, color);
		g.fill(-1 - around, 3 - around, 2 + around, 6 + around, color);
	}

	/** Where a place is on the ring, from the hand, growing to the right. */
	private static float angle(Player player, Waypoint point, float ahead) {
		return angle(player, point.pos(), ahead);
	}

	private static float angle(Player player, BlockPos pos, float ahead) {
		double dx = pos.getX() + 0.5 - player.getX(), dz = pos.getZ() + 0.5 - player.getZ();
		return Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(dx, -dz)) - ahead) * RATIO;
	}

	private static void turnTo(GuiGraphicsExtractor g, float angle, float radius) {
		g.pose().pushMatrix();
		g.pose().rotate(-angle * Mth.DEG_TO_RAD);
		g.pose().translate(0f, radius);
	}

	private static void mark(GuiGraphicsExtractor g, Font font, int degrees, float angle) {
		if (degrees % 45 == 0) {
			Component wind = Component.literal(WINDS[degrees / 45]);
			boolean main = degrees % 90 == 0;
			int color = degrees == 0 ? NORTH : main ? WIND : NUMBER;
			turnTo(g, angle, BAND + 6f);
			float size = main ? 1.25f : 1f;
			g.pose().scale(size, size);
			g.pose().translate(-(font.width(wind) - 1) / 2f, -3.5f);
			for (int[] side : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
				g.text(font, wind, side[0], side[1], OUTLINE, false);
			}
			g.text(font, wind, 0, 0, color, false);
			g.pose().popMatrix();
			return;
		}
		turnTo(g, angle, BAND);
		g.pose().scale(0.5f, 0.5f);
		g.fill(-1, 0, 1, degrees % 15 == 0 ? 8 : 5, TICK);
		g.pose().popMatrix();
		if (degrees % 15 == 0) {
			Component number = Component.literal(String.valueOf(degrees)).withStyle(DIGITS);
			turnTo(g, angle, BAND + 5f);
			g.pose().translate(-(font.width(number) - 1) / 2f, 0f);
			// Text starts seven pixels above the baseline.
			g.text(font, number, 0, -2, NUMBER, false);
			g.pose().popMatrix();
		}
	}
}
