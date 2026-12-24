package net.livingseasons.worldgen.nether;

/** Smooth noise that only depends on a key and a position, about -1 to 1. Plain arithmetic, so any chunk can ask about any place. */
public final class NetherNoise {
	private NetherNoise() {
	}

	static long mix(long h) {
		h = (h ^ h >>> 32) * 0x9E3779B97F4A7C15L;
		h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
		return h ^ h >>> 32;
	}

	public static long hash(long key, int x, int z) {
		return mix(key ^ x * 0x632BE59BD9B4E019L ^ z * 0xE220A8397B1DCDAFL);
	}

	static long hash(long key, int x, int y, int z) {
		return mix(key ^ x * 0x632BE59BD9B4E019L ^ y * 0xD6E8FEB86659FD93L ^ z * 0xE220A8397B1DCDAFL);
	}

	/** A number from 0 to 1 for one spot. */
	public static double roll(long key, int x, int z) {
		return (hash(key, x, z) >>> 11) * 0x1.0p-53;
	}

	static double roll(long key, int x, int y, int z) {
		return (hash(key, x, y, z) >>> 11) * 0x1.0p-53;
	}

	private static double fade(double t) {
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	private static double lean(long h, double x, double z) {
		// Eight directions of the same length.
		return switch ((int) (h & 7)) {
			case 0 -> x;
			case 1 -> -x;
			case 2 -> z;
			case 3 -> -z;
			case 4 -> 0.7071 * (x + z);
			case 5 -> 0.7071 * (x - z);
			case 6 -> 0.7071 * (z - x);
			default -> -0.7071 * (x + z);
		};
	}

	private static double lean(long h, double x, double y, double z) {
		return switch ((int) (h % 12 + 12) % 12) {
			case 0 -> x + y;
			case 1 -> x - y;
			case 2 -> -x + y;
			case 3 -> -x - y;
			case 4 -> x + z;
			case 5 -> x - z;
			case 6 -> -x + z;
			case 7 -> -x - z;
			case 8 -> y + z;
			case 9 -> y - z;
			case 10 -> -y + z;
			default -> -y - z;
		};
	}

	public static double at(long key, double x, double z) {
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		double fx = x - ix, fz = z - iz, u = fade(fx), v = fade(fz);
		double a = lean(hash(key, ix, iz), fx, fz), b = lean(hash(key, ix + 1, iz), fx - 1, fz);
		double c = lean(hash(key, ix, iz + 1), fx, fz - 1), d = lean(hash(key, ix + 1, iz + 1), fx - 1, fz - 1);
		return 1.5 * (a + u * (b - a) + v * (c + u * (d - c) - a - u * (b - a)));
	}

	static double at(long key, double x, double y, double z) {
		int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
		double fx = x - ix, fy = y - iy, fz = z - iz, u = fade(fx), v = fade(fy), w = fade(fz);
		double low = 0, high = 0;
		for (int k = 0; k < 2; k++) {
			double a = lean(hash(key, ix, iy, iz + k), fx, fy, fz - k), b = lean(hash(key, ix + 1, iy, iz + k), fx - 1, fy, fz - k);
			double c = lean(hash(key, ix, iy + 1, iz + k), fx, fy - 1, fz - k), d = lean(hash(key, ix + 1, iy + 1, iz + k), fx - 1, fy - 1, fz - k);
			double e = a + u * (b - a) + v * (c + u * (d - c) - a - u * (b - a));
			if (k == 0) {
				low = e;
			} else {
				high = e;
			}
		}
		return low + w * (high - low);
	}

	/** Several sizes on top of each other. The first repeats about every {@code size} blocks. */
	public static double sum(long key, double x, double z, double size, int octaves) {
		double out = 0, part = 1, all = 0;
		for (int i = 0; i < octaves; i++) {
			out += part * at(key + i * 7919L, x / size, z / size);
			all += part;
			part *= 0.5;
			size *= 0.47;
		}
		return out / Math.sqrt(all);
	}

	/** 0 below {@code from}, 1 above {@code to}, smooth in between. */
	public static double step(double from, double to, double value) {
		double t = Math.clamp((value - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	static double blend(double a, double b, double t) {
		return a + (b - a) * t;
	}
}
