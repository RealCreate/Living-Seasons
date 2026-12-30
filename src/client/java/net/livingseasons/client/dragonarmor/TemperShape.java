package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.bosses.BossKind;
import net.livingseasons.dragonarmor.Tempering;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * What the steps of netherite armor look like. A new look comes every ten steps: up to the fifth more is forged onto the
 * armor, and after that its metal takes another color every time and more shards of light float around it. The light has the
 * color of the boss whose heart is in the piece.
 */
final class TemperShape extends ArmorOrnament {
	/** Looks that add something to the shape. */
	private static final int SHAPES = 5;
	private static final int MOST_SHARDS = 12;
	private static final int[] METALS = {0xFFB4B8C4, 0xFFC88A50, 0xFFE6EAF6, 0xFFF2C452, 0xFFFFF0C0, 0xFF5A4A78, 0xFF4FB08A, 0xFFD05A5A};

	private final int look;
	private final boolean glow;
	private final int metal;
	private final int light;
	/** How far out it sits, to lie over the scales of dragons. */
	private final float out;

	private TemperShape(int look, boolean scales, EquipmentSlot slot, boolean glow, PoseStack.Pose pose, VertexConsumer buffer, int brightness, int overlay) {
		super(pose, buffer, brightness, overlay);
		BossKind boss = Tempering.boss(slot);
		this.look = look;
		this.glow = glow;
		this.metal = metal(look);
		this.light = 0xFF000000 | boss.color;
		this.out = scales ? 0.75f : 0;
	}

	static void draw(ArmorShape.Part part, int side, int look, boolean scales, EquipmentSlot slot, boolean glow, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		TemperShape shape = new TemperShape(look, scales, slot, glow, pose, out, light, overlay);
		switch (part) {
			case HEAD -> shape.head();
			case BODY -> shape.body();
			case ARM -> shape.arm(side);
			case LEG -> shape.leg(side);
			case FOOT -> shape.foot(side);
		}
	}

	/** After the first few every look has a color of its own: the golden angle never comes back to where it was. */
	private static int metal(int look) {
		return look <= METALS.length ? METALS[look - 1] : 0xFF000000 | Mth.hsvToRgb((look * 0.381966f) % 1f, 0.55f, 0.95f);
	}

	// --- Pieces ---

	private void plate(float x0, float y0, float z0, float x1, float y1, float z1) {
		if (!glow) {
			box(PALE_HORN, metal, x0, y0, z0, x1, y1, z1);
		}
	}

	/** Mirrored for the right side. */
	private void plate(int side, float x0, float y0, float z0, float x1, float y1, float z1) {
		plate(side > 0 ? x0 : -x1, y0, z0, side > 0 ? x1 : -x0, y1, z1);
	}

	/** A band around a limb. */
	private void band(float x, float y0, float y1, float z) {
		plate(-x, y0, -z, x, y1, -z + 0.6f);
		plate(-x, y0, z - 0.6f, x, y1, z);
		plate(-x, y0, -z, -x + 0.6f, y1, z);
		plate(x - 0.6f, y0, -z, x, y1, z);
	}

	/** A pointed piece of metal with a line of light in it. */
	private void point(float x, float y, float z, float pitch, float roll, float length, float wide) {
		push();
		at.translate(x, y, z).rotateZ(roll * Mth.DEG_TO_RAD).rotateX(-pitch * Mth.DEG_TO_RAD);
		if (!glow) {
			spike(PALE_HORN, metal, -wide / 2, -length, -wide * 0.35f, wide / 2, 0, wide * 0.35f, 0.08f, 0, 0);
		}
		if (look >= 3) {
			spike(PALE_LIGHT, light, -wide * 0.16f, -length * 0.8f, -wide * 0.42f, wide * 0.16f, 0, wide * 0.42f, 0.1f, 0, 0);
		}
		pop();
	}

	/** A cut stone that shines. */
	private void gem(float x, float y, float z, float size) {
		push();
		at.translate(x, y, z).rotateZ(Mth.HALF_PI / 2);
		plate(-size * 0.75f, -size * 0.75f, -size * 0.2f, size * 0.75f, size * 0.75f, size * 0.35f);
		box(PALE_LIGHT, light, -size / 2, -size / 2, -size * 0.45f, size / 2, size / 2, size * 0.2f);
		pop();
	}

	private int shards() {
		return look < SHAPES ? 0 : Math.min(MOST_SHARDS, 3 + look - SHAPES);
	}

	/** Shards of light on a ring, which turns slowly. */
	private void ring(float y, float far, float size) {
		int n = shards();
		for (int i = 0; i < n; i++) {
			push();
			at.rotateY(Mth.TWO_PI * i / n + time * 0.4f).translate(0, y + Mth.sin(time * 1.6f + i * 1.9f) * 0.4f, -far);
			blade(i % 2 == 0 ? light : ARGB.linearLerp(0.5f, light, metal), 0, 0, size, size * 0.42f, size * 0.3f);
			pop();
		}
	}

	// --- Where they go ---

	private void head() {
		float o = 5.35f + out;
		band(o, -7.2f, -5.9f, o);
		gem(0, -6.9f, -o - 0.1f, 1.5f);
		if (look >= 2) {
			point(0, -7f, -o + 0.2f, 0, 0, 3.4f, 1.5f);
			for (int s = -1; s <= 1; s += 2) {
				point(2.6f * s, -7f, -o + 0.2f, 0, 8 * s, 2.5f, 1.2f);
			}
		}
		if (look >= 3) {
			for (int s = -1; s <= 1; s += 2) {
				for (int i = 0; i < 3; i++) {
					point((o - 0.2f) * s, -7f, -3.2f + i * 3.2f, 0, 10 * s, 2.6f - i * 0.4f, 1.2f);
				}
			}
		}
		if (look >= 4) {
			for (int s = -1; s <= 1; s += 2) {
				for (int i = 0; i < 3; i++) {
					point((o + 0.3f) * s, -5.6f + i * 1.3f, 0.5f, 52 + i * 14, 16 * s, 6.4f - i * 1.3f, 1.5f);
				}
			}
		}
		ring(-13.6f - out, 4.4f, 2.4f);
	}

	private void body() {
		float z = 3.5f + out;
		plate(-4.6f, -0.6f, -z, 4.6f, 1f, -z + 0.7f);
		plate(-5.2f - out * 0.3f, 9.6f, -z, 5.2f + out * 0.3f, 11.2f, z);
		gem(0, 10.4f, -z - 0.1f, 1.6f);
		if (look >= 2) {
			for (int s = -1; s <= 1; s += 2) {
				push();
				at.translate(2.3f * s, 4.8f, -z - 0.15f).rotateZ(0.42f * s);
				plate(-0.7f, -4.4f, -0.3f, 0.7f, 4.8f, 0.5f);
				pop();
			}
			gem(0, 3.4f, -z - 0.5f, 2.6f);
		}
		if (look >= 3) {
			for (int s = -1; s <= 1; s += 2) {
				push();
				at.translate(2.3f * s, 4.8f, -z - 0.5f).rotateZ(0.42f * s);
				box(PALE_LIGHT, light, -0.2f, -3.6f, -0.15f, 0.2f, 4f, 0.2f);
				pop();
			}
		}
		if (look >= 4) {
			for (int s = -1; s <= 1; s += 2) {
				for (int i = 0; i < 3; i++) {
					point(3.2f * s, 1.5f + i * 3f, z, 118, 0, 3.6f - i * 0.7f, 1.4f);
				}
			}
		}
		ring(6f, 10.5f, 2f);
	}

	private void arm(int side) {
		float z = 3.1f + out;
		push();
		at.translate(1f * side, 0, 0);
		// Close to the bare arm, or around the plate that the scales have there.
		float wrist = out > 0 ? 3.9f : 2.45f;
		band(wrist, 6.6f, 8.6f, wrist);
		if (look >= 2) {
			plate(side, -2.4f, -3.9f - out, -z - 0.3f, 3.9f + out, -2.6f - out, z + 0.3f);
			plate(side, 3f + out, -3.9f - out, -z - 0.3f, 3.9f + out, 0.4f, z + 0.3f);
		}
		if (look >= 3) {
			for (int i = -1; i <= 1; i++) {
				point((2.6f + out) * side, -3.6f - out, i * 2f, 0, 32 * side, i == 0 ? 4f : 2.8f, 1.4f);
			}
		}
		if (look >= 4) {
			for (int i = 0; i < 2; i++) {
				point((3f + out) * side, 6.4f - i * 1.8f, 0, 0, 128 * side, 2.8f - i * 0.5f, 1.4f);
			}
		}
		if (look >= SHAPES) {
			push();
			at.translate((4.6f + out) * side, -8.6f - out + Mth.sin(time * 1.5f + side) * 0.4f, 0);
			blade(light, 0, 18 * side, 3.6f, 1.4f, 1f);
			pop();
		}
		pop();
	}

	private void leg(int side) {
		float z = 2.9f + out;
		band(2.9f + out * 0.5f, 1.4f, 2.7f, z);
		if (look >= 2) {
			plate(-1.8f, 4.4f, -z - 0.6f, 1.8f, 7.6f, -z + 0.6f);
			gem(0, 6f, -z - 0.6f, 1.4f);
		}
		if (look >= 3) {
			point(0, 4.6f, -z - 0.2f, -24, 0, 2.6f, 1.6f);
		}
		if (look >= 4) {
			for (int i = 0; i < 2; i++) {
				point((2.6f + out * 0.5f) * side, 2.4f + i * 2.4f, 0, 0, 150 * side, 3f, 2.2f - i * 0.4f);
			}
		}
		if (look >= SHAPES) {
			box(PALE_LIGHT, light, -2.5f, 1.85f, -z - 0.12f, 2.5f, 2.25f, -z + 0.1f);
			box(PALE_LIGHT, light, -2.5f, 1.85f, z - 0.1f, 2.5f, 2.25f, z + 0.12f);
		}
	}

	private void foot(int side) {
		float z = 3.1f + out;
		band(3.1f + out * 0.5f, 7.6f, 8.8f, z);
		if (look >= 2) {
			plate(-2.7f, 10f, -z - 1.1f, 2.7f, 12.2f, -z + 0.4f);
		}
		if (look >= 3) {
			point(0, 10.6f, z - 0.4f, 100, 0, 3f, 1.4f);
			point(0, 10.8f, -z - 0.6f, -70, 0, 2f, 1.6f);
		}
		if (look >= 4) {
			for (int i = 0; i < 3; i++) {
				point((3f + out * 0.5f) * side, 8.6f + i * 0.9f, 0.6f, 42 + i * 20, 22 * side, 4.2f - i * 0.9f, 1.2f);
			}
		}
		if (look >= SHAPES) {
			box(PALE_LIGHT, light, -2.6f, 8f, -z - 0.12f, 2.6f, 8.4f, -z + 0.1f);
			box(PALE_LIGHT, light, -2f, 12f, -z - 1.25f, 2f, 12.3f, -z - 0.9f);
		}
	}
}
