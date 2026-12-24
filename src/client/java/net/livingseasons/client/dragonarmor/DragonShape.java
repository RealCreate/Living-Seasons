package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Builds scales, spikes and wings in the space of a player model: sixteenths of a block, x to the wearer's left, y down and z
 * to the back. The texture is textures/entity/dragon_armor.png from tools/dragonarmor/build_dragon_armor.py, which knows the
 * same places in it.
 */
abstract class DragonShape {
	/** A part of the texture: left, top, width and height, in pixels. */
	record Skin(int u, int v, int w, int h) {
	}

	private static final float WIDTH = 64;
	private static final float HEIGHT = 128;
	static final Skin SCALES = new Skin(0, 0, 32, 32);
	static final Skin HORN = new Skin(32, 0, 16, 16);
	static final Skin SHARD = new Skin(48, 0, 16, 16);
	static final Skin BONE = new Skin(32, 16, 16, 16);
	static final Skin SEAM = new Skin(48, 16, 16, 16);
	static final Skin MEMBRANE = new Skin(0, 32, 32, 32);
	static final Skin INNER = new Skin(32, 32, 32, 32);
	/** The same without a color of their own, for those of the seven kinds. */
	static final Skin PALE_SCALES = new Skin(0, 64, 32, 32);
	static final Skin PALE_HORN = new Skin(32, 64, 16, 16);
	static final Skin PALE_LIGHT = new Skin(48, 64, 16, 16);

	static final int WHITE = 0xFFFFFFFF;

	private final PoseStack.Pose pose;
	private final VertexConsumer out;
	private final int light;
	private final int overlay;
	private final Deque<Matrix4f> stack = new ArrayDeque<>();
	Matrix4f at = new Matrix4f();
	/** What everything that is drawn in white is drawn in instead. */
	int wash = WHITE;

	DragonShape(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		this.pose = pose;
		this.out = out;
		this.light = light;
		this.overlay = overlay;
	}

	void push() {
		stack.push(new Matrix4f(at));
	}

	void pop() {
		at = stack.pop();
	}

	/** A box with a pixel of texture for each sixteenth of a block. */
	void box(Skin skin, int color, float x0, float y0, float z0, float x1, float y1, float z1) {
		spike(skin, color, x0, y0, z0, x1, y1, z1, 1f, 0, 0);
	}

	/** A box that gets thinner toward its top, where the smaller end is moved by dx and dz. tip 1 is a plain box, 0 a point. */
	void spike(Skin skin, int color, float x0, float y0, float z0, float x1, float y1, float z1, float tip, float dx, float dz) {
		float cx = (x0 + x1) / 2 + dx;
		float cz = (z0 + z1) / 2 + dz;
		float hx = (x1 - x0) / 2 * tip;
		float hz = (z1 - z0) / 2 * tip;
		Vector3f[] top = {p(cx - hx, y0, cz - hz), p(cx + hx, y0, cz - hz), p(cx + hx, y0, cz + hz), p(cx - hx, y0, cz + hz)};
		Vector3f[] low = {p(x0, y1, z0), p(x1, y1, z0), p(x1, y1, z1), p(x0, y1, z1)};
		float w = x1 - x0;
		float h = y1 - y0;
		float d = z1 - z0;
		for (int i = 0; i < 4; i++) {
			int j = (i + 1) % 4;
			face(skin, color, top[i], top[j], low[j], low[i], i % 2 == 0 ? w : d, h);
		}
		if (tip > 0.05f) {
			face(skin, color, top[3], top[2], top[1], top[0], w * tip, d * tip);
		}
		face(skin, color, low[0], low[1], low[2], low[3], w, d);
	}

	/** A limb with four sides from one point to another, both in model space, thick at the start and thinner at the end. */
	void limb(Skin skin, int color, Vector3f from, Vector3f to, float thick, float thin) {
		Vector3f way = new Vector3f(to).sub(from);
		float length = way.length();
		if (length < 0.01f) {
			return;
		}
		way.div(length);
		Vector3f side = Math.abs(way.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
		side.cross(way).normalize();
		Vector3f up = new Vector3f(way).cross(side);
		Vector3f[] a = new Vector3f[4];
		Vector3f[] b = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			float s = i == 0 || i == 3 ? -0.5f : 0.5f;
			float t = i < 2 ? -0.5f : 0.5f;
			a[i] = new Vector3f(from).add(side.x * s * thick + up.x * t * thick, side.y * s * thick + up.y * t * thick, side.z * s * thick + up.z * t * thick);
			b[i] = new Vector3f(to).add(side.x * s * thin + up.x * t * thin, side.y * s * thin + up.y * t * thin, side.z * s * thin + up.z * t * thin);
		}
		for (int i = 0; i < 4; i++) {
			int j = (i + 1) % 4;
			face(skin, color, b[i], b[j], a[j], a[i], thick, length);
		}
		face(skin, color, a[0], a[1], a[2], a[3], thick, thick);
		if (thin > 0.1f) {
			face(skin, color, b[3], b[2], b[1], b[0], thin, thin);
		}
	}

	Vector3f p(float x, float y, float z) {
		return at.transformPosition(x, y, z, new Vector3f());
	}

	/** Four corners as they follow each other when seen from inside. */
	private void face(Skin skin, int color, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float w, float h) {
		float u0 = skin.u;
		float v0 = skin.v;
		float u1 = u0 + Math.clamp(w, 1, skin.w);
		float v1 = v0 + Math.clamp(h, 1, skin.h);
		quad(color, b, a, d, c, u1, v0, u0, v0, u0, v1, u1, v1, false);
	}

	/** Four corners with their places in the texture, in pixels. */
	void quad(int color, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float ua, float va, float ub, float vb, float uc, float vc, float ud, float vd, boolean bothSides) {
		Vector3f n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
		if (n.lengthSquared() < 1e-9f) {
			return;
		}
		n.normalize();
		vertex(a, n, color, ua, va);
		vertex(b, n, color, ub, vb);
		vertex(c, n, color, uc, vc);
		vertex(d, n, color, ud, vd);
		if (bothSides) {
			n.negate();
			vertex(d, n, color, ud, vd);
			vertex(c, n, color, uc, vc);
			vertex(b, n, color, ub, vb);
			vertex(a, n, color, ua, va);
		}
	}

	private void vertex(Vector3f p, Vector3f n, int color, float u, float v) {
		out.addVertex(pose, p.x / 16, p.y / 16, p.z / 16).setColor(color == WHITE ? wash : color).setUv(u / WIDTH, v / HEIGHT).setOverlay(overlay).setLight(light).setNormal(pose, n.x, n.y, n.z);
	}
}
