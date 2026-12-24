package net.livingseasons.client.runes;

import net.livingseasons.runes.LandSketch;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.season.SeasonClock;

import static net.livingseasons.runes.LandSketch.*;

/** Turns the land the server sends into an old map: flat inks, a dark coast, and small drawings of trees and mountains. */
public final class LandPainter {
	/** One color for each kind of land, in the order of {@link LandSketch}. Blank parchment is see-through. */
	private static final int[] INK = {0, 0xFF8FA79C, 0xFFA3B8A8, 0xFF8AA6A4, 0xFFE8D8A8, 0xFFDCCF9A, 0xFFC4C48A, 0xFFB2BC8C, 0xFFAFC078, 0xFFCDBB98, 0xFFEBD292, 0xFFDBA573,
		0xFFDCC884, 0xFFB4B486, 0xFFEFE9D6,
		0xFFC69078, 0xFFBE6E5E, 0xFF86AE9C, 0xFFB09A7E, 0xFFA8A096, 0xFFE8A052, 0xFFE2DA9E, 0xFFC8A6C6, 0xFFB0CCCC, 0xFFA79CB4};
	private static final int COAST = 0xFF6B5232;
	private static final int DARK = 0xFF5C4526;
	private static final int GREEN = 0xFF6C7C3A;
	private static final int PINE = 0xFF4E6840;
	private static final int BRIGHT = 0xFFF6EDD4;
	private static final int SAND = 0xFFBC9450;
	private static final int PATH = 0xFF94552E;
	private static final int WAVE = 0xFF6F8D88;

	private static final int GLOW = 0xFFC8742E;
	private static final int NIGHT = 0xFF897C9C;
	/** Land nobody has seen: darker parchment with fine lines across, and an edge of ink. */
	public static final int FOG = 0xFFC9AE80;
	private static final int FOG_LINE = 0xFFBFA375;
	private static final int FOG_EDGE = 0xFF9C7E50;

	/** Small drawings: # dark, g the color of the drawing, w white. */
	private record Stamp(int color, String... rows) {
	}

	private static final Stamp LEAF_TREE = new Stamp(GREEN, ".ggg.", "ggggg", ".ggg.", "..#..");
	private static final Stamp PINE_TREE = new Stamp(PINE, "..g..", ".ggg.", "..g..", ".ggg.", "ggggg", "..#..");
	private static final Stamp PALM = new Stamp(GREEN, "gg.gg", ".ggg.", "g.#.g", "..#..", ".#...");
	private static final Stamp PEAK = new Stamp(0xFFA58C66, "....#....", "...#w#...", "..#ww##..", ".#wgg#g#.", "#ggg##gg#");
	private static final Stamp DUNE = new Stamp(SAND, "..ggg...", ".g...g..", "g.....gg");
	private static final Stamp MESA = new Stamp(0xFFB5693C, "..#####..", ".#ggggg#.", ".#ggggg#.", "#ggggggg#");
	private static final Stamp UMBRELLA = new Stamp(0xFF8B8A3A, "ggggggg", "..#.#..", "...#...", "...#...");
	private static final Stamp REEDS = new Stamp(GREEN, "g..g.", "g.gg.", "gg.gg", "#####");
	private static final Stamp FROSTED_PINE = new Stamp(0xFF8FA0A0, "..w..", ".wgw.", "..g..", ".wgw.", "ggggg", "..#..");
	private static final Stamp WAVES = new Stamp(WAVE, ".g...g.", "g.g.g.g");

	private static final Stamp FUNGUS = new Stamp(0xFF8E2A2A, ".ggg.", "ggggg", "g.#.g", "..#..");
	private static final Stamp WARPED_FUNGUS = new Stamp(0xFF2E7C74, ".ggg.", "ggggg", "g.#.g", "..#..");
	private static final Stamp COLUMNS = new Stamp(0xFF7C756C, "..#..", "#.g..", "g.g.#", "g.g.g");
	private static final Stamp BONES = new Stamp(0xFFD8CCAE, "g...g", ".g.g.", "g.g.g", "#####");
	private static final Stamp CHORUS_PLANT = new Stamp(0xFF8A5A96, "w...w", "g.w.g", "ggggg", "..g..", "..#..");
	private static final Stamp CRYSTALS = new Stamp(0xFF6FA0A8, "..w..", ".wg..", ".gg.w", "ggggg");
	private static final Stamp STAR = new Stamp(BRIGHT, ".g.", "ggg", ".g.");

	private LandPainter() {
	}

	/** @param fog whether land nobody has seen is drawn too, or left see-through */
	public static int[] paint(RunePayloads.Land land, boolean fog) {
		byte[] cells = land.cells().clone();
		boolean[] road = new boolean[cells.length];
		for (int i = 0; i < cells.length; i++) {
			road[i] = (cells[i] & ROAD) != 0;
			cells[i] &= ~ROAD;
		}
		int[] out = new int[WIDTH * HEIGHT];
		// Drawings and colors stay in place when the map is dragged.
		int left = Math.floorDiv(land.centerX(), land.blocksPerCell()) - WIDTH / 2;
		int top = Math.floorDiv(land.centerZ(), land.blocksPerCell()) - HEIGHT / 2;
		for (int y = 0; y < HEIGHT; y++) {
			for (int x = 0; x < WIDTH; x++) {
				byte kind = cells[y * WIDTH + x];
				if (kind == UNKNOWN) {
					if (fog) {
						boolean edge = isSeen(cells, x - 1, y) || isSeen(cells, x + 1, y) || isSeen(cells, x, y - 1) || isSeen(cells, x, y + 1);
						out[y * WIDTH + x] = edge ? FOG_EDGE : Math.floorMod(left + x + top + y, 6) == 0 ? FOG_LINE : FOG;
					}
					continue;
				}
				int color = INK[kind];
				if (!isSea(kind)) {
					if (kind != RIVER && (isSea(at(cells, x - 1, y)) || isSea(at(cells, x + 1, y)) || isSea(at(cells, x, y - 1)) || isSea(at(cells, x, y + 1)))) {
						color = COAST;
					}
				} else if ((near(cells, x, y, 2) || near(cells, x, y, 4) && !near(cells, x, y, 3)) && Math.floorMod(left + x + top + y, 2) == 0) {
					// Lines of ink that follow the coast.
					color = kind == LAVA ? GLOW : kind == VOID ? NIGHT : WAVE;
				}
				if (color == INK[kind] && SeasonClock.hash01(left + x, 3, top + y) > 0.93f) {
					color = shade(color);
				}
				out[y * WIDTH + x] = color;
			}
		}
		int step = 8;
		for (int gy = Math.floorDiv(top, step) - 1; gy <= Math.floorDiv(top + HEIGHT, step); gy++) {
			for (int gx = Math.floorDiv(left, step) - 1; gx <= Math.floorDiv(left + WIDTH, step); gx++) {
				float dice = SeasonClock.hash01(gx, 11, gy);
				int x = gx * step - left + (int) (SeasonClock.hash01(gx, 12, gy) * 5) + (Math.floorMod(gy, 2) == 0 ? 3 : 0);
				int y = gy * step - top + (int) (SeasonClock.hash01(gx, 13, gy) * 4);
				byte kind = at(cells, x, y);
				Stamp stamp = switch (kind) {
					case FOREST -> dice < 0.8f ? LEAF_TREE : null;
					case CONIFER -> dice < 0.8f ? PINE_TREE : null;
					case JUNGLE -> dice < 0.85f ? PALM : null;
					case MOUNTAIN -> dice < 0.7f ? PEAK : null;
					case DESERT -> dice < 0.35f ? DUNE : null;
					case BADLANDS -> dice < 0.45f ? MESA : null;
					case SAVANNA -> dice < 0.35f ? UMBRELLA : null;
					case SWAMP -> dice < 0.5f ? REEDS : null;
					case SNOW -> dice < 0.4f ? FROSTED_PINE : null;
					case PLAINS -> dice < 0.06f ? LEAF_TREE : null;
					case WASTES -> dice < 0.12f ? MESA : null;
					case CRIMSON -> dice < 0.7f ? FUNGUS : null;
					case WARPED -> dice < 0.7f ? WARPED_FUNGUS : null;
					case SOUL -> dice < 0.3f ? BONES : null;
					case BASALT -> dice < 0.6f ? COLUMNS : null;
					case CHORUS -> dice < 0.6f ? CHORUS_PLANT : null;
					case CRYSTAL -> dice < 0.5f ? CRYSTALS : null;
					case END -> dice < 0.15f ? CHORUS_PLANT : null;
					case VOID -> dice < 0.12f ? STAR : null;
					case DEEP -> dice < 0.1f ? WAVES : null;
					default -> null;
				};
				if (stamp != null) {
					stamp(cells, out, x, y, stamp, kind);
				}
			}
		}
		for (int i = 0; i < out.length; i++) {
			if (road[i]) {
				out[i] = PATH;
			}
		}
		return out;
	}

	/** Draws a small picture with its middle at a spot, only if all of it lies on the right kind of land. */
	private static void stamp(byte[] cells, int[] out, int middleX, int middleY, Stamp stamp, byte kind) {
		int w = stamp.rows[0].length();
		int h = stamp.rows.length;
		int x0 = middleX - w / 2;
		int y0 = middleY - h / 2;
		for (int[] corner : new int[][]{{x0, y0 + h - 1}, {x0 + w - 1, y0 + h - 1}, {x0 + w / 2, y0}}) {
			if (at(cells, corner[0], corner[1]) != kind) {
				return;
			}
		}
		for (int r = 0; r < h; r++) {
			for (int c = 0; c < w; c++) {
				char key = stamp.rows[r].charAt(c);
				int x = x0 + c, y = y0 + r;
				if (key != '.' && at(cells, x, y) != UNKNOWN) {
					out[y * WIDTH + x] = key == '#' ? DARK : key == 'w' ? BRIGHT : stamp.color;
				}
			}
		}
	}

	private static byte at(byte[] cells, int x, int y) {
		return x < 0 || y < 0 || x >= WIDTH || y >= HEIGHT ? UNKNOWN : cells[y * WIDTH + x];
	}

	private static boolean isSeen(byte[] cells, int x, int y) {
		return at(cells, x, y) != UNKNOWN;
	}

	private static boolean isSea(byte kind) {
		return kind == DEEP || kind == SEA || kind == LAVA || kind == VOID;
	}

	private static boolean near(byte[] cells, int x, int y, int reach) {
		return isLand(at(cells, x - reach, y)) || isLand(at(cells, x + reach, y)) || isLand(at(cells, x, y - reach)) || isLand(at(cells, x, y + reach));
	}

	private static boolean isLand(byte kind) {
		return kind != UNKNOWN && !isSea(kind);
	}

	private static int shade(int color) {
		return 0xFF000000 | (int) ((color >> 16 & 255) * 0.93f) << 16 | (int) ((color >> 8 & 255) * 0.92f) << 8 | (int) ((color & 255) * 0.9f);
	}
}
