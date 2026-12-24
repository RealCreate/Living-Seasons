package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.List;

/** What each kind of dragon leaves on armor: flames, ice, flowers, a halo, wisps, fins or a broken ring, all of light. */
abstract class ArmorOrnament extends DragonShape {
	private static final float RAD = Mth.DEG_TO_RAD;
	/** Seconds, for what moves. */
	private final float time = Util.getMillis() % 628319 / 1000f;

	ArmorOrnament(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		super(pose, out, light, overlay);
	}

	private static int pale(int color, float much) {
		return ARGB.linearLerp(much, color, WHITE);
	}

	/** A pointed piece of light that grows upward from where we are, with a short point below. Pitch leans it back. */
	void blade(int color, float pitch, float roll, float length, float wide, float deep) {
		push();
		at.rotateZ(roll * RAD).rotateX(-pitch * RAD);
		float x = wide / 2;
		float z = deep / 2;
		spike(PALE_LIGHT, color, -x, -length, -z, x, 0, z, 0.05f, 0, 0);
		at.rotateX(Mth.PI);
		spike(PALE_LIGHT, color, -x, -length * 0.3f, -z, x, 0, z, 0.05f, 0, 0);
		pop();
	}

	/** One ornament at a place. */
	private void blade(int color, float x, float y, float z, float pitch, float roll, float length, float wide, float deep) {
		push();
		at.translate(x, y, z);
		blade(color, pitch, roll, length, wide, deep);
		pop();
	}

	/** Shards that float around above the head, one of each kind, or the seven of the elder dragon as a crown. */
	void crown(List<DragonKind> kinds, boolean elder) {
		int n = elder ? DragonKind.values().length : kinds.size();
		for (int i = 0; i < n; i++) {
			int color = elder ? EssenceLook.elder(i / (float) n) : EssenceLook.color(kinds.get(i));
			float turn = Mth.TWO_PI * i / n + time * 0.5f;
			push();
			at.translate(0, (elder ? -12.4f : -11.9f) + Mth.sin(time * 1.7f + i * 2.1f) * 0.35f, 0.4f).rotateY(turn).translate(0, 0, elder ? -6.2f : -4.6f);
			blade(color, elder ? -14 : 0, 0, elder ? 4f : 2.4f, elder ? 1.9f : 1.4f, elder ? 1f : 0.9f);
			pop();
		}
	}

	/** Small pieces that float around the chest, more with every kind. */
	void orbit(List<DragonKind> kinds, boolean elder) {
		int n = elder ? 9 : 2 + kinds.size();
		for (int i = 0; i < n; i++) {
			int color = elder ? EssenceLook.elder(i / (float) n) : EssenceLook.color(kinds.get(i % kinds.size()));
			float size = 0.8f + 0.25f * (i % 3);
			push();
			at.rotateY(Mth.TWO_PI * i / n - time * 0.45f).translate(0, 1.5f + i * 5 % 9 + Mth.sin(time * 1.5f + i * 1.7f) * 0.8f, -9.6f - i % 2).rotateY(time * 1.3f + i).rotateZ(0.3f);
			spike(PALE_LIGHT, pale(color, 0.25f), -size / 2, -size, -size / 2, size / 2, 0, size / 2, 0.05f, 0, 0);
			at.rotateX(Mth.PI);
			spike(PALE_LIGHT, color, -size / 2, -size, -size / 2, size / 2, 0, size / 2, 0.05f, 0, 0);
			pop();
		}
	}

	/** The ornament on the helmet. */
	void crest(DragonKind kind) {
		int color = EssenceLook.color(kind);
		push();
		if (kind != DragonKind.SUN && kind != DragonKind.VOID && kind != DragonKind.BLOOM) {
			at.translate(0, -8.6f, 0).scale(1.5f).translate(0, 8.9f, 0);
		}
		switch (kind) {
			case EMBER -> {
				for (int i = 0; i < 5; i++) {
					float flicker = 1 + 0.14f * Mth.sin(time * 7 + i * 1.9f);
					blade(i % 2 == 0 ? color : 0xFFFFB02E, 0, -9.4f, -2.6f + i * 1.3f, 40 + i * 7, 0, (2.4f + i * 0.45f) * flicker, 1f, 1.9f);
				}
			}
			case FROST -> {
				for (int i = -2; i <= 2; i++) {
					float far = Math.abs(i);
					blade(pale(color, 0.25f * (2 - far)), i * 1.4f, -9.1f + far * 0.3f, -1.8f + far * 1.1f, 14, i * 17, 3f - far * 0.6f, 1.3f, 1.1f);
				}
			}
			case BLOOM -> {
				for (int s = -1; s <= 1; s += 2) {
					push();
					at.translate(6.2f * s, -7.4f, 0.4f).rotateZ(1.25f * s);
					flower(color, 3.6f);
					pop();
				}
			}
			case SUN -> {
				push();
				at.translate(0, -6f, 5.6f);
				halo(color, 8.4f, 13);
				pop();
			}
			case SOUL -> {
				for (int s = -1; s <= 1; s += 2) {
					push();
					at.translate(2.6f * s, -8.8f, 0.6f).rotateX(-1.25f);
					wisp(color, 5, 1.3f, s);
					pop();
				}
			}
			case TIDE -> {
				// A sail from the brow to the neck, and fins at the ears.
				for (int i = 0; i < 6; i++) {
					blade(i % 2 == 0 ? color : pale(color, 0.35f), 0, -9.3f + i * i * 0.03f, -2.8f + i * 1.15f, 26 + i * 9, 0, 3.2f - Math.abs(i - 2) * 0.35f, 0.5f, 2.2f);
				}
				for (int s = -1; s <= 1; s += 2) {
					push();
					at.translate(3.9f * s, -6.6f, 0.4f);
					fin(color, s, 3f);
					pop();
				}
			}
			case VOID -> {
				// A ring that broke, and still turns.
				for (int i = 0; i < 6; i++) {
					push();
					at.translate(0, -11.6f, 0.2f).rotateX(0.16f).rotateY(time * 0.6f + i * Mth.TWO_PI / 6).translate(0, Mth.sin(time * 1.3f + i * 2) * 0.25f, -5.2f);
					float half = i % 2 == 0 ? 1.9f : 1.1f;
					box(PALE_LIGHT, i % 2 == 0 ? color : pale(color, 0.3f), -half, -0.65f, -0.5f, half, 0.65f, 0.5f);
					pop();
				}
			}
		}
		pop();
	}

	/** The same as a small sign on the shoulder, where up is away from it. */
	void emblem(DragonKind kind, int side) {
		int color = EssenceLook.color(kind);
		switch (kind) {
			case EMBER -> {
				for (int i = -1; i <= 1; i++) {
					float flicker = 1 + 0.14f * Mth.sin(time * 7 + i * 1.9f + side);
					blade(i == 0 ? 0xFFFFB02E : color, 0, 0, i * 1.7f, 22, 10 * side, (i == 0 ? 2.8f : 2f) * flicker, 1f, 1.6f);
				}
			}
			case FROST -> {
				for (int i = -1; i <= 1; i++) {
					blade(i == 0 ? pale(color, 0.4f) : color, 0, 0, i * 1.5f, -i * 24, 8 * side, i == 0 ? 2.5f : 1.8f, 1.1f, 1.2f);
				}
			}
			case BLOOM -> flower(color, 2.1f);
			case SUN -> {
				push();
				at.rotateY(Mth.HALF_PI);
				halo(color, 2.6f, 7);
				pop();
			}
			case SOUL -> {
				push();
				at.translate(0, -0.6f, 0).rotateX(-0.8f);
				wisp(color, 4, 1.2f, side);
				pop();
			}
			case TIDE -> {
				for (int i = 0; i < 4; i++) {
					blade(i % 2 == 0 ? color : pale(color, 0.35f), 0, 0, -1.8f + i * 1.3f, 20 + i * 12, 10 * side, 2.4f - Math.abs(i - 1) * 0.3f, 0.5f, 1.7f);
				}
			}
			case VOID -> {
				push();
				at.translate(0, -2.2f + Mth.sin(time * 1.6f + side) * 0.3f, 0).rotateY(time * 0.8f * side);
				blade(color, 0, 0, 1.6f, 1.5f, 1.5f);
				pop();
			}
		}
	}

	/** Six petals around a yellow heart, open toward up. */
	private void flower(int color, float size) {
		for (int i = 0; i < 6; i++) {
			push();
			at.rotateY(i * Mth.TWO_PI / 6);
			blade(i % 2 == 0 ? color : pale(color, 0.3f), 66, 0, size, size * 0.62f, 0.4f);
			pop();
		}
		box(PALE_LIGHT, 0xFFFFD84A, -0.55f, -0.75f, -0.55f, 0.55f, 0.1f, 0.55f);
	}

	/** The upper part of a ring, with rays. */
	private void halo(int color, float radius, int pieces) {
		for (int i = 0; i < pieces; i++) {
			float turn = Mth.lerp(i / (pieces - 1f), -115, 115) * RAD;
			push();
			at.rotateZ(turn).translate(0, -radius, 0);
			float half = radius * 230 * RAD / pieces / 2 + 0.1f;
			box(PALE_LIGHT, color, -half, -0.35f, -0.3f, half, 0.35f, 0.3f);
			if (i % 2 == 0) {
				blade(pale(color, 0.4f), 0, 0, radius * 0.28f, 0.9f, 0.5f);
			}
			pop();
		}
	}

	/** A trail of small lights that sways. */
	private void wisp(int color, int pieces, float size, int side) {
		push();
		for (int i = 0; i < pieces; i++) {
			float half = size / 2 * (1 - i / (float) pieces);
			box(PALE_LIGHT, pale(color, 0.45f - i * 0.45f / pieces), -half, -half, -half, half, half, half);
			// They float apart, more and more.
			at.translate(0, -size * 0.92f, 0).rotateZ((0.1f + 0.2f * Mth.sin(time * 2.4f - i * 0.8f)) * side).rotateX(0.14f * Mth.cos(time * 1.9f - i * 0.7f));
		}
		pop();
	}

	/** Three rays of a fin that spreads to the back. */
	private void fin(int color, int side, float length) {
		for (int i = 0; i < 3; i++) {
			blade(i == 1 ? pale(color, 0.35f) : color, 50 + i * 26, 24 * side, length - i * 0.5f, 0.45f, 1.5f);
		}
	}
}
