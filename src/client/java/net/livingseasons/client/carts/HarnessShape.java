package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.carts.CartTier;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything between a cart and its animals: the pole or the shafts, the bars and chains they pull on, their straps, and the
 * reins. Each end is where the animal or the cart is drawn at that moment, so it all moves with them. x is to the left of the
 * cart, y up and z ahead, and unlike the cart it does not tilt with the land.
 */
final class HarnessShape extends Timber {
	private static final int LEATHER = 0xFF8A5A3A;
	private static final int REIN = 0xFF6E452B;

	private final CartRenderState s;
	private final CartTier tier;
	private final List<Harnessed> team;
	private final float len;
	private final float half;
	private final float low;
	/** From places on the cart, which tilts, to places here. */
	private final Matrix4f cart;

	private HarnessShape(CartRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		super(pose, out, state.lightCoords);
		s = state;
		tier = state.look.tier();
		team = state.team;
		len = tier.length / 2;
		half = tier.width / 2;
		low = tier.floor - 0.14f;
		cart = new Matrix4f().translate(0, state.lift, 0).rotateX((float) Math.toRadians(-state.pitch));
	}

	static void draw(CartRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		new HarnessShape(state, pose, out).all();
	}

	private void all() {
		if (team.isEmpty()) {
			idle();
			return;
		}
		if (tier.animals > 1) {
			Vector3f tip = onCart(0, low, len);
			for (int row = 0; row * 2 < team.size(); row++) {
				tip = pair(row, tip);
			}
		} else {
			shafts(team.getFirst());
		}
		if (s.far) {
			return;
		}
		for (Harnessed one : team) {
			straps(one);
		}
		for (int i = 0; i < team.size(); i++) {
			reins(i);
		}
	}

	private Vector3f onCart(float x, float y, float z) {
		return cart.transformPosition(x, y, z, new Vector3f());
	}

	// --- Wood and iron ---

	/** With no one in front, the pole or the shafts lean on the ground. */
	private void idle() {
		float reach = tier.reach() - len + 0.62f;
		push();
		at.mul(cart).translate(0, low, len).rotateY((float) Math.toRadians(-s.steer)).rotateX((float) Math.asin(Math.clamp((low - 0.1f) / reach, 0, 1)));
		if (tier.animals > 1) {
			box(s.wood, DARK, -0.045f, -0.045f, 0, 0.045f, 0.045f, reach);
			box(s.wood, WHITE, -0.72f, 0.02f, 0.38f, 0.72f, 0.1f, 0.46f);
			box(s.wood, WHITE, -0.6f, 0.02f, reach - 0.12f, 0.6f, 0.09f, reach - 0.05f);
			box(s.metal, WHITE, -0.07f, -0.06f, 0.36f, 0.07f, 0.12f, 0.48f);
		} else {
			for (int e = -1; e <= 1; e += 2) {
				beam(s.wood, DARK, e * half * 0.8f, 0, -0.1f, e * 0.45f, 0, reach * 0.4f, 0.07f);
				beam(s.wood, DARK, e * 0.45f, 0, reach * 0.4f, e * 0.42f, 0, reach, 0.07f);
			}
			beam(s.wood, WHITE, -0.42f, 0, reach - 0.06f, 0.42f, 0, reach - 0.06f, 0.06f);
		}
		pop();
	}

	private static float strap(Harnessed one) {
		return one.build().low() + (one.build().high() - one.build().low()) * 0.5f;
	}

	/** One pair, or the last animal of an odd number. The first pulls on the pole, the others on a chain. Says where the next chain begins. */
	private Vector3f pair(int row, Vector3f from) {
		Harnessed left = team.get(row * 2);
		boolean two = row * 2 + 1 < team.size();
		Harnessed right = two ? team.get(row * 2 + 1) : left;
		// Below the necks, in front of the chests.
		float down = two ? 0.12f : 0;
		Vector3f chestL = left.onTrunk(0, two ? strap(left) - down : left.build().low() - 0.07f, left.build().front() + (two ? 0.13f : -0.05f));
		Vector3f chestR = right.onTrunk(0, two ? strap(right) - down : right.build().low() - 0.07f, right.build().front() + (two ? 0.13f : -0.05f));
		Vector3f tip = middle(chestL, chestR);
		Vector3f rumpL = left.onTrunk(0, left.build().low() - 0.02f, left.build().back() - 0.38f);
		Vector3f rumpR = right.onTrunk(0, right.build().low() - 0.02f, right.build().back() - 0.38f);
		Vector3f bar = middle(rumpL, rumpR);
		if (row == 0) {
			Vector3f way = new Vector3f(tip).sub(from).normalize();
			bar = new Vector3f(way).mul(0.42f).add(from);
			Vector3f end = new Vector3f(way).mul(two ? 0.12f : 0).add(tip);
			beam(s.wood, DARK, from, end, 0.09f);
			knot(s.metal, bar, 0.075f);
			if (two) {
				knot(s.metal, end, 0.06f);
			}
		} else {
			chain(from, bar, 0.05f);
			if (two) {
				chain(bar, tip, 0.03f);
			} else {
				tip = bar;
			}
		}
		if (two) {
			// The bar that hangs from both collars and carries the end of the pole.
			beam(s.wood, WHITE, chestL, chestR, 0.07f);
		}
		if (s.far) {
			return tip;
		}
		// The bars that the traces pull on, the one who pulls harder has its end further ahead.
		Vector3f aside = two ? new Vector3f(rumpL).sub(rumpR) : left.trunk().transformDirection(1, 0, 0, new Vector3f());
		aside.y *= 0.3f;
		aside.normalize();
		Vector3f ahead = new Vector3f(aside).cross(0, 1, 0).normalize();
		Vector3f swing = new Vector3f(ahead).mul((left.lean() - right.lean()) * 0.12f);
		bar.y += 0.05f;
		if (two) {
			beam(s.wood, WHITE, new Vector3f(aside).mul(0.56f).add(bar).add(swing), new Vector3f(aside).mul(-0.56f).add(bar).sub(swing), 0.075f);
		}
		for (int i = 0; i < (two ? 2 : 1); i++) {
			Harnessed one = i == 0 ? left : right;
			float side = two ? i == 0 ? 0.52f : -0.52f : 0;
			Vector3f single = new Vector3f(aside).mul(side).add(bar).add(new Vector3f(ahead).mul(0.09f + one.lean() * 0.04f));
			if (two) {
				single.add(i == 0 ? swing : new Vector3f(swing).negate());
			}
			traces(one, single, aside);
		}
		return tip;
	}

	/** The traces of one animal: tight when it pulls, and they hang when it holds back. */
	private void traces(Harnessed one, Vector3f bar, Vector3f aside) {
		float wide = one.build().half() + 0.02f;
		beam(s.wood, DARK, new Vector3f(aside).mul(wide).add(bar), new Vector3f(aside).mul(-wide).add(bar), 0.05f);
		float slack = 0.03f + 0.13f * Math.clamp(0.35f - one.lean(), 0, 1);
		for (int e = -1; e <= 1; e += 2) {
			Vector3f end = new Vector3f(aside).mul(e * (wide - 0.02f)).add(bar);
			strand(s.leather, LEATHER, end, one.onTrunk(e * wide, strap(one), one.build().back() + 0.12f), slack, 0, 0, 0.04f, 4);
		}
	}

	/** Two poles along the flanks of a single animal. */
	private void shafts(Harnessed one) {
		Harnessed.Build b = one.build();
		float up = strap(one) - 0.05f;
		for (int e = -1; e <= 1; e += 2) {
			Vector3f from = onCart(e * half * 0.8f, low, len - 0.1f);
			Vector3f flank = one.onTrunk(e * (b.half() + 0.12f), up, b.back() - 0.05f);
			Vector3f tip = one.onTrunk(e * (b.half() + 0.08f), up + 0.03f, b.front() - 0.02f);
			beam(s.wood, DARK, from, flank, 0.07f);
			beam(s.wood, DARK, flank, tip, 0.07f);
			knot(s.wood, flank, 0.04f);
			if (!s.far) {
				knot(s.metal, tip, 0.045f);
			}
		}
	}

	// --- Leather ---

	/** What one animal wears. */
	private void straps(Harnessed one) {
		Harnessed.Build b = one.build();
		push();
		at.mul(one.trunk());
		boolean llama = b.front() < 0.6f;
		float w = b.half() + (llama ? 0.035f : 0.02f);
		float bottom = b.low() - 0.02f;
		float top = b.high() + (llama ? 0.035f : 0.02f);
		float mid = strap(one);
		float front = b.front() + 0.02f;
		float back = b.back() + 0.12f;
		// In front of the saddle, if there is one.
		float pad = llama ? 0.12f : 0.34f;
		float hip = b.back() + 0.2f;
		if (tier.ordinal() >= CartTier.WAGON.ordinal()) {
			// A rug in the colors of the cart, behind the saddle.
			float from = b.back() + 0.05f;
			float to = one.saddled() ? -0.33f : llama ? 0.05f : 0.2f;
			float out = w + 0.015f;
			box(s.cloth, WHITE, -out, top - 0.24f, from, out, top + 0.012f, to);
			box(s.stripes, WHITE, -out - 0.01f, top - 0.3f, from - 0.01f, out + 0.01f, top - 0.24f, to + 0.01f);
		}
		for (int e = -1; e <= 1; e += 2) {
			float x = e * w;
			// The trace along the flank, to the collar.
			box(s.leather, LEATHER, x - 0.02f, mid - 0.03f, back, x + 0.02f, mid + 0.03f, front);
			box(s.leather, LEATHER, x - 0.018f, bottom, pad, x + 0.018f, top, pad + 0.1f);
			beam(s.leather, LEATHER, x, top - 0.02f, pad + 0.06f, x, mid, front - 0.05f, 0.05f);
			beam(s.leather, LEATHER, x + e * 0.018f, top, hip, x + e * 0.018f, mid, hip - 0.04f, 0.04f);
			box(s.metal, WHITE, x + e * 0.022f - 0.012f, mid - 0.05f, pad, x + e * 0.022f + 0.012f, mid + 0.05f, pad + 0.1f);
			box(s.metal, WHITE, x + e * 0.022f - 0.012f, mid - 0.035f, back - 0.03f, x + e * 0.022f + 0.012f, mid + 0.035f, back + 0.03f);
			// Around the rump, to hold the cart back downhill.
			box(s.leather, LEATHER, x - 0.018f, mid - 0.12f, b.back() - 0.02f, x + 0.018f, mid - 0.05f, back);
			// The rings that the reins run through.
			box(s.metal, WHITE, e * 0.2f - 0.012f, top + 0.02f, pad + 0.02f, e * 0.2f + 0.012f, top + 0.1f, pad + 0.08f);
		}
		box(s.leather, LEATHER, -w, bottom - 0.02f, pad, w, bottom, pad + 0.1f);
		box(s.leather, LEATHER, -w - 0.02f, top, pad - 0.01f, w + 0.02f, top + 0.035f, pad + 0.11f);
		box(s.leather, LEATHER, -w - 0.018f, top + 0.012f, hip - 0.02f, w + 0.018f, top + 0.032f, hip + 0.02f);
		box(s.leather, LEATHER, -w, mid - 0.12f, b.back() - 0.035f, w, mid - 0.05f, b.back() - 0.01f);
		box(s.leather, LEATHER, -w - 0.02f, mid - 0.055f, front - 0.01f, w + 0.02f, mid + 0.055f, front + 0.03f);
		box(s.metal, WHITE, -0.04f, mid - 0.04f, front + 0.025f, 0.04f, mid + 0.04f, front + 0.045f);
		pop();
		if (one.head() != null) {
			bridle(one, llama);
		}
	}

	private void bridle(Harnessed one, boolean llama) {
		Harnessed.Build b = one.build();
		push();
		at.mul(one.head());
		if (!one.saddled()) {
			// With a saddle the game draws a bridle of its own.
			float w = 2.15f / 16;
			float y0 = (llama ? 9.85f : 5.85f) / 16;
			float y1 = (llama ? 14.15f : 11.15f) / 16;
			box(s.leather, LEATHER, -w, y0, b.mouthZ() - 0.035f, w, y1, b.mouthZ() + 0.035f);
			if (!llama) {
				float h = 3.15f / 16;
				box(s.leather, LEATHER, -h, y0, 0.2f / 16, h, y1, 1.3f / 16);
				for (int e = -1; e <= 1; e += 2) {
					beam(s.leather, LEATHER, e * (w + 0.005f), 8.4f / 16, 1.9f / 16, e * (w + 0.005f), b.mouthY(), b.mouthZ(), 0.03f);
				}
			}
		}
		for (int e = -1; e <= 1; e += 2) {
			float x = e * b.mouthX();
			box(s.metal, WHITE, x - 0.014f, b.mouthY() - 0.035f, b.mouthZ() - 0.035f, x + 0.014f, b.mouthY() + 0.035f, b.mouthZ() + 0.035f);
		}
		pop();
	}

	/** From the hands of the driver over the backs to the mouth. Without a driver they are tied to the cart. */
	private void reins(int i) {
		Harnessed one = team.get(i);
		int row = i / 2;
		boolean lone = i == team.size() - 1 && i % 2 == 0;
		for (int e = -1; e <= 1; e += 2) {
			Vector3f last = switch (s.hands) {
				case NONE -> onCart(e * 0.12f, tier.floor + 0.26f, len + 0.62f);
				case HELD -> onCart(s.driver + e * 0.27f, tier.bench() + 0.33f, len + 0.4f);
				case FOLDED -> onCart(s.driver + e * 0.08f, tier.bench() + 0.5f, len + 0.32f);
			};
			for (int r = 0; r < row; r++) {
				Harnessed behind = team.get(r * 2 + (lone ? e > 0 ? 0 : 1 : i % 2));
				Vector3f ring = ring(behind, e, 0.03f * (row - r));
				rein(last, ring, r == 0, one, i * 2 + e + r);
				last = ring;
			}
			Vector3f ring = ring(one, e, 0);
			rein(last, ring, row == 0, one, i * 2 + e);
			rein(ring, one.mouth(e), false, one, i * 2 + e + 7);
		}
	}

	private static Vector3f ring(Harnessed one, int side, float higher) {
		boolean llama = one.build().front() < 0.6f;
		return one.onTrunk(side * 0.2f, one.build().high() + 0.085f + higher, llama ? 0.17f : 0.39f);
	}

	private void rein(Vector3f from, Vector3f to, boolean hand, Harnessed one, int seed) {
		// Taut when they are pulled to brake.
		float loose = s.hands == CartRenderState.Hands.NONE ? 1 : 0.55f - 0.45f * Math.clamp(-one.lean(), 0, 1);
		float far = from.distance(to);
		float swing = (0.006f + 0.03f * one.stride() + 0.13f * s.crack) * (hand ? 1 : 0.45f);
		strand(s.leather, REIN, from, to, 0.1f * far * loose, swing * Math.min(far, 1.4f), s.ageInTicks * (0.35f + 0.25f * s.crack) + seed * 1.9f, 0.021f, hand ? 9 : 5);
	}

	// --- Tools ---

	private static Vector3f middle(Vector3f a, Vector3f b) {
		return new Vector3f(a).add(b).mul(0.5f);
	}

	private void beam(TextureAtlasSprite skin, int color, Vector3f a, Vector3f b, float thick) {
		beam(skin, color, a.x, a.y, a.z, b.x, b.y, b.z, thick);
	}

	private void knot(TextureAtlasSprite skin, Vector3f p, float r) {
		box(skin, WHITE, p.x - r, p.y - r, p.z - r, p.x + r, p.y + r, p.z + r);
	}

	/** Something soft between two points that sags, and through which a wave runs. */
	private void strand(TextureAtlasSprite skin, int color, Vector3f a, Vector3f b, float sag, float swing, float time, float thick, int parts) {
		List<Vector3f> points = new ArrayList<>(parts + 1);
		for (int i = 0; i <= parts; i++) {
			float t = i / (float) parts;
			float belly = 4 * t * (1 - t);
			Vector3f p = new Vector3f(a).lerp(b, t);
			p.y += belly * (swing * (float) Math.sin(t * 8 - time) - sag);
			p.x += belly * swing * 0.6f * (float) Math.sin(t * 6 - time * 0.7f + 1);
			points.add(p);
		}
		for (int i = 0; i < parts; i++) {
			beam(skin, color, points.get(i), points.get(i + 1), thick);
		}
	}

	/** Links that are turned against each other. */
	private void chain(Vector3f a, Vector3f b, float sag) {
		int parts = s.far ? 1 : Math.max(2, Math.round(a.distance(b) / 0.11f));
		Vector3f last = a;
		for (int i = 1; i <= parts; i++) {
			float t = i / (float) parts;
			Vector3f p = new Vector3f(a).lerp(b, t);
			p.y -= 4 * t * (1 - t) * sag;
			beam(s.metal, i % 2 == 0 ? WHITE : DARK, last, p, i % 2 == 0 ? 0.055f : 0.032f);
			last = p;
		}
	}
}
