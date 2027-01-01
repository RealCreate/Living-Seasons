// Small scenes to look at the animals without the game. window.shot(name) builds one, window.frame(t) draws it.
import * as T from 'three';
import { Animal, PI, sin, cos, frac, clamp, mix, ease, hold, texture } from './animal.js';
import * as M from './moves.js';
import * as V from './warm.js';
import * as B from './woods.js';
import * as F from './farm.js';

const W = innerWidth, H = innerHeight;
const gl = new T.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true }); gl.setSize(W, H); gl.shadowMap.enabled = true; gl.shadowMap.type = T.PCFShadowMap; document.body.prepend(gl.domElement);
let scene, cam, step, sun, herd = [];
const rand = s => () => { s = s * 1664525 + 1013904223 >>> 0; return s / 4294967296; };
const cap = document.getElementById('cap');

const LOOK = {
	spring: { sky: [0x7fb8ea, 0xd9ecf6], grass: ['#6fae45', '#7aba4d', '#86c557', '#66a33f'], leaf: ['#6fb04a', '#83c25a', '#f3b6d0', '#f9cfe0'], sun: 0xfff0d8, k: 2.5 },
	summer: { sky: [0x5ea6e6, 0xcfe6f5], grass: ['#5f9a3a', '#69a641', '#74b149', '#578f34'], leaf: ['#3f7a2c', '#4a8a34', '#56983d', '#38702a'], sun: 0xfff2d6, k: 2.7 },
	fall: { sky: [0x8db0cc, 0xf3dcc0], grass: ['#8f8a3e', '#9a9445', '#a58f3f', '#857f38'], leaf: ['#c9571f', '#d97a26', '#e0a232', '#b0421c'], sun: 0xffdcae, k: 2.5 },
	winter: { sky: [0x9fb7cc, 0xe6eef4], grass: ['#eef3f7', '#f7fafc', '#e6edf3', '#ffffff'], leaf: ['#e9f0f5', '#f8fbfd', '#40603f', '#dfe9f0'], sun: 0xfff1e0, k: 2.0 },
	savanna: { sky: [0x6fb1e6, 0xf3e3c2], grass: ['#b8a24e', '#c3ad58', '#ad9746', '#cbb662'], leaf: ['#7d8f3a', '#8a9c44', '#718333', '#97a84e'], sun: 0xffecc8, k: 2.7 },
	jungle: { sky: [0x6bb4e8, 0xd5f0dc], grass: ['#4fa62f', '#58b136', '#62bb3f', '#489a2a'], leaf: ['#2f8a24', '#38962b', '#2a7c20', '#43a234'], sun: 0xfff4da, k: 2.6 },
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
	const L = LOOK[season]; herd = []; scene = new T.Scene(); cam = new T.PerspectiveCamera(o.fov || 34, W / H, .05, 300); cap.innerHTML = ''; document.querySelectorAll('.tag').forEach(e => e.remove());
	const c = document.createElement('canvas'); c.width = 2; c.height = 256; const g = c.getContext('2d'), gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, '#' + L.sky[0].toString(16).padStart(6, 0)); gr.addColorStop(.75, '#' + L.sky[1].toString(16).padStart(6, 0)); g.fillStyle = gr; g.fillRect(0, 0, 2, 256);
	scene.background = new T.CanvasTexture(c); scene.background.colorSpace = T.SRGBColorSpace; scene.fog = new T.Fog(L.sky[1], o.fog?.[0] || 22, o.fog?.[1] || 75);
	scene.add(new T.HemisphereLight(0xdfeeff, season === 'winter' ? 0xcfd8e2 : 0x8a7a5a, 1.75));
	sun = new T.DirectionalLight(L.sun, L.k); sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); const s = sun.shadow.camera, q = o.shadow || 9; s.left = s.bottom = -q; s.right = s.top = q; s.near = 1; s.far = 80; sun.shadow.bias = -.0006; sun.shadow.normalBias = .012; scene.add(sun, sun.target);
	mats = { grass: lam(tile(L.grass, 5)), dirt: lam(tile(['#79553a', '#866043', '#6d4b33', '#8f6a4b'], 9)), bark: lam(tile(['#5a4530', '#665038', '#4e3b28'], 3)), leaf: lam(tile(L.leaf, 4, .16), { alphaTest: .5, side: T.DoubleSide }), blade: lam(tile([], 1, 1, (c, r) => { for (let i = 0; i < 7; i++) { const x = 1 + i * 2, h = 4 + r() * 9; c.fillStyle = L.grass[i % 4]; c.fillRect(x + (i % 2), 16 - h, 1, h); } }), { alphaTest: .5, side: T.DoubleSide }),
		water: new T.MeshLambertMaterial({ color: 0x3f76c4, transparent: true, opacity: .55, depthWrite: false }), ice: lam(tile(['#a9c8f0', '#b4d0f4', '#9fc0ea', '#bcd7f7'], 17)), snow: lam(tile(['#eef3f7', '#f7fafc', '#e6edf3', '#ffffff'], 5)),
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
const look = (x, y, z, tx, ty, tz) => { cam.position.set(x, y, z); cam.lookAt(tx, ty, tz); sun.target.position.set(tx, ty, tz); sun.position.set(tx + 9, ty + 17, tz + 11); };
const say = (a, b) => { cap.innerHTML = `${a}<small>${b}</small>`; };
const tag = (text, x, y) => { const e = document.createElement('div'); e.className = 'tag'; e.textContent = text; e.style.left = x * W + 'px'; e.style.top = y * H + 'px'; document.body.append(e); };
const add = async (...k) => { const a = await Animal.load(...k); scene.add(a.root); herd.push(a); return a; };
const E = -PI / 2; // walks towards high x
function puffs(n, color, size) { const m = new T.MeshBasicMaterial({ color, transparent: true, opacity: .55, depthWrite: false }); return Array.from({ length: n }, () => { const p = new T.Mesh(new T.BoxGeometry(size, size, size), m); p.visible = false; scene.add(p); return p; }); }

/** A flat-topped tree of the savanna. */
function acacia(x, z, h) { for (let i = 0; i < h; i++) block(x + Math.max(0, i - h + 3) * .7, i, z, 1, 1, 1, mats.bark); const q = x + 1.4; block(q - 3, h, z - 3, 7, 1, 7, mats.leaf); block(q - 2, h + 1, z - 2, 5, 1, 5, mats.leaf); }
/** Dry grass and a few acacias. */
function plains(o = {}) { world('savanna', { ...o, trees: 0, tufts: 330, fog: o.far ? [30, 95] : [20, 70], shadow: o.far ? 15 : 9 }); const r = rand(o.seed || 3); for (let i = 0; i < (o.trees ?? 18); i++) acacia(Math.floor(r() * 90 - 45), -9 - Math.floor(r() * 36), 4 + Math.floor(r() * 3)); }

/** A river along x: a bank in front, one behind with trees and reeds, and water between them. */
function river(season, o = {}) {
	world(season, { ...o, air: true }); const r = rand(o.seed || 5), z0 = o.back ?? -7, z1 = o.near ?? 1.5; scene.fog.near = 18;
	block(-40, -1, z1, 80, 1, 14, mats.grass); block(-60, -1, z0 - 46, 120, 1, 46, mats.grass); block(-60, -2.4, z0, 120, 1, z1 - z0, lam(tile(['#8a7b55', '#94855e', '#7f714d', '#9d8f68'], 8)), false); block(-60, -2, z0 - .01, 120, 1.9, .02, mats.dirt, false);
	const w = block(-60, -1.4, z0, 120, 1.28, z1 - z0, mats.water, false); w.receiveShadow = false;
	for (let i = 0; i < 46; i++) { const a = r() * 60 - 30, z = z0 - 3 - r() * 26, x = Math.round(a), h = 4 + Math.floor(r() * 3), q = Math.round(z); block(x, 0, q, 1, h, 1, mats.bark); block(x - 2, h - 2, q - 2, 5, 2, 5, mats.leaf); block(x - 1, h, q - 1, 3, 2, 3, mats.leaf); }
	for (let i = 0; i < (o.reeds ?? 70); i++) { const x = r() * 44 - 22, z = z0 + .3 + r() * .8; for (const b of [PI / 4, -PI / 4]) { const m = new T.Mesh(new T.PlaneGeometry(.8, 1.7), mats.blade); m.position.set(x, .35, z); m.rotation.y = b; scene.add(m); } }
	for (let i = 0; i < 90; i++) { const x = Math.floor(r() * 50 - 25) + .5, z = z0 - .5 - Math.floor(r() * 9); for (const b of [PI / 4, -PI / 4]) { const m = new T.Mesh(new T.PlaneGeometry(1, .8), mats.blade); m.position.set(x, .4, z); m.rotation.y = b; scene.add(m); } }
}
/** Rings on the water. */
function rings(n) { const m = new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: .35, depthWrite: false }), l = Array.from({ length: n }, () => { const g = new T.Group(); for (const [x, z, w, d] of [[0, -1, 2, .1], [0, 1, 2, .1], [-1, 0, .1, 2], [1, 0, .1, 2]]) { const q = new T.Mesh(new T.BoxGeometry(w, .01, d), m); q.position.set(x, 0, z); g.add(q); } g.visible = false; scene.add(g); return g; }); return (i, x, z, size) => { const g = l[i % n]; g.visible = size > 0; g.position.set(x, -.1, z); g.scale.set(size, 1, size); }; }
/** Under water, with sand, rocks and kelp below and rays of light. o.dark: 1 deep, 2 night. */
function deep(o = {}) {
	const c = [0x2f7fa8, 0x1b5378, 0x0c2440][o.dark || 0]; world('summer', { air: true, fov: o.fov, fog: o.fog, shadow: o.far ? 16 : 9 }); scene.background = new T.Color(c); scene.fog.color.set(c);
	scene.traverse(l => { if (l.isHemisphereLight) l.groundColor.set(0x5f8fa8); if (l.isLight) l.intensity *= [.95, .7, .35][o.dark || 0]; }); const y = o.floor, r = rand(o.seed || 3), sand = lam(tile(['#c9b98a', '#d3c496', '#bfae7e', '#dccfa4'], 8)), kelp = lam(tile(['#3f7b3a', '#4a8a44', '#356b33'], 3, .45), { alphaTest: .5, side: T.DoubleSide });
	block(-70, y - 2, -50, 140, 1, 70, sand, false); const reef = [0xd9577e, 0xe8a33a, 0x8d5bc4, 0x3aa6a0].map(k => lam(tile(['#' + k.toString(16).padStart(6, 0), '#' + new T.Color(k).multiplyScalar(.8).getHexString()], 4)));
	for (let i = 0; i < (o.sand ? 26 : 130); i++) { const x = Math.floor(r() * 60 - 28), z = -Math.floor(r() * 26) - (o.sand ? 3 : 1), h = 1 + Math.floor(r() * (o.far ? 6 : 3)), m = r(); if (m < .5) for (let k = 0; k < h + 1; k++) for (const b of [PI / 4, -PI / 4]) { const q = new T.Mesh(new T.PlaneGeometry(1, 1), kelp); q.position.set(x + .5, y - .5 + k, z + .5); q.rotation.y = b; scene.add(q); } else block(x, y - 1, z, 1 + Math.floor(r() * 3), m < .75 ? 1 + Math.floor(r() * 2) : 1, 1 + Math.floor(r() * 2), m < .75 ? mats.stone : reef[Math.floor(r() * 4)]); }
	if (o.grass) for (let i = 0; i < 46; i++) for (const b of [PI / 4, -PI / 4]) { const q = new T.Mesh(new T.PlaneGeometry(.9, .9), mats.blade), x = r() * 5 - 2.5, z = r() * 2.6 - 2; q.position.set(x, y - .55, z); q.rotation.y = b; scene.add(q); }
	if (!o.dark) { const m = new T.MeshBasicMaterial({ color: 0xcfefff, transparent: true, opacity: .05, depthWrite: false, side: T.DoubleSide, fog: false }); for (let i = 0; i < 9; i++) { const q = new T.Mesh(new T.PlaneGeometry(1 + r() * 2.4, 46), m); q.position.set(r() * 44 - 20, 6, -7 - r() * 9); q.rotation.z = .32; scene.add(q); } }
}
/** The open sea, seen from above the water. */
function open(o = {}) {
	world(o.season || 'summer', { air: true, fov: o.fov, fog: [50, 190], shadow: 15 }); const r = rand(o.seed || 3), m = lam(tile(['#2f66b0', '#3670bb', '#2b5fa6', '#3d79c4'], 6), { transparent: true, opacity: .86 }); const w = block(-160, -1.12, -160, 320, 1, 190, m, false); w.renderOrder = 2;
	for (let i = 0; i < 14; i++) block(Math.floor(r() * 170 - 85), 13 + Math.floor(r() * 3) * 2, -60 - Math.floor(r() * 50), 9 + Math.floor(r() * 16), 2, 6 + Math.floor(r() * 9), new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: .75 }), false);
}
const bubbles = (p, t, speed, from) => p.forEach((m, i) => { const s = frac(t * .35 + i * .137), [x, y, z] = from[i % from.length]; m.visible = true; m.position.set(x - speed * s / .35 + .3 * sin(i * 7), y + s * 2.2, z + .5 * sin(i * 9)); m.scale.setScalar(.3 + .9 * (1 - s)); m.material.opacity = .5; });
/** Drops that fly up where something breaks the water: [time, x, z, how much]. */
function splash(n, width, seed) { const r = rand(seed), m = new T.MeshBasicMaterial({ color: 0xe8f5ff }), l = Array.from({ length: n * 2 }, () => { const q = new T.Mesh(new T.BoxGeometry(.16, .16, .16), m); q.visible = false; scene.add(q); return [q, r() * 2 - 1, r(), r() * 2 - 1, r() * .3]; }); return (t, at) => { const k = Math.floor(l.length / at.length); l.forEach(([q, x, y, z, d], i) => { const h = at[Math.min(at.length - 1, Math.floor(i / k))], s = t - h[0] - d; q.visible = s > 0; if (s > 0) { q.position.set(h[1] + x * (.6 + s * 1.6) * h[3], -.12 + (3 + 7 * y) * Math.sqrt(h[3]) * s - 6 * s * s, h[2] + z * (.5 + s * 1.5) * h[3]); q.visible = q.position.y > -.2; } }); }; }
/** A school of small fish, which are only boxes. */
async function fish(n) { const m = [0xc9d6dc, 0xe5a04a, 0x8fb3c8].map(c => new T.MeshLambertMaterial({ color: c })), r = rand(8), l = Array.from({ length: n }, (_, i) => { const g = new T.Group(), b = new T.Mesh(new T.BoxGeometry(.3, .14, .07), m[i % 3]), q = new T.Mesh(new T.BoxGeometry(.1, .12, .03), m[i % 3]); q.position.x = -.2; g.add(b, q); scene.add(g); return [g, r() * 4 - 2, r() * 1.6 - .8, r() * 2.4 - 1.2, r() * 6, q]; }); return (t, x, y, z) => l.forEach(([g, a, b, c, o, q]) => { g.position.set(x + a + .3 * sin(t * 1.3 + o), y + b + .15 * sin(t * 2 + o), z + c); q.rotation.y = .7 * sin(t * 14 + o); }); }
const W0 = -.12; // the level of the water
const shots = {
	async croc() {
		river('summer', { seed: 5, near: -1.6, back: -8, fov: 30 }); const a = await add('crocodile'), b = await add('crocodile', '_dark'), c = await add('crocodile_young'), d = await add('crocodile_young'); say('Crocodile', 'lies in the sun with its mouth open, and walks high on its legs');
		step = t => { const x = -3 + t * .8; a.at(x, 0, .5, E - .12); M.crocWalk(a, t); M.crocLie(b, t, { gape: hold(t, .6, 1.6, 7, 8) }); b.at(2.3, 0, -1.1, E - .5); M.crocWalk(c, t * 2, .4); c.at(x - .4, 0, 1.5, E - .1); M.crocWalk(d, t * 2 + .6, .4); d.at(x - 1.4, 0, 1.2, E - .15); look(.4, 2.1, 9.2, -.1, .35, 0); };
	},
	async croc_hunt() {
		river('summer', { seed: 9, near: .6, back: -8, fov: 30 }); const a = await add('crocodile'), g = rings(4); say('Crocodile', 'only its eyes show, until it leaps');
		const drops = Array.from({ length: 50 }, () => { const m = new T.Mesh(new T.BoxGeometry(.07, .07, .07), new T.MeshBasicMaterial({ color: 0xd8ecff })); scene.add(m); return m; }), r = rand(3), v = drops.map(() => [r() * 2 - 1, 1 + r() * 2.6, r() * 2 - 1, r()]);
		step = t => { const go = 2.6, u = clamp((t - go) / 1.3), x = -2.9 + Math.min(t, go) * .7; if (t < go) { M.crocSwim(a, t, .45); a.at(x, -.52, -1, E); } else { M.crocSnap(a, t, u); const l = ease(u, .08, .42), b = ease(u, .7, 1); a.at(x + 2.0 * l - .5 * b, -.45 + .5 * sin(PI * clamp(u * 1.1)) * (1 - b), -1 + .5 * l, E - .35 * l); }
			for (let i = 0; i < 4; i++) { const s = frac(t * .6 + i / 4); g(i, x + 1.6 - s * 1.1, -1, t < go ? .15 + s * .5 : 0); } drops.forEach((m, i) => { const s = t - go - .16 - v[i][3] * .15; m.visible = s > 0 && s < 1; m.position.set(x + 1.2 + v[i][0] * s * 1.4 + s, W0 + v[i][1] * s * 1.3 - 4.9 * s * s, -.9 + v[i][2] * s * 1.3); m.visible &&= m.position.y > W0 - .05; }); look(.9, 1.5, 7, .2, .2, -.5); };
	},
	async otter() {
		river('spring', { seed: 7, near: -1.4, back: -8, fov: 26 }); const a = await add('otter'), b = await add('otter', '_silver'), c = await add('otter', '_pup'); c.root.scale.setScalar(.6); say('Otter', 'bounds along the bank and stands up to look around');
		step = t => { const stop = 1.9, x = (Math.min(t, stop) - stop) * 3.4; a.at(.2 + x, 0, 0, E - .5 * ease(t, stop, stop + .3)); t < stop ? M.otterRun(a, t) : M.otterStand(a, t, { up: hold(t, 2.3, 2.8, 5, 5.5) }); M.otterStand(b, t, { fish: true }); b.at(1.5, 0, -.5, E - 1.1); const y = -.9 + (Math.min(t, 2.6) - 2.6) * 2.2; c.at(y, 0, .45, E - .3 * ease(t, 2.6, 2.8)); t < 2.6 ? M.otterRun(c, t * 1.5, 2.2 / .9) : M.otterStand(c, t, { up: hold(t, 3, 3.4, 5.4, 5.8) }); look(.7, .95, 5, .15 + x * .25, .42, 0); };
	},
	async otter_float() {
		river('summer', { seed: 11, near: 2.5, back: -6, fov: 24 }); const a = await add('otter'), b = await add('otter', '_dark'), g = rings(6); say('Otter', 'eats its fish while it floats on its back');
		step = t => { M.otterFloat(a, t, { fish: true, eat: hold(t, .5, .9, 3, 3.4) }); a.at(-.1 + .1 * t, -.38 + .02 * sin(t * 1.3), 0, E - .6 + .05 * t); M.otterSwim(b, t, .7, 0); b.at(-3 + t * 1.1, -.43, -1.5, E); for (let i = 0; i < 6; i++) { const s = frac(t * .5 + i / 3); i < 3 ? g(i, .1 * t, 0, .35 + s * .5) : g(i, -2.7 + t * 1.1 - s, -1.5, .1 + s * .4); } look(.5, 1.5, 4.3, .05, 0, -.3); };
	},
	async beaver() {
		river('fall', { seed: 13, near: -1.5, back: -8, fov: 26 }); block(.9, 0, -1.3, 1, 5, 1, mats.bark); block(-1, 4, -3.2, 5, 2, 5, mats.leaf); const a = await add('beaver'), b = await add('beaver', '_dark'); say('Beaver', 'gnaws at trees and carries sticks to its dam'); const p = puffs(14, 0xe8d3a0, .05);
		step = t => { M.beaverStand(a, t, { gnaw: hold(t, .2, .8, 5, 5.6) }); a.at(-.02, 0, -.85, E); const x = -3.2 + t * .7; b.at(x, 0, .8, E - .1); M.beaverWalk(b, t, .7, true); p.forEach((q, i) => { const s = frac(t * 1.3 + i * .137); q.visible = t > .9 && t < 5; q.position.set(.8 - .5 * s * Math.abs(sin(i * 5)), .66 + .3 * s - 1 * s * s, -.8 + .8 * s * cos(i * 3)); }); look(.1, 1.3, 5.6, 0, .5, -.3); };
	},
	async eagles() {
		world('fall', { seed: 41, fov: 30, trees: 44, fog: [24, 90], free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -12 }); block(.6, 0, -1.3, 2, 1, 2, mats.stone); block(1, 1, -1, 1.2, .6, 1.2, mats.stone); block(-1, 0, -2.4, 2, .7, 1.6, mats.stone); block(-14, 0, -34, 30, 9, 9, mats.stone); block(-8, 9, -32, 16, 6, 6, mats.stone); block(-4, 15, -31, 8, 2, 5, mats.snow); block(4, 0, -38, 26, 13, 8, mats.stone); block(10, 13, -37, 12, 3, 6, mats.snow);
		const a = await add('eagle', '_bald'), b = await add('eagle'), c = await add('eagle', '_sea'); say('Eagle', 'circles over the mountains without a beat of its wings, and calls');
		step = t => { B.eagleSit(a, t, { call: hold(t, 1, 1.4, 3.2, 3.6) }); a.at(1.6, 1.6, -.4, E - .6); const w = -.5 + t * .42; b.at(-.6 + 4.6 * sin(w), 3.0, -5 - 3.4 * cos(w), E + PI - w + PI); b.root.rotation.y = -w - PI / 2 - .0; B.eagleFly(b, t, { beat: hold(t, 4, 4.3, 5.4, 5.8), bank: -.3 }); const v = 2.2 + t * .3; c.at(-1 + 7 * sin(v), 5.2, -14 - 5 * cos(v), 0); c.root.rotation.y = -v - PI / 2; B.eagleFly(c, t + 3, { beat: 0, bank: -.25 }); look(.2, 1.9, 7.4, .2, 2.15, -1); };
	},
	async eagle_hunt() {
		river('fall', { seed: 43, near: 4, back: -9, fov: 32 }); const a = await add('eagle', '_bald'), g = rings(3), d = splash(40, 1, 4); say('Eagle', 'takes a fish out of the water and never stops flying');
		step = t => { const T0 = 2.1, x = -7.5 + t * 3.6, u = t - T0, y = u < 0 ? .02 + 2.3 * ease(-u / T0 * 1.1) : .02 + 2.4 * ease(u / 2.4), dv = hold(t, .2, .8, 1.2, 1.75), gr = hold(t, 1.45, 1.95, 2.15, 2.6); a.at(x, y - .1, -.6, E); B.eagleFly(a, t, { beat: t > 2.1 ? 1 : 0, dive: dv, grab: gr, fish: t > T0, climb: hold(t, 2.2, 2.7, 3.8, 4.4) * .35 }); a.p.fish.visible = t > T0; const sx = -7.5 + T0 * 3.6; g(0, sx + .3, -.6, t > T0 ? clamp(t - T0, 0, 1.1) * (t < T0 + 1.3 ? 1 : 0) : 0); d(t, [[T0, sx + .2, -.6, .35]]); look(x * .55 + .8, 1.6, 8.6, x * .8 - .1, 1.45, -.6); };
	},
	async pecker() {
		world('spring', { seed: 45, fov: 20, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -7 }); block(.1, 0, -.5, 1, 6, 1, mats.bark); block(-1.9, 4, -2.5, 5, 2, 5, mats.leaf); const a = await add('woodpecker'), b = await add('woodpecker', '_pileated'), p = puffs(12, 0xd9b98a, .03); say('Woodpecker', 'hammers on the trunk, and the whole wood hears it');
		step = t => { const hop = (k) => hold(t, k, k + .1, k + .12, k + .26), up = .32 * (ease(t, 2.1, 2.3) + ease(t, 2.5, 2.7)), d = Math.max(hold(t, .5, .6, 1.4, 1.5), hold(t, 3.2, 3.3, 4.2, 4.3)); B.peckerCling(a, t, { drum: d, hop: Math.max(hop(2.1), hop(2.5)) }); a.at(-.1, .85 + up, 0, E); p.forEach((q, i) => { const s = frac(t * 1.9 + i * .137); q.visible = d > .6; q.position.set(.05 - .25 * s * Math.abs(sin(i * 5)), 1.3 + up + .15 * s - .8 * s * s, .05 + .3 * s * cos(i * 3)); });
			const u = clamp((t - 1.2) / 1.7), x = mix(-3.2, .6, u), z = mix(1.4, .72, u), y = mix(1.6, 1.3, u) + .22 * sin(u * 9); if (u < 1) { B.peckerFly(b, t, { land: ease(u, .8, 1) }); b.at(x, y, z, E); b.root.rotation.y = mix(E, 0, ease(u, .75, 1)); } else { B.peckerCling(b, t, { drum: hold(t, 4.5, 4.6, 5.6, 5.7) }); b.at(.6, 1.3, .72, 0); } look(-1.7, 1.7 + up * .9, 3.9, -.15, 1.2 + up * .9, 0); };
	},
	async badgers() {
		world('dusk', { seed: 47, fov: 24, trees: 50, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -8 }); const a = await add('badger'), b = await add('badger', '_honey'), c = await add('badger_cub'), d = await add('badger_cub'), e = puffs(30, 0x6d4b33, .07); e[0].material.opacity = 1; block(.35, 0, -1.1, 1.3, .12, 1, mats.dirt); say('Badger', 'comes out in the evening, and digs as fast as it walks');
		step = t => { B.badgerDig(a, t, hold(t, .2, .7, 9, 9.5)); a.at(.45, 0, -.55, E - .25); const x = -3.4 + t * .75; B.badgerWalk(b, t); b.at(x, 0, 1, E - .08); B.badgerWalk(c, t * 1.7, .75 / 1.7); c.at(x - 1.3, 0, .8, E - .08); B.badgerWalk(d, t * 1.7 + .4, .75 / 1.7); d.at(x - 2, 0, 1.25, E - .08); e.forEach((q, i) => { const s = frac(t * 1.7 + i * .137); q.visible = t > .7; q.position.set(1.02 + .22 * s * sin(i * 7), .03 + .5 * s - .55 * s * s, -.55 + (i % 2 ? 1 : -1) * (.16 + .4 * s) + .1 * sin(i * 5)); q.visible &&= q.position.y > 0; }); look(.2, 1.15, 5.9, -.1, .45, 0); };
	},
	async raccoons() {
		river('summer', { seed: 49, near: -.5, back: -7, fov: 24 }); const a = await add('raccoon'), b = await add('raccoon', '_dark'), c = await add('raccoon', '_red'), g = rings(4); say('Raccoon', 'washes its food, and stands up to see who is there');
		step = t => { const k = hold(t, .2, .6, 9, 9.5); B.raccoonSit(a, t, t < 3.4 ? { wash: k } : { eat: 1 }); if (t > 3 && t < 3.9) { const u = ease(t, 3, 3.9); B.raccoonSit(a, t, { wash: 1 - u, eat: u }); } a.at(.05, 0, -.08, -.95); for (let i = 0; i < 3; i++) { const s = frac(t * .9 + i / 3); g(i, .45, -.75, t < 3.4 ? .1 + s * .35 : 0); } const x = -3 + Math.min(t, 2.2) * .9; t < 2.2 ? B.raccoonWalk(b, t) : B.raccoonStand(b, t, { up: hold(t, 2.5, 3.1, 5.4, 6) }); b.at(x, 0, .5, E - .1 - .5 * ease(t, 2.2, 2.5)); t < 1.6 ? B.raccoonWalk(c, t * 1.05 + .3, .95) : B.raccoonStand(c, t, { up: hold(t, 3.6, 4.2, 9, 9.5) }); c.at(3 - Math.min(t, 1.6) * .95, 0, .35, -E + .1); look(1.1, 1.25, 5.2, -.2, .45, 0); };
	},
	async lynx() {
		world('winter', { seed: 51, fov: 26, trees: 46, tufts: 20, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -9 }); const a = await add('lynx'), h = await add('arctic_hare', '_winter'), e = puffs(26, 0xffffff, .09); e[0].material.opacity = .9; say('Lynx', 'creeps through the snow, and leaps high');
		step = t => { const T0 = 2.7, u = clamp((t - T0) / 1.15), x = -2.6 + Math.min(t, T0) * .55; if (t < T0) { B.lynxWalk(a, t * .55, 1, { stalk: ease(t, 0, .5) }); a.at(x, 0, 0, E - .15); } else if (u < 1) { B.lynxPounce(a, t, u); a.at(x + 2.5 * ease(u, .22, .84), 0, .1 * u, E - .15); } else { B.lynxSit(a, t, { k: ease(t, T0 + 1.15, T0 + 1.7), yawn: hold(t, 5.1, 5.6, 6.3, 6.7) }); a.at(x + 2.5, 0, .1, E - .15 - .5 * ease(t, 3.9, 4.4)); }
			const r = t - 3.05; if (r < 0) M.hareSit(h, t, {}); else M.hareRun(h, r, 7); h.at(1.6 + Math.max(0, r) * 7, 0, -.35, E); e.forEach((q, i) => { const s = (t - 3.62) * 1.5 - (i % 5) * .04; q.visible = s > 0 && s < 1; q.position.set(x + 3.1 + s * sin(i * 7) * .7, .1 + (1.2 + .6 * sin(i * 3)) * s - 1.9 * s * s, .1 + s * cos(i * 5) * .7); }); look(.9, 1.35, 6.9, .1, .65, 0); };
	},
	async lynx_family() {
		world('fall', { seed: 53, fov: 22, trees: 46, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -8 }); const a = await add('lynx', '_gray'), b = await add('lynx_kitten', '_gray'), c = await add('lynx_kitten', '_gray'); block(-.4, 0, -1.3, 2.4, .8, 1.2, mats.stone); say('Lynx', 'a mother washes, and her kittens play');
		step = t => { B.lynxSit(a, t, { wash: hold(t, .6, 1, 3.4, 3.9), yawn: hold(t, 4.2, 4.7, 5.4, 5.8) }); a.at(.75, .8, -.75, E - .9); const u = frac(t / 1.9), x = -1.5 + .95 * ease(u, .25, .8); B.lynxPounce(b, t, u); b.at(-1.25 + .75 * ease(u, .22, .84) - .75 * 0, 0, .55, E - .1); if (t > 1.9) { B.lynxSit(b, t); b.at(-.5, 0, .55, E - .4); } t < 1.2 ? B.lynxSit(c, t) : B.lynxRun(c, t * 1, 3.4 / 1); c.at(t < 1.2 ? .1 : .1 + (t - 1.2) * 1.9, 0, .6 + .35 * ease(t, 1.2, 1.8), E); look(.3, 1.3, 6.2, .15, .85, 0); };
	},
	async boars() {
		world('fall', { seed: 55, fov: 26, trees: 54, free: (x, z, m) => Math.abs(z) < 2.4 + m || z > 0 || m > 1 && z > -9 }); const a = await add('boar'), b = await add('boar_sow'), l = []; for (let i = 0; i < 5; i++) l.push(await add('boarlet')); const e = puffs(14, 0x6d4b33, .08); e[0].material.opacity = 1; say('Wild boar', 'ploughs up the ground with its snout, and the young ones follow their mother');
		step = t => { B.boarRoot(a, t, hold(t, .1, .5, 9, 9.5)); a.at(1.9, 0, -1.3, E - .5); e.forEach((q, i) => { const s = frac(t / 1.25 - .42 + i * .01) * 1.25; q.visible = s < .5; q.position.set(2.95 + .6 * s * sin(i * 7), .1 + 2.2 * s - 5 * s * s, -.6 + .5 * s * cos(i * 4)); q.visible &&= q.position.y > 0; }); const x = -2.9 + t * .95; B.boarWalk(b, t, .95); b.at(x, 0, .6, E - .05); l.forEach((q, i) => { const f = 2, d = 1.15 + i * .42; B.boarWalk(q, t * f + i * .31, .95 / f); q.at(x - d + .06 * sin(t * 2 + i), 0, .6 + (i % 2 ? .22 : -.2), E - .05); }); look(.6, 1.5, 6.9, -.1, .55, 0); };
	},
	async boar_charge() {
		world('summer', { seed: 57, fov: 28, trees: 50, free: (x, z, m) => Math.abs(z) < 3 + m || z > 0 || m > 1 && z > -9 }); block(1.1, 0, -2.6, 2.6, .03, 1.7, lam(tile(['#4e3828', '#5a4230', '#453122'], 4))); const a = await add('boar', '_dark'), b = await add('boar_sow', '_spotted'), e = puffs(20, 0x9a8a6a, .12); say('Wild boar', 'rolls in the mud, and charges whoever comes too close to the young');
		step = t => { B.boarWallow(b, t, 1); b.at(2.3, 0, -1.8, E + .5); const go = 2.3, x = -2.2 + Math.max(0, t - go) * 5.2; t < go ? B.boarStand(a, t, { threat: hold(t, .2, .6, 2.1, 2.4) }) : B.boarRun(a, t - go, 5.2); a.at(x, 0, .5, E - .12); e.forEach((q, i) => { const s = frac(t * 1.6 + i * .137); q.visible = t > .5; q.position.set(x - .5 - s * (t < go ? .5 : 1.4), .08 + .4 * s, .5 + .35 * sin(i * 5)); q.material.opacity = .35; q.scale.setScalar(1 - s * .6); }); look(.9, 1.4, 6.8, .1, .6, 0); };
	},
	async river_swim() {
		world('summer', { air: true, fog: [6, 24], shadow: 8 }); scene.background = new T.Color(0x3f8a86); scene.fog.color.set(0x3f8a86); block(-40, -4, -30, 80, 1, 40, lam(tile(['#8a7b55', '#94855e', '#7f714d', '#9d8f68'], 8)), false); const r = rand(8); for (let i = 0; i < 60; i++) { const x = r() * 40 - 14, z = -r() * 9 - .5; block(Math.floor(x), -3, Math.floor(z), 1, 1 + Math.floor(r() * 3), 1, r() < .25 ? mats.stone : lam(tile(['#3f7b3a', '#4a8a44'], 3, .5), { alphaTest: .5, side: T.DoubleSide })); }
		const o = await add('otter'), q = await add('otter', '_silver'), b = await add('beaver'), c = await add('crocodile'); say('Under water', 'otters, beavers and crocodiles'); const p = puffs(50, 0xffffff, .04);
		step = t => { const x = t * 2.4; o.at(x + .9, .1 + .3 * sin(t * 1.4), .6, E); M.otterSwim(o, t, 1, .5 * cos(t * 1.4)); q.at(x - .7, -.5 + .3 * sin(t * 1.4 - .9), .2, E); M.otterSwim(q, t + .3, 1, .5 * cos(t * 1.4 - .9)); b.at(x - .2, -1.6, -.9, E); M.beaverSwim(b, t, 1, 0, true); c.at(x + 1.2, -2.2, -3.6, E); M.crocSwim(c, t, .8); p.forEach((m, i) => { const s = frac(t * .5 + i * .137), n = [[.9, .3, .6], [-.7, -.3, .2], [-.2, -1.2, -.9]][i % 3]; m.visible = true; m.position.set((t - s * 2) * 2.4 + n[0] + .4, n[1] + s * .9, n[2] + .1 * sin(i * 9)); m.scale.setScalar(1.2 * (1 - s)); }); look(x + 1.3, .1, 6, x + .1, -.6, 0); };
	},
	async ducks() {
		river('spring', { seed: 15, near: 2, back: -6, fov: 24 }); const g = rings(12), l = []; for (const [n, k, x, z, o] of [['duck', '', 0, -.7, 0], ['duck', '_hen', .9, .25, .4], ['duckling', '', .25, .35, .1], ['duckling', '', -.1, .2, .5], ['duckling', '', -.45, .4, .8], ['mandarin', '', -1.2, -.9, .6], ['duck', '_teal', -1.5, .35, .2]]) l.push([await add(n, k), k, x, z, o]); say('Ducks', 'mallard, mandarin and teal, and their ducklings');
		step = t => { l.forEach(([a, k, x, z, o], i) => { const sm = a.name === 'duckling', tip = i === 6 ? hold(t, .8, 1.4, 3.4, 4) : i === 2 ? hold(t, 3.4, 3.8, 4.6, 5) : 0, X = x - 1 + .42 * t * (i === 6 ? .3 : 1); M.duckSwim(a, t * (sm ? 1.3 : 1) + o, { skin: k, tip, preen: i === 5 ? hold(t, 1, 1.5, 3.2, 3.7) : 0, call: i === 1 ? hold(t, 2, 2.2, 3, 3.2) : 0, speed: .7 }); a.at(X, sm ? -.15 : -.21, z, E - .1); const s = frac(t * .5 + o); g(i, X - .1, z, (sm ? .5 : 1) * (.2 + s * .28)); }); look(.3, 1.15, 4.6, -.1, .05, -.1); };
	},
	async duck_fly() {
		river('fall', { seed: 17, near: 3, back: -8, fov: 30 }); const l = []; for (const [n, k, x, y, z] of [['duck', '', 0, 1.5, 0], ['duck', '_hen', -1.1, 1.3, -.7], ['duck', '_teal', -1.3, 1.75, .6], ['mandarin', '', -2.3, 1.5, -.2]]) l.push([await add(n, k), k, x, y, z]); say('Ducks', 'fast wings, and off they go');
		step = t => { const X = -4 + t * 7; l.forEach(([a, k, x, y, z], i) => { M.duckFly(a, t + i * .07, { skin: k }); a.at(X + x, y + .08 * sin(t * 3 + i), z, E); }); look(X + .6, 1.3, 6.4, X - .9, 1.45, 0); };
	},
	async swans() {
		river('spring', { seed: 19, near: 2.6, back: -7, fov: 26 }); const g = rings(10), l = []; for (const [n, k, x, z, o] of [['swan', '', .9, -.3, 0], ['swan', '', -1.6, -1.4, .7], ['cygnet', '', -.5, .2, .2], ['cygnet', '', -.95, -.1, .9], ['cygnet', '', -1.4, .25, .5], ['swan', '_black', 2.9, -2.4, .3]]) l.push([await add(n, k), x, z, o]); say('Swans', 'glide over the lake with their young');
		step = t => { l.forEach(([a, x, z, o], i) => { const sm = a.name === 'cygnet', X = x - .7 + .4 * t; M.swanSwim(a, t * (sm ? 1.6 : 1) + o, { proud: i === 0 ? hold(t, 2, 2.8, 5, 5.6) : 0, dip: i === 1 ? hold(t, 1, 1.7, 3.6, 4.3) : i === 3 ? hold(t, 2, 2.4, 3.4, 3.8) : 0, speed: .7 }); a.at(X, sm ? -.19 : -.27, z, E - .15); const s = frac(t * .4 + o); g(i, X - .1, z, (sm ? .4 : 1) * (.45 + s * .45)); }); look(.6, 1.7, 7, .1, .55, 0); };
	},
	async swan_fly() {
		river('winter', { seed: 21, near: 4, back: -8, fov: 32, reeds: 20 }); const a = await add('swan'), b = await add('swan', '_necked'); say('Swans', 'heavy wings that you can hear');
		step = t => { const X = -5 + t * 5; M.swanFly(a, t); a.at(X, 1.6, 0, E); M.swanFly(b, t + .2); b.at(X - 2.6, 1.9, -1.5, E); look(X + 1, 1.5, 8, X - .9, 1.75, 0); };
	},
	async heron() {
		river('summer', { seed: 23, near: .9, back: -6, fov: 26 }); const a = await add('heron'), b = await add('heron', '_egret'), g = rings(4); say('Heron', 'wades slowly, waits, and strikes');
		step = t => { const stop = 2.6, x = -1.5 + Math.min(t, stop) * .55; const s = t < 3.9 ? ease(t, 3.72, 3.86) : 1 - ease(t, 4.05, 4.6); t < stop ? M.heronWalk(a, t) : M.heronStand(a, t, { aim: hold(t, stop, 3.2, 4.1, 4.7), strike: s, fish: t > 3.95, gulp: hold(t, 4.7, 5.1, 6.4, 6.8) }); a.at(x, -.45, -.5, E - .25); M.heronStand(b, t, { one: 1 }); b.at(1.7, -.45, -2.1, E + .9); g(0, x - .05, -.45, .2 + .15 * frac(t)); g(1, x + .9, -.2, t > 3.85 ? clamp((t - 3.85) * .9, 0, .9) : 0); look(.5, 1.5, 6.6, .05, .75, -.3); };
	},
	async heron_fly() {
		river('fall', { seed: 25, near: 4, back: -8, fov: 32 }); const a = await add('heron'), b = await add('heron', '_purple'); say('Heron', 'flies with its neck pulled in');
		step = t => { const X = -4 + t * 3.6; M.heronFly(a, t); a.at(X, 1.4, 0, E); M.heronFly(b, t + .3); b.at(X - 2.3, 1.8, -1.4, E); look(X + 1, 1.7, 7, X - .8, 1.9, 0); };
	},
	async king() {
		river('summer', { seed: 27, near: 1.4, back: -5, fov: 20 }); block(-1.05, -1.4, -.1, .16, 2.4, .16, mats.bark, true); block(-1.05, .9, -.06, 1.1, .09, .09, mats.bark, true); const a = await add('kingfisher'), g = rings(2), d = puffs(24, 0xe6f4ff, .035); say('Kingfisher', 'dives from its branch and comes back with a fish');
		const P = [-.2, .99, -.02]; step = t => { const T0 = 1.5, T1 = 1.95, T2 = 2.25, T3 = 3.2; let x = P[0], y = P[1], yaw = E - .1; if (t < T0) { M.kingSit(a, t, { ready: ease(t, 1.1, 1.45) }); } else if (t < T1) { const u = (t - T0) / (T1 - T0); x += 1.05 * u; y += .18 * u - 1.45 * u * u; M.kingFly(a, t, { dive: .55 + .5 * u }); } else if (t < T2) { x += 1.1; y = -1; M.kingFly(a, t, { dive: 1 }); } else if (t < T3) { const u = (t - T2) / (T3 - T2), e = u * u * (3 - 2 * u); x += 1.15 - 1.15 * e; y = mix(-.3, P[1], ease(u, -.1, .9)) + .18 * sin(PI * u); yaw = E - .1 + PI * (1 - ease(u, .75, 1)) ; M.kingFly(a, t, { fish: true, hover: ease(u, .5, 1), climb: .5 * (1 - u) }); } else M.kingSit(a, t, { fish: true, beat: hold(t, 3.5, 3.7, 5.4, 5.7) }); a.at(x, y, P[2], yaw);
			g(0, .9, 0, t > 1.95 ? clamp((t - 1.95) * .8, 0, .7) * (t < 3 ? 1 : 0) : 0); d.forEach((q, i) => { const s = t - (i % 2 ? 1.93 : 2.27); q.visible = s > 0 && s < .5; q.position.set(.9 + sin(i * 7) * s * .9, W0 + (1 + .8 * frac(i * .37)) * s * 1.3 - 4.9 * s * s, cos(i * 5) * s * .8); }); look(.35, 1.2, 4.6, .3, .75, 0); };
	},
	async moose() {
		world('fall', { seed: 5, trees: 60, free: (x, z, m) => Math.abs(z) < 2.6 + m || z > 0 && m > 1 }); const a = await add('moose'), b = await add('moose_cow'), c = await add('moose_calf'); say('Moose', 'the biggest animal of the cold woods');
		step = t => { const x = -3.4 + t * 1.25; a.at(x, 0, 0, E); M.mooseWalk(a, t); b.at(x - 4.6, 0, -1.5, E); M.mooseWalk(b, t + .5); c.at(x - 4.2, 0, .5, E); M.mooseWalk(c, t * 1.7, 1.25 / 1.7); look(x + 2.4, 2.2, 10, x - 1.7, 1.75, 0); };
	},
	async moose_call() {
		world('fall', { seed: 3, trees: 60, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 && m > 1 }); const a = await add('moose', '_dark'); say('Moose', 'bulls call in fall, and shake their antlers at whoever comes too close');
		step = t => { a.at(0, 0, 0, E + .55); t < 3.6 ? M.mooseCall(a, t) : M.mooseThreat(a, t, hold(t, 3.6, 4.2, 6.4, 6.9)); look(5.4 - t * .1, 1.9, 6.2, .7, 1.9, .3); };
	},
	async penguins() {
		world('winter', { seed: 12, trees: 14, tufts: 0, free: (x, z, m) => Math.abs(z) < 4 + m || z > -9 }); const l = []; for (const [n, z, d, k] of [['emperor', -.7, 0, 0], ['emperor', .1, 1.15, .2], ['king', -.3, 2.2, .35], ['adelie', .5, 3.0, .1], ['rockhopper', -.6, 3.6, .27], ['penguin_chick', .35, .55, .4]]) l.push([await add(n), z, d, k, n]); say('Penguins', 'emperor, king, Adelie and rockhopper');
		step = t => { const x = -.6 + t * .55; for (const [a, z, d, k, n] of l) { const f = { emperor: 1, king: 1.12, adelie: 1.35, rockhopper: 1.5, penguin_chick: 1.8 }[n]; a.at(x - d + 1.4, 0, z, E - .12); M.penguinWalk(a, (t + k) * f, .55 / f); } look(x + 2.2, 1.0, 5.2, x - .1, .66, 0); };
	},
	async penguin_slide() {
		world('winter', { seed: 14, trees: 14, tufts: 0, free: (x, z, m) => z > -9 }); const a = await add('adelie'), b = await add('rockhopper'), c = await add('adelie'); say('Penguins', 'slide over snow and ice on their bellies');
		step = t => { const s = 2.6; const k = t < 1 ? 0 : clamp((t - 1) / .45), x = t < 1 ? t * .74 : .74 + (t - 1) * s; const p = [[a, 0, 0, 0], [b, -1.3, .7, .3], [c, -2.4, -.5, .5]]; for (const [q, dx, z, d] of p) { const v = t - d, g = clamp((v - 1) / .45), w = Math.max(0, v < 1 ? v * .74 : .74 + (v - 1) * s) - 2.4; q.at(w + dx, 0, z, E); g ? M.penguinSlide(q, v, g) : M.penguinWalk(q, Math.max(0, v) * 1.35, .55); } look(x - 1.9, .9, 4.6, x - 3.4, .4, 0); };
	},
	async seal() {
		world('winter', { seed: 16, trees: 14, tufts: 0, free: (x, z, m) => z > -9 }); const a = await add('seal'), b = await add('seal', '_silver'), c = await add('seal', '_pup'); c.root.scale.setScalar(.55); say('Seals', 'rest on the ice, wriggle over it, and bark');
		step = t => { M.sealLie(a, t, { bow: hold(t, 1.2, 2, 3, 3.6), bark: hold(t, 3.4, 3.7, 4.8, 5.1) }); a.at(.6, 0, -.9, E - .5); const x = -3 + Math.min(t, 3.4) * .9; t < 3.4 ? M.sealCrawl(b, t) : M.sealLie(b, t, { scratch: hold(t, 3.8, 4.3, 6, 6.5) }); b.at(x, 0, .5, E - .25); M.sealLie(c, t + 3, { bow: hold(t, 2.4, 3, 4.4, 5) }); c.at(1.7, 0, .3, E - 1.0); look(.9, 1.35, 5.4, .1, .4, 0); };
	},
	async swim() {
		world('winter', { air: true, fog: [6, 24], shadow: 8 }); scene.background = new T.Color(0x2c6aa8); scene.fog.color.set(0x2c6aa8); block(-40, -4, -30, 80, 1, 40, lam(tile(['#7f8a86', '#8a958f', '#74807c', '#96a19a'], 8)), false); const r = rand(6); for (let i = 0; i < 40; i++) { const x = r() * 40 - 14, z = -r() * 9 - .5; block(Math.floor(x), -3, Math.floor(z), 1, 1 + Math.floor(r() * 2), 1, r() < .4 ? mats.stone : lam(tile(['#2f6b3f', '#3a7a49'], 3, .5), { alphaTest: .5, side: T.DoubleSide })); }
		const p = [[await add('emperor'), 0, 0, 0, .1], [await add('king'), -1.5, -.9, -.9, .4], [await add('rockhopper'), -2.4, .5, .3, .7], [await add('seal'), 1.2, -1.6, -1.6, 0], [await add('puffin'), -.6, .95, .9, .2]]; say('Under water', 'penguins, puffins and seals hunt fish'); const b = puffs(60, 0xffffff, .05);
		step = t => { const x = t * 3; p.forEach(([a, dx, y, z, o], i) => { a.at(x + dx, y - .6 + .15 * sin(t + i), z, E); const c = .15 * cos(t + i); i === 3 ? M.sealSwim(a, t, 1, c) : i === 4 ? M.puffinDive(a, t, 1, c) : M.penguinSwim(a, t * (1 + o * .5) + o, 1, c); }); b.forEach((q, i) => { const s = frac(t * .5 + i * .137), n = p[i % 5]; q.visible = true; q.position.set((t - s * 2) * 3 + n[1] - .4 * (i % 3) * .3, n[2] - .3 + s * .8, n[3] + .1 * sin(i * 9)); q.scale.setScalar(1.2 * (1 - s)); }); look(x + 1.6, .25, 6.4, x - .3, -.3, 0); };
	},
	async puffin() {
		world('summer', { seed: 9, fov: 24, trees: 10, free: (x, z, m) => z > -9 }); block(-6, 0, -3, 12, .02, 4, mats.stone); const a = await add('puffin'), b = await add('puffin'), c = await add('puffin'); say('Puffin', 'brings a beak full of fish home to its cliff');
		step = t => { const td = 1.9, u = clamp(t / td), k = 1 - u, f = clamp((t - td) / .3); if (t < td) { M.puffinFly(a, t, { fish: true, land: ease(u, .6, 1) }); a.at(-.1 - 5 * k, .02 + 1.5 * k * k + .5 * k, -.2 - .6 * k, E); } else { const v = t - td, w = Math.min(v, 1.3); v < 1.3 ? M.puffinWalk(a, v, .5, true) : M.puffinStand(a, t, { fish: true }); if (f < 1) { a.wings(1 - ease(f), .4 * (1 - f)); } a.at(-.1 + w * .42, .02, -.2 + w * .1, E - .15); }
			M.puffinStand(b, t, { bow: hold(t, 3.3, 3.6, 5.2, 5.5) }); b.at(1.1, .02, -.05, PI / 2 + .35); M.puffinStand(c, t + 3, { flap: hold(t, .5, .8, 1.7, 2) }); c.at(-.75, .02, -.9, PI * .85); look(.4, .85, 4.2, .15, .42, 0); };
	},
	async hare() {
		world('winter', { seed: 18, fov: 28, trees: 40, tufts: 60, free: (x, z, m) => Math.abs(z) < 1.6 + m || z > 0 }); const a = await add('arctic_hare', '_winter'), b = await add('arctic_hare', '_blue_winter'); say('Arctic hare', 'white in winter, and stands up to look around');
		step = t => { const stop = 1.6, x = (Math.min(t, stop) - stop) * 5; a.at(x, 0, 0, E - .5 * ease(t, stop, stop + .3)); t < stop ? M.hareRun(a, t, 5) : M.hareSit(a, t, { up: hold(t, 2.1, 2.5, 4.2, 4.6) }); M.hareSit(b, t + 2, { wash: hold(t, 1.2, 1.6, 4.6, 5) }); b.at(1.15, 0, -.5, E - 1.2); look(.8, .8, 3.9, .35 + x * .3, .5, 0); };
	},
	async snowy() {
		world('winter', { seed: 15, fov: 26, trees: 30, tufts: 20, free: (x, z, m) => z > -9 }); block(-.6, 0, -.5, 1.2, .5, 1, mats.stone); const a = await add('snowy_owl', '_speckled'), b = await add('snowy_owl'); say('Snowy owl', 'hunts by day over snow and ice');
		step = t => { M.snowySit(a, t, { hoot: hold(t, 1.6, 2, 3.4, 3.8), look: .5 * hold(t, .2, .4, 1, 1.2) - .1 }); a.at(0, .5, 0, PI + .5); const x = -5 + t * 2.4, f = hold(t, 1.2, 1.7, 2.8, 3.2); M.snowyFly(b, t, clamp(1 - f), 2.1); b.at(x, 1.7 - .15 * f + .05 * sin(t * 3), -1.6, E); look(.7, 1.3, 5, .1, 1.2, 0); };
	},
	async deer_walk() {
		world('fall', { free: (x, z, m) => Math.abs(z) < 2 + m || z > 0 && m > 1 }); const a = await add('stag'), b = await add('hind'); say('Red deer', 'walk in small herds');
		step = t => { const x = -3 + t * 1.35; a.at(x, 0, 0, E); M.deerWalk(a, t); b.at(x - 3.1, 0, -1.6, E); M.deerWalk(b, t + .4); look(x + 1.6, 1.8, 8.4, x - 1.0, 1.45, 0); };
	},
	async deer_roar() {
		world('fall', { seed: 3, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 && m > 1 }); const a = await add('stag'); say('Red deer', 'in fall the stags roar'); const p = puffs(14, 0xffffff, .07);
		step = t => { a.at(0, 0, 0, E + .35); M.deerRoar(a, t); look(4.6 - t * .12, 1.3, 4.6, .7, 1.75, .1);
			const h = a.p.jaw.getWorldPosition(new T.Vector3()); p.forEach((q, i) => { const s = t - 1.2 - i * .11, u = s / .9; q.visible = u > 0 && u < 1; if (q.visible) { q.position.set(h.x + .25 + u * .8 + .05 * sin(i * 7), h.y + .1 + u * .5 + .06 * cos(i * 5), h.z + .1 * sin(i * 3)); q.scale.setScalar(.6 + 1.6 * u * (1 - u * .6)); } }); };
	},
	async deer_run() {
		world('winter', { seed: 5, trees: 60, free: (x, z, m) => Math.abs(z) < 2.4 + m || z > 0 && m > 1, tufts: 120 }); const a = await add('stag', '_winter'), b = await add('hind', '_winter'), c = await add('hind', '_winter'); say('Red deer', 'winter coat, and off they go');
		step = t => { const x = -17 + t * 8.5; for (const [d, dx, dz, o] of [[a, 0, 0, 0], [b, -3.2, -1.7, .21], [c, -5.4, .5, .37]]) { d.at(x + dx, 0, dz, E); M.deerRun(d, t + o); } look(x + .6, 1.7, 8.2, x - 2, 1.15, 0); };
	},
	async bear_walk() {
		world('summer', { seed: 11, free: (x, z, m) => Math.abs(z) < 2.4 + m || z > 0 && m > 1 }); const a = await add('bear'); say('Brown bear', 'heavy, rolling steps');
		step = t => { const x = -2 + t * 1.15; a.at(x, 0, 0, E); M.bearWalk(a, t); look(x + 3.4, 1.5, 5.2, x + .1, .95, 0); };
	},
	async bear_rise() {
		world('summer', { seed: 12, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 && m > 1 }); const a = await add('bear'); say('Brown bear', 'stands up to sniff the air');
		step = t => { a.at(0, 0, 0, E - .85 + PI * 0); a.root.rotation.y = -PI * .78; M.bearRise(a, t); look(1.2, 1.4, 7.6, .1, 1.35, 0); };
	},
	async bear_sleep() {
		world('winter', { seed: 2, free: (x, z, m) => Math.hypot(x, z) < 4 + m || z > 0 && m > 1, tufts: 40 }); for (const [x, y, z, w, h, d] of [[-3, 0, -3, 1, 2, 4], [2, 0, -3, 1, 2, 4], [-2, 0, -3, 4, 2, 1], [-3, 2, -3, 6, 1, 4]]) block(x, y, z, w, h, d, mats.stone); block(-3, 3, -3, 6, .25, 4, mats.grass);
		const a = await add('bear', '_asleep'); scene.add(new T.PointLight(0xffe2c0, 4, 9)).children.at(-1).position.set(0, 1.3, 2.2); say('Brown bear', 'sleeps through the winter in a den'); const p = puffs(9, 0xffffff, .06);
		const flakes = new T.InstancedMesh(new T.BoxGeometry(.035, .035, .035), new T.MeshBasicMaterial({ color: 0xffffff }), 260), r = rand(4), f = Array.from({ length: 260 }, () => [r() * 12 - 6, r() * 6, r() * 8 - 1.5, r()]), m = new T.Matrix4(); scene.add(flakes); flakes.frustumCulled = false;
		step = t => { a.at(-.1, 0, -.9, PI * .68); M.bearSleep(a, t); look(1.4 - t * .1, 1.7, 6, 0, .85, -.8); const h = a.p.head.getWorldPosition(new T.Vector3());
			p.forEach((q, i) => { const u = frac(t * 1.25 / (2 * PI) - .3) * 2 - .1 * i; q.visible = u > 0 && u < .8; if (q.visible) { q.position.set(h.x + .15 * u + .05 * sin(i * 4), h.y + .1 + .5 * u, h.z + .55 + .3 * u); q.scale.setScalar(.5 + u); } });
			f.forEach(([x, y, z, k], i) => { m.setPosition(x + .2 * sin(t + i), (y - t * (.6 + .4 * k) + 12) % 6, z > -1 ? z + 1 : z + 3); flakes.setMatrixAt(i, m); }); flakes.instanceMatrix.needsUpdate = true; };
	},
	async squirrel() {
		world('fall', { seed: 8, fov: 26, free: (x, z, m) => Math.abs(z) < 1 + m || z > 0 }); const a = await add('squirrel'); say('Squirrel', 'leaps from tree to tree, and buries nuts in fall that grow into trees');
		const nut = new T.Mesh(new T.BoxGeometry(.07, .08, .07), new T.MeshLambertMaterial({ color: 0x8a5a2b })); scene.add(nut); const top = new T.Mesh(new T.BoxGeometry(.085, .03, .085), new T.MeshLambertMaterial({ color: 0x4f3518 })); top.position.y = .045; nut.add(top);
		const stop = 1.8;
		step = t => { const x = (Math.min(t, stop) - stop) * 3.6; const k = ease(t, stop + .05, stop + .4); a.at(x, 0, 0, E - .5 * k); t < stop ? M.squirrelRun(a, t) : M.squirrelEat(a, t, k);
			a.root.updateMatrixWorld(true); const l = a.p.left_front_foot.getWorldPosition(new T.Vector3()), r = a.p.right_front_foot.getWorldPosition(new T.Vector3()); nut.visible = k > .5; nut.position.copy(l).add(r).multiplyScalar(.5); nut.position.y += .03; nut.rotation.y = t * 3;
			const zoom = ease(t, 1.3, 2.5); look(x * .85 + 1 * zoom, mix(.7, .55, zoom), mix(4.6, 2.5, zoom), x * .95 + .02, .33, 0); };
	},
	async hedgehog() {
		world('summer', { seed: 9, fov: 22, free: (x, z, m) => Math.abs(z) < 1 + m || z > 0 }); const a = await add('hedgehog'); say('Hedgehog', 'eats what harms your crops, and rolls up when scared');
		const stop = 2.0;
		step = t => { const x = (Math.min(t, stop) - stop) * .55; a.at(x, 0, 0, E - .45); a.root.position.z = -x * -.27 * 0; const k = hold(t, stop + .15, stop + .65, 4.3, 5.1);
			a.root.rotation.y = E - .35; a.root.position.set(x * cos(.35), 0, -x * sin(-.35) * 1); t < stop ? M.hedgehogWalk(a, t) : M.hedgehogCurl(a, t, k); look(.9, .75, 2.9, a.root.position.x * .6 + .02, .2, a.root.position.z * .6); };
	},
	async robin() {
		world('winter', { seed: 6, fov: 17, trees: 26, free: (x, z, m) => Math.hypot(x, z) < 1 + m || z > 0, tufts: 60 }); block(-1.2, 0, -.5, 3, .5, 1, mats.bark); block(-1.2, .5, -.5, 3, .06, 1, mats.grass); const a = await add('robin'), b = await add('blue_tit'); say('Songbirds', 'robins and tits sing around your house in winter');
		const hop = [[.5, -.45, -.2], [.85, -.2, .1], [1.9, .05, .5]];
		step = t => { let x = -.7, y = 0, air = 0, yaw = E - .5; for (const [s, to] of hop) { const u = clamp((t - s) / .2); air += u > 0 && u < 1 ? sin(u * PI) : 0; x = mix(x, to, ease(u)); }
			const peck = hold(t, 1.2, 1.28, 1.34, 1.42) + hold(t, 1.5, 1.57, 1.62, 1.7), sing = hold(t, 2.3, 2.45, 3.3, 3.45), look1 = .7 * hold(t, .05, .1, .35, .4) - .8 * hold(t, 2.1, 2.14, 2.24, 2.28) + .6 * hold(t, 3.5, 3.55, 3.75, 3.8);
			const fly = t - 3.95;
			if (fly < 0) { M.songbirdStand(a, t, { peck, sing, look: look1, tilt: hold(t, .06, .12, .3, .38), crouch: air * .6 + hold(t, 3.8, 3.92, 3.93, 3.95), tail: sing * .3 + .8 * Math.max(0, sin(t * 9)) * hold(t, 3.45, 3.5, 3.7, 3.8) }); a.at(x, .56 + .09 * air, 0, yaw); }
			else { M.songbirdFly(a, fly, 11, { pitch: -.55 }); a.at(x + fly * 1.6 + fly * fly * 1.2, .6 + fly * 1.4, fly * .5, yaw + .3); }
			const land = t - .9; if (land < 0) { M.songbirdFly(b, t, 11, { pitch: -.5 }); b.at(.7 - land * 1.5, .56 - land * .9 + .02, -.2 + land * .4, PI * .6); } else { M.songbirdStand(b, t, { look: .8 * sin(Math.floor(t * 1.6) * 2.1), tilt: sin(Math.floor(t * 1.1) * 3), crouch: hold(land, 0, .06, .1, .25), peck: hold(t, 2.9, 2.97, 3.02, 3.1) }); b.at(.7, .56, -.2, PI * .72); }
			look(.5, 1.0, 5.0, .12, .74, 0); };
	},
	async geese() {
		world('fall', { air: true, fov: 34, fog: [40, 160], shadow: 14 }); const L = LOOK.fall, g = []; const r = rand(3);
		for (let i = -14; i < 14; i++) for (let j = -14; j < 6; j++) { const h = 1 + Math.floor(2.2 * (1 + sin(i * .7) * cos(j * .6))); block(i * 6, -16, j * 6, 6, h, 6, mats.grass, false); if (r() < .5) { const x = i * 6 + 1 + Math.floor(r() * 3), z = j * 6 + 1 + Math.floor(r() * 3); block(x, -16 + h, z, 1, 2, 1, mats.bark, false); block(x - 1, -14 + h, z - 1, 3, 3, 3, mats.leaf, false); } }
		for (let i = 0; i < 7; i++) g.push(await add('goose')); say('Wild geese', 'fly south over your land in fall and come back in spring');
		step = t => { g.forEach((a, i) => { const row = Math.ceil(i / 2), s = i % 2 ? 1 : -1, ph = i * .37; a.at(t * 5 - row * 1.35 + .08 * sin(t + ph * 3), .1 * sin(t * 1.3 + ph * 5), s * row * 1.25, E); M.gooseFly(a, t + ph * .28 + (i % 3) * .07); a.root.rotation.z = 0; });
			const x = t * 5; look(x + 8.5 - t * .9, 6.2 - t * .7, 9.5, x - 2.0, -.3, 0); };
	},
	async stork() {
		world('spring', { seed: 4, fov: 32, free: (x, z, m) => Math.hypot(x, z + 1) < 6 + m || z > 0 && m > 1 }); block(-3, 0, -4, 6, 3, 4, mats.plank); for (let i = 0; i < 3; i++) block(-3.5, 3 + i, -4.5 + i, 7, 1, 5 - 2 * i, mats.brick); block(-.5, 3, -2.5, 1, 4, 1, mats.stone);
		block(-.95, 7, -2.95, 1.9, .3, 1.9, mats.twig); for (let i = 0; i < 26; i++) { const m = block(0, 0, 0, .09, .09, .9, mats.twig); const q = i / 26 * 2 * PI; m.position.set(cos(q) * .85, 7.3 + (i % 3) * .06, -2 + sin(q) * .85); m.rotation.set(.15 * sin(i * 5), -q + .3 * cos(i * 3), 0); }
		const a = await add('stork'), b = await add('stork'); say('Stork', 'nests on village chimneys in spring, a good sign for families');
		step = t => { const td = 1.9, u = clamp(t / td), Y = 7.3;
			M.storkClatter(a, t, hold(t, 2.3, 2.8, 4.4, 5.0)); a.at(-.58, Y, -2.1, E + .15);
			if (t < td) { const k = 1 - u; const br = ease(u, .45, .9); M.storkFly(b, t, mix(.0, 1, br), 2.3, ease(u, .5, .95)); b.at(.62 + 7.5 * k * (k * .55 + .45), Y + 1.7 * k * (1 - .3 * k), -1.95 + .9 * k, PI / 2 + .15); }
			else { const f = clamp((t - td) / .55); M.storkClatter(b, t + .013, hold(t, 2.55, 3.05, 4.2, 4.8)); b.at(.62, Y, -1.95, PI / 2 + .15); if (f < 1) { const o = 1 - ease(f); b.wings(o, .55 * o, .2, .2 * o); b.move('body', 0, .9 * sin(f * PI)); b.p.body.rotation.x += .15 * sin(f * PI); } }
			look(1.1, 8.3, 4.6, .15, 8.15, -2); };
	},
	async owl() {
		world('dusk', { seed: 15, fov: 26, free: (x, z, m) => Math.abs(z) < 2 + m || z > 0 }); block(-.5, 0, -.5, 1, .9, 1, mats.plank).scale.set(.3, 1, .3); for (const x of [-4, 4]) block(x - .5, 0, -.5, 1, .9, 1, mats.plank).scale.set(.3, 1, .3); for (const y of [.35, .7]) block(-4, y, -.06, 8, .16, .12, mats.plank);
		const a = await add('barn_owl'); say('Barn owl', 'screeches at night, but flies without a sound');
		const go = 2.7;
		step = t => { const lk = 2.3 * hold(t, .35, .75, 1.35, 1.75) - .5 * hold(t, 1.9, 2.1, 2.5, 2.65), bob = sin((t - 1.9) * 11) * hold(t, 1.85, 1.95, 2.35, 2.5);
			if (t < go) { M.owlSit(a, t, lk, .3 * hold(t, .9, 1.05, 1.2, 1.35), bob); a.at(0, .9, 0, PI + .45); const c = hold(t, 2.45, 2.65, 2.69, 2.7); a.move('body', 0, .7 * c); look(.8, 1.35, 3.6, .05, 1.2, 0); }
			else { const f = t - go, b = f < 1.0 ? 1 : 1 - ease(f, 1.0, 1.35) + ease(f, 1.9, 2.2); M.owlFly(a, f + .02, clamp(b), 2.9, -.5 * (1 - ease(f, 0, .8)));
				const s = 2.2 * f + .9 * f * f * .5, turn = PI + .45 - 1.15 * ease(f, .2, 1.3); const k = ease(f, .2, 1.3); a.at(-s * mix(.35, .95, k), .95 + .75 * ease(f, 0, 1.1) - .25 * ease(f, 1.1, 2), s * mix(.65, .1, k) * .5, turn); a.root.rotation.z = .28 * hold(f, .3, .7, .9, 1.4); const p = a.root.position; const m = ease(f, 0, .8); look(mix(.8, p.x + 1.4, m), mix(1.35, 1.75, m), mix(3.6, p.z + 3.9, m), mix(.05, p.x, m), mix(1.2, p.y + .25, m), mix(0, p.z, m)); }
		};
	},
	// The warm lands
	async elephants() {
		plains({ seed: 4, fov: 30, far: 1 }); const a = await add('elephant'), b = await add('elephant_cow'), c = await add('elephant_calf'), d = await add('elephant_cow', '_dusty'); say('Elephants', 'the herd walks together, the calf stays close');
		step = t => { const x = -5 + t * 1.3; a.at(x + 3.6, 0, -2.2, E); V.elephantWalk(a, t, 1.3, { up: hold(t, 1.9, 2.5, 3.9, 4.6), out: hold(t, 1.7, 2.3, 4.2, 5) }); b.at(x - 2.6, 0, -.6, E); V.elephantWalk(b, t + .6, 1.3); c.at(x - .6, 0, 1.5, E); V.elephantWalk(c, t * 1.9, 1.3 / 1.9); d.at(x - 7.6, 0, -2.4, E); V.elephantWalk(d, t + 1.1, 1.3); look(x + 3.8, 2.8, 18, x - .9, 1.8, 0); };
	},
	async elephant_bath() {
		river('savanna', { seed: 6, fov: 30, back: -6, near: 2, reeds: 30 }); scene.fog.near = 30; const a = await add('elephant_cow'), b = await add('elephant_calf'), p = puffs(120, 0xd8eeff, .1); p.forEach(m => m.material.opacity = .8); say('Elephants', 'bathe in hot summers and shower each other');
		step = t => { const up = hold(t, .6, 1.5, 3.6, 4.4), y = -.95; a.at(-1.6, y, -2, E + .15); V.elephantStand(a, t, { up, curl: 1, reach: hold(t, -1, -.5, .2, .9) + hold(t, 4.2, 4.8, 9, 10), out: up * .6 }); b.at(1.8, y + .25, -1.3, -E + .3); V.elephantStand(b, t * 1.5, { up: .5 * hold(t, 2.4, 2.9, 4, 4.6), out: .7 });
			a.root.updateMatrixWorld(true); const tip = a.p.trunk_5.localToWorld(new T.Vector3(0, 5, 0)), bx = a.root.position.x - tip.x, bz = a.root.position.z - tip.z;
			p.forEach((m, i) => { const s = frac(i / 120 + t * 1.25), at = t - s / 1.25, w = .05 + .4 * s; m.visible = at > 1.5 && at < 3.7; m.position.set(tip.x + bx * 1.05 * s + w * sin(i * 9), tip.y + 2.5 * s - 4.1 * s * s + w * .6 * cos(i * 5), tip.z + bz * 1.05 * s + w * sin(i * 3.7)); }); look(1.4, 2.1, 9.2, .2, 1.35, -1.6); };
	},
	async giraffes() {
		plains({ seed: 9, fov: 30, far: 1, trees: 9 }); acacia(3.4, -1.6, 5); const a = await add('giraffe'), b = await add('giraffe', '_dark'), c = await add('giraffe_calf'); say('Giraffes', 'eat the leaves that nobody else can reach');
		step = t => { a.at(.9, 0, -1.3, E); V.giraffeStand(a, t, { browse: hold(t, -.5, 0, 9, 10) }); const x = -7.5 + t * 1.5; b.at(x, 0, -3.5, E); V.giraffeWalk(b, t, 1.5); c.at(x + 1.9, 0, .6, E); V.giraffeWalk(c, t * 1.6, 1.5 / 1.6); look(-1.5, 2.9, 14.5, -.6, 2.7, 0); };
	},
	async giraffe_drink() {
		river('savanna', { seed: 9, fov: 28, back: -6, near: -1.6, reeds: 26 }); scene.fog.near = 30; const a = await add('giraffe', '_golden'), q = rings(3); say('Giraffe', 'spreads its legs wide to reach the water'); a.root.position.set(0, 0, 0);
		step = t => { a.at(-.6, 0, .3, E + .75); V.giraffeStand(a, t, { drink: hold(t, .3, 2.2, 4.3, 5.6) }); for (let i = 0; i < 3; i++) q(i, 1.5, -2.2, t > 2.1 && t < 4.4 ? .15 + .7 * frac(t * .7 + i / 3) : 0); look(3.4, 2.5, 10.8, .1, 2, 0); };
	},
	async chase() {
		plains({ seed: 12, fov: 32, far: 1, trees: 26 }); const l = [await add('zebra'), await add('zebra'), await add('zebra', '_brown'), await add('zebra_foal')], h = await add('lioness'); say('Zebras', 'run as one when a lioness comes out of the grass');
		step = t => { const X = -9 + t * 7.4; [[0, 0, 0], [-2.3, -1.9, .13], [1.9, -2.6, .29], [-.4, 1.5, .2]].forEach(([x, z, o], i) => { l[i].at(X + x + .3 * sin(t + i), 0, z, E); i === 3 ? V.zebraRun(l[i], t * 1.3 + o, 7.4 / 1.3) : V.zebraRun(l[i], t + o, 7.4); }); h.at(X - 7.6 + t * .55, 0, -.5, E); V.lionRun(h, t, 7.95); look(X - 2 + 1.4, 1.8, 11.5, X - 2.3, .9, 0); };
	},
	async lions() {
		plains({ seed: 14, fov: 24, trees: 14 }); const r = [1.5, .7]; block(-1.8, 0, -1.6, 3, .8, 2, mats.stone); block(-1.2, .8, -1.4, 1.6, .3, 1.3, mats.stone); const a = await add('lion'), b = await add('lioness'), c = await add('lion_cub'), d = await add('lion_cub'); say('Lions', 'the roar of a male is heard all over the plain');
		step = t => { a.at(-.5, 1.1, -.75, E - .45); V.lionStand(a, t, { roar: hold(t, .9, 1.4, 3.7, 4.3) }); b.at(2.1, 0, -.2, E - 1.1); V.lionLie(b, t); const x = -2.4 + t * .62; c.at(x, 0, 1.1, E); V.lionWalk(c, t * 1.6, .62 / 1.6); d.at(1.0, 0, .9, PI * .75); V.lionLie(d, t + 2); look(1.5, 1.7, 8.6, .2, 1.05, 0); };
	},
	async rhinos() {
		plains({ seed: 17, fov: 28, trees: 16 }); const a = await add('rhino'), b = await add('rhino_calf'), p = puffs(24, 0xcbb27a, .22); say('Rhino', 'scrapes the ground first. Then it is time to go'); const go = 1.9;
		step = t => { b.at(-3.4, 0, -1.8, E + .3); V.rhinoStand(b, t, { graze: 1 }); if (t < go) { a.at(-2.2, 0, 0, E); V.rhinoStand(a, t, { paw: 1 - ease(t, 1.7, 1.9) }); } else { const f = t - go; a.at(-2.2 + 6.4 * f * clamp(f, .35, 1), 0, 0, E); V.rhinoRun(a, f, 6.4, 1); }
			const ax = a.root.position.x; p.forEach((m, i) => { const s = frac(t * 1.1 + i / 24); m.visible = t > .3; m.position.set((t < go ? -1.2 : ax - 1.1) - s * 1.2, .1 + s * .5, .4 * sin(i * 7)); m.scale.setScalar(1 - s * .8); }); const k = ax - .2; look(mix(1.4, k + 1.5, ease(t, go, go + .9)), 1.6, 9, mix(-.9, k, ease(t, go, go + .9)), .85, 0); };
	},
	async flamingos() {
		river('savanna', { seed: 21, fov: 30, back: -10, near: 3, reeds: 50 }); scene.fog.near = 26; const l = []; for (let i = 0; i < 9; i++) l.push(await add('flamingo', ['', '_pale', '', '_scarlet', '', '', '_pale', '', '_grey'][i])); say('Flamingos', 'march and dance together, and fly up as a pink cloud');
		step = t => { l.forEach((a, i) => { const turn = Math.floor(t / 1.9) % 2, z = -1.2 - (i % 3) * 1.25, x0 = -2.2 + Math.floor(i / 3) * 1.15 + .3 * sin(i * 5), up = t - 4 - .11 * ((i * 4) % 9); const mx = t < 1.9 ? t * .75 : 1.9 * .75 - Math.min(t - 1.9, 2.1) * .75, yaw = mix(E, -E, ease(t, 1.8, 2.05)); 
			if (up < 0 && t < 4) { a.at(x0 + mx, -.88, z, yaw + .08 * sin(i)); V.flamingoWalk(a, t + i * .17, .75, { high: 1 }); } else if (up < 0) { a.at(x0 + mx, -.88, z, yaw); V.flamingoStand(a, t + i, { high: 1, salute: ease(up, -.3, 0) * .8 }); } else { a.at(x0 + mx - up * (1 + 2.6 * up), -.88 + 1.5 * up + .7 * up * up, z, yaw); V.flamingoFly(a, t + i * .13, 1, { land: 1 - ease(up, 0, .7) }); } }); look(.9, 1.7, 7.6, -.6, .95, -2); };
	},
	async toucans() {
		world('jungle', { seed: 23, fov: 20, trees: 46, tufts: 120, free: (x, z, m) => Math.hypot(x, z) < 2 + m || z > 0 }); block(-3, 1.2, -.3, 6, .5, .6, mats.bark); for (const [x, y, z] of [[-3, 1.7, -2], [1.6, 1.4, -2], [-3, .2, -2]]) block(x, y, z, 2, 1, 1.5, mats.leaf); const a = await add('toucan'), b = await add('toucan', '_rainbow'), berry = block(0, 0, 0, .07, .07, .07, new T.MeshLambertMaterial({ color: 0xc42b3a })); say('Toucans', 'throw a berry up and catch it with that huge beak');
		step = t => { const u = clamp((t - 1) / 1.1); a.at(-.5, 1.7, 0, E - .35); V.toucanSit(a, t, { toss: u, call: hold(t, 2.9, 3.1, 4.4, 4.7) }); const f = clamp((u - .28) / .36); berry.visible = u < .64; berry.position.set(.03 - .1 * ease(u, 0, .28) - .2 * f, (u < .28 ? 2.18 + .3 * ease(u, 0, .28) : 2.5 + 1.1 * f * (1 - f)), .07); if (t < .9) { const k = 1 - t / .9; V.toucanFly(b, t, { land: 1 - k * 1.1 > 0 ? 1 - k : 0 }); b.at(1.0 + 2.6 * k, 1.7 + .7 * k, -.02, PI / 2 + .3); } else { V.toucanSit(b, t + 2, { call: hold(t, 3.2, 3.4, 4.6, 4.9) }); b.at(1.0, 1.7, -.02, PI / 2 + .3); } look(.5, 2.35, 5.3, .22, 2.1, 0); };
	},
	async peacock() {
		world('jungle', { seed: 29, fov: 26, trees: 40, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 }); const a = await add('peacock'), b = await add('peahen'); say('Peacock', 'opens his wheel in spring, and she is not always impressed');
		step = t => { a.at(-.4, 0, 0, mix(E - .2, PI + .35, ease(t, .6, 1.7))); V.peacockStand(a, t, { fan: ease(t, 1, 2.3) * (1 - ease(t, 6, 7)), rattle: hold(t, 2.5, 2.7, 4.2, 4.5), call: hold(t, .1, .25, .7, .85) }); b.at(1.5, 0, 1.0, -E - .2); V.peacockStand(b, t, { peck: hold(t, .4, .7, 1.9, 2.2) + hold(t, 4.3, 4.6, 9, 10) }); look(.6, 1.5, 7.4, .1, 1.15, 0); };
	},
	// The sea
	async humpbacks() {
		deep({ seed: 4, floor: -13, fog: [14, 62], fov: 38, far: 1 }); const a = await add('humpback'), b = await add('humpback'); b.root.scale.setScalar(.42); say('Humpback whale', 'sings, and its calf swims close by'); const p = puffs(40, 0xffffff, .12);
		step = t => { const x = -5 + t * 2.1; a.at(x, .6 + .5 * sin(t * .5), -3, E); M.whaleSwim(a, t, 1, .05 * cos(t * .5), { spread: .3 }); b.at(x + 1.6, 4.3 + .3 * sin(t * .9), .9, E - .05); M.whaleSwim(b, t, 1, .05 * cos(t * .9), { rate: 2.4 }); bubbles(p, t, 2.1, [[x + 4, 3, -3], [x + 3.9, 5.2, .9]]); look(x * .7 + 6, 1.6, 15, x * .8 + .8, 2.5, -1); };
	},
	async breach() {
		open({ seed: 5, fov: 34 }); const a = await add('humpback'), d = splash(160, 3, 4); say('Humpback whale', 'leaps out of the sea');
		step = t => { const u = clamp((t - .5) / 2.3), y = -9.5 + 54 * u * (1 - u) * .99, v = 1 - 2 * u; a.at(-5 + u * 6.5, y - 1.5, 0, E); M.whaleSwim(a, t, .8, mix(-.6, 1.25, ease(v, -1, 1)), { spread: hold(u, .15, .4, .75, .95), roll: 1.9 * ease(u, .2, .85), bow: -.3 * hold(u, .3, .5, .6, .8) }); d(t, [[.95, -2.6, 0, .8], [2.3, 2.5, 0, 1.5]]); look(3, 2.6, 25, 0, 3.6, 0); };
	},
	async blue() {
		open({ seed: 9, fov: 30 }); const a = await add('blue_whale'), p = puffs(46, 0xffffff, .42); say('Blue whale', 'the biggest of all comes up to breathe');
		step = t => { const x = -4 + t * 1.7, up = hold(t, .3, 1.3, 4.2, 5.2); a.at(x, -3.95 + 1.15 * up, -2, E); M.whaleSwim(a, t, .8, .09 * (ease(t, .3, .8) - ease(t, .9, 1.5)) - .07 * ease(t, 3.6, 4.6)); p.forEach((m, i) => { const s = (t - 1.25 - (i % 9) * .07) / 1.9; m.visible = s > 0 && s < 1; const r = frac(i * .618); m.position.set(x + 4.1 - 1.7 * (t - 1.25) * s * .9 + (r - .5) * 1.1 * s, .25 + (3 + 2.2 * frac(i * .37)) * (1 - (1 - Math.min(s * 1.6, 1)) ** 2) - .8 * s, -2 + cos(i * 9) * .6 * s); m.scale.setScalar(.35 + 1.1 * s); m.material.opacity = .4; }); look(x * .6 + 4, 3.8, 25, x * .8 + 1, .9, -2); };
	},
	async sperm() {
		deep({ seed: 6, floor: -18, fog: [12, 58], dark: 1, fov: 38, far: 1 }); const a = await add('sperm_whale'), b = await add('sperm_whale', '_white'); say('Sperm whale', 'lifts its tail and dives into the deep'); const p = puffs(40, 0xffffff, .12);
		step = t => { const k = ease(t, 1, 3.2), x = -4 + t * 2 - 1.6 * k, y = 3.4 - 6.5 * ease(t, 1.4, 5); a.at(x, y, -2, E); M.whaleSwim(a, t, 1, -.75 * k + .3 * ease(t, 4, 5.4), { fluke: -.5 * hold(t, .9, 1.9, 2.4, 3.6) }); b.at(-9 + t * 1.7, -2, -13, E); M.whaleSwim(b, t + 1, 1, -.06, { jaw: .5 * hold(t, 2, 2.6, 3.6, 4.2) }); bubbles(p, t, 2, [[x + 5, y + 1, -2]]); look(5, 1, 18, .5, .6 - 1.2 * k, -3); };
	},
	async orcas() {
		deep({ seed: 7, floor: -9, fog: [12, 50], fov: 36 }); const a = await add('orca'), b = await add('orca_cow'), c = await add('orca_cow'), d = await add('orca'); c.root.scale.setScalar(.5); say('Orcas', 'hunt as a family'); const p = puffs(50, 0xffffff, .09), f = await fish(16);
		step = t => { const X = -5 + t * 3.1; [[a, 0, .6, -1.2, 0], [b, -3.6, -.4, .9, .5], [c, -3, 1.1, 1.9, .2], [d, -6.4, 1.2, -3, .8]].forEach(([w, x, y, z, o]) => { w.at(X + x, y + .35 * sin(t * 1.1 + o * 3), z, E); M.whaleSwim(w, t + o, 1.1, .12 * cos(t * 1.1 + o * 3), { rate: w === c ? 3 : 2.2, roll: .3 * sin(t * .8 + o * 4), jaw: w === a ? .35 * hold(t, 2, 2.5, 3.2, 3.6) : 0 }); }); f(t, X + 5.5, .8, -1, 3.1); bubbles(p, t, 3.1, [[X + 1, 1, -1.2], [X - 3, 0, .9]]); look(X * .8 + 2.6, .9, 12.5, X * .85 - .6, .9, -.5); };
	},
	async orca_leap() {
		open({ seed: 11, fov: 30, season: 'dusk' }); const a = await add('orca'), b = await add('orca_cow'), c = await add('orca'), s = splash(120, 3, 7), q = puffs(18, 0xffffff, .2); say('Orcas', 'leap, and look around with their heads out of the water');
		step = t => { [[a, .3, -3.5, 0, 3.6], [b, .75, -5.2, -2.2, 3.2]].forEach(([w, at, x, z, h]) => { const u = clamp((t - at) / 1.7); w.at(x + u * 7, -4 + 4 * (h + 3.1) * u * (1 - u), z, E); M.whaleSwim(w, t, .8, mix(-1, .95, 1 - u), { rate: 2, bow: -.9 * sin(PI * u), roll: .25 * u, spread: .4 }); w.root.visible = u > 0 && u < 1; }); const up = hold(t, 2.4, 3.3, 4.6, 5.3); c.at(1.6, -4.6 + 2.8 * up, .6, E - .5 - .5 * ease(t, 3.2, 4.4)); M.whaleSwim(c, t, .2, 1.4, { rate: 2 }); c.root.visible = t > 2.2; q.forEach((m, i) => { const k = t - 3.15 - i * .012; m.visible = k > 0 && k < .9; m.position.set(1.6 + .3 * sin(i * 5) * k * 2, 1.4 + k * 1.9, .6 + .3 * cos(i * 3) * k * 2); m.scale.setScalar(.4 + k); }); s(t, [[.62, -2.7, 0, .6], [1.72, 2.1, 0, .9], [1.08, -4.2, -2.2, .5], [2.2, .8, -2.2, .8]]); look(1.4, 1.9, 14, -.2, 1.1, 0); };
	},
	async sharks() {
		deep({ seed: 8, floor: -6, fog: [8, 38], fov: 34 }); const a = await add('great_white'), b = await add('hammerhead'), l = [await add('reef_shark'), await add('reef_shark'), await add('reef_shark', '_silver')]; say('Sharks', 'great white, hammerhead and reef sharks'); const p = puffs(20, 0xffffff, .06);
		step = t => { const X = -6 + t * 2.3; a.at(X, .3 + .2 * sin(t * .7), .4, E - .1 * sin(t * .5)); M.sharkSwim(a, t, 1, .1 * cos(t * .7), { bite: hold(t, 2.9, 3.2, 3.5, 3.8), roll: .1 * sin(t * .5) }); b.at(7 - t * 1.5, -1.7, -4, -E); M.sharkSwim(b, t, .8, 0, { rate: 1.1 }); l.forEach((s, i) => { s.at(-4.5 + t * 1.9 + i * 1.7, -2.7 + .5 * (i % 2), 1.3 - i * 1.3, E); M.sharkSwim(s, t + i * .4, 1, 0, { rate: 1.5 }); }); bubbles(p, t, 2.3, [[X + 2, .5, .4]]); look(X * .55 + 2.4, .2, 10, X * .6 + .7, .2, -.6); };
	},
	async whale_shark() {
		deep({ seed: 10, floor: -9, fog: [14, 55], fov: 36 }); const a = await add('whale_shark'), f = await fish(22); say('Whale shark', 'the biggest fish there is, and the gentlest');
		step = t => { const X = -4 + t * 1.6; a.at(X, .2 + .2 * sin(t * .6), -2, E - .12); M.sharkSwim(a, t, .7, .04 * cos(t * .6), { rate: .62, bite: .25 * hold(t, 2, 2.8, 3.8, 4.5) }); f(t, X + 1, -1.2, -.2, 1.6); look(X * .7 + 3.6, 1, 11.5, X * .8 + .4, 1.1, -2); };
	},
	async mantas() {
		deep({ seed: 12, floor: -7, fog: [12, 48], fov: 36 }); const a = await add('manta'), b = await add('manta', '_black'), c = await add('eagle_ray'), d = await add('eagle_ray'); say('Rays', 'manta rays and eagle rays fly through the water');
		step = t => { const X = -4.5 + t * 2; a.at(X, .9 + .3 * sin(t * .8), 0, E - .15); M.rayFly(a, t, { roll: .35 * sin(t * .7), climb: .15 * cos(t * .8), feed: hold(t, 1.5, 2, 4, 4.6) }); const k = ease(t, 1.2, 4.6) * 2 * PI; b.at(-1 + t * 1.2 + 2.2 * sin(k), -.6 + 2.2 * (1 - cos(k)) * .8, -5, E); M.rayFly(b, t + .5, { climb: k, glide: .4 * hold(t, 1.4, 2, 4, 4.5) }); [c, d].forEach((r, i) => { r.at(-5.2 + t * 2.3 - i * 1.5, -1.7 + .4 * i + .2 * sin(t + i), 2.2 - i, E); M.rayFly(r, t + i * .5, { rate: 4, roll: .25 * sin(t + i) }); }); look(X * .6 + 2.5, 2.6, 12.5, X * .7 + .2, .4, -1); };
	},
	async stingray() {
		deep({ seed: 14, floor: -1, fog: [7, 26], fov: 24, sand: 1 }); const a = await add('stingray'), b = await add('stingray', '_blue'); say('Stingray', 'glides over the sand and hides in it'); const p = puffs(26, 0xd9c9a0, .07);
		step = t => { const x = -2.6 + t * .85; a.at(x, -1.18 + .1 * sin(t), .3, E - .1); M.rayFly(a, t, { ripple: 1, climb: .05 * cos(t) }); const u = ease(t, 1.5, 2.8); b.at(2.1 - .5 * (1 - u), -1.1 - .36 * u, -1.9, E + .6); M.rayFly(b, t * (1 - .0 * u), { ripple: 1 - .8 * ease(t, 2.9, 3.4) }); p.forEach((m, i) => { const s = (t - 2.2 - i * .03) / 1.2; m.visible = s > 0 && s < 1; m.position.set(2 + cos(i * 2.4) * (.3 + .5 * s), -.9 + .3 * sin(PI * s), -2 + sin(i * 2.4) * (.3 + .5 * s)); m.scale.setScalar(1 - s * .6); }); look(.9, .75, 5.4, -.05, -.6, -.2); };
	},
	async jellies() {
		deep({ seed: 16, floor: -9, fog: [5, 24], dark: 2, fov: 30 }); say('Jellyfish', 'moon jellies, a lion\'s mane, and some that glow at night'); const l = []; const r = rand(5); for (const [n, k, x, y, z] of [['lion_jelly', '', .5, .3, -1.6], ['moon_jelly', '', -1.7, .6, .8], ['moon_jelly', '_blue', -2.4, -.5, .2], ['moon_jelly', '', 2.3, -.4, .9], ['sting_jelly', '', 2.6, .9, .2], ['sting_jelly', '', -.4, -1.1, 1.2], ['sting_jelly', '_amber', 1.5, -1.1, 1], ['moon_jelly', '_blue', -3.2, 1.2, -2]]) { const a = await add(n, k); a.root.traverse(m => { if (m.material) { m.castShadow = false; m.material.transparent = true; m.material.opacity = .82; m.material.side = T.DoubleSide; m.material.alphaTest = .1; m.material.emissive = new T.Color(n === 'sting_jelly' ? 0xffffff : 0x8899aa); m.material.emissiveMap = m.material.map; m.material.emissiveIntensity = n === 'sting_jelly' ? .9 : .35; } }); l.push([a, x, y, z, r() * 2.3]); }
		step = t => { l.forEach(([a, x, y, z, o]) => { a.at(x + .15 * sin(t * .4 + o), y - 1 + .16 * t, z, o); M.jellyPulse(a, t + o, { cycle: a.name === 'lion_jelly' ? 3.4 : 2 }); }); look(.3, .2, 8, .05, .35, 0); };
	},
	async seahorses() {
		deep({ seed: 18, floor: -.95, fog: [4, 16], fov: 20, sand: 1, grass: 1 }); const l = []; for (const [k, x, y, z, yaw] of [['', -.32, .05, .3, E], ['_orange', .32, .05, .3, -E], ['_purple', -1.05, -.05, -.3, E - .4], ['_green', 1.1, .0, -.2, E + .5]]) l.push([await add('seahorse', k), x, y, z, yaw]); const b = await add('seahorse', '_pink'); b.root.scale.setScalar(.45); say('Seahorses', 'hold on to the grass, and dance for each other');
		step = t => { l.forEach(([a, x, y, z, yaw], i) => { a.at(x, y - .75, z, yaw); M.seahorseSwim(a, t + i * .6, { hold: i > 1 ? 1 : .25 + .2 * sin(t), bow: i < 2 ? hold(frac(t / 2.6), .1, .3, .5, .75) : 0 }); }); b.at(-.5 + t * .18, .25, .5, E); M.seahorseSwim(b, t * 1.4, { speed: 1 }); look(.15, .25, 4.3, 0, .1, 0); };
	},
	async cow() {
		world('summer', { seed: 21, fov: 30, free: (x, z, m) => Math.abs(z) < 3 + m || z > 0 && m > 1 }); const o = await add('cow', '', await (await fetch('/vanilla/cow.json')).json(), '/vanilla/cow_temperate.png'), n = await add('cow');
		tag('Minecraft now', .27, .07); tag('Our look', .73, .07); const stop = 4.2;
		step = t => { const s = 1.05, x = Math.min(t, stop) * s, k = ease(t, stop + .2, stop + 1.1); const e = clamp((stop - t) / .4 + 1);
			o.at(x - 1.75, 0, 0, E - .35); n.at(x + 1.75, 0, 0, E - .35); o.root.rotation.y = n.root.rotation.y = E; t < stop ? M.oldCowWalk(o, t) : M.oldCowGraze(o); t < stop ? M.cowWalk(n, t) : M.cowGraze(n, t, k); look(x + 1.0, 1.75, 7.6, x, .85, 0); };
	},
	async hens() {
		world('summer', { seed: 61, fov: 21, trees: 34, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -9 }); block(-4, 0, -2.6, 8, .5, .3, mats.plank); const a = await add('chicken', '_brown'), b = await add('chicken'), c = await add('chicken', '_speckled'), d = await add('chicken', '_black'), g = puffs(8, 0x7a5a38, .04); say('Chickens', 'pick grain, rake the ground with their feet, and walk with a steady head');
		step = t => { F.henStand(a, t, { scratch: hold(t, .2, .5, 2.4, 2.7), peck: hold(t, 2.7, 3, 9, 9.5) }); a.at(.15, 0, .1, E - .5); const x = -2.4 + t * .62; F.henWalk(b, t, .62); b.at(x, 0, .75, E - .04); F.henStand(c, t + 2, { call: hold(t, 1, 1.2, 2.4, 2.6), preen: hold(t, 3, 3.3, 5.5, 6) }); c.at(1.2, 0, -.5, -E + .7); F.henStand(d, t * .97 + 1, { peck: hold(t, .5, .8, 3, 3.3) }); d.at(-.95, 0, -.5, E + .2); g.forEach((m, i) => { const s = frac(t * 2.4 + i / 8); m.visible = t > .4 && t < 2.5; m.position.set(.1 - .4 * s, .02 + .25 * s - .25 * s * s, .15 + (i % 2 ? .1 : -.1) * (1 + s)); }); look(.1, .95, 4.6, 0, .42, 0); };
	},
	async hens_warm() {
		world('savanna', { seed: 63, fov: 24, trees: 0, tufts: 160 }); block(-2.3, 0, -1.3, 1, 1, 1, mats.plank); const a = await add('chicken_warm', '_red'), b = await add('chicken_warm'), c = await add('chicken_warm', '_cream'); say('Chickens of warm lands', 'slim, with a high tail, and quick on their feet');
		step = t => { const u = clamp((t - .9) / 1.5), q = ease(t, .9, 2.4); if (t < .9) { F.henStand(a, t); a.at(-1.6, 1, -.6, E - .2); } else if (u < 1) { F.henFlap(a, t); a.at(-1.6 + 1.3 * u, 1 - u * u * .4 - u * .6, -.6, E - .2); } else { F.henStand(a, t, { call: hold(t, 2.9, 3.1, 4.2, 4.5) }); a.at(-.3, 0, -.6, E - .2); } const x = 3.4 - t * 1.9; F.henRun(b, t, 1.9 * 1.6); b.at(x, 0, .8, -E); F.henStand(c, t + 1, { peck: hold(t, .2, .5, 2, 2.3) }); c.at(1.2, 0, -.5, -E + .6); look(.1, 1.2, 5.6, -.15, .8, 0); };
	},
	async hens_cold() {
		world('winter', { seed: 65, fov: 20, trees: 44, tufts: 10, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -9 }); const a = await add('chicken_cold', '_buff'), b = await add('chicken_cold'), c = await add('chicken_cold', '_white'), d = await add('chicken'); d.root.visible = false; say('Chickens of cold lands', 'a round ball of feathers, with a tuft and warm feet');
		step = t => { F.henSit(a, t, hold(t, .4, 1.1, 9, 9.5)); a.at(.1, 0, 0, E - .7); const x = -2.2 + t * .55; F.henWalk(b, t, .55); b.at(x, 0, .8, E - .04); F.henStand(c, t + 2, { preen: hold(t, .6, 1, 3, 3.4), call: hold(t, 3.8, 4, 5, 5.3) }); c.at(1.1, 0, -.4, -E + .8); look(.1, .95, 4.6, 0, .45, 0); };
	},
	async cows() {
		world('summer', { seed: 67, fov: 25, trees: 44, free: (x, z, m) => Math.abs(z) < 3 + m || z > 0 || m > 1 && z > -10 }); const a = await add('cow', '_black'), b = await add('cow'), c = await add('calf'), d = await add('calf', '_cream'), e = await add('cow', '_cream'); say('Cows', 'graze and chew, and their calves jump about');
		step = t => { F.cowStand(a, t, { graze: ease(t, .2, 1) }); a.at(-1, 0, -.9, E + .25); F.cowStand(e, t, { low: hold(t, 1.4, 1.9, 3, 3.5) }); e.at(1.9, 0, -1.3, -E + .5); const x = -4 + t * .95; F.bigWalk(b, t, .95); b.at(x, 0, .9, E - .05); const k = -4.2 + t * 2.1; F.cowRun(c, t, 2.1 * 1.3, 1); c.at(k, 0, 1.9, E - .05); F.cowRun(d, t + .2, 2.1 * 1.3, .5); d.at(k - 1.3, 0, 1.6, E - .05); look(0, 1.9, 8.6, 0, .8, 0); };
	},
	async cows_cold() {
		world('winter', { seed: 69, fov: 25, trees: 50, tufts: 10, free: (x, z, m) => Math.abs(z) < 3 + m || z > 0 || m > 1 && z > -10 }); const a = await add('cow_cold'), b = await add('cow_cold', '_black'), c = await add('calf_cold', '_silver'); say('Cows of cold lands', 'long hair that swings as they walk');
		step = t => { const x = -3 + t * .9; F.bigWalk(a, t, .9); a.at(x, 0, .6, E - .05); F.cowStand(b, t, { graze: 1 }); b.at(1.4, 0, -1.5, -E + .4); F.bigWalk(c, t * 1.3, .9 / 1.3 * 1.0); c.at(x - 1.9, 0, 1.3, E - .05); look(.3, 1.7, 7.4, 0, .85, 0); };
	},
	async cows_warm() {
		plains({ seed: 8, fov: 25, trees: 12 }); const a = await add('cow_warm', '_speckled'), b = await add('cow_warm'), c = await add('calf_warm', '_sand'); say('Cows of warm lands', 'tall horns and a hump');
		step = t => { const x = -3 + t * .95; F.bigWalk(a, t, .95); a.at(x, 0, .6, E - .05); F.cowStand(b, t, { low: hold(t, 1.2, 1.7, 2.8, 3.3) }); b.at(1.5, 0, -1.4, -E + .5); F.cowStand(c, t, { graze: 1 }); c.at(.2, 0, 1.6, E - .5); look(.3, 1.8, 7.6, 0, 1, 0); };
	},
	async mooshrooms() {
		world('summer', { seed: 71, fov: 25, trees: 8, free: (x, z, m) => Math.abs(z) < 3 + m || z > 0 || m > 1 && z > -10 }); const a = await add('mooshroom'), b = await add('mooshroom', '_brown'), c = await add('calf_mooshroom'); say('Mooshrooms', 'their mushrooms bob as they walk');
		step = t => { const x = -3 + t * .95; F.bigWalk(a, t, .95); a.at(x, 0, .5, E - .05); F.cowStand(b, t, { graze: ease(t, .4, 1.2) }); b.at(1.5, 0, -1.4, -E + .5); F.cowRun(c, t, 1.6 * 1.3, .8); c.at(-3.6 + 1.5 * t, 0, 1.7, E - .05); look(.3, 1.8, 7.6, 0, .95, 0); };
	},
	// Still pictures of every design.
	async still(name) {
		if (name.startsWith('row_')) return this.row(name.slice(4));
		const S = { deer: 'fall', bear: 'summer', squirrel: 'fall', hedgehog: 'summer', songbirds: 'spring', geese: 'fall', owl: 'dusk', stork: 'spring' }[name], small = { squirrel: 1, hedgehog: 1, songbirds: 1, owl: 1 }[name];
		world(S, { seed: 31, fov: small ? 20 : 30, free: (x, z, m) => Math.hypot(x, z) < 3 + m || z > 0 || m > 1 && z > -13 });
		if (name === 'deer') { const a = await add('stag'), b = await add('hind'), c = await add('fawn'); a.at(-.7, 0, 0, E - .5); M.deerStand(a, 1); b.at(1.5, 0, -1.4, E - .9); M.deerStand(b, .4, 1); c.at(1.55, 0, .5, PI * .75); M.deerStand(c, 1); look(.6, 1.7, 8.0, .2, 1.4, 0); }
		if (name === 'bear') { const a = await add('bear'); a.at(0, 0, 0, E - .55); M.bearWalk(a, .3); look(.6, 1.5, 6.2, .1, .95, 0); }
		if (name === 'squirrel') { const a = await add('squirrel'), b = await add('squirrel', '_winter'); a.at(-.35, 0, 0, E - .5); M.squirrelEat(a, .5); b.at(.55, 0, -.1, PI * .85); M.squirrelRun(b, 0.07); look(.2, .8, 3.7, .0, .32, 0); }
		if (name === 'hedgehog') { const a = await add('hedgehog'), b = await add('hedgehog'); a.at(-.3, 0, .1, E - .6); M.hedgehogWalk(a, .2); b.at(.5, 0, -.2, 0); M.hedgehogCurl(b, 0, 1); look(.2, .8, 3.4, .0, .2, 0); }
		if (name === 'songbirds') { block(-1.4, 0, -.3, 2.8, .4, .6, mats.bark); let i = 0; for (const n of ['robin', 'blue_tit', 'bullfinch', 'swallow']) { const a = await add(n); a.at(-.63 + i * .42, .4, 0, (i % 2 ? PI * .8 : -PI * .72)); M.songbirdStand(a, i, { look: .3 * (i % 2 ? 1 : -1) }); i++; } look(.1, .9, 3.6, 0, .6, 0); }
		if (name === 'geese') { const a = await add('goose'), b = await add('goose'); a.at(-.75, 0, .2, E - .5); M.gooseStand(a, 1); b.at(.75, 1.0, -.2, PI / 2 + .5); M.gooseFly(b, .03); look(.1, 1.7, 5.8, .1, 1.05, 0); }
		if (name === 'owl') { block(-.9, 0, -.15, .3, .9, .3, mats.plank); const a = await add('barn_owl'), b = await add('barn_owl'); a.at(-.75, .9, 0, PI + .4); M.owlSit(a, 0, -.3); b.at(.6, 1.0, 0, PI * .8); M.owlFly(b, .06, 1, 2.9, -.35); look(.1, 1.5, 4.9, .05, 1.2, 0); }
		if (name === 'stork') { const a = await add('stork'), b = await add('stork'); a.at(-1.1, 0, .2, E - .5); M.storkClatter(a, 1, 0); b.at(1.1, 1.0, -.6, PI * .7); M.storkFly(b, .05, 1, 1.9); look(.1, 1.7, 7.4, .15, 1.45, 0); }
		step = () => {};
	},
	// All looks of one animal beside each other.
	async row(name) {
		const R = { deer: [['stag', '', '_dark', '_pale', '_white'], 1.9, M.deerStand], deer_winter: [['stag', '_winter', '_dark_winter', '_pale_winter', '_white_winter'], 1.9, M.deerStand], hinds: [['hind', '', '_dark', '_pale', '_white'], 1.6, M.deerStand], young: [['', 'buck', 'buck_dark', 'fawn', 'fawn_dark', 'fawn_pale', 'fawn_white'], 1.5, M.deerStand],
			bear: [['bear', '', '_cinnamon', '_black', '_spirit'], 2.2, a => M.bearWalk(a, .3)], squirrel: [['squirrel', '', '_winter', '_gray', '_gray_winter', '_black', '_white'], .62, M.squirrelEat], hedgehog: [['hedgehog', '', '_blond', '_dark', '_white'], .62, a => M.hedgehogWalk(a, .2)],
			birds: [['', 'great_tit', 'goldfinch', 'chaffinch', 'chaffinch_female', 'sparrow', 'sparrow_female'], .4, M.songbirdStand], birds2: [['', 'blackbird', 'blackbird_female', 'cardinal', 'cardinal_female', 'bullfinch', 'bullfinch_female'], .4, M.songbirdStand],
			goose: [['goose', '', '_canada', '_barnacle', '_snow'], 1.1, M.gooseStand], goose_fly: [['goose', '', '_canada', '_barnacle', '_snow'], 2.6, a => M.gooseFly(a, .03)], owl: [['barn_owl', '', '_dark', '_white'], .6, a => M.owlSit(a, 0, 0)], owl_fly: [['barn_owl', '', '_dark', '_white'], 1.9, a => M.owlFly(a, .06, 1, 2.9, -.35)], close: [['', 'moose', 'seal', 'puffin', 'adelie', 'emperor', 'arctic_hare'], 1.9, (a, t) => a.name === 'moose' ? M.mooseCall(a, 2) : a.name === 'seal' ? M.sealLie(a, 1, { bow: 1 }) : a.name === 'puffin' ? M.puffinStand(a, 1, { fish: true }) : a.name === 'adelie' ? M.penguinSlide(a, 1) : a.name === 'emperor' ? M.penguinStand(a, 1, { call: 1 }) : M.hareSit(a, 1, { up: 1 })], moose: [['', 'moose', 'moose_cow', 'moose_calf', 'moose_dark', 'moose_cow_tawny', 'moose_white'], 2.6, a => M.mooseStand(a, 1)], penguins: [['', 'emperor', 'king', 'adelie', 'rockhopper', 'penguin_chick'], .95, M.penguinStand], seal: [['seal', '', '_dark', '_sandy', '_silver', '_pup'], 2.1, a => M.sealLie(a, 1)],
			puffin: [['puffin', '', '_winter'], .8, M.puffinStand], hare: [['arctic_hare', '', '_blue', '_winter', '_blue_winter'], .95, M.hareSit], faces: [['', 'snowy_owl', 'puffin', 'penguin_chick', 'snowy_owl_speckled'], .8, (a, t) => a.name === 'puffin' ? M.puffinStand(a, 1, { fish: true }) : a.p.left_shin ? M.penguinStand(a, 1) : M.snowySit(a, .1)], snowy: [['snowy_owl', '', '_speckled', '_dark'], .8, a => M.snowySit(a, 1, { look: .35 })],
			crocodile: [['crocodile', '', '_dark', '_sandy', '_white'], 4.4, (a, t, i) => M.crocLie(a, 1, { gape: i === 1 ? 1 : 0 })], croc_walk: [['', 'crocodile', 'crocodile_young'], 5, a => M.crocWalk(a, .3)], otter: [['otter', '', '_dark', '_silver', '_pup'], 1.5, (a, t, i) => M.otterStand(a, 1, { up: i === 1 ? 1 : 0, fish: i === 2 })], beaver: [['beaver', '', '_dark', '_golden'], 1.7, (a, t, i) => M.beaverStand(a, 1, { stick: i === 1, gnaw: i === 2 ? 1 : 0 })],
			ducks: [['', 'duck', 'duck_hen', 'mandarin', 'duck_mandarin_hen', 'duck_teal', 'duck_teal_hen'], .85, (a, t, i) => M.duckWalk(a, .1, .5, { skin: a.skin })], ducklings: [['duckling', '', '_mandarin', '_teal'], .5, a => M.duckWalk(a, .1)], duck_fly: [['', 'duck', 'mandarin', 'duck_teal_hen'], 1.6, a => M.duckFly(a, .01, { skin: a.skin })], swan: [['', 'swan', 'swan_black', 'swan_necked', 'cygnet', 'cygnet_black'], 1.7, (a, t, i) => a.name === 'cygnet' ? M.swanWalk(a, .1, .4) : M.swanWalk(a, .2)], swan_fly: [['', 'swan', 'swan_black', 'swan_necked'], 4.6, a => M.swanFly(a, .03)],
			heron: [['heron', '', '_egret', '_purple'], 1.7, (a, t, i) => M.heronStand(a, 1, { one: i === 1 ? 1 : 0, aim: i === 2 ? 1 : 0 })], heron_fly: [['heron', '', '_egret', '_purple'], 4, a => M.heronFly(a, .05)], king: [['kingfisher', '', '_belted', '_ruddy'], .55, (a, t, i) => M.kingSit(a, .1, { fish: i === 1 })], king_fly: [['kingfisher', '', '_belted', '_ruddy'], .9, a => M.kingFly(a, .01)],
			whales: [['', 'humpback', 'blue_whale', 'sperm_whale'], 17, a => M.whaleSwim(a, 1)], humpback: [['humpback', '', '_white'], 14, (a, t, i) => M.whaleSwim(a, 1, 1, 0, { lunge: i })], orcas: [['', 'orca', 'orca_cow', 'orca_old', 'orca_cow_white'], 5.4, (a, t, i) => M.whaleSwim(a, 1, 1, 0, { rate: 2, jaw: i === 2 ? .4 : 0 })],
			sharks: [['', 'great_white', 'hammerhead', 'reef_shark', 'whale_shark'], 6.2, (a, t, i) => M.sharkSwim(a, 1, 1, 0, { bite: 0 })], sharks2: [['', 'great_white_dark', 'great_white_bronze', 'hammerhead_gray', 'reef_shark_silver'], 4.6, (a, t, i) => M.sharkSwim(a, 1, 1, 0, { bite: i === 1 ? 1 : 0 })], rays: [['', 'manta', 'manta_black', 'eagle_ray', 'stingray', 'stingray_blue'], 4.6, (a, t, i) => M.rayFly(a, .7 + i, { ripple: i > 2 ? 1 : 0, roll: -.25, climb: -.35 })],
			jellies: [['', 'moon_jelly', 'moon_jelly_blue', 'lion_jelly', 'lion_jelly_gold', 'sting_jelly', 'sting_jelly_amber'], 1.5, (a, t, i) => M.jellyPulse(a, .5 + i * .4)], seahorses: [['seahorse', '', '_orange', '_purple', '_pink', '_green', '_white'], .55, (a, t, i) => M.seahorseSwim(a, 1 + i, { hold: i % 2 })],
			elephants: [['', 'elephant', 'elephant_cow', 'elephant_calf', 'elephant_cow_dusty', 'elephant_dark', 'elephant_cow_white'], 5.6, (a, t, i) => i === 1 ? V.elephantStand(a, 1.3, { eat: 1 }) : i === 4 ? V.elephantStand(a, 1, { up: 1, out: 1 }) : V.elephantWalk(a, .4 + i * .3)], giraffes: [['', 'giraffe', 'giraffe_dark', 'giraffe_calf', 'giraffe_golden', 'giraffe_white'], 4.6, (a, t, i) => i === 1 ? V.giraffeStand(a, 1, { drink: 1 }) : V.giraffeWalk(a, .3 + i * .3)],
			zebras: [['', 'zebra', 'zebra_brown', 'zebra_foal', 'zebra_golden', 'zebra_dotted'], 2.4, (a, t, i) => i === 1 ? V.zebraStand(a, 1, { graze: 1 }) : i === 3 ? V.zebraRun(a, .1) : V.zebraWalk(a, .3 + i * .2)], lions: [['', 'lion', 'lioness', 'lion_cub', 'lion_dark', 'lioness_pale', 'lion_white'], 2.3, (a, t, i) => i === 1 ? V.lionLie(a, 1) : i === 3 ? V.lionStand(a, 1, { roar: 1 }) : i === 4 ? V.lionRun(a, .12) : V.lionWalk(a, .3 + i * .2)],
			rhinos: [['', 'rhino', 'rhino_dark', 'rhino_calf', 'rhino_mud', 'rhino_white'], 3.5, (a, t, i) => i === 1 ? V.rhinoRun(a, .2) : i === 3 ? V.rhinoStand(a, 1, { graze: 1 }) : V.rhinoWalk(a, .3 + i * .2)], flamingos: [['flamingo', '', '_pale', '_scarlet', '_grey'], 1.5, (a, t, i) => V.flamingoStand(a, 1, { one: i === 0 ? 1 : 0, feed: i === 1 ? 1 : 0, high: i === 2 ? 1 : 0 })], flamingo_fly: [['flamingo', '', '_pale', '_scarlet'], 3.4, a => V.flamingoFly(a, .03)],
			toucans: [['toucan', '', '_rainbow', '_chestnut', '_red'], .75, (a, t, i) => V.toucanSit(a, .2, { toss: i === 1 ? .4 : 0 })], toucan_fly: [['toucan', '', '_rainbow'], 1.3, a => V.toucanFly(a, .02)], peacocks: [['', 'peacock', 'peahen', 'peacock_green', 'peacock_white'], 2.9, (a, t, i) => V.peacockStand(a, 1, { fan: i === 2 ? 1 : 0, peck: i === 1 ? 1 : 0 })], fans: [['peacock', '', '_white'], 3.4, a => V.peacockStand(a, 1, { fan: 1 })],
			all1: [['', 'elephant', 'giraffe', 'rhino', 'elephant_calf'], 5, (a, t, i) => [() => V.elephantStand(a, 1, { up: .9, out: 1 }), () => V.giraffeStand(a, 1), () => V.rhinoWalk(a, .3), () => V.elephantStand(a, 1)][i]()], near1: [['', 'elephant', 'rhino'], 5.4, (a, t, i) => i ? V.rhinoStand(a, 1) : V.elephantStand(a, 1)], near2: [['', 'lion', 'lioness', 'zebra'], 2.3, (a, t, i) => i === 2 ? V.zebraStand(a, 1) : V.lionStand(a, 1)], near3: [['', 'flamingo', 'flamingo_scarlet', 'flamingo_pale'], 1.7, (a, t, i) => V.flamingoStand(a, 1, { one: i === 0 ? 1 : 0, high: i === 1 ? 1 : 0 })], near4: [['', 'giraffe', 'giraffe_calf'], 4, a => V.giraffeStand(a, 1)],
			eagle: [['eagle', '', '_bald', '_sea', '_white'], 1.25, (a, t, i) => B.eagleSit(a, 1 + i, { call: i === 1 ? 1 : 0 })], eagle_fly: [['eagle', '', '_bald', '_sea'], 4.6, (a, t, i) => B.eagleFly(a, .04, { beat: i ? 0 : 1, fish: i === 1 })], pecker: [['woodpecker', '', '_green', '_pileated', '_redhead'], .62, (a, t, i) => B.peckerSit(a, 1 + i)], pecker_fly: [['woodpecker', '', '_green', '_pileated', '_redhead'], 1.05, (a, t, i) => B.peckerFly(a, .1 + .13 * i)], eagle_air: [['eagle', '', '_bald', '_sea', '_bald'], 3.6, (a, t, i) => B.eagleFly(a, .2, [{ beat: 0 }, { beat: 1, fish: true }, { dive: 1 }, { grab: 1, beat: 1 }][i])],
			badger: [['', 'badger', 'badger_brown', 'badger_cub', 'badger_honey', 'badger_white'], 1.5, (a, t, i) => i === 1 ? B.badgerDig(a, 1, 1) : B.badgerWalk(a, .2 + i * .2)], raccoon: [['raccoon', '', '_dark', '_red', '_white'], 1.5, (a, t, i) => i === 1 ? B.raccoonSit(a, 1, { eat: 1 }) : i === 3 ? B.raccoonStand(a, 1, { up: 1 }) : B.raccoonWalk(a, .2 + i * .2)],
			lynx: [['', 'lynx', 'lynx_gray', 'lynx_kitten', 'lynx_bobcat', 'lynx_white'], 1.6, (a, t, i) => i === 1 ? B.lynxSit(a, 1) : i === 3 ? B.lynxRun(a, .1) : B.lynxWalk(a, .2 + i * .2)], boar: [['', 'boar', 'boar_sow', 'boarlet', 'boar_dark', 'boar_sow_red', 'boar_spotted'], 1.9, (a, t, i) => i === 1 ? B.boarRoot(a, 1, 1) : i === 3 ? B.boarRun(a, .1) : B.boarWalk(a, .2 + i * .2)],
			cows: [['cow', '', '_black', '_cream', '_red'], 2, (a, t, i) => i === 1 ? F.cowStand(a, 1, { graze: 1 }) : F.bigWalk(a, .2 + i * .2)], cows_cold: [['cow_cold', '', '_black', '_silver', '_dun'], 2, (a, t, i) => i === 1 ? F.cowStand(a, 1, { graze: 1 }) : F.bigWalk(a, .2 + i * .2)], cows_warm: [['cow_warm', '', '_gray', '_speckled', '_sand'], 2, (a, t, i) => i === 1 ? F.cowStand(a, 1, { graze: 1 }) : F.bigWalk(a, .2 + i * .2)],
			calves: [['', 'mooshroom', 'mooshroom_brown', 'calf_mooshroom', 'calf', 'calf_cold', 'calf_warm'], 1.7, (a, t, i) => i === 4 ? F.cowRun(a, .1) : F.bigWalk(a, .2 + i * .2)],
			hens: [['chicken', '', '_brown', '_black', '_speckled'], .95, (a, t, i) => i === 1 ? F.henStand(a, 1.02, { peck: 1 }) : i === 2 ? F.henWalk(a, .2) : F.henStand(a, 1 + i)], hens_cold: [['chicken_cold', '', '_buff', '_white', '_dark'], .95, (a, t, i) => i === 1 ? F.henSit(a, 1) : i === 2 ? F.henWalk(a, .2) : F.henStand(a, 1 + i)], hens_warm: [['chicken_warm', '', '_red', '_dark', '_cream'], .95, (a, t, i) => i === 3 ? F.henFlap(a, .05) : i === 2 ? F.henRun(a, .05) : F.henStand(a, 1 + i)],
			stork: [['stork', '', '_black'], 1.3, a => M.storkClatter(a, 1, 0)] }[name];
		const [[base, ...skins], gap, pose] = R, wide = gap * skins.length; world('summer', { seed: 31, fov: ['owl', 'stork', 'moose', 'penguins', 'puffin', 'snowy', 'hare', 'swan', 'heron'].includes(name) ? 30 : name[0] === 'b' && name[1] === 'i' ? 13 : 20, tufts: 0, trees: 20, fog: wide > 20 ? [60, 200] : undefined, free: (x, z, m) => z > -14 });
		for (let i = 0; i < skins.length; i++) { const [, n, k] = skins[i] === 'great_white' ? [0, 'great_white', ''] : base ? [0, base, skins[i]] : skins[i].match(/^(.*?)((?:_female|_dark|_pale|_white|_tawny|_speckled|_hen|_teal|_mandarin_hen|_teal_hen|_black|_necked|_old|_gray|_bronze|_blue|_gold|_amber|_dusty|_golden|_scarlet|_brown|_dotted|_mud|_green|_bobcat|_honey|_red|_spotted)?)$/); const a = await add(n, k); a.skin = k; a.at((i - (skins.length - 1) / 2) * gap, 0, 0, name.startsWith('bird') || name === 'owl' ? (i % 2 ? PI * .78 : -PI * .78) : E - .55); pose(a, 1, i); }
		const d = wide * (['crocodile', 'croc_walk', 'otter', 'beaver', 'ducks', 'ducklings', 'duck_fly', 'swan_fly', 'heron_fly', 'king_fly', 'king', 'whales', 'humpback', 'orcas', 'sharks', 'sharks2', 'rays', 'elephants', 'giraffes', 'zebras', 'lions', 'rhinos', 'flamingo_fly', 'toucan_fly', 'fans', 'peacocks', 'flamingos', 'toucans', 'near1', 'near2', 'near3', 'near4', 'eagle_fly', 'eagle', 'pecker', 'pecker_fly', 'badger', 'raccoon', 'lynx', 'boar', 'cows', 'cows_cold', 'cows_warm', 'calves', 'hens', 'hens_cold', 'hens_warm'].includes(name) ? 1.05 : name === 'swan' ? .8 : name === 'heron' ? 1.3 : 1.75); const q = { hens: 1.35, hens_cold: 1.5, hens_warm: 1.5, near3: 2.1, near1: 1.7, near2: 1.3, flamingos: 1.6, near4: 2, giraffes: 1.3, elephants: 1.25, zebras: 1.25, lions: 1.25, rhinos: 1.25, peacocks: 1.2, toucans: 1.2, eagle: 1.5, pecker: 1.5, badger: 1.25, raccoon: 1.3, lynx: 1.3, boar: 1.25 }[name] || 1; look(0, d * .2 * q, d * q, 0, name === "near4" ? 2.7 : name === "flamingos" || name === "near3" ? 1.25 : wide * .11, 0); step = () => {};
	},
};
window.shot = async (n, arg) => { await shots[n](arg); };
window.frame = t => { step(t); herd.forEach(a => a.settle()); gl.render(scene, cam); };
window.ready = true;
// How far a standing foot slips, in blocks, at worst: must stay near zero.
window.slip = async (name, move, speed) => { world('summer'); const a = await add(name); let worst = 0; const last = {};
	for (let i = 0; i < 400; i++) { const t = i / 100; a.at(t * speed, 0, 0, E); (M[move] || V[move] || B[move])(a, t, speed); a.root.updateMatrixWorld(true);
		for (const l of ['left_hind', 'left_front', 'right_hind', 'right_front', 'left', 'right']) { if (!a.p[l + '_foot']) continue; const p = a.p[l + '_foot'].getWorldPosition(new T.Vector3()), low = p.y < a.scale * (24 - a.stand(l)[1]) / 16 + .004; if (low && last[l]) worst = Math.max(worst, Math.abs(p.x - last[l].x)); last[l] = low ? p : null; } }
	return worst; };
