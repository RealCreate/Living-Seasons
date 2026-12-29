package net.livingseasons.people;

import net.minecraft.util.RandomSource;

/** How someone looks, packed into a number. Children take after their parents. */
public final class Looks {
	/** From fair to dark. */
	public static final int SKINS = 5;
	/** Blond, ginger, light brown, brown, dark brown, black. The older ones turn gray, see {@link #hair}. */
	public static final int HAIRS = 7;
	public static final int CLOTHS = 12;

	private Looks() {
	}

	static int of(int skin, int hair, int style, RandomSource random) {
		return skin | hair << 3 | style << 6 | random.nextInt(CLOTHS) << 9 | random.nextInt(8) << 13 | random.nextInt(100) << 16;
	}

	static int child(int mother, int father, int style, RandomSource random) {
		return of(skin(random.nextBoolean() ? mother : father), (random.nextBoolean() ? mother : father) >> 3 & 7, style, random);
	}

	public static int skin(int look) {
		return Math.min(look & 7, SKINS - 1);
	}

	/** 6 is gray. */
	public static int hair(int look, boolean baby) {
		return !baby && (look >> 16) % 100 < 14 ? 6 : Math.min(look >> 3 & 7, HAIRS - 1);
	}

	/** 0 to 7: how the hair is worn, and for men also the beard. */
	public static int style(int look) {
		return look >> 6 & 7;
	}

	public static int cloth(int look) {
		return Math.floorMod(look >> 9 & 15, CLOTHS);
	}

	/** Two bits for the eyes, one for freckles. */
	public static int face(int look) {
		return look >> 13 & 7;
	}
}
