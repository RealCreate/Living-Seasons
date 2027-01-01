package net.livingseasons.client.wild;

import net.livingseasons.wild.Badger;
import net.livingseasons.wild.Boar;
import net.livingseasons.wild.Eagle;
import net.livingseasons.wild.Lynx;
import net.livingseasons.wild.Raccoon;
import net.livingseasons.wild.Woodpecker;
import net.minecraft.client.model.geom.ModelPart;

import java.util.function.IntToDoubleFunction;

import static java.lang.Math.PI;
import static java.lang.Math.cos;
import static java.lang.Math.max;
import static java.lang.Math.min;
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
import static net.livingseasons.client.wild.Moves.noise;
import static net.livingseasons.client.wild.Moves.over;

/** How the animals of the mountains and woods move. See {@link Moves}. */
final class WoodMoves {
	private static final double[] BOUND = {0, 0.5, 0.08, 0.58};
	private static final Rig.Steps BADGER_WALK = new Rig.Steps(0.64, 1.3, WALK), BADGER_RUN = new Rig.Steps(0.42, 1.9, BOUND);
	private static final Rig.Steps RACCOON_WALK = new Rig.Steps(0.64, 1.5, WALK), RACCOON_RUN = new Rig.Steps(0.38, 2.4, BOUND);
	private static final Rig.Steps LYNX_WALK = new Rig.Steps(0.66, 1.9, WALK), LYNX_STALK = new Rig.Steps(0.66, 1.2, WALK), LYNX_RUN = new Rig.Steps(0.24, 4.4, new double[]{0, 0.55, 0.07, 0.48}, -1.8, -1.2);
	private static final Rig.Steps BOAR_WALK = new Rig.Steps(0.63, 1.7, WALK), BOAR_RUN = new Rig.Steps(0.27, 3, new double[]{0, 0.54, 0.1, 0.44}, -1, 0);

	private WoodMoves() {
	}

	private static void ears(Rig a, double t) {
		Rig.both((s, k) -> a.turn(s + "_ear", -0.2 * flick(t + k * 0.3, 2.6, 1.1), k * 0.4 * flick(t + k * 0.3, 2.2, 0.4), k * 0.2 * flick(t, 3.4, 2)));
	}

	/** Front legs that hold something before the chest, this much. */
	private static void hands(Rig a, double k, IntToDoubleFunction up, double low, double foot, double turn) {
		if (k > 0.01) {
			Rig.both((s, q) -> {
				ModelPart leg = a.part(s + "_front");
				float side = (float) mix(leg.zRot, q * turn, k);
				a.hang(s + "_front", up.applyAsDouble(q), low, foot, k);
				leg.yRot = 0;
				leg.zRot = side;
			});
		}
	}

	private static void set(Rig a, String name, double x, double y, double z) {
		a.part(name).setRotation((float) x, (float) y, (float) z);
	}

	// --- Eagle ---

	static void eagle(Rig a, WildState s) {
		double t = s.time, c = s.acts[Eagle.CALL], spread = s.acts[Eagle.SPREAD], e = s.acts[Eagle.EAT], v = max(c, spread * 0.5) * (0.5 + 0.5 * sin(t * 15)), still = (1 - c) * (1 - e);
		double rip = e * hold(frac(t / 1.3), 0.3, 0.5, 0.55, 0.75);
		if (spread > 0.02) {
			a.wings(0.55 * spread, 0.55 * spread + 0.04 * sin(t * 9), 0.5, 0.9, 0);
		} else {
			a.wings(0, 0, 0, 0, 0);
		}
		breathe(a, "body", t, 1.5);
		a.turn("body", 0.3 * c + 0.35 * e + 0.3 * spread);
		a.move("body", 0, 1.1 * c + 1.2 * e + 0.9 * spread, 0);
		a.turn("shoulders", -0.55 * spread);
		a.turn("neck", -0.25 * c + 0.95 * e - 0.35 * rip - 0.2 * spread, 0.5 * glance(t, 0.5, 1) * still, 0);
		a.turn("head", -0.5 * c - 0.06 * v + 0.35 * e - 0.3 * rip + (s.night ? 0.2 : 0), 0.75 * glance(t, s.night ? 0.1 : 0.8, 2) * still, 0.22 * glance(t, 0.7, 3) * (1 - c));
		a.turn("jaw", 0.35 * v + 0.15 * rip);
		a.turn("tail", -0.2 * c - 0.15 * flick(t, 3.1, 1, 0.4));
		Rig.both((q, k) -> {
			a.turn(q + "_leg", -0.3 * c - 0.35 * e - 0.3 * spread);
			a.turn(q + "_fold", 0, 0, -k * (0.05 * c + 0.1 * flick(t + 1, 4.3, 2, 0.5)));
		});
		Moves.bird(a, s, () -> eagleFly(a, s, t));
		a.show("fish", s.fish);
	}

	/** It soars, and beats its wings only when it has to climb. */
	private static void eagleFly(Rig a, WildState s, double t) {
		double b = ease(s.power, 0.42, 0.72), d = s.acts[Eagle.DIVE], g = s.acts[Eagle.GRAB], h, flat = (1 - d) * (1 - g);
		double land = s.acts[Eagle.DIVE] + g > 0.01 ? 0 : ease(-s.climb, 0.5, 0.95);
		if (d > 0.5 || g > 0.5) {
			a.wings(1 - 0.25 * d, 0.16 - 0.1 * d + 0.7 * g, -0.06 + 0.3 * d, 0.8 * d, 0);
			h = 0;
		} else {
			double size = 0.72 * b * flat;
			h = a.beat(s.flap, size, 1, mix(0.17 + 0.02 * sin(t * 1.7), 0.2, b) + 0.3 * land, (-0.07 + 0.02 * sin(t * 2.3)) * (1 - b), 0);
		}
		double beat = h;
		Rig.both((q, k) -> {
			for (int i = 0; i < 5; i++) {
				a.turn(q + "_finger_" + i, 0, k * 0.16 * (2 - i) * d, -k * (0.16 + 0.05 * sin(t * 6 + i) - 0.3 * beat));
			}
		});
		a.move("body", 0, -h * 1.5, 0);
		double up = Math.clamp(s.climb, 0, 0.6) * 0.7, tip = 0.92 + 0.75 * d - 1.05 * g - up - 0.6 * land, fold = (1 - g) * (1 - land);
		a.turn("body", tip);
		a.turn("shoulders", -tip - 0.36 + 0.5 * d + 0.3 * land);
		a.turn("neck", -0.3 - 0.2 * d + 0.4 * g);
		a.turn("head", -0.62 - 0.4 * d + 0.6 * g + 0.05 * h + up + 0.5 * land, 0.35 * glance(t, 0.6, 2) * (1 - d), 0);
		a.turn("tail", -0.06 + 0.75 * g + 0.5 * land, 0.12 * sin(t * 1.3), 0.18 * sin(t * 1.1) - 0.4 * s.lean);
		Rig.both((q, k) -> {
			a.turn(q + "_leg", mix(-0.7, s.fish ? -0.55 : 0.5, fold));
			a.turn(q + "_foot", mix(-0.3, s.fish ? 0.1 : 0.9, fold));
		});
	}

	// --- Woodpecker ---

	static void woodpecker(Rig a, WildState s) {
		double t = s.time, call = s.acts[Woodpecker.CALL];
		if (s.cling) {
			peckerCling(a, t, s.acts[Woodpecker.DRUM], s.acts[Woodpecker.HOP], call);
		} else {
			double p = s.acts[Woodpecker.PECK] * (0.45 + 0.55 * max(0, sin(s.since[Woodpecker.PECK] * 15))), still = (1 - min(1, p * 2)) * (1 - call);
			a.wings(0, 0, 0, 0, 0);
			breathe(a, "body", t * 2, 1.5);
			a.turn("body", 0.8 * p - 0.1 * call);
			a.turn("head", 0.4 * p - 0.3 * call + 0.1 * call * sin(t * 26), glance(t, s.night ? 0.1 : 1, 1) * still, 0.4 * glance(t, 0.9, 2) * still);
			a.turn("jaw", 0.5 * call * max(0, sin(t * 26)));
			a.turn("tail", 0.12 * flick(t, 2.1, 0.6, 0.3));
			Rig.both((q, k) -> a.turn(q + "_leg", -0.8 * p + 0.1 * call));
		}
		Moves.bird(a, s, () -> {
			// In waves: some quick beats up, and then a moment with shut wings.
			double l = ease(-s.climb, 0.5, 0.95), u = frac(t / 0.62), tip = 0.85 - 0.9 * l - 0.2 * sin(u * 2 * PI), h = 0;
			if (l > 0.1 || s.climb > 0.3 || u < 0.6) {
				h = a.beat(s.flap, 0.95, 1, 0.15, 0, 0);
			} else {
				a.wings(0.4, 0.05, 0.1, 1.2, 0);
			}
			a.move("body", 0, -h * 0.5, 0);
			a.turn("body", tip);
			a.turn("shoulders", -tip - 0.5 + 0.4 * l);
			a.turn("head", -0.82 + 0.7 * l + 0.18 * sin(u * 2 * PI));
			a.turn("tail", -0.1 + 0.5 * l);
			Rig.both((q, k) -> {
				a.turn(q + "_leg", mix(0.6, -0.6, l));
				a.turn(q + "_foot", mix(0.8, 0.2, l));
			});
		});
	}

	/** On the side of a trunk, held by its feet and its stiff tail. */
	private static void peckerCling(Rig a, double t, double d, double hop, double call) {
		double hit = d * (0.5 + 0.5 * sin(t * 62)), calm = (1 - d) * (1 - call);
		a.wings(0, 0, 0, 0, 0);
		a.turn("body", -0.5 - 0.08 * d + 0.1 * hit + 0.2 * hop);
		a.move("body", 0, 0, -1.6 - 0.5 * hit);
		a.turn("head", 0.48 - 0.3 * d + 0.55 * hit - 0.35 * call, 0.9 * glance(t, 0.9, 1) * calm, 0.35 * glance(t, 0.8, 2) * calm);
		a.turn("jaw", 0.05 + 0.45 * call * max(0, sin(t * 26)));
		a.turn("tail", 0.02 + 0.2 * hop + 0.05 * hit);
		Rig.both((q, k) -> {
			a.turn(q + "_leg", -0.95 - 0.4 * hop, 0, k * 0.2);
			a.turn(q + "_foot", -0.1 - 0.3 * hop);
			a.turn(q + "_fold", 0, 0, -k * 0.02 * hit);
		});
	}

	// --- Badger ---

	static void badger(Rig a, WildState s) {
		double t = s.time, growl = s.acts[Badger.GROWL];
		badgerStand(a, t, growl);
		look(a, s, "neck", "head", 0.5);
		over(a, s.acts[Badger.DIG], () -> badgerDig(a, t));
		over(a, s.going, () -> badgerWalk(a, t, s.step, s.stride, s.running));
		over(a, s.acts[Badger.SLEEP], () -> badgerSleep(a, t));
		bite(a, s);
	}

	private static void bite(Rig a, WildState s) {
		if (s.swing > 0) {
			double k = sin(Math.sqrt(s.swing) * PI);
			a.turn("neck", 0.3 * k);
			a.turn("head", -0.35 * k);
			a.turn("jaw", 0.6 * k);
		}
	}

	private static void badgerWalk(Rig a, double t, double step, double stride, double run) {
		double w = step * TURN;
		a.move("body", 0.35 * sin(w), 0.15 + 0.2 * sin(w * 2) - 0.5 * run * max(0, sin(w - 0.9)), 0);
		a.turn("body", 0.02 * sin(w * 2) - 0.09 * run * sin(w - 0.2), 0.06 * sin(w), 0.09 * sin(w) * (1 - run));
		a.turn("chest", 0.14 * run * cos(w - 0.4), -0.09 * sin(w), -0.04 * sin(w));
		a.turn("rump", -0.14 * run * cos(w - 0.4), 0.05 * sin(w), 0);
		a.turn("neck", 0.1 + 0.05 * sin(w * 2), -0.05 * sin(w), 0);
		a.turn("head", -0.04 * sin(w * 2 + 0.4) + 0.06, 0.12 * sin(t * 2.1) * (1 - run), -0.05 * sin(w));
		a.turn("tail", 0.1 * sin(w * 2), 0.25 * sin(w - 0.7), 0);
		ears(a, t);
		a.gait(step, stride, run > 0.5 ? BADGER_RUN : BADGER_WALK, 1);
	}

	/** The nose goes over the ground and up into the air. Or all its hair stands up and it shows its teeth. */
	private static void badgerStand(Rig a, double t, double g) {
		double up = (1 - g) * hold(frac(t / 4.4), 0.55, 0.65, 0.85, 0.95), down = (1 - g) * (1 - up);
		breathe(a, "chest", t, 1.5 + 3 * g);
		a.size("rump", 1 + 0.07 * g, 1 + 0.07 * g, 1);
		a.move("body", 0, 0.15 + 0.5 * g, 0);
		a.turn("body", 0.08 * g - 0.06 * up);
		a.turn("neck", 0.2 * down - 0.3 * up + 0.12 * g, 0.3 * glance(t, 0.45, 1) * (1 - g), 0);
		a.turn("head", 0.22 * down - 0.28 * up - 0.22 * g + 0.03 * sin(t * 21), 0.35 * glance(t, 0.6, 2) * (1 - g), 0.07 * g * sin(t * 3));
		a.turn("jaw", 0.42 * g + 0.03 * g * sin(t * 31));
		a.turn("tail", -0.5 * g + 0.1 * sin(t), 0.15 * sin(t * 1.7), 0);
		ears(a, t);
		a.plant(null, new double[]{0, 0, -0.8}, new double[]{0, 0, 0.7}, null);
	}

	/** The front paws throw earth out behind it, by turns. */
	private static void badgerDig(Rig a, double t) {
		double w = t * 15;
		a.move("body", 0.25 * sin(w), 0.9 + 0.15 * sin(w * 2), 0);
		a.turn("body", 0.3 + 0.02 * sin(w * 2), 0, 0.04 * sin(w));
		a.turn("chest", 0.1, 0.05 * sin(w), 0);
		a.turn("rump", -0.06, -0.06 * sin(w), 0);
		a.turn("neck", 0.28);
		a.turn("head", 0.1 + 0.05 * sin(w * 2), 0.12 * sin(t * 1.3), 0);
		a.turn("tail", -0.5, 0.3 * sin(w * 0.5), 0);
		Rig.both((s, q) -> a.turn(s + "_ear", -0.4));
		a.plant(new double[]{0.9, 0, 0.5}, scoop(w), new double[]{-0.9, 0, 0.5}, scoop(w + PI));
	}

	private static double[] scoop(double w) {
		return new double[]{0, 2.1 * max(0, sin(w)), -2.6 + 2.8 * cos(w), 0.4};
	}

	/** Curled up, the nose below the tail. */
	private static void badgerSleep(Rig a, double t) {
		double b = 1 + 0.02 * sin(t * 1.3);
		a.size("body", b, b, 1);
		a.move("body", 0, 2.9, 0);
		a.turn("chest", 0.08, 0.5, 0);
		a.turn("neck", 0.28, 0.6, 0);
		a.turn("head", 0.2, 0.65, 0.25);
		a.turn("rump", 0, -0.42, 0);
		a.turn("tail", 0.5, -1.1, 0);
		Rig.both((s, q) -> {
			a.turn(s + "_ear", 0, 0, q * 0.3 * flick(t, 4, 2));
			set(a, s + "_front", -1.15, 0, 0);
			set(a, s + "_front_low", -0.5, 0, 0);
			set(a, s + "_front_foot", 1.6, 0, 0);
			set(a, s + "_hind", -1.2, 0, -q * 0.15);
			set(a, s + "_hind_low", 1.9, 0, 0);
			set(a, s + "_hind_foot", -0.7, 0, 0);
		});
	}

	// --- Raccoon ---

	static void raccoon(Rig a, WildState s) {
		double t = s.time, wash = s.acts[Raccoon.WASH], eat = s.acts[Raccoon.EAT];
		raccoonStand(a, t, s.acts[Raccoon.UP]);
		look(a, s, "neck", "head", 0.5);
		over(a, (float) Math.clamp(wash + eat, 0, 1), () -> raccoonSit(a, t, eat / max(0.01, wash + eat), wash / max(0.01, wash + eat)));
		over(a, s.going, () -> raccoonWalk(a, t, s.step, s.stride, s.running));
		a.show("berry", wash + eat > 0.5);
		bite(a, s);
	}

	private static void ringTail(Rig a, double w, double k, double base) {
		for (int i = 0; i < 4; i++) {
			a.turn("tail_" + i, base + 0.05 * k * sin(w * 0.8 - i), k * (0.14 + 0.05 * i) * sin(w - i * 0.7), 0);
		}
	}

	private static void raccoonWalk(Rig a, double t, double step, double stride, double run) {
		double w = step * TURN;
		a.move("body", 0.3 * sin(w), 0.1 + 0.2 * cos(w * 2) - 1.2 * run * max(0, sin(w - 0.9)), 0);
		a.turn("body", 0.02 * sin(w * 2) - 0.16 * run * sin(w - 0.2), 0.04 * sin(w), 0.07 * sin(w) * (1 - run));
		a.turn("chest", 0.24 * run * cos(w - 0.4), -0.08 * sin(w) * (1 - run), 0);
		a.turn("rump", -0.18 * run * cos(w - 0.4), 0.04 * sin(w), 0);
		a.turn("neck", 0.16 + 0.05 * sin(w * 2));
		a.turn("head", 0.04 - 0.05 * sin(w * 2 + 0.3), 0.1 * sin(t * 1.7) * (1 - run), -0.04 * sin(w));
		ringTail(a, w - 0.7, 0.8, 0.02 + 0.05 * run);
		ears(a, t);
		a.gait(step, stride, run > 0.5 ? RACCOON_RUN : RACCOON_WALK, 1);
	}

	/** On all fours, or on its hind legs to look around. */
	private static void raccoonStand(Rig a, double t, double u) {
		double n = glance(t, 0.6, 3);
		breathe(a, "chest", t * 1.5, 1.5);
		a.move("body", 0, 0.15 - 2.2 * u, 1.8 * u);
		a.turn("body", -1.02 * u);
		a.turn("chest", -0.12 * u);
		a.turn("neck", 0.35 * u + 0.1 * (1 - u));
		a.turn("head", 0.74 * u + 0.05 * sin(t * 1.2), 0.75 * n, 0.15 * n);
		ringTail(a, t * 1.4, 0.7, 0);
		a.turn("tail_0", 1.05 * u);
		ears(a, t);
		a.plant();
		hands(a, ease(u, 0.05, 0.6), q -> 0.35, -0.7, 0.7, 0.1);
	}

	/** Sits on its back feet and turns its food in its hands, or rubs it in the water before it. */
	private static void raccoonSit(Rig a, double t, double e, double w) {
		double n = sin(t * 11), bite = e * hold(frac(t / 1.5), 0.2, 0.35, 0.7, 0.85);
		breathe(a, "chest", t * 1.5, 1.5);
		a.move("body", 0, 1.5 + 0.9 * w, 0.6);
		a.turn("body", -0.78 + 0.5 * w);
		a.turn("chest", -0.14 * e + 0.2 * w);
		a.turn("neck", 0.42 * e - 0.05 * w, 0.35 * glance(t, 0.5, 1) * w, 0);
		a.turn("head", 0.52 * e + 0.06 * bite * sin(t * 20) - 0.1 * w, 0.3 * glance(t, 0.7, 2) * (1 - bite), 0.1 * glance(t, 0.6, 4));
		a.turn("jaw", 0.22 * bite * (1 + sin(t * 20)));
		ringTail(a, t * 1.1, 0.6, 0);
		a.turn("tail_0", 0.62 * e + 0.1 * w);
		ears(a, t);
		a.plant(new double[]{0.5, 0, -2}, null, new double[]{-0.5, 0, -2}, null);
		hands(a, 1, q -> mix(-0.2 - 0.55 * bite, -0.5 + 0.16 * n * q, w) + 0.03 * n * q * e, mix(-1.35 - 0.25 * bite, -0.35, w), 0.4, -0.22);
	}

	// --- Lynx ---

	static void lynx(Rig a, WildState s) {
		double t = s.time, yawn = s.acts[Lynx.YAWN], wash = s.acts[Lynx.WASH], stalk = s.acts[Lynx.STALK];
		float sit = (float) Math.clamp(s.acts[Lynx.SIT] + yawn + wash, 0, 1);
		lynxStand(a, t, stalk);
		look(a, s, "neck", "head", 0.7);
		over(a, sit, () -> {
			lynxSit(a, t, yawn * hold(s.since[Lynx.YAWN], 0.1, 0.6, 1.3, 1.9), wash);
			look(a, s, "neck", "head", 0.6 * (1 - yawn) * (1 - wash));
		});
		over(a, s.going, () -> lynxWalk(a, t, s.step, s.stride, stalk));
		over(a, s.running, () -> lynxRun(a, s.step, s.stride));
		over(a, s.acts[Lynx.POUNCE], () -> lynxPounce(a, t, min(1, s.since[Lynx.POUNCE] / 1.15)));
		bite(a, s);
	}

	private static void lynxStand(Rig a, double t, double st) {
		breathe(a, "chest", t, 1.2);
		a.move("body", 0, 0.2 + 2.6 * st, 0);
		a.turn("neck", 0.06 + 0.22 * st, 0.25 * glance(t, 0.35, 1), 0);
		a.turn("head", -0.24 * st, 0.4 * glance(t, 0.5, 2), 0.08 * glance(t, 0.4, 3));
		a.turn("tail", 0.2, 0.4 * sin(t * (1.8 + 3 * st)), 0);
		ears(a, t);
		a.plant(null, new double[]{0, 0, -1}, new double[]{0, 0, 1}, null);
	}

	private static void lynxWalk(Rig a, double t, double step, double stride, double st) {
		double w = step * TURN;
		a.move("body", 0.25 * sin(w), 0.15 + 0.2 * cos(w * 2) + 2.6 * st, 0);
		a.turn("body", 0.01 * sin(w * 2), 0.03 * sin(w), 0.03 * sin(w));
		a.turn("chest", 0, 0.07 * sin(w), 0.02 * sin(w + 0.5));
		a.turn("rump", 0, -0.08 * sin(w), -0.03 * sin(w));
		a.turn("neck", 0.1 + 0.04 * sin(w * 2 + 0.5) + 0.22 * st, -0.06 * sin(w), 0);
		a.turn("head", -0.03 * sin(w * 2) * (1 - st) - 0.24 * st, -0.05 * sin(w), -0.03 * sin(w));
		a.turn("tail", 0.2 * sin(w * 2 - 0.6), 0.5 * sin(w - 0.6), 0);
		ears(a, t);
		Rig.both((q, k) -> a.turn(q + "_cheek", 0, 0, k * 0.04 * sin(w * 2)));
		a.gait(step, stride, st > 0.5 ? LYNX_STALK : LYNX_WALK, 1);
	}

	/** Long bounds on long legs, the hind feet land before the front ones. */
	private static void lynxRun(Rig a, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.8 - 3.2 * max(0, sin(w - 0.9)) + 0.7 * cos(w), 0);
		a.turn("body", -0.17 * sin(w - 0.2));
		a.turn("chest", -0.26 * cos(w - 0.5));
		a.turn("rump", 0.36 * cos(w - 0.5));
		a.turn("neck", 0.2 + 0.2 * cos(w - 0.5));
		a.turn("head", -0.1 + 0.08 * sin(w));
		Rig.both((s, k) -> a.turn(s + "_ear", -0.5, 0, k * 0.2));
		a.turn("tail", 0.5 + 0.3 * sin(w), 0.2 * sin(w), 0);
		a.gait(step, stride, LYNX_RUN, 1);
	}

	/** Sits like a cat, yawns and washes a paw. */
	private static void lynxSit(Rig a, double t, double y, double l) {
		double lick = l * sin(t * 7);
		breathe(a, "chest", t, 1.5);
		a.move("body", 0, 3.7, 0.6);
		a.turn("body", -0.62);
		a.turn("chest", 0.03);
		a.turn("rump", -0.12);
		a.turn("neck", 0.14 + 0.4 * l, 0.3 * glance(t, 0.4, 1) * (1 - l), 0);
		a.turn("head", 0.44 - 0.5 * y + 0.3 * l + 0.1 * lick, 0.6 * glance(t, 0.55, 2) * (1 - y) * (1 - l) + 0.2 * l, 0.12 * glance(t, 0.5, 3) + 0.15 * l);
		a.turn("jaw", 0.85 * y + 0.12 * l * (1 + sin(t * 7)));
		a.turn("tail", 0.5, 0.5 * sin(t * 1.9) * (0.4 + 0.6 * hold(frac(t / 5), 0.3, 0.4, 0.7, 0.8)), 0);
		ears(a, t);
		Rig.both((s, q) -> a.turn(s + "_ear", -0.35 * y, 0, q * 0.2 * y));
		a.plant(new double[]{1, 0, -2.8}, new double[]{-0.4, 0, 1.6}, new double[]{-1, 0, -2.8}, new double[]{0.4, 0, 1.6});
		if (l > 0.02) {
			double e = ease(l, 0, 0.8);
			a.hang("left_front", -0.35 + 0.1 * lick, -1.75 + 0.12 * lick, 0.6, e);
			a.part("left_front").zRot = (float) mix(a.part("left_front").zRot, 0.1, e);
		}
	}

	/** Down, up and onto its prey. The animal itself does the leap, this only bends and stretches it. u from 0 to 1. */
	private static void lynxPounce(Rig a, double t, double u) {
		double down = hold(u, 0, 0.2, 0.22, 0.34), air = hold(u, 0.24, 0.44, 0.62, 0.84), d = hold(u, 0.58, 0.76, 0.82, 1), wag = down * sin(t * 26);
		a.move("body", 0, 3 * down, 1.5 * down - 2 * air);
		a.turn("body", -0.5 * hold(u, 0.22, 0.36, 0.44, 0.6) + 0.5 * d);
		a.turn("rump", 0.22 * air, 0.12 * wag, 0);
		a.turn("chest", -0.1 * air);
		a.turn("neck", 0.25 * d);
		a.turn("head", -0.15 + 0.25 * d);
		a.turn("jaw", 0.5 * d);
		a.turn("tail", 0.4, 0.5 * wag, 0);
		Rig.both((s, k) -> a.turn(s + "_ear", -0.45, 0, k * 0.2));
		a.plant(new double[]{0, 0, 5 * air, 0.9 * air}, new double[]{0.5 * air, 2.5 * air - 2 * d * air, -6 * air}, new double[]{0, 0, 6 * air, 0.9 * air}, new double[]{-0.5 * air, 2 * air - 2 * d * air, -5 * air});
	}

	// --- Boar ---

	static void boar(Rig a, WildState s) {
		double t = s.time, threat = s.acts[Boar.THREAT];
		boarStand(a, t, threat);
		look(a, s, "neck", "head", 0.5 * (1 - 0.5 * threat));
		over(a, s.acts[Boar.ROOT], () -> boarRoot(a, s.since[Boar.ROOT], t));
		over(a, s.going, () -> boarWalk(a, t, s.step, s.stride));
		over(a, s.running, () -> boarRun(a, t, s.step, s.stride));
		over(a, s.acts[Boar.WALLOW], () -> boarWallow(a, t));
		if (s.swing > 0) { // from below, with the tusks
			double k = sin(Math.sqrt(s.swing) * PI);
			a.turn("neck", 0.3 * k - 0.6 * k * s.swing);
			a.turn("head", -0.6 * k * s.swing, 0, 0.3 * k);
		}
	}

	private static void boarTail(Rig a, double t, double up) {
		a.turn("tail", 0.1 - 2.3 * up, 0, (1 - up) * (0.2 * sin(t * 2) + 0.8 * hold(frac(t / 2.3), 0.3, 0.4, 0.75, 0.9) * sin(t * 9)));
		a.turn("tail_tip", 0, 0, (1 - up) * 0.5 * sin(t * 9 - 1));
	}

	private static void boarWalk(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0.2 * sin(w), 0.1 + 0.25 * cos(w * 2), 0);
		a.turn("body", 0.015 * sin(w * 2), 0.02 * sin(w), 0.035 * sin(w));
		a.turn("chest", 0, 0.03 * sin(w), 0);
		a.turn("rump", 0, -0.05 * sin(w), -0.03 * sin(w));
		a.turn("neck", 0.1 + 0.06 * sin(w * 2 + 0.5), -0.04 * sin(w), 0);
		a.turn("head", 0.04 * sin(w * 2 + 0.1), 0, -0.03 * sin(w));
		a.turn("mane", 0.03 * sin(w * 2 - 0.5));
		Rig.both((s, k) -> a.turn(s + "_ear", 0.12 * sin(w * 2 - 0.7), 0, k * 0.1 * sin(w * 2 - 0.4)));
		boarTail(a, t, 0);
		a.gait(step, stride, BOAR_WALK, 1);
	}

	/** The head low, the tail straight up. */
	private static void boarRun(Rig a, double t, double step, double stride) {
		double w = step * TURN;
		a.move("body", 0, 0.6 - 2 * max(0, sin(w - 0.9)) + 0.6 * cos(w), 0);
		a.turn("body", -0.12 * sin(w - 0.25));
		a.turn("chest", -0.08 * cos(w - 0.5));
		a.turn("rump", 0.16 * cos(w - 0.5));
		a.turn("neck", 0.2 + 0.12 * sin(w));
		a.turn("head", -0.02 - 0.08 * sin(w - 0.4));
		a.turn("mane", -0.05 * sin(w - 0.8));
		Rig.both((s, k) -> a.turn(s + "_ear", -0.5, 0, k * 0.25));
		boarTail(a, t, 1);
		a.gait(step, stride, BOAR_RUN, 1);
	}

	/** The snout ploughs through the ground. */
	private static void boarRoot(Rig a, double now, double t) {
		double u = frac(now / 1.25), push = hold(u, 0.05, 0.4, 0.5, 0.7), toss = hold(u, 0.42, 0.56, 0.6, 0.85);
		breathe(a, "chest", t, 1.5);
		a.move("body", 0, 0.9, -1.4 * push);
		a.turn("body", 0.1);
		a.turn("chest", 0, 0.04 * sin(t * 2.1), 0);
		a.turn("neck", 0.5 - 0.1 * toss, 0.2 * glance(t, 0.8, 1), 0);
		a.turn("head", 0.22 + 0.1 * push - 0.34 * toss, 0.1 * sin(t * 3.1), 0.2 * toss * noise(Math.floor(now / 1.25), 5));
		a.turn("jaw", 0.12 * (1 + sin(t * 9)));
		Rig.both((s, q) -> a.turn(s + "_ear", 0.3 * toss, 0, q * 0.12 * toss));
		boarTail(a, t, 0);
		a.plant(new double[]{0, 0, 1}, new double[]{0.4, 0, -1.8}, null, new double[]{-0.4, 0, 1.2});
	}

	/** To threaten it scrapes, chews and shows its tusks, with its mane on end. */
	private static void boarStand(Rig a, double t, double h) {
		double u = frac(t / 0.9), lift = h * hold(u, 0.1, 0.3, 0.5, 0.7);
		breathe(a, "chest", t, 1 + 2 * h);
		a.move("body", 0, 0.15 + 0.3 * h, 0);
		a.turn("neck", 0.05 * sin(t * 0.9) + 0.16 * h, 0.2 * glance(t, 0.4, 1) * (1 - h), 0);
		a.turn("head", 0.04 + 0.06 * h * sin(t * 6.1), 0.3 * glance(t, 0.55, 2) * (1 - h), 0.08 * h * sin(t * 5));
		a.turn("jaw", h * (0.16 + 0.14 * sin(t * 17)));
		a.size("mane", 1, 1 + 0.35 * h, 1);
		Rig.both((s, k) -> a.turn(s + "_ear", 0.1 * flick(t + k * 0.3, 2, 0.8) - 0.3 * h, 0, k * 0.2 * flick(t + k * 0.2, 2.7, 1.1)));
		boarTail(a, t, h);
		a.plant(null, new double[]{0, 2 * lift, 2.8 * h * hold(u, 0.28, 0.52, 0.55, 0.9) - 1.6 * h, 0.5 * lift}, new double[]{0, 0, 0.8}, null);
	}

	/** Rolls in the mud, its legs in the air. */
	private static void boarWallow(Rig a, double t) {
		double w = sin(t * 2.6);
		a.move("body", 0, 5.2, 0);
		a.turn("body", 0, 0.06 * w, 1.5 + 0.5 * w);
		a.turn("chest", 0.05 * w, 0.1 * w, 0);
		a.turn("neck", -0.15, 0.15 * sin(t * 2.6 + 1), 0);
		a.turn("head", -0.15, 0, 0.1 * w);
		a.turn("jaw", 0.14);
		Rig.both((s, q) -> {
			a.turn(s + "_ear", 0, 0, q * 0.3 * w);
			for (int f = -1; f < 2; f += 2) {
				String n = s + (f > 0 ? "_front" : "_hind");
				double p = 0.35 * sin(t * 5.2 + q + f);
				a.turn(n, -0.5 * f + p, 0, -q * 0.12);
				a.turn(n + "_low", (f > 0 ? -0.8 : 0.9) + 0.2 * p);
				a.turn(n + "_foot", 0.3);
			}
		});
		boarTail(a, t, 0);
	}
}
