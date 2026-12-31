// Small scenes to look at the designs without the game. window.shot(name) builds one, window.frame(t) draws it.
import * as T from 'three';
import { Creature, PI, sin, cos, frac, clamp, mix, ease, hold } from './creature.js';
import * as M from './moves.js';

const W = innerWidth, H = innerHeight;
const gl = new T.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true }); gl.setSize(W, H); gl.shadowMap.enabled = true; gl.shadowMap.type = T.PCFShadowMap; document.body.prepend(gl.domElement);
let scene, cam, step, sun;
const rand = s => () => { s = s * 1664525 + 1013904223 >>> 0; return s / 4294967296; };
const cap = document.getElementById('cap');

const LOOK = {
	spring: { sky: [0x7fb8ea, 0xd9ecf6], grass: ['#6fae45', '#7aba4d', '#86c557', '#66a33f'], leaf: ['#6fb04a', '#83c25a', '#f3b6d0', '#f9cfe0'], sun: 0xfff0d8, k: 2.5 },
	summer: { sky: [0x5ea6e6, 0xcfe6f5], grass: ['#5f9a3a', '#69a641', '#74b149', '#578f34'], leaf: ['#3f7a2c', '#4a8a34', '#56983d', '#38702a'], sun: 0xfff2d6, k: 2.7 },
	fall: { sky: [0x4a5a8c, 0xf2a868], grass: ['#8f8a3e', '#9a9445', '#a58f3f', '#857f38'], leaf: ['#c9571f', '#d97a26', '#e0a232', '#b0421c'], sun: 0xffc690, k: 2.6 },
	winter: { sky: [0x9fb7cc, 0xe6eef4], grass: ['#eef3f7', '#f7fafc', '#e6edf3', '#ffffff'], leaf: ['#e9f0f5', '#f8fbfd', '#40603f', '#dfe9f0'], sun: 0xfff1e0, k: 2.0 },
	dusk: { sky: [0x25325e, 0xe39a6a], grass: ['#5c7a3c', '#648343', '#6d8c49', '#557138'], leaf: ['#365c2e', '#3f6a35', '#48763c', '#2f5229'], sun: 0xffc08a, k: 2.0 },
};
function tile(colors, seed, holes = 0, draw) {
	const c = document.createElement('canvas'); c.width = c.height = 16; const g = c.getContext('2d'), r = rand(seed);
	for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { if (r() < holes) continue; g.fillStyle = colors[Math.floor(r() * colors.length)]; g.fillRect(x, y, 1, 1); }
	draw && draw(g, r); const t = new T.CanvasTexture(c); t.magFilter = T.NearestFilter; t.minFilter = T.NearestMipmapLinearFilter; t.colorSpace = T.SRGBColorSpace; t.wrapS = t.wrapT = T.RepeatWrapping; return t;
}
const lam = (map, more = {}) => new T.MeshLambertMaterial({ map, ...more });
function block(x, y, z, w, h, d, mat, shade = true) { // a box of blocks, its texture repeated once per block
	const g = new T.BoxGeometry(w, h, d), uv = g.attributes.uv, n = [[d, h], [d, h], [w, d], [w, d], [w, h], [w, h]];
	for (let i = 0; i < 24; i++) uv.setXY(i, uv.getX(i) * n[i >> 2][0], uv.getY(i) * n[i >> 2][1]);
	const m = new T.Mesh(g, mat); m.position.set(x + w / 2, y + h / 2, z + d / 2); m.castShadow = shade; m.receiveShadow = true; scene.add(m); return m;
}
let mats;
function world(season, o = {}) {
	const L = LOOK[season]; scene = new T.Scene(); cam = new T.PerspectiveCamera(o.fov || 34, W / H, .05, 300); cap.innerHTML = ''; document.querySelectorAll('.tag').forEach(e => e.remove());
	const c = document.createElement('canvas'); c.width = 2; c.height = 256; const g = c.getContext('2d'), gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, '#' + L.sky[0].toString(16).padStart(6, 0)); gr.addColorStop(.75, '#' + L.sky[1].toString(16).padStart(6, 0)); g.fillStyle = gr; g.fillRect(0, 0, 2, 256);
	scene.background = new T.CanvasTexture(c); scene.background.colorSpace = T.SRGBColorSpace; scene.fog = new T.Fog(L.sky[1], o.fog?.[0] || 22, o.fog?.[1] || 75);
	scene.add(new T.HemisphereLight(0xdfeeff, season === 'winter' ? 0xcfd8e2 : 0x8a7a5a, 1.75));
	sun = new T.DirectionalLight(L.sun, L.k); sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); const s = sun.shadow.camera, q = o.shadow || 9; s.left = s.bottom = -q; s.right = s.top = q; s.near = 1; s.far = 80; sun.shadow.bias = -.0006; sun.shadow.normalBias = .012; scene.add(sun, sun.target);
	mats = { grass: lam(tile(L.grass, 5)), dirt: lam(tile(['#79553a', '#866043', '#6d4b33', '#8f6a4b'], 9)), bark: lam(tile(['#5a4530', '#665038', '#4e3b28'], 3)), leaf: lam(tile(L.leaf, 4, .16), { alphaTest: .5, side: T.DoubleSide }), blade: lam(tile([], 1, 1, (c, r) => { for (let i = 0; i < 7; i++) { const x = 1 + i * 2, h = 4 + r() * 9; c.fillStyle = L.grass[i % 4]; c.fillRect(x + (i % 2), 16 - h, 1, h); } }), { alphaTest: .5, side: T.DoubleSide }),
		plank: lam(tile(['#a07a4a', '#ab8452', '#946f42'], 7, 0, c => { c.fillStyle = '#6f5231'; for (const y of [3, 7, 11, 15]) c.fillRect(0, y, 16, 1); })), stone: lam(tile(['#7d7d7d', '#888888', '#727272', '#8f8f8f'], 8)), brick: lam(tile(['#93503f', '#9c5947', '#874838'], 12, 0, c => { c.fillStyle = '#b9a698'; for (const y of [3, 7, 11, 15]) c.fillRect(0, y, 16, 1); for (let y = 0; y < 4; y++) c.fillRect(y % 2 * 4 + 3, y * 4, 1, 4), c.fillRect(y % 2 * 4 + 11, y * 4, 1, 4); })),
		twig: lam(tile(['#6b5334', '#7d6340', '#594428', '#8c7049'], 14)) };
	if (!o.air) {
		const half = 60; block(-half, -1, -half, 2 * half, 1, 2 * half, mats.grass, false);
		const r = rand(o.seed || 7), free = o.free || (() => false);
		for (let i = 0; i < (o.tufts ?? 240); i++) {
			const x = Math.floor(r() * 44 - 22) + .5, z = Math.floor(r() * 44 - 26) + .5; if (free(x, z, 1)) continue;
			for (const a of [PI / 4, -PI / 4]) { const m = new T.Mesh(new T.PlaneGeometry(1, .8), mats.blade); m.position.set(x, .4, z); m.rotation.y = a; m.receiveShadow = true; scene.add(m); }
		}
		for (let i = 0; i < (o.trees ?? 34); i++) {
			const a = r() * 2 * PI, d = 11 + r() * 30, x = Math.round(cos(a) * d), z = Math.round(sin(a) * d); if (free(x, z, 4)) continue;
			const h = 4 + Math.floor(r() * 3); block(x, 0, z, 1, h, 1, mats.bark); block(x - 2, h - 2, z - 2, 5, 2, 5, mats.leaf); block(x - 1, h, z - 1, 3, 2, 3, mats.leaf);
		}
		for (let i = 0; i < 12; i++) { const x = Math.floor(r() * 80 - 40), z = -28 - Math.floor(r() * 24), w = 8 + Math.floor(r() * 14), h = 1 + Math.floor(r() * 4); block(x, 0, z, w, h, 9, mats.grass, false); }
	}
	step = null;
}
const look = (x, y, z, tx, ty, tz) => { cam.position.set(x, y, z); cam.lookAt(tx, ty, tz); sun.target.position.set(0, 2, 0); sun.position.set(-13, 17, 15); };
const say = (a, b) => { cap.innerHTML = `${a}<small>${b}</small>`; };
const tag = (text, x, y) => { const e = document.createElement('div'); e.className = 'tag'; e.textContent = text; e.style.left = x * W + 'px'; e.style.top = y * H + 'px'; document.body.append(e); };
const add = async (...k) => { const a = await Creature.load(...k); scene.add(a.root); return a; };
const E = -PI / 2; // walks towards high x
function puffs(n, color, size) { const m = new T.MeshBasicMaterial({ color, transparent: true, opacity: .55, depthWrite: false }); return Array.from({ length: n }, () => { const p = new T.Mesh(new T.BoxGeometry(size, size, size), m); p.visible = false; scene.add(p); return p; }); }

// A circle of old stones at dusk, with leaves in the wind.
function circle(o = {}) {
	world('fall', { fov: 40, shadow: 15, fog: [30, 95], trees: 60, tufts: 170, free: (x, z, m) => Math.hypot(x, z) < 9 + m || z > 4 && Math.abs(x) < 16 && m > 1, ...o });
	const r = rand(31);
	for (let i = 0; i < 9; i++) { const a = PI + i / 8 * PI, x = Math.round(cos(a) * 11), z = Math.round(sin(a) * 10); block(x - 1, 0, z - 1, 2, 4 + Math.floor(r() * 3), 2, mats.stone); if (i % 3 === 1) block(x - 1, 6, z - 1, 5, 1, 2, mats.stone); }
	for (let i = 0; i < 70; i++) { const a = r() * 2 * PI, d = 3 + r() * 6; block(Math.round(cos(a) * d), -.98, Math.round(sin(a) * d), 1, 1, 1, i % 2 ? mats.stone : mats.dirt, false); }
	const hay = lam(tile(['#c9a13a', '#d8b24a', '#b98d2c', '#e6c766'], 40)), pum = gourd();
	for (const [x, z] of [[-8, -5], [-7, -5], [-7, -6], [7, -6], [8, -6]]) block(x, 0, z, 1, 1, 1, hay); block(-7, 1, -5, 1, 1, 1, pum); block(7, 1, -6, 1, 1, 1, pum); block(6, 0, -5, 1, 1, 1, pum);
	const fire = new T.PointLight(0xff9a40, 30, 16); fire.position.set(-5, 1.5, 3); scene.add(fire);
	const n = 220, colors = [0xb03d14, 0xe28a26, 0xefb23e, 0x8a2412], leaves = new T.InstancedMesh(new T.BoxGeometry(.13, .02, .13), new T.MeshLambertMaterial({ color: 0xffffff }), n), m = new T.Object3D(); leaves.frustumCulled = false; scene.add(leaves);
	const f = Array.from({ length: n }, (_, i) => (leaves.setColorAt(i, new T.Color(colors[i % 4])), [r() * 26 - 13, r() * 9, r() * 20 - 11, r()]));
	/** pull: how strongly they fly to a place. */
	return (t, pull = 0, to = [0, 3, 0]) => { f.forEach(([x, y, z, k], i) => { let X = (x + t * (1 + k) + 39) % 26 - 13, Y = ((y - t * (.5 + .5 * k)) % 9 + 9) % 9, Z = z + sin(t + i); if (pull) { const u = frac(t * .9 + k) * pull; X = mix(X, to[0], u); Y = mix(Y, to[1], u); Z = mix(Z, to[2], u); } m.position.set(X, Y, Z); m.rotation.set(t * 3 * k + i, t * 2 + i, 0); m.updateMatrix(); leaves.setMatrixAt(i, m.matrix); }); leaves.instanceMatrix.needsUpdate = true; };
}
/** Small bright blocks. put(i, x, y, z, size) or hide(i). */
function bits(n, colors, bright = true) {
	const mesh = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), bright ? new T.MeshBasicMaterial() : new T.MeshLambertMaterial(), n), o = new T.Object3D(); mesh.frustumCulled = false; scene.add(mesh);
	for (let i = 0; i < n; i++) mesh.setColorAt(i, new T.Color(colors[i % colors.length]));
	return { n, put(i, x, y, z, s, a = 0) { o.position.set(x, y, z); o.rotation.set(a, a * 1.3, 0); o.scale.setScalar(Math.max(s, .0001)); o.updateMatrix(); mesh.setMatrixAt(i, o.matrix); mesh.instanceMatrix.needsUpdate = true; } };
}
/** A ring that runs over the ground from a place. */
function ring(b, x, z, u, far) { for (let i = 0; i < b.n; i++) { const a = i / b.n * 2 * PI + i % 3 * .03, d = far * u * (1 - .06 * (i % 5)); b.put(i, x + cos(a) * d, .15 + .9 * Math.abs(sin(i * 7)) * sin(PI * clamp(u * 1.1)), z + sin(a) * d, u > 0 && u < 1 ? .34 * (1 - u * .8) : 0, i + u * 5); } }
function run(p, t, k) { p.both((s, q) => { p.p[s + '_leg'].rotation.x = q * .9 * k * sin(t * 11); p.p[s + '_arm'].rotation.x = -q * .7 * k * sin(t * 11) - (q < 0 ? .5 : 0); }); }

const gourd = () => lam(tile(['#d9661a', '#e87c26', '#e06e1c'], 41, 0, c => { c.fillStyle = '#a8480e'; for (const x of [0, 4, 8, 12]) c.fillRect(x, 0, 1, 16); c.fillStyle = '#f6a04a'; for (const x of [2, 6, 10, 14]) c.fillRect(x, 0, 1, 16); }));
const S = PI; // looks at the camera
const shots = {
	async turkey() {
		const leaves = circle(), a = await add('turkey'), p = await add('player'), ys = [await add('young'), await add('young'), await add('young')], glow = new T.PointLight(0xff8a2a, 0, 14), b = bits(90, [0xffb040, 0xe06a1a, 0xfff0b0]), q = bits(9, [0xffc860, 0xff8a1e]); scene.add(glow);
		step = t => {
			a.reset(); p.reset(); const roar = hold(t, 2.0, 2.45, 3.3, 3.7), crouch = hold(t, 3.75, 4.05, 4.1, 4.2), air = clamp((t - 4.15) / .85), land = hold(t, 4.96, 5.02, 5.1, 5.6), shake = hold(t, 5.7, 5.95, 6.7, 7);
			const walk = 1 - ease(t, 1.6, 2.0), z = -4 + 1.7 * Math.min(t, 1.8) + 1.4 * ease(t, 4.15, 5); a.at(.3, 2.6 * sin(PI * air), z, S + .42 - .3 * ease(t, 1.6, 2.4) + .05 * sin(t * .9));
			M.turkey(a, t, { walk, fan: .35 + .65 * Math.max(ease(t, 1.7, 2.3) * 1), roar, crouch: crouch + land, air: air > 0 && air < 1 ? sin(PI * air) : 0, shake });
			glow.position.set(.3, 5, z - 1.5); glow.intensity = 14 * Math.max(roar, shake) + 2; a.mat.emissiveIntensity = .7 + .9 * Math.max(roar, shake);
			ring(b, .3, z + .4, clamp((t - 5) / .8), 9);
			for (let i = 0; i < 9; i++) { const u = (t - 5.95 - i * .06) / .7, an = (i - 4) * .2; q.put(i, .3 + sin(an) * (3 + 9 * u), mix(5.5, .2, clamp(u)), z - 1 + cos(an) * 9 * u, u > 0 && u < 1 ? .3 : 0, .6); }
			ys.forEach((y, i) => { const T0 = t + i * .31, x = [-3.4, 3.2, 4.3][i]; y.at(x, 0, -3 + i * .6 + 1.1 * Math.min(t, 4), S + (i ? -.3 : .4)); M.turkey(y, T0 * 2.1, { walk: 1 - ease(t, 3.7, 4), fan: .6, roar: 0, crouch: 0, air: 0, shake: 0, young: true }); });
			p.at(-1.6, 0, 4.2 + .5 * ease(t, 2.1, 3), -.35); run(p, t, hold(t, 2.1, 2.3, 2.8, 3)); leaves(t); const k = ease(t, 1.5, 3); look(mix(-4.6, -3.4, k), mix(2.4, 2.8, k), mix(10, 13.6, k), .3, mix(3, 3.7, k) + 1.5 * sin(PI * clamp((t - 4.0) / 1.3)), 0);
		};
	},
	async king() {
		const leaves = circle(), a = await add('king'), p = await add('player'), glow = new T.PointLight(0xffa030, 5, 12), b = bits(80, [0xffb040, 0xe06a1a, 0x8a5a2a, 0xefd070]), roll = []; scene.add(glow);
		const pm = gourd(); for (let i = 0; i < 5; i++) { const g = new T.Mesh(new T.BoxGeometry(.9, .8, .9), pm); g.castShadow = true; scene.add(g); roll.push(g); }
		step = t => {
			a.reset(); p.reset(); const pour = hold(t, 1.9, 2.4, 3.5, 3.9), up = hold(t, 4.0, 4.6, 4.75, 4.95), hit = hold(t, 4.8, 4.98, 5.6, 6.1), laugh = hold(t, 6.0, 6.3, 6.9, 7.2), walk = 1 - ease(t, 1.5, 1.9), z = -4 + 1.5 * Math.min(t, 1.7);
			a.at(.3, 0, z, S - .12); M.king(a, t, { walk, pour, up, hit, laugh }); glow.position.set(-.3, 5.6, z + 1.6);
			roll.forEach((g, i) => { const u = t - 2.35 - i * .22, an = -1.1 + i * .38; g.visible = u > 0 && u < 2.6; const d = 1.2 + u * 3.6; g.position.set(1.6 + sin(an) * d, Math.max(.4, 2.4 - 6 * u * u, .4 + Math.abs(sin(u * 7)) * .9 * (1 - u / 2.6)), z + 1.4 + cos(an) * d); g.rotation.set(u * 7, an, 0); });
			ring(b, -1.7, z + 4.2, clamp((t - 4.95) / .8), 8); p.at(-1.2 + 2.6 * ease(t, 4.2, 4.9), 0, 4.4, -.3); run(p, t, hold(t, 4.1, 4.3, 4.8, 5)); leaves(t); const k = ease(t, 1.4, 2.8); look(mix(-3.4, -3.2, k), mix(2.3, 2.7, k), mix(8.6, 11.6, k), .2, 3.3, 0);
		};
	},
	async horn() {
		const leaves = circle(), a = await add('horn'), p = await add('player'), glow = new T.PointLight(0xff7a1e, 10, 14); scene.add(glow); const pm = gourd(), b = bits(80, [0xffb040, 0xe06a1a, 0xefd070]), balls = [0, 1, 2].map(() => { const g = new T.Mesh(new T.BoxGeometry(1, .9, 1), pm); g.castShadow = true; scene.add(g); return g; });
		step = t => {
			a.reset(); p.reset(); const suck = hold(t, 1.9, 2.4, 4.2, 4.5), spit = [4.8, 5.4, 6.0].reduce((s, q) => s + hold(t, q - .2, q, q + .05, q + .35), 0), walk = 1 - ease(t, 1.4, 1.8), z = -4.5 + 1.4 * Math.min(t, 1.6);
			a.at(.6, 0, z, S + .42); M.horn(a, t, { walk, suck, spit }); glow.position.set(-.6, 2.6, z + 2.2); glow.intensity = 4 + 9 * suck + 9 * spit; a.mat.emissiveIntensity = .7 + .4 * suck + .4 * spit; leaves(t, suck, [0, 2.3, z + .5]);
			balls.forEach((g, i) => { const u = (t - 4.8 - i * .6) / .8; g.visible = u > 0 && u < 1; g.position.set(-.6 + (-3 + i * 2.4) * u, 2.4 + 3 * u * (1 - u) - 2 * u, z + 2 + 7 * u); g.rotation.set(u * 9, i, 0); if (u >= 1 && u < 2) ring(b, g.position.x, g.position.z, u - 1, 3); });
			if (t < 5.6) ring(b, 0, 0, 0, 1); p.at(-1.6 + .35 * suck, 0, 5.2 - 1.5 * ease(t, 2, 4.2) + 1 * ease(t, 4.4, 5), -.3 + PI * hold(t, 1.9, 2.1, 4.3, 4.5)); run(p, t, hold(t, 1.9, 2.1, 4.6, 5)); const k = ease(t, 1.4, 2.8); look(mix(-4.6, -4.8, k), mix(2.6, 3.0, k), mix(9.2, 10.8, k), .3, 2.6, 0);
		};
	},
	async old() {
		const leaves = circle(), a = await add('hollow_reaper'), p = await add('player'); a.p.left_arm.rotation.x -= .2; step = t => { a.at(.3, .5, -1, S + .35); p.at(-1.6, 0, 4.2, -.35); leaves(t); look(-3.4, 2.8, 11.8, .3, 3.2, 0); };
	},
};
window.shot = name => shots[name]();
window.frame = t => { step(t); gl.render(scene, cam); };
window.ready = true;
