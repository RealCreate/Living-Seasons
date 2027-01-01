// How every animal moves. t is in seconds.
import { PI, sin, cos, frac, clamp, mix, ease, hold } from './animal.js';
const WALK = [0, .75, .5, .25];
const breath = (a, t, k = 1, part = 'chest') => { const s = 1 + .012 * k * sin(t * 1.9); a.p[part]?.scale.set(s, s, 1); };
const flick = (t, every, at, len = .22) => { const u = frac(t / every) * every - at; return u > 0 && u < len ? sin(u / len * PI) : 0; };

export function deerWalk(a, t, speed = 1.35, amount = 1) {
	a.reset(); const c = .98, w = t / c * 2 * PI;
	a.move('body', 0, .35 * cos(w * 2) * amount + .1); a.turn('body', .012 * sin(w * 2) * amount, 0, .022 * sin(w) * amount);
	a.turn('chest', 0, .035 * sin(w) * amount, 0); a.turn('rump', 0, -.045 * sin(w) * amount, 0);
	a.turn('neck', .07 * sin(w * 2 + .6) * amount + .05); a.turn('neck_top', -.03 * sin(w * 2 + .3)); a.turn('head', -.06 * sin(w * 2 + .2) * amount - .02);
	a.both((s, k) => a.turn(s + '_ear', .5 * flick(t + k * .35, 2.3, 1.2), k * .5 * flick(t + k * .4, 3.1, .5), 0));
	a.turn('tail', .15 + .1 * sin(w * 2), .7 * flick(t, 1.9, .8, .5) * sin(t * 26));
	a.gait(t, speed, { cycle: c, duty: .64, lift: 2.3, phases: WALK }, amount);
}
/** A long bounding run: both hind legs push, the back stretches, all four gather below. */
export function deerRun(a, t, speed = 8.5) {
	a.reset(); const c = .52, u = frac(t / c), w = u * 2 * PI;
	a.move('body', 0, 1.2 - 3.4 * Math.max(0, sin(w - .9)) + .8 * cos(w)); a.turn('body', -.12 * sin(w - .25));
	a.turn('chest', -.13 * cos(w - .5)); a.turn('rump', .2 * cos(w - .5));
	a.turn('neck', .2 + .17 * sin(w - .1)); a.turn('neck_top', .05 - .05 * sin(w)); a.turn('head', -.24 - .1 * sin(w - .4));
	a.both((s, k) => a.turn(s + '_ear', -.7, 0, k * .25)); a.turn('tail', 1.5 + .25 * sin(w * 2));
	a.gait(t, speed, { cycle: c, duty: .24, lift: 5.6, phases: [0, .56, .09, .47], front: -1.5, hind: -.5 });
}
export function deerRoar(a, t) { // 0 to 4 s
	a.reset(); const k = hold(t, .3, 1.2, 3.1, 3.9), v = k * sin(t * 38) * hold(t, 1.1, 1.3, 2.7, 3.1);
	a.move('body', 0, .25 + .5 * k); a.turn('body', -.05 * k); breath(a, t, 1 + 3 * k);
	a.turn('neck', .24 * k + .012 * v); a.turn('neck_top', -.2 * k); a.turn('head', -.62 * k + .015 * v + .03 * sin(t * 2)); a.turn('jaw', .42 * hold(t, 1.0, 1.3, 2.7, 3.1) + .02 * v);
	a.both((s, q) => a.turn(s + '_ear', -.6 * k, 0, q * .2 * k)); a.turn('tail', .5 * k);
	a.plant({ left_front: [0, 0, -2.5 * k], right_front: [0, 0, 1 * k], left_hind: [.4 * k, 0, 2 * k], right_hind: [-.4 * k, 0, .5 * k] });
}
export function deerStand(a, t, graze = 0) {
	a.reset(); breath(a, t); a.move('body', 0, .25);
	a.turn('neck', 1.25 * graze + .02 * sin(t * 1.3)); a.turn('neck_top', .35 * graze); a.turn('head', -.35 * graze + .05 * graze * sin(t * 9), .25 * (1 - graze) * sin(t * .7)); a.turn('jaw', graze * .14 * (1 + sin(t * 9)));
	a.both((s, k) => a.turn(s + '_ear', .5 * flick(t + k * .35, 2.3, 1.2), k * .6 * flick(t + k * .4, 2.6, .5), 0)); a.turn('tail', 0, .8 * flick(t, 1.7, .5, .5) * sin(t * 26));
	a.plant({ left_front: [0, 0, -3 * graze], right_front: [0, 0, 1.5 * graze] });
}

export function bearWalk(a, t, speed = 1.15) {
	a.reset(); const c = 1.18, w = t / c * 2 * PI;
	a.move('body', .5 * sin(w), .3 * cos(w * 2) + .1); a.turn('body', .015 * sin(w * 2), 0, .055 * sin(w));
	a.turn('chest', 0, .06 * sin(w), .03 * sin(w + .6)); a.turn('rump', 0, -.08 * sin(w), -.04 * sin(w));
	a.turn('neck', .16 + .05 * sin(w * 2 + .5), -.09 * sin(w)); a.turn('head', -.02 + .04 * sin(w * 2), -.08 * sin(w), -.05 * sin(w)); a.turn('jaw', .06 + .05 * sin(w * 2));
	a.both((s, k) => a.turn(s + '_ear', 0, 0, k * .3 * flick(t + k * .3, 2.7, .9)));
	a.gait(t, speed, { cycle: c, duty: .66, lift: 2.2, phases: WALK });
}
/** Rises on its hind legs, sniffs, looks around and drops back. 0 to 5 s */
export function bearRise(a, t) {
	a.reset(); const dip = hold(t, .1, .5, .5, .9), k = hold(t, .55, 1.55, 3.9, 4.7), land = hold(t, 4.6, 4.75, 4.8, 5.2);
	const up = k + .03 * sin(PI * clamp((t - 1.4) / .5)) * k, look = hold(t, 1.9, 2.4, 2.7, 3.2) - hold(t, 2.8, 3.2, 3.5, 3.9);
	a.turn('body', -1.22 * up + .06 * dip); a.move('body', 0, -4.6 * up + 1.1 * dip + 1.2 * land + .25, 7.2 * up + .6 * dip);
	breath(a, t, 2); a.turn('chest', -.1 * up + .12 * dip, .15 * look * k); a.turn('neck', .55 * k + .1 * dip, .25 * look * k); a.turn('head', .5 * k + .05 * k * sin(t * 9) * hold(t, 1.6, 1.8, 3.4, 3.6), .4 * look * k, .06 * look); a.turn('jaw', .1 * k);
	a.plant({ left_hind: [.8 * k, 0, 0], right_hind: [-.8 * k, 0, 0] });
	if (k > .001) a.both((s, q) => { // the front paws let go and hang before the chest
		const n = s + '_front', f = a.p[n], l = a.p[n + '_low'], p = a.p[n + '_foot'], g = ease(k, .02, .45);
		const wave = .06 * sin(t * 2.3 + q);
		f.rotation.x = mix(f.rotation.x, .85 + wave, g); l.rotation.x = mix(l.rotation.x, -.95 - wave, g); p.rotation.x = mix(p.rotation.x, .7, g); f.rotation.z = mix(f.rotation.z, -q * .06, g);
	});
}
export function bearSleep(a, t) {
	a.reset(); const b = sin(t * 1.25);
	a.move('body', 0, 6.1 - .12 * b); a.p.chest.scale.set(1 + .02 * b, 1 + .03 * b, 1); a.p.rump.scale.set(1 + .025 * b, 1 + .035 * b, 1);
	a.turn('chest', .08, -.3); a.turn('rump', -.02, .3); a.turn('neck', .02, -.5); a.turn('head', .02, -.45, -.06);
	a.both((s, k) => { a.p[s + '_front'].rotation.set(-1.35, k * -.1, 0); a.p[s + '_front_low'].rotation.x = -.1; a.p[s + '_front_foot'].rotation.x = 1.2;
		a.p[s + '_hind'].rotation.set(-1.2, 0, -k * .1); a.p[s + '_hind_low'].rotation.x = .2; a.p[s + '_hind_foot'].rotation.x = .9; });
	a.both((s, k) => a.turn(s + '_ear', 0, 0, k * .4 * flick(t + k, 4, 1.4)));
}

function squirrelTail(a, w, k, base = 0) { for (let i = 0; i < 5; i++) a.turn('tail_' + i, base + k * sin(w - i * .75), .06 * sin(w * .5 - i)); }
/** Leaps in arcs, tail streaming behind. */
export function squirrelRun(a, t, speed = 3.6) {
	a.reset(); const c = .36, u = frac(t / c), w = u * 2 * PI;
	a.move('body', 0, .6 - 4.6 * Math.max(0, sin(w - 1.0))); a.turn('body', -.42 * sin(w - .2)); a.turn('chest', .4 * cos(w - .4)); a.turn('head', .28 * sin(w - .3) - .2 * cos(w));
	squirrelTail(a, w - .6, .24, -.22); a.both(s => a.turn(s + '_ear', -.4));
	a.gait(t, speed, { cycle: c, duty: .27, lift: 3.4, phases: [0, .5, .04, .55] });
}
/** Sits up and turns a nut in its paws. */
export function squirrelEat(a, t, k = 1) {
	a.reset(); const n = sin(t * 34) * hold(frac(t / 1.7), .05, .1, .7, .78);
	a.turn('body', -.62 * k); a.move('body', 0, .9 * k, .4 * k); a.turn('chest', -.12 * k); a.turn('head', .72 * k + .035 * n, .5 * hold(frac(t / 1.7), .78, .82, .92, .99)); breath(a, t * 2.2, 2);
	squirrelTail(a, t * 2.2, .05, .02); a.turn('tail_0', .55 * k); a.turn('tail_4', .1 + .35 * flick(t, 1.3, .7, .25)); a.turn('tail_3', .2 * flick(t, 1.3, .65, .25));
	a.plant(); a.both((s, q) => { const f = s + '_front'; a.p[f].rotation.set(-.55 + .02 * n, 0, q * .22); a.p[f + '_low'].rotation.x = -1.15 + .06 * n * q; a.p[f + '_foot'].rotation.x = .3; });
	a.both((s, q) => a.turn(s + '_ear', 0, 0, q * .3 * flick(t + q * .2, 1.6, .9)));
}

export function hedgehogWalk(a, t, speed = .55, amount = 1) {
	a.reset(); a.p.ball.visible = false; const c = .46, w = t / c * 2 * PI;
	a.move('body', .25 * sin(w) * amount, .18 * cos(w * 2) * amount); a.turn('body', 0, .06 * sin(w) * amount, .05 * sin(w) * amount); a.turn('coat', .012 * sin(w * 2 + .8), -.03 * sin(w + .7), .03 * sin(w + .7));
	a.turn('head', .12 + .05 * sin(t * 13), .22 * sin(t * 2.1)); a.gait(t, speed, { cycle: c, duty: .6, lift: 1.1, phases: WALK }, amount);
}
/** Startles, pulls its nose and feet in, and closes its back around them. */
export function hedgehogCurl(a, t, k) {
	hedgehogWalk(a, 0, 0, 0); const tuck = ease(k, 0, .55), shut = ease(k, .25, .85), jump = sin(clamp(k * 1.6) * PI);
	a.turn('head', 1.15 * tuck); a.move('head', 0, .8 * tuck, 3.4 * tuck); a.p.head.scale.setScalar(1 - .45 * tuck);
	a.move('body', 0, .8 * tuck - 1.1 * jump); a.turn('body', .18 * tuck); a.p.body.scale.set(1 - .1 * shut, 1 - .04 * shut, 1 - .24 * shut);
	a.p.coat.scale.set(1, 1 + .1 * tuck - .12 * shut, 1 - .1 * tuck);
	const b = a.p.ball; b.visible = k > .25; const s = mix(.7, 1, shut) + .035 * sin(clamp((k - .8) / .2) * PI); b.scale.set(s, s, s); a.move('ball', 0, 5 * (1 - shut) * .2 - 1.1 * jump);
	a.turn('ball', .5 * (1 - shut) + .035 * sin(t * 2.3) * shut, 0, .03 * sin(t * 1.7) * shut); if (k > .97) a.p.body.visible = false; b.scale.y *= 1 + .012 * sin(t * 5) * shut;
}

function birdLegs(a, back) { a.both(s => { a.turn(s + '_leg', back); a.turn(s + '_foot', back * .4); }); }
export function songbirdStand(a, t, o = {}) {
	a.reset(); const peck = o.peck || 0, look = o.look || 0, sing = o.sing || 0;
	a.wings(0); breath(a, t * 2, 1.5, 'body'); a.turn('body', 1.05 * peck - .16 * sing); a.move('body', 0, .7 * peck + (o.crouch || 0) * 1.3);
	a.turn('head', .35 * peck - .5 * sing, look, .25 * (o.tilt || 0)); a.turn('beak', 0); a.turn('tail', -.35 * (o.tail || 0) + .1 * peck);
	a.both(s => { a.turn(s + '_leg', -(1.05 * peck - .16 * sing)); if (sing) a.turn(s + '_fold', 0, 0, (s === 'left' ? 1 : -1) * -.08 * sing * (1 + sin(t * 40))); });
}
export function songbirdFly(a, t, rate = 9, o = {}) {
	a.reset(); const h = a.beat(t * rate, o.size ?? 1.0, o); a.turn('body', (o.pitch || 0) + .3); a.turn('head', -(o.pitch || 0) - .3); a.move('body', 0, -h * .7);
	birdLegs(a, 1.25); a.turn('tail', .05 + .06 * h); return h;
}

export function gooseFly(a, t, rate = 2.7) {
	a.reset(); const h = a.beat(t * rate, .6, { rise: .1 }); a.move('body', 0, -h * 1.25); a.turn('body', .03 * h);
	a.turn('neck', 1.28 - .06 * h); a.turn('neck_top', .1 + .03 * h); a.turn('head', -1.3 + .05 * h); a.turn('jaw', .3 * Math.max(0, sin(t * 7)) * (frac(t * .45 + .3) < .3 ? 1 : 0));
	a.both(s => { a.turn(s + '_leg', 1.35); a.turn(s + '_shin', .2); a.turn(s + '_foot', 1.35); }); a.turn('tail', -.06 * h);
}
export function gooseStand(a, t) {
	a.reset(); a.wings(0); breath(a, t, 1, 'body'); a.turn('neck', .05 * sin(t)); a.turn('head', 0, .5 * sin(t * .8));
}

/** Throws its head back over its shoulders and clatters. k is how far. */
export function storkClatter(a, t, k) {
	a.reset(); a.wings(0); breath(a, t, 1.5, 'body'); a.move('body', 0, .2 * k); a.turn('body', .1 * k); a.both(s => a.turn(s + '_leg', -.1 * k));
	const c = ease(k, .15, 1) * Math.max(0, .5 + .5 * sin(t * 62)); a.turn('neck', -.95 * k); a.turn('neck_top', -1.15 * k); a.turn('head', -.75 * k + .06 * (1 - k) * sin(t * 1.6), .5 * (1 - k) * sin(t * .9));
	a.turn('beak', -.05 * c * k); a.turn('jaw', .2 * c * k); a.turn('tail', .25 * k);
}
export function storkFly(a, t, beat, rate = 1.9, legs = 0) { // legs 0: trail behind, 1: reach for the ground
	a.reset(); const h = beat > .02 ? a.beat(t * rate, .75 * beat, { rise: .14, sweep: .1, bend: -.12 * (1 - beat) }) : (a.wings(1, .15 + .02 * sin(t * 2), -.12, .06), 0);
	a.move('body', 0, -h * 1.3); a.turn('body', .24 - .75 * legs); a.turn('neck', mix(.85, .35, legs)); a.turn('neck_top', mix(.3, .3, legs)); a.turn('head', mix(-1.0, .15, legs));
	a.both(s => { a.turn(s + '_leg', mix(1.2, .3, legs)); a.turn(s + '_shin', mix(.12, -.35, legs)); a.turn(s + '_foot', mix(1.2, .3, legs)); }); a.turn('tail', .5 * legs); return h;
}

export function owlSit(a, t, look = 0, tilt = 0, bob = 0) {
	a.reset(); a.wings(0); breath(a, t, 1.5, 'body'); a.turn('head', .12 * Math.abs(bob), look, tilt); a.move('head', .9 * bob, .5 * Math.abs(bob)); a.move('body', 0, 0);
}
export function owlFly(a, t, beat, rate = 2.5, pitch = 0) {
	a.reset(); const h = beat > .02 ? a.beat(t * rate, .85 * beat, { rise: .2 }) : (a.wings(1, .24 + .03 * sin(t * 3), .02, .05), 0);
	a.move('body', 0, -h * 1.4); a.turn('body', 1.15 + pitch); a.turn('head', -1.15 - pitch); a.turn('tail', .55 - pitch * .6); birdLegs(a, .55 - pitch); return h;
}

export function cowWalk(a, t, speed = 1.05) {
	a.reset(); const c = 1.06, w = t / c * 2 * PI;
	a.move('body', .25 * sin(w), .3 * cos(w * 2) + .1); a.turn('body', .01 * sin(w * 2), 0, .03 * sin(w)); a.turn('chest', 0, .035 * sin(w)); a.turn('rump', 0, -.05 * sin(w), -.03 * sin(w + .4));
	a.turn('udder', 0, 0, .09 * sin(w - .9)); a.turn('neck', .12 + .08 * sin(w * 2 + .5), -.04 * sin(w)); a.turn('head', .04 - .04 * sin(w * 2 + .1), 0, -.03 * sin(w)); a.turn('jaw', .05 + .05 * sin(t * 5), .12 * sin(t * 5 + 1.2));
	cowTail(a, t); a.gait(t, speed, { cycle: c, duty: .66, lift: 1.8, phases: WALK });
}
function cowTail(a, t) { const s = hold(frac(t / 2.6), .3, .4, .75, .95); a.turn('tail', .08 + .3 * s, 0, .1 * sin(t * 2.4) + .75 * s * sin(t * 7.5)); a.turn('tail_tip', .1, 0, .12 * sin(t * 2.4 - .8) + .9 * s * sin(t * 7.5 - 1.1));
	a.both((q, k) => a.turn(q + '_ear', 0, k * .5 * flick(t + k * .3, 2.2, .7), k * -.45 * flick(t + k * .4, 1.7, .9))); }
export function cowGraze(a, t, k) {
	a.reset(); breath(a, t); a.move('body', 0, .25); const pull = hold(frac(t / .8), .35, .55, .6, .9);
	a.turn('body', .13 * k); a.move('body', 0, .8 * k); a.turn('neck', 1.25 * k); a.move('neck', 0, 2.2 * k, -.6 * k); a.move('head', 0, 0, -1.2 * k); a.turn('head', -.2 * k - .13 * pull * k, .1 * sin(t * 1.5) * k, .1 * pull * k); a.turn('jaw', .22 * (1 - pull) * k + .08 * (1 - k) * (1 + sin(t * 5)), .15 * sin(t * 5) * (1 - k)); cowTail(a, t);
	a.plant({ left_front: [0, 0, -2.4 * k], right_front: [0, 0, 1.2 * k] });
}
/** Minecraft's own way: straight legs that swing. */
export function oldCowWalk(a, t) { a.reset(); const s = cos(t * 2.8) * .29; a.p.leg_0.rotation.x = s; a.p.leg_1.rotation.x = -s; a.p.leg_2.rotation.x = -s; a.p.leg_3.rotation.x = s; }
export function oldCowGraze(a) { a.reset(); }

// ---- The cold lands ----

const noise = (n, seed) => frac(sin(n * 12.9898 + seed * 78.233) * 43758.5453) * 2 - 1;
const glance = (t, pace, seed) => { const n = Math.floor(t * pace); return mix(noise(n - 1, seed), noise(n, seed), ease(frac(t * pace) / pace, 0, .14)); };
const mooseEars = (a, t) => a.both((s, k) => a.turn(s + '_ear', .45 * flick(t + k * .35, 2.3, 1.2), k * .7 * flick(t + k * .4, 3.1, .5, .4), 0));
/** Long legs that step high, as if there was always snow or water below. */
export function mooseWalk(a, t, speed = 1.25) {
	a.reset(); const c = 1.25, w = t / c * 2 * PI;
	a.move('body', .3 * sin(w), .45 * cos(w * 2) + .1); a.turn('body', .012 * sin(w * 2), 0, .025 * sin(w)); a.turn('chest', 0, .03 * sin(w)); a.turn('rump', 0, -.04 * sin(w), -.02 * sin(w));
	a.turn('neck', .16 + .07 * sin(w * 2 + .6)); a.turn('neck_top', -.02 * sin(w * 2 + .3)); a.turn('head', -.08 - .05 * sin(w * 2 + .2), 0, -.02 * sin(w)); a.turn('bell', .22 * sin(w * 2 - .6), 0, .2 * sin(w - .5)); a.turn('jaw', .03);
	mooseEars(a, t); a.gait(t, speed, { cycle: c, duty: .63, lift: 4.6, phases: WALK });
}
/** Trots with its head low in front: the legs go in crossed pairs, the back stays level. */
export function mooseRun(a, t, speed = 6.6) {
	a.reset(); const c = .62, w = t / c * 2 * PI;
	a.move('body', 0, .4 - 1.3 * Math.abs(sin(w + .4))); a.turn('body', .02 * sin(w * 2), 0, .03 * sin(w)); a.turn('chest', 0, .05 * sin(w)); a.turn('rump', 0, -.06 * sin(w));
	a.turn('neck', .42 + .05 * sin(w * 2)); a.turn('head', -.42 - .04 * sin(w * 2 - .4)); a.turn('bell', .5 + .25 * sin(w * 2 - .8)); a.both((s, k) => a.turn(s + '_ear', -.6, 0, k * .2)); a.turn('tail', .5);
	a.gait(t, speed, { cycle: c, duty: .34, lift: 6, phases: [0, .5, .5, 0], front: -1 });
}
/** k: down to the grass or into the water. */
export function mooseStand(a, t, k = 0) {
	a.reset(); breath(a, t); a.move('body', 0, .25 + 2.2 * k); a.turn('body', .2 * k); const pull = hold(frac(t / 1.1), .4, .6, .65, .95) * k;
	a.turn('neck', 1.36 * k + .02 * sin(t * 1.2)); a.turn('neck_top', .4 * k); a.turn('head', -.62 * k - .14 * pull, .22 * (1 - k) * sin(t * .6) + .12 * k * sin(t * 1.3), .1 * pull); a.turn('jaw', .06 * (1 + sin(t * 6)) * (k + .4 * (1 - k)), .08 * sin(t * 6 + 1)); a.turn('bell', -.7 * k + .05 * sin(t * 1.2 - 1), 0, .08 * sin(t * 1.6));
	mooseEars(a, t); a.turn('tail', 0, .5 * flick(t, 2.7, .5, .5) * sin(t * 22)); a.plant({ left_front: [1.4 * k, 0, -5 * k], right_front: [-1.4 * k, 0, 1.2 * k] });
}
/** Stretches its neck and calls over the lake. 0 to 4 s */
export function mooseCall(a, t) {
	a.reset(); const k = hold(t, .1, .9, 3.0, 3.9), o = hold(t, .9, 1.2, 2.7, 3.1), v = o * sin(t * 34);
	breath(a, t, 1 + 3 * k); a.move('body', 0, .25 + .4 * k); a.turn('neck', .34 * k + .012 * v); a.turn('neck_top', .14 * k); a.turn('head', -.78 * k + .012 * v); a.turn('jaw', .4 * o + .02 * v); a.turn('bell', .5 * k + .12 * v, 0, .1 * v);
	a.both((s, q) => a.turn(s + '_ear', -.5 * k, 0, q * .2 * k)); a.plant({ left_front: [0, 0, -2 * k], right_hind: [0, 0, 1.6 * k] });
}
/** Shakes its antlers, low before its chest: come no closer. */
export function mooseThreat(a, t, k = 1) {
	a.reset(); breath(a, t, 2); const s = k * sin(t * 7), paw = hold(frac(t / 1.3), .1, .3, .5, .7) * k; a.move('body', 0, .4 * k);
	a.turn('neck', .62 * k, .1 * s); a.turn('neck_top', .1 * k); a.turn('head', .22 * k, .12 * s, .22 * s); a.turn('bell', -.3 * k, 0, -.4 * k * sin(t * 7 - .7)); a.both((q, e) => a.turn(q + '_ear', -.8 * k, 0, e * .3 * k));
	a.plant({ left_front: [0, 2.6 * paw, -2 * k + 3 * (hold(frac(t / 1.3), .3, .5, .52, .8) * k), .5 * paw], right_front: [0, 0, 1 * k] });
}

// Penguins. Upright they roll from foot to foot, on their bellies they slide, and below the water they fly.
export function penguinStand(a, t, o = {}) {
	a.reset(); const call = o.call || 0, flap = o.flap || 0, preen = o.preen || 0, u = call * sin(t * 30);
	breath(a, t, 1.5, 'body'); a.move('body', 0, .1 - .35 * call); a.turn('body', -.1 * call - .06 * flap + .06 * sin(t * .8) * .3, 0, .012 * sin(t * .9));
	a.move('neck', 0, -.8 * call); a.turn('neck', -.12 * call + .1 * preen, .7 * preen); a.turn('head', -.85 * call + .02 * u + .85 * preen + .08 * preen * sin(t * 17), .9 * glance(t, .8, 1) * (1 - call) * (1 - preen) + .5 * preen, .18 * glance(t, .5, 2) * (1 - call)); a.turn('jaw', .42 * call * (.6 + .4 * sin(t * 13)));
	a.both((s, k) => { a.turn(s + '_flipper', .5 * call + .3 * flap * sin(t * 19), 0, -k * (.06 + .5 * call + .06 * call * sin(t * 13) + .9 * flap + .5 * flap * sin(t * 19 + 1))); a.turn(s + '_flipper_tip', 0, 0, -k * (.08 + .2 * flap * sin(t * 19))); a.turn(s + '_crest_0', .1 * u); });
	a.turn('tail', .5 * flick(t, 2.2, 1, .5) * sin(t * 20) * .4, .6 * flick(t, 3.4, 1.4, .6) * sin(t * 22)); a.gait(0, 0, { cycle: 1, duty: .6, lift: 0, phases: [0, .5] }, 0);
}
export function penguinWalk(a, t, speed = .55) {
	a.reset(); const c = .56, w = t / c * 2 * PI; // rolls over the foot that stands
	a.move('body', -1.0 * sin(w - .3), .1 - .5 * Math.abs(cos(w - .3))); a.turn('body', .05, .16 * sin(w), .2 * sin(w - .3)); a.turn('neck', .04, -.08 * sin(w), -.06 * sin(w - .3)); a.turn('head', -.05 + .05 * sin(w * 2), -.1 * sin(w), -.13 * sin(w - .3));
	a.both((s, k) => { a.turn(s + '_flipper', .22 + .1 * k * sin(w), 0, -k * (.42 + .16 * k * sin(w - .6))); a.turn(s + '_flipper_tip', 0, 0, -k * (.18 + .1 * k * sin(w - 1.0))); }); a.turn('tail', 0, -.25 * sin(w));
	a.gait(t, speed, { cycle: c, duty: .6, lift: 1.3, phases: [0, .5] });
}
/** Lies on its belly and pushes itself over the snow. k: how far down it is. */
export function penguinSlide(a, t, k = 1, speed = 1) {
	a.reset(); const w = t * 7.5, push = speed * Math.max(0, sin(w)), l = ease(k);
	a.turn('body', 1.5 * l, 0, .05 * speed * sin(w * .5)); a.move('body', 0, 1.75 * l - .15 * push - 3 * sin(PI * k) * .6, -3 * sin(PI * k) * .4); a.turn('neck', -.5 * l); a.move('neck', 0, 0, 0); a.turn('head', -.85 * l, .12 * speed * sin(w * .5));
	a.both((s, q) => { const f = speed * sin(w * .5 + (q > 0 ? 0 : PI)); a.turn(s + '_flipper', -.1 * l, 0, -q * (.75 * l + .45 * f * l)); a.turn(s + '_flipper_tip', 0, 0, -q * (.2 + .2 * f) * l); a.turn(s + '_leg', .25 * l + .55 * l * f); a.turn(s + '_shin', .2 * l); a.turn(s + '_foot', (.9 + .5 * Math.max(0, f)) * l); }); a.turn('tail', .3 * l);
}
/** Flies through the water with strokes of its flippers. */
export function penguinSwim(a, t, speed = 1, climb = 0) {
	a.reset(); const w = t * 9 * (.5 + .5 * speed), f = sin(w), k = .35 + .65 * speed;
	a.turn('body', 1.5 - climb, 0, .08 * sin(t * 1.7)); a.move('body', 0, -7 + .6 * k * sin(w - 1.2)); a.turn('neck', -.4 + .04 * f); a.turn('head', -.9 - .05 * sin(w - .8), .2 * sin(t * 1.1));
	a.both((s, q) => { a.turn(s + '_flipper', -.75 * f * k + .1, -q * .25 * sin(w + 1.4) * k, -q * (1.0 + .12 * sin(w + .9))); a.turn(s + '_flipper_tip', -.55 * sin(w - .9) * k, 0, -q * .1); a.turn(s + '_leg', .35); a.turn(s + '_shin', .1); a.turn(s + '_foot', 1.3 + .1 * sin(w)); }); a.turn('tail', .5 + .1 * sin(w - 1.5));
}

// Seals
const whiskers = (a, t) => a.both((s, k) => a.turn(s + '_whiskers', 0, k * .14 * flick(t, 1.7, .5, .3) * sin(t * 40), 0));
export function sealLie(a, t, o = {}) {
	a.reset(); const bow = o.bow || 0, bark = o.bark || 0, scratch = o.scratch || 0, sleep = o.sleep || 0, b = sin(t * (sleep ? 1.1 : 1.7));
	const s = 1 + .012 * b; a.p.body.scale.set(s, s, 1); a.move('body', 0, -.05 * b);
	a.turn('chest', -.3 * bow - .26 * bark, 0, 0); a.turn('neck', -.4 * bow - .5 * bark + .28 * sleep + .06 * sin(t * .9) * (1 - sleep), .3 * glance(t, .45, 1) * (1 - sleep)); a.turn('head', -.2 * bow - .15 * bark + .1 * bark * sin(t * 11) + .14 * sleep, .45 * glance(t, .45, 1) * (1 - sleep), .12 * glance(t, .3, 4) * (1 - sleep)); a.turn('jaw', bark * (.28 + .28 * sin(t * 11)));
	a.turn('hips', .34 * bow); a.turn('tail', .5 * bow + .05 * sin(t * 1.3)); a.both((q, k) => a.turn(q + '_fluke', .3 * bow + .12 * sin(t * 1.3 - .6), k * .3 * bow));
	a.turn('body', 0, 0, .5 * scratch); a.move('body', 0, -.9 * scratch); const r = scratch * sin(t * 15) * hold(frac(t / 1.6), .05, .15, .7, .8);
	a.turn('left_flipper', 0, 0, -.12 * bark); a.turn('right_flipper', 0, .9 * scratch + .22 * r, .5 * scratch + .1 * r); a.turn('right_flipper_tip', 0, .7 * scratch + .3 * r); a.turn('left_flipper', 0, 0, -.5 * scratch); whiskers(a, t);
}
/** Moves over land like a caterpillar: the chest heaves forward, the hips are pulled after. */
export function sealCrawl(a, t, speed = .9) {
	a.reset(); const c = .72, w = t / c * 2 * PI, up = Math.max(0, sin(w)), pull = Math.max(0, sin(w - 2.1));
	a.move('body', 0, -1.5 * up - .7 * pull, -1.2 * sin(w)); a.turn('body', -.1 * sin(w)); a.turn('chest', -.24 * up + .1 * pull); a.turn('neck', -.16 + .22 * sin(w - .5)); a.turn('head', -.02 - .16 * sin(w - .8));
	a.turn('hips', .1 * up - .24 * pull); a.turn('tail', .12 * up + .22 * pull); a.both((s, k) => { a.turn(s + '_fluke', .3 * sin(w - 1)); a.turn(s + '_flipper', 0, k * .5 * sin(w + .4), k * (.32 * up)); a.turn(s + '_flipper_tip', 0, k * .3 * sin(w), 0); }); whiskers(a, t);
}
/** Its whole back end sweeps from side to side, the front flippers steer. */
export function sealSwim(a, t, speed = 1, climb = 0) {
	a.reset(); const w = t * (2.4 + 4.6 * speed), k = .4 + .6 * speed;
	a.move('body', 0, -4 + .4 * sin(t * 1.4)); a.turn('body', -climb, .07 * sin(w) * k, .14 * sin(t * .7)); a.turn('chest', 0, -.09 * sin(w + .5) * k); a.turn('neck', .14, -.05 * sin(w + .8) * k); a.turn('head', -.02, -.04 * sin(w + 1) * k);
	a.turn('hips', 0, .3 * sin(w - .8) * k); a.turn('tail', 0, .42 * sin(w - 1.5) * k); a.both((s, q) => { a.turn(s + '_fluke', 0, .4 * sin(w - 2.1) * k + q * .1, q * .75); a.turn(s + '_flipper', 0, -q * (.62 - .3 * (1 - speed)), q * (.35 + .18 * sin(t * 1.9 + q) * (1.3 - speed))); });
}

// Puffin
export function puffinStand(a, t, o = {}) {
	a.reset(); const flap = o.flap || 0, bow = o.bow || 0; a.wings(0); if (flap > .02) { const h = a.beat(t * 7, .5 * flap, { open: flap, rise: .25 }); a.move('body', 0, -h * .5 * flap); }
	breath(a, t * 1.5, 1.5, 'body'); a.turn('body', -.3 * flap + .3 * bow); a.turn('head', .3 * flap + .25 * bow + .14 * bow * sin(t * 8), .95 * glance(t, 1.1, 1) * (1 - bow), .3 * glance(t, .8, 2) * (1 - bow)); a.turn('jaw', .3 * bow * (.5 + .5 * sin(t * 16))); a.turn('tail', -.3 * flick(t, 2.1, .8, .3)); if (a.p.fish) a.p.fish.visible = !!o.fish;
	a.gait(0, 0, { cycle: 1, duty: .6, lift: 0, phases: [0, .5] }, 0);
}
export function puffinWalk(a, t, speed = .5, fish = false) {
	a.reset(); a.wings(0); const c = .4, w = t / c * 2 * PI; a.move('body', -.35 * sin(w - .3), .1 - .25 * Math.abs(cos(w))); a.turn('body', .1, .09 * sin(w), .13 * sin(w - .3)); a.turn('head', -.06 + .07 * sin(w * 2), -.06 * sin(w), -.1 * sin(w - .3)); a.p.fish.visible = fish;
	a.gait(t, speed, { cycle: c, duty: .6, lift: 1.2, phases: [0, .5] });
}
export function puffinFly(a, t, o = {}) {
	a.reset(); const land = o.land || 0, h = a.beat(t * (o.rate || 8.5), mix(.62, .85, land), { rise: .18 + .1 * land, sweep: .12 }); a.p.fish.visible = !!o.fish; a.move('body', 0, -h * .5); a.turn('body', mix(.62, .05, land) - (o.climb || 0)); a.turn('head', mix(-.62, -.05, land) + (o.climb || 0));
	a.both((s, k) => { a.turn(s + '_leg', mix(1.25, .1, land), 0, -k * .5); a.turn(s + '_shin', .1); a.turn(s + '_foot', mix(1.2, .5, land), 0, 0); }); a.turn('tail', .1 - .3 * land);
}
export function puffinDive(a, t, speed = 1, climb = 0) {
	a.reset(); const f = t * 3.2, h = a.beat(f, .55, { open: .62, rise: 0, sweep: .5 }); a.p.fish.visible = false; a.move('body', 0, -4 - h * .5); a.turn('body', .66 - climb); a.turn('head', -.6); a.both(s => { a.turn(s + '_leg', 1.3); a.turn(s + '_foot', 1.1 + .3 * sin(t * 14)); });
}

// Arctic hare
const hareEars = (a, t, back = 0) => a.both((s, k) => a.turn(s + '_ear', -.75 * back + .25 * flick(t + k * .3, 2.4, 1, .3), k * .5 * flick(t + k * .5, 3.2, .7, .5) * (1 - back), k * .05));
export function hareSit(a, t, o = {}) {
	a.reset(); const up = o.up || 0, wash = o.wash || 0, n = sin(t * 16) * hold(frac(t / 1.5), .05, .12, .75, .85), k = Math.max(up, wash * .72);
	breath(a, t * 2.4, 2); a.move('body', 0, .7 * (1 - k) - 2.2 * up + .3 * k, 1.6 * k); a.turn('body', -.12 - 1.02 * k); a.turn('chest', -.1 * k); a.turn('head', .12 + 1.05 * up + 1.15 * wash + .12 * n * wash, .8 * glance(t, .7, 1) * (1 - wash), .1 * n * wash); a.move('head', 0, .1 * sin(t * 12) * (1 - wash) * .4); hareEars(a, t, .0); a.both((s, q) => a.turn(s + '_ear', .55 * wash + .2 * wash * n * q));
	a.plant(); if (k > .02) a.both((s, q) => { const f = s + '_front', g = ease(k, .05, .6); a.p[f].rotation.x = mix(a.p[f].rotation.x, .55 - .95 * wash + .2 * n * q * wash, g); a.p[f + '_low'].rotation.x = mix(a.p[f + '_low'].rotation.x, -.9 - .5 * wash, g); a.p[f + '_foot'].rotation.x = mix(a.p[f + '_foot'].rotation.x, .7, g); });
}
/** Long flat leaps, the big hind feet reach past the front ones. */
export function hareRun(a, t, speed = 7, amount = 1) {
	a.reset(); const c = mix(.62, .4, amount), w = t / c * 2 * PI, k = mix(.55, 1, amount);
	a.move('body', 0, .9 - 4.4 * k * Math.max(0, sin(w - .9)) + .5 * cos(w)); a.turn('body', -.34 * k * sin(w - .2)); a.turn('chest', .3 * k * cos(w - .4)); a.turn('head', .2 * k * sin(w - .3) - .12 * cos(w)); hareEars(a, t, .35 + .65 * amount + .12 * sin(w)); a.turn('tail', -.5 * k);
	a.gait(t, speed, { cycle: c, duty: mix(.42, .25, amount), lift: mix(2.6, 4.2, amount), phases: [0, .5, .03, .57], front: -.8, hind: -1.6 * k });
}

// Snowy owl
export function snowySit(a, t, o = {}) {
	a.reset(); a.wings(0); const hoot = o.hoot || 0, h = hoot * (.5 + .5 * sin(t * 7)); breath(a, t, 1.5, 'body'); a.turn('body', .75 * hoot); a.move('body', 0, .6 * hoot); a.turn('head', -.55 * hoot - .1 * h, (o.look ?? 1.9 * glance(t, .4, 1)) * (1 - hoot), .3 * glance(t, .5, 2) * (1 - hoot)); a.move('head', 0, 0, -.5 * h); a.turn('tail', .75 * hoot); a.turn('beak', .1 * h);
	a.both((s, k) => { a.turn(s + '_leg', -.75 * hoot); a.turn(s + '_fold', 0, 0, -k * .12 * hoot); });
}
export const snowyFly = (a, t, beat, rate = 2.1, pitch = 0) => owlFly(a, t, beat, rate, pitch);

// Crocodile
/** A wave runs from the shoulders to the end of the tail. */
const crocTail = (a, w, k, base = 0) => { for (let i = 0; i < 5; i++) a.turn('tail_' + i, base, k * (.55 + .16 * i) * sin(w - .55 * i)); };
export function crocWalk(a, t, speed = .8) {
	a.reset(); const c = mix(1.25, .5, clamp((speed - .8) / 3.4)), w = t / c * 2 * PI, run = clamp((speed - .8) / 3.4);
	a.move('body', .5 * sin(w), -1.1 - .6 * run + .25 * sin(w * 2)); a.turn('body', -.02, .1 * sin(w), .05 * sin(w - .5)); a.turn('chest', 0, -.16 * sin(w)); a.turn('neck', 0, -.06 * sin(w)); a.turn('head', -.05, .08 * sin(w)); crocTail(a, w - 1, .3, -.03);
	a.turn('tail_0', .1); a.gait(t, speed, { cycle: c, duty: mix(.68, .52, run), lift: 1.7, phases: [0, .5, .5, 0] });
}
export function crocLie(a, t, o = {}) {
	a.reset(); const gape = o.gape || 0, hiss = o.hiss || 0, b = 1 + .014 * sin(t * 1.1); a.move('body', 0, 2.1 - .9 * hiss); a.p.body.scale.set(b, b, 1); a.turn('chest', -.05 * gape - .1 * hiss); a.turn('neck', -.06 * gape - .08 * hiss, .1 * glance(t, .12, 2)); a.turn('head', -.34 * gape - .14 * hiss, .16 * glance(t, .12, 2)); a.turn('jaw', .42 * gape + .3 * hiss + .03 * hiss * sin(t * 30));
	for (let i = 0; i < 5; i++) a.turn('tail_' + i, i ? 0 : -.05, .09 + .05 * sin(t * .5 - i * .7) + hiss * .2 * sin(t * 5 - i * .8)); a.both((s, k) => { a.turn(s + '_eye', 0); });
	const y = 2.1; a.both((s, k) => { for (const l of ['front', 'hind']) { const [x, fy, z] = a.stand(s + '_' + l); a.foot(s + '_' + l, x + k * 1.5 * (1 - hiss), fy, z + (l === 'front' ? .6 : 1.6), 0, l === 'front'); } });
}
/** Out of the water in one bound, and the jaws shut. u from 0 to 1. */
export function crocSnap(a, t, u) {
	a.reset(); const open = hold(u, .05, .3, .5, .58), up = hold(u, .1, .42, .62, .95); a.move('body', 0, 1.6 - 1.4 * up, -4 * up); a.turn('body', -.3 * up); a.turn('chest', -.16 * up); a.turn('neck', -.1 * up, .3 * sin(u * 26) * hold(u, .58, .64, .9, 1)); a.turn('head', -.5 * open - .05 * up); a.turn('jaw', .62 * open); crocTail(a, u * 9, .3); a.turn('tail_0', .22 * up); a.plant();
}
/** Legs along the body, all the work is done by the tail. float 1: only eyes and nose above the water. */
export function crocSwim(a, t, speed = 1, climb = 0) {
	a.reset(); const w = t * (1.6 + 3.2 * speed), k = .35 + .65 * speed; a.move('body', 0, -1 + .2 * sin(t)); a.turn('body', -climb, .05 * sin(w) * k); a.turn('chest', 0, -.07 * sin(w + .6) * k); a.turn('head', -.03, -.05 * sin(w + 1) * k); crocTail(a, w - .7, .5 * k);
	a.both((s, q) => { a.turn(s + '_front', 1.25, 0, -q * .28); a.turn(s + '_front_low', .15); a.turn(s + '_front_foot', 1.0); a.turn(s + '_hind', 1.3, 0, -q * .22); a.turn(s + '_hind_low', .1); a.turn(s + '_hind_foot', 1.1); });
}

// Otter
const otterTail = (a, w, k, base = 0) => { for (let i = 0; i < 3; i++) a.turn('tail_' + i, base + k * sin(w - .8 * i), .14 * k * sin(w * .5 - i)); };
export function otterStand(a, t, o = {}) {
	a.reset(); const up = o.up || 0, n = glance(t, .6, 3); breath(a, t * 1.6, 1.5); a.p.fish.visible = !!o.fish; a.move('body', 0, .2 - 1.6 * up, 2.4 * up); a.turn('body', -1.08 * up); a.turn('chest', -.16 * up); a.turn('neck', .34 * up); a.turn('head', .86 * up + .1 * sin(t * 1.3), .7 * n, .15 * n); a.turn('tail_0', 1.3 * up); a.turn('tail_1', -.15 * up); otterTail(a, t * 1.4, .07, 0); whiskers(a, t);
	a.plant(); if (up > .02) a.both((s, q) => { const f = s + '_front', g = ease(up, .05, .6); a.p[f].rotation.x = mix(a.p[f].rotation.x, .5, g); a.p[f + '_low'].rotation.x = mix(a.p[f + '_low'].rotation.x, -.6, g); a.p[f + '_foot'].rotation.x = mix(a.p[f + '_foot'].rotation.x, .8, g); });
}
/** An arched back that closes and stretches, as all weasels run. */
export function otterRun(a, t, speed = 3.4) {
	a.reset(); const k = clamp((speed - .8) / 2.2), c = mix(.62, .44, k), w = t / c * 2 * PI; a.p.fish.visible = false;
	a.move('body', 0, -.4 - 1.5 * k * Math.max(0, sin(w - .9)) + .2 * sin(w * 2) * (1 - k), 0); a.turn('body', -.26 * k * sin(w - .2) + .05, .08 * (1 - k) * sin(w)); a.turn('chest', .42 * k * cos(w - .4) + .06, -.12 * (1 - k) * sin(w)); a.turn('neck', -.18 * k * cos(w - .4)); a.turn('head', -.16 * k * cos(w - .5) + .16 * k * sin(w - .2)); otterTail(a, w - .8, mix(.07, .22, k), -.06);
	a.gait(t, speed, { cycle: c, duty: mix(.62, .4, k), lift: mix(1.3, 2.2, k), phases: k > .4 ? [0, .5, .06, .56] : [0, .75, .5, .25] });
}
export function otterSwim(a, t, speed = 1, climb = 0) {
	a.reset(); const w = t * (2.5 + 5.5 * speed), k = .4 + .6 * speed; a.p.fish.visible = false; a.move('body', 0, -2 + .7 * sin(w) * k); a.turn('body', -climb + .14 * cos(w) * k, 0, .2 * sin(t * .9)); a.turn('chest', -.2 * cos(w + .7) * k); a.turn('neck', .1 - .08 * cos(w + 1) * k); a.turn('head', -.06); otterTail(a, w - .9, .34 * k, .1);
	a.both((s, q) => { a.turn(s + '_front', 1.2, 0, -q * .1); a.turn(s + '_front_foot', .9); a.turn(s + '_hind', 1.1 + .3 * sin(w + q * .4) * k); a.turn(s + '_hind_low', .3); a.turn(s + '_hind_foot', .9 + .5 * sin(w - .8 + q * .4) * k); });
}
/** On its back, with lunch on its belly. */
export function otterFloat(a, t, o = {}) {
	a.reset(); const eat = o.eat || 0, n = sin(t * 7); a.p.fish.visible = !!o.fish; a.turn('body', .12 + .03 * sin(t * 1.3), 0, PI + .08 * sin(t * .8)); a.move('body', 0, 1.2 + .4 * sin(t * 1.3)); a.turn('chest', .2); a.turn('neck', .46 + .2 * eat); a.turn('head', .34 + .1 * n * eat, .35 * glance(t, .5, 2) * (1 - eat)); a.turn('jaw', .22 * eat * (.5 + .5 * n)); otterTail(a, t * 1.8, .1, .1); whiskers(a, t);
	a.both((s, q) => { a.turn(s + '_front', -.75 - .25 * eat + .08 * n * q * eat, 0, q * .34); a.turn(s + '_front_low', -.9); a.turn(s + '_front_foot', .5); a.turn(s + '_hind', .55 + .2 * sin(t * 1.8 + q), 0, -q * .25); a.turn(s + '_hind_foot', .5 + .25 * sin(t * 1.8 + q)); });
}

// Beaver
export function beaverStand(a, t, o = {}) {
	a.reset(); const g = o.gnaw || 0, slap = o.slap || 0, n = sin(t * 19) * g; breath(a, t * 1.4, 1.5, 'body'); a.p.stick.visible = !!o.stick; a.move('body', 0, -1.5 * g, 2.2 * g); a.turn('body', -.72 * g); a.turn('chest', -.12 * g); a.turn('head', .42 * g + .07 * n, .6 * glance(t, .4, 1) * (1 - g) + .22 * sin(t * 1.9) * g, .36 * g); a.turn('jaw', .16 * g * (1 + n)); a.turn('tail', .7 * g - .75 * slap); a.turn('tail_flat', .12 * g - .2 * slap); whiskers(a, t); a.both((s, k) => a.turn(s + '_ear', 0, k * .5 * flick(t + k * .3, 2.6, 1, .3)));
	a.plant(); if (g > .02) a.both((s, q) => { const f = s + '_front', e = ease(g, .05, .7); a.p[f].rotation.x = mix(a.p[f].rotation.x, -.55 + .06 * n * q, e); a.p[f + '_low'].rotation.x = mix(a.p[f + '_low'].rotation.x, -.5, e); a.p[f + '_foot'].rotation.x = mix(a.p[f + '_foot'].rotation.x, .3, e); });
}
export function beaverWalk(a, t, speed = .7, stick = false) {
	a.reset(); const c = mix(.8, .42, clamp((speed - .7) / 2)), w = t / c * 2 * PI; a.p.stick.visible = stick; a.move('body', -.5 * sin(w), -.2 + .25 * sin(w * 2)); a.turn('body', .02 * sin(w * 2), .06 * sin(w), .11 * sin(w)); a.turn('chest', 0, -.07 * sin(w), -.05 * sin(w)); a.turn('head', -.03 * sin(w * 2), 0, -.05 * sin(w)); a.turn('tail', .02, .12 * sin(w - .8)); a.turn('tail_flat', .05 * sin(w * 2), .12 * sin(w - 1.3)); whiskers(a, t);
	a.gait(t, speed, { cycle: c, duty: .64, lift: 1.4, phases: WALK });
}
export function beaverSwim(a, t, speed = 1, climb = 0, stick = false) {
	a.reset(); const w = t * (2 + 4 * speed), k = .4 + .6 * speed; a.p.stick.visible = stick; a.move('body', 0, -1 + .25 * sin(w)); a.turn('body', -climb - .04, .03 * sin(w * .5)); a.turn('head', -.1 + .03 * sin(w)); a.turn('tail', .1 + .2 * sin(w - .6) * k); a.turn('tail_flat', .3 * sin(w - 1.3) * k);
	a.both((s, q) => { a.turn(s + '_front', .9, 0, -q * .1); a.turn(s + '_front_low', -.9); a.turn(s + '_front_foot', .8); a.turn(s + '_hind', .7 + .55 * sin(w + q * PI / 2) * k); a.turn(s + '_hind_low', .3); a.turn(s + '_hind_foot', .6 + .6 * sin(w - 1 + q * PI / 2) * k); });
}

// Ducks
const drake = (a, o) => { if (a.p.curl) a.p.curl.visible = !/hen/.test(o.skin || ''); };
export function duckWalk(a, t, speed = .5, o = {}) {
	a.reset(); drake(a, o); a.wings(0); const c = .46, w = t / c * 2 * PI; a.move('body', -.45 * sin(w - .3), .15 - .25 * Math.abs(cos(w))); a.turn('body', .02, .1 * sin(w), .13 * sin(w - .3)); a.turn('neck', .1 * sin(w * 2)); a.turn('head', -.1 * sin(w * 2), -.1 * sin(w), -.12 * sin(w - .3)); a.turn('tail', 0, .25 * sin(w * 2)); a.gait(t, speed, { cycle: c, duty: .62, lift: 1.3, phases: [0, .5] });
}
/** On the water. tip: head down and tail up; preen: into its own feathers. */
export function duckSwim(a, t, o = {}) {
	a.reset(); drake(a, o); a.wings(0); const tip = o.tip || 0, pr = o.preen || 0, call = o.call || 0, speed = o.speed ?? 1, w = t * 9; a.move('body', 0, 2.6 + .16 * sin(t * 2.1) - 1.2 * tip); a.turn('body', 1.45 * tip + .03 * sin(t * 2.1) - .1 * call, 0, .03 * sin(t * 1.3)); a.turn('neck', .05 + .5 * tip - .5 * pr + .05 * sin(w * .5) * speed * (1 - tip) - .12 * call, 1.1 * pr); a.turn('head', .35 * tip + .5 * pr + .14 * sin(t * 15) * (pr + .5 * tip) - .1 * call, 1.3 * pr + .5 * glance(t, .6, 2) * (1 - tip) * (1 - pr)); a.turn('jaw', .34 * call * (.5 + .5 * sin(t * 20)) + .12 * tip * sin(t * 20)); a.turn('tail', -.15 - .25 * tip, .5 * flick(t, 2.4, .6, .5) * sin(t * 26));
	a.both((s, q) => { const k = tip > .5 ? 1.2 : speed; a.turn(s + '_leg', .5 + .65 * sin(w + q * PI / 2) * k); a.turn(s + '_shin', .2); a.turn(s + '_foot', .5 + .6 * sin(w - .9 + q * PI / 2) * k); });
}
export function duckFly(a, t, o = {}) {
	a.reset(); drake(a, o); const land = o.land || 0, h = a.beat(t * (o.rate || 6), mix(.72, .9, land), { rise: .12 + .1 * land }); a.move('body', 0, -h * .9); a.turn('body', .04 - .6 * land - (o.climb || 0)); a.turn('neck', mix(.95, .5, land)); a.turn('head', mix(-.95, .1, land) + (o.climb || 0)); a.both(s => { a.turn(s + '_leg', mix(1.35, -.35, land)); a.turn(s + '_foot', mix(1.2, -.3, land)); }); a.turn('tail', -.25 * land); return h;
}

// Swan
export function swanSwim(a, t, o = {}) {
	a.reset(); a.wings(0); const proud = o.proud || 0, dip = o.dip || 0, speed = o.speed ?? 1, w = t * 4.2; a.move('body', 0, 3.4 + .2 * sin(t * 1.5)); a.turn('body', .02 * sin(t * 1.5), 0, .02 * sin(t * 1.1)); a.turn('neck', -.18 * proud + .03 * sin(w) * speed + 1.45 * dip); a.turn('neck_mid', .1 * proud + .03 * sin(t * 1.1) + .62 * dip); a.turn('neck_top', .34 * proud + .8 * dip); a.turn('head', .1 * proud - .5 * dip + .1 * dip * sin(t * 11), .5 * glance(t, .35, 1) * (1 - dip)); a.turn('tail', -.1, .4 * flick(t, 3.1, 1, .5) * sin(t * 22));
	a.both((s, q) => { a.turn(s + '_fold', .17 * proud, q * .2 * proud, -q * .3 * proud); a.move(s + '_fold', q * .8 * proud, -.9 * proud); a.turn(s + '_leg', .4 + .6 * sin(w + q * PI / 2) * speed); a.turn(s + '_foot', .6 + .5 * sin(w - .9 + q * PI / 2) * speed); });
}
export function swanWalk(a, t, speed = .6, o = {}) {
	a.reset(); a.wings(0); const c = .78, w = t / c * 2 * PI; a.move('body', -.7 * sin(w - .3), -.3 * Math.abs(cos(w))); a.turn('body', 0, .06 * sin(w), .09 * sin(w - .3)); a.turn('neck', .05 * sin(w * 2)); a.turn('neck_mid', -.04 * sin(w * 2)); a.turn('head', 0, -.06 * sin(w), -.08 * sin(w - .3)); a.turn('tail', 0, .1 * sin(w * 2)); a.gait(t, speed, { cycle: c, duty: .64, lift: 1.8, phases: [0, .5] });
}
export function swanFly(a, t, o = {}) {
	a.reset(); const beat = o.beat ?? 1, land = o.land || 0, h = beat > .02 ? a.beat(t * (o.rate || 2.3), .68 * beat, { rise: .14 }) : (a.wings(1, .16, -.1, .05), 0); a.move('body', 0, -h * 1.6); a.turn('body', .03 * h - .4 * land - (o.climb || 0)); a.turn('neck', mix(1.0, .7, land) - .05 * h); a.turn('neck_mid', .36); a.turn('neck_top', .12 + .03 * h); a.turn('head', -1.35 + .03 * h + .3 * land); a.both(s => { a.turn(s + '_leg', mix(1.35, -.3, land)); a.turn(s + '_foot', mix(1.25, -.35, land)); }); a.turn('tail', -.2 * land - .05 * h); return h;
}

// Heron
const heronNeck = (a, coil) => { a.turn('neck', -.15 * coil); a.turn('neck_mid', .95 * coil); a.turn('neck_top', -1.35 * coil); a.turn('head', .55 * coil); };
export function heronStand(a, t, o = {}) {
	a.reset(); a.wings(0); a.p.fish.visible = !!o.fish; const s = o.strike || 0, one = o.one || 0, aim = o.aim || 0, gulp = o.gulp || 0; breath(a, t, 1.2, 'body'); heronNeck(a, .55 * one + .35 * aim * (1 - s)); a.turn('body', .24 * aim + .5 * s); a.turn('neck', .15 * aim + .62 * s - .2 * gulp); a.turn('neck_mid', .22 * s + .2 * aim); a.turn('neck_top', .4 * s - .1 * gulp); a.turn('head', .28 * aim + .1 * s - .75 * gulp, .45 * glance(t, .3, 1) * (1 - aim) * (1 - s)); a.turn('jaw', .18 * Math.max(gulp * (.5 + .5 * sin(t * 9)), hold(s, .3, .5, .8, .95))); a.turn('crest', -.2 * s + .05 * sin(t * 1.7)); a.turn('plumes', .06 * sin(t * 1.3));
	a.gait(0, 0, { cycle: 1, duty: .6, lift: 0, phases: [0, .5] }, 0); if (one > .02) { a.p.right_leg.rotation.x = mix(a.p.right_leg.rotation.x, -.75, one); a.p.right_shin.rotation.x = mix(a.p.right_shin.rotation.x, 2.2, one); a.p.right_foot.rotation.x = mix(a.p.right_foot.rotation.x, .5, one); }
}
/** One slow step after the other. The head stays where it is and then follows at once. */
export function heronWalk(a, t, speed = .55) {
	a.reset(); a.wings(0); a.p.fish.visible = false; const c = 1.5, w = t / c * 2 * PI, u = frac(t / c * 2), d = (ease(u, .55, .95) - u) * 1; a.move('body', -.25 * sin(w), -.2 * cos(w * 2)); a.turn('body', .06 + .02 * sin(w * 2)); heronNeck(a, .22); a.turn('neck', .1 - .22 * d); a.turn('neck_mid', .14 * d); a.turn('head', .12 + .1 * d); a.turn('plumes', .08 * sin(w - .6)); a.gait(t, speed, { cycle: c, duty: .66, lift: 5, phases: [0, .5] });
}
export function heronFly(a, t, o = {}) {
	a.reset(); a.p.fish.visible = !!o.fish; const land = o.land || 0, beat = o.beat ?? 1, h = beat > .02 ? a.beat(t * (o.rate || 1.55), .78 * beat, { rise: .1, bend: .16, sweep: .05 }) : (a.wings(1, .1 + .02 * sin(t * 2), .12, .05), 0); a.move('body', 0, -h * 1.7); a.turn('body', .42 - .6 * land - (o.climb || 0)); heronNeck(a, mix(1.3, .45, land)); a.turn('neck', .1 + .04 * h); a.turn('head', .1 - .35 * (1 - land)); a.both(s => { a.turn(s + '_leg', mix(1.16, .15, land)); a.turn(s + '_shin', mix(.05, -.3, land)); a.turn(s + '_foot', mix(1.3, .2, land)); }); a.turn('tail', .35 * land); return h;
}

// Kingfisher
export function kingSit(a, t, o = {}) {
	a.reset(); a.wings(0); a.p.fish.visible = !!o.fish; const bob = flick(t, 1.3, .4, .28), beat = o.beat || 0, hit = beat * hold(frac(t * 1.7), .1, .3, .36, .5), ready = o.ready || 0; breath(a, t * 2, 1.5, 'body'); a.move('body', 0, -.5 * bob); a.turn('body', .2 * hit + .35 * ready); a.turn('head', -.1 * bob + .3 * ready, (.9 * glance(t, .9, 1) * (1 - ready) * (1 - beat)) + 1.0 * (hit - .5 * beat), .2 * glance(t, .7, 2) * (1 - beat)); a.turn('tail', -.5 * flick(t, 1.3, .55, .3)); a.turn('crest', -.3 * beat - .2 * bob); a.both(s => a.turn(s + '_leg', -.2 * hit - .35 * ready));
}
export function kingFly(a, t, o = {}) {
	a.reset(); a.p.fish.visible = !!o.fish; const dive = o.dive || 0, hover = o.hover || 0; let h = 0; if (dive > .6) a.wings(.5, -.1, .2, 1.1); else h = a.beat(t * (o.rate || 9), mix(.8, 1.0, hover), { rise: .15 }); a.move('body', 0, -h * .5); a.turn('body', mix(.55, .05, hover) + .95 * dive - (o.climb || 0)); a.turn('head', mix(-.55, .55, hover) * (1 - dive) + (o.climb || 0)); a.turn('tail', .1 - .3 * hover); a.turn('crest', .3 * dive); a.both(s => { a.turn(s + '_leg', 1.1); a.turn(s + '_foot', .9); });
}

// The sea
/** Whales and orcas: a wave up and down, from the shoulders to the flukes. rate: beats, lunge: mouth open, fluke: the tail high before a deep dive, bow: bent in the air. */
export function whaleSwim(a, t, speed = 1, climb = 0, o = {}) {
	a.reset(); const w = t * (o.rate || 1.3) * (.55 + .75 * speed), k = .45 + .55 * speed, up = o.fluke || 0, lunge = o.lunge || 0, bow = o.bow || 0;
	a.move('body', 0, -.9 * k * sin(w + .5)); a.turn('body', -climb + .045 * k * sin(w), o.yaw || 0, o.roll || .04 * sin(t * .5)); a.turn('head', .05 * k * sin(w + .7) - .12 * lunge - .14 * bow); a.turn('jaw', .5 * lunge + (o.jaw || 0));
	a.turn('tail_0', .1 * k * sin(w - .7) + .3 * up - .16 * bow); a.turn('tail_1', .17 * k * sin(w - 1.4) + .34 * up - .2 * bow); a.turn('tail_2', .22 * k * sin(w - 2) + .3 * up - .22 * bow);
	a.both((s, q) => { a.turn(s + '_fluke', .34 * k * sin(w - 2.7) + .15 * up, 0, q * .07 * sin(w - 2.9)); a.turn(s + '_flipper', .1 * sin(t * .8 + q), -q * .22 * (speed - .5), q * (.1 * sin(t * .9 + .5 * q) - .55 * (o.spread || 0))); a.turn(s + '_flipper_tip', 0, 0, q * (.12 * sin(t * .9 - .8 + .5 * q) - .2 * (o.spread || 0))); });
}
/** Sharks: a wave from side to side. bite: the head comes up, and the jaws come forward. */
export function sharkSwim(a, t, speed = 1, climb = 0, o = {}) {
	a.reset(); const w = t * (o.rate || 1) * (1.9 + 3.2 * speed), k = .5 + .5 * speed, b = o.bite || 0;
	a.move('body', .5 * k * sin(w + 1)); a.turn('body', -climb, .07 * k * sin(w) + (o.yaw || 0), .05 * sin(w - .6) + (o.roll || 0)); a.turn('head', -.34 * b, -.12 * k * sin(w + .7) + .22 * b * sin(t * 16) * (o.shake || 0)); a.turn('jaw', .62 * b + .03 * (1 + sin(t * 1.4))); a.move('jaw', 0, 0, -1.2 * b); a.move('teeth_up', 0, .9 * b, -.5 * b);
	a.turn('tail_0', 0, .16 * k * sin(w - .9)); a.turn('tail_1', 0, .25 * k * sin(w - 1.7)); a.turn('tail_2', 0, .3 * k * sin(w - 2.4)); a.turn('caudal', 0, .36 * k * sin(w - 3));
	a.both((s, q) => { a.turn(s + '_flipper', .07 * sin(t * .9 + q), 0, q * .06 * sin(t * 1.1 + q)); a.turn(s + '_pelvic', 0, 0, q * .05 * sin(w - 1)); });
}
/** Rays fly: the beat runs out along the wings, and back over their edge. glide: 0 beats, 1 glides. ripple: the stingray's small quick waves. */
export function rayFly(a, t, o = {}) {
	a.reset(); const w = t * (o.rate || 2.6), g = o.glide || 0, rip = o.ripple || 0, n = a.p.left_wing_4 ? 5 : 4, size = (o.size || .24) * (1 - .8 * g);
	a.move('body', 0, 1.6 * size / .24 * sin(w - .6) * (1 - rip)); a.turn('body', -(o.climb || 0) + .05 * sin(w + .8) * (1 - g) * (1 - rip), o.yaw || 0, o.roll || 0);
	a.both((s, q) => { for (let i = 0; i < n; i++) { const beat = size * (.5 + .28 * i) * sin(w - .62 * i) + .035, wave = .17 * sin(t * 9 - 1.1 * i); a.turn(`${s}_wing_${i}`, mix(.12 * size / .24 * cos(w - .62 * i), .05 * cos(t * 9 - 1.1 * i), rip), 0, -q * mix(beat, wave, rip)); } a.turn(s + '_horn', .08 * sin(t * 1.3), -q * (.1 + .1 * sin(t * .8)) * (1 - (o.feed || 0)) + q * .3 * (o.feed || 0), 0); a.turn(s + '_pelvic', 0, q * .1 * sin(w)); });
	for (let i = 0; i < 5; i++) a.turn('whip_' + i, .05 * sin(w - 1 - .7 * i) + (i ? 0 : -(o.sting || 0) * .5) - (o.sting || 0) * .42, .07 * sin(t * 1.1 - .6 * i));
}
/** A jellyfish closes its bell, glides on, and its threads come after. */
export function jellyPulse(a, t, o = {}) {
	a.reset(); const c = o.cycle || 2.3, u = frac(t / c), late = d => { const v = frac(t / c - d); return hold(v, 0, .22, .3, .85); }, s = hold(u, 0, .22, .3, .85), big = a.name.startsWith('lion') ? .7 : 1;
	a.p.bell.scale.set(1 - .2 * s, 1 + .2 * s, 1 - .2 * s); a.p.rim.scale.set(1 - .24 * late(.06), 1, 1 - .24 * late(.06)); a.move('bell', 0, -3.2 * big * (late(.12) - .5)); a.turn('bell', .1 * sin(t * .5) + (o.tilt || 0), 0, .1 * sin(t * .37 + 1));
	for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) a.turn(`arm_${i}_${j}`, .1 * sin(t * 1.3 - j * .9 + i) * (1 + .3 * j) + (j ? 0 : (i < 2 ? -1 : 1) * .1 * (1 - late(.1))), 0, .1 * sin(t * 1.1 - j * .8 + i * 2));
	for (let i = 0; i < 8; i++) for (let j = 0; j < 4; j++) a.turn(`string_${i}_${j}`, (j ? .1 : .34) * (late(.1 + .09 * j) - .35) * (j ? 1.6 : 1) + .09 * sin(t * 1.2 - j * 1.1 + i), 0, .08 * sin(t * .9 - j + i * 1.7));
}
/** Stands upright in the water. hold: the tail around a blade of grass. bow: two of them greet each other. */
export function seahorseSwim(a, t, o = {}) {
	a.reset(); const h = o.hold || 0, bow = o.bow || 0; a.move('body', .25 * sin(t * .9) * (1 - h), .9 * sin(t * 1.4) * (1 - .6 * h)); a.turn('body', .1 + .18 * (o.speed || 0) + .06 * sin(t * 1.2) + .2 * bow, .2 * glance(t, .35, 2) * (1 - bow), .07 * sin(t * .8) * (1 + h)); a.turn('neck', .05 * sin(t * 1.2 + 1) + .2 * bow); a.turn('head', .08 * sin(t * 1.1 + .6) + .3 * bow, .35 * glance(t, .5, 1) * (1 - bow));
	a.turn('dorsal', 0, .5 * sin(t * 42)); a.both((s, q) => a.turn(s + '_fin', 0, q * .45 * sin(t * 38 + q), 0)); for (let i = 0; i < 6; i++) a.turn('tail_' + i, -(mix(.1 + .11 * i, .62 + .1 * i, h)) - .05 * sin(t * 1.3 - i * .5) * (1 - h), 0, .03 * sin(t - i));
}
