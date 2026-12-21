package net.livingseasons.client.hud;

import net.livingseasons.net.BodyTemperaturePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

/**
 * A small thermometer next to the hotbar: the bar fills up (warm) or down (cold) from the middle,
 * and a white tick shows where your temperature is heading. Hot screens get a faint orange haze.
 */
public final class TemperatureHud {
	private TemperatureHud() {
	}

	private static float body;
	private static float target;
	private static float shown;
	private static long lastUpdate = -1;

	private static final int COLD = 0xFF3D8BFF;
	private static final int COOL = 0xFF9BD3FF;
	private static final int OK = 0xFF7BD66B;
	private static final int WARM = 0xFFFFB648;
	private static final int HOT = 0xFFFF4A2E;

	public static void onSync(BodyTemperaturePayload payload) {
		body = payload.body();
		target = payload.target();
		Minecraft mc = Minecraft.getInstance();
		lastUpdate = mc.level != null ? mc.level.getGameTime() : 0;
	}

	public static void reset() {
		lastUpdate = -1;
		shown = 0f;
	}

	private static boolean visible(Minecraft mc) {
		if (lastUpdate < 0 || mc.player == null || mc.level == null) {
			return false;
		}
		if (mc.player.isCreative() || mc.player.isSpectator()) {
			return false;
		}
		return mc.level.getGameTime() - lastUpdate < 60;
	}

	public static int color(float t) {
		if (t <= -0.6f) {
			return ARGB.srgbLerp(Math.clamp((-t - 0.6f) / 0.4f, 0f, 1f), COOL, COLD);
		}
		if (t < -0.2f) {
			return ARGB.srgbLerp((-t - 0.2f) / 0.4f, OK, COOL);
		}
		if (t <= 0.2f) {
			return OK;
		}
		if (t < 0.6f) {
			return ARGB.srgbLerp((t - 0.2f) / 0.4f, OK, WARM);
		}
		return ARGB.srgbLerp(Math.clamp((t - 0.6f) / 0.4f, 0f, 1f), WARM, HOT);
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (!visible(mc)) {
			return;
		}
		shown += (body - shown) * 0.2f;

		int w = g.guiWidth();
		int h = g.guiHeight();

		// Heat haze.
		if (shown > 0.55f) {
			int alpha = (int) (Math.clamp((shown - 0.55f) / 0.45f, 0f, 1f) * 60f);
			g.fill(0, 0, w, h, ARGB.color(alpha, 255, 120, 30));
		}

		int x = w / 2 + 91 + 6;
		int top = h - 22;
		int height = 22;
		int mid = top + height / 2;

		// Frame and empty tube.
		g.fill(x - 1, top - 1, x + 6, top + height + 1, 0xC0000000);
		g.fill(x, top, x + 5, top + height, 0xFF2A2A2A);
		// Comfort band.
		int band = (int) (0.35f * height / 2f);
		g.fill(x, mid - band, x + 5, mid + band, 0xFF3A3A3A);

		int fill = Math.round(Math.clamp(shown, -1f, 1f) * height / 2f);
		int col = color(shown);
		if (Math.abs(shown) >= 0.6f && (mc.level.getGameTime() / 8) % 2 == 0) {
			col = ARGB.srgbLerp(0.35f, col, 0xFFFFFFFF); // pulse when it's dangerous
		}
		if (fill > 0) {
			g.fill(x, mid - fill, x + 5, mid, col);
		} else if (fill < 0) {
			g.fill(x, mid, x + 5, mid - fill, col);
		} else {
			g.fill(x, mid - 1, x + 5, mid + 1, col);
		}
		// Middle line and "heading to" tick.
		g.fill(x - 1, mid, x + 6, mid + 1, 0x80FFFFFF);
		int ty = mid - Math.round(Math.clamp(target, -1f, 1f) * height / 2f);
		g.fill(x + 6, ty - 1, x + 8, ty + 1, 0xFFFFFFFF);
	}
}
