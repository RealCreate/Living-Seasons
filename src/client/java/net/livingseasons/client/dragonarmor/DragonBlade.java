package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.IntList;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The look of a tool with the dust of dragons in it, painted over its own picture in pixels of half the size. The head of the
 * tool takes on the colors of the dragons, and out of its edge grow flames, ice, flowers, rays, wisps, waves or splinters,
 * longer with every level. Two dragons share it, one on each edge, and more of them follow each other along the edges. With the
 * scales of the elder dragon it is black, with barbs like wings, and light of all colors flows around it.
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
			return plain >= 1 ? color : ARGB.linearLerp(plain, EssenceLook.elder(at), color);
		}
	}

	private static final int WHITE = 0xFFFFFFFF;
	private static final int BLACK = 0xFF000000;
	private static final int DARK = 0xFF181226;
	private static final float[] LENGTH = {1.5f, 3f, 4.6f};
	private static final float ROOT = Mth.SQRT_OF_TWO;
	private static final int REACH = 8;

	/** Pixels on each side. */
	final int size;
	/** The number of a dye for each pixel, or -1 where nothing is painted. */
	final int[] paint;
	final List<Dye> dyes = new ArrayList<>();
	private final Map<Dye, Integer> numbers = new LinkedHashMap<>();
	private final int[] base;
	private final boolean[] head;
	private final boolean bow;
	private final boolean mirrored;

	/**
	 * @param tool     whether it has a shaft up to its head, unlike a sword
	 * @param bow      whether it has a string on its lower right
	 * @param mirrored whether it points up and to the left, as a spear in the hand does
	 */
	DragonBlade(NativeImage image, int w, DragonEssence essence, boolean tool, boolean bow, boolean mirrored) {
		int scale = Math.max(1, 32 / w);
		this.size = w * scale;
		this.bow = bow;
		this.mirrored = mirrored;
		this.base = new int[size * size];
		this.paint = new int[size * size];
		this.head = new boolean[size * size];
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int px = mirrored ? size - 1 - x : x;
				base[y * size + x] = image.getPixel(px / scale, y / scale);
				paint[y * size + x] = -1;
			}
		}
		List<int[]> heads = new ArrayList<>();
		float low = 1;
		float high = 0;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (isHead(x, y, tool)) {
					head[y * size + x] = true;
					heads.add(new int[]{x, y});
					low = Math.min(low, along(x, y));
					high = Math.max(high, along(x, y));
				}
			}
		}
		if (heads.isEmpty()) {
			return;
		}
		List<DragonKind> kinds = essence.kinds();
		float span = Math.max(0.01f, high - low);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				DragonKind kind = which(kinds, (along(x, y) - low) / span, across(x, y) < 0);
				if (head[y * size + x]) {
					set(x, y, essence.elder() ? elderBody(x, y, low) : body(x, y, kind, essence.level(kind)));
				} else if (!solid(x, y)) {
					grow(x, y, heads, essence, kind, low, span);
				}
			}
		}
		if (essence.elder()) {
			outline();
		}
	}

	private void set(int x, int y, Dye dye) {
		paint[y * size + x] = numbers.computeIfAbsent(dye, d -> {
			dyes.add(d);
			return dyes.size() - 1;
		});
	}

	/** What is painted at a place of the picture as it is in the game, or null. */
	Dye at(int x, int y) {
		int n = number(x, y);
		return n < 0 ? null : dyes.get(n);
	}

	int number(int x, int y) {
		return x < 0 || y < 0 || x >= size || y >= size ? -1 : paint[y * size + (mirrored ? size - 1 - x : x)];
	}

	/** Whether the tool itself has something here, in the picture as it is in the game. */
	boolean covered(int x, int y) {
		return solid(mirrored ? size - 1 - x : x, y);
	}

	void tint(IntList out) {
		for (Dye dye : dyes) {
			out.add(dye.now());
		}
	}

	// --- Where things are ---

	private boolean solid(int x, int y) {
		return x >= 0 && y >= 0 && x < size && y < size && ARGB.alpha(base[y * size + x]) > 25;
	}

	/** 0 at the end of the grip, in the lower left corner, and 1 at the upper right. */
	private float along(int x, int y) {
		return (x + size - y) / (2f * size);
	}

	/** Pixels away from the line between those corners, less than 0 to the upper left. */
	private float across(int x, int y) {
		return (x + 1 - size + y) / ROOT;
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
	private DragonKind which(List<DragonKind> kinds, float t, boolean upper) {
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
			return new Dye(mix(0.2f + 0.24f * level, own, color), 1, 0, true);
		}
		int shade = mix(light(x, y) * 0.55f, mix(0.45f, color, BLACK), mix(0.35f, color, WHITE));
		return new Dye(mix(0.07f + 0.185f * level, own, shade), 1, 0, false);
	}

	private Dye elderBody(int x, int y, float low) {
		float t = along(x, y);
		float off = Math.abs(across(x, y));
		// Marks like arrows, one after the other toward the tip.
		if (!bow && off < 2.2f && t > low + 0.04f && ((int) (t * 2 * size) + (int) (off * 1.42f)) % 7 < 2) {
			return flow(WHITE, 0.45f, t);
		}
		return new Dye(mix(0.5f, DARK, mix(light(x, y), 0xFF100C1A, 0xFF5C5078)), 0.84f, step(t), false);
	}

	private Dye flow(int color, float plain, float t) {
		return new Dye(color, plain, step(t) * 0.45f, true);
	}

	/** Neighbors share their colors, so that there are not too many. */
	private static float step(float t) {
		return Math.round(t * 32) / 32f;
	}

	// --- What grows out of it ---

	private void grow(int x, int y, List<int[]> heads, DragonEssence essence, DragonKind kind, float low, float span) {
		float d = REACH + 1;
		int[] root = null;
		for (int[] p : heads) {
			if (Math.abs(p[0] - x) <= REACH && Math.abs(p[1] - y) <= REACH) {
				float far = Mth.sqrt(Mth.square(p[0] - x) + Mth.square(p[1] - y));
				if (far < d) {
					d = far;
					root = p;
				}
			}
		}
		if (root == null || d > REACH || bow && across(x, y) > across(root[0], root[1]) - 0.3f) {
			return;
		}
		// Shorter at the grip, where a hand is.
		float full = bow ? 1 : Math.min(1, (along(root[0], root[1]) - low) / span * 3 + 0.35f);
		float u = along(x, y) * size * ROOT;
		if (essence.elder()) {
			if (barb(u, d / full)) {
				set(x, y, new Dye(DARK, 1, 0, false));
			}
			return;
		}
		int color = grown(kind, essence.level(kind), u, d / full);
		if (color != 0) {
			set(x, y, new Dye(color, 1, 0, true));
		}
	}

	private static boolean barb(float u, float d) {
		float at = (u - d) / 9.5f;
		return d <= 1.2f + (Mth.floor(at) % 2 != 0 ? 8.5f : 5.5f) * Math.max(0, 1 - Math.abs(Mth.frac(at) - 0.55f) * 2.5f);
	}

	/** The light around everything that belongs to the elder dragon. */
	private void outline() {
		List<int[]> rim = new ArrayList<>();
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (paint[y * size + x] >= 0 && !(full(x - 1, y) && full(x + 1, y) && full(x, y - 1) && full(x, y + 1))) {
					rim.add(new int[]{x, y});
				}
			}
		}
		for (int[] p : rim) {
			set(p[0], p[1], flow(WHITE, 0.12f, along(p[0], p[1])));
		}
	}

	private boolean full(int x, int y) {
		return solid(x, y) || x >= 0 && y >= 0 && x < size && y < size && paint[y * size + x] >= 0;
	}

	/** Always the same number from 0 to 1 for the same two. */
	private static float chance(int a, int b) {
		int h = a * 374761393 + b * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536f;
	}

	/** The color of a pixel that is d away from the edge at the place u along it, or 0. */
	private static int grown(DragonKind kind, int level, float u, float d) {
		float most = LENGTH[Math.clamp(level, 1, 3) - 1];
		int color = EssenceLook.color(kind);
		switch (kind) {
			case EMBER -> {
				float at = (u - d * 0.9f) / 6.5f;
				float h = most * 1.15f * (1 - Math.abs(2 * Mth.frac(at) - 1)) * (Mth.floor(at) % 2 != 0 ? 1 : 0.72f) + 0.5f;
				return d > h ? 0 : d > h * 0.55f ? mix(0.75f, color, 0xFFFFE25A) : color;
			}
			case FROST -> {
				float at = (u - d * 0.35f) / 6;
				float f = Mth.frac(at);
				float h = most * (Mth.floor(at) % 2 != 0 ? 1.25f : 0.7f) * (1 - Math.abs(2 * f - 1) * 1.15f) + 0.3f;
				return d > h ? 0 : f < 0.5f ? mix(0.75f, color, WHITE) : mix(0.12f, color, 0xFF143C8C);
			}
			case BLOOM -> {
				float f = Math.abs(2 * Mth.frac(u / 6) - 1);
				boolean leaf = Mth.floor(u / 6) % 2 == 0;
				float h = most * 0.8f * Mth.sqrt(Math.max(0, 1 - f * f * 1.1f)) + 0.3f;
				if (d > h) {
					return 0;
				}
				if (leaf) {
					return f < 0.2f ? 0xFF458339 : 0xFF56AA46;
				}
				return level > 1 && Math.abs(d - h * 0.5f) < 0.8f && f < 0.35f ? 0xFFFFE050 : d > h - 1 ? mix(0.3f, color, WHITE) : color;
			}
			case SUN -> {
				float f = Mth.frac(u / 5);
				float h = most * (Mth.floor(u / 5) % 2 != 0 ? 1.1f : 0.7f);
				return d <= 1 ? color : d <= h && f > 0.25f && f < 0.7f ? mix(0.45f, color, WHITE) : 0;
			}
			case SOUL -> {
				if (d <= (level > 2 ? 1.9f : 0.9f)) {
					return color;
				}
				float sway = Mth.sin(u * 0.55f) * 1.1f + 0.6f;
				for (int i = 0; i < level; i++) {
					if (Math.abs(d - (2.2f + i * 1.7f + sway * (0.5f + 0.3f * i))) < 0.55f && Mth.frac(u / 9 + i * 0.37f) < 0.62f) {
						return mix(0.55f - 0.2f * i, color, WHITE);
					}
				}
				return 0;
			}
			case TIDE -> {
				float h = most * 0.95f * (0.5f + 0.5f * Mth.sin(Mth.TWO_PI * (u - d * 1.3f) / 7.5f)) + 0.6f;
				return d > h ? 0 : d > h - 1.1f && level > 1 ? mix(0.8f, color, WHITE) : color;
			}
			case VOID -> {
				if (d <= 0.9f) {
					return color;
				}
				int i = Mth.floor(u / 3);
				int j = Mth.floor(d / 2.2f);
				return d <= most * 1.25f && chance(i + 3, j) < 0.62f - 0.1f * j && Mth.frac(u / 3) < 0.72f && Mth.frac(d / 2.2f) > 0.25f ? mix(0.35f * chance(i, j + 9), color, WHITE) : 0;
			}
		}
		return 0;
	}
}
