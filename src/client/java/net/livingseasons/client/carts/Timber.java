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
public abstract class Timber {
	protected static final int BRIGHT = 0xF000F0;
	protected static final int WHITE = 0xFFFFFFFF;
	protected static final int DARK = 0xFFA89C92;
	protected static final int DARKER = 0xFF80756C;
	protected static final int ROPE = 0xFFB08C58;

	private final PoseStack.Pose pose;
	private final VertexConsumer out;
	private final Deque<Matrix4f> stack = new ArrayDeque<>();
	protected Matrix4f at = new Matrix4f();
	protected int light;

	protected Timber(PoseStack.Pose pose, VertexConsumer out, int light) {
		this.pose = pose;
		this.out = out;
		this.light = light;
	}

	protected final void push() {
		stack.push(new Matrix4f(at));
	}

	protected final void pop() {
		at = stack.pop();
	}

	/** A square beam from one point to another. */
	protected final void beam(TextureAtlasSprite skin, int color, float x0, float y0, float z0, float x1, float y1, float z1, float thick) {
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
	protected final void box(TextureAtlasSprite skin, int color, float x0, float y0, float z0, float x1, float y1, float z1) {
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
	protected final void region(TextureAtlasSprite skin, float x0, float y0, float z0, float x1, float y1, float z1, int u0, int v0, int u1, int v1, int tu0, int tv0, int tu1, int tv1) {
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

	protected final void quad(TextureAtlasSprite skin, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
			float u0, float v0, float u1, float v1) {
		quad(skin, color, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, u0, v0, u1, v1, false);
	}

	/**
	 * Four corners, counterclockwise from outside. The first edge runs along v when upright, along u otherwise.
	 */
	protected final void quad(TextureAtlasSprite skin, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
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

	protected final void vertex(Vector3f p, Vector3f n, int color, float u, float v) {
		out.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
	}

	// --- Things that carts and ships share ---

	/** A round shield, in two colors. Its face looks to the left. */
	protected final void shield(TextureAtlasSprite wood, TextureAtlasSprite metal, TextureAtlasSprite one, TextureAtlasSprite two, boolean far) {
		float r = 0.29f;
		int rows = far ? 4 : 8;
		for (int i = 0; i < rows; i++) {
			float y0 = -r + 2 * r * i / rows;
			float y1 = -r + 2 * r * (i + 1) / rows;
			float mid = (y0 + y1) / 2;
			float w = (float) Math.sqrt(r * r - mid * mid);
			boolean up = i >= rows / 2;
			box(wood, DARKER, 0, y0, -w - 0.035f, 0.035f, y1, w + 0.035f);
			box(up ? one : two, WHITE, 0.03f, y0, -w, 0.055f, y1, 0);
			box(up ? two : one, WHITE, 0.03f, y0, 0, 0.055f, y1, w);
		}
		box(metal, WHITE, 0.05f, -0.08f, -0.08f, 0.1f, 0.08f, 0.08f);
		if (!far) {
			box(metal, WHITE, 0.05f, -0.045f, -0.11f, 0.075f, 0.045f, 0.11f);
			box(metal, WHITE, 0.05f, -0.11f, -0.045f, 0.075f, 0.11f, 0.045f);
		}
	}

	/** The carved head of a dragon that looks ahead, with metal eyes. */
	protected final void dragonHead(TextureAtlasSprite wood, TextureAtlasSprite metal, TextureAtlasSprite crest, boolean far) {
		box(wood, WHITE, -0.1f, -0.06f, -0.12f, 0.1f, 0.13f, 0.14f);
		box(wood, WHITE, -0.075f, 0, 0.14f, 0.075f, 0.1f, 0.4f);
		box(wood, DARK, -0.06f, 0.08f, 0.32f, 0.06f, 0.135f, 0.4f);
		push();
		at.translate(0, -0.03f, 0.08f).rotateX(0.3f);
		box(wood, DARK, -0.065f, -0.05f, 0, 0.065f, 0, 0.28f);
		pop();
		for (int g = -1; g <= 1; g += 2) {
			box(metal, WHITE, g * 0.1f - 0.012f, 0.05f, 0.04f, g * 0.1f + 0.012f, 0.1f, 0.1f);
			// Horns that lie back, and a brow over the eye.
			beam(wood, DARK, g * 0.07f, 0.1f, -0.04f, g * 0.1f, 0.18f, -0.22f, 0.055f);
			beam(wood, DARKER, g * 0.1f, 0.18f, -0.22f, g * 0.11f, 0.28f, -0.32f, 0.035f);
			box(wood, DARKER, g * 0.085f - 0.03f, 0.1f, 0, g * 0.085f + 0.03f, 0.145f, 0.16f);
			if (!far) {
				box(metal, WHITE, g * 0.055f - 0.012f, -0.045f, 0.33f, g * 0.055f + 0.012f, 0.01f, 0.355f);
			}
		}
		for (int i = 0; i < 4 && !far; i++) {
			// The crest.
			float down = -0.02f - i * 0.17f;
			beam(crest, WHITE, 0, down, -0.08f + i * 0.01f, 0, down + 0.09f, -0.2f + i * 0.012f, 0.045f);
		}
	}

	/** Something that is carried: a barrel, a crate, a sack or a bale of hay. */
	protected final void parcel(int kind, float size, TextureAtlasSprite wood, TextureAtlasSprite sack, TextureAtlasSprite barrelSide, TextureAtlasSprite barrelTop, TextureAtlasSprite hay, TextureAtlasSprite hayTop) {
		float h = size / 2;
		switch (kind) {
			case 0 -> {
				push();
				at.scale(size * 0.92f, size * 1.1f, size * 0.92f).translate(-0.5f, 0, -0.5f);
				box(barrelSide, WHITE, 0, 0, 0, 1, 1, 1);
				quad(barrelTop, WHITE, 0, 1.002f, 0, 0, 1.002f, 1, 1, 1.002f, 1, 1, 1.002f, 0, 0, 0, 1, 1);
				pop();
			}
			case 1 -> {
				box(wood, 0xFFE8D8C0, -h, 0, -h, h, size * 0.85f, h);
				for (int e = -1; e <= 1; e += 2) {
					box(wood, DARKER, -h - 0.02f, 0, e * h - 0.04f, h + 0.02f, size * 0.87f, e * h + 0.04f);
				}
				box(wood, DARKER, -h - 0.02f, size * 0.4f, -h, h + 0.02f, size * 0.5f, h);
			}
			case 2 -> {
				box(sack, 0xFFD8BC8C, -h * 0.9f, 0, -h * 0.9f, h * 0.9f, size * 0.7f, h * 0.9f);
				box(sack, 0xFFC8AC7C, -h * 0.6f, size * 0.7f, -h * 0.6f, h * 0.6f, size * 0.85f, h * 0.6f);
				box(sack, 0xFF8C6C44, -h * 0.25f, size * 0.85f, -h * 0.25f, h * 0.25f, size * 1.02f, h * 0.25f);
			}
			default -> {
				push();
				at.scale(size, size * 0.8f, size).translate(-0.5f, 0, -0.5f);
				box(hay, WHITE, 0, 0, 0, 1, 1, 1);
				quad(hayTop, WHITE, 0, 1.002f, 0, 0, 1.002f, 1, 1, 1.002f, 1, 1, 1.002f, 0, 0, 0, 1, 1);
				pop();
			}
		}
	}

	/** A lantern that hangs from a point. */
	protected final void lamp(TextureAtlasSprite skin, float x, float y, float z, float swing, float scale) {
		push();
		at.translate(x, y, z).rotateX(swing).scale(scale);
		int before = light;
		light = BRIGHT;
		float p = 1 / 16f;
		region(skin, -3 * p, -9 * p, -3 * p, 3 * p, -2 * p, 3 * p, 0, 2, 6, 9, 0, 9, 6, 15);
		region(skin, -2 * p, -2 * p, -2 * p, 2 * p, 0, 2 * p, 1, 0, 5, 2, 1, 10, 5, 14);
		light = before;
		pop();
	}
}
