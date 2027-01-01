package net.livingseasons.client.wild;

import static java.lang.Math.PI;
import static java.lang.Math.abs;
import static java.lang.Math.cos;
import static java.lang.Math.max;
import static java.lang.Math.sin;
import static net.livingseasons.client.wild.Moves.TURN;
import static net.livingseasons.client.wild.Moves.WALK;
import static net.livingseasons.client.wild.Moves.ease;
import static net.livingseasons.client.wild.Moves.flick;
import static net.livingseasons.client.wild.Moves.frac;
import static net.livingseasons.client.wild.Moves.glance;
import static net.livingseasons.client.wild.Moves.hold;
import static net.livingseasons.client.wild.Moves.look;
import static net.livingseasons.client.wild.Moves.mix;
import static net.livingseasons.client.wild.Moves.over;

/** How Minecraft's own animals move, made new. Filmed with tools/animals/farm.js first. */
final class FarmMoves {
	static final int EAT = 1, CALL = 2, SCRATCH = 3, PREEN = 4, SIT = 5;

	private static final Rig.Steps HEN_WALK = new Rig.Steps(0.58, 1.5, 0, 0.5), HEN_RUN = new Rig.Steps(0.42, 2.2, 0, 0.5);
	private static final Rig.Steps COW_WALK = new Rig.Steps(0.66, 1.8, WALK), COW_RUN = new Rig.Steps(0.36, 3.4, new double[]{0, 0.5, 0.12, 0.42}, -1, 0);

	private FarmMoves() {
	}

	// --- Chickens ---

	static void chicken(Rig a, WildState s) {
		double t = s.time;
		float sit = s.acts[SIT], busy = max(max(s.acts[EAT], s.acts[SCRATCH]), max(s.acts[PREEN], sit));
		henStand(a, t, s);
		look(a, s, "neck", "head", 1 - busy);
		over(a, sit, () -> henSit(a, t, s));
		over(a, s.going, () -> {
			henWalk(a, t, s.step, s.stride);
			a.turn("jaw", 0.5 * s.acts[CALL]);
			look(a, s, "neck", "head", 0.7);
		});
		over(a, s.running, () -> henRun(a, t, s.step, s.stride));
		over(a, s.air, () -> henFlap(a, t, s.flap));
	}

	private static void wobble(Rig a, double t, double k) {
		a.turn("comb", 0, 0, 0.25 * k * sin(t * 13));
		Rig.both((s, q) -> a.turn(s + "_wattle", 0.3 * k * sin(t * 11 + q), 0, q * 0.2 * k * sin(t * 9)));
	}

	/** It looks here and there in small jerks, and maybe picks grain, rakes the ground, tidies its feathers or clucks. */
	private static void henStand(Rig a, double t, WildState s) {
		double p = s.acts[EAT], k = s.acts[SCRATCH], r = s.acts[PREEN], c = s.acts[CALL];
		double pick = p * (0.35 + 0.65 * max(0, sin(t * 14)) * hold(frac(t / 1.6), 0.05, 0.15, 0.6, 0.7)), free = (1 - p) * (1 - k) * (1 - r), b = 1 + 0.015 * sin(t * 3);
		a.wings(0, 0, 0, 0, 0);
		a.size("body", b, b, 1);
		a.turn("body", 0.55 * p + 0.25 * k + 0.05 * r);
		a.move("body", 0, 0.3 * p, 0);
		a.turn("neck", 0.6 * p + 0.55 * k - 0.35 * c - 0.1 * r, 1.5 * r, 0);
		a.turn("head", 0.15 * p + 0.45 * pick + 0.1 * k + 0.2 * c * max(0, sin(t * 9)) + 0.5 * r + 0.2 * r * sin(t * 17), 0.9 * glance(t, 1.6, 1) * free + 1.1 * r, 0.35 * glance(t, 1.3, 2) * free);
		a.turn("jaw", 0.5 * c * max(0, sin(t * 9)) + 0.3 * pick);
		a.turn("tail", -0.2 * p + 0.15 * flick(t, 2.3, 0.8, 0.3), 0.2 * sin(t * 30) * flick(t, 3.7, 1.5, 0.4), 0);
		wobble(a, t, 0.3 + 0.7 * max(p, c));
		Rig.both((q, w) -> a.turn(q + "_fold", 0, 0, -w * (0.12 * flick(t, 4.1, 2.2, 0.4) + (w > 0 ? 0.3 * r : 0))));
		for (int i = 0; i < 2; i++) { // one foot rakes, then the other
			double u = frac(t / 0.36), on = (long) Math.floor(t / 1.1) % 2 == i ? k : 0;
			double back = on * (u < 0.45 ? mix(-2, 2.6, u / 0.45) : mix(2.6, -2, (u - 0.45) / 0.55)), up = on * (u < 0.45 ? 0.15 : 1.3 * sin((u - 0.45) / 0.55 * PI));
			a.lift(i, up, back, 0.5 * up);
		}
	}

	/** The head stays where it is while the body walks on below it, and then jerks forward, once for every step. */
	private static void henWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN, u = frac(step * 2 + 0.1), go = u < 0.68 ? mix(0.5, -0.5, u / 0.68) : mix(-0.5, 0.5, ease(u, 0.68, 1)), g = Math.clamp(stride * 8 / a.scale * 0.55, 0, 1.9) * go;
		a.wings(0, 0, 0, 0, 0);
		a.move("body", 0.3 * sin(w), 0.25 * cos(w * 2), 0);
		a.turn("body", 0.04 * sin(w * 2), 0.04 * sin(w), 0.07 * sin(w));
		a.turn("neck", -0.16 * g);
		a.move("neck", 0, 0.1 * abs(g), -0.35 * g);
		a.turn("head", 0.16 * g - 0.04 * sin(w * 2));
		a.move("head", 0, 0, -0.3 * g);
		a.turn("tail", 0.1 * sin(w * 2 - 0.6), 0.1 * sin(w), 0);
		wobble(a, t, 0.9);
		a.strut(step, stride, HEN_WALK, 1);
	}

	/** With its neck out and its wings a bit open. */
	private static void henRun(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.wings(0, 0, 0, 0, 0);
		Rig.both((q, k) -> a.turn(q + "_fold", 0.1, 0, -k * (0.3 + 0.08 * sin(w * 2))));
		a.move("body", 0.25 * sin(w), 0.5 * sin(w * 2), 0);
		a.turn("body", 0.22, 0, 0.12 * sin(w));
		a.turn("neck", 0.45 + 0.06 * sin(w * 2));
		a.turn("head", -0.6 - 0.05 * sin(w * 2));
		a.turn("tail", 0.1 + 0.12 * sin(w * 2));
		wobble(a, t, 1.4);
		a.strut(step, stride, HEN_RUN, 1);
	}

	/** It falls slowly, and beats its wings as fast as it can. */
	private static void henFlap(Rig a, double t, double flap) {
		double h = a.beat(flap, 0.95, 1, 0.25, 0, 0);
		a.move("body", 0, -h * 0.5, 0);
		a.turn("body", -0.25 + 0.04 * sin(t * 40));
		a.turn("neck", -0.15);
		a.turn("head", 0.2);
		a.turn("tail", 0.35);
		a.turn("jaw", 0.3 * max(0, sin(t * 12)));
		wobble(a, t, 1.5);
		Rig.both((q, k) -> {
			a.turn(q + "_leg", -0.35 + 0.25 * sin(t * 22 + k), 0, k * 0.1);
			a.turn(q + "_foot", 0.5);
		});
	}

	/** A ball of feathers for the night, and the head drops now and then. */
	private static void henSit(Rig a, double t, WildState s) {
		double b = 1.06 + 0.015 * sin(t * 2), nod = ease(frac(t / 7), 0.3, 0.7) * (1 - ease(frac(t / 7), 0.72, 0.76));
		a.wings(0, 0, 0, 0, 0);
		a.size("body", b, 1, b);
		a.move("body", 0, 2.9, 0);
		a.turn("neck", 0.1 + 0.2 * nod);
		a.move("neck", 0, 0.9, 0);
		a.turn("head", 0.25 * nod, 0.3 * glance(t, 0.3, 1) * (1 - nod), 0);
		a.turn("jaw", 0.4 * s.acts[CALL]);
		Rig.both((q, k) -> {
			a.turn(q + "_leg", -1.1 - a.part(q + "_leg").xRot);
			a.turn(q + "_shin", 1.7 - a.part(q + "_shin").xRot);
			a.turn(q + "_foot", -0.4 - a.part(q + "_foot").xRot);
		});
	}

	// --- Cows and mooshrooms ---

	static void cow(Rig a, WildState s) {
		double t = s.time;
		float eat = s.acts[EAT], call = s.acts[CALL];
		cowStand(a, t, eat, call);
		look(a, s, "neck", "head", 1 - eat);
		over(a, s.going, () -> {
			cowWalk(a, t, s.step, s.stride);
			low(a, t, call);
			look(a, s, "neck", "head", 0.7);
		});
		over(a, s.running, () -> cowRun(a, s.step, s.stride, s.isBaby ? 0.9 : 0));
	}

	private static void low(Rig a, double t, double call) {
		a.turn("neck", -0.3 * call);
		a.turn("head", -0.25 * call);
		a.turn("jaw", 0.55 * call);
	}

	/** Chews the cud, or pulls at the grass. */
	private static void cowStand(Rig a, double t, double k, double call) {
		double pull = hold(frac(t / 0.8), 0.35, 0.55, 0.6, 0.9), free = (1 - k) * (1 - call);
		Moves.breathe(a, "chest", t, 1);
		a.turn("body", 0.13 * k);
		a.move("body", 0, 0.25 + 0.8 * k, 0);
		a.turn("neck", 1.25 * k - 0.05 * free, 0.25 * glance(t, 0.4, 1) * free, 0);
		a.move("neck", 0, 2.2 * k, -0.6 * k);
		a.move("head", 0, 0, -1.2 * k);
		a.turn("head", -0.2 * k - 0.13 * pull * k, 0.1 * sin(t * 1.5) * k + 0.3 * glance(t, 0.5, 2) * free, 0.1 * pull * k);
		a.turn("jaw", 0.22 * (1 - pull) * k + 0.08 * free * (1 + sin(t * 5)), 0.15 * sin(t * 5) * free, 0);
		low(a, t, call * (1 - k));
		Rig.both((s, q) -> a.turn(s + "_ear", 0.15 * flick(t + q * 0.3, 2.9, 0.8), 0, q * 0.25 * flick(t + q * 0.2, 3.7, 1.4)));
		tail(a, t);
		hair(a, t, 0.3);
		a.plant(null, new double[]{0, 0, -2.4 * k}, null, new double[]{0, 0, 1.2 * k});
	}

	private static void tail(Rig a, double t) {
		double s = hold(frac(t / 2.6), 0.3, 0.4, 0.75, 0.95);
		a.turn("tail", 0.08 + 0.3 * s, 0, 0.1 * sin(t * 2.4) + 0.75 * s * sin(t * 7.5));
		a.turn("tail_tip", 0.1, 0, 0.12 * sin(t * 2.4 - 0.8) + 0.9 * s * sin(t * 7.5 - 1.1));
	}

	/** Long hair, humps and mushrooms follow a little late. */
	private static void hair(Rig a, double t, double k) {
		Rig.both((s, q) -> {
			a.turn(s + "_skirt", 0, 0, q * 0.12 * k * sin(t * 5));
			a.turn(s + "_skirt_back", 0, 0, q * 0.12 * k * sin(t * 5 - 0.8));
		});
		a.turn("bib", 0.15 * k * sin(t * 5 + 1));
		a.turn("mane", 0.15 * k * sin(t * 5 + 2));
		a.turn("hump", 0, 0, 0.05 * k * sin(t * 5));
		for (int i = 0; i < 4; i++) {
			a.turn("shroom_" + i, 0.13 * k * sin(t * 5.3 - i * 0.7), 0, 0.1 * k * sin(t * 2.65 + i));
		}
	}

	private static void cowWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0.25 * sin(w), 0.3 * cos(w * 2) + 0.1, 0);
		a.turn("body", 0.01 * sin(w * 2), 0, 0.03 * sin(w));
		a.turn("chest", 0, 0.035 * sin(w), 0);
		a.turn("rump", 0, -0.05 * sin(w), -0.03 * sin(w + 0.4));
		a.turn("udder", 0, 0, 0.09 * sin(w - 0.9));
		a.turn("neck", 0.12 + 0.08 * sin(w * 2 + 0.5), -0.04 * sin(w), 0);
		a.turn("head", 0.04 - 0.04 * sin(w * 2 + 0.1), 0, -0.03 * sin(w));
		a.turn("jaw", 0.05 + 0.05 * sin(t * 5), 0.12 * sin(t * 5 + 1.2), 0);
		tail(a, t);
		hair(a, w * 2 / 5, 0.8);
		a.gait(step, stride, COW_WALK, 1);
	}

	/** A heavy gallop. Calves kick out behind as well. */
	private static void cowRun(Rig a, double step, double stride, double kick) {
		double w = step * TURN;
		a.move("body", 0, 0.4 - 1.9 * max(0, sin(w - 0.9)) + 0.5 * cos(w), 0);
		a.turn("body", -0.1 * sin(w - 0.25) + 0.2 * kick * sin(w));
		a.turn("chest", -0.06 * cos(w - 0.5));
		a.turn("rump", 0.12 * cos(w - 0.5));
		a.turn("neck", 0.1 + 0.12 * sin(w));
		a.turn("head", -0.05 - 0.1 * sin(w - 0.4));
		a.turn("tail", 1 + 0.9 * kick + 0.3 * sin(w), 0.3 * sin(w * 0.5), 0);
		a.turn("tail_tip", 0.3 * sin(w - 1));
		a.turn("udder", 0, 0, 0.15 * sin(w));
		Rig.both((s, q) -> a.turn(s + "_ear", -0.4, 0, -q * 0.3 * sin(w)));
		hair(a, w / 5, 1.5);
		a.gait(step, stride, COW_RUN, 1);
	}
}
