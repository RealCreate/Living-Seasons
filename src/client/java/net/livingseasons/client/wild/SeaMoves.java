package net.livingseasons.client.wild;

import net.livingseasons.wild.Ray;
import net.livingseasons.wild.Seahorse;
import net.livingseasons.wild.Shark;
import net.livingseasons.wild.Whale;

import static java.lang.Math.cos;
import static java.lang.Math.sin;
import static net.livingseasons.client.wild.Moves.TURN;
import static net.livingseasons.client.wild.Moves.ease;
import static net.livingseasons.client.wild.Moves.frac;
import static net.livingseasons.client.wild.Moves.glance;
import static net.livingseasons.client.wild.Moves.hold;
import static net.livingseasons.client.wild.Moves.mix;

/** How everything in the sea moves. See {@link Moves}. */
final class SeaMoves {
	private SeaMoves() {
	}

	/** Whales and orcas: a wave up and down, from the shoulders to the flukes. */
	static void whale(Rig a, WildState s) {
		double t = s.time, w = s.flap * TURN, k = 0.45 + 0.55 * s.power;
		double up = s.acts[Whale.FLUKE], lunge = s.acts[Whale.LUNGE], air = s.acts[Whale.BREACH], spy = s.acts[Whale.SPY], in = s.since[Whale.BREACH];
		double spread = air, bow = -0.3 * air * hold(in, 0.4, 1, 1.5, 2.2), climb = mix(s.climb - 0.25 * up, 1.4, spy), roll = 0.04 * sin(t * 0.5) + (s.deep ? 1.9 : 0.5) * air * ease(in, 0.5, 2.1);
		k *= 1 - 0.6 * air - 0.5 * spy;
		a.move("body", 0, -0.9 * k * sin(w + 0.5), 0);
		a.turn("body", -climb + 0.045 * k * sin(w), 0, roll);
		a.turn("head", 0.05 * k * sin(w + 0.7) - 0.12 * lunge - 0.14 * bow);
		a.turn("jaw", 0.5 * lunge);
		a.turn("tail_0", 0.1 * k * sin(w - 0.7) + 0.3 * up - 0.16 * bow);
		a.turn("tail_1", 0.17 * k * sin(w - 1.4) + 0.34 * up - 0.2 * bow);
		a.turn("tail_2", 0.22 * k * sin(w - 2) + 0.3 * up - 0.22 * bow);
		Rig.both((side, q) -> {
			a.turn(side + "_fluke", 0.34 * s.power * sin(w - 2.7) + 0.15 * up, 0, q * 0.07 * sin(w - 2.9));
			a.turn(side + "_flipper", 0.1 * sin(t * 0.8 + q), -q * 0.22 * (s.power - 0.5), q * (0.1 * sin(t * 0.9 + 0.5 * q) - 0.55 * spread));
			a.turn(side + "_flipper_tip", 0, 0, q * (0.12 * sin(t * 0.9 - 0.8 + 0.5 * q) - 0.2 * spread));
		});
	}

	/** A wave from side to side. When it bites the head comes up, and the jaws come forward. */
	static void shark(Rig a, WildState s) {
		double t = s.time, w = s.flap * TURN, k = 0.5 + 0.5 * s.power, b = s.acts[Shark.BITE];
		a.move("body", 0.5 * k * sin(w + 1), 0, 0);
		a.turn("body", -s.climb, 0.07 * k * sin(w), 0.05 * sin(w - 0.6));
		a.turn("head", -0.34 * b, -0.12 * k * sin(w + 0.7) + 0.22 * b * sin(t * 16), 0);
		a.turn("jaw", 0.62 * b + 0.03 * (1 + sin(t * 1.4)));
		a.move("jaw", 0, 0, -1.2 * b);
		a.move("teeth_up", 0, 0.9 * b, -0.5 * b);
		a.turn("tail_0", 0, 0.16 * k * sin(w - 0.9), 0);
		a.turn("tail_1", 0, 0.25 * k * sin(w - 1.7), 0);
		a.turn("tail_2", 0, 0.3 * k * sin(w - 2.4), 0);
		a.turn("caudal", 0, 0.36 * k * sin(w - 3), 0);
		Rig.both((side, q) -> {
			a.turn(side + "_flipper", 0.07 * sin(t * 0.9 + q), 0, q * 0.06 * sin(t * 1.1 + q));
			a.turn(side + "_pelvic", 0, 0, q * 0.05 * sin(w - 1));
		});
	}

	/** Rays fly: the beat runs out along the wings, and back over their edge. Mantas also turn over, and glide downwards. */
	static void ray(Rig a, WildState s) {
		double loop = s.acts[Ray.LOOP];
		double climb = loop > 0 && s.since[Ray.LOOP] < Ray.LOOP_TICKS / 20.0 ? s.since[Ray.LOOP] * 20 / Ray.LOOP_TICKS * TURN : s.climb;
		fly(a, s.time, s.flap * TURN, climb, 0.55 * ease(-s.climb, 0.1, 0.5) * (1 - loop), 0, loop, 0);
	}

	/** Stingrays ripple over the sand, and lie still in it. */
	static void stingray(Rig a, WildState s) {
		double hide = s.acts[Ray.HIDE];
		fly(a, s.time, s.flap * TURN, s.climb * (1 - hide), 0, 1 - 0.92 * hide, 0, s.acts[Ray.STING]);
		a.move("body", 0, 1.4 * hide, 0);
	}

	private static void fly(Rig a, double t, double w, double climb, double glide, double ripple, double feed, double sting) {
		int n = a.has("left_wing_4") ? 5 : 4;
		boolean flat = ripple > 0;
		double size = 0.24 * (1 - 0.8 * glide), rip = flat ? 1 : 0;
		a.move("body", 0, 1.6 * size / 0.24 * sin(w - 0.6) * (1 - rip), 0);
		a.turn("body", -climb + 0.05 * sin(w + 0.8) * (1 - glide) * (1 - rip));
		Rig.both((side, q) -> {
			for (int i = 0; i < n; i++) {
				double beat = size * (0.5 + 0.28 * i) * sin(w - 0.62 * i) + 0.035, wave = 0.17 * ripple * sin(t * 9 - 1.1 * i);
				a.turn(side + "_wing_" + i, flat ? 0.05 * ripple * cos(t * 9 - 1.1 * i) : 0.12 * size / 0.24 * cos(w - 0.62 * i), 0, -q * (flat ? wave : beat));
			}
			a.turn(side + "_horn", 0.08 * sin(t * 1.3), -q * (0.1 + 0.1 * sin(t * 0.8)) * (1 - feed) + q * 0.3 * feed, 0);
			a.turn(side + "_pelvic", 0, q * 0.1 * sin(w), 0);
		});
		for (int i = 0; i < 5; i++) {
			a.turn("whip_" + i, 0.05 * sin(w - 1 - 0.7 * i) + (i > 0 ? 0 : -sting * 0.5) - sting * 0.42, 0.07 * sin(t * 1.1 - 0.6 * i), 0);
		}
	}

	private static double late(double t, double d) {
		return hold(frac(t / 2.3 - d), 0, 0.22, 0.3, 0.85);
	}

	/** A jellyfish closes its bell, glides on, and its threads come after. */
	static void jellyfish(Rig a, WildState st) {
		double t = st.time, s = late(t, 0), big = st.deep ? 0.7 : 1, rim = 1 - 0.24 * late(t, 0.06);
		a.size("bell", 1 - 0.2 * s, 1 + 0.2 * s, 1 - 0.2 * s);
		a.size("rim", rim, 1, rim);
		a.move("bell", 0, -3.2 * big * (late(t, 0.12) - 0.5), 0);
		a.turn("bell", 0.1 * sin(t * 0.5), 0, 0.1 * sin(t * 0.37 + 1));
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) {
				a.turn("arm_" + i + "_" + j, 0.1 * sin(t * 1.3 - j * 0.9 + i) * (1 + 0.3 * j) + (j > 0 ? 0 : (i < 2 ? -1 : 1) * 0.1 * (1 - late(t, 0.1))), 0, 0.1 * sin(t * 1.1 - j * 0.8 + i * 2));
			}
		}
		for (int i = 0; i < 8; i++) {
			for (int j = 0; j < 4; j++) {
				a.turn("string_" + i + "_" + j, (j > 0 ? 0.16 : 0.34) * (late(t, 0.1 + 0.09 * j) - 0.35) + 0.09 * sin(t * 1.2 - j * 1.1 + i), 0, 0.08 * sin(t * 0.9 - j + i * 1.7));
			}
		}
	}

	/** Stands upright in the water, the tail around a blade of grass, or bows to another. */
	static void seahorse(Rig a, WildState s) {
		double t = s.time, h = s.acts[Seahorse.HOLD], d = s.acts[Seahorse.DANCE], bow = d * hold(frac(s.since[Seahorse.DANCE] / 3.2), 0.1, 0.3, 0.45, 0.7), tail = Math.max(h, 0.5 * d);
		a.move("body", 0.25 * sin(t * 0.9) * (1 - h), 0.9 * sin(t * 1.4) * (1 - 0.6 * h), 0);
		a.turn("body", 0.1 + 0.18 * s.power + 0.06 * sin(t * 1.2) + 0.2 * bow, 0.2 * glance(t, 0.35, 2) * (1 - d), 0.07 * sin(t * 0.8) * (1 + h));
		a.turn("neck", 0.05 * sin(t * 1.2 + 1) + 0.2 * bow);
		a.turn("head", 0.08 * sin(t * 1.1 + 0.6) + 0.3 * bow, 0.35 * glance(t, 0.5, 1) * (1 - d), 0);
		a.turn("dorsal", 0, 0.5 * sin(t * 42), 0);
		Rig.both((side, q) -> a.turn(side + "_fin", 0, q * 0.45 * sin(t * 38 + q), 0));
		for (int i = 0; i < 6; i++) {
			a.turn("tail_" + i, -mix(0.1 + 0.11 * i, 0.62 + 0.1 * i, tail) - 0.05 * sin(t * 1.3 - i * 0.5) * (1 - h), 0, 0.03 * sin(t - i));
		}
	}
}
