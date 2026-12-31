// Builds a creature from its file and moves it. The same numbers go into the game: all poses are plain turns of parts,
// and legs find their own bend from where the foot stands, so that no foot ever slides over the ground.
import * as T from 'three';
export const PI = Math.PI, sin = Math.sin, cos = Math.cos;
export const frac = v => v - Math.floor(v), clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
export const mix = (a, b, k) => a + (b - a) * k;
export const ease = (v, a = 0, b = 1) => { v = clamp((v - a) / (b - a)); return v * v * v * (v * (v * 6 - 15) + 10); };
/** Up between a and b, down between c and d. */
export const hold = (t, a, b, c, d) => ease(t, a, b) * (1 - ease(t, c, d));

const loader = new T.TextureLoader();
export const texture = url => new Promise((ok, no) => loader.load(url, t => { t.magFilter = t.minFilter = T.NearestFilter; t.generateMipmaps = false; t.colorSpace = T.SRGBColorSpace; ok(t); }, undefined, no));

function boxGeometry(b, W, H) {
	const [w, h, d] = b.size, [u, v] = b.uv, g = b.grow || 0;
	const x0 = b.from[0] - g, y0 = b.from[1] - g, z0 = b.from[2] - g, x1 = b.from[0] + w + g, y1 = b.from[1] + h + g, z1 = b.from[2] + d + g;
	const pos = [], uv = [], nor = [], idx = [];
	const face = (o, a, c, n, fx, fy, fw, fh) => {
		if (!fw || !fh) return;
		const i = pos.length / 3;
		for (const [p, q] of [[0, 0], [1, 0], [1, 1], [0, 1]]) {
			pos.push(o[0] + a[0] * p + c[0] * q, o[1] + a[1] * p + c[1] * q, o[2] + a[2] * p + c[2] * q);
			nor.push(...n); uv.push((fx + fw * p) / W, 1 - (fy + fh * q) / H);
		}
		const cr = new T.Vector3(...a).cross(new T.Vector3(...c)).dot(new T.Vector3(...n));
		cr > 0 ? idx.push(i, i + 1, i + 2, i, i + 2, i + 3) : idx.push(i, i + 2, i + 1, i, i + 3, i + 2);
	};
	const X = x1 - x0, Y = y1 - y0, Z = z1 - z0;
	face([x0, y0, z1], [0, 0, -Z], [0, Y, 0], [-1, 0, 0], u, v + d, d, h);
	face([x0, y0, z0], [X, 0, 0], [0, Y, 0], [0, 0, -1], u + d, v + d, w, h);
	face([x1, y0, z0], [0, 0, Z], [0, Y, 0], [1, 0, 0], u + d + w, v + d, d, h);
	face([x1, y0, z1], [-X, 0, 0], [0, Y, 0], [0, 0, 1], u + 2 * d + w, v + d, w, h);
	face([x0, y0, z1], [X, 0, 0], [0, 0, -Z], [0, -1, 0], u + d, v, w, d);
	face([x0, y1, z1], [X, 0, 0], [0, 0, -Z], [0, 1, 0], u + d + w, v, w, d);
	const geo = new T.BufferGeometry();
	geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3)); geo.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
	geo.setAttribute('normal', new T.Float32BufferAttribute(nor, 3)); geo.setIndex(idx);
	return geo;
}

const SCALE = { hollow_reaper: 1.45, young: .3, king: 1.25, turkey: 1.25, player: .94 };
export class Creature {
	/** at: place in blocks, yaw: 0 looks towards low z. */
	static async load(name, skin = '', shape = null, tex = null) {
		const a = new Creature(), j = shape || await (await fetch(`/models/${name}.json`)).json();
		const map = await texture(tex || `/models/${name}${skin}.png`);
		const mat = new T.MeshLambertMaterial({ map, alphaTest: .5, emissive: 0xffffff, emissiveIntensity: .8, emissiveMap: await texture(`/models/${name}_glow.png`) });
		a.name = name; a.scale = SCALE[name] || 1; j.scale = a.scale; a.mat = mat; a.p = {}; a.rest = {};
		a.root = new T.Group(); a.flip = new T.Group(); a.root.add(a.flip);
		a.flip.rotation.z = PI; a.flip.position.y = 24 * j.scale / 16; a.flip.scale.setScalar(j.scale / 16);
		for (const p of j.parts) {
			const g = new T.Group(); g.rotation.order = 'ZYX';
			g.position.set(...p.at); g.rotation.set(...p.turn);
			for (const b of p.boxes) { const m = new T.Mesh(boxGeometry(b, j.width, j.height), mat); m.castShadow = m.receiveShadow = true; g.add(m); }
			(p.parent ? a.p[p.parent] : a.flip).add(g);
			a.p[p.name] = g; a.rest[p.name] = { at: [...p.at], turn: [...p.turn], parent: p.parent };
		}
		a.reset(); return a;
	}
	reset() { for (const n in this.p) { const r = this.rest[n]; this.p[n].position.set(...r.at); this.p[n].rotation.set(...r.turn); this.p[n].scale.setScalar(1); this.p[n].visible = true; } }
	turn(n, x = 0, y = 0, z = 0) { const g = this.p[n]; if (g) { g.rotation.x += x; g.rotation.y += y; g.rotation.z += z; } }
	move(n, x = 0, y = 0, z = 0) { const g = this.p[n]; if (g) { g.position.x += x; g.position.y += y; g.position.z += z; } }
	both(f) { f('left', 1); f('right', -1); }
	at(x, y, z, yaw = 0) { this.root.position.set(x, y, z); this.root.rotation.y = yaw; }
	/** Puts the foot of a leg at a place in the animal's own space (y down, ground 24), knees forward or back. */
	foot(leg, x, y, z, pitch, forward) {
		const up = this.p[leg], low = this.p[leg + '_low'], ft = this.p[leg + '_foot'];
		const a = low.position.y, b = ft.position.y;
		this.root.updateMatrixWorld(true);
		const v = new T.Vector3(x, y, z).applyMatrix4(this.flip.matrixWorld);
		up.parent.worldToLocal(v).sub(up.position);
		const side = Math.atan2(-v.x, v.y); // legs spread a little to reach a foot beside them
		const vy = Math.hypot(v.x, v.y), L = clamp(Math.hypot(vy, v.z), Math.abs(a - b) + .5, a + b - .02), phi = Math.atan2(v.z, vy);
		const A = Math.acos(clamp((a * a + L * L - b * b) / (2 * a * L), -1, 1)), K = PI - Math.acos(clamp((a * a + b * b - L * L) / (2 * a * b), -1, 1));
		const s = forward ? -1 : 1;
		up.rotation.set(phi + s * A, 0, side); low.rotation.set(-s * K, 0, 0);
		let sum = 0; for (let g = low; g && g !== this.flip; g = g.parent) sum += g.rotation.x;
		ft.rotation.set(pitch - sum, 0, 0);
	}
	/** Where a foot stands when the animal just stands. */
	stand(leg) {
		let x = 0, y = 0, z = 0;
		for (let n = leg + '_foot'; n; n = this.rest[n].parent) { const r = this.rest[n].at; x += r[0]; y += r[1]; z += r[2]; }
		return [x, y, z];
	}
}
