package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Boxes and beams that wear the textures of blocks, one block of texture for one block of size. So whatever is built from
 * them fits any resource pack. x is to the left, y up and z ahead, in blocks.
 */
abstract class Timber {
	static final int WHITE = 0xFFFFFFFF;
	static final int DARK = 0xFFA89C92;
	static final int DARKER = 0xFF80756C;
	static final int ROPE = 0xFFB08C58;

	private final PoseStack.Pose pose;
	private final VertexConsumer out;
	private final Deque<Matrix4f> stack = new ArrayDeque<>();
	Matrix4f at = new Matrix4f();
	int light;

	Timber(PoseStack.Pose pose, VertexConsumer out, int light) {
		this.pose = pose;
		this.out = out;
		this.light = light;
	}

	final void push() {
		stack.push(new Matrix4f(at));
	}

	final void pop() {
		at = stack.pop();
	}

	/** A square beam from one point to another. */
	final void beam(TextureAtlasSprite skin, int color, float x0, float y0, float z0, float x1, float y1, float z1, float thick) {
		Vector3f way = new Vector3f(x1 - x0, y1 - y0, z1 - z0);
		float length = way.length();
		if (length < 0.001f) {
			return;
		}
		push();
		at.translate(x0, y0, z0).rotateY((float) Math.atan2(way.x, way.z)).rotateX((float) -Math.asin(way.y / length));
		float t = thick / 2;
		box(skin, color, -t, -t, 0, t, t, length);
		pop();
	}

	/** A box whose faces repeat the texture, one block of it for each block. */
	final void box(TextureAtlasSprite skin, int color, float x0, float y0, float z0, float x1, float y1, float z1) {
		float w = x1 - x0;
		float h = y1 - y0;
		float d = z1 - z0;
		// Long faces are cut where the texture starts over. The grain runs along x or z.
		for (float a = 0; a < d - 0.0001f; a += 1) {
			float za = z0 + a;
			float zb = Math.min(z1, za + 1);
			for (float b = 0; b < h - 0.0001f; b += 1) {
				float ya = y0 + b;
				float yb = Math.min(y1, ya + 1);
				quad(skin, color, x1, yb, zb, x1, ya, zb, x1, ya, za, x1, yb, za, 0, 0, zb - za, yb - ya, true);
				quad(skin, color, x0, yb, za, x0, ya, za, x0, ya, zb, x0, yb, zb, 0, 0, zb - za, yb - ya, true);
			}
			for (float b = 0; b < w - 0.0001f; b += 1) {
				float xa = x0 + b;
				float xb = Math.min(x1, xa + 1);
				quad(skin, color, xa, y1, za, xa, y1, zb, xb, y1, zb, xb, y1, za, 0, 0, zb - za, xb - xa);
				quad(skin, color, xb, y0, za, xb, y0, zb, xa, y0, zb, xa, y0, za, 0, 0, zb - za, xb - xa);
			}
		}
		for (float b = 0; b < w - 0.0001f; b += 1) {
			float xa = x0 + b;
			float xb = Math.min(x1, xa + 1);
			for (float c = 0; c < h - 0.0001f; c += 1) {
				float ya = y0 + c;
				float yb = Math.min(y1, ya + 1);
				quad(skin, color, xa, yb, z1, xa, ya, z1, xb, ya, z1, xb, yb, z1, 0, 0, xb - xa, yb - ya, true);
				quad(skin, color, xb, yb, z0, xb, ya, z0, xa, ya, z0, xa, yb, z0, 0, 0, xb - xa, yb - ya, true);
			}
		}
	}

	/** A box with one part of a texture on its four sides and another on top and bottom, in pixels. */
	final void region(TextureAtlasSprite skin, float x0, float y0, float z0, float x1, float y1, float z1, int u0, int v0, int u1, int v1, int tu0, int tv0, int tu1, int tv1) {
		float a = u0 / 16f;
		float b = v0 / 16f;
		float c = u1 / 16f;
		float d = v1 / 16f;
		quad(skin, WHITE, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, a, b, c, d, true);
		quad(skin, WHITE, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, a, b, c, d, true);
		quad(skin, WHITE, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, a, b, c, d, true);
		quad(skin, WHITE, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, a, b, c, d, true);
		quad(skin, WHITE, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, tu0 / 16f, tv0 / 16f, tu1 / 16f, tv1 / 16f);
		quad(skin, WHITE, x1, y0, z0, x1, y0, z1, x0, y0, z1, x0, y0, z0, tu0 / 16f, tv0 / 16f, tu1 / 16f, tv1 / 16f);
	}

	final void quad(TextureAtlasSprite skin, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
			float u0, float v0, float u1, float v1) {
		quad(skin, color, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, u0, v0, u1, v1, false);
	}

	/**
	 * Four corners, counterclockwise from outside. The first edge runs along v when upright, along u otherwise.
	 */
	final void quad(TextureAtlasSprite skin, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
			float u0, float v0, float u1, float v1, boolean upright) {
		Vector3f a = at.transformPosition(ax, ay, az, new Vector3f());
		Vector3f b = at.transformPosition(bx, by, bz, new Vector3f());
		Vector3f c = at.transformPosition(cx, cy, cz, new Vector3f());
		Vector3f d = at.transformPosition(dx, dy, dz, new Vector3f());
		Vector3f n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
		if (n.lengthSquared() < 1e-12f) {
			return;
		}
		n.normalize();
		float ua = skin.getU(Math.min(u0, 1));
		float ub = skin.getU(Math.min(u1, 1));
		float va = skin.getV(Math.min(v0, 1));
		float vb = skin.getV(Math.min(v1, 1));
		vertex(a, n, color, ua, va);
		vertex(b, n, color, upright ? ua : ub, upright ? vb : va);
		vertex(c, n, color, ub, vb);
		vertex(d, n, color, upright ? ub : ua, upright ? va : vb);
	}

	final void vertex(Vector3f p, Vector3f n, int color, float u, float v) {
		out.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
	}
}
