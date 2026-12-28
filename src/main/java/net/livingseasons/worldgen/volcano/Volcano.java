package net.livingseasons.worldgen.volcano;

import net.livingseasons.worldgen.rocks.RockGrower;

import java.util.SplittableRandom;

/**
 * The shape of one volcano: a cone that gets steeper towards the top, with gullies down its sides and a crater that holds a
 * lake of lava. The rim is lower on one side, where the biggest stream of lava leaves. Heights are block heights before a
 * world's build limit squeezes them, see {@code height_scale} in terrain_v2.py.
 */
public final class Volcano {
	/** The largest foot radius, and how far past the foot, in radii, the land around it can belong to the volcano. */
	static final int LARGEST = 320;
	static final double REACH = 1.6;
	/** Everything at or below this height is under the sea or right at it. */
	private static final double BEACH = 56, DRY = 62;

	/** Which land a spot belongs to. */
	public enum Zone { NONE, FIELDS, CONE }

	private record Stream(double angle, double end, double width) {
	}

	public final int x, z;
	private final long seed;
	private final double radius, foot, rise, crater, floor, depth, notch;
	private final Stream[] streams;
	/** Where fire opals lie in the floor of the crater, as x and z in turn. */
	private final int[] opals;

	/** @param ground height of the land, or of the sea floor, where it stands */
	Volcano(int x, int z, long seed, double ground) {
		SplittableRandom random = new SplittableRandom(seed);
		this.x = x;
		this.z = z;
		this.seed = seed;
		double size = 0.78 + 0.22 * random.nextDouble();
		radius = LARGEST * size;
		foot = ground;
		// From the sea floor it has to climb further to stand out of the water.
		rise = Math.max(205 * size, 190 - ground);
		crater = radius * 0.17;
		floor = crater * 0.62;
		depth = 40 * size;
		notch = random.nextDouble() * Math.PI * 2;
		streams = new Stream[2 + random.nextInt(3)];
		streams[0] = new Stream(notch, 0.78 + 0.15 * random.nextDouble(), 5);
		for (int i = 1; i < streams.length; i++) {
			double turn = Math.PI * 2 * (i + 0.5 * random.nextDouble() - 0.25) / streams.length;
			streams[i] = new Stream(notch + turn, 0.4 + 0.35 * random.nextDouble(), 2.4 + 1.2 * random.nextDouble());
		}
		// One in each slice around the middle, so they are never side by side.
		opals = new int[2 * (4 + random.nextInt(3))];
		for (int i = 0; i < opals.length; i += 2) {
			double a = Math.PI * 2 * (i / 2 + 0.6 * random.nextDouble()) / (opals.length / 2), far = floor * (0.3 + 0.5 * random.nextDouble());
			opals[i] = x + (int) Math.round(Math.cos(a) * far);
			opals[i + 1] = z + (int) Math.round(Math.sin(a) * far);
		}
	}

	private double far(double px, double pz) {
		return Math.sqrt((px - x) * (px - x) + (pz - z) * (pz - z));
	}

	/** Distance from the middle: 1 is the foot. The foot is not a perfect circle, the crater nearly is one. */
	double part(double px, double pz) {
		double far = far(px, pz), t = far / radius;
		if (far < 1) {
			return t;
		}
		double wobble = 0.13 * around(1, 1.3, px, pz, far) + 0.05 * around(2, 3, px, pz, far);
		return t / (1 + wobble * Math.min(1, t * 1.5));
	}

	/** Noise that changes with the direction from the middle only. */
	private double around(int salt, double detail, double px, double pz, double far) {
		return RockGrower.noise(seed + salt, (px - x) / far * detail + 11.3, salt * 3.7, (pz - z) / far * detail - 4.1);
	}

	private double angleTo(double angle, double px, double pz) {
		return Math.abs(Math.IEEEremainder(Math.atan2(pz - z, px - x) - angle, Math.PI * 2));
	}

	private double rim(double px, double pz, double far) {
		double low = angleTo(notch, px, pz) / 0.38;
		return foot + rise + (far < 1 ? 0 : 5 * around(3, 2.2, px, pz, far)) - 15 * Math.exp(-low * low);
	}

	/** Height of the lava in the crater. */
	double lake() {
		return foot + rise - depth + 11;
	}

	public boolean inCrater(double px, double pz) {
		return far(px, pz) < crater;
	}

	/** Whether a fire opal lies here, under the lava. */
	public boolean hasOpal(int px, int pz) {
		for (int i = 0; i < opals.length; i += 2) {
			if (opals[i] == px && opals[i + 1] == pz) {
				return true;
			}
		}
		return false;
	}

	/** What the height of the land becomes here. */
	double height(double px, double pz, double land) {
		double far = far(px, pz);
		if (far > radius * REACH) {
			return land;
		}
		double rim = rim(px, pz, far);
		if (far <= crater) {
			double in = Math.clamp((crater - far) / (crater - floor), 0, 1);
			double bowl = rim + (foot + rise - depth - rim) * in * in * (3 - 2 * in);
			return bowl;
		}
		double t = part(px, pz), top = crater / radius;
		double slope = t >= 1 ? 0 : Math.min(1, Math.pow((1 - t) / (1 - top), 1.65));
		double cone = foot + (rim - foot) * slope;
		// Gullies, deepest half way down, and the beds of the lava streams.
		double middle = Math.clamp((t - top) * 5, 0, 1) * Math.clamp((1 - t) * 2.5, 0, 1);
		cone -= middle * (5 + 6 * around(4, 4.5, px, pz, far) + 3 * around(5, 9, px, pz, far));
		double bed = stream(px, pz, 5);
		if (bed > 0) {
			cone -= 3 * bed;
		}
		if (t > 0.88) {
			double past = (t - 0.88) / 0.3;
			cone -= 70 * past * past;
		}
		// Meets the land around it in a soft bend.
		double apart = Math.abs(cone - land), soft = 14;
		return Math.max(cone, land) + (apart < soft ? (soft - apart) * (soft - apart) / (4 * soft) : 0);
	}

	/** 1 in the middle of a lava stream, 0 where it ends, less than 0 outside of all of them. */
	double stream(double px, double pz, double wider) {
		double far = far(px, pz), t = far / radius, best = -1;
		if (far < crater * 0.9) {
			return best;
		}
		for (Stream s : streams) {
			double run = (t - 0.17) / (s.end - 0.17);
			if (run > 1) {
				continue;
			}
			double bend = 0.16 * RockGrower.noise(seed + 7, far / 45, s.angle * 5, 0) * Math.min(1, run * 4 + 0.1);
			double aside = Math.IEEEremainder(Math.atan2(pz - z, px - x) - s.angle - bend, Math.PI * 2) * far;
			double width = (s.width + wider) * (1 - 0.5 * run * run);
			best = Math.max(best, 1 - Math.abs(aside) / width);
		}
		return best;
	}

	/** @param height what {@link #height} gave here */
	Zone zone(double px, double pz, double height) {
		if (height < BEACH) {
			return Zone.NONE;
		}
		double t = part(px, pz) + 0.05 * RockGrower.noise(seed + 8, px / 38, 0, pz / 38) + 0.02 * RockGrower.noise(seed + 9, px / 12, 0, pz / 12);
		return t < 1.05 ? Zone.CONE : t < 1.45 && height > DRY ? Zone.FIELDS : Zone.NONE;
	}

	long seed() {
		return seed;
	}
}
