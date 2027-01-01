// How Minecraft's own animals move, made new. t is in seconds. Cows walk and graze in moves.js.
import { PI, sin, cos, frac, clamp, mix, ease, hold } from './animal.js';
import { cowWalk, cowGraze } from './moves.js';
const { max, abs } = Math;
const flick = (t, every, at, len = .22) => { const u = frac(t / every) * every - at; return u > 0 && u < len ? sin(u / len * PI) : 0; };
const noise = (n, seed) => frac(sin(n * 12.9898 + seed * 78.233) * 43758.5453) * 2 - 1;
const glance = (t, pace, seed) => { const n = Math.floor(t * pace); return mix(noise(n - 1, seed), noise(n, seed), ease(frac(t * pace) / pace, 0, .1)); };
const wobble = (a, t, k) => { a.turn('comb', 0, 0, .25 * k * sin(t * 13)); a.both((s, q) => a.turn(s + '_wattle', .3 * k * sin(t * 11 + q), 0, q * .2 * k * sin(t * 9))); };

/** It looks here and there in small jerks. peck: picks grain. scratch: first one foot, then the other, rakes the ground. preen: the beak in the feathers. call: it clucks. */
export function henStand(a, t, o = {}) {
	a.reset(); const p = o.peck || 0, s = o.scratch || 0, r = o.preen || 0, c = o.call || 0, pick = p * (.35 + .65 * max(0, sin(t * 14)) * hold(frac(t / 1.6), .05, .15, .6, .7)), free = (1 - p) * (1 - s) * (1 - r);
	const b = 1 + .015 * sin(t * 3); a.p.body.scale.set(b, b, 1); a.wings(0);
	a.turn('body', .55 * p + .25 * s + .05 * r); a.move('body', 0, .3 * p); a.turn('neck', .6 * p + .55 * s - .35 * c - .1 * r, 1.5 * r); a.turn('head', .15 * p + .45 * pick + .1 * s + .2 * c * max(0, sin(t * 9)) + .5 * r + .2 * r * sin(t * 17), .9 * glance(t, 1.6, 1) * free + 1.1 * r, .35 * glance(t, 1.3, 2) * free);
	a.turn('jaw', .5 * c * max(0, sin(t * 9)) + .3 * pick); a.turn('tail', -.2 * p + .15 * flick(t, 2.3, .8, .3), .2 * sin(t * 30) * flick(t, 3.7, 1.5, .4)); wobble(a, t, .3 + .7 * max(p, c));
	a.both((q, k) => a.turn(q + '_fold', 0, 0, -k * (.12 * flick(t, 4.1, 2.2, .4) + .5 * (k > 0 ? r : 0) * .6)));
	a.both((q, k) => { const [x, y, z] = a.stand(q + '_leg'), u = frac(t / .36), on = s * (Math.floor(t / 1.1) % 2 === (k > 0 ? 0 : 1) ? 1 : 0), dz = on * (u < .45 ? mix(-2, 2.6, u / .45) : mix(2.6, -2, (u - .45) / .55)), up = on * (u < .45 ? .15 : 1.3 * sin((u - .45) / .55 * PI)); a.foot(q + '_leg', x, y - up, z + dz, .5 * up, true); });
}
/** The head stays where it is while the body walks on below it, and then jerks forward. That happens once for every step. */
export function henWalk(a, t, speed = .9) {
	a.reset(); const c = .46, w = t / c * 2 * PI, u = frac(t / c * 2 + .1), S = speed * 16 / a.scale * c / 2, go = u < .68 ? mix(.5, -.5, u / .68) : mix(-.5, .5, ease(u, .68, 1)); a.wings(0);
	a.move('body', .3 * sin(w), .25 * cos(w * 2)); a.turn('body', .04 * sin(w * 2), .04 * sin(w), .07 * sin(w));
	const g = clamp(S * .55, 0, 1.9) * go; a.turn('neck', -.16 * g); a.move('neck', 0, .1 * abs(g), -.35 * g); a.turn('head', .16 * g - .04 * sin(w * 2), .1 * sin(t * 1.3)); a.move('head', 0, 0, -.3 * g);
	a.turn('tail', .1 * sin(w * 2 - .6), .1 * sin(w)); wobble(a, t, .9); a.gait(t, speed, { cycle: c, duty: .58, lift: 1.5, phases: [0, .5] });
}
/** Runs with its neck out and its wings a bit open. */
export function henRun(a, t, speed = 3.6) {
	a.reset(); const c = .24, w = t / c * 2 * PI; a.wings(.0); a.both((q, k) => a.turn(q + '_fold', .1, 0, -k * (.3 + .08 * sin(w * 2)))); a.move('body', .25 * sin(w), .5 * sin(w * 2)); a.turn('body', .22, 0, .12 * sin(w)); a.turn('neck', .45 + .06 * sin(w * 2)); a.turn('head', -.6 - .05 * sin(w * 2)); a.turn('tail', .1 + .12 * sin(w * 2)); wobble(a, t, 1.4); a.gait(t, speed, { cycle: c, duty: .42, lift: 2.2, phases: [0, .5] });
}
/** It falls slowly, and beats its wings as fast as it can. */
export function henFlap(a, t) {
	a.reset(); const h = a.beat(t * 6.5, .95, { rise: .25 }); a.move('body', 0, -h * .5); a.turn('body', -.25 + .04 * sin(t * 40)); a.turn('neck', -.15); a.turn('head', .2); a.turn('tail', .35); a.turn('jaw', .3 * max(0, sin(t * 12))); wobble(a, t, 1.5); a.both((q, k) => { a.turn(q + '_leg', -.35 + .25 * sin(t * 22 + k), 0, k * .1); a.turn(q + '_foot', .5); });
}
/** Sits in the sun or on its nest: a ball of feathers. */
export function henSit(a, t, k = 1) {
	henStand(a, t); const b = 1 + .06 * k + .015 * sin(t * 2); a.p.body.scale.set(b, 1, b); a.p.body.position.y = a.rest.body.at[1] + 2.9 * k; a.turn('neck', .1 * k); a.move('neck', 0, .9 * k); a.both(q => { a.p[q + '_leg'].rotation.set(-1.1, 0, 0); a.p[q + '_shin'].rotation.set(1.7, 0, 0); a.p[q + '_foot'].rotation.set(-.4, 0, 0); a.p[q + '_leg'].scale.setScalar(1); });
}

/** chew: it stands and chews the cud. low: it stretches its neck and moos. */
export function cowStand(a, t, o = {}) {
	cowGraze(a, t, o.graze || 0); const m = o.low || 0; if (o.graze) return; a.turn('neck', -.05 - .3 * m, .25 * glance(t, .4, 1) * (1 - m)); a.turn('head', -.25 * m, .3 * glance(t, .5, 2) * (1 - m)); a.turn('jaw', .55 * m, .2 * sin(t * 6) * (1 - m)); a.turn('fringe', .05 * sin(t * 2)); hair(a, t, .3);
}
const hair = (a, t, k) => { a.both((s, q) => { a.turn(s + '_skirt', 0, 0, q * .12 * k * sin(t * 5)); a.turn(s + '_skirt_back', 0, 0, q * .12 * k * sin(t * 5 - .8)); }); a.turn('bib', .15 * k * sin(t * 5 + 1)); a.turn('mane', .15 * k * sin(t * 5 + 2)); a.turn('hump', 0, 0, .05 * k * sin(t * 5)); for (let i = 0; i < 4; i++) a.turn('shroom_' + i, .13 * k * sin(t * 5.3 - i * .7), 0, .1 * k * sin(t * 2.65 + i)); };
export function bigWalk(a, t, speed = 1.05) { cowWalk(a, t, speed); hair(a, t * 2.37, .8); }
/** A heavy gallop. Calves do it for fun, with a kick behind. */
export function cowRun(a, t, speed = 4, kick = 0) {
	a.reset(); const c = .46, w = t / c * 2 * PI; a.move('body', 0, .4 - 1.9 * max(0, sin(w - .9)) + .5 * cos(w)); a.turn('body', -.1 * sin(w - .25) + .2 * kick * sin(w)); a.turn('chest', -.06 * cos(w - .5)); a.turn('rump', .12 * cos(w - .5)); a.turn('neck', .1 + .12 * sin(w)); a.turn('head', -.05 - .1 * sin(w - .4)); a.turn('tail', 1 + .9 * kick + .3 * sin(w), .3 * sin(w * .5)); a.turn('tail_tip', .3 * sin(w - 1)); a.turn('udder', 0, 0, .15 * sin(w)); a.both((s, q) => a.turn(s + '_ear', -.4, 0, -q * .3 * sin(w))); hair(a, w / 5, 1.5);
	a.gait(t, speed, { cycle: c, duty: .36, lift: 3.4, phases: [0, .5, .12, .42], front: -1, hind: 0 });
}
