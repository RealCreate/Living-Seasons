package net.livingseasons.client.villagers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.villagers.Standing;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The coats of arms of the five levels and the bar of reputation. The art is in village.png, which tools/ui/build_ui.py draws. */
final class VillageArt {
	private static final Identifier TEXTURE = LivingSeasons.id("textures/gui/villages/village.png");
	static final int ARMS_W = 26;
	static final int ARMS_H = 30;

	/** Light, middle and dark, from outlaw to hero. */
	private static final int[][] COLORS = {{0xFFCC523A, 0xFF9E2A1E, 0xFF681814}, {0xFFE2A670, 0xFFB2703E, 0xFF683A1C}, {0xFFDEE8F0, 0xFF98A8B8, 0xFF526070},
		{0xFF8EB254, 0xFF5C8434, 0xFF3A5620}, {0xFFF6D676, 0xFFCE982C, 0xFF805416}};
	private static final int EDGE = 0xFF50341A;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_DARK = 0xFFA0845A;

	/** Where the levels above the lowest begin, as the server says. */
	static int[] levels = {150, 350, 650, 900};

	private VillageArt() {
	}

	static Standing standing(int points) {
		int n = 0;
		for (int from : levels) {
			n += points >= from ? 1 : 0;
		}
		return Standing.values()[n];
	}

	static int color(Standing standing) {
		return COLORS[standing.ordinal()][1];
	}

	static int ink(Standing standing) {
		return switch (standing) {
			case STRANGER -> Seals.INK;
			case HERO -> Seals.GOLD_INK;
			default -> COLORS[standing.ordinal()][2];
		};
	}

	static void arms(GuiGraphicsExtractor g, int x, int y, Standing standing, boolean yours) {
		ClientCompat.blit(g, TEXTURE, x, y, standing.ordinal() * 28, yours ? 0 : 32, ARMS_W, ARMS_H, 256, 64);
	}

	/** The same at half the size, 13x15. */
	static void smallArms(GuiGraphicsExtractor g, int x, int y, Standing standing) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.5f, 0.5f);
		arms(g, 0, 0, standing, true);
		g.pose().popMatrix();
	}

	/** The sign of the caravans, as large as a coat of arms. */
	static void wagon(GuiGraphicsExtractor g, int x, int y) {
		ClientCompat.blit(g, TEXTURE, x, y, 176, 0, ARMS_W, ARMS_H, 256, 64);
	}

	/** The signs of the quest line and of the armies, as large as a coat of arms. */
	static void sign(GuiGraphicsExtractor g, int x, int y, Sign sign) {
		ClientCompat.blit(g, TEXTURE, x, y, sign.ordinal() < 2 ? 202 : 228, sign.ordinal() % 2 * 32, ARMS_W, ARMS_H, 256, 64);
	}

	static void tag(GuiGraphicsExtractor g, int x, int y, boolean lit) {
		ClientCompat.blit(g, TEXTURE, x, y, 144, lit ? 26 : 0, 28, 24, 256, 64);
	}

	/**
	 * Five stretches, one for each level, filled up to where you are in the color of your level. A pin marks the spot.
	 *
	 * @param height of the bar alone. The pin sticks out two pixels above and below
	 */
	static void bar(GuiGraphicsExtractor g, int x, int y, int width, int height, float points) {
		Standing now = standing(Math.round(points));
		int[] color = COLORS[now.ordinal()];
		g.fill(x, y, x + width, y + height, EDGE);
		for (int i = 0; i < 5; i++) {
			int a = x + 1 + at(i == 0 ? 0 : levels[i - 1], width - 1);
			int b = x + at(i == 4 ? Standing.MOST : levels[i], width - 1);
			if (b <= a) {
				continue;
			}
			g.fill(a, y + 1, b, y + height - 1, TROUGH);
			g.fill(a, y + 1, b, y + 2, TROUGH_DARK);
			int to = Math.min(b, x + 1 + at(points, width - 2));
			if (to > a) {
				g.fill(a, y + 1, to, y + height - 1, color[1]);
				g.fill(a, y + 1, to, y + 2, color[0]);
				g.fill(a, y + height - 2, to, y + height - 1, color[2]);
			}
		}
		int pin = x + 1 + at(points, width - 3);
		g.fill(pin - 1, y - 2, pin + 2, y + height + 2, EDGE);
		g.fill(pin, y - 1, pin + 1, y + height + 1, 0xFFFFF4D2);
	}

	private static int at(float points, int width) {
		return Math.round(points * width / Standing.MOST);
	}
}
