// How the animals of the warm lands move. t is in seconds.
import { PI, sin, cos, frac, clamp, mix, ease, hold } from './animal.js';
const WALK = [0, .75, .5, .25], { max, abs } = Math;
const breath = (a, t, k = 1, part = 'chest') => { const s = 1 + .012 * k * sin(t * 1.9); a.p[part]?.scale.set(s, s, 1); };
const flick = (t, every, at, len = .22) => { const u = frac(t / every) * every - at; return u > 0 && u < len ? sin(u / len * PI) : 0; };
const noise = (n, seed) => frac(sin(n * 12.9898 + seed * 78.233) * 43758.5453) * 2 - 1;
const glance = (t, pace, seed) => { const n = Math.floor(t * pace); return mix(noise(n - 1, seed), noise(n, seed), ease(frac(t * pace) / pace, 0, .14)); };
/** A thin tail that chases flies. */
const swish = (a, t, k = 1) => { const s = hold(frac(t / 2.9), .3, .4, .75, .95) * k; a.turn('tail', .06 + .25 * s, 0, .1 * sin(t * 2.1) + .65 * s * sin(t * 7.1)); a.turn('tail_tip', .1, 0, .12 * sin(t * 2.1 - .8) + .8 * s * sin(t * 7.1 - 1.1)); };

// Elephant. The ears lie back at .9 and stand out at 0.
function trunk(a, t, o = {}) {
	const up = o.up || 0, curl = o.curl || 0, eat = o.eat || 0, reach = o.reach || 0, w = t * 1.35, still = 1 - max(up, eat, reach);
	for (let i = 0; i < 6; i++) {
		const sway = .05 + .025 * i;
		a.turn('trunk_' + i, still * (.05 * sin(w * 1.3 - i * .7) - .02) - up * mix([.5, .55, .55, .4, .2, -.3][i], [.5, .6, .65, .6, .5, .35][i], curl) + eat * [.1, .15, .5, .85, .8, .5][i] * 1 + reach * [.25, -.1, -.1, -.05, -.3, -.5][i],
			0, still * sway * sin(w - i * .55) + (o.swing || 0) * sway * 2 * sin((o.beat || 0) - i * .5));
	}
}
const elephantEars = (a, t, out = 0) => a.both((s, k) => { const f = (1 - out) * (.14 * sin(t * 2.2) + .28 * max(0, sin(t * 1.1 + .4)) * sin(t * 5)) + out * .07 * sin(t * 6); a.turn(s + '_ear', 0, k * (mix(-.72, -.08, out) + f), k * .06 * sin(t * 2.2 - .5)); });
export function elephantWalk(a, t, speed = 1.3, o = {}) {
	a.reset(); const run = clamp((speed - 1.6) / 3), c = mix(1.7, .78, run), w = t / c * 2 * PI;
	a.move('body', .55 * sin(w), .25 * cos(w * 2) + .1); a.turn('body', .01 * sin(w * 2), 0, .03 * sin(w)); a.turn('chest', 0, .03 * sin(w), .01 * sin(w)); a.turn('rump', 0, -.04 * sin(w), -.02 * sin(w + .3));
	a.turn('neck', .03 + .035 * sin(w * 2 + .6) - .12 * (o.out || 0), -.04 * sin(w)); a.turn('head', .04 * sin(w * 2 + .2) - .1 * (o.out || 0), 0, -.03 * sin(w)); trunk(a, t, { up: o.up, swing: 1, beat: w }); elephantEars(a, t, o.out || 0); swish(a, t, .5); a.turn('tail', .5 * run);
	a.gait(t, speed, { cycle: c, duty: mix(.7, .56, run), lift: 1.7 + run, phases: WALK });
}
/** up: the trunk in the air, to trumpet. curl: bent back over the head, to spray. eat: it brings grass to the mouth. reach: it feels over the ground. rear: 0 to 1, up on the hind legs for the leaves. */
export function elephantStand(a, t, o = {}) {
	a.reset(); breath(a, t * .7, 1.2); const up = o.up || 0, v = (o.call || 0) * sin(t * 36); a.move('body', .35 * sin(t * .8), .2); a.turn('body', 0, 0, .018 * sin(t * .8));
	a.turn('neck', -.16 * up + .03 * sin(t * .9) + .05 * (o.reach || 0), .12 * glance(t, .3, 1)); a.turn('head', -.3 * up + .015 * v, 0, .03 * sin(t * .8)); a.turn('jaw', .35 * up + .02 * v + (o.eat || 0) * .1 * (1 + sin(t * 6)));
	trunk(a, t, o); elephantEars(a, t, o.out || 0); swish(a, t); a.plant({ left_front: [0, 0, -1.6], right_hind: [0, 0, 1.2] });
}

// Giraffe. It paces: both legs of one side nearly together, and the long neck rocks against them.
const giraffeEars = (a, t) => a.both((s, k) => a.turn(s + '_ear', .4 * flick(t + k * .35, 2.3, 1.2), k * .5 * flick(t + k * .4, 3.1, .5), 0));
function giraffeNeck(a, f) { for (let i = 0; i < 4; i++) { const [x, y = 0, z = 0] = f(i); a.turn('neck_' + i, x, y, z); } }
export function giraffeWalk(a, t, speed = 1.5) {
	a.reset(); const c = 1.5, w = t / c * 2 * PI;
	a.move('body', .7 * sin(w), .5 * cos(w * 2) + .1); a.turn('body', .015 * sin(w * 2), 0, .03 * sin(w)); a.turn('chest', 0, .03 * sin(w)); a.turn('rump', 0, -.04 * sin(w));
	giraffeNeck(a, i => [(i ? .012 : .07) * sin(w * 2 + .7 - i * .3) + (i ? 0 : .06), 0, -.014 * sin(w - i * .3)]); a.turn('head', -.05 - .05 * sin(w * 2 + .1)); a.turn('jaw', .03); giraffeEars(a, t); swish(a, t, .6);
	a.gait(t, speed, { cycle: c, duty: .66, lift: 3.2, phases: [0, .84, .5, .34] });
}
/** It looks slow when it gallops, and is not: the hind feet land outside and before the front ones. */
export function giraffeRun(a, t, speed = 8) {
	a.reset(); const c = .78, u = frac(t / c), w = u * 2 * PI;
	a.move('body', 0, .8 - 3 * max(0, sin(w - .8)) + .8 * cos(w)); a.turn('body', -.1 * sin(w - .3)); a.turn('chest', -.06 * cos(w - .5)); a.turn('rump', .1 * cos(w - .5));
	giraffeNeck(a, i => [(i ? .05 : .22) * sin(w - .5 - i * .25) + (i ? .02 : .2)]); a.turn('head', -.25 - .1 * sin(w - .9)); a.both((s, k) => a.turn(s + '_ear', -.5, 0, k * .2)); a.turn('tail', -1.9 + .2 * sin(w * 2)); a.turn('tail_tip', .5 + .3 * sin(w * 2 - 1));
	a.gait(t, speed, { cycle: c, duty: .3, lift: 7, phases: [0, .52, .1, .42], front: -2, hind: -1.5 });
}
/** drink: 0 to 1, the front legs spread wide and the head goes down to the water. browse: it pulls leaves with its tongue. */
export function giraffeStand(a, t, o = {}) {
	a.reset(); const d = o.drink || 0, b = o.browse || 0, s = ease(d, 0, .55), k = ease(d, .3, 1), pull = b * hold(frac(t / 1.5), .35, .55, .6, .85); breath(a, t);
	a.move('body', 0, .3 + 8.2 * s); a.turn('body', .27 * s); giraffeNeck(a, i => [k * [1.16, .2, .16, .14][i] - b * .1 + .012 * sin(t * .9 - i * .4) - .03 * pull, .05 * glance(t, .25, 1) * (1 - k), .02 * sin(t * .7 - i * .3) * (1 - k)]);
	a.turn('head', -.66 * k - .22 * b - .2 * pull + .04 * sin(t * 3) * k, .3 * glance(t, .35, 2) * (1 - k) * (1 - b), .12 * pull); a.turn('jaw', .1 * (1 + sin(t * 5.5)) * (1 - k * .6), .09 * sin(t * 5.5 + 1)); giraffeEars(a, t); swish(a, t);
	a.plant({ left_front: [8 * s, 0, -4 * s], right_front: [-8 * s, 0, -4 * s], left_hind: [.6 * s, 0, 1], right_hind: [-.6 * s, 0, -1] });
}
/** Two bulls stand side by side and swing their necks at each other. side: 1 or -1, where the other one stands. */
export function giraffeSpar(a, t, side = 1) {
	a.reset(); breath(a, t, 2); const u = frac(t / 2.4), back = hold(u, .0, .4, .42, .58), hit = hold(u, .44, .6, .66, .95); a.move('body', -side * 1.2 * hit, .4); a.turn('body', 0, 0, side * .05 * (back - hit));
	giraffeNeck(a, i => [.16 * back + .1, 0, side * ((i ? .16 : .3) * hit - (i ? .1 : .16) * back)]); a.turn('head', -.1, side * .4 * hit, side * .35 * hit); a.both((s, k) => a.turn(s + '_ear', -.6, 0, k * .2)); swish(a, t, .4);
	a.plant({ left_front: [2.5, 0, -1.5], right_front: [-2.5, 0, .5], left_hind: [2, 0, 1], right_hind: [-2, 0, -1] });
}

// Zebra
const zebraEars = (a, t) => a.both((s, k) => a.turn(s + '_ear', .35 * flick(t + k * .35, 2.1, 1.2), k * .9 * flick(t + k * .4, 2.9, .5, .5), 0));
export function zebraWalk(a, t, speed = 1.35) {
	a.reset(); const c = 1, w = t / c * 2 * PI;
	a.move('body', .2 * sin(w), .35 * cos(w * 2) + .1); a.turn('body', .012 * sin(w * 2), 0, .022 * sin(w)); a.turn('chest', 0, .03 * sin(w)); a.turn('rump', 0, -.04 * sin(w), -.02 * sin(w + .4));
	a.turn('neck', .14 + .08 * sin(w * 2 + .6)); a.turn('neck_top', -.02 * sin(w * 2)); a.turn('head', .05 - .05 * sin(w * 2 + .2), 0, -.02 * sin(w)); zebraEars(a, t); swish(a, t, .7); a.gait(t, speed, { cycle: c, duty: .64, lift: 2.2, phases: WALK });
}
export function zebraRun(a, t, speed = 8.5) {
	a.reset(); const c = .5, u = frac(t / c), w = u * 2 * PI;
	a.move('body', 0, 1 - 2.8 * max(0, sin(w - .9)) + .7 * cos(w)); a.turn('body', -.11 * sin(w - .25)); a.turn('chest', -.09 * cos(w - .5)); a.turn('rump', .15 * cos(w - .5));
	a.turn('neck', .34 + .15 * sin(w - .1)); a.turn('neck_top', .06); a.turn('head', -.18 - .09 * sin(w - .5)); a.both((s, k) => a.turn(s + '_ear', -.55, 0, k * .1)); a.turn('tail', .95 + .2 * sin(w)); a.turn('tail_tip', .2 + .3 * sin(w - .8));
	a.gait(t, speed, { cycle: c, duty: .25, lift: 5, phases: [0, .54, .1, .44], front: -1.5, hind: -.5 });
}
/** graze: down to the grass. bark: calls its herd. */
export function zebraStand(a, t, o = {}) {
	a.reset(); const k = o.graze || 0, b = o.bark || 0, pull = k * hold(frac(t / .9), .35, .55, .6, .9); breath(a, t, 1 + 2 * b); a.move('body', 0, .25 + .9 * k); a.turn('body', .08 * k);
	a.turn('neck', 1.28 * k + .02 * sin(t * 1.3) - .12 * b, .25 * glance(t, .35, 1) * (1 - k)); a.turn('neck_top', .3 * k); a.turn('head', -.5 * k - .14 * pull - .22 * b + .05 * b * sin(t * 15), .2 * glance(t, .5, 2) * (1 - k), .1 * pull); a.turn('jaw', .1 * k * (1 + sin(t * 8)) + .3 * b * (.5 + .5 * sin(t * 15)));
	zebraEars(a, t); swish(a, t); a.plant({ left_front: [0, 0, -3 * k], right_front: [0, 0, 1.4 * k], right_hind: [0, .8 * (1 - k), 1 * (1 - k), .5 * (1 - k)] });
}
/** Throws both hind feet back at whoever chases it. u from 0 to 1. */
export function zebraKick(a, t, u) {
	a.reset(); const dip = hold(u, 0, .22, .25, .45), k = hold(u, .22, .45, .55, .9), out = hold(u, .36, .5, .56, .74); a.turn('body', .42 * k - .08 * dip); a.move('body', 0, .6 * dip - 2.2 * k, 1.5 * k); a.turn('neck', .5 * k); a.turn('head', -.3 * k); a.both((s, q) => a.turn(s + '_ear', -.8, 0, q * .2)); a.turn('tail', 1.2 * k);
	a.plant({ left_front: [.5, 0, 0], right_front: [-.5, 0, .8], left_hind: [0, 9 * k + 4 * out, 1 * k + 11 * out, 1.5 * out + .6 * k], right_hind: [0, 9 * k + 3 * out, 11 * out, 1.5 * out + .6 * k] });
}

// Lion
const lionTail = (a, w, k, base = 0) => { for (let i = 0; i < 3; i++) a.turn('tail_' + i, base + .1 * k * sin(w * .7 - i), k * (.22 + .12 * i) * sin(w - i * .8)); };
const mane = (a, w, k = 1) => { a.turn('mane', .012 * k * sin(w), 0, .02 * k * sin(w * .5)); a.turn('bib', .05 * k * sin(w - .8), 0, .06 * k * sin(w * .5 - .6)); };
const catEars = (a, t) => a.both((s, k) => a.turn(s + '_ear', -.2 * flick(t + k * .3, 2.6, 1.1), k * .4 * flick(t + k * .3, 2.2, .4), k * .2 * flick(t, 3.4, 2)));
export function lionWalk(a, t, speed = 1.1, o = {}) {
	a.reset(); const c = 1.05, w = t / c * 2 * PI, st = o.stalk || 0;
	a.move('body', .3 * sin(w), .25 * cos(w * 2) + .15 + 2.4 * st); a.turn('body', .01 * sin(w * 2), .03 * sin(w), .035 * sin(w)); a.turn('chest', 0, .07 * sin(w), .02 * sin(w + .5)); a.turn('rump', 0, -.09 * sin(w), -.03 * sin(w));
	a.turn('neck', .12 + .05 * sin(w * 2 + .5) - .05 * st, -.07 * sin(w)); a.turn('head', -.02 - .03 * sin(w * 2) * (1 - st), -.05 * sin(w), -.03 * sin(w)); a.turn('jaw', .05 + .04 * sin(t * 4)); mane(a, w * 2); catEars(a, t); lionTail(a, w - .6, .8 * (1 - .6 * st), .05 * st);
	a.gait(t, speed, { cycle: c, duty: .66, lift: 1.9, phases: WALK });
}
/** A sprint: the whole back bends and stretches. */
export function lionRun(a, t, speed = 9) {
	a.reset(); const c = .46, u = frac(t / c), w = u * 2 * PI;
	a.move('body', 0, .9 - 2.9 * max(0, sin(w - .9)) + .7 * cos(w)); a.turn('body', -.14 * sin(w - .2)); a.turn('chest', -.24 * cos(w - .5)); a.turn('rump', .32 * cos(w - .5)); a.turn('neck', .12 + .2 * cos(w - .5)); a.turn('head', -.08 + .07 * sin(w)); a.turn('jaw', .15);
	mane(a, w, 3); a.both((s, k) => a.turn(s + '_ear', -.5, 0, k * .2)); lionTail(a, w, .5, .25); a.gait(t, speed, { cycle: c, duty: .22, lift: 4.6, phases: [0, .56, .1, .47], front: -2.2, hind: -1 });
}
/** roar: 0 to 1, neck out and jaw wide, the whole chest works. */
export function lionStand(a, t, o = {}) {
	a.reset(); const k = o.roar || 0, v = k * sin(t * 34) * (.5 + .5 * sin(t * 3.3)); breath(a, t, 1 + 5 * k); a.move('body', 0, .25 + .5 * k); a.turn('chest', .06 * k); a.turn('neck', .2 * k + .02 * sin(t * 1.1) + .012 * v, .25 * glance(t, .35, 1) * (1 - k)); a.turn('head', -.34 * k + .02 * v, .35 * glance(t, .45, 2) * (1 - k)); a.turn('jaw', k * (.55 + .14 * sin(t * 3.3)) + .02 * v);
	mane(a, t * 2, 1 + 2 * k); a.turn('bib', .03 * v); catEars(a, t); a.both((s, q) => a.turn(s + '_ear', -.45 * k, 0, q * .15 * k)); lionTail(a, t * 1.7, .7); a.plant({ left_front: [0, 0, -1.4 - .6 * k], right_front: [0, 0, .6], right_hind: [0, 0, 1.2] });
}
/** Lies like a sphinx with its head up. sleep: 0 to 1, on its side in the shade. */
export function lionLie(a, t, o = {}) {
	a.reset(); const z = o.sleep || 0, b = sin(t * (z > .5 ? 1.2 : 1.7)), s = 1 + .014 * b; a.p.body.scale.set(s, s, 1); a.move('body', 0, mix(6.9, 8.2, z)); a.turn('body', 0, 0, 1.22 * z);
	a.turn('neck', mix(-.12 + .02 * b, .25, z), .2 * glance(t, .25, 1) * (1 - z)); a.turn('head', mix(.02, .2, z), .4 * glance(t, .33, 2) * (1 - z), 0); const y = (1 - z) * hold(frac(t / 9), .5, .58, .68, .76); a.turn('head', -.35 * y); a.turn('jaw', .75 * y + .03); mane(a, t * 1.5); catEars(a, t);
	for (let i = 0; i < 3; i++) a.turn('tail_' + i, [.62, -.3, -.38][i] * (1 - z) + .3 * z * (i === 0), (1 - z) * (.3 + .25 * i) + .2 * flick(t, 3, 1.2, .7) * i);
	a.both((q, k) => { const r = mix(0, .25, z) * k; a.p[q + '_front'].rotation.set(mix(-1.42, -1.1 + .2 * k, z), 0, r * .3); a.p[q + '_front_low'].rotation.x = mix(-.1, .35, z); a.p[q + '_front_foot'].rotation.x = mix(1.5, .5, z); a.p[q + '_hind'].rotation.set(mix(-1.3, -.7 + .2 * k, z), -k * .25 * (1 - z), -k * .15 * (1 - z)); a.p[q + '_hind_low'].rotation.x = mix(2.35, .75, z); a.p[q + '_hind_foot'].rotation.x = mix(-1.05, .2, z); });
}
/** From the grass onto its prey. u from 0 to 1. */
export function lionPounce(a, t, u) {
	a.reset(); const down = hold(u, 0, .2, .22, .36), air = hold(u, .24, .5, .6, .92); a.move('body', 0, 2.6 * down - 7 * sin(PI * clamp((u - .25) / .7)) * (u > .25), 1.5 * down - 2 * air); a.turn('body', -.3 * hold(u, .22, .4, .5, .7) + .22 * hold(u, .6, .8, .84, 1)); a.turn('chest', -.12 * air); a.turn('rump', .2 * air); a.turn('neck', .1); a.turn('head', -.1); a.turn('jaw', .6 * air); a.both((s, k) => a.turn(s + '_ear', -.6, 0, k * .2)); lionTail(a, t * 9, .3, .2 * air); mane(a, t * 8, 2);
	const L = 7 * sin(PI * clamp((u - .25) / .7)) * (u > .25); a.plant({ left_front: [1 * air, L + 2.5 * air, -7 * air], right_front: [-1 * air, L + 2 * air, -6 * air], left_hind: [0, L * .9, 6 * air, .9 * air], right_hind: [0, L * .9, 7 * air, .9 * air] });
}

// Rhino
const rhinoEars = (a, t) => a.both((s, k) => a.turn(s + '_ear', 0, k * .9 * glance(t + k * .7, .6, 2 + k), k * .15 * flick(t, 2.2, 1)));
export function rhinoWalk(a, t, speed = 1.1) {
	a.reset(); const c = 1.2, w = t / c * 2 * PI;
	a.move('body', .4 * sin(w), .25 * cos(w * 2) + .1); a.turn('body', .01 * sin(w * 2), 0, .03 * sin(w)); a.turn('chest', 0, .035 * sin(w), .015 * sin(w)); a.turn('rump', 0, -.05 * sin(w), -.025 * sin(w + .3)); a.turn('neck', .08 + .05 * sin(w * 2 + .5), -.04 * sin(w)); a.turn('head', .03 * sin(w * 2 + .1), 0, -.03 * sin(w)); rhinoEars(a, t); swish(a, t, .7);
	a.gait(t, speed, { cycle: c, duty: .68, lift: 1.6, phases: WALK });
}
/** Charges with its horn low. k: how low. */
export function rhinoRun(a, t, speed = 7, k = 1) {
	a.reset(); const c = .5, u = frac(t / c), w = u * 2 * PI; a.move('body', 0, .5 - 1.5 * max(0, sin(w - .9)) + .6 * cos(w)); a.turn('body', -.07 * sin(w - .25) + .03 * k); a.turn('chest', -.04 * cos(w - .5)); a.turn('rump', .08 * cos(w - .5)); a.turn('neck', .22 * k + .1 * sin(w)); a.turn('head', .12 * k - .07 * sin(w - .4)); a.both((s, q) => a.turn(s + '_ear', -.7, 0, q * .2)); a.turn('tail', -2.2); a.turn('tail_tip', .3 * sin(w * 2));
	a.gait(t, speed, { cycle: c, duty: .3, lift: 3.4, phases: [0, .54, .12, .44], front: -1 });
}
/** graze: lips to the grass. paw: scrapes the ground before it runs. */
export function rhinoStand(a, t, o = {}) {
	a.reset(); const k = o.graze || 0, p = o.paw || 0, u = frac(t / 1.1), lift = p * hold(u, .1, .3, .5, .7); breath(a, t, 1 + 2 * p); a.move('body', 0, .2 + .5 * k); a.turn('body', .04 * k); a.turn('neck', .32 * k + .22 * p, .14 * glance(t, .3, 1) * (1 - k)); a.turn('head', .32 * k + .1 * p * sin(t * 5.7) + .04 * k * sin(t * 4), .12 * k * sin(t * 1.1), .07 * p * sin(t * 5)); a.turn('jaw', .1 * k * (1 + sin(t * 7)));
	rhinoEars(a, t); swish(a, t); a.plant({ left_front: [0, 2.2 * lift, 3.4 * p * (hold(u, .28, .52, .55, .9)) - 2 * p, .5 * lift], right_front: [0, 0, .6], right_hind: [0, 0, 1] });
}

// Flamingo
/** The neck as an S, as a hook down to the water, or straight up. Angles are added to how it was built. */
const NECK = { feed: [.5, .75, .72, .3, .18, .55], high: [-.95, .42, .44, .06, -.22, .12], fly: [.28, .78, .58, 0, -.3, -.15], sleep: [-.5, -.9, -.95, -.8, -.5, .2] };
function bow(a, kind, k) { NECK[kind].forEach((v, i) => a.turn(i < 5 ? 'neck_' + i : 'head', v * k)); }
export function flamingoStand(a, t, o = {}) {
	a.reset(); a.wings(0); const f = o.feed || 0, h = o.high || 0, one = o.one || 0, salute = o.salute || 0; breath(a, t, 1.4, 'body'); bow(a, 'feed', f); bow(a, 'high', h); a.turn('body', .34 * f); a.move('body', -.6 * one, .1 + .7 * f);
	a.turn('neck_0', 0, .45 * f * sin(t * 1.4) + .1 * glance(t, .4, 1) * (1 - f)); a.turn('head', .1 * f * sin(t * 11), h * 1.5 * (frac(t * 1.1) < .5 ? 1 : -1) * ease(abs(frac(t * 2.2) - .5) * 2, 0, .5) + .5 * glance(t, .5, 2) * (1 - h) * (1 - f)); a.turn('jaw', .12 * f * (1 + sin(t * 22)) + .25 * h * max(0, sin(t * 9)));
	if (salute > .02) a.wings(salute, .18 + .03 * sin(t * 8), .05, -.05);
	a.both((s, k) => { const [x, y, z] = a.stand(s + '_leg'); a.foot(s + '_leg', x - (k > 0 ? 0 : .8 * one * 0), y - (k > 0 ? 12.5 * one : 0), z + (k > 0 ? 3 * one : 0), k > 0 ? 1.1 * one : 0, false); });
}
export function flamingoWalk(a, t, speed = .8, o = {}) {
	a.reset(); a.wings(0); const c = mix(1.05, .5, clamp((speed - .8) / 2)), w = t / c * 2 * PI; bow(a, 'high', o.high || 0); bow(a, 'feed', o.feed || 0); a.move('body', -.35 * sin(w), .1 + .2 * cos(w * 2)); a.turn('body', .02 * sin(w * 2), 0, .03 * sin(w)); a.turn('neck_0', .05 * sin(w * 2)); a.turn('neck_2', -.05 * sin(w * 2)); a.turn('head', -.03 * sin(w * 2), (o.high || 0) * 1.3 * glance(t, 1.6, 2));
	a.gait(t, speed, { cycle: c, duty: .62, lift: 4.4, phases: [0, .5] });
}
export function flamingoFly(a, t, beat = 1, o = {}) { // land: legs reach for the ground
	a.reset(); const l = o.land || 0, h = beat > .02 ? a.beat(t * 2.9, .62 * beat, { rise: .12 }) : (a.wings(1, .12, -.05, .04), 0); a.move('body', 0, -h * 1.1); a.turn('body', .2 - .5 * l); bow(a, 'fly', 1 - .6 * l); a.turn('neck_0', .05 * h);
	a.both(s => { a.turn(s + '_leg', mix(1.38, .3, l)); a.turn(s + '_shin', mix(.03, -.3, l)); a.turn(s + '_foot', mix(1.3, .4, l)); });
}

// Toucan
/** toss: 0 to 1, throws a berry up and catches it. call: nods and croaks. */
export function toucanSit(a, t, o = {}) {
	a.reset(); a.wings(0); const c = o.call || 0, s = o.toss || 0, n = c * sin(t * 8.5), up = hold(s, 0, .3, .5, .9); breath(a, t * 1.7, 1.5, 'body'); a.turn('body', .08 * n - .15 * up); a.move('body', 0, .25 * abs(n)); a.turn('head', -.1 * n - .22 * c - .8 * up, .9 * glance(t, .9, 1) * (1 - c) * (1 - up), .45 * glance(t, .7, 2) * (1 - c) * (1 - up)); a.turn('jaw', .3 * c * max(0, sin(t * 17)) + .42 * hold(s, .2, .35, .55, .7));
	a.turn('tail', .16 * n + .35 * flick(t, 2.4, .6, .3) + .2 * c); a.both(q => { a.turn(q + '_leg', -.08 * n + .15 * up); });
}
/** Flaps a few times, then glides with its beak in front. */
export function toucanFly(a, t, o = {}) {
	a.reset(); const b = o.beat ?? 1, l = o.land || 0, h = b > .02 ? a.beat(t * 6.5, .8 * b, { rise: .15 }) : (a.wings(1, .08, -.04, .06), 0); a.move('body', 0, -h * .5); a.turn('body', .58 - .7 * l - (o.climb || 0)); a.turn('head', -.56 + .5 * l + (o.climb || 0)); a.turn('tail', -.1 - .4 * l + .05 * h); a.both(s => { a.turn(s + '_leg', mix(1.1, -.3, l)); a.turn(s + '_foot', mix(.8, .2, l)); });
}

// Peacock
/** fan: 0 shut, 1 a wheel. The feathers rise together and then spread. rattle: they shiver. */
export function fan(a, t, k, rattle = 0) {
	const f = a.p.fan; if (!f) return; f.visible = k > .03; for (let i = 0; i < 3; i++) if (a.p['train_' + i]) a.p['train_' + i].visible = k < .12;
	if (k <= .03) return; const up = ease(k, 0, .6), wide = .06 + .94 * ease(k, .25, 1); a.turn('fan', 1.72 * (up - 1) * -1 - .12 * up + .02 * sin(t * 1.3)); const s = .9 + .1 * ease(k); f.scale.set(s, s, s);
	for (const n in a.p) if (n.startsWith('fan_')) { const i = +n.split('_')[2], r = a.rest[n].turn[2]; a.p[n].rotation.z = r * wide + rattle * .012 * sin(t * 62 + i * 2.4); a.p[n].rotation.x = rattle * .03 * sin(t * 57 + i * 1.7) - .1 * up * (1 - abs(r) / 3); }
}
const peaHead = (a, t) => { a.turn('neck_0', .04 * sin(t * 1.1)); a.turn('head', 0, .8 * glance(t, .8, 1), .2 * glance(t, .6, 2)); };
export function peacockStand(a, t, o = {}) {
	a.reset(); a.wings(0); const k = o.fan || 0, c = o.call || 0, p = o.peck || 0, n = p * (.5 + .5 * sin(t * 10)); breath(a, t, 1.4, 'body'); if (!(c || p)) peaHead(a, t); fan(a, t, k, o.rattle || 0);
	a.turn('body', .12 * k + .62 * p - .1 * c); a.move('body', 0, .1 + .5 * p); a.turn('neck_0', -.38 * k + .55 * p + .12 * c + .12 * n); a.turn('neck_1', .1 * k + .45 * p - .2 * c); a.turn('neck_2', .15 * k + .3 * p - .1 * c); a.turn('head', .12 * k - .3 * p + .25 * n - .1 * c + .03 * c * sin(t * 30)); a.turn('jaw', .5 * c); a.turn('tail', -.25 * k - .2 * p);
	for (let i = 0; i < 3; i++) a.turn('train_' + i, -.18 * p * (i === 0) + .01 * sin(t * 1.4 - i)); if (k > .3) a.both((s, q) => { a.turn(s + '_fold', .1 * k, q * .22 * k, -q * .16 * k + q * .04 * k * sin(t * 40) * (o.rattle || 0)); }); a.gait(0, 0, { cycle: 1, duty: .6, lift: 0, phases: [0, .5] }, 0);
}
export function peacockWalk(a, t, speed = .9, o = {}) {
	a.reset(); a.wings(0); const k = o.fan || 0, c = mix(.8, .36, clamp((speed - .9) / 3)), w = t / c * 2 * PI, run = clamp((speed - .9) / 3); fan(a, t, k, o.rattle || 0); a.move('body', -.25 * sin(w), .15 + .2 * cos(w * 2)); a.turn('body', .12 * k + .2 * run, .03 * sin(w), .04 * sin(w)); const nod = (1 - .7 * k) * sin(w * 2 + .6); a.turn('neck_0', .12 * nod - .38 * k + .2 * run); a.turn('neck_1', -.06 * nod + .1 * k); a.turn('neck_2', .15 * k); a.turn('head', -.07 * nod + .12 * k - .3 * run); a.turn('tail', -.1);
	for (let i = 0; i < 3; i++) a.turn('train_' + i, .012 * sin(w * 2 - i * .8), .035 * sin(w - .8 - i * .7)); a.gait(t, speed, { cycle: c, duty: mix(.62, .45, run), lift: 2.6, phases: [0, .5] });
}
export function peacockFly(a, t, o = {}) {
	a.reset(); const l = o.land || 0, h = a.beat(t * 4.6, .85, { rise: .2 }); fan(a, t, 0); a.move('body', 0, -h); a.turn('body', .12 - .4 * l - (o.climb || 0)); a.turn('neck_0', .42); a.turn('neck_1', .1); a.turn('head', -.55 + .3 * l); a.turn('tail', -.05 + .3 * l); for (let i = 0; i < 3; i++) a.turn('train_' + i, .05 * sin(t * 9 - i * 1.1) + .03 * l, .03 * sin(t * 5 - i)); a.both(s => { a.turn(s + '_leg', mix(1.2, .1, l)); a.turn(s + '_shin', mix(.3, -.2, l)); a.turn(s + '_foot', mix(1, .3, l)); });
}
