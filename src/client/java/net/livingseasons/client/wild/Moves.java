package net.livingseasons.client.wild;

import net.livingseasons.wild.BarnOwl;
import net.livingseasons.wild.Bear;
import net.livingseasons.wild.Deer;
import net.livingseasons.wild.Hedgehog;
import net.livingseasons.wild.Songbird;
import net.livingseasons.wild.Squirrel;
import net.livingseasons.wild.Stork;
import net.livingseasons.wild.WildGoose;

import static java.lang.Math.PI;
import static java.lang.Math.abs;
import static java.lang.Math.cos;
import static java.lang.Math.max;
import static java.lang.Math.sin;

/** How every animal moves. Made and filmed with tools/animals/moves.js first; t is in seconds, and step counts rounds of all legs. */
final class Moves {
	interface Pose {
		void set(Rig a, WildState s);
	}

	private static final double TURN = 2 * PI;
	private static final double[] WALK = {0, 0.75, 0.5, 0.25};
	private static final Rig.Steps DEER_WALK = new Rig.Steps(0.64, 2.3, WALK), DEER_RUN = new Rig.Steps(0.24, 5.6, new double[]{0, 0.56, 0.09, 0.47}, -1.5, -0.5);
	private static final Rig.Steps BEAR_WALK = new Rig.Steps(0.66, 2.2, WALK), BEAR_RUN = new Rig.Steps(0.3, 4.2, new double[]{0, 0.54, 0.12, 0.44}, -1.2, -0.5);
	private static final Rig.Steps SQUIRREL_RUN = new Rig.Steps(0.27, 3.4, 0, 0.5, 0.04, 0.55), HEDGEHOG_WALK = new Rig.Steps(0.6, 1.1, WALK);
	private static final Rig.Steps STRUT = new Rig.Steps(0.62, 2.6, 0, 0.5), WADDLE = new Rig.Steps(0.6, 1.8, 0, 0.5);

	private Moves() {
	}

	// --- Helpers ---

	static double frac(double v) {
		return v - Math.floor(v);
	}

	static double mix(double a, double b, double k) {
		return a + (b - a) * k;
	}

	static double ease(double v) {
		v = Math.clamp(v, 0, 1);
		return v * v * v * (v * (v * 6 - 15) + 10);
	}

	static double ease(double v, double a, double b) {
		return ease((v - a) / (b - a));
	}

	/** Up between a and b, down between c and d. */
	static double hold(double t, double a, double b, double c, double d) {
		return ease(t, a, b) * (1 - ease(t, c, d));
	}

	/** A short twitch now and then. */
	private static double flick(double t, double every, double at, double length) {
		double u = frac(t / every) * every - at;
		return u > 0 && u < length ? sin(u / length * PI) : 0;
	}

	private static double flick(double t, double every, double at) {
		return flick(t, every, at, 0.22);
	}

	/** Turns quickly to a new side, holds still, and turns again, as birds look around. */
	private static double glance(double t, double pace, int seed) {
		double n = Math.floor(t * pace);
		return mix(noise(n - 1, seed), noise(n, seed), ease(frac(t * pace) / pace, 0, 0.14));
	}

	private static double noise(double n, int seed) {
		return frac(sin(n * 12.9898 + seed * 78.233) * 43758.5453) * 2 - 1;
	}

	private static void breathe(Rig a, String part, double t, double k) {
		double s = 1 + 0.012 * k * sin(t * 1.9);
		a.size(part, s, s, 1);
	}

	/** The head goes where the animal looks. */
	private static void look(Rig a, WildState s, String low, String high, double k) {
		double y = Math.clamp(Math.toRadians(s.yRot), -1.1, 1.1) * k, x = Math.clamp(Math.toRadians(s.xRot), -0.6, 0.6) * k;
		a.turn(low, x * 0.4, y * 0.45, 0);
		a.turn(high, x * 0.6, y * 0.55, 0);
	}

	/** Puts one pose over the last, as far as k says. */
	private static void over(Rig a, float k, Runnable pose) {
		if (k > 0.001f) {
			if (k < 0.999f) {
				a.keep();
			}
			a.reset();
			pose.run();
			if (k < 0.999f) {
				a.from(k);
			}
		}
	}

	// --- Red deer ---

	static void deer(Rig a, WildState s) {
		float graze = s.acts[Deer.GRAZE], roar = s.acts[Deer.ROAR];
		deerStand(a, s.time, graze);
		over(a, s.going, () -> deerWalk(a, s.time, s.step, s.stride));
		over(a, s.running, () -> deerRun(a, s.step, s.stride));
		over(a, roar, () -> deerRoar(a, s.since[Deer.ROAR]));
		look(a, s, "neck", "head", (1 - graze) * (1 - roar) * (1 - 0.6 * s.running));
	}

	private static void deerEars(Rig a, double t, double every, double wide) {
		Rig.both((s, k) -> a.turn(s + "_ear", 0.5 * flick(t + k * 0.35, 2.3, 1.2), k * wide * flick(t + k * 0.4, every, 0.5), 0));
	}

	private static void deerStand(Rig a, double t, double graze) {
		breathe(a, "chest", t, 1);
		a.move("body", 0, 0.25 + 1.4 * graze, 0);
		a.turn("body", 0.17 * graze);
		a.turn("neck", 1.3 * graze + 0.02 * sin(t * 1.3));
		a.turn("neck_top", 0.4 * graze);
		a.turn("head", -0.6 * graze + 0.05 * graze * sin(t * 9), 0.25 * (1 - graze) * sin(t * 0.7), 0);
		a.turn("jaw", graze * 0.07 * (1 + sin(t * 9)));
		deerEars(a, t, 2.6, 0.6);
		a.turn("tail", 0, 0.8 * flick(t, 1.7, 0.5, 0.5) * sin(t * 26), 0);
		a.plant(null, new double[]{0, 0, -4.5 * graze}, null, new double[]{0, 0, 1.5 * graze});
	}

	private static void deerWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.35 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.012 * sin(w * 2), 0, 0.022 * sin(w));
		a.turn("chest", 0, 0.035 * sin(w), 0);
		a.turn("rump", 0, -0.045 * sin(w), 0);
		a.turn("neck", 0.07 * sin(w * 2 + 0.6) + 0.05);
		a.turn("neck_top", -0.03 * sin(w * 2 + 0.3));
		a.turn("head", -0.06 * sin(w * 2 + 0.2) - 0.02);
		deerEars(a, t, 3.1, 0.5);
		a.turn("tail", 0.15 + 0.1 * sin(w * 2), 0.7 * flick(t, 1.9, 0.8, 0.5) * sin(t * 26), 0);
		a.gait(step, stride, DEER_WALK, 1);
	}

	/** A long bounding run: both hind legs push, the back stretches, all four gather below. */
	private static void deerRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 1.2 - 3.4 * max(0, sin(w - 0.9)) + 0.8 * cos(w), 0);
		a.turn("body", -0.12 * sin(w - 0.25));
		a.turn("chest", -0.13 * cos(w - 0.5));
		a.turn("rump", 0.2 * cos(w - 0.5));
		a.turn("neck", 0.2 + 0.17 * sin(w - 0.1));
		a.turn("neck_top", 0.05 - 0.05 * sin(w));
		a.turn("head", -0.24 - 0.1 * sin(w - 0.4));
		Rig.both((s, k) -> a.turn(s + "_ear", -0.7, 0, k * 0.25));
		a.turn("tail", 1.5 + 0.25 * sin(w * 2));
		a.gait(step, stride, DEER_RUN, 1);
	}

	/** 0 to 4 s. */
	private static void deerRoar(Rig a, double t) {
		double k = hold(t, 0.1, 1.0, 3.1, 3.9), open = hold(t, 1.0, 1.3, 2.9, 3.3), v = k * sin(t * 38) * open;
		a.move("body", 0, 0.25 + 0.5 * k, 0);
		a.turn("body", -0.05 * k);
		breathe(a, "chest", t, 1 + 3 * k);
		a.turn("neck", 0.24 * k + 0.012 * v);
		a.turn("neck_top", -0.2 * k);
		a.turn("head", -0.62 * k + 0.015 * v + 0.03 * sin(t * 2));
		a.turn("jaw", 0.42 * open + 0.02 * v);
		Rig.both((s, q) -> a.turn(s + "_ear", -0.6 * k, 0, q * 0.2 * k));
		a.turn("tail", 0.5 * k);
		a.plant(new double[]{0.4 * k, 0, 2 * k}, new double[]{0, 0, -2.5 * k}, new double[]{-0.4 * k, 0, 0.5 * k}, new double[]{0, 0, k});
	}

	// --- Brown bear ---

	static void bear(Rig a, WildState s) {
		float rise = s.acts[Bear.RISE], sleep = s.acts[Bear.SLEEP], fish = s.acts[Bear.FISH], eat = s.acts[Bear.EAT], threat = s.acts[Bear.THREAT];
		bearStand(a, s.time, fish, eat, threat);
		over(a, s.going, () -> bearWalk(a, s.time, s.step, s.stride));
		over(a, s.running, () -> bearRun(a, s.step, s.stride));
		over(a, rise, () -> bearRise(a, s.since[Bear.RISE]));
		over(a, sleep, () -> bearSleep(a, s.time));
		look(a, s, "neck", "head", (1 - sleep) * (1 - rise) * (1 - 0.6 * Math.max(fish, eat)) * 0.8);
		if (s.swing > 0) { // a blow with the right paw
			double k = sin(Math.sqrt(s.swing) * PI);
			a.turn("chest", -0.12 * k, 0.25 * k, 0);
			a.turn("right_front", -1.25 * k, 0, 0.25 * k);
			a.turn("right_front_low", -0.35 * k);
			a.turn("right_front_foot", 0.7 * k);
			a.turn("jaw", 0.35 * k);
		}
	}

	private static void bearEars(Rig a, double t) {
		Rig.both((s, k) -> a.turn(s + "_ear", 0, 0, k * 0.3 * flick(t + k * 0.3, 2.7, 0.9)));
	}

	private static void bearStand(Rig a, double t, double fish, double eat, double threat) {
		breathe(a, "chest", t, 1.4);
		double low = max(fish, eat), shake = threat * sin(t * 31);
		a.move("body", 0, 0.1 + 0.6 * low + 0.5 * threat, 0);
		a.turn("body", 0.07 * low);
		a.turn("neck", 0.16 + 0.75 * low - 0.28 * threat, 0.12 * sin(t * 0.6) * (1 - low), 0);
		a.turn("head", -0.02 - 0.25 * fish + 0.15 * eat - 0.2 * threat + 0.012 * shake + 0.05 * eat * sin(t * 8), 0.1 * fish * sin(t * 1.1), 0.02 * shake);
		a.turn("jaw", 0.04 + 0.5 * threat + 0.16 * eat * (1 + sin(t * 8)));
		bearEars(a, t);
		a.plant(null, new double[]{0, 0, -2.2 * low - 1.5 * threat}, null, new double[]{0, 0, 0.8 * low});
	}

	private static void bearWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0.5 * sin(w), 0.3 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.015 * sin(w * 2), 0, 0.055 * sin(w));
		a.turn("chest", 0, 0.06 * sin(w), 0.03 * sin(w + 0.6));
		a.turn("rump", 0, -0.08 * sin(w), -0.04 * sin(w));
		a.turn("neck", 0.16 + 0.05 * sin(w * 2 + 0.5), -0.09 * sin(w), 0);
		a.turn("head", -0.02 + 0.04 * sin(w * 2), -0.08 * sin(w), -0.05 * sin(w));
		a.turn("jaw", 0.06 + 0.05 * sin(w * 2));
		bearEars(a, t);
		a.gait(step, stride, BEAR_WALK, 1);
	}

	/** Rolls along with its whole weight, front and hind legs in turn. */
	private static void bearRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.9 - 2.2 * max(0, sin(w - 0.9)) + 0.6 * cos(w), 0);
		a.turn("body", -0.1 * sin(w - 0.25), 0, 0.03 * sin(w));
		a.turn("chest", -0.11 * cos(w - 0.5));
		a.turn("rump", 0.17 * cos(w - 0.5));
		a.turn("neck", 0.12 + 0.13 * sin(w - 0.1));
		a.turn("head", -0.12 - 0.09 * sin(w - 0.4));
		a.turn("jaw", 0.14 + 0.08 * sin(w));
		Rig.both((s, k) -> a.turn(s + "_ear", -0.4));
		a.gait(step, stride, BEAR_RUN, 1);
	}

	/** Rises on its hind legs, sniffs, looks around and drops back. 0 to 5 s. */
	private static void bearRise(Rig a, double t) {
		double dip = hold(t, 0.1, 0.5, 0.5, 0.9), k = hold(t, 0.55, 1.55, 3.9, 4.7), land = hold(t, 4.6, 4.75, 4.8, 5.2);
		double up = k + 0.03 * sin(PI * Math.clamp((t - 1.4) / 0.5, 0, 1)) * k, look = hold(t, 1.9, 2.4, 2.7, 3.2) - hold(t, 2.8, 3.2, 3.5, 3.9);
		a.turn("body", -1.22 * up + 0.06 * dip);
		a.move("body", 0, -4.6 * up + 1.1 * dip + 1.2 * land + 0.25, 7.2 * up + 0.6 * dip);
		breathe(a, "chest", t, 2);
		a.turn("chest", -0.1 * up + 0.12 * dip, 0.15 * look * k, 0);
		a.turn("neck", 0.55 * k + 0.1 * dip, 0.25 * look * k, 0);
		a.turn("head", 0.5 * k + 0.05 * k * sin(t * 9) * hold(t, 1.6, 1.8, 3.4, 3.6), 0.4 * look * k, 0.06 * look);
		a.turn("jaw", 0.1 * k);
		a.plant(new double[]{0.8 * k, 0, 0}, null, new double[]{-0.8 * k, 0, 0}, null);
		if (k > 0.001) {
			Rig.both((s, q) -> { // the front paws let go and hang before the chest
				var f = a.part(s + "_front");
				var l = a.part(s + "_front_low");
				var p = a.part(s + "_front_foot");
				double g = ease(k, 0.02, 0.45), wave = 0.06 * sin(t * 2.3 + q);
				f.xRot = (float) mix(f.xRot, 0.85 + wave, g);
				l.xRot = (float) mix(l.xRot, -0.95 - wave, g);
				p.xRot = (float) mix(p.xRot, 0.7, g);
				f.zRot = (float) mix(f.zRot, -q * 0.06, g);
			});
		}
	}

	private static void bearSleep(Rig a, double t) {
		double b = sin(t * 1.25);
		a.move("body", 0, 6.1 - 0.12 * b, 0);
		a.size("chest", 1 + 0.02 * b, 1 + 0.03 * b, 1);
		a.size("rump", 1 + 0.025 * b, 1 + 0.035 * b, 1);
		a.turn("chest", 0.08, -0.3, 0);
		a.turn("rump", -0.02, 0.3, 0);
		a.turn("neck", 0.02, -0.5, 0);
		a.turn("head", 0.02, -0.45, -0.06);
		Rig.both((s, k) -> {
			a.part(s + "_front").setRotation(-1.35f, k * -0.1f, 0);
			a.part(s + "_front_low").xRot = -0.1f;
			a.part(s + "_front_foot").xRot = 1.2f;
			a.part(s + "_hind").setRotation(-1.2f, 0, -k * 0.1f);
			a.part(s + "_hind_low").xRot = 0.2f;
			a.part(s + "_hind_foot").xRot = 0.9f;
			a.turn(s + "_ear", 0, 0, k * 0.4 * flick(t + k, 4, 1.4));
		});
	}

	// --- Squirrel ---

	static void squirrel(Rig a, WildState s) {
		float eat = s.acts[Squirrel.EAT], dig = s.acts[Squirrel.DIG];
		squirrelStand(a, s.time, dig);
		over(a, s.going, () -> squirrelRun(a, s.step, s.stride));
		over(a, eat, () -> squirrelEat(a, s.time));
		if (s.trunk != 0) {
			a.reset();
			squirrelClimb(a, s.time);
		} else if (s.falling) {
			a.reset();
			squirrelLeap(a, s.time);
		}
		a.show("nut", eat > 0.5f);
		look(a, s, "head", "head", s.trunk != 0 ? 0 : (1 - s.going) * (1 - eat) * 0.7);
	}

	private static void squirrelTail(Rig a, double w, double k, double base) {
		for (int i = 0; i < 5; i++) {
			a.turn("tail_" + i, base + k * sin(w - i * 0.75), 0.06 * sin(w * 0.5 - i), 0);
		}
	}

	private static void squirrelStand(Rig a, double t, double dig) {
		double n = sin(t * 30) * dig;
		breathe(a, "chest", t * 2.2, 2);
		a.move("body", 0, 0.3 + 0.5 * dig, 0);
		a.turn("body", 0.28 * dig);
		a.turn("head", 0.25 * dig + 0.04 * n, 0.5 * glance(t, 0.9, 3) * (1 - dig), 0);
		squirrelTail(a, t * 2.2, 0.05, 0);
		a.turn("tail_4", 0.35 * flick(t, 1.3, 0.7, 0.25));
		a.turn("tail_3", 0.2 * flick(t, 1.3, 0.65, 0.25));
		a.plant(null, new double[]{-0.6 * dig, 0.8 * max(0, n), -1.2 * dig - 1.2 * n}, null, new double[]{0.6 * dig, 0.8 * max(0, -n), -1.2 * dig + 1.2 * n});
		Rig.both((s, q) -> a.turn(s + "_ear", 0, 0, q * 0.3 * flick(t + q * 0.2, 1.6, 0.9)));
	}

	/** Leaps in arcs, tail streaming behind. */
	private static void squirrelRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.6 - 4.6 * max(0, sin(w - 1.0)), 0);
		a.turn("body", -0.42 * sin(w - 0.2));
		a.turn("chest", 0.4 * cos(w - 0.4));
		a.turn("head", 0.28 * sin(w - 0.3) - 0.2 * cos(w));
		squirrelTail(a, w - 0.6, 0.24, -0.22);
		Rig.both((s, k) -> a.turn(s + "_ear", -0.4));
		a.gait(step, stride, SQUIRREL_RUN, 1);
	}

	/** Stretched out through the air. */
	private static void squirrelLeap(Rig a, double t) {
		a.move("body", 0, -1, 0);
		a.turn("chest", -0.1);
		a.turn("head", 0.05);
		squirrelTail(a, t * 14, 0.08, -0.42);
		Rig.both((s, k) -> {
			a.turn(s + "_ear", -0.5);
			a.part(s + "_front").setRotation(-1.25f, 0, -k * 0.35f);
			a.part(s + "_front_low").xRot = -0.15f;
			a.part(s + "_hind").setRotation(1.15f, 0, -k * 0.35f);
			a.part(s + "_hind_low").xRot = 0.25f;
			a.part(s + "_hind_foot").xRot = 0.6f;
		});
	}

	/** Pressed to the bark, claws spread, one pair of paws after the other. */
	private static void squirrelClimb(Rig a, double t) {
		double w = t * 21, n = sin(w);
		a.move("body", 0, 1.3, 0);
		a.turn("body", 0, 0.07 * n, 0);
		a.turn("chest", 0, -0.14 * n, 0);
		a.turn("head", -0.35, 0.1 * n, 0);
		squirrelTail(a, w * 0.5, 0.1, -0.3);
		Rig.both((s, k) -> a.turn(s + "_ear", -0.3));
		double[] one = {0.9, 0.9 * max(0, cos(w)), -1.5 * n}, two = {-0.9, 0.9 * max(0, -cos(w)), 1.5 * n};
		a.plant(one, new double[]{0.9, two[1], two[2]}, two, new double[]{-0.9, one[1], one[2]});
	}

	/** Sits up and turns a nut in its paws. */
	private static void squirrelEat(Rig a, double t) {
		double n = sin(t * 34) * hold(frac(t / 1.7), 0.05, 0.1, 0.7, 0.78);
		a.turn("body", -0.62);
		a.move("body", 0, 0.9, 0.4);
		a.turn("chest", -0.12);
		a.turn("head", 0.72 + 0.035 * n, 0.5 * hold(frac(t / 1.7), 0.78, 0.82, 0.92, 0.99), 0);
		breathe(a, "chest", t * 2.2, 2);
		squirrelTail(a, t * 2.2, 0.05, 0.02);
		a.turn("tail_0", 0.55);
		a.turn("tail_4", 0.1 + 0.35 * flick(t, 1.3, 0.7, 0.25));
		a.turn("tail_3", 0.2 * flick(t, 1.3, 0.65, 0.25));
		a.plant();
		Rig.both((s, q) -> {
			a.part(s + "_front").setRotation((float) (-0.55 + 0.02 * n), 0, q * 0.22f);
			a.part(s + "_front_low").xRot = (float) (-1.15 + 0.06 * n * q);
			a.part(s + "_front_foot").xRot = 0.3f;
			a.turn(s + "_ear", 0, 0, q * 0.3 * flick(t + q * 0.2, 1.6, 0.9));
		});
	}

	// --- Hedgehog ---

	static void hedgehog(Rig a, WildState s) {
		float curl = max(s.acts[Hedgehog.CURL], s.acts[Hedgehog.SLEEP]);
		if (curl > 0.001f) {
			hedgehogCurl(a, s.time, curl, s.acts[Hedgehog.SLEEP] > 0.5f ? 0.4 : 1);
		} else {
			hedgehogWalk(a, s.time, s.step, s.stride, s.going);
		}
	}

	private static void hedgehogWalk(Rig a, double t, double step, double stride, double amount) {
		a.show("ball", false);
		double w = step * TURN;
		a.move("body", 0.25 * sin(w) * amount, 0.18 * cos(w * 2) * amount, 0);
		a.turn("body", 0, 0.06 * sin(w) * amount, 0.05 * sin(w) * amount);
		a.turn("coat", 0.012 * sin(w * 2 + 0.8) * amount, -0.03 * sin(w + 0.7) * amount, 0.03 * sin(w + 0.7) * amount);
		a.turn("head", 0.12 + 0.05 * sin(t * 13) * hold(frac(t / 3.1), 0.1, 0.2, 0.7, 0.8), 0.22 * sin(t * 2.1) * mix(0.6, 1, amount), 0);
		a.gait(step, stride, HEDGEHOG_WALK, amount);
	}

	/** Startles, pulls its nose and feet in, and closes its back around them. */
	private static void hedgehogCurl(Rig a, double t, double k, double awake) {
		hedgehogWalk(a, 0, 0, 0, 0);
		double tuck = ease(k, 0, 0.55), shut = ease(k, 0.25, 0.85), jump = sin(Math.clamp(k * 1.6, 0, 1) * PI) * awake;
		a.turn("head", 1.15 * tuck);
		a.move("head", 0, 0.8 * tuck, 3.4 * tuck);
		double h = 1 - 0.45 * tuck;
		a.size("head", h, h, h);
		a.move("body", 0, 0.8 * tuck - 1.1 * jump, 0);
		a.turn("body", 0.18 * tuck);
		a.size("body", 1 - 0.1 * shut, 1 - 0.04 * shut, 1 - 0.24 * shut);
		a.size("coat", 1, 1 + 0.1 * tuck - 0.12 * shut, 1 - 0.1 * tuck);
		a.show("ball", k > 0.25);
		double b = mix(0.7, 1, shut) + 0.035 * sin(Math.clamp((k - 0.8) / 0.2, 0, 1) * PI);
		a.size("ball", b, b * (1 + 0.012 * sin(t * mix(1.6, 5, awake)) * shut), b);
		a.move("ball", 0, (1 - shut) - 1.1 * jump, 0);
		a.turn("ball", 0.5 * (1 - shut) + 0.035 * awake * sin(t * 2.3) * shut, 0, 0.03 * awake * sin(t * 1.7) * shut);
		a.show("body", k <= 0.97);
	}

	// --- Birds ---

	/** From sitting to flying and back, with the wings folding in between. */
	private static void bird(Rig a, WildState s, Runnable fly) {
		over(a, s.air, fly);
		if (s.air > 0 && s.air < 1) {
			Rig.both((side, k) -> {
				a.show(side + "_wing", s.air > 0.1);
				a.show(side + "_fold", s.air < 0.45);
			});
		}
	}

	static void songbird(Rig a, WildState s) {
		double t = s.time;
		songbirdStand(a, t, s.falling && s.air == 0, s.acts[Songbird.PECK] * (0.5 + 0.5 * cos(s.since[Songbird.PECK] * 18)), s.acts[Songbird.SING], s.night);
		bird(a, s, () -> {
			double h = a.beat(s.flap, 0.25 + 0.75 * s.power, 1, 0.12, 0, 0.15 * (1 - s.power)), pitch = -s.climb * 0.6;
			a.turn("body", pitch + 0.3);
			a.turn("head", -pitch - 0.3);
			a.move("body", 0, -h * 0.7, 0);
			Rig.both((side, k) -> {
				a.turn(side + "_leg", 1.25);
				a.turn(side + "_foot", 0.5);
			});
			a.turn("tail", 0.05 + 0.06 * h);
		});
	}

	private static void songbirdStand(Rig a, double t, boolean hop, double peck, double sing, boolean asleep) {
		double alert = asleep ? 0 : (1 - peck) * (1 - sing);
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t * 2, 1.5);
		double lean = 1.05 * peck - 0.16 * sing;
		a.turn("body", lean);
		a.move("body", 0, 0.7 * peck + (hop ? 0.8 : asleep ? 1 : 0), 0);
		a.turn("head", 0.35 * peck - 0.5 * sing + 0.06 * sing * sin(t * 23) + (asleep ? 0.3 : 0), 0.95 * glance(t, 1.5, 1) * alert, 0.25 * glance(t, 0.8, 2) * alert);
		a.turn("tail", 0.1 * peck - 0.35 * max(sing * 0.5, flick(t, 2.1, 0.8, 0.16) + flick(t, 2.1, 1.02, 0.16)));
		Rig.both((s, k) -> {
			a.turn(s + "_leg", -lean);
			a.turn(s + "_fold", 0, 0, k * -0.08 * sing * (1 + sin(t * 40)));
		});
	}

	static void goose(Rig a, WildState s) {
		double t = s.time;
		float graze = s.acts[WildGoose.GRAZE], honk = s.acts[WildGoose.HONK];
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t, 1);
		if (s.water) {
			a.move("body", 0, 3.2 + 0.3 * sin(t * 1.7), 0);
			a.turn("body", 0.02 * sin(t * 1.3), 0, 0.03 * sin(t * 1.1));
			double w = s.step * TURN;
			Rig.both((side, k) -> {
				a.turn(side + "_leg", 0.5 + 0.5 * s.going * k * sin(w));
				a.turn(side + "_foot", 0.6);
			});
		} else {
			double w = s.step * TURN;
			a.move("body", 0.5 * sin(w) * s.going, 0.2 * cos(w * 2) * s.going + 0.1, 0);
			a.turn("body", 0.16 * graze, 0, 0.09 * sin(w) * s.going);
			a.strut(s.step, s.stride * s.going, WADDLE, s.going);
		}
		a.turn("neck", 1.75 * graze + 0.05 * sin(t) * (1 - graze) + 0.06 * sin(s.step * 2 * TURN) * s.going - 0.1 * honk);
		a.turn("neck_top", 0.5 * graze + 0.2 * honk);
		a.turn("head", -0.35 * graze + 0.12 * graze * sin(t * 7) - 0.15 * honk, 0.55 * glance(t, 0.6, 1) * (1 - graze), 0);
		a.turn("jaw", 0.32 * honk * (0.5 + 0.5 * sin(t * 17)) + 0.12 * graze * (1 + sin(t * 14)));
		look(a, s, "neck", "head", 0.5 * (1 - graze));
		bird(a, s, () -> {
			double h = a.beat(s.flap, 0.6 * mix(0.35, 1, s.power), 1, 0.1, 0, 0);
			a.move("body", 0, -h * 1.25, 0);
			a.turn("body", 0.03 * h - 0.35 * s.climb);
			a.turn("neck", 1.28 - 0.06 * h);
			a.turn("neck_top", 0.1 + 0.03 * h);
			a.turn("head", -1.3 + 0.05 * h + 0.2 * s.climb);
			a.turn("jaw", 0.3 * max(0, sin(t * 7)) * (frac(t * 0.17) < 0.12 ? 1 : 0));
			Rig.both((side, k) -> {
				a.turn(side + "_leg", 1.35);
				a.turn(side + "_shin", 0.2);
				a.turn(side + "_foot", 1.35);
			});
			a.turn("tail", -0.06 * h);
		});
	}

	static void owl(Rig a, WildState s) {
		double t = s.time, bob = s.acts[BarnOwl.BOB] * sin(s.since[BarnOwl.BOB] * 11), screech = s.acts[BarnOwl.SCREECH];
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t, 1.5);
		double awake = s.night ? 1 - screech : 0;
		a.turn("head", 0.12 * abs(bob) - 0.22 * screech + (s.night ? 0 : 0.18), 1.7 * glance(t, 0.45, 1) * awake, 0.3 * glance(t, 0.5, 2) * awake);
		a.move("head", 0.9 * bob, 0.5 * abs(bob) + (s.night ? 0 : 0.5), 0);
		a.turn("body", 0.18 * screech);
		a.move("body", 0, 0.4 * screech, 0);
		Rig.both((side, k) -> a.turn(side + "_leg", -0.18 * screech));
		bird(a, s, () -> {
			double h = a.beat(s.flap, 0.85 * s.power, 1, 0.22, 0, 0.05 * (1 - s.power)), pitch = -s.climb * 0.6;
			a.move("body", 0, -h * 1.4, 0);
			a.turn("body", 1.35 + pitch);
			a.level(1.05);
			a.turn("head", -1.3 - pitch);
			a.turn("tail", 0.4 - pitch * 0.6);
			Rig.both((side, k) -> {
				a.turn(side + "_leg", 0.55 - pitch);
				a.turn(side + "_foot", (0.55 - pitch) * 0.4);
			});
		});
	}

	static void stork(Rig a, WildState s) {
		double t = s.time;
		float k = s.acts[Stork.CLATTER], peck = s.acts[Stork.PECK];
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t, 1.5);
		double w = s.step * TURN, go = s.going, c = ease(k, 0.15, 1) * max(0, 0.5 + 0.5 * sin(t * 62)), stab = peck * (0.75 + 0.25 * sin(t * 9));
		a.move("body", 0, 0.2 * k + 0.35 * cos(w * 2) * go + 0.6 * peck, 0);
		a.turn("body", 0.1 * k + 0.03 * sin(w * 2) * go + 0.55 * peck, 0, 0.02 * sin(w) * go);
		a.strut(s.step, s.stride * go, STRUT, go);
		a.turn("neck", -0.95 * k + 0.1 * sin(w * 2 + 0.5) * go + 1.2 * stab);
		a.turn("neck_top", -1.15 * k - 0.06 * sin(w * 2 + 0.2) * go + 0.5 * peck);
		a.turn("head", -0.75 * k + 0.06 * (1 - k) * sin(t * 1.6) + 0.1 * peck, 0.5 * glance(t, 0.7, 1) * (1 - k) * (1 - peck), 0);
		a.turn("beak", -0.05 * c * k);
		a.turn("jaw", 0.2 * c * k + 0.12 * peck * max(0, sin(t * 9)));
		a.turn("tail", 0.25 * k);
		bird(a, s, () -> {
			double legs = ease(-s.climb, 0.4, 0.85); // reaches for the ground
			double h = a.beat(s.flap, 0.75 * s.power, 1, 0.15, -0.12 * (1 - s.power), 0.08);
			a.move("body", 0, -h * 1.3, 0);
			a.turn("body", 0.24 - 0.75 * legs - 0.25 * max(0, s.climb));
			a.turn("neck", mix(0.85, 0.35, legs));
			a.turn("neck_top", 0.3);
			a.turn("head", mix(-1.0, 0.15, legs));
			Rig.both((side, q) -> {
				a.turn(side + "_leg", mix(1.2, 0.3, legs));
				a.turn(side + "_shin", mix(0.12, -0.35, legs));
				a.turn(side + "_foot", mix(1.2, 0.3, legs));
			});
			a.turn("tail", 0.5 * legs);
		});
	}
}
