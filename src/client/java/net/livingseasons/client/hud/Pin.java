package net.livingseasons.client.hud;

import net.livingseasons.client.compat.ClientCompat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Player;

/** The marks of waypoints: a pin that stands on the map, and a gem that hangs on the compass ring. */
public final class Pin {
	/** Red, orange, yellow, green, teal, blue, purple and white. */
	private static final int[] COLORS = {0xFFC83A2C, 0xFFE07A28, 0xFFF0C43C, 0xFF6AA63C, 0xFF38A09A, 0xFF4678CC, 0xFF9656BE, 0xFFF2EAD8};
	private static final int EDGE = 0xFF2A180C, GOLD = 0xFFF6D676, HOLE = 0xFFFFF4D2;

	/** # edge, o color, l light, d dark, e the hole. */
	private static final String[] PIN = {"..#####..", ".#llooo#.", "#looeood#", "#loeeeod#", "#oooeodd#", ".#ooodd#.", "..#odd#..", "...#d#...", "...#d#...", "....#...."};
	private static final String[] GEM = {"....#....", "...#l#...", "..#llo#..", ".#llooo#.", "#llooodd#", ".#ooodd#.", "..#odd#..", "...#d#...", "....#...."};

	private static final String[] VILLAGE = {"....#............", "...#r#.......#...", "..#rrd#.....#r#..", ".#rrrdd#...#rrd#.", "#rrrrddd#.#rrrdd#", ".#wwwww#...#www#.", ".#w#wyw#...#w#w#.", ".#w#www#...#w#w#.", ".#######...#####."};

	private Pin() {
	}

	/** Draws with this spot as the origin. Marks on a map have to move as smoothly as the land below them, not from pixel to pixel. */
	public static void on(GuiGraphicsExtractor g, double x, double y, Runnable drawing) {
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		drawing.run();
		g.pose().popMatrix();
	}

	/** Two houses around the origin. */
	public static void village(GuiGraphicsExtractor g) {
		draw(g, VILLAGE, -8, -6, 0xFFB4442E, EDGE);
	}

	/**
	 * The head of a player around the origin, in a golden frame.
	 *
	 * @param tip whether a tip shows where they look. It is turned, and what is turned can't be cut off at the edge of a bent page.
	 */
	public static void head(GuiGraphicsExtractor g, Player player, boolean tip) {
		if (tip) {
			tip(g, player);
		}
		g.fill(-6, -6, 6, 6, EDGE);
		g.fill(-5, -5, 5, 5, GOLD);
		if (player instanceof AbstractClientPlayer p) {
			Identifier skin = p.getSkin().body().texturePath();
			ClientCompat.blit(g, skin, -4, -4, 8, 8, 8, 8, 64, 64);
			ClientCompat.blit(g, skin, -4, -4, 40, 8, 8, 8, 64, 64);
		}
	}

	private static void tip(GuiGraphicsExtractor g, Player player) {
		g.pose().pushMatrix();
		g.pose().rotate((float) Math.toRadians(player.getYRot() + 180));
		for (int i = 0; i < 5; i++) {
			g.fill(-i - 1, -12 + i, i + 1, -11 + i, EDGE);
		}
		for (int i = 0; i < 4; i++) {
			g.fill(-i - 1 + (i == 0 ? 0 : 1), -11 + i, i + 1 - (i == 0 ? 0 : 1), -10 + i, GOLD);
		}
		g.pose().popMatrix();
	}

	public static int color(int color) {
		return COLORS[Math.floorMod(color, COLORS.length)];
	}

	/** A pin with its foot on a spot, 9 wide and 10 high. */
	public static void pin(GuiGraphicsExtractor g, int x, int y, int color, boolean lit) {
		draw(g, PIN, x - 4, y - 9, color(color), lit ? GOLD : EDGE);
	}

	/** A gem with its middle on a spot. The one that counts is larger, with a golden edge. */
	static void gem(GuiGraphicsExtractor g, int color, boolean big) {
		if (big) {
			g.pose().scale(1.5f, 1.5f);
		}
		draw(g, GEM, -4, -4, color(color), big ? GOLD : EDGE);
	}

	private static void draw(GuiGraphicsExtractor g, String[] rows, int x, int y, int color, int edge) {
		int light = ARGB.srgbLerp(0.45f, color, 0xFFFFFFFF), dark = ARGB.srgbLerp(0.35f, color, 0xFF200C18);
		for (int row = 0; row < rows.length; row++) {
			String line = rows[row];
			for (int from = 0; from < line.length(); ) {
				char key = line.charAt(from);
				int to = from + 1;
				while (to < line.length() && line.charAt(to) == key) {
					to++;
				}
				if (key != '.') {
					g.fill(x + from, y + row, x + to, y + row + 1, key == '#' ? edge : key == 'l' ? light : key == 'd' ? dark : key == 'e' || key == 'w' ? HOLE : key == 'y' ? GOLD : color);
				}
				from = to;
			}
		}
	}
}
