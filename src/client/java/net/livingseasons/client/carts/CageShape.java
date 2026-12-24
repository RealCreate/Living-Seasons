package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.carts.Cage;

/** Builds a cage: a floor of heavy planks with hay, posts at the corners, and iron bars all around. */
final class CageShape extends Timber {
	private static final int IRON = 0xFF75757E;
	private static final int IRON_DARK = 0xFF55555E;

	private final CageRenderState s;

	CageShape(CageRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		super(pose, out, state.lightCoords);
		s = state;
	}

	void cage() {
		float x = s.width / 2 - 0.03f;
		float z = s.depth / 2 - 0.03f;
		float h = s.height;
		float floor = Cage.FLOOR;
		box(s.wood, WHITE, -x, 0.04f, -z, x, floor, z);
		box(s.hay, 0xFFE0D0A0, -x + 0.1f, floor, -z + 0.1f, x - 0.1f, floor + 0.02f, z - 0.1f);
		for (int e = -1; e <= 1; e += 2) {
			box(s.wood, DARKER, -x - 0.03f, 0, e * z - 0.06f, x + 0.03f, floor + 0.05f, e * z + 0.06f);
			box(s.wood, DARKER, e * x - 0.06f, 0, -z, e * x + 0.06f, floor + 0.05f, z);
			box(s.wood, DARK, -x - 0.03f, h - 0.11f, e * z - 0.055f, x + 0.03f, h, e * z + 0.055f);
			box(s.wood, DARK, e * x - 0.055f, h - 0.11f, -z, e * x + 0.055f, h, z);
			for (int f = -1; f <= 1; f += 2) {
				corner(e * x, f * z, h);
			}
		}
		// One bar about every quarter block.
		float gap = s.far ? 0.4f : 0.24f;
		int across = Math.max(3, Math.round(2 * x / gap));
		int along = Math.max(3, Math.round(2 * z / gap));
		for (int e = -1; e <= 1; e += 2) {
			for (int i = 1; i < across; i++) {
				float at = -x + 2 * x * i / across;
				bar(at, floor, e * z, at, h - 0.1f, e * z);
			}
			for (int i = 1; i < along; i++) {
				float at = -z + 2 * z * i / along;
				bar(e * x, floor, at, e * x, h - 0.1f, at);
			}
			float mid = floor + (h - floor) * 0.52f;
			box(s.iron, IRON, -x, mid, e * z - 0.028f, x, mid + 0.06f, e * z + 0.028f);
			box(s.iron, IRON, e * x - 0.028f, mid, -z, e * x + 0.028f, mid + 0.06f, z);
		}
		for (int i = 1; i < across; i += 2) {
			float at = -x + 2 * x * i / across;
			bar(at, h - 0.06f, -z, at, h - 0.06f, z);
		}
		if (!s.far) {
			// The lock of the door at the back.
			float mid = floor + (h - floor) * 0.52f;
			box(s.iron, IRON_DARK, -0.1f, mid - 0.06f, -z - 0.07f, 0.1f, mid + 0.12f, -z - 0.02f);
			box(s.wood, DARKER, -0.02f, mid - 0.01f, -z - 0.075f, 0.02f, mid + 0.06f, -z - 0.069f);
		}
		if (s.knot != null) {
			for (int e = -1; e <= 1; e += 2) {
				for (int f = -1; f <= 1; f += 2) {
					beam(s.rope, ROPE, e * x, h, f * z, (float) s.knot.x + e * 0.18f, (float) s.knot.y, (float) s.knot.z + f * 0.25f, 0.06f);
				}
			}
		}
	}

	private void corner(float x, float z, float h) {
		box(s.wood, WHITE, x - 0.07f, 0, z - 0.07f, x + 0.07f, h + 0.02f, z + 0.07f);
		for (float y : new float[]{0.03f, h - 0.13f}) {
			box(s.iron, IRON, x - 0.082f, y, z - 0.082f, x + 0.082f, y + 0.09f, z + 0.082f);
		}
		if (!s.far) {
			// A coil of rope around each post, for the dragon or the cart.
			box(s.rope, ROPE, x - 0.088f, h * 0.7f, z - 0.088f, x + 0.088f, h * 0.7f + 0.045f, z + 0.088f);
			box(s.rope, 0xFF967444, x - 0.084f, h * 0.7f + 0.045f, z - 0.084f, x + 0.084f, h * 0.7f + 0.085f, z + 0.084f);
			box(s.iron, IRON_DARK, x - 0.045f, h + 0.02f, z - 0.045f, x + 0.045f, h + 0.09f, z + 0.045f);
		}
	}

	private void bar(float x0, float y0, float z0, float x1, float y1, float z1) {
		float t = 0.019f;
		box(s.iron, IRON, Math.min(x0, x1) - t, Math.min(y0, y1) - (y0 == y1 ? t : 0), Math.min(z0, z1) - (z0 == z1 ? t : 0), Math.max(x0, x1) + t, Math.max(y0, y1) + (y0 == y1 ? t : 0), Math.max(z0, z1) + (z0 == z1 ? t : 0));
	}
}
