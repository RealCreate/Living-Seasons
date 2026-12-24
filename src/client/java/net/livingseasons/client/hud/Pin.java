package net.livingseasons.client.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

/** The marks of waypoints: a pin that stands on the map, and a gem that hangs on the compass ring. */
public final class Pin {
	/** Red, orange, yellow, green, teal, blue, purple and white. */
	private static final int[] COLORS = {0xFFC83A2C, 0xFFE07A28, 0xFFF0C43C, 0xFF6AA63C, 0xFF38A09A, 0xFF4678CC, 0xFF9656BE, 0xFFF2EAD8};
	private static final int EDGE = 0xFF2A180C, GOLD = 0xFFF6D676, HOLE = 0xFFFFF4D2;

	/** # edge, o color, l light, d dark, e the hole. */
	private static final String[] PIN = {"..#####..", ".#llooo#.", "#looeood#", "#loeeeod#", "#oooeodd#", ".#ooodd#.", "..#odd#..", "...#d#...", "...#d#...", "....#...."};
	private static final String[] GEM = {"....#....", "...#l#...", "..#llo#..", ".#llooo#.", "#llooodd#", ".#ooodd#.", "..#odd#..", "...#d#...", "....#...."};

	private Pin() {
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
					g.fill(x + from, y + row, x + to, y + row + 1, key == '#' ? edge : key == 'l' ? light : key == 'd' ? dark : key == 'e' ? HOLE : color);
				}
				from = to;
			}
		}
	}
}
