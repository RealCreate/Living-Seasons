package net.livingseasons.client.dragonarmor;

import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

import java.util.List;

/** The colors that the scales and the dust of dragons give to gear. */
public final class EssenceLook {
	/** The deep colors that flow over the elder dragon. */
	private static final int[] WHEEL = {0xFFFF3C08, 0xFFFF9A10, 0xFF0CC2A4, 0xFF46B4FF, 0xFF1450FF, 0xFF7A1EF0, 0xFFD82A86};

	private EssenceLook() {
	}

	public static int color(DragonKind kind) {
		return 0xFF000000 | kind.color;
	}

	/** A color of the elder dragon. They flow with time, and at 1 they are around once. */
	public static int elder(float at) {
		float t = at * WHEEL.length + Util.getMillis() % 7000 / 1000f;
		int i = (int) Math.floor(t);
		return ARGB.linearLerp(t - i, WHEEL[Math.floorMod(i, WHEEL.length)], WHEEL[Math.floorMod(i + 1, WHEEL.length)]);
	}

	/** The color of the scales on a plate of armor, or 0 for those of the Ender Dragon, which stay between those of one or two kinds. */
	static int plate(DragonEssence essence, int i) {
		if (essence.elder()) {
			return ARGB.linearLerp(0.07f, 0xFF302C3C, color(DragonKind.of(Math.floorMod(i, DragonKind.values().length))));
		}
		List<DragonKind> kinds = essence.kinds();
		int at = Math.floorMod(i, cycle(essence));
		// A little darker than the dragon itself, so that it looks like armor.
		return at >= kinds.size() ? 0 : ARGB.linearLerp(0.22f, color(kinds.get(at)), 0xFF1C1428);
	}

	/** After how many plates the colors start over. */
	static int cycle(DragonEssence essence) {
		return essence.size() < 3 ? essence.size() + 1 : essence.size();
	}

	/** The color of the light between the scales, or 0 for that of the Ender Dragon. */
	static int seam(DragonEssence essence, int i) {
		if (essence.elder()) {
			return elder(i * 0.13f);
		}
		List<DragonKind> kinds = essence.kinds();
		return kinds.isEmpty() ? 0 : color(kinds.get(Math.floorMod(i, kinds.size())));
	}
}
