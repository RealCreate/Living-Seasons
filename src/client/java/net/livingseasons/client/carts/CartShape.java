package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Builds a cart out of boxes and boards that wear the textures of blocks, one block of texture for one block of cart. So a
 * cart fits any resource pack, and any planks can be its wood. x is to the left, y up and z ahead, in blocks.
 */
final class CartShape {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int DARK = 0xFFA89C92;
	private static final int DARKER = 0xFF80756C;
	private static final int LEATHER = 0xFF8A5A3A;
	private static final int BRIGHT = 0xF000F0;

	private final CartRenderState s;
	private final PoseStack.Pose pose;
	private final VertexConsumer out;
	private final CartTier tier;
	private final float len;
	private final float half;
	private final float floor;
	private final float side;
	private final Deque<Matrix4f> stack = new ArrayDeque<>();
	private Matrix4f at = new Matrix4f();
	private int light;

	private CartShape(CartRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		this.s = state;
		this.pose = pose;
		this.out = out;
		tier = state.look.tier();
		len = tier.length / 2;
		half = tier.width / 2;
		floor = tier.floor;
		side = 0.36f + 0.07f * tier.ordinal();
		light = state.lightCoords;
	}

	static void draw(CartRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		new CartShape(state, pose, out).cart();
	}

	private void cart() {
		body();
		wheels();
		bench();
		if (tier.seats > 2) {
			tailgate();
		}
		cargo();
		switch (s.look.roof()) {
			case CLOTH -> clothRoof();
			case WOOD -> woodRoof();
			case OPEN -> {
			}
		}
		lamps();
		shafts();
	}

	// --- Parts ---

	private void body() {
		TextureAtlasSprite wood = s.wood;
		float top = floor + side;
		box(wood, WHITE, -half, floor - 0.08f, -len, half, floor, len);
		// The long beams under the floor.
		for (int e = -1; e <= 1; e += 2) {
			box(wood, DARKER, e * half * 0.62f - 0.06f, floor - 0.22f, -len + 0.05f, e * half * 0.62f + 0.06f, floor - 0.08f, len - 0.05f);
		}
		for (int e = -1; e <= 1; e += 2) {
			float x0 = e < 0 ? -half - 0.06f : half;
			box(wood, WHITE, x0, floor - 0.02f, -len, x0 + 0.06f, top, len);
			// The rail on top, of metal on the finest carts.
			boolean fine = tier.ordinal() >= CartTier.MERCHANT_WAGON.ordinal();
			box(fine ? s.metal : wood, fine ? WHITE : DARK, x0 - 0.02f, top, -len - 0.03f, x0 + 0.08f, top + 0.06f, len + 0.03f);
			int posts = Math.max(2, Math.round(tier.length / 0.75f));
			for (int i = 0; i <= posts; i++) {
				float z = -len + 0.05f + (tier.length - 0.1f) * i / posts;
				float px = e < 0 ? x0 - 0.05f : x0 + 0.06f;
				box(wood, DARK, px, floor - 0.12f, z - 0.05f, px + 0.05f, top, z + 0.05f);
				if (!s.far && tier.ordinal() >= CartTier.WAGON.ordinal()) {
					box(s.metal, WHITE, e < 0 ? px - 0.012f : px + 0.05f, floor - 0.06f, z - 0.03f, e < 0 ? px : px + 0.062f, floor + 0.04f, z + 0.03f);
				}
			}
		}
		// Front and back.
		box(wood, WHITE, -half, floor, len - 0.06f, half, top - 0.04f, len);
		box(wood, WHITE, -half, floor, -len, half, top - 0.1f, -len + 0.06f);
		if (!s.far) {
			for (int e = -1; e <= 1; e += 2) {
				box(s.metal, WHITE, e * half * 0.55f - 0.04f, floor - 0.02f, -len - 0.015f, e * half * 0.55f + 0.04f, top - 0.12f, -len);
			}
			// The hook for the next cart.
			box(s.metal, DARK, -0.04f, floor - 0.2f, -len - 0.2f, 0.04f, floor - 0.12f, -len + 0.1f);
		}
		if (tier == CartTier.GRAND_WAGON) {
			// A second line of metal and a shield on each side.
			for (int e = -1; e <= 1; e += 2) {
				float x = e < 0 ? -half - 0.072f : half + 0.06f;
				box(s.metal, WHITE, x, floor + 0.1f, -len, x + 0.012f, floor + 0.15f, len);
			}
		}
	}

	private void wheels() {
		boolean four = tier.ordinal() >= CartTier.WAGON.ordinal();
		if (!four) {
			float r = tier == CartTier.HANDCART ? 0.48f : 0.62f;
			axle(-0.05f, r, 0);
		} else {
			axle(-len + 0.6f, tier == CartTier.WAGON ? 0.55f : 0.6f, 0);
			axle(len - 0.5f, 0.42f, s.steer * 0.45f);
		}
	}

	private void axle(float z, float r, float turn) {
		push();
		at.translate(0, r, z).rotateY((float) Math.toRadians(-turn));
		box(s.wood, DARKER, -half - 0.1f, -0.05f, -0.05f, half + 0.1f, 0.05f, 0.05f);
		for (int e = -1; e <= 1; e += 2) {
			push();
			at.translate(e * (half + 0.18f), 0, 0).rotateX((float) (s.rolled / r % (Math.PI * 2)));
			wheel(r);
			pop();
		}
		pop();
	}

	private void wheel(float r) {
		int parts = 12;
		float tan = (float) Math.tan(Math.PI / parts);
		for (int i = 0; i < parts; i++) {
			push();
			at.rotateX((float) (i * Math.PI * 2 / parts));
			box(s.wood, DARK, -0.05f, r - 0.12f, -(r - 0.03f) * tan, 0.05f, r - 0.03f, (r - 0.03f) * tan);
			box(s.metal, WHITE, -0.055f, r - 0.03f, -r * tan, 0.055f, r, r * tan);
			if (i % 2 == 0) {
				box(s.wood, WHITE, -0.03f, 0.06f, -0.03f, 0.03f, r - 0.11f, 0.03f);
			}
			pop();
		}
		box(s.wood, DARK, -0.075f, -0.09f, -0.09f, 0.075f, 0.09f, 0.09f);
		if (!s.far) {
			box(s.metal, WHITE, -0.1f, -0.045f, -0.045f, 0.1f, 0.045f, 0.045f);
		}
	}

	private void bench() {
		float y = tier.bench();
		float w = half + 0.02f;
		box(s.wood, WHITE, -w, y - 0.07f, len - 0.14f, w, y, len + 0.26f);
		for (int e = -1; e <= 1; e += 2) {
			float x = e * (half - 0.08f);
			box(s.wood, DARK, x - 0.05f, floor - 0.08f, len + 0.02f, x + 0.05f, y - 0.07f, len + 0.12f);
		}
		if (tier != CartTier.HANDCART) {
			// The back of the bench.
			box(s.wood, WHITE, -w, y + 0.16f, len - 0.2f, w, y + 0.38f, len - 0.14f);
			for (int e = -1; e <= 1; e += 2) {
				box(s.wood, DARK, e * (w - 0.06f) - 0.04f, y - 0.07f, len - 0.21f, e * (w - 0.06f) + 0.04f, y + 0.42f, len - 0.13f);
			}
		}
		if (tier.ordinal() >= CartTier.MERCHANT_WAGON.ordinal()) {
			box(s.cloth, WHITE, -w + 0.06f, y, len - 0.12f, w - 0.06f, y + 0.05f, len + 0.24f);
		}
		// The board for the feet.
		box(s.wood, DARK, -w, floor - 0.14f, len, w, floor - 0.08f, len + 0.5f);
		push();
		at.translate(0, floor - 0.1f, len + 0.5f).rotateX(0.5f);
		box(s.wood, WHITE, -w, 0, -0.03f, w, 0.3f, 0.03f);
		pop();
	}

	/** The seat at the back. */
	private void tailgate() {
		box(s.wood, WHITE, -half, floor + 0.04f, -len - 0.34f, half, floor + 0.1f, -len);
		for (int e = -1; e <= 1; e += 2) {
			beam(s.wood, DARK, e * half * 0.7f, floor + 0.04f, -len - 0.28f, e * half * 0.7f, floor - 0.2f, -len, 0.05f);
		}
	}

	/** Barrels, crates, sacks and hay, more of them the fuller it is. */
	private void cargo() {
		int[] kinds = {0, 1, 2, 3, 1, 2, 0, 1};
		float cellX = (tier.width - 0.1f) / 2;
		float cellZ = (tier.length - 0.45f) / 4;
		float size = Math.min(0.62f, Math.min(cellX, cellZ) * 0.94f);
		// From the back to the front, so that a cart with little on it shows it.
		int[] order = {0, 3, 5, 6, 1, 2, 4, 7};
		for (int i = 0; i < Math.min(s.load, 8); i++) {
			int cell = order[i];
			push();
			at.translate((cell % 2 == 0 ? 0.5f : -0.5f) * cellX, floor, -len + 0.08f + cellZ * (cell / 2 + 0.5f)).rotateY((cell * 37 % 11 - 5) * 0.035f);
			float h = size / 2;
			switch (kinds[cell]) {
				case 0 -> {
					push();
					at.scale(size * 0.92f, size * 1.1f, size * 0.92f).translate(-0.5f, 0, -0.5f);
					box(s.barrelSide, WHITE, 0, 0, 0, 1, 1, 1);
					quad(s.barrelTop, WHITE, 0, 1.002f, 0, 0, 1.002f, 1, 1, 1.002f, 1, 1, 1.002f, 0, 0, 0, 1, 1);
					pop();
				}
				case 1 -> {
					box(s.wood, 0xFFE8D8C0, -h, 0, -h, h, size * 0.85f, h);
					for (int e = -1; e <= 1; e += 2) {
						box(s.wood, DARKER, -h - 0.02f, 0, e * h - 0.04f, h + 0.02f, size * 0.87f, e * h + 0.04f);
					}
					box(s.wood, DARKER, -h - 0.02f, size * 0.4f, -h, h + 0.02f, size * 0.5f, h);
				}
				case 2 -> {
					box(s.sack, 0xFFD8BC8C, -h * 0.9f, 0, -h * 0.9f, h * 0.9f, size * 0.7f, h * 0.9f);
					box(s.sack, 0xFFC8AC7C, -h * 0.6f, size * 0.7f, -h * 0.6f, h * 0.6f, size * 0.85f, h * 0.6f);
					box(s.sack, 0xFF8C6C44, -h * 0.25f, size * 0.85f, -h * 0.25f, h * 0.25f, size * 1.02f, h * 0.25f);
				}
				default -> {
					push();
					at.scale(size, size * 0.8f, size).translate(-0.5f, 0, -0.5f);
					box(s.hay, WHITE, 0, 0, 0, 1, 1, 1);
					quad(s.hayTop, WHITE, 0, 1.002f, 0, 0, 1.002f, 1, 1, 1.002f, 1, 1, 1.002f, 0, 0, 0, 1, 1);
					pop();
				}
			}
			pop();
		}
	}

	private float roofHeight() {
		return switch (tier) {
			case HANDCART, FARM_CART -> 1.15f;
			case WAGON -> 1.35f;
			case MERCHANT_WAGON -> 1.42f;
			case GRAND_WAGON -> 1.5f;
		};
	}

	private boolean second(int i, int across, int j, int along) {
		return switch (s.look.pattern()) {
			case PLAIN -> false;
			case BANDS -> j % 2 == 1;
			case STRIPES -> i % 2 == 1;
			case CHECKS -> (i + j) % 2 == 1;
			case BORDER -> i == 0 || i == across - 1 || j == 0 || j == along - 1;
		};
	}

	/** Canvas over hoops. */
	private void clothRoof() {
		int across = 11;
		int along = Math.round(tier.length / 0.36f) | 1;
		float bottom = floor + side + 0.06f;
		float high = roofHeight();
		float wide = half + 0.05f;
		float from = -len - 0.12f;
		float to = len - 0.16f;
		float[] xs = new float[across + 1];
		float[] ys = new float[across + 1];
		for (int i = 0; i <= across; i++) {
			// Steep walls and a round top.
			double a = Math.PI * i / across;
			double c = Math.cos(a);
			xs[i] = (float) (Math.signum(c) * Math.pow(Math.abs(c), 0.62) * wide);
			ys[i] = bottom + (float) (Math.pow(Math.sin(a), 0.75) * high);
		}
		for (int j = 0; j < along; j++) {
			float z0 = from + (to - from) * j / along;
			float z1 = from + (to - from) * (j + 1) / along;
			for (int i = 0; i < across; i++) {
				boolean two = second(i, across, j, along);
				TextureAtlasSprite cloth = two ? s.stripes : s.cloth;
				float u0 = (i % 2) * 0.5f;
				float v0 = (j % 2) * 0.5f;
				quad(cloth, WHITE, xs[i], ys[i], z0, xs[i], ys[i], z1, xs[i + 1], ys[i + 1], z1, xs[i + 1], ys[i + 1], z0, u0, v0, u0 + 0.5f, v0 + 0.5f);
				// Inside it is darker.
				float in = 0.965f;
				float mid = bottom + 0.02f;
				quad(cloth, 0xFFA8A29C, xs[i + 1] * in, mid + (ys[i + 1] - mid) * in, z0, xs[i + 1] * in, mid + (ys[i + 1] - mid) * in, z1,
					xs[i] * in, mid + (ys[i] - mid) * in, z1, xs[i] * in, mid + (ys[i] - mid) * in, z0, u0, v0, u0 + 0.5f, v0 + 0.5f);
			}
			// The hem hangs over the side in points.
			if (!s.far) {
				float drop = j % 2 == 0 ? 0.15f : 0.09f;
				for (int e = -1; e <= 1; e += 2) {
					TextureAtlasSprite hem = second(e > 0 ? 0 : across - 1, across, j, along) ? s.cloth : s.stripes;
					if (s.look.pattern() == CartLook.Pattern.PLAIN) {
						hem = s.cloth;
					}
					box(hem, WHITE, e * (wide + 0.055f) - 0.012f, bottom - drop, z0, e * (wide + 0.055f) + 0.012f, bottom + 0.03f, z1);
				}
			}
		}
		// The hoops that show at both ends.
		for (float z : new float[]{from - 0.01f, to + 0.01f}) {
			for (int i = 0; i < across; i++) {
				beam(s.wood, DARK, xs[i], ys[i] - 0.01f, z, xs[i + 1], ys[i + 1] - 0.01f, z, 0.06f);
			}
		}
	}

	/** A little house on wheels, with a window on each side. */
	private void woodRoof() {
		float bottom = floor + side + 0.06f;
		float high = roofHeight() - 0.42f;
		float top = bottom + high;
		float from = -len;
		float to = len - 0.2f;
		float window0 = from + (to - from) * 0.3f;
		float window1 = from + (to - from) * 0.7f;
		float sill = bottom + high * 0.3f;
		float lintel = bottom + high * 0.8f;
		for (int e = -1; e <= 1; e += 2) {
			float x0 = e < 0 ? -half - 0.05f : half - 0.01f;
			float x1 = x0 + 0.06f;
			box(s.wood, WHITE, x0, bottom, from, x1, sill, to);
			box(s.wood, WHITE, x0, lintel, from, x1, top, to);
			box(s.wood, WHITE, x0, sill, from, x1, lintel, window0);
			box(s.wood, WHITE, x0, sill, window1, x1, lintel, to);
			// Shutters and a curtain in the colors of the cloth.
			float out0 = e < 0 ? x0 - 0.025f : x1;
			box(s.cloth, WHITE, out0, sill, window0 - 0.22f, out0 + 0.025f, lintel, window0);
			box(s.cloth, WHITE, out0, sill, window1, out0 + 0.025f, lintel, window1 + 0.22f);
			box(s.stripes, WHITE, x0 + 0.02f, lintel - 0.12f, window0, x0 + 0.04f, lintel, window1);
			box(s.wood, DARK, out0 - 0.02f, sill - 0.05f, window0 - 0.04f, out0 + 0.045f, sill, window1 + 0.04f);
			for (float z : new float[]{from, to - 0.08f}) {
				box(s.wood, DARK, e < 0 ? x0 - 0.02f : x1 - 0.06f, bottom, z, e < 0 ? x0 + 0.06f : x1 + 0.02f, top, z + 0.08f);
			}
		}
		// The back wall, with a door.
		box(s.wood, WHITE, -half, bottom, from, -0.24f, top, from + 0.05f);
		box(s.wood, WHITE, 0.24f, bottom, from, half, top, from + 0.05f);
		box(s.cloth, WHITE, -0.24f, bottom, from + 0.01f, 0.24f, top, from + 0.04f);
		// The round roof, with eaves in the second color.
		int across = 8;
		float wide = half + 0.2f;
		float z0 = from - 0.14f;
		float z1 = to + 0.12f;
		for (int i = 0; i < across; i++) {
			float xa = wide - 2 * wide * i / across;
			float xb = wide - 2 * wide * (i + 1) / across;
			float ya = top + 0.4f * (1 - xa * xa / (wide * wide));
			float yb = top + 0.4f * (1 - xb * xb / (wide * wide));
			float down = 0.05f;
			TextureAtlasSprite skin = s.wood;
			quad(skin, DARK, xa, ya, z0, xa, ya, z1, xb, yb, z1, xb, yb, z0, 0, 0, z1 - z0, Math.abs(xa - xb));
			quad(skin, DARKER, xb, yb - down, z0, xb, yb - down, z1, xa, ya - down, z1, xa, ya - down, z0, 0, 0, z1 - z0, Math.abs(xa - xb));
			for (float z : new float[]{z0, z1}) {
				beam(s.stripes, WHITE, xa, ya - 0.05f, z, xb, yb - 0.05f, z, 0.07f);
			}
			// The gables.
			if (Math.abs(xa) <= half + 0.06f || Math.abs(xb) <= half + 0.06f) {
				float lo = Math.min(ya, yb);
				float left = Math.min(half, Math.max(xa, xb));
				float right = Math.max(-half, Math.min(xa, xb));
				box(s.wood, WHITE, right, top, from, left, lo - 0.02f, from + 0.05f);
				box(s.wood, WHITE, right, top, to - 0.05f, left, lo - 0.02f, to);
			}
		}
		for (int e = -1; e <= 1; e += 2) {
			box(s.stripes, WHITE, e * wide - 0.03f, top - 0.07f, z0, e * wide + 0.03f, top + 0.02f, z1);
		}
		if (tier == CartTier.GRAND_WAGON) {
			// A little chimney.
			box(s.metal, DARK, 0.3f, top + 0.2f, -len * 0.4f, 0.44f, top + 0.62f, -len * 0.4f + 0.14f);
			box(s.metal, DARKER, 0.27f, top + 0.62f, -len * 0.4f - 0.03f, 0.47f, top + 0.67f, -len * 0.4f + 0.17f);
		}
	}

	private void lamps() {
		if (s.look.lamp() == CartLook.Lamp.NONE) {
			return;
		}
		int n = tier.ordinal() >= CartTier.MERCHANT_WAGON.ordinal() ? 2 : 1;
		for (int i = 0; i < n; i++) {
			int e = i == 0 ? 1 : -1;
			float x = e * (half + 0.12f);
			float z = len + 0.16f;
			float top = tier.bench() + 0.75f;
			box(s.wood, DARK, x - 0.03f, floor - 0.1f, z - 0.03f, x + 0.03f, top, z + 0.03f);
			box(s.wood, DARK, x - 0.03f, top - 0.04f, z - 0.03f, x + 0.03f, top + 0.02f, z + 0.3f);
			push();
			// It swings a little.
			at.translate(x, top - 0.04f, z + 0.24f).rotateX((float) Math.sin(s.ageInTicks * 0.09f + i) * 0.05f - (float) Math.toRadians(s.pitch)).scale(0.8f);
			int before = light;
			light = BRIGHT;
			float p = 1 / 16f;
			region(s.lamp, -3 * p, -9 * p, -3 * p, 3 * p, -2 * p, 3 * p, 0, 2, 6, 9, 0, 9, 6, 15);
			region(s.lamp, -2 * p, -2 * p, -2 * p, 2 * p, 0, 2 * p, 1, 0, 5, 2, 1, 10, 5, 14);
			light = before;
			pop();
		}
	}

	/** The pole or shafts between the cart and its animals, with traces and reins. */
	private void shafts() {
		float reach = tier.reach() - len;
		push();
		at.translate(0, floor - 0.14f, len).rotateY((float) Math.toRadians(-s.steer));
		// The body tilts with the land, and the shafts end where the animals are.
		float end = Math.clamp(s.ahead - s.lift + 0.72f - (floor - 0.14f) - (float) Math.sin(Math.toRadians(s.pitch)) * tier.reach(), -1.3f, 1.3f);
		float tip = reach + 0.62f;
		boolean pair = tier.animals > 1;
		if (pair) {
			beam(s.wood, DARK, 0, 0, 0, 0, end, tip, 0.09f);
			beam(s.wood, WHITE, -0.72f, 0.06f, 0.42f, 0.72f, 0.06f, 0.42f, 0.08f);
			beam(s.wood, WHITE, -0.6f, end + 0.05f, tip - 0.05f, 0.6f, end + 0.05f, tip - 0.05f, 0.07f);
			box(s.metal, WHITE, -0.07f, 0, 0.36f, 0.07f, 0.12f, 0.48f);
		} else {
			for (int e = -1; e <= 1; e += 2) {
				beam(s.wood, DARK, e * half * 0.8f, 0, -0.1f, e * 0.45f, end * 0.55f, reach * 0.5f, 0.07f);
				beam(s.wood, DARK, e * 0.45f, end * 0.55f, reach * 0.5f, e * 0.42f, end, tip, 0.07f);
			}
			if (s.team.isEmpty()) {
				beam(s.wood, WHITE, -0.42f, end, tip - 0.06f, 0.42f, end, tip - 0.06f, 0.06f);
			}
		}
		if (!s.far) {
			for (int i = 0; i < s.team.size(); i++) {
				float x = s.team.size() < 2 ? 0 : i == 0 ? 0.52f : -0.52f;
				CartRenderState.Girth girth = s.team.get(i);
				float feet = end - 0.72f;
				float low = feet + girth.low();
				float high = feet + girth.high();
				float w = girth.half() + 0.02f;
				float strap = low + (high - low) * 0.55f;
				float front = reach + (girth.front() > 0 ? girth.front() : 0.5f);
				float z = reach + 0.16f;
				for (int e = -1; e <= 1; e += 2) {
					// The traces that pull run along the flanks to the chest.
					beam(s.leather, LEATHER, x + e * 0.3f, 0.06f, pair ? 0.42f : 0.3f, x + e * (w + 0.01f), strap, reach - 0.5f, 0.045f);
					beam(s.leather, LEATHER, x + e * (w + 0.01f), strap, reach - 0.5f, x + e * (w + 0.01f), strap, front, 0.05f);
					box(s.leather, LEATHER, x + e * w - 0.02f, low - 0.03f, z, x + e * w + 0.02f, high + 0.03f, z + 0.11f);
					box(s.metal, WHITE, x + e * (w + 0.035f) - 0.01f, strap - 0.05f, z + 0.005f, x + e * (w + 0.035f) + 0.01f, strap + 0.05f, z + 0.105f);
					if (s.reins) {
						float hand = tier.bench() + 0.42f - (floor - 0.14f);
						beam(s.leather, LEATHER, e * 0.08f, hand, 0.3f, x + e * 0.15f, high + 0.14f, front - 0.1f, 0.025f);
					}
				}
				box(s.leather, LEATHER, x - w, low - 0.04f, z, x + w, low, z + 0.11f);
				box(s.leather, LEATHER, x - w, high, z, x + w, high + 0.035f, z + 0.11f);
				if (girth.front() > 0) {
					box(s.leather, LEATHER, x - w - 0.02f, strap - 0.05f, front, x + w + 0.02f, strap + 0.05f, front + 0.035f);
				}
				if (tier.ordinal() >= CartTier.WAGON.ordinal()) {
					// A rug in the colors of the cart.
					box(s.cloth, WHITE, x - w - 0.03f, high - 0.24f, reach - 0.34f, x + w + 0.03f, high + 0.03f, reach + 0.12f);
					box(s.stripes, WHITE, x - w - 0.04f, high - 0.3f, reach - 0.35f, x + w + 0.04f, high - 0.24f, reach + 0.13f);
				}
			}
		}
		pop();
	}

	// --- Boxes ---

	private void push() {
		stack.push(new Matrix4f(at));
	}

	private void pop() {
		at = stack.pop();
	}

	/** A square beam from one point to another. */
	private void beam(TextureAtlasSprite skin, int color, float x0, float y0, float z0, float x1, float y1, float z1, float thick) {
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
	private void box(TextureAtlasSprite skin, int color, float x0, float y0, float z0, float x1, float y1, float z1) {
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
	private void region(TextureAtlasSprite skin, float x0, float y0, float z0, float x1, float y1, float z1, int u0, int v0, int u1, int v1, int tu0, int tv0, int tu1, int tv1) {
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

	private void quad(TextureAtlasSprite skin, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
			float u0, float v0, float u1, float v1) {
		quad(skin, color, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, u0, v0, u1, v1, false);
	}

	/**
	 * Four corners, counterclockwise from outside. The first edge runs along v when upright, along u otherwise.
	 */
	private void quad(TextureAtlasSprite skin, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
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

	private void vertex(Vector3f p, Vector3f n, int color, float u, float v) {
		out.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
	}
}
