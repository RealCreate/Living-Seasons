// How the animals of the mountains and woods move. t is in seconds.
import { PI, sin, cos, frac, clamp, mix, ease, hold } from './animal.js';
const WALK = [0, .75, .5, .25], { max, abs } = Math;
const breath = (a, t, k = 1, part = 'chest') => { const s = 1 + .012 * k * sin(t * 1.9); a.p[part]?.scale.set(s, s, 1); };
const flick = (t, every, at, len = .22) => { const u = frac(t / every) * every - at; return u > 0 && u < len ? sin(u / len * PI) : 0; };
const noise = (n, seed) => frac(sin(n * 12.9898 + seed * 78.233) * 43758.5453) * 2 - 1;
const glance = (t, pace, seed) => { const n = Math.floor(t * pace); return mix(noise(n - 1, seed), noise(n, seed), ease(frac(t * pace) / pace, 0, .14)); };
const ears = (a, t) => a.both((s, k) => a.turn(s + '_ear', -.2 * flick(t + k * .3, 2.6, 1.1), k * .4 * flick(t + k * .3, 2.2, .4), k * .2 * flick(t, 3.4, 2)));
/** Front legs that hold something before the chest. k: 0 to 1. */
const hands = (a, k, up, low, foot, turn = 0) => k > .01 && a.both((s, q) => { const f = a.p[s + '_front'], l = a.p[s + '_front_low'], h = a.p[s + '_front_foot'], x = typeof up === 'function' ? up(q) : up; f.rotation.set(mix(f.rotation.x, x, k), 0, mix(f.rotation.z, q * turn, k)); l.rotation.x = mix(l.rotation.x, low, k); h.rotation.x = mix(h.rotation.x, foot, k); });

// Eagle
/** call: it throws its head up and screams. spread: the wings half open, to threaten. */
export function eagleSit(a, t, o = {}) {
	a.reset(); const c = o.call || 0, s = o.spread || 0, v = c * (.5 + .5 * sin(t * 15)), e = o.eat || 0, rip = e * hold(frac(t / 1.3), .3, .5, .55, .75); a.p.fish.visible = !!o.fish;
	s > .02 ? a.wings(.55 * s, .55 * s + .04 * sin(t * 9), .5, .9) : a.wings(0); breath(a, t, 1.5, 'body'); a.turn('body', .3 * c + .35 * e + .3 * s); a.move('body', 0, 1.1 * c + 1.2 * e + .9 * s); a.turn('shoulders', -.55 * s); a.turn('neck', -.25 * c + .95 * e - .35 * rip - .2 * s, .5 * glance(t, .5, 1) * (1 - c) * (1 - e)); a.turn('head', -.5 * c - .06 * v + .35 * e - .3 * rip, .75 * glance(t, .8, 2) * (1 - c) * (1 - e), .22 * glance(t, .7, 3) * (1 - c)); a.turn('jaw', .35 * v + .15 * rip); a.turn('tail', -.2 * c - .15 * flick(t, 3.1, 1, .4));
	a.both((q, k) => { a.turn(q + '_leg', -.3 * c - .35 * e - .3 * s); a.turn(q + '_fold', 0, 0, -k * (.05 * c + .1 * flick(t + 1, 4.3, 2, .5))); });
}
/** beat: 1 strong slow wings, 0 it soars and only steers with the tips. dive: 0 to 1, wings drawn in. grab: feet in front. bank: it leans into a turn. */
export function eagleFly(a, t, o = {}) {
	a.reset(); const b = o.beat ?? 1, d = o.dive || 0, g = o.grab || 0; a.p.fish.visible = !!o.fish; let h = 0;
	if (d > .02) a.wings(1 - .25 * d, .16 - .1 * d + .7 * g, -.06 + .3 * d, .8 * d); else if (b > .02) h = a.beat(t * 2.1, .72 * b, { rise: .2 }); else a.wings(1, .17 + .02 * sin(t * 1.7), -.07 + .02 * sin(t * 2.3), -.05);
	a.both((s, k) => { for (let i = 0; i < 5; i++) a.turn(`${s}_finger_${i}`, 0, k * (.16 * (2 - i) * d), -k * (.16 + .05 * sin(t * 6 + i) - .3 * h)); });
	a.move('body', 0, -h * 1.5); const tip = .92 + .75 * d - 1.05 * g - (o.climb || 0); a.turn('body', tip, 0, (o.bank || 0)); a.turn('shoulders', -tip - .36 + .5 * d); a.turn('neck', -.3 - .2 * d + .4 * g); a.turn('head', -.62 - .4 * d + .6 * g + .05 * h, .35 * glance(t, .6, 2) * (1 - d)); a.turn('tail', -.06 + .75 * g, .12 * sin(t * 1.3), .18 * sin(t * 1.1) - .6 * (o.bank || 0));
	const fold = 1 - g; a.both(s => { a.turn(s + '_leg', mix(-.7, o.fish ? -.55 : .5, fold)); a.turn(s + '_foot', mix(-.3, o.fish ? .1 : .9, fold)); });
}

// Woodpecker
/** On the side of a trunk: the game turns it upright. drum: it hammers, in bursts. */
export function peckerCling(a, t, o = {}) {
	a.reset(); a.wings(0); const d = o.drum || 0, hit = d * (.5 + .5 * sin(t * 62)), side = (1 - d) * .9 * glance(t, .9, 1), hop = o.hop || 0; a.p.body.scale.set(1, 1, 1); a.turn('body', -.5 - .08 * d + .1 * hit + .2 * hop); a.move('body', 0, -2.2 * hop, -1.6 - .5 * hit);
	a.turn('head', .48 - .3 * d + .55 * hit, side, .35 * glance(t, .8, 2) * (1 - d)); a.turn('jaw', .05); a.turn('tail', .02 + .2 * hop + .05 * hit); a.both((s, k) => { a.turn(s + '_leg', -.95 - .4 * hop, 0, k * .2); a.turn(s + '_foot', -.1 - .3 * hop); a.turn(s + '_fold', 0, 0, -k * .02 * hit); });
}
export function peckerSit(a, t, o = {}) {
	a.reset(); a.wings(0); const p = o.peck || 0, c = o.call || 0; breath(a, t * 2, 1.5, 'body'); a.turn('body', .8 * p - .1 * c); a.turn('head', .4 * p - .3 * c + .1 * c * sin(t * 26), 1 * glance(t, 1, 1) * (1 - p) * (1 - c), .4 * glance(t, .9, 2) * (1 - p)); a.turn('jaw', .5 * c * max(0, sin(t * 26))); a.turn('tail', .12 * flick(t, 2.1, .6, .3)); a.both(s => a.turn(s + '_leg', -.8 * p + .1 * c));
}
/** In waves: some quick beats up, and then a moment with shut wings. */
export function peckerFly(a, t, o = {}) {
	a.reset(); const u = frac(t / .62), on = o.land ? 1 : u < .6 ? 1 : 0; const h = on ? a.beat(t * 11, .95, { rise: .15 }) : (a.wings(.4, .05, .1, 1.2), 0); a.both(s => { a.p[s + '_fold'].visible = false; }); a.move('body', 0, -h * .5); const tip = .85 - .9 * (o.land || 0) - .2 * sin(u * 2 * PI); a.turn('body', tip); a.turn('shoulders', -tip - .5 + .4 * (o.land || 0)); a.turn('head', -.82 + .7 * (o.land || 0) + .18 * sin(u * 2 * PI)); a.turn('tail', -.1 + .5 * (o.land || 0)); a.both(s => { a.turn(s + '_leg', mix(.6, -.6, o.land || 0)); a.turn(s + '_foot', mix(.8, .2, o.land || 0)); });
}

// Badger
export function badgerWalk(a, t, speed = .75) {
	a.reset(); const run = clamp((speed - .75) / 3), c = mix(.66, .36, run), w = t / c * 2 * PI;
	a.move('body', .35 * sin(w), .15 + .2 * sin(w * 2) - .5 * run * max(0, sin(w - .9))); a.turn('body', .02 * sin(w * 2) - .09 * run * sin(w - .2), .06 * sin(w), .09 * sin(w) * (1 - run)); a.turn('chest', .14 * run * cos(w - .4), -.09 * sin(w), -.04 * sin(w)); a.turn('rump', -.14 * run * cos(w - .4), .05 * sin(w)); a.turn('neck', .1 + .05 * sin(w * 2), -.05 * sin(w)); a.turn('head', -.04 * sin(w * 2 + .4) + .06, .12 * sin(t * 2.1) * (1 - run), -.05 * sin(w)); a.turn('tail', .1 * sin(w * 2), .25 * sin(w - .7)); ears(a, t);
	a.gait(t, speed, { cycle: c, duty: mix(.64, .42, run), lift: mix(1.3, 1.9, run), phases: run > .5 ? [0, .5, .08, .58] : WALK });
}
/** sniff: the nose goes over the ground and up into the air. growl: low, teeth shown, all hair up. */
export function badgerStand(a, t, o = {}) {
	a.reset(); const g = o.growl || 0, n = sin(t * 21) * .03, up = (1 - g) * hold(frac(t / 4.4), .55, .65, .85, .95), dn = (1 - g) * (1 - up); breath(a, t, 1.5 + 3 * g); if (g) a.p.rump.scale.set(1 + .07 * g, 1 + .07 * g, 1); a.move('body', 0, .15 + .5 * g); a.turn('body', .08 * g - .06 * up); a.turn('neck', .2 * dn - .3 * up + .12 * g, .3 * glance(t, .45, 1) * (1 - g)); a.turn('head', .22 * dn - .28 * up - .22 * g + n, .35 * glance(t, .6, 2) * (1 - g), .07 * g * sin(t * 3)); a.turn('jaw', .42 * g + .03 * g * sin(t * 31)); a.turn('tail', -.5 * g + .1 * sin(t), .15 * sin(t * 1.7)); ears(a, t); a.plant({ left_front: [0, 0, -.8], right_hind: [0, 0, .7] });
}
/** The front paws throw earth out behind it, by turns. k: how far down it is. */
export function badgerDig(a, t, k = 1) {
	a.reset(); const w = t * 15; a.move('body', .25 * sin(w) * k, .9 * k + .15 * sin(w * 2)); a.turn('body', .3 * k + .02 * sin(w * 2), 0, .04 * sin(w) * k); a.turn('chest', .1 * k, .05 * sin(w) * k); a.turn('rump', -.06 * k, -.06 * sin(w) * k); a.turn('neck', .28 * k); a.turn('head', .1 * k + .05 * sin(w * 2) * k, .12 * sin(t * 1.3) * k); a.turn('tail', -.5 * k, .3 * sin(w * .5) * k); a.both((s, q) => a.turn(s + '_ear', -.4 * k));
	const d = q => { const u = frac(w / (2 * PI) + (q > 0 ? 0 : .5)); return [0, 2.1 * k * max(0, sin(u * 2 * PI)), (-2.6 + 2.8 * cos(u * 2 * PI)) * k, .4 * k]; }; a.plant({ left_front: d(1), right_front: d(-1), left_hind: [.9 * k, 0, .5 * k], right_hind: [-.9 * k, 0, .5 * k] });
}
/** Curled up, the nose below the tail. */
export function badgerSleep(a, t, k = 1) {
	a.reset(); const b = 1 + .02 * sin(t * 1.3) * k; a.p.body.scale.set(b, b, 1); a.move('body', 0, 2.9 * k); a.turn('chest', .08 * k, .5 * k); a.turn('neck', .28 * k, .6 * k); a.turn('head', .2 * k, .65 * k, .25 * k); a.turn('rump', 0, -.42 * k); a.turn('tail', .5 * k, -1.1 * k); a.both((s, q) => { a.turn(s + '_ear', 0, 0, q * .3 * flick(t, 4, 2)); });
	if (k > .5) a.both((s, q) => { a.p[s + '_front'].rotation.set(-1.15, 0, 0); a.p[s + '_front_low'].rotation.x = -.5; a.p[s + '_front_foot'].rotation.x = 1.6; a.p[s + '_hind'].rotation.set(-1.2, 0, -q * .15); a.p[s + '_hind_low'].rotation.x = 1.9; a.p[s + '_hind_foot'].rotation.x = -.7; }); else a.plant();
}

// Raccoon
const ringTail = (a, w, k, base = 0) => { for (let i = 0; i < 4; i++) a.turn('tail_' + i, base + .05 * k * sin(w * .8 - i), k * (.14 + .05 * i) * sin(w - i * .7)); };
export function raccoonWalk(a, t, speed = .9) {
	a.reset(); a.p.berry.visible = false; const run = clamp((speed - .9) / 3), c = mix(.72, .38, run), w = t / c * 2 * PI;
	a.move('body', .3 * sin(w), .1 + .2 * cos(w * 2) - 1.2 * run * max(0, sin(w - .9))); a.turn('body', .02 * sin(w * 2) - .16 * run * sin(w - .2), .04 * sin(w), .07 * sin(w) * (1 - run)); a.turn('chest', .24 * run * cos(w - .4), -.08 * sin(w) * (1 - run)); a.turn('rump', -.18 * run * cos(w - .4), .04 * sin(w)); a.turn('neck', .16 + .05 * sin(w * 2)); a.turn('head', .04 - .05 * sin(w * 2 + .3), .1 * sin(t * 1.7) * (1 - run), -.04 * sin(w)); ringTail(a, w * (1 - .3 * run) - .7, .8, .02 + .05 * run); ears(a, t);
	a.gait(t, speed, { cycle: c, duty: mix(.64, .38, run), lift: mix(1.5, 2.4, run), phases: run > .5 ? [0, .5, .07, .57] : WALK });
}
/** up: on its hind legs, to look around. */
export function raccoonStand(a, t, o = {}) {
	a.reset(); a.p.berry.visible = false; const u = o.up || 0, n = glance(t, .6, 3); breath(a, t * 1.5, 1.5); a.move('body', 0, .15 - 2.2 * u, 1.8 * u); a.turn('body', -1.02 * u); a.turn('chest', -.12 * u); a.turn('neck', .35 * u + .1 * (1 - u)); a.turn('head', .74 * u + .05 * sin(t * 1.2), .75 * n, .15 * n); ringTail(a, t * 1.4, .7); a.turn('tail_0', 1.05 * u); ears(a, t); a.plant(); hands(a, ease(u, .05, .6), .35, -.7, .7, .1);
}
/** Sits on its back feet. eat: it turns a berry in its hands. wash: it rubs it in the water before it. */
export function raccoonSit(a, t, o = {}) {
	a.reset(); const e = o.eat || 0, w = o.wash || 0, n = sin(t * 11), bite = e * hold(frac(t / 1.5), .2, .35, .7, .85); a.p.berry.visible = e + w > .3; breath(a, t * 1.5, 1.5); const k = max(e, w), up = .78 - .5 * w; a.move('body', 0, 1.5 * k + .9 * w, .6 * k); a.turn('body', -up * k); a.turn('chest', -.14 * e + .2 * w); a.turn('neck', .42 * e - .05 * w, .35 * glance(t, .5, 1) * w); a.turn('head', .52 * e + .06 * bite * sin(t * 20) - .1 * w, .3 * glance(t, .7, 2) * (1 - bite) * k, .1 * glance(t, .6, 4) * k); a.turn('jaw', .22 * bite * (1 + sin(t * 20))); ringTail(a, t * 1.1, .6); a.turn('tail_0', (.62 * e + .1 * w)); ears(a, t);
	a.plant({ left_hind: [.5 * k, 0, -2 * k], right_hind: [-.5 * k, 0, -2 * k] }); hands(a, ease(k, .1, .8), q => mix(-.2 - .55 * bite, -.5 + .16 * n * q, w / max(k, .01)) + .03 * n * q * e, mix(-1.35 - .25 * bite, -.35, w), .4, -.22);
}

// Lynx
export function lynxWalk(a, t, speed = 1, o = {}) {
	a.reset(); const c = .95, w = t / c * 2 * PI, s = o.stalk || 0;
	a.move('body', .25 * sin(w), .15 + .2 * cos(w * 2) + 2.6 * s); a.turn('body', .01 * sin(w * 2), .03 * sin(w), .03 * sin(w)); a.turn('chest', 0, .07 * sin(w), .02 * sin(w + .5)); a.turn('rump', 0, -.08 * sin(w), -.03 * sin(w)); a.turn('neck', .1 + .04 * sin(w * 2 + .5) + .22 * s, -.06 * sin(w)); a.turn('head', -.03 * sin(w * 2) * (1 - s) - .24 * s, -.05 * sin(w), -.03 * sin(w)); a.turn('tail', .2 * sin(w * 2 - .6), .5 * sin(w * (1 + s) - .6)); ears(a, t); a.both((q, k) => a.turn(q + '_cheek', 0, 0, k * .04 * sin(w * 2)));
	a.gait(t, speed, { cycle: c, duty: .66, lift: 1.9 - .7 * s, phases: WALK });
}
/** Long bounds on long legs, the hind feet land before the front ones. */
export function lynxRun(a, t, speed = 8) {
	a.reset(); const c = .44, u = frac(t / c), w = u * 2 * PI; a.move('body', 0, .8 - 3.2 * max(0, sin(w - .9)) + .7 * cos(w)); a.turn('body', -.17 * sin(w - .2)); a.turn('chest', -.26 * cos(w - .5)); a.turn('rump', .36 * cos(w - .5)); a.turn('neck', .2 + .2 * cos(w - .5)); a.turn('head', -.1 + .08 * sin(w)); a.both((s, k) => a.turn(s + '_ear', -.5, 0, k * .2)); a.turn('tail', .5 + .3 * sin(w), .2 * sin(w)); a.gait(t, speed, { cycle: c, duty: .24, lift: 4.4, phases: [0, .55, .07, .48], front: -1.8, hind: -1.2 });
}
/** Sits like a cat. yawn and wash: 0 to 1. */
export function lynxSit(a, t, o = {}) {
	a.reset(); const k = o.k ?? 1, y = o.yawn || 0, l = o.wash || 0, lick = l * sin(t * 7); breath(a, t, 1.5); a.move('body', 0, 3.7 * k, .6 * k); a.turn('body', -.62 * k); a.turn('chest', .03 * k); a.turn('rump', -.12 * k); a.turn('neck', .14 * k + .4 * l, .3 * glance(t, .4, 1) * (1 - l)); a.turn('head', .44 * k - .5 * y + .3 * l + .1 * lick, .6 * glance(t, .55, 2) * (1 - y) * (1 - l) + .2 * l, .12 * glance(t, .5, 3) + .15 * l); a.turn('jaw', .85 * y + .12 * l * (1 + sin(t * 7))); a.turn('tail', .5 * k, .5 * sin(t * 1.9) * (.4 + .6 * hold(frac(t / 5), .3, .4, .7, .8))); ears(a, t); a.both((s, q) => a.turn(s + '_ear', -.35 * y, 0, q * .2 * y));
	a.plant({ left_front: [-.4 * k, 0, 1.6 * k], right_front: [.4 * k, 0, 1.6 * k], left_hind: [1 * k, 0, -2.8 * k], right_hind: [-1 * k, 0, -2.8 * k] }); if (l > .02) { const f = a.p.left_front, g = a.p.left_front_low, h = a.p.left_front_foot, e = ease(l, 0, .8); f.rotation.set(mix(f.rotation.x, -.35 + .1 * lick, e), 0, mix(f.rotation.z, .1, e)); g.rotation.x = mix(g.rotation.x, -1.75 + .12 * lick, e); h.rotation.x = mix(h.rotation.x, .6, e); }
}
/** From the grass high up and down on its prey. u from 0 to 1. */
export function lynxPounce(a, t, u) {
	a.reset(); const down = hold(u, 0, .2, .22, .34), high = sin(PI * clamp((u - .24) / .62)) * (u > .24), air = hold(u, .24, .44, .62, .84), d = hold(u, .58, .76, .82, 1), wag = down * sin(t * 26); a.move('body', 0, 3 * down - 11 * high, 1.5 * down - 2 * air); a.turn('body', -.5 * hold(u, .22, .36, .44, .6) + .5 * d); a.turn('rump', .22 * air, .12 * wag); a.turn('chest', -.1 * air); a.turn('neck', .25 * d); a.turn('head', -.15 + .25 * d); a.turn('jaw', .5 * d); a.turn('tail', .4, .5 * wag); a.both((s, k) => a.turn(s + '_ear', -.45, 0, k * .2));
	const L = 11 * high; a.plant({ left_front: [.5 * air, L + 2.5 * air - 2 * d * air, -6 * air], right_front: [-.5 * air, L + 2 * air - 2 * d * air, -5 * air], left_hind: [0, L * .92, 5 * air, .9 * air], right_hind: [0, L * .92, 6 * air, .9 * air] });
}

// Boar
const boarTail = (a, t, up = 0) => { a.turn('tail', .1 - 2.3 * up, 0, (1 - up) * (.2 * sin(t * 2) + .8 * hold(frac(t / 2.3), .3, .4, .75, .9) * sin(t * 9))); a.turn('tail_tip', 0, 0, (1 - up) * .5 * sin(t * 9 - 1)); };
export function boarWalk(a, t, speed = 1) {
	a.reset(); const c = .78, w = t / c * 2 * PI; a.move('body', .2 * sin(w), .1 + .25 * cos(w * 2)); a.turn('body', .015 * sin(w * 2), .02 * sin(w), .035 * sin(w)); a.turn('chest', 0, .03 * sin(w)); a.turn('rump', 0, -.05 * sin(w), -.03 * sin(w)); a.turn('neck', .1 + .06 * sin(w * 2 + .5), -.04 * sin(w)); a.turn('head', .04 * sin(w * 2 + .1), 0, -.03 * sin(w)); a.turn('mane', .03 * sin(w * 2 - .5)); a.both((s, k) => a.turn(s + '_ear', .12 * sin(w * 2 - .7), 0, k * .1 * sin(w * 2 - .4))); boarTail(a, t); a.gait(t, speed, { cycle: c, duty: .63, lift: 1.7, phases: WALK });
}
/** A charge: the head low, the tail straight up. */
export function boarRun(a, t, speed = 6.5) {
	a.reset(); const c = .38, u = frac(t / c), w = u * 2 * PI; a.move('body', 0, .6 - 2 * max(0, sin(w - .9)) + .6 * cos(w)); a.turn('body', -.12 * sin(w - .25)); a.turn('chest', -.08 * cos(w - .5)); a.turn('rump', .16 * cos(w - .5)); a.turn('neck', .2 + .12 * sin(w)); a.turn('head', -.02 - .08 * sin(w - .4)); a.turn('mane', -.05 * sin(w - .8)); a.both((s, k) => a.turn(s + '_ear', -.5, 0, k * .25)); boarTail(a, t, 1); a.gait(t, speed, { cycle: c, duty: .27, lift: 3, phases: [0, .54, .1, .44], front: -1 });
}
/** The snout ploughs through the ground. */
export function boarRoot(a, t, k = 1) {
	a.reset(); const u = frac(t / 1.25), push = k * hold(u, .05, .4, .5, .7), toss = k * hold(u, .42, .56, .6, .85); breath(a, t, 1.5); a.move('body', 0, .9 * k, -1.4 * push); a.turn('body', .1 * k); a.turn('chest', 0, .04 * sin(t * 2.1) * k); a.turn('neck', .5 * k - .1 * toss, .2 * glance(t, .8, 1) * k); a.turn('head', .22 * k + .1 * push - .34 * toss, .1 * k * sin(t * 3.1), .2 * toss * (noise(Math.floor(t / 1.25), 5))); a.turn('jaw', .12 * k * (1 + sin(t * 9))); a.both((s, q) => a.turn(s + '_ear', .3 * toss, 0, q * .12 * toss)); boarTail(a, t); a.plant({ left_front: [.4 * k, 0, -1.8 * k], right_front: [-.4 * k, 0, 1.2 * k], left_hind: [0, 0, 1 * k] });
}
/** threat: it scrapes, chews and shows its tusks, the mane on end. */
export function boarStand(a, t, o = {}) {
	a.reset(); const h = o.threat || 0, u = frac(t / .9), lift = h * hold(u, .1, .3, .5, .7); breath(a, t, 1 + 2 * h); a.move('body', 0, .15 + .3 * h); a.turn('neck', .05 * sin(t * .9) + .16 * h, .2 * glance(t, .4, 1) * (1 - h)); a.turn('head', .04 + .1 * h * sin(t * 6.1) * .6, .3 * glance(t, .55, 2) * (1 - h), .08 * h * sin(t * 5)); a.turn('jaw', h * (.16 + .14 * sin(t * 17))); a.p.mane?.scale.set(1, 1 + .35 * h, 1); a.both((s, k) => a.turn(s + '_ear', .1 * flick(t + k * .3, 2, .8) - .3 * h, 0, k * .2 * flick(t + k * .2, 2.7, 1.1))); boarTail(a, t, h); a.plant({ left_front: [0, 2 * lift, 2.8 * h * hold(u, .28, .52, .55, .9) - 1.6 * h, .5 * lift], right_hind: [0, 0, .8] });
}
/** Rolls in the mud, its legs in the air. */
export function boarWallow(a, t, k = 1) {
	a.reset(); const w = sin(t * 2.6), e = ease(k); a.move('body', 0, 5.2 * e, 0); a.turn('body', 0, .06 * w * e, (1.5 + .5 * w) * e); a.turn('chest', .05 * w * e, .1 * w * e); a.turn('neck', -.15 * e, .15 * sin(t * 2.6 + 1) * e); a.turn('head', -.15 * e, 0, .1 * w * e); a.turn('jaw', .14 * e); a.both((s, q) => { a.turn(s + '_ear', 0, 0, q * .3 * w * e); for (const l of ['front', 'hind']) { const n = s + '_' + l, f = l === 'front' ? 1 : -1, p = .35 * sin(t * 5.2 + q + f); a.turn(n, (-.5 * f + p) * e, 0, -q * .12 * e); a.turn(n + '_low', (f > 0 ? -.8 : .9) * e + .2 * p * e); a.turn(n + '_foot', .3 * e); } }); boarTail(a, t);
}
