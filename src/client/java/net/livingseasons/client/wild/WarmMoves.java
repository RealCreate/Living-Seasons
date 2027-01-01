package net.livingseasons.client.wild;

import net.livingseasons.wild.Elephant;
import net.livingseasons.wild.Flamingo;
import net.livingseasons.wild.Giraffe;
import net.livingseasons.wild.Lion;
import net.livingseasons.wild.Peafowl;
import net.livingseasons.wild.Rhino;
import net.livingseasons.wild.Toucan;
import net.livingseasons.wild.Zebra;
import net.minecraft.client.model.geom.ModelPart;

import static java.lang.Math.PI;
import static java.lang.Math.abs;
import static java.lang.Math.cos;
import static java.lang.Math.max;
import static java.lang.Math.sin;
import static net.livingseasons.client.wild.Moves.TURN;
import static net.livingseasons.client.wild.Moves.WALK;
import static net.livingseasons.client.wild.Moves.breathe;
import static net.livingseasons.client.wild.Moves.ease;
import static net.livingseasons.client.wild.Moves.flick;
import static net.livingseasons.client.wild.Moves.frac;
import static net.livingseasons.client.wild.Moves.glance;
import static net.livingseasons.client.wild.Moves.hold;
import static net.livingseasons.client.wild.Moves.look;
import static net.livingseasons.client.wild.Moves.mix;
import static net.livingseasons.client.wild.Moves.over;

/** How the animals of the warm lands move. See {@link Moves}. */
final class WarmMoves {
	private static final Rig.Steps ELEPHANT_WALK = new Rig.Steps(0.7, 1.7, WALK), ELEPHANT_RUN = new Rig.Steps(0.56, 2.7, WALK);
	private static final Rig.Steps GIRAFFE_WALK = new Rig.Steps(0.66, 3.2, 0, 0.84, 0.5, 0.34), GIRAFFE_RUN = new Rig.Steps(0.3, 7, new double[]{0, 0.52, 0.1, 0.42}, -2, -1.5);
	private static final Rig.Steps ZEBRA_WALK = new Rig.Steps(0.64, 2.2, WALK), ZEBRA_RUN = new Rig.Steps(0.25, 5, new double[]{0, 0.54, 0.1, 0.44}, -1.5, -0.5);
	private static final Rig.Steps LION_WALK = new Rig.Steps(0.66, 1.9, WALK), LION_RUN = new Rig.Steps(0.22, 4.6, new double[]{0, 0.56, 0.1, 0.47}, -2.2, -1);
	private static final Rig.Steps RHINO_WALK = new Rig.Steps(0.68, 1.6, WALK), RHINO_RUN = new Rig.Steps(0.3, 3.4, new double[]{0, 0.54, 0.12, 0.44}, -1, 0);
	private static final Rig.Steps FLAMINGO_WALK = new Rig.Steps(0.62, 4.4, 0, 0.5), PEACOCK_WALK = new Rig.Steps(0.62, 2.6, 0, 0.5), PEACOCK_RUN = new Rig.Steps(0.45, 2.6, 0, 0.5);

	private WarmMoves() {
	}

	/** A thin tail that chases flies. */
	private static void swish(Rig a, double t, double k) {
		double s = hold(frac(t / 2.9), 0.3, 0.4, 0.75, 0.95) * k;
		a.turn("tail", 0.06 + 0.25 * s, 0, 0.1 * sin(t * 2.1) + 0.65 * s * sin(t * 7.1));
		a.turn("tail_tip", 0.1, 0, 0.12 * sin(t * 2.1 - 0.8) + 0.8 * s * sin(t * 7.1 - 1.1));
	}

	/** A blow with the head, from below. */
	private static void butt(Rig a, WildState s, String neck, double much) {
		if (s.swing > 0) {
			double k = sin(Math.sqrt(s.swing) * PI) * much;
			a.turn(neck, 0.25 * k - 0.6 * k * s.swing);
			a.turn("head", -0.5 * k, 0, 0.12 * k);
			a.turn("chest", -0.08 * k);
		}
	}

	// --- Elephant ---

	private static final double[] UP = {0.5, 0.55, 0.55, 0.4, 0.2, -0.3}, CURL = {0.5, 0.6, 0.65, 0.6, 0.5, 0.35}, MOUTH = {0.1, 0.15, 0.5, 0.85, 0.8, 0.5}, REACH = {0.25, -0.1, -0.1, -0.05, -0.3, -0.5};

	static void elephant(Rig a, WildState s) {
		double t = s.time, now = s.since[Elephant.SPRAY], spray = s.acts[Elephant.SPRAY], call = s.acts[Elephant.TRUMPET], threat = s.acts[Elephant.THREAT], eat = s.acts[Elephant.EAT];
		double up = spray * hold(now, 0.6, 1.5, 3.6, 4.4), dip = spray * max(1 - ease(now, 0.2, 0.9), ease(now, 4.2, 4.8));
		double blow = max(call * hold(s.since[Elephant.TRUMPET], 0.5, 1, 2.3, 3), threat * hold(s.since[Elephant.THREAT], 0, 0.4, 1.3, 1.9));
		// From the ground to the mouth and back.
		double bite = eat * hold(frac(t / 2.5), 0.3, 0.5, 0.75, 0.95);
		elephantStand(a, t, max(up, blow), up > blow ? 1 : 0, bite, max(max(dip, eat - bite), s.acts[Elephant.REACH]), max(threat, max(call, up * 0.6)), blow);
		look(a, s, "neck", "head", 0.6 * (1 - spray) * (1 - eat));
		over(a, s.going, () -> elephantWalk(a, t, s.step, s.stride, s.running));
		butt(a, s, "neck", 0.8);
	}

	private static void trunk(Rig a, double t, double up, double curl, double eat, double reach, double swing, double beat) {
		double w = t * 1.35, still = 1 - max(up, max(eat, reach));
		for (int i = 0; i < 6; i++) {
			double sway = 0.05 + 0.025 * i;
			a.turn("trunk_" + i, still * (0.05 * sin(w * 1.3 - i * 0.7) - 0.02) - up * mix(UP[i], CURL[i], curl) + eat * MOUTH[i] + reach * REACH[i], 0, still * sway * sin(w - i * 0.55) + swing * sway * 2 * sin(beat - i * 0.5));
		}
	}

	private static void elephantEars(Rig a, double t, double out) {
		Rig.both((s, k) -> {
			double f = (1 - out) * (0.14 * sin(t * 2.2) + 0.28 * max(0, sin(t * 1.1 + 0.4)) * sin(t * 5)) + out * 0.07 * sin(t * 6);
			a.turn(s + "_ear", 0, k * (mix(-0.72, -0.08, out) + f), k * 0.06 * sin(t * 2.2 - 0.5));
		});
	}

	private static void elephantWalk(Rig a, double t, double step, double stride, double run) {
		double w = step * TURN;
		a.move("body", 0.55 * sin(w), 0.25 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.01 * sin(w * 2), 0, 0.03 * sin(w));
		a.turn("chest", 0, 0.03 * sin(w), 0.01 * sin(w));
		a.turn("rump", 0, -0.04 * sin(w), -0.02 * sin(w + 0.3));
		a.turn("neck", 0.03 + 0.035 * sin(w * 2 + 0.6) - 0.12 * run, -0.04 * sin(w), 0);
		a.turn("head", 0.04 * sin(w * 2 + 0.2) - 0.1 * run, 0, -0.03 * sin(w));
		trunk(a, t, 0.55 * run, 0, 0, 0, 1, w);
		elephantEars(a, t, run);
		swish(a, t, 0.5);
		a.turn("tail", 0.5 * run);
		a.gait(step, stride, run > 0.5 ? ELEPHANT_RUN : ELEPHANT_WALK, 1);
	}

	private static void elephantStand(Rig a, double t, double up, double curl, double eat, double reach, double out, double call) {
		double v = call * sin(t * 36);
		breathe(a, "chest", t * 0.7, 1.2);
		a.move("body", 0.35 * sin(t * 0.8), 0.2, 0);
		a.turn("body", 0, 0, 0.018 * sin(t * 0.8));
		a.turn("neck", -0.16 * up + 0.03 * sin(t * 0.9) + 0.05 * reach, 0.12 * glance(t, 0.3, 1), 0);
		a.turn("head", -0.3 * up + 0.015 * v, 0, 0.03 * sin(t * 0.8));
		a.turn("jaw", 0.35 * up + 0.02 * v + eat * 0.1 * (1 + sin(t * 6)));
		trunk(a, t, up, curl, eat, reach, 0, 0);
		elephantEars(a, t, out);
		swish(a, t, 1);
		a.plant(null, new double[]{0, 0, -1.6}, new double[]{0, 0, 1.2}, null);
	}

	// --- Giraffe ---

	private static final double[] DOWN = {1.16, 0.2, 0.16, 0.14};

	static void giraffe(Rig a, WildState s) {
		double t = s.time, drink = s.acts[Giraffe.DRINK], browse = s.acts[Giraffe.BROWSE];
		giraffeStand(a, t, drink, browse);
		if (drink < 0.5) {
			look(a, s, "neck_0", "head", 0.5 * (1 - drink * 2) * (1 - browse));
		}
		over(a, s.going, () -> giraffeWalk(a, t, s.step, s.stride));
		over(a, s.running, () -> giraffeRun(a, s.step, s.stride));
		over(a, s.acts[Giraffe.SPAR_LEFT], () -> giraffeSpar(a, s.since[Giraffe.SPAR_LEFT], 1));
		over(a, s.acts[Giraffe.SPAR_RIGHT], () -> giraffeSpar(a, s.since[Giraffe.SPAR_RIGHT] + 1.2, -1));
	}

	private static void giraffeEars(Rig a, double t) {
		Rig.both((s, k) -> a.turn(s + "_ear", 0.4 * flick(t + k * 0.35, 2.3, 1.2), k * 0.5 * flick(t + k * 0.4, 3.1, 0.5), 0));
	}

	/** It paces: both legs of one side nearly together, and the long neck rocks against them. */
	private static void giraffeWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0.7 * sin(w), 0.5 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.015 * sin(w * 2), 0, 0.03 * sin(w));
		a.turn("chest", 0, 0.03 * sin(w), 0);
		a.turn("rump", 0, -0.04 * sin(w), 0);
		for (int i = 0; i < 4; i++) {
			a.turn("neck_" + i, (i > 0 ? 0.012 : 0.07) * sin(w * 2 + 0.7 - i * 0.3) + (i > 0 ? 0 : 0.06), 0, -0.014 * sin(w - i * 0.3));
		}
		a.turn("head", -0.05 - 0.05 * sin(w * 2 + 0.1));
		a.turn("jaw", 0.03);
		giraffeEars(a, t);
		swish(a, t, 0.6);
		a.gait(step, stride, GIRAFFE_WALK, 1);
	}

	/** It looks slow when it gallops, and is not: the hind feet land outside and before the front ones. */
	private static void giraffeRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.8 - 3 * max(0, sin(w - 0.8)) + 0.8 * cos(w), 0);
		a.turn("body", -0.1 * sin(w - 0.3));
		a.turn("chest", -0.06 * cos(w - 0.5));
		a.turn("rump", 0.1 * cos(w - 0.5));
		for (int i = 0; i < 4; i++) {
			a.turn("neck_" + i, (i > 0 ? 0.05 : 0.22) * sin(w - 0.5 - i * 0.25) + (i > 0 ? 0.02 : 0.2));
		}
		a.turn("head", -0.25 - 0.1 * sin(w - 0.9));
		Rig.both((s, k) -> a.turn(s + "_ear", -0.5, 0, k * 0.2));
		a.turn("tail", -1.9 + 0.2 * sin(w * 2));
		a.turn("tail_tip", 0.5 + 0.3 * sin(w * 2 - 1));
		a.gait(step, stride, GIRAFFE_RUN, 1);
	}

	/** To drink, the front legs spread wide before the head goes down. */
	private static void giraffeStand(Rig a, double t, double d, double b) {
		double s = ease(d, 0, 0.55), k = ease(d, 0.3, 1), pull = b * hold(frac(t / 1.5), 0.35, 0.55, 0.6, 0.85);
		breathe(a, "chest", t, 1);
		a.move("body", 0, 0.3 + 8.2 * s, 0);
		a.turn("body", 0.27 * s);
		for (int i = 0; i < 4; i++) {
			a.turn("neck_" + i, k * DOWN[i] - b * 0.1 + 0.012 * sin(t * 0.9 - i * 0.4) - 0.03 * pull, 0.05 * glance(t, 0.25, 1) * (1 - k), 0.02 * sin(t * 0.7 - i * 0.3) * (1 - k));
		}
		a.turn("head", -0.66 * k - 0.22 * b - 0.2 * pull + 0.04 * sin(t * 3) * k, 0.3 * glance(t, 0.35, 2) * (1 - k) * (1 - b), 0.12 * pull);
		a.turn("jaw", 0.1 * (1 + sin(t * 5.5)) * (1 - k * 0.6), 0.09 * sin(t * 5.5 + 1), 0);
		giraffeEars(a, t);
		swish(a, t, 1);
		a.plant(new double[]{0.6 * s, 0, 1}, new double[]{8 * s, 0, -4 * s}, new double[]{-0.6 * s, 0, -1}, new double[]{-8 * s, 0, -4 * s});
	}

	/** They swing their necks at each other, one after the other. side: 1 when the other one stands to the left. */
	private static void giraffeSpar(Rig a, double t, int side) {
		double u = frac(t / 2.4), back = hold(u, 0, 0.4, 0.42, 0.58), hit = hold(u, 0.44, 0.6, 0.66, 0.95);
		breathe(a, "chest", t, 2);
		a.move("body", -side * 1.2 * hit, 0.4, 0);
		a.turn("body", 0, 0, side * 0.05 * (back - hit));
		for (int i = 0; i < 4; i++) {
			a.turn("neck_" + i, 0.16 * back + 0.1, 0, side * ((i > 0 ? 0.16 : 0.3) * hit - (i > 0 ? 0.1 : 0.16) * back));
		}
		a.turn("head", -0.1, side * 0.4 * hit, side * 0.35 * hit);
		Rig.both((s, k) -> a.turn(s + "_ear", -0.6, 0, k * 0.2));
		swish(a, t, 0.4);
		a.plant(new double[]{2, 0, 1}, new double[]{2.5, 0, -1.5}, new double[]{-2, 0, -1}, new double[]{-2.5, 0, 0.5});
	}

	// --- Zebra ---

	static void zebra(Rig a, WildState s) {
		double t = s.time, graze = s.acts[Zebra.GRAZE], bark = s.acts[Zebra.BARK] * hold(s.since[Zebra.BARK], 0.1, 0.4, 1.5, 1.9);
		zebraStand(a, t, graze, bark);
		look(a, s, "neck", "head", 0.7 * (1 - graze) * (1 - bark));
		over(a, s.going, () -> zebraWalk(a, t, s.step, s.stride));
		over(a, s.running, () -> zebraRun(a, s.step, s.stride));
		over(a, s.acts[Zebra.KICK], () -> zebraKick(a, Math.min(1, s.since[Zebra.KICK] / 1.1)));
	}

	private static void zebraEars(Rig a, double t) {
		Rig.both((s, k) -> a.turn(s + "_ear", 0.35 * flick(t + k * 0.35, 2.1, 1.2), k * 0.9 * flick(t + k * 0.4, 2.9, 0.5, 0.5), 0));
	}

	private static void zebraWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0.2 * sin(w), 0.35 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.012 * sin(w * 2), 0, 0.022 * sin(w));
		a.turn("chest", 0, 0.03 * sin(w), 0);
		a.turn("rump", 0, -0.04 * sin(w), -0.02 * sin(w + 0.4));
		a.turn("neck", 0.14 + 0.08 * sin(w * 2 + 0.6));
		a.turn("neck_top", -0.02 * sin(w * 2));
		a.turn("head", 0.05 - 0.05 * sin(w * 2 + 0.2), 0, -0.02 * sin(w));
		zebraEars(a, t);
		swish(a, t, 0.7);
		a.gait(step, stride, ZEBRA_WALK, 1);
	}

	private static void zebraRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 1 - 2.8 * max(0, sin(w - 0.9)) + 0.7 * cos(w), 0);
		a.turn("body", -0.11 * sin(w - 0.25));
		a.turn("chest", -0.09 * cos(w - 0.5));
		a.turn("rump", 0.15 * cos(w - 0.5));
		a.turn("neck", 0.34 + 0.15 * sin(w - 0.1));
		a.turn("neck_top", 0.06);
		a.turn("head", -0.18 - 0.09 * sin(w - 0.5));
		Rig.both((s, k) -> a.turn(s + "_ear", -0.55, 0, k * 0.1));
		a.turn("tail", 0.95 + 0.2 * sin(w));
		a.turn("tail_tip", 0.2 + 0.3 * sin(w - 0.8));
		a.gait(step, stride, ZEBRA_RUN, 1);
	}

	private static void zebraStand(Rig a, double t, double k, double b) {
		double pull = k * hold(frac(t / 0.9), 0.35, 0.55, 0.6, 0.9);
		breathe(a, "chest", t, 1 + 2 * b);
		a.move("body", 0, 0.25 + 0.9 * k, 0);
		a.turn("body", 0.08 * k);
		a.turn("neck", 1.28 * k + 0.02 * sin(t * 1.3) - 0.12 * b, 0.25 * glance(t, 0.35, 1) * (1 - k), 0);
		a.turn("neck_top", 0.3 * k);
		a.turn("head", -0.5 * k - 0.14 * pull - 0.22 * b + 0.05 * b * sin(t * 15), 0.2 * glance(t, 0.5, 2) * (1 - k), 0.1 * pull);
		a.turn("jaw", 0.1 * k * (1 + sin(t * 8)) + 0.3 * b * (0.5 + 0.5 * sin(t * 15)));
		zebraEars(a, t);
		swish(a, t, 1);
		a.plant(null, new double[]{0, 0, -3 * k}, new double[]{0, 0.8 * (1 - k), 1 - k}, new double[]{0, 0, 1.4 * k});
	}

	/** Throws both hind feet back. u from 0 to 1. */
	private static void zebraKick(Rig a, double u) {
		double dip = hold(u, 0, 0.22, 0.25, 0.45), k = hold(u, 0.22, 0.45, 0.55, 0.9), out = hold(u, 0.36, 0.5, 0.56, 0.74);
		a.turn("body", 0.42 * k - 0.08 * dip);
		a.move("body", 0, 0.6 * dip - 2.2 * k, 1.5 * k);
		a.turn("neck", 0.5 * k);
		a.turn("head", -0.3 * k);
		Rig.both((s, q) -> a.turn(s + "_ear", -0.8, 0, q * 0.2));
		a.turn("tail", 1.2 * k);
		a.plant(new double[]{0, 9 * k + 4 * out, k + 11 * out}, new double[]{0.5, 0, 0}, new double[]{0, 9 * k + 3 * out, 11 * out}, new double[]{-0.5, 0, 0.8});
		a.turn("left_hind_foot", 1.5 * out + 0.6 * k);
		a.turn("right_hind_foot", 1.5 * out + 0.6 * k);
	}

	// --- Lion ---

	static void lion(Rig a, WildState s) {
		double t = s.time, roar = s.acts[Lion.ROAR], lie = Math.min(1, s.acts[Lion.LIE] + s.acts[Lion.SLEEP]), stalk = s.acts[Lion.STALK];
		lionStand(a, t, roar);
		look(a, s, "neck", "head", 0.7 * (1 - roar));
		over(a, (float) lie, () -> {
			double sleep = s.acts[Lion.SLEEP];
			lionLie(a, t, sleep);
			look(a, s, "neck", "head", 0.6 * (1 - sleep));
		});
		over(a, s.going, () -> lionWalk(a, t, s.step, s.stride, stalk));
		over(a, s.running, () -> lionRun(a, s.step, s.stride));
		over(a, s.acts[Lion.POUNCE], () -> lionPounce(a, t, Math.min(1, s.since[Lion.POUNCE])));
		if (s.swing > 0) { // a blow with the paw and a bite
			double k = sin(Math.sqrt(s.swing) * PI);
			a.turn("jaw", 0.6 * k);
			a.turn("neck", 0.2 * k);
			a.hang("right_front", -1.3, -0.3, 0.5, k);
		}
	}

	private static void lionTail(Rig a, double w, double k, double base) {
		for (int i = 0; i < 3; i++) {
			a.turn("tail_" + i, base + 0.1 * k * sin(w * 0.7 - i), k * (0.22 + 0.12 * i) * sin(w - i * 0.8), 0);
		}
	}

	private static void mane(Rig a, double w, double k) {
		a.turn("mane", 0.012 * k * sin(w), 0, 0.02 * k * sin(w * 0.5));
		a.turn("bib", 0.05 * k * sin(w - 0.8), 0, 0.06 * k * sin(w * 0.5 - 0.6));
	}

	private static void catEars(Rig a, double t) {
		Rig.both((s, k) -> a.turn(s + "_ear", -0.2 * flick(t + k * 0.3, 2.6, 1.1), k * 0.4 * flick(t + k * 0.3, 2.2, 0.4), k * 0.2 * flick(t, 3.4, 2)));
	}

	private static void lionWalk(Rig a, double t, double step, double stride, double st) {
		double w = step * TURN;
		a.move("body", 0.3 * sin(w), 0.25 * cos(w * 2) + 0.15 + 2.4 * st, 0);
		a.turn("body", 0.01 * sin(w * 2), 0.03 * sin(w), 0.035 * sin(w));
		a.turn("chest", 0, 0.07 * sin(w), 0.02 * sin(w + 0.5));
		a.turn("rump", 0, -0.09 * sin(w), -0.03 * sin(w));
		a.turn("neck", 0.12 + 0.05 * sin(w * 2 + 0.5) - 0.05 * st, -0.07 * sin(w), 0);
		a.turn("head", -0.02 - 0.03 * sin(w * 2) * (1 - st), -0.05 * sin(w), -0.03 * sin(w));
		a.turn("jaw", 0.05 + 0.04 * sin(t * 4));
		mane(a, w * 2, 1);
		catEars(a, t);
		lionTail(a, w - 0.6, 0.8 * (1 - 0.6 * st), 0.05 * st);
		a.gait(step, stride, LION_WALK, 1);
	}

	/** A sprint: the whole back bends and stretches. */
	private static void lionRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.9 - 2.9 * max(0, sin(w - 0.9)) + 0.7 * cos(w), 0);
		a.turn("body", -0.14 * sin(w - 0.2));
		a.turn("chest", -0.24 * cos(w - 0.5));
		a.turn("rump", 0.32 * cos(w - 0.5));
		a.turn("neck", 0.12 + 0.2 * cos(w - 0.5));
		a.turn("head", -0.08 + 0.07 * sin(w));
		a.turn("jaw", 0.15);
		mane(a, w, 3);
		Rig.both((s, k) -> a.turn(s + "_ear", -0.5, 0, k * 0.2));
		lionTail(a, w, 0.5, 0.25);
		a.gait(step, stride, LION_RUN, 1);
	}

	/** To roar, the neck goes out and the jaw wide, and the whole chest works. */
	private static void lionStand(Rig a, double t, double k) {
		double v = k * sin(t * 34) * (0.5 + 0.5 * sin(t * 3.3));
		breathe(a, "chest", t, 1 + 5 * k);
		a.move("body", 0, 0.25 + 0.5 * k, 0);
		a.turn("chest", 0.06 * k);
		a.turn("neck", 0.2 * k + 0.02 * sin(t * 1.1) + 0.012 * v, 0.25 * glance(t, 0.35, 1) * (1 - k), 0);
		a.turn("head", -0.34 * k + 0.02 * v, 0.35 * glance(t, 0.45, 2) * (1 - k), 0);
		a.turn("jaw", k * (0.55 + 0.14 * sin(t * 3.3)) + 0.02 * v);
		mane(a, t * 2, 1 + 2 * k);
		a.turn("bib", 0.03 * v);
		catEars(a, t);
		Rig.both((s, q) -> a.turn(s + "_ear", -0.45 * k, 0, q * 0.15 * k));
		lionTail(a, t * 1.7, 0.7, 0);
		a.plant(null, new double[]{0, 0, -1.4 - 0.6 * k}, new double[]{0, 0, 1.2}, new double[]{0, 0, 0.6});
	}

	private static final double[] ALONG = {0.62, -0.3, -0.38};

	/** Lies like a sphinx with its head up, or sleeps on its side. */
	private static void lionLie(Rig a, double t, double z) {
		double b = 1 + 0.014 * sin(t * (z > 0.5 ? 1.2 : 1.7)), yawn = (1 - z) * hold(frac(t / 9), 0.5, 0.58, 0.68, 0.76);
		a.size("body", b, b, 1);
		a.move("body", 0, mix(6.9, 8.2, z), 0);
		a.turn("body", 0, 0, 1.22 * z);
		a.turn("neck", mix(-0.12, 0.25, z), 0.2 * glance(t, 0.25, 1) * (1 - z), 0);
		a.turn("head", mix(0.02, 0.2, z) - 0.35 * yawn, 0.4 * glance(t, 0.33, 2) * (1 - z), 0);
		a.turn("jaw", 0.75 * yawn + 0.03);
		mane(a, t * 1.5, 1);
		catEars(a, t);
		for (int i = 0; i < 3; i++) {
			a.turn("tail_" + i, ALONG[i] * (1 - z) + (i == 0 ? 0.3 * z : 0), (1 - z) * (0.3 + 0.25 * i) + 0.2 * flick(t, 3, 1.2, 0.7) * i, 0);
		}
		Rig.both((q, k) -> {
			set(a, q + "_front", mix(-1.42, -1.1 + 0.2 * k, z), 0, 0.075 * z * k);
			set(a, q + "_front_low", mix(-0.1, 0.35, z), 0, 0);
			set(a, q + "_front_foot", mix(1.5, 0.5, z), 0, 0);
			set(a, q + "_hind", mix(-1.3, -0.7 + 0.2 * k, z), -k * 0.25 * (1 - z), -k * 0.15 * (1 - z));
			set(a, q + "_hind_low", mix(2.35, 0.75, z), 0, 0);
			set(a, q + "_hind_foot", mix(-1.05, 0.2, z), 0, 0);
		});
	}

	private static void set(Rig a, String name, double x, double y, double z) {
		a.part(name).setRotation((float) x, (float) y, (float) z);
	}

	/** Onto its prey. The animal itself does the leap, this only stretches it. u from 0 to 1. */
	private static void lionPounce(Rig a, double t, double u) {
		double air = hold(u, 0, 0.2, 0.6, 0.92), lift = 4 * sin(PI * Math.clamp(u / 0.8, 0, 1));
		a.move("body", 0, -lift, -2 * air);
		a.turn("body", -0.3 * hold(u, 0, 0.15, 0.3, 0.6) + 0.22 * hold(u, 0.5, 0.7, 0.84, 1));
		a.turn("chest", -0.12 * air);
		a.turn("rump", 0.2 * air);
		a.turn("neck", 0.1);
		a.turn("head", -0.1);
		a.turn("jaw", 0.6 * air);
		Rig.both((s, k) -> a.turn(s + "_ear", -0.6, 0, k * 0.2));
		lionTail(a, t * 9, 0.3, 0.2 * air);
		mane(a, t * 8, 2);
		a.plant(new double[]{0, lift * 0.9, 6 * air}, new double[]{air, lift + 2.5 * air, -7 * air}, new double[]{0, lift * 0.9, 7 * air}, new double[]{-air, lift + 2 * air, -6 * air});
		a.turn("left_hind_foot", 0.9 * air);
		a.turn("right_hind_foot", 0.9 * air);
	}

	// --- Rhino ---

	static void rhino(Rig a, WildState s) {
		double t = s.time, graze = s.acts[Rhino.GRAZE], paw = s.acts[Rhino.PAW];
		rhinoStand(a, t, s.since[Rhino.PAW], graze, paw);
		look(a, s, "neck", "head", 0.7 * (1 - graze) * (1 - 0.6 * paw));
		over(a, s.going, () -> rhinoWalk(a, t, s.step, s.stride));
		over(a, s.running, () -> rhinoRun(a, s.step, s.stride));
		butt(a, s, "neck", 1);
	}

	private static void rhinoEars(Rig a, double t) {
		Rig.both((s, k) -> a.turn(s + "_ear", 0, k * 0.9 * glance(t + k * 0.7, 0.6, 2 + k), k * 0.15 * flick(t, 2.2, 1)));
	}

	private static void rhinoWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0.4 * sin(w), 0.25 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.01 * sin(w * 2), 0, 0.03 * sin(w));
		a.turn("chest", 0, 0.035 * sin(w), 0.015 * sin(w));
		a.turn("rump", 0, -0.05 * sin(w), -0.025 * sin(w + 0.3));
		a.turn("neck", 0.08 + 0.05 * sin(w * 2 + 0.5), -0.04 * sin(w), 0);
		a.turn("head", 0.03 * sin(w * 2 + 0.1), 0, -0.03 * sin(w));
		rhinoEars(a, t);
		swish(a, t, 0.7);
		a.gait(step, stride, RHINO_WALK, 1);
	}

	/** With its horn low. */
	private static void rhinoRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.5 - 1.5 * max(0, sin(w - 0.9)) + 0.6 * cos(w), 0);
		a.turn("body", -0.07 * sin(w - 0.25) + 0.03);
		a.turn("chest", -0.04 * cos(w - 0.5));
		a.turn("rump", 0.08 * cos(w - 0.5));
		a.turn("neck", 0.22 + 0.1 * sin(w));
		a.turn("head", 0.12 - 0.07 * sin(w - 0.4));
		Rig.both((s, q) -> a.turn(s + "_ear", -0.7, 0, q * 0.2));
		a.turn("tail", -2.2);
		a.turn("tail_tip", 0.3 * sin(w * 2));
		a.gait(step, stride, RHINO_RUN, 1);
	}

	private static void rhinoStand(Rig a, double t, double now, double k, double p) {
		double u = frac(now / 1.1), lift = p * hold(u, 0.1, 0.3, 0.5, 0.7);
		breathe(a, "chest", t, 1 + 2 * p);
		a.move("body", 0, 0.2 + 0.5 * k, 0);
		a.turn("body", 0.04 * k);
		a.turn("neck", 0.32 * k + 0.22 * p, 0.14 * glance(t, 0.3, 1) * (1 - k), 0);
		a.turn("head", 0.32 * k + 0.1 * p * sin(t * 5.7) + 0.04 * k * sin(t * 4), 0.12 * k * sin(t * 1.1), 0.07 * p * sin(t * 5));
		a.turn("jaw", 0.1 * k * (1 + sin(t * 7)));
		rhinoEars(a, t);
		swish(a, t, 1);
		a.plant(null, new double[]{0, 2.2 * lift, 3.4 * p * hold(u, 0.28, 0.52, 0.55, 0.9) - 2 * p}, new double[]{0, 0, 1}, new double[]{0, 0, 0.6});
	}

	// --- Flamingo ---

	/** The neck as a hook down to the water, straight up, or stretched out. Five parts of the neck, then the head. */
	private static final double[] FEED = {0.5, 0.75, 0.72, 0.3, 0.18, 0.55}, HIGH = {-0.95, 0.42, 0.44, 0.06, -0.22, 0.12}, FLY = {0.28, 0.78, 0.58, 0, -0.3, -0.15};

	private static void bow(Rig a, double[] how, double k) {
		for (int i = 0; i < 6; i++) {
			a.turn(i < 5 ? "neck_" + i : "head", how[i] * k);
		}
	}

	static void flamingo(Rig a, WildState s) {
		double t = s.time, high = Math.min(1, s.acts[Flamingo.HIGH] + s.acts[Flamingo.SALUTE]);
		flamingoStand(a, t, s.acts[Flamingo.FEED], high, s.acts[Flamingo.ONE], s.acts[Flamingo.SALUTE]);
		over(a, s.going, () -> {
			double w = s.step * TURN;
			a.wings(0, 0, 0, 0, 0);
			bow(a, HIGH, high);
			a.move("body", -0.35 * sin(w), 0.1 + 0.2 * cos(w * 2), 0);
			a.turn("body", 0.02 * sin(w * 2), 0, 0.03 * sin(w));
			a.turn("neck_0", 0.05 * sin(w * 2));
			a.turn("neck_2", -0.05 * sin(w * 2));
			a.turn("head", -0.03 * sin(w * 2), high * 1.3 * glance(t, 1.6, 2), 0);
			a.strut(s.step, s.stride, FLAMINGO_WALK, 1);
		});
		Moves.bird(a, s, () -> {
			double l = ease(-s.climb, 0.4, 0.85), h = a.beat(s.flap, 0.62 * mix(0.35, 1, s.power), 1, 0.12, 0, 0);
			a.move("body", 0, -h * 1.1, 0);
			a.turn("body", 0.2 - 0.5 * l - 0.4 * max(0, s.climb));
			bow(a, FLY, 1 - 0.6 * l);
			a.turn("neck_0", 0.05 * h);
			Rig.both((side, k) -> {
				a.turn(side + "_leg", mix(1.38, 0.3, l));
				a.turn(side + "_shin", mix(0.03, -0.3, l));
				a.turn(side + "_foot", mix(1.3, 0.4, l));
			});
		});
	}

	private static void flamingoStand(Rig a, double t, double f, double h, double one, double salute) {
		a.wings(salute, 0.18 + 0.03 * sin(t * 8), 0.05, -0.05, 0);
		breathe(a, "body", t, 1.4);
		bow(a, FEED, f);
		bow(a, HIGH, h);
		a.turn("body", 0.34 * f);
		a.move("body", -0.6 * one, 0.1 + 0.7 * f, 0);
		a.turn("neck_0", 0, 0.45 * f * sin(t * 1.4) + 0.1 * glance(t, 0.4, 1) * (1 - f), 0);
		double side = frac(t * 1.1) < 0.5 ? 1 : -1; // they all flick their heads from side to side
		a.turn("head", 0.1 * f * sin(t * 11), h * 1.5 * side * ease(abs(frac(t * 2.2) - 0.5) * 2, 0, 0.5) + 0.5 * glance(t, 0.5, 2) * (1 - h) * (1 - f), 0);
		a.turn("jaw", 0.12 * f * (1 + sin(t * 22)) + 0.25 * h * max(0, sin(t * 9)));
		a.strut(0, 0, FLAMINGO_WALK, 0);
		if (one > 0.02) {
			a.lift(0, 12.5 * one, 3 * one, 1.1 * one);
		}
	}

	// --- Toucan ---

	static void toucan(Rig a, WildState s) {
		double t = s.time, c = s.acts[Toucan.CALL], toss = s.acts[Toucan.TOSS] > 0 ? Math.min(1, s.since[Toucan.TOSS] / 1.1) : 0;
		double n = c * sin(t * 8.5), up = hold(toss, 0, 0.3, 0.5, 0.9), rest = (1 - c) * (1 - up);
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t * 1.7, 1.5);
		a.turn("body", 0.08 * n - 0.15 * up);
		a.move("body", 0, 0.25 * abs(n), 0);
		a.turn("head", -0.1 * n - 0.22 * c - 0.8 * up + (s.night ? 0.25 : 0), 0.9 * glance(t, s.night ? 0.1 : 0.9, 1) * rest, 0.45 * glance(t, 0.7, 2) * rest * (s.night ? 0 : 1));
		a.turn("jaw", 0.3 * c * max(0, sin(t * 17)) + 0.42 * hold(toss, 0.2, 0.35, 0.55, 0.7));
		a.turn("tail", 0.16 * n + 0.35 * flick(t, 2.4, 0.6, 0.3) + 0.2 * c);
		Rig.both((q, k) -> a.turn(q + "_leg", -0.08 * n + 0.15 * up));
		Moves.bird(a, s, () -> {
			// A few beats, and then it glides with its beak in front.
			double b = max(hold(frac(s.flap * 0.16), 0.02, 0.12, 0.5, 0.62), Math.clamp(s.climb * 2, 0, 1)), l = ease(-s.climb, 0.45, 0.9), h = a.beat(s.flap, 0.08 + 0.72 * b, 1, 0.12, 0, 0);
			a.move("body", 0, -h * 0.5, 0);
			a.turn("body", 0.58 - 0.7 * l - 0.6 * s.climb * (1 - l));
			a.turn("head", -0.56 + 0.5 * l + 0.6 * s.climb * (1 - l));
			a.turn("tail", -0.1 - 0.4 * l + 0.05 * h);
			Rig.both((side, k) -> {
				a.turn(side + "_leg", mix(1.1, -0.3, l));
				a.turn(side + "_foot", mix(0.8, 0.2, l));
			});
		});
	}

	// --- Peacock ---

	private static final int[] ROWS = {17, 14, 11};

	static void peacock(Rig a, WildState s) {
		double t = s.time, open = Math.min(1, s.acts[Peafowl.FAN] + s.acts[Peafowl.RATTLE]), call = s.acts[Peafowl.CALL], peck = s.acts[Peafowl.PECK];
		peacockStand(a, t, open, s.acts[Peafowl.RATTLE], call * hold(s.since[Peafowl.CALL], 0.1, 0.3, 1.3, 1.8), peck);
		look(a, s, "neck_0", "head", 0.5 * (1 - open) * (1 - call) * (1 - peck));
		over(a, (float) (s.going * (1 - open)), () -> peacockWalk(a, s.step, s.stride, s.running));
		Moves.bird(a, s, () -> {
			double l = ease(-s.climb, 0.4, 0.85), h = a.beat(s.flap, 0.85, 1, 0.2, 0, 0);
			fan(a, t, 0, 0);
			a.move("body", 0, -h, 0);
			a.turn("body", 0.12 - 0.4 * l - 0.5 * max(0, s.climb));
			a.turn("neck_0", 0.42);
			a.turn("neck_1", 0.1);
			a.turn("head", -0.55 + 0.3 * l);
			a.turn("tail", -0.05 + 0.3 * l);
			for (int i = 0; i < 3; i++) {
				a.turn("train_" + i, 0.05 * sin(t * 9 - i * 1.1) + 0.03 * l, 0.03 * sin(t * 5 - i), 0);
			}
			Rig.both((side, k) -> {
				a.turn(side + "_leg", mix(1.2, 0.1, l));
				a.turn(side + "_shin", mix(0.3, -0.2, l));
				a.turn(side + "_foot", mix(1, 0.3, l));
			});
		});
	}

	/** 0 is shut and 1 a wheel. The feathers rise together and then spread. */
	private static void fan(Rig a, double t, double k, double rattle) {
		if (!a.has("fan")) {
			return;
		}
		a.show("fan", k > 0.03);
		for (int i = 0; i < 3; i++) {
			a.show("train_" + i, k < 0.12);
		}
		if (k <= 0.03) {
			return;
		}
		double up = ease(k, 0, 0.6), wide = 0.06 + 0.94 * ease(k, 0.25, 1), s = 0.9 + 0.1 * ease(k);
		a.turn("fan", 1.72 * (1 - up) - 0.12 * up + 0.02 * sin(t * 1.3));
		a.size("fan", s, s, s);
		for (int row = 0; row < ROWS.length; row++) {
			for (int i = 0; i < ROWS[row]; i++) {
				ModelPart p = a.part("fan_" + row + "_" + i);
				float side = p.getInitialPose().zRot();
				p.zRot = (float) (side * wide + rattle * 0.012 * sin(t * 62 + i * 2.4));
				p.xRot = (float) (rattle * 0.03 * sin(t * 57 + i * 1.7) - 0.1 * up * (1 - abs(side) / 3));
			}
		}
	}

	private static void peacockStand(Rig a, double t, double k, double rattle, double c, double p) {
		double n = p * (0.5 + 0.5 * sin(t * 10)), calm = (1 - Math.min(1, c * 3)) * (1 - p);
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t, 1.4);
		fan(a, t, k, rattle);
		a.turn("body", 0.12 * k + 0.62 * p - 0.1 * c);
		a.move("body", 0, 0.1 + 0.5 * p, 0);
		a.turn("neck_0", -0.38 * k + 0.55 * p + 0.12 * c + 0.12 * n + 0.04 * sin(t * 1.1) * calm);
		a.turn("neck_1", 0.1 * k + 0.45 * p - 0.2 * c);
		a.turn("neck_2", 0.15 * k + 0.3 * p - 0.1 * c);
		a.turn("head", 0.12 * k - 0.3 * p + 0.25 * n - 0.1 * c + 0.03 * c * sin(t * 30), 0.8 * glance(t, 0.8, 1) * calm, 0.2 * glance(t, 0.6, 2) * calm);
		a.turn("jaw", 0.5 * c);
		a.turn("tail", -0.25 * k - 0.2 * p);
		for (int i = 0; i < 3; i++) {
			a.turn("train_" + i, (i == 0 ? -0.18 * p : 0) + 0.01 * sin(t * 1.4 - i));
		}
		Rig.both((s, q) -> a.turn(s + "_fold", 0.1 * k, q * 0.22 * k, -q * 0.16 * k + q * 0.04 * k * sin(t * 40) * rattle));
		a.strut(0, 0, PEACOCK_WALK, 0);
	}

	private static void peacockWalk(Rig a, double step, double stride, double run) {
		double w = step * TURN, nod = sin(w * 2 + 0.6);
		a.wings(0, 0, 0, 0, 0);
		fan(a, 0, 0, 0);
		a.move("body", -0.25 * sin(w), 0.15 + 0.2 * cos(w * 2), 0);
		a.turn("body", 0.2 * run, 0.03 * sin(w), 0.04 * sin(w));
		a.turn("neck_0", 0.12 * nod + 0.2 * run);
		a.turn("neck_1", -0.06 * nod);
		a.turn("head", -0.07 * nod - 0.3 * run);
		a.turn("tail", -0.1);
		for (int i = 0; i < 3; i++) {
			a.turn("train_" + i, 0.012 * sin(w * 2 - i * 0.8), 0.035 * sin(w - 0.8 - i * 0.7), 0);
		}
		a.strut(step, stride, run > 0.5 ? PEACOCK_RUN : PEACOCK_WALK, 1);
	}
}
