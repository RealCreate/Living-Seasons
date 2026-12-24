package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.IntList;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The look of a tool with the dust of dragons in it, painted over its own picture in pixels of half the size. The head of the
 * tool keeps its shape and takes on the colors of the dragons, with small spikes or flowers on its edge, and around it burn the
 * flames of the dragon, higher with every level. Two dragons share it, one on each edge, and more of them follow each other along
 * the edges. With the scales of the elder dragon it is black and burns with dark flames, and light of all colors flows around both.
 * <p>
 * It is worked out from the picture alone, so it fits any tool that points up and to the right, also from other mods.
 */
final class DragonBlade {
	/**
	 * A color on the tool.
	 *
	 * @param color what it is, or what is mixed into the light of the elder dragon
	 * @param plain how much of that there is, 1 if it does not flow
	 * @param at    where in the flow it is
	 * @param lit   whether it shines in the dark
	 */
	record Dye(int color, float plain, float at, boolean lit) {
		int now() {
			return plain >= 1 ? color : ARGB.color(ARGB.alpha(color), ARGB.linearLerp(plain, EssenceLook.elder(at), color));
		}
	}

	/**
	 * How the flames of a dragon look.
	 *
	 * @param outer what color they have at their ends, and so on
	 * @param wide  how far their tongues are apart.
	 * @param lean  how much they bend to the tip
	 * @param sharp how pointed the tongues are
	 * @param low   how high they are between the tongues, up to 1
	 */
	private record Fire(int outer, int middle, int inner, float wide, float lean, float sharp, float low) {
		static Fire of(DragonKind kind) {
			return switch (kind) {
				case VOID -> new Fire(0x5A18B8, 0x9A3CFF, 0xE4C0FF, 5, 1.2f, 1, 0.3f);
				case EMBER -> new Fire(0xE03208, 0xFF7A1C, 0xFFE05A, 8, 1.5f, 1.15f, 0.28f);
				case FROST -> new Fire(0x2F6FE0, 0x7FD8FF, 0xF0FCFF, 5, 0.8f, 1.4f, 0.22f);
				case BLOOM -> new Fire(0xC0307E, 0xFF6FB0, 0xFFD8EC, 8, 1.1f, 0.6f, 0.3f);
				case SUN -> new Fire(0xF08A10, 0xFFC83C, 0xFFF8C8, 5, 0.9f, 1.5f, 0.35f);
				case SOUL -> new Fire(0x0F8F88, 0x34E0C0, 0xD8FFF4, 8, 2.1f, 1.7f, 0.2f);
				case TIDE -> new Fire(0x1450D0, 0x2A9CFF, 0xBFEAFF, 8, 1.5f, 0.6f, 0.22f);
			};
		}
	}

	/** The colors and where they are. The number is that of a dye, or -1 where nothing is painted. */
	final class Paint {
		final int[] pixels = new int[size * size];
		final List<Dye> dyes = new ArrayList<>();
		private final Map<Dye, Integer> numbers = new HashMap<>();

		private Paint() {
			Arrays.fill(pixels, -1);
		}

		private void set(int x, int y, Dye dye) {
			pixels[y * size + x] = numbers.computeIfAbsent(dye, d -> {
				dyes.add(d);
				return dyes.size() - 1;
			});
		}

		/** In the picture as it is in the game. */
		int number(int x, int y) {
			return x < 0 || y < 0 || x >= size || y >= size ? -1 : pixels[y * size + (mirrored ? size - 1 - x : x)];
		}

		void tint(IntList out) {
			for (Dye dye : dyes) {
				out.add(dye.now());
			}
		}
	}

	/** How many pictures the flames have until they start over, and how long one is seen, in milliseconds. */
	static final int FRAMES = 12;
	static final int FRAME_TIME = 90;

	private static final int WHITE = 0xFFFFFFFF;
	private static final int BLACK = 0xFF000000;
	private static final int DARK = 0xFF120A20;
	private static final int[] ALPHA = {200, 232, 250};
	private static final float[] SPIKES = {1.1f, 1.7f, 2.3f};
	private static final float[] FLAMES = {3.4f, 5.4f, 7.4f};
	private static final float ELDER_FLAMES = 7.6f;
	/** A small piece of each kind: ember, crystal, blossom and so on. 1 is its color, 2 is lighter and 3 darker. */
	private static final String[][] PIECES = piecesOfAll();
	private static final String[] ELDER_PIECE = {"01", "121", "121", "01"};
	private static final float ROOT = Mth.SQRT_OF_TWO;

	private static String[][] piecesOfAll() {
		String[][] all = new String[DragonKind.values().length][];
		for (DragonKind kind : DragonKind.values()) {
			all[kind.ordinal()] = switch (kind) {
				case VOID -> new String[]{"211", "113", "133"};
				case EMBER -> new String[]{"01", "121", "323", "03"};
				case FROST -> new String[]{"02", "021", "213", "013", "03"};
				case BLOOM -> new String[]{"101", "121", "303"};
				case SUN -> new String[]{"01", "121", "01"};
				case SOUL -> new String[]{"001", "011", "121", "11"};
				case TIDE -> new String[]{"01", "121", "113", "03"};
			};
		}
		return all;
	}

	/** Pixels on each side, with the room for the flames. */
	final int size;
	/** How many of them are around the picture of the tool. */
	final int room;
	/** The tool itself. */
	final Paint body;
	/** Pixels on each side of the tool, and how many of them make one of a usual tool, which has 32. */
	private final int inner;
	private final float unit;
	private final int[] base;
	private final boolean[] head;
	/** How far a pixel is from the head, and how high the flames are there, up to 1. */
	private final float[] away;
	private final float[] high;
	private final DragonEssence essence;
	private final float low;
	private final float span;
	private final boolean bow;
	private final boolean mirrored;

	/**
	 * @param tool     whether it has a shaft up to its head, unlike a sword
	 * @param bow      whether it has a string on its lower right
	 * @param mirrored whether it points up and to the left, as a spear in the hand does
	 */
	DragonBlade(NativeImage image, int w, DragonEssence essence, boolean tool, boolean bow, boolean mirrored) {
		int scale = Math.max(1, 32 / w);
		this.inner = w * scale;
		this.unit = inner / 32f;
		this.room = Mth.ceil(8 * unit);
		this.size = inner + 2 * room;
		this.bow = bow;
		this.mirrored = mirrored;
		this.essence = essence;
		this.base = new int[size * size];
		this.head = new boolean[size * size];
		this.away = new float[size * size];
		this.high = new float[size * size];
		this.body = new Paint();
		for (int y = 0; y < inner; y++) {
			for (int x = 0; x < inner; x++) {
				int px = mirrored ? inner - 1 - x : x;
				base[(y + room) * size + x + room] = image.getPixel(px / scale, y / scale);
			}
		}
		List<int[]> edge = new ArrayList<>();
		float low = 1;
		float top = 0;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (isHead(x, y, tool)) {
					head[y * size + x] = true;
					low = Math.min(low, along(x, y));
					top = Math.max(top, along(x, y));
					if (isEdge(x, y)) {
						edge.add(new int[]{x, y});
					}
				}
			}
		}
		this.low = low;
		this.span = Math.max(0.01f, top - low);
		Arrays.fill(away, Float.MAX_VALUE);
		if (edge.isEmpty()) {
			return;
		}
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				DragonKind kind = which(x, y);
				if (head[y * size + x]) {
					body.set(x, y, essence.elder() ? elderBody(x, y) : body(x, y, kind, essence.level(kind)));
				} else if (!solid(x, y)) {
					measure(x, y, edge, tool);
					int color = essence.elder() ? 0 : spike(kind, essence.level(kind), u(x, y), away[y * size + x] / high[y * size + x]);
					if (color != 0) {
						body.set(x, y, new Dye(color, 1, 0, true));
					}
				}
			}
		}
	}

	private void measure(int x, int y, List<int[]> edge, boolean tool) {
		int far = Integer.MAX_VALUE;
		int[] root = edge.getFirst();
		for (int[] p : edge) {
			int d = Mth.square(p[0] - x) + Mth.square(p[1] - y);
			if (d < far) {
				far = d;
				root = p;
			}
		}
		if (bow && across(x, y) > across(root[0], root[1]) - 0.3f) {
			return;
		}
		float d = Mth.sqrt(far) / unit;
		away[y * size + x] = d;
		float t = (along(root[0], root[1]) - low) / span;
		// Lower at the grip, where a hand is, and with a point at the tip.
		float full = bow ? 1 : Math.min(1, t * 2.5f + 0.3f);
		if (!bow && !tool && t > 0.8f) {
			full *= (1 + 1.75f * (t - 0.8f)) * (1 - 0.6f * Math.min(1, Math.abs(across(x, y)) / unit / (d + 2)));
		}
		high[y * size + x] = full;
	}

	/** Whether the tool itself has something here, in the picture as it is in the game. */
	boolean covered(int x, int y) {
		return solid(mirrored ? size - 1 - x : x, y);
	}

	// --- Where things are ---

	private boolean solid(int x, int y) {
		return x >= 0 && y >= 0 && x < size && y < size && ARGB.alpha(base[y * size + x]) > 25;
	}

	/** 0 at the end of the grip, in the lower left corner, and 1 at the upper right. */
	private float along(int x, int y) {
		return (x - room + inner - (y - room)) / (2f * inner);
	}

	/** Pixels away from the line between those corners, less than 0 to the upper left. */
	private float across(int x, int y) {
		return (x - room + 1 - inner + y - room) / ROOT;
	}

	/** Pixels from the end of the grip, as many as on a usual tool. */
	private float u(int x, int y) {
		return along(x, y) * 32 * ROOT;
	}

	private boolean isHead(int x, int y, boolean tool) {
		if (!solid(x, y)) {
			return false;
		}
		float t = along(x, y);
		if (bow) {
			// The limbs, but not the string, the metal and the grip.
			int c = base[y * size + x];
			int most = Math.max(ARGB.red(c), Math.max(ARGB.green(c), ARGB.blue(c)));
			int least = Math.min(ARGB.red(c), Math.min(ARGB.green(c), ARGB.blue(c)));
			return most - least > 24 && across(x, y) < -1;
		}
		if (mirrored) {
			return t > 0.72f;
		}
		return tool ? t > 0.5f && (Math.abs(across(x, y)) > 2.6f || Math.max(width(x, y), Math.max(width(x + 1, y), width(x - 1, y))) > 6) : t > 0.36f;
	}

	/** How many pixels there are next to each other across the tool. */
	private int width(int x, int y) {
		if (!solid(x, y)) {
			return 0;
		}
		int n = 1;
		for (int way = -1; way <= 1; way += 2) {
			for (int i = way; solid(x + i, y + i); i += way) {
				n++;
			}
		}
		return n;
	}

	/** One edge has the first kind, the third and so on, the other edge the rest. A bow has only one. */
	private DragonKind which(int x, int y) {
		List<DragonKind> kinds = essence.kinds();
		float t = (along(x, y) - low) / span;
		boolean upper = across(x, y) < 0;
		if (kinds.size() == 1) {
			return kinds.getFirst();
		}
		if (bow) {
			return kinds.get(Math.clamp((int) (t * kinds.size()), 0, kinds.size() - 1));
		}
		int mine = (kinds.size() + (upper ? 1 : 0)) / 2;
		return kinds.get(Math.clamp((int) (t * mine), 0, mine - 1) * 2 + (upper ? 0 : 1));
	}

	private boolean isEdge(int x, int y) {
		return !solid(x - 1, y) || !solid(x + 1, y) || !solid(x, y - 1) || !solid(x, y + 1) || !solid(x - 1, y - 1) || !solid(x + 1, y + 1) || !solid(x - 1, y + 1) || !solid(x + 1, y - 1);
	}

	// --- The tool itself ---

	private float light(int x, int y) {
		int c = base[y * size + x];
		return (ARGB.red(c) * 0.3f + ARGB.green(c) * 0.6f + ARGB.blue(c) * 0.1f) / 255f;
	}

	private static int mix(float t, int a, int b) {
		return ARGB.linearLerp(t, a | BLACK, b | BLACK);
	}

	private Dye body(int x, int y, DragonKind kind, int level) {
		int color = EssenceLook.color(kind);
		int own = base[y * size + x];
		if (isEdge(x, y)) {
			// Dark, so that the tool stands out from its flames.
			return new Dye(mix(0.3f + 0.15f * level, own, mix(0.62f, color, BLACK)), 1, 0, false);
		}
		int shade = mix(light(x, y) * 0.95f, mix(0.3f, color, BLACK), mix(0.7f, color, WHITE));
		return new Dye(mix(0.07f + 0.185f * level, own, shade), 1, 0, false);
	}

	private Dye elderBody(int x, int y) {
		float t = along(x, y);
		if (isEdge(x, y)) {
			return flow(WHITE, 0.35f, t);
		}
		float off = Math.abs(across(x, y)) / unit;
		// Marks like arrows, one after the other toward the tip.
		if (!bow && off < 2.2f && t > low + 0.04f && ((int) (t * 64) + (int) (off * 1.42f)) % 7 < 2) {
			return flow(WHITE, 0.45f, t);
		}
		return new Dye(mix(light(x, y), 0xFF100C1A, 0xFF5C5078), 0.82f, step(t), false);
	}

	private static Dye flow(int color, float plain, float t) {
		return new Dye(color, plain, step(t) * 0.45f, true);
	}

	/** Neighbors share their colors, so that there are not too many. */
	private static float step(float t) {
		return Math.round(t * 32) / 32f;
	}

	/** The color of a small spike, flower or leaf that is d away from the edge at the place u along it, or 0. */
	private static int spike(DragonKind kind, int level, float u, float d) {
		float most = SPIKES[Math.clamp(level, 1, 3) - 1];
		if (d > most * 1.5f) {
			return 0;
		}
		int color = EssenceLook.color(kind);
		float wide = switch (kind) {
			case EMBER, VOID -> 5;
			case SOUL -> 7;
			default -> 6;
		};
		float f = Math.abs(2 * Mth.frac(u / wide) - 1);
		if (kind == DragonKind.BLOOM) {
			if (d > most * Mth.sqrt(Math.max(0, 1 - f * f * 1.6f))) {
				return 0;
			}
			return Mth.floor(u / wide) % 2 != 0 ? 0xFF56AA46 : f < 0.25f && d < 1.2f ? 0xFFFFE050 : color;
		}
		return d > most * (1 - f) * 1.5f ? 0 : mix(0.45f, color, WHITE);
	}

	// --- The flames around it ---

	/** One of the {@link #FRAMES} pictures of the flames. They run along the edge to the tip. */
	Paint flames(int frame) {
		Paint out = new Paint();
		float time = (float) frame / FRAMES;
		boolean[] dark = new boolean[size * size];
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int i = y * size + x;
				if (away[i] > 16 || body.pixels[i] >= 0) {
					continue;
				}
				if (essence.elder()) {
					dark[i] = flame(DragonKind.EMBER, ELDER_FLAMES * high[i], u(x, y), away[i], time) >= 0;
					continue;
				}
				DragonKind kind = which(x, y);
				int part = flame(kind, FLAMES[Math.clamp(essence.level(kind), 1, 3) - 1] * high[i], u(x, y), away[i], time);
				if (part >= 0) {
					Fire fire = Fire.of(kind);
					out.set(x, y, new Dye(ARGB.color(ALPHA[part], part == 0 ? fire.outer : part == 1 ? fire.middle : fire.inner), 1, 0, true));
				}
			}
		}
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (dark[y * size + x]) {
					boolean inside = full(dark, x - 1, y) && full(dark, x + 1, y) && full(dark, x, y - 1) && full(dark, x, y + 1);
					out.set(x, y, inside ? new Dye(ARGB.color(225, DARK), 1, 0, false) : flow(ARGB.color(235, 0), 0.05f, along(x, y)));
				}
			}
		}
		pieces(out, time);
		return out;
	}

	/** Small pieces that float beside the edges and bob up and down, more with every level. */
	private void pieces(Paint out, float time) {
		float[] places = {0.42f, 0.7f, 0.92f, 0.3f};
		for (int i = 0; i < places.length; i++) {
			boolean upper = i % 2 == 0;
			float t = low + span * places[i];
			int px = -1;
			int py = 0;
			float best = 0.08f;
			for (int y = 2; y < size - 2; y++) {
				for (int x = 2; x < size - 2; x++) {
					float off = Math.abs(along(x, y) - t) + Math.abs(away[y * size + x] - 6) * 0.04f;
					if (across(x, y) < 0 == upper && off < best) {
						best = off;
						px = x;
						py = y;
					}
				}
			}
			if (px < 0) {
				continue;
			}
			DragonKind kind = which(px, py);
			if (!essence.elder() && i >= essence.level(kind) + 1) {
				continue;
			}
			int bob = Math.round(Mth.sin(Mth.TWO_PI * (time + i * 0.37f)) * 1.2f * unit);
			String[] shape = essence.elder() ? ELDER_PIECE : PIECES[kind.ordinal()];
			for (int sy = 0; sy < shape.length; sy++) {
				for (int sx = 0; sx < shape[sy].length(); sx++) {
					int part = shape[sy].charAt(sx) - '1';
					int x = px + sx - 1 + bob;
					int y = py + sy - 1 - bob;
					if (part < 0 || x < 0 || y < 0 || x >= size || y >= size || solid(x, y) || body.pixels[y * size + x] >= 0) {
						continue;
					}
					int color = EssenceLook.color(kind);
					out.set(x, y, essence.elder() ? flow(WHITE, part == 1 ? 0.7f : 0.1f, along(px, py))
						: new Dye(part == 0 ? color : part == 1 ? mix(0.65f, color, WHITE) : mix(0.4f, color, BLACK), 1, 0, true));
				}
			}
		}
	}

	private boolean full(boolean[] dark, int x, int y) {
		return x >= 0 && y >= 0 && x < size && y < size && (dark[y * size + x] || solid(x, y));
	}

	/** 0 at the end of a flame, 1 in its middle, 2 at the tool and -1 where there is none. */
	private static int flame(DragonKind kind, float most, float u, float d, float time) {
		Fire fire = Fire.of(kind);
		float at = (u - d * fire.lean) / fire.wide - 2 * time;
		float tongue = (float) Math.pow(1 - Math.abs(2 * Mth.frac(at) - 1), fire.sharp);
		float h = (Mth.floor(at) % 2 == 0 ? 1 : 0.62f) * (fire.low + (1 - fire.low) * tongue) * most;
		if (d > h) {
			return -1;
		}
		if (kind == DragonKind.VOID && d > h * 0.55f && chance(Math.floorMod(Mth.floor(u / 2 - 5 * time), 5), Mth.floor(d / 2)) < 0.45f) {
			return -1;
		}
		return d > h * 0.7f && d > 1.3f || d > most * 0.62f ? 0 : d > 1.5f || d > h * 0.6f ? 1 : 2;
	}

	/** Always the same number from 0 to 1 for the same two. */
	private static float chance(int a, int b) {
		int h = a * 374761393 + b * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536f;
	}
}
