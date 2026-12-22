package net.livingseasons.season;

import net.livingseasons.config.SeasonsConfig;
import net.minecraft.util.Mth;

/**
 * The shared season state and all the climate math.
 *
 * On a server it is written by the server tick. On a client connected to a remote server it is written
 * by the sync packet. In singleplayer both write the same values, so one static holder is enough.
 * Everything here is cheap arithmetic so it can be called from block colors, biome temperature and
 * the surface simulation without any lookups.
 */
public final class SeasonClock {
	private SeasonClock() {
	}

	/** Ticks into the current year. */
	private static volatile long yearTicks = 0;
	/** Wind direction in radians (0 = blowing toward +X / east) and strength 0..1. */
	private static volatile float windAngle = 0f;
	private static volatile float windStrength = 0.3f;
	/** True during strong storms (thunder or very strong wind while it precipitates). */
	private static volatile boolean stormy = false;
	/** Set on the client when a sync packet has arrived, so clients without the mod on the server stay vanilla. */
	private static volatile boolean active = false;

	public static final long TICKS_PER_DAY = 24000L;

	public static long yearLength() {
		return SeasonsConfig.INSTANCE.daysPerSeason * TICKS_PER_DAY * 4L;
	}

	public static void set(long ticks, float angle, float strength, boolean storm) {
		long len = yearLength();
		yearTicks = Math.floorMod(ticks, len);
		windAngle = angle;
		windStrength = strength;
		stormy = storm;
		active = true;
	}

	public static void setActive(boolean value) {
		active = value;
	}

	public static boolean isActive() {
		return active;
	}

	public static long yearTicks() {
		return yearTicks;
	}

	/** Position in the year, 0..1. Spring 0-0.25, summer 0.25-0.5, fall 0.5-0.75, winter 0.75-1. */
	public static float phase() {
		return (float) ((double) yearTicks / (double) yearLength());
	}

	public static Season season() {
		return Season.values()[Math.min(3, (int) (phase() * 4f))];
	}

	/** 0..1 progress through the current season. */
	public static float seasonProgress() {
		float p = phase() * 4f;
		return p - (float) Math.floor(p);
	}

	public static int dayOfSeason() {
		long seasonLen = yearLength() / 4L;
		return (int) ((yearTicks % seasonLen) / TICKS_PER_DAY) + 1;
	}

	public static float windAngle() {
		return windAngle;
	}

	public static float windStrength() {
		return windStrength;
	}

	public static float windX() {
		return Mth.cos(windAngle);
	}

	public static float windZ() {
		return Mth.sin(windAngle);
	}

	public static boolean stormy() {
		return stormy;
	}

	/** Year keyframes for the temperature shift: phase, offset. Spring melts, summer is warm, fall cools, winter is cold. */
	private static final float[] KEY_PHASE = {0f, 0.25f, 0.375f, 0.5f, 0.75f, 0.875f, 1f};
	private static final float[] KEY_OFFSET = {-0.55f, 0.05f, 0.15f, 0.05f, -0.75f, -1.0f, -0.55f};

	/**
	 * Seasonal temperature shift for temperate climates, smoothly interpolated between keyframes.
	 * Warmest in mid summer (+0.15), coldest in mid winter (-1.0). Plains (0.8) get snow from the
	 * last days of fall until early spring; mountains much longer.
	 */
	public static float rawOffset() {
		if (!active) {
			return 0f;
		}
		float p = phase();
		for (int i = 1; i < KEY_PHASE.length; i++) {
			if (p <= KEY_PHASE[i]) {
				float t = (p - KEY_PHASE[i - 1]) / (KEY_PHASE[i] - KEY_PHASE[i - 1]);
				t = t * t * (3f - 2f * t);
				return KEY_OFFSET[i - 1] + (KEY_OFFSET[i] - KEY_OFFSET[i - 1]) * t;
			}
		}
		return KEY_OFFSET[KEY_OFFSET.length - 1];
	}

	/**
	 * Extra cooling with height, on top of vanilla's (very weak) height cooling. Living Worlds
	 * mountains reach about y 350, so the cooling eases off higher up: hills still get long
	 * winters, mid slopes keep snow most of the year, and only the highest peaks stay white all summer.
	 */
	public static float altitudeChill(int y, int seaLevel) {
		int above = y - (seaLevel + 8);
		if (above <= 0) {
			return 0f;
		}
		return above <= 120 ? above * 0.0035f : 0.42f + (above - 120) * 0.0024f;
	}

	/** The temperature offset applied to a biome's temperature at a position. */
	public static float temperatureOffset(float baseTemperature, int y, int seaLevel) {
		if (!active) {
			return 0f;
		}
		float offset = rawOffset();
		if (baseTemperature >= 0.9f) {
			// Tropical biomes barely have seasons.
			offset *= 0.3f;
		} else if (baseTemperature < 0.3f) {
			// Already-cold biomes never warm up enough to lose their snow.
			offset = Math.min(offset, 0.05f);
		}
		return offset - altitudeChill(y, seaLevel);
	}

	/** How cold it is for plants at a height: 0 in mid summer at sea level, ~1 in deep winter. */
	public static float coldness(int y, int seaLevel) {
		return -rawOffset() + altitudeChill(y, seaLevel);
	}

	/** True from mid summer to mid winter: leaves are coloring and falling. */
	public static boolean coolingHalf() {
		float p = phase();
		return p >= 0.375f && p < 0.875f;
	}

	/**
	 * Leaf color stage: 0 = green, 0.33 = yellow, 0.66 = orange, 1 = red, above ~1.05 = bare.
	 * Returns -1 for "green, fresh spring leaves" and 2 for bare in the warming half.
	 */
	public static float leafStage(int y, int seaLevel, float jitter) {
		float c = coldness(y, seaLevel) + jitter;
		if (coolingHalf()) {
			return Math.max(0f, c / 0.75f);
		}
		// Warming half: bare until it is mild enough to bud.
		return c > 0.45f ? 2f : -1f;
	}

	public static boolean leafBare(int y, int seaLevel, float jitter) {
		return leafStage(y, seaLevel, jitter) > 1.05f;
	}

	/** 0..1 how dried out grass is in summer heat. */
	public static float summerDryness() {
		if (!active) {
			return 0f;
		}
		float p = phase();
		if (p < 0.27f || p > 0.62f) {
			return 0f;
		}
		// Bell curve peaking in late summer.
		float t = (p - 0.27f) / 0.35f;
		return Mth.sin((float) Math.PI * t);
	}

	/** 0..1 how fresh-green spring growth is. */
	public static float springFreshness() {
		if (!active) {
			return 0f;
		}
		float p = phase();
		if (p > 0.3f) {
			return 0f;
		}
		return Mth.sin((float) Math.PI * (p / 0.3f));
	}

	/** Stable pseudo random 0..1 for a block position. */
	/** Small per-block offset so trees don't all turn on the same tick. Same on client and server. */
	public static float leafJitter(int x, int y, int z) {
		return (hash01(x, y, z) - 0.5f) * 0.12f;
	}

	public static float hash01(int x, int y, int z) {
		long h = (long) x * 3129871L ^ (long) z * 116129781L ^ (long) y * 42317861L;
		h = h * h * 42317861L + h * 11L;
		return ((h >> 16) & 0xFFFF) / 65535f;
	}
}
