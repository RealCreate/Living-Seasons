package net.livingseasons.client.wild;

import net.livingseasons.wild.Beaver;
import net.livingseasons.wild.Crocodile;
import net.livingseasons.wild.Duck;
import net.livingseasons.wild.Heron;
import net.livingseasons.wild.Kingfisher;
import net.livingseasons.wild.Otter;
import net.livingseasons.wild.Swan;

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
import static net.livingseasons.client.wild.Moves.whiskers;

/** How the animals of rivers and swamps move. See {@link Moves}. */
final class RiverMoves {
	private static final Rig.Steps CROC_WALK = new Rig.Steps(0.68, 1.7, 0, 0.5, 0.5, 0), CROC_RUN = new Rig.Steps(0.52, 1.7, 0, 0.5, 0.5, 0);
	private static final Rig.Steps OTTER_WALK = new Rig.Steps(0.62, 1.3, WALK), OTTER_RUN = new Rig.Steps(0.4, 2.2, 0, 0.5, 0.06, 0.56), BEAVER_WALK = new Rig.Steps(0.64, 1.4, WALK);
	private static final Rig.Steps DUCK_WALK = new Rig.Steps(0.62, 1.3, 0, 0.5), SWAN_WALK = new Rig.Steps(0.64, 1.8, 0, 0.5), HERON_WALK = new Rig.Steps(0.66, 5, 0, 0.5);

	private RiverMoves() {
	}

	// --- Crocodile ---

	static void crocodile(Rig a, WildState s) {
		double t = s.time;
		crocLie(a, t, s.acts[Crocodile.GAPE], s.acts[Crocodile.HISS]);
		over(a, s.going, () -> crocWalk(a, s.step, s.stride, s.running));
		over(a, s.swim, () -> crocSwim(a, t, s.flap, s.power, s.climb));
		over(a, s.acts[Crocodile.SNAP], () -> crocSnap(a, Math.min(1, s.since[Crocodile.SNAP] / 0.95), s.water));
	}

	/** A wave runs from the shoulders to the end of the tail. */
	private static void crocTail(Rig a, double w, double k, double base) {
		for (int i = 0; i < 5; i++) {
			a.turn("tail_" + i, base, k * (0.55 + 0.16 * i) * sin(w - 0.55 * i), 0);
		}
	}

	private static void crocLie(Rig a, double t, double gape, double hiss) {
		double b = 1 + 0.014 * sin(t * 1.1), flat = 1.5 * (1 - hiss), side = glance(t, 0.12, 2);
		a.size("body", b, b, 1);
		a.move("body", 0, 2.1 - 0.9 * hiss, 0);
		a.turn("chest", -0.05 * gape - 0.1 * hiss);
		a.turn("neck", -0.06 * gape - 0.08 * hiss, 0.1 * side, 0);
		a.turn("head", -0.34 * gape - 0.14 * hiss, 0.16 * side, 0);
		a.turn("jaw", 0.42 * gape + 0.3 * hiss + 0.03 * hiss * sin(t * 30));
		for (int i = 0; i < 5; i++) {
			a.turn("tail_" + i, i == 0 ? -0.05 : 0, 0.09 + 0.05 * sin(t * 0.5 - i * 0.7) + hiss * 0.2 * sin(t * 5 - i * 0.8), 0);
		}
		a.plant(new double[]{flat, 0, 1.6}, new double[]{flat, 0, 0.6}, new double[]{-flat, 0, 1.6}, new double[]{-flat, 0, 0.6});
	}

	private static void crocWalk(Rig a, double step, double stride, double run) {
		double w = step * TURN;
		a.move("body", 0.5 * sin(w), -1.1 - 0.6 * run + 0.25 * sin(w * 2), 0);
		a.turn("body", -0.02, 0.1 * sin(w), 0.05 * sin(w - 0.5));
		a.turn("chest", 0, -0.16 * sin(w), 0);
		a.turn("neck", 0, -0.06 * sin(w), 0);
		a.turn("head", -0.05, 0.08 * sin(w), 0);
		crocTail(a, w - 1, 0.3, -0.03);
		a.turn("tail_0", 0.1);
		a.gait(step, stride, run > 0.5 ? CROC_RUN : CROC_WALK, 1);
	}

	/** Out of the water in one bound, and the jaws shut. */
	private static void crocSnap(Rig a, double u, boolean water) {
		double open = hold(u, 0.05, 0.3, 0.5, 0.58), up = hold(u, 0.1, 0.42, 0.62, 0.95) * (water ? 1 : 0.45);
		a.move("body", 0, 1.6 - 1.4 * up, -4 * up);
		a.turn("body", -0.3 * up);
		a.turn("chest", -0.16 * up);
		a.turn("neck", -0.1 * up, 0.3 * sin(u * 26) * hold(u, 0.58, 0.64, 0.9, 1), 0);
		a.turn("head", -0.5 * open - 0.05 * up);
		a.turn("jaw", 0.62 * open);
		crocTail(a, u * 9, 0.3, 0);
		a.turn("tail_0", 0.22 * up);
		a.plant();
	}

	/** Legs along the body, all the work is done by the tail. */
	private static void crocSwim(Rig a, double t, double beat, double power, double climb) {
		double w = beat * TURN, k = 0.35 + 0.65 * power;
		a.move("body", 0, -1 + 0.2 * sin(t), 0);
		a.turn("body", -climb, 0.05 * sin(w) * k, 0);
		a.turn("chest", 0, -0.07 * sin(w + 0.6) * k, 0);
		a.turn("head", -0.03, -0.05 * sin(w + 1) * k, 0);
		crocTail(a, w - 0.7, 0.5 * k, 0);
		Rig.both((s, q) -> {
			a.turn(s + "_front", 1.25, 0, -q * 0.28);
			a.turn(s + "_front_low", 0.15);
			a.turn(s + "_front_foot", 1);
			a.turn(s + "_hind", 1.3, 0, -q * 0.22);
			a.turn(s + "_hind_low", 0.1);
			a.turn(s + "_hind_foot", 1.1);
		});
	}

	// --- Otter ---

	static void otter(Rig a, WildState s) {
		double t = s.time;
		otterStand(a, t, s.acts[Otter.STAND]);
		look(a, s, "neck", "head", 0.5 * (1 - s.acts[Otter.STAND]));
		over(a, s.going, () -> otterRun(a, s.step, s.stride, s.running));
		over(a, s.swim, () -> otterSwim(a, t, s.flap, s.power, s.climb));
		over(a, s.acts[Otter.FLOAT], () -> otterFloat(a, t, s.fish));
		a.show("fish", s.fish);
	}

	private static void otterTail(Rig a, double w, double k, double base) {
		for (int i = 0; i < 3; i++) {
			a.turn("tail_" + i, base + k * sin(w - 0.8 * i), 0.14 * k * sin(w * 0.5 - i), 0);
		}
	}

	private static void otterStand(Rig a, double t, double up) {
		double n = glance(t, 0.6, 3);
		breathe(a, "chest", t * 1.6, 1.5);
		a.move("body", 0, 0.2 - 1.6 * up, 2.4 * up);
		a.turn("body", -1.08 * up);
		a.turn("chest", -0.16 * up);
		a.turn("neck", 0.34 * up);
		a.turn("head", 0.86 * up + 0.1 * sin(t * 1.3), 0.7 * n, 0.15 * n);
		a.turn("tail_0", 1.3 * up);
		a.turn("tail_1", -0.15 * up);
		otterTail(a, t * 1.4, 0.07, 0);
		whiskers(a, t);
		a.plant();
		if (up > 0.02) {
			Rig.both((s, q) -> a.hang(s + "_front", 0.5, -0.6, 0.8, ease(up, 0.05, 0.6)));
		}
	}

	/** An arched back that closes and stretches, as all weasels run. */
	private static void otterRun(Rig a, double step, double stride, double k) {
		double w = step * TURN;
		a.move("body", 0, -0.4 - 1.5 * k * max(0, sin(w - 0.9)) + 0.2 * sin(w * 2) * (1 - k), 0);
		a.turn("body", -0.26 * k * sin(w - 0.2) + 0.05, 0.08 * (1 - k) * sin(w), 0);
		a.turn("chest", 0.42 * k * cos(w - 0.4) + 0.06, -0.12 * (1 - k) * sin(w), 0);
		a.turn("neck", -0.18 * k * cos(w - 0.4));
		a.turn("head", -0.16 * k * cos(w - 0.5) + 0.16 * k * sin(w - 0.2));
		otterTail(a, w - 0.8, mix(0.07, 0.22, k), -0.06);
		a.gait(step, stride, k > 0.5 ? OTTER_RUN : OTTER_WALK, 1);
	}

	private static void otterSwim(Rig a, double t, double beat, double power, double climb) {
		double w = beat * TURN, k = 0.4 + 0.6 * power;
		a.move("body", 0, -2 + 0.7 * sin(w) * k, 0);
		a.turn("body", -climb + 0.14 * cos(w) * k, 0, 0.2 * sin(t * 0.9));
		a.turn("chest", -0.2 * cos(w + 0.7) * k);
		a.turn("neck", 0.1 - 0.08 * cos(w + 1) * k);
		a.turn("head", -0.06);
		otterTail(a, w - 0.9, 0.34 * k, 0.1);
		Rig.both((s, q) -> {
			a.turn(s + "_front", 1.2, 0, -q * 0.1);
			a.turn(s + "_front_foot", 0.9);
			a.turn(s + "_hind", 1.1 + 0.3 * sin(w + q * 0.4) * k);
			a.turn(s + "_hind_low", 0.3);
			a.turn(s + "_hind_foot", 0.9 + 0.5 * sin(w - 0.8 + q * 0.4) * k);
		});
	}

	/** On its back, with lunch on its belly. */
	private static void otterFloat(Rig a, double t, boolean fish) {
		double n = sin(t * 7), eat = fish ? hold(frac(t / 4) * 4, 0.3, 0.7, 3, 3.5) : 0;
		a.move("body", 0, 1.2 + 0.4 * sin(t * 1.3), 0);
		a.turn("body", 0.12 + 0.03 * sin(t * 1.3), 0, PI + 0.08 * sin(t * 0.8));
		a.turn("chest", 0.2);
		a.turn("neck", 0.46 + 0.2 * eat);
		a.turn("head", 0.34 + 0.1 * n * eat, 0.35 * glance(t, 0.5, 2) * (1 - eat), 0);
		a.turn("jaw", 0.22 * eat * (0.5 + 0.5 * n));
		otterTail(a, t * 1.8, 0.1, 0.1);
		whiskers(a, t);
		Rig.both((s, q) -> {
			a.turn(s + "_front", -0.75 - 0.25 * eat + 0.08 * n * q * eat, 0, q * 0.34);
			a.turn(s + "_front_low", -0.9);
			a.turn(s + "_front_foot", 0.5);
			a.turn(s + "_hind", 0.55 + 0.2 * sin(t * 1.8 + q), 0, -q * 0.25);
			a.turn(s + "_hind_foot", 0.5 + 0.25 * sin(t * 1.8 + q));
		});
	}

	// --- Beaver ---

	static void beaver(Rig a, WildState s) {
		double t = s.time, slap = hold(s.since[Beaver.SLAP], 0, 0.3, 0.36, 0.46) * s.acts[Beaver.SLAP];
		beaverStand(a, t, s.acts[Beaver.GNAW]);
		look(a, s, "chest", "head", 0.4 * (1 - s.acts[Beaver.GNAW]));
		over(a, s.going, () -> beaverWalk(a, t, s.step, s.stride));
		over(a, s.swim, () -> beaverSwim(a, s.flap, s.power, s.climb));
		a.turn("tail", 1.1 * slap);
		a.turn("tail_flat", 0.35 * slap);
		a.turn("body", 0.2 * slap);
		a.show("stick", s.stick);
	}

	private static void beaverStand(Rig a, double t, double g) {
		double n = sin(t * 19) * g;
		breathe(a, "body", t * 1.4, 1.5);
		a.move("body", 0, -1.5 * g, 2.2 * g);
		a.turn("body", -0.72 * g);
		a.turn("chest", -0.12 * g);
		a.turn("head", 0.42 * g + 0.07 * n, 0.6 * glance(t, 0.4, 1) * (1 - g) + 0.22 * sin(t * 1.9) * g, 0.36 * g);
		a.turn("jaw", 0.16 * g * (1 + n));
		a.turn("tail", 0.7 * g);
		a.turn("tail_flat", 0.12 * g);
		whiskers(a, t);
		Rig.both((s, k) -> a.turn(s + "_ear", 0, k * 0.5 * flick(t + k * 0.3, 2.6, 1, 0.3), 0));
		a.plant();
		if (g > 0.02) {
			Rig.both((s, q) -> a.hang(s + "_front", -0.55 + 0.06 * n * q, -0.5, 0.3, ease(g, 0.05, 0.7)));
		}
	}

	private static void beaverWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", -0.5 * sin(w), -0.2 + 0.25 * sin(w * 2), 0);
		a.turn("body", 0.02 * sin(w * 2), 0.06 * sin(w), 0.11 * sin(w));
		a.turn("chest", 0, -0.07 * sin(w), -0.05 * sin(w));
		a.turn("head", -0.03 * sin(w * 2), 0, -0.05 * sin(w));
		a.turn("tail", 0.02, 0.12 * sin(w - 0.8), 0);
		a.turn("tail_flat", 0.05 * sin(w * 2), 0.12 * sin(w - 1.3), 0);
		whiskers(a, t);
		a.gait(step, stride, BEAVER_WALK, 1);
	}

	private static void beaverSwim(Rig a, double beat, double power, double climb) {
		double w = beat * TURN, k = 0.4 + 0.6 * power;
		a.move("body", 0, -1 + 0.25 * sin(w), 0);
		a.turn("body", -climb - 0.04, 0.03 * sin(w * 0.5), 0);
		a.turn("head", -0.1 + 0.03 * sin(w));
		a.turn("tail", 0.1 + 0.2 * sin(w - 0.6) * k);
		a.turn("tail_flat", 0.3 * sin(w - 1.3) * k);
		Rig.both((s, q) -> {
			a.turn(s + "_front", 0.9, 0, -q * 0.1);
			a.turn(s + "_front_low", -0.9);
			a.turn(s + "_front_foot", 0.8);
			a.turn(s + "_hind", 0.7 + 0.55 * sin(w + q * PI / 2) * k);
			a.turn(s + "_hind_low", 0.3);
			a.turn(s + "_hind_foot", 0.6 + 0.6 * sin(w - 1 + q * PI / 2) * k);
		});
	}

	// --- Ducks ---

	static void duck(Rig a, WildState s) {
		double t = s.time, w = s.step * TURN, go = s.going, r = sin(w - 0.3) * go;
		double tip = s.acts[Duck.TIP], pr = s.acts[Duck.PREEN], call = s.acts[Duck.CALL], free = (1 - tip) * (1 - pr), paddle = t * 9;
		a.wings(0, 0, 0, 0, 0);
		if (s.water) {
			a.move("body", 0, 2.6 + 0.16 * sin(t * 2.1) - 1.2 * tip, 0);
			a.turn("body", 1.45 * tip + 0.03 * sin(t * 2.1) - 0.1 * call, 0, 0.03 * sin(t * 1.3));
			Rig.both((side, q) -> {
				double k = tip > 0.5 ? 1.2 : 0.25 + 0.75 * go;
				a.turn(side + "_leg", 0.5 + 0.65 * sin(paddle + q * PI / 2) * k);
				a.turn(side + "_shin", 0.2);
				a.turn(side + "_foot", 0.5 + 0.6 * sin(paddle - 0.9 + q * PI / 2) * k);
			});
		} else {
			a.move("body", -0.45 * r, 0.15 - 0.25 * abs(cos(w)) * go, 0);
			a.turn("body", 0.02, 0.1 * sin(w) * go, 0.13 * r);
			a.strut(s.step, s.stride * go, DUCK_WALK, go);
		}
		a.turn("neck", 0.05 + 0.5 * tip - 0.5 * pr + 0.08 * sin(w * 2) * go - 0.12 * call, 1.1 * pr, 0);
		a.turn("head", 0.35 * tip + 0.5 * pr + 0.14 * sin(t * 15) * (pr + 0.5 * tip) - 0.1 * call - 0.08 * sin(w * 2) * go, 1.3 * pr + 0.5 * glance(t, 0.6, 2) * free, -0.12 * r);
		a.turn("jaw", 0.34 * call * (0.5 + 0.5 * sin(t * 20)) + 0.12 * tip * sin(t * 20));
		a.turn("tail", -0.15 - 0.25 * tip, 0.5 * flick(t, 2.4, 0.6, 0.5) * sin(t * 26) + 0.25 * sin(w * 2) * go, 0);
		Moves.bird(a, s, () -> {
			double land = ease(-s.climb, 0.35, 0.85), h = a.beat(s.flap, mix(0.72, 0.9, land), 1, 0.12 + 0.1 * land, 0, 0), up = max(0, s.climb) * 0.6;
			a.move("body", 0, -h * 0.9, 0);
			a.turn("body", 0.04 - 0.6 * land - up);
			a.turn("neck", mix(0.95, 0.5, land));
			a.turn("head", mix(-0.95, 0.1, land) + up);
			Rig.both((side, q) -> {
				a.turn(side + "_leg", mix(1.35, -0.35, land));
				a.turn(side + "_foot", mix(1.2, -0.3, land));
			});
			a.turn("tail", -0.25 * land);
		});
		a.show("curl", s.skin == 0);
	}

	// --- Swan ---

	static void swan(Rig a, WildState s) {
		double t = s.time, w = s.step * TURN, go = s.going, r = sin(w - 0.3) * go, paddle = t * 4.2;
		double proud = s.acts[Swan.PROUD], dip = s.acts[Swan.DIP], call = s.acts[Swan.CALL];
		a.wings(0, 0, 0, 0, 0);
		if (s.water) {
			a.move("body", 0, 3.4 + 0.2 * sin(t * 1.5), 0);
			a.turn("body", 0.02 * sin(t * 1.5), 0, 0.02 * sin(t * 1.1));
			Rig.both((side, q) -> {
				double k = 0.2 + 0.8 * go;
				a.turn(side + "_leg", 0.4 + 0.6 * sin(paddle + q * PI / 2) * k);
				a.turn(side + "_foot", 0.6 + 0.5 * sin(paddle - 0.9 + q * PI / 2) * k);
			});
		} else {
			a.move("body", -0.7 * r, -0.3 * abs(cos(w)) * go, 0);
			a.turn("body", 0, 0.06 * sin(w) * go, 0.09 * r);
			a.strut(s.step, s.stride * go, SWAN_WALK, go);
		}
		a.turn("neck", -0.18 * proud + 0.04 * sin(w * 2) * go + 1.45 * dip - 0.1 * call);
		a.turn("neck_mid", 0.1 * proud + 0.03 * sin(t * 1.1) + 0.62 * dip);
		a.turn("neck_top", 0.34 * proud + 0.8 * dip - 0.12 * call);
		a.turn("head", 0.1 * proud - 0.5 * dip + 0.1 * dip * sin(t * 11) - 0.15 * call, 0.5 * glance(t, 0.35, 1) * (1 - dip) * (1 - proud), -0.08 * r);
		a.turn("jaw", 0.3 * call * (0.5 + 0.5 * sin(t * 13)) + 0.22 * proud);
		a.turn("tail", -0.1, 0.4 * flick(t, 3.1, 1, 0.5) * sin(t * 22) + 0.1 * sin(w * 2) * go, 0);
		Rig.both((side, q) -> {
			a.turn(side + "_fold", 0.17 * proud, q * 0.2 * proud, -q * 0.3 * proud);
			a.move(side + "_fold", q * 0.8 * proud, -0.9 * proud, 0);
		});
		Moves.bird(a, s, () -> {
			double land = ease(-s.climb, 0.35, 0.85), h = a.beat(s.flap, 0.68 * mix(0.5, 1, s.power), 1, 0.14, 0, 0);
			a.move("body", 0, -h * 1.6, 0);
			a.turn("body", 0.03 * h - 0.4 * land - 0.5 * max(0, s.climb));
			a.turn("neck", mix(1.0, 0.7, land) - 0.05 * h);
			a.turn("neck_mid", 0.36);
			a.turn("neck_top", 0.12 + 0.03 * h);
			a.turn("head", -1.35 + 0.03 * h + 0.3 * land);
			Rig.both((side, q) -> {
				a.turn(side + "_leg", mix(1.35, -0.3, land));
				a.turn(side + "_foot", mix(1.25, -0.35, land));
			});
			a.turn("tail", -0.2 * land - 0.05 * h);
		});
	}

	// --- Heron ---

	private static void heronNeck(Rig a, double coil) {
		a.turn("neck", -0.15 * coil);
		a.turn("neck_mid", 0.95 * coil);
		a.turn("neck_top", -1.35 * coil);
		a.turn("head", 0.55 * coil);
	}

	static void heron(Rig a, WildState s) {
		double t = s.time, k = s.acts[Heron.STRIKE], now = s.since[Heron.STRIKE];
		double hit = now < 1.95 ? ease(now, 1.72, 1.86) : 1 - ease(now, 2.05, 2.6);
		heronStand(a, t, k * hold(now, 0, 0.9, 2.1, 2.7), k * hit, k * hold(now, 2.8, 3.1, 3.9, 4.3), s.acts[Heron.ONE]);
		over(a, s.going, () -> heronWalk(a, s.step, s.stride));
		if (s.water) { // keeps its belly dry
			a.move("body", 0, -1.2, 0);
		}
		Moves.bird(a, s, () -> {
			double land = ease(-s.climb, 0.4, 0.85), h = a.beat(s.flap, 0.78 * mix(0.3, 1, s.power), 1, 0.1, 0.16, 0.05);
			a.move("body", 0, -h * 1.7, 0);
			a.turn("body", 0.42 - 0.6 * land - 0.5 * max(0, s.climb));
			heronNeck(a, mix(1.3, 0.45, land));
			a.turn("neck", 0.1 + 0.04 * h);
			a.turn("head", 0.1 - 0.35 * (1 - land));
			Rig.both((side, q) -> {
				a.turn(side + "_leg", mix(1.16, 0.15, land));
				a.turn(side + "_shin", mix(0.05, -0.3, land));
				a.turn(side + "_foot", mix(1.3, 0.2, land));
			});
			a.turn("tail", 0.35 * land);
		});
		a.show("fish", s.fish);
	}

	private static void heronStand(Rig a, double t, double aim, double hit, double gulp, double one) {
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t, 1.2);
		heronNeck(a, 0.55 * one + 0.35 * aim * (1 - hit));
		a.turn("body", 0.24 * aim + 0.5 * hit);
		a.turn("neck", 0.15 * aim + 0.62 * hit - 0.2 * gulp);
		a.turn("neck_mid", 0.22 * hit + 0.2 * aim);
		a.turn("neck_top", 0.4 * hit - 0.1 * gulp);
		a.turn("head", 0.28 * aim + 0.1 * hit - 0.75 * gulp, 0.45 * glance(t, 0.3, 1) * (1 - aim) * (1 - hit), 0);
		a.turn("jaw", 0.18 * max(gulp * (0.5 + 0.5 * sin(t * 9)), hold(hit, 0.3, 0.5, 0.8, 0.95)));
		a.turn("crest", -0.2 * hit + 0.05 * sin(t * 1.7));
		a.turn("plumes", 0.06 * sin(t * 1.3));
		a.strut(0, 0, HERON_WALK, 0);
		if (one > 0.02) {
			a.part("right_leg").xRot = (float) mix(a.part("right_leg").xRot, -0.75, one);
			a.part("right_shin").xRot = (float) mix(a.part("right_shin").xRot, 2.2, one);
			a.part("right_foot").xRot = (float) mix(a.part("right_foot").xRot, 0.5, one);
		}
	}

	/** One slow step after the other. The head stays where it is and then follows at once. */
	private static void heronWalk(Rig a, double step, double stride) {
		double w = step * TURN, u = frac(step * 2), d = ease(u, 0.55, 0.95) - u;
		a.wings(0, 0, 0, 0, 0);
		a.move("body", -0.25 * sin(w), -0.2 * cos(w * 2), 0);
		a.turn("body", 0.06 + 0.02 * sin(w * 2));
		heronNeck(a, 0.22);
		a.turn("neck", 0.1 - 0.22 * d);
		a.turn("neck_mid", 0.14 * d);
		a.turn("head", 0.12 + 0.1 * d);
		a.turn("plumes", 0.08 * sin(w - 0.6));
		a.strut(step, stride, HERON_WALK, 1);
	}

	// --- Kingfisher ---

	static void kingfisher(Rig a, WildState s) {
		double t = s.time, bob = flick(t, 1.3, 0.4, 0.28), beat = s.acts[Kingfisher.BEAT], hit = beat * hold(frac(t * 1.7), 0.1, 0.3, 0.36, 0.5);
		a.wings(0, 0, 0, 0, 0);
		breathe(a, "body", t * 2, 1.5);
		a.move("body", 0, -0.5 * bob, 0);
		a.turn("body", 0.2 * hit);
		a.turn("head", -0.1 * bob, 0.9 * glance(t, 0.9, 1) * (1 - beat) + hit - 0.5 * beat, 0.2 * glance(t, 0.7, 2) * (1 - beat));
		a.turn("tail", -0.5 * flick(t, 1.3, 0.55, 0.3));
		a.turn("crest", -0.3 * beat - 0.2 * bob);
		Rig.both((side, k) -> a.turn(side + "_leg", -0.2 * hit));
		Moves.bird(a, s, () -> {
			double dive = ease(-s.climb, 0.45, 0.8), h = 0;
			if (dive > 0.6) {
				a.wings(0.5, -0.1, 0.2, 1.1, 0);
			} else {
				h = a.beat(s.flap, 0.8, 1, 0.15, 0, 0);
			}
			a.move("body", 0, -h * 0.5, 0);
			a.turn("body", 0.55 + 0.95 * dive - 0.6 * max(0, s.climb));
			a.turn("head", -0.55 * (1 - dive) + 0.6 * max(0, s.climb));
			a.turn("tail", 0.1);
			a.turn("crest", 0.3 * dive);
			Rig.both((side, k) -> {
				a.turn(side + "_leg", 1.1);
				a.turn(side + "_foot", 0.9);
			});
		});
		a.show("fish", s.fish);
	}
}
