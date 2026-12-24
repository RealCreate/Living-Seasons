package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.dragonarmor.DragonEssence;

/**
 * The scales on a piece of armor, one part of the body at a time. They lie over the armor that is worn, which stays visible
 * between them. Level I has plates, level II spikes and horns, and level III is covered and glows between the scales.
 * The plates and the light take on the colors of the dragons whose scales are on it. With those of the elder dragon it is black,
 * with taller horns, crystals, and light that flows through all colors.
 */
final class ArmorShape extends DragonShape {
	enum Part {
		HEAD, BODY, ARM, LEG, FOOT
	}

	private final int level;
	private final boolean glow;
	private final DragonEssence essence;
	/** Counts plates and lines of light, so that each one gets the color of the next kind. */
	private int plates;
	private int seams;

	private ArmorShape(int level, DragonEssence essence, boolean glow, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		super(pose, out, light, overlay);
		this.level = level;
		this.glow = glow;
		this.essence = essence;
	}

	/**
	 * @param side 1 for the left limb and -1 for the right one
	 * @param glow draw only what glows
	 */
	static void draw(Part part, int side, int level, DragonEssence essence, boolean glow, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		ArmorShape shape = new ArmorShape(level, essence, glow, pose, out, light, overlay);
		shape.count(part);
		switch (part) {
			case HEAD -> shape.head();
			case BODY -> shape.body();
			case ARM -> shape.arm(side);
			case LEG -> shape.leg(side);
			case FOOT -> shape.foot(side);
		}
	}

	/** Starts counting anew. The parts of the body start with different kinds. */
	private void count(Part part) {
		plates = part.ordinal() * 2;
		seams = part.ordinal() * 2;
	}

	/** A plate of scales. */
	private void scales(float x0, float y0, float z0, float x1, float y1, float z1) {
		int color = EssenceLook.plate(essence, plates++);
		box(color == 0 ? SCALES : PALE_SCALES, color == 0 ? WHITE : color, x0, y0, z0, x1, y1, z1);
	}

	/** A plate, mirrored for the right side. */
	private void plate(int side, float x0, float y0, float z0, float x1, float y1, float z1) {
		scales(side > 0 ? x0 : -x1, y0, z0, side > 0 ? x1 : -x0, y1, z1);
	}

	/** A thin line of light. */
	private void seam(int side, float x0, float y0, float z0, float x1, float y1, float z1) {
		if (level >= 3) {
			int color = EssenceLook.seam(essence, seams++);
			box(color == 0 ? SEAM : PALE_LIGHT, color == 0 ? WHITE : color, side > 0 ? x0 : -x1, y0, z0, side > 0 ? x1 : -x0, y1, z1);
		}
	}

	/** Something of horn in two or three pieces, each thinner and turned a little further. */
	private void horn(int side, float x, float y, float z, float pitch, float out, float length, float thick, int pieces, float curl) {
		if (glow) {
			return;
		}
		push();
		at.translate(x * side, y, z).rotateZ(out * side * 0.01745f).rotateX(-pitch * 0.01745f);
		float t = thick / 2;
		for (int i = 0; i < pieces; i++) {
			float next = t * (i == pieces - 1 ? 0.05f : 0.72f);
			spike(essence.elder() ? PALE_HORN : HORN, essence.elder() ? 0xFF6A6078 : WHITE, -t, -length, -t, t, 0, t, next / t, 0, 0);
			at.translate(0, -length + 0.2f, 0).rotateX(curl * 0.01745f);
			t = next;
		}
		pop();
	}

	/** A crystal of light, only on elder armor. */
	private void crystal(int side, float x, float y, float z, float pitch, float out, float length, float thick) {
		if (!essence.elder()) {
			return;
		}
		int color = EssenceLook.seam(essence, seams++);
		float t = thick / 2;
		push();
		at.translate(x * side, y, z).rotateZ(out * side * 0.01745f).rotateX(-pitch * 0.01745f);
		spike(PALE_LIGHT, color, -t, -length, -t, t, 0, t, 0.05f, 0, 0);
		// It is pointed at the root as well.
		at.rotateX(3.14159f);
		spike(PALE_LIGHT, color, -t, -length * 0.35f, -t, t, 0, t, 0.05f, 0, 0);
		pop();
	}

	private void head() {
		if (essence.elder()) {
			for (int s = -1; s <= 1; s += 2) {
				horn(s, 4.2f, -8.8f, 0.4f, 34, 30, 6.4f, 2.8f, 4, 20);
				count(Part.HEAD);
				crystal(s, 2.2f, -10f, -4.2f, 8, 12, 3.4f, 1.3f);
				crystal(s, 4.4f, -9.4f, -3.4f, 12, 30, 2.4f, 1.1f);
			}
			crystal(1, 0, -10.4f, -4.8f, 4, 0, 5f, 1.6f);
		}
		for (int s = -1; s <= 1; s += 2) {
			count(Part.HEAD);
			if (!glow) {
				// Brows that meet above the nose, and cheeks.
				push();
				at.translate(0.4f * s, -5.6f, -5.2f).rotateZ(-0.22f * s);
				plate(s, -0.4f, -1.4f, -0.7f, 5.4f, 0.2f, 1.6f);
				pop();
				plate(s, 4.7f, -5f, -4.8f, 5.7f, 0.2f, 0.4f);
				plate(s, 1.2f, -9.7f, -4.4f, 4.6f, -8.8f, 4.6f);
				if (level >= 2) {
					plate(s, 5f, -7.8f, -2f, 6f, -2.6f, 4f);
				}
			}
			seam(s, 1.1f, -4.9f, -5.5f, 4.2f, -4.4f, -5f);
			seam(s, 5.6f, -4.2f, -4f, 5.95f, -3.6f, 0f);
			if (level == 1) {
				horn(s, 3.6f, -8.6f, 2.6f, 55, 22, 3.6f, 1.8f, 1, 0);
			} else {
				horn(s, 3.8f, -8.4f, 2.2f, 62, 24, level == 2 ? 3.6f : 4.4f, 2.4f, level == 2 ? 2 : 3, 26);
				horn(s, 5.2f, -3.4f, 3f, 80, 30, 2.6f, 1.4f, level - 1, 18);
			}
		}
		if (!glow) {
			scales(-1.2f, -10.1f, -5.4f, 1.2f, -8.6f, 5f);
		}
		for (int i = 0; i < (level >= 3 ? 4 : level == 2 ? 2 : 0); i++) {
			horn(1, 0, -9.7f, -2.6f + i * 2.3f, 34, 0, 2.8f - i * 0.35f, 1.4f, 1, 0);
		}
	}

	private void body() {
		// The heart of the elder dragon.
		crystal(1, 0, 4.4f, -4.4f, 0, 0, 3.2f, 2.2f);
		crystal(1, 2.4f, 2.6f, -4f, 0, 24, 1.8f, 1.1f);
		crystal(-1, 2.4f, 2.6f, -4f, 0, 24, 1.8f, 1.1f);
		// Rows of breast plates, each over the one below.
		int rows = level == 1 ? 2 : level == 2 ? 3 : 4;
		for (int row = rows - 1; row >= 0; row--) {
			float half = 4.9f - row * 0.55f;
			float y = 0.6f + row * 2.7f;
			float z = -3.35f - (rows - 1 - row) * 0.22f;
			if (!glow) {
				push();
				at.translate(0, y, z).rotateX(-0.09f);
				plates += 1 - EssenceLook.cycle(essence) % 2; // so that the same color is not above itself
				scales(-half, 0, -0.3f, -0.25f, 2.9f, 0.7f);
				scales(0.25f, 0, -0.3f, half, 2.9f, 0.7f);
				pop();
			}
		}
		seam(1, -0.35f, 0.8f, -3.75f, 0.35f, 10.4f, -3.2f);
		if (!glow) {
			scales(-5.3f, -0.9f, -3.2f, 5.3f, 0.7f, 3.3f);
			// The ridge along the spine.
			scales(-1.4f, 0.4f, 3f, 1.4f, 10.6f, 3.8f);
		}
		for (int i = 0; i < level + 1; i++) {
			horn(1, 0, 2.4f + i * 2.6f, 3.4f, 118, 0, 2.6f - i * 0.25f, 1.5f, 1, 0);
		}
	}

	private void arm(int side) {
		if (essence.elder()) {
			horn(side, 3.8f, -3.4f, 0, 0, 44, 5.2f, 2.6f, 3, 0);
			crystal(side, 2.2f, -3.6f, -2.2f, 14, 16, 3.4f, 1.4f);
			crystal(side, 2.2f, -3.6f, 2.2f, -14, 16, 3.4f, 1.4f);
			seam(side, 2.6f, 5.9f, -3.6f, 3.1f, 8.8f, -3.2f);
		}
		// The bone of the arm sits at the shoulder: out is +x on the left.
		if (!glow) {
			push();
			at.rotateZ(-0.1f * side);
			plate(side, -2.3f, -3.7f, -3.4f, 4.5f, -0.4f, 3.4f);
			plate(side, 1f, -1.2f, -3.7f, 5f, 1.6f, 3.7f);
			if (level >= 2) {
				plate(side, 1.4f, 0.9f, -3.4f, 4.9f, 3.4f, 3.4f);
			}
			pop();
			plate(side, 1.2f, 5.4f, -3.3f, 4.6f, 9.2f, 3.3f);
		}
		seam(side, 4.3f, 5.9f, -1.6f, 4.75f, 8.8f, -1.1f);
		seam(side, 4.3f, 5.9f, 1.1f, 4.75f, 8.8f, 1.6f);
		seam(side, 1.6f, 1.5f, -3.8f, 5.05f, 1.9f, 3.8f);
		horn(side, 2.4f, -3.4f, 0, 0, 28, level >= 3 ? 4f : 2.6f, 2f, level >= 3 ? 2 : 1, 0);
		if (level >= 2) {
			horn(side, 3.6f, -2.4f, -1.8f, -14, 52, 2.6f, 1.5f, 1, 0);
			horn(side, 3.6f, -2.4f, 1.8f, 14, 52, 2.6f, 1.5f, 1, 0);
		}
		if (level >= 3) {
			horn(side, 4.4f, 8.6f, 1.6f, 40, 60, 3f, 1.4f, 1, 0);
		}
	}

	private void leg(int side) {
		crystal(side, 0, 6f, -3.7f, 0, 0, 2f, 1.3f);
		if (!glow) {
			plate(side, 0.4f, -0.6f, -2.95f, 3.2f, 3f, 2.95f);
			plate(side, 0.9f, 2.4f, -2.75f, 2.95f, level >= 2 ? 6.4f : 5f, 2.75f);
			plate(side, -1.6f, 4.6f, -3.4f, 1.6f, 7.4f, -2.3f);
		}
		seam(side, 3f, -0.2f, -0.3f, 3.35f, 6f, 0.3f);
		if (level >= 2) {
			horn(side, 0, 5.8f, -3f, -52, 0, 2.6f, 1.6f, 1, 0);
		}
		if (level >= 3) {
			horn(side, 2.8f, 2.4f, 0.4f, 24, 66, 2.6f, 1.4f, 1, 0);
		}
	}

	private void foot(int side) {
		crystal(side, 3f, 8.6f, 0, 10, 24, 2.6f, 1.2f);
		if (!glow) {
			plate(side, -2.6f, 7.2f, -3.6f, 2.6f, 10.6f, -2.8f);
			plate(side, -3f, 10.4f, -4.2f, 3f, 12.7f, 0.4f);
			for (int i = -1; i <= 1; i++) {
				push();
				at.translate(i * 1.8f, 12f, -4f).rotateX(1.72f);
				spike(HORN, WHITE, -0.6f, -2.2f, -0.6f, 0.6f, 0, 0.6f, 0.15f, 0, 0);
				pop();
			}
		}
		seam(side, -0.35f, 7.6f, -3.85f, 0.35f, 10.3f, -3.5f);
		if (level >= 2) {
			horn(side, 0, 9.4f, 2.9f, 74, 0, 3f, 1.5f, 1, 0);
		}
		if (level >= 3) {
			horn(side, 2.8f, 9.6f, 0.6f, 50, 50, 3f, 1.4f, 1, 0);
		}
	}
}
