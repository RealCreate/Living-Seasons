package net.livingseasons.client.deeds;

import net.livingseasons.config.SeasonsConfig;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Hangs pop-ups right below each other, the newest at the bottom, and moves them up when one above is gone. Minecraft
 * multiplies the slot of a pop-up by its own height, which leaves a wide gap above every pop-up taller than its own.
 */
public final class ToastStack {
	/** In GUI pixels per millisecond. */
	private static final float SPEED = 0.2f;

	private static final Map<Toast, Float> PLACES = new WeakHashMap<>();
	private static long last;
	private static int bottom;

	private ToastStack() {
	}

	/** Called once per frame, with every pop-up on screen in the order in which they came. */
	public static void arrange(List<Toast> toasts) {
		long now = Util.getMillis();
		float step = (now - last) * SPEED;
		last = now;
		PLACES.keySet().retainAll(toasts);
		float y = 0;
		for (Toast toast : toasts) {
			float target = y;
			PLACES.compute(toast, (t, at) -> at == null ? target : Math.max(target, at - step));
			y += toast.height();
		}
		bottom = (int) y;
	}

	/** Where the last pop-up ends, 0 without any. */
	public static int bottom() {
		return bottom;
	}

	public static float y(Toast toast, float original) {
		return SeasonsConfig.INSTANCE.advancementStyle ? PLACES.getOrDefault(toast, original) : original;
	}
}
