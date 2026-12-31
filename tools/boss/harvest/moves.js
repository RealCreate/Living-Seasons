// How the designs move. Turns are added to the pose that build_harvest.py wrote down, as in BossModel.java.
import { PI, sin, cos, frac, clamp, mix, ease } from './creature.js';

/** One leg of two or many: the foot stands still on the ground and is lifted over to the next place. */
function step(a, leg, u, stride, lift, at, forward) {
	const duty = .6; let dz, y = 0, pitch = 0;
	if (u < duty) { dz = mix(-stride / 2, stride / 2, u / duty); pitch = .5 * ease(u / duty, .7, 1); y = pitch * 3; }
	else { const v = (u - duty) / (1 - duty); dz = mix(stride / 2, -stride / 2, v * v * (3 - 2 * v)); y = lift * sin(PI * v) + 1.5 * (1 - v); pitch = .9 * sin(PI * v) * (1 - v) + .5 * (1 - v); }
	a.foot(leg, at[0], at[1] - y, at[2] + dz, pitch, forward);
}

export function turkey(a, t, o) {
	a.reset(); const c = t * .75, b = sin(4 * PI * c), sway = sin(2 * PI * c), breath = sin(t * 1.7);
	a.move('body', 1.4 * sway * o.walk, 5 - 1.2 * b * o.walk + 9 * o.crouch - .5 * breath, 0);
	a.turn('body', -.06 + .10 * o.crouch - .16 * o.roar - .22 * o.air, 0, .035 * sway * o.walk + .05 * o.shake * sin(t * 34));
	// The head stays behind for a moment with every step, as birds do.
	const nod = o.walk * (frac(2 * c) < .3 ? mix(-1, 1, ease(frac(2 * c), 0, .3)) : mix(1, -1, (frac(2 * c) - .3) / .7));
	a.turn('neck', .13 * nod - .38 * o.roar + .5 * o.crouch - .1); a.turn('neck_mid', -.05 * nod - .02 * o.roar - .2 * o.crouch); a.turn('neck_top', -.08 * nod + .45 * o.roar + .1 + .1 * sin(t * .8)); a.turn('head', .03 * breath - .3 * o.roar + .1, .12 * sin(t * 1.1), 0);
	a.turn('jaw', .1 + .5 * o.roar * (.8 + .2 * sin(t * 40))); a.turn('wattle', .2 * nod + .25 * o.roar * sin(t * 24), 0, .15 * sway); a.turn('snood', -.1 * nod, 0, .3 * sin(t * 2.3) + .3 * o.roar * sin(t * 26)); a.turn('beard', .12 * sway * o.walk + .3 * o.air);
	const open = clamp(o.fan), n = a.p.fan_14 ? 15 : 5;
	a.turn('fan', -.95 * (1 - open) - .08 * o.roar + .06 * breath * open);
	for (let i = 0; i < n; i++) { const r = a.rest['fan_' + i].turn[2]; a.p['fan_' + i].rotation.z = r * mix(.16, 1, open) + .02 * sin(t * 2 + i) + .05 * (o.roar + o.shake) * sin(t * 45 + i * 2); a.p['fan_' + i].rotation.x = -.10 * cos(r) * open; }
	for (let i = 0; i < 11 && a.p['small_' + i]; i++) { const r = a.rest['small_' + i].turn[2]; a.p['small_' + i].rotation.z = r * mix(.16, 1, open); }
	const lift = Math.max(.25 * open * (1 - o.air), .75 * o.roar, o.air * (1 + .35 * sin(t * 16)), .35 * o.crouch), un = clamp(Math.max(o.roar * .8, o.air));
	a.both((s, k) => { a.turn(s + '_wing', .12 * open, 0, -k * (1.75 * lift)); a.turn(s + '_wing_mid', 0, 0, -k * mix(3.08, .12, un)); a.turn(s + '_wing_tip', 0, 0, k * mix(3.08, -.12, un)); });
	const u = { left: 0, right: .5 };
	a.both((s, k) => { const at = [8 * k, 22 + 0, 2 - 4 * o.air]; if (o.air) a.foot(s + '_leg', at[0], at[1] - 5 * o.air, at[2] - 6 * o.air, .5 * o.air, false); else step(a, s + '_leg', o.walk > .02 ? frac(c + u[s]) : .3, (o.young ? 22 : 17.4) * o.walk, 9 * o.walk, at, false); });
}

export function king(a, t, o) {
	a.reset(); const c = t * .62, b = sin(4 * PI * c), sway = sin(2 * PI * c), breath = sin(t * 1.5);
	a.move('body', 1.5 * sway * o.walk, 2.2 - .9 * b * o.walk + 5 * o.hit - .4 * breath, -2 * o.hit);
	a.turn('body', .06 + .34 * o.hit - .24 * o.up - .1 * o.laugh, .1 * sway * o.walk - .35 * o.up + .25 * o.hit - .3 * o.pour, .03 * sway * o.walk);
	a.turn('head', -.05 - .2 * o.hit + .12 * o.up - .35 * o.laugh + .04 * o.laugh * sin(t * 26), .3 * o.up - .15 * o.hit + .25 * o.pour + .1 * sin(t * .8), .05 * sway + .1 * o.pour);
	a.turn('cloak', .06 + .05 * sin(t * 1.9) + .14 * o.walk + .3 * o.hit); a.both((s, k) => a.turn(s + '_skirt', .06 * sway * k * o.walk, 0, -k * .03 * (1 + sin(t * 2)))); for (let i = 0; i < 4; i++) a.turn('corn_' + i, .1 * sin(t * 2.6 + i) * (o.walk + .3), 0, .08 * sin(t * 2.1 + i));
	for (let i = 0; i < 10; i++) a.turn('ear_' + i, .05 * sin(t * 2.4 + i));
	a.turn('right_arm', -.15 - 2.1 * o.up - .75 * o.hit + .1 * sway * o.walk, .1 * o.up, .6 * (1 - o.hit)); a.turn('right_hand', -.35 + .3 * o.up + .25 * o.hit); a.turn('fork', .55 + .9 * o.up + 1.9 * o.hit, .8 * (1 - o.hit) * (1 - o.up), 0);
	a.turn('left_arm', -.25 - 1.0 * o.pour - .1 * sway * o.walk - .4 * o.laugh, -.3 * o.pour, -.1 - .25 * o.laugh); a.turn('left_hand', -.55 + .25 * o.pour); a.turn('horn', .5 + .25 * o.pour + .08 * o.pour * sin(t * 20), .25);
	a.both((s, k) => step(a, s + '_leg', o.walk > .02 ? frac(c + (k > 0 ? 0 : .5)) : .3, 18.6 * o.walk, 6 * o.walk, [6 * k + k * o.hit, 21, -1 + k * 6 * o.hit], true));
}

export function horn(a, t, o) {
	a.reset(); const breath = sin(t * 1.6), w = t * 5;
	a.move('body', 0, 3 + .9 * breath - 1.2 * Math.abs(sin(w)) * o.walk, 3 * o.suck - 6 * o.spit); a.turn('body', -.04 - .1 * o.suck + .12 * o.spit, .06 * sin(w * .5) * o.walk, .04 * sin(w) * o.walk + .015 * o.suck * sin(t * 40));
	const k = 1 + .10 * o.suck + .06 * breath * .4; for (let i = 0; i < 12; i++) { const g = a.p['lip_' + i]; g.scale.set(k, k, 1); a.turn('tooth_' + i, -.55 * o.suck - .35 * o.spit + .35 * Math.max(0, sin(t * 1.6 + 1)) * (1 - o.suck) + .12 * sin(t * 9 + i * 2) * o.suck); }
	for (let i = 0; i < 7; i++) { const q = 1 + .06 * sin(t * (1.6 + 6 * o.suck) - i * .9) * (.4 + o.suck) + .1 * o.spit; a.p['shell_' + i].scale.set(q, q, 1); a.turn('shell_' + i, .05 * sin(t * 1.5 - i * .7), .07 * sin(t * 1.1 - i * .6)); }
	for (let i = 0; i < 6; i++) a.turn('load_' + i, .04 * sin(w + i) * o.walk, 0, .05 * sin(w * .5 + i) * o.walk);
	a.both((s, q) => { a.turn(s + '_stalk', .1 * sin(t * 1.9 + q) - .35 * o.suck, 0, .1 * sin(t * 1.3 + q * 2)); a.turn(s + '_eye', .1 * sin(t * 2.1) + .3 * o.suck, .3 * sin(t * .9), 0);
		['front', 'mid', 'back'].forEach((n, i) => { const p = w + (i % 2 ? PI : 0) + (q > 0 ? 0 : PI); a.turn(`${s}_${n}`, 0, .32 * cos(p) * o.walk * q, -q * .28 * Math.max(0, sin(p)) * o.walk); a.turn(`${s}_${n}_low`, 0, 0, q * .15 * Math.max(0, sin(p)) * o.walk); }); });
	a.turn('tongue', -.5 * o.suck + .15 * sin(t * 2.2), .3 * sin(t * 1.4)); a.turn('tongue_mid', .5 * o.suck * sin(t * 6) + .25 * sin(t * 2.2 - .8), .3 * sin(t * 1.4 - .8)); a.turn('tongue_tip', .4 * sin(t * 2.2 - 1.6) + .6 * o.suck * sin(t * 6 - 1), .4 * sin(t * 1.4 - 1.5));
}
