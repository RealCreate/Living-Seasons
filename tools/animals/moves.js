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
