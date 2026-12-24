package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;

import java.util.List;

/**
 * The scales on a piece of armor, one part of the body at a time. They lie over the armor that is worn, which stays visible
 * between them. Level I has plates, level II lays more of them over each other and adds one pair of horns that lie close to
 * the head, and level III is covered and glows between the scales.
 * The plates and the light take on the colors of the dragons whose scales are on it, and each kind has an ornament of light of
 * its own in place of the horns ({@link ArmorOrnament}). From three kinds on, a shard of each floats over the head. With the scales of the elder
 * dragon the armor is black, the shoulders spread like wings, and seven shards circle as a crown.
 */
final class ArmorShape extends ArmorOrnament {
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
		if (essence.elder()) {
			push();
			at.translate(x * side, y, z);
			blade(EssenceLook.seam(essence, seams++), pitch, out * side, length, thick, thick);
			pop();
		}
	}

	/** Plates that lie over each other like the scales of a dragon, each lifted at its lower end, down along the back. */
	private void spine(int rows) {
		for (int i = rows - 1; i >= 0; i--) {
			float half = 2.3f - i * 0.22f;
			push();
			at.translate(0, 0.4f + i * 10.4f / rows, 3.1f).rotateX(0.26f);
			if (!glow) {
				scales(-half, 0, -0.3f, half, 10.4f / rows + 1f, 0.7f);
			}
			seam(1, -0.3f, 0.5f, 0.6f, 0.3f, 10.4f / rows + 0.4f, 0.95f);
			pop();
		}
	}

	private void head() {
		List<DragonKind> kinds = essence.kinds();
		if (level >= 3) {
			if (essence.elder() || kinds.size() >= 3) {
				crown(kinds, essence.elder());
			} else if (!kinds.isEmpty()) {
				crest(kinds.getFirst());
			}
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
			if (level >= 2 && essence.isEmpty()) {
				// They lie back along the head. The ornaments of the seven kinds take their place.
				horn(s, 4.8f, -7.8f, 0.4f, 84, 6, level == 2 ? 3f : 3.6f, 1.8f, level == 2 ? 2 : 3, 7);
			}
		}
		if (!glow) {
			// The crest, scale over scale.
			int rows = level + 1;
			for (int i = 0; i < rows; i++) {
				push();
				at.translate(0, -9.3f, -5.2f + i * 9f / rows).rotateX(0.2f);
				scales(-1.3f, -0.7f, 0, 1.3f, 0.5f, 9f / rows + 1.2f);
				pop();
			}
		}
	}

	private void body() {
		if (!essence.isEmpty()) {
			orbit(essence.kinds(), essence.elder());
		}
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
		}
		spine(level + 2);
	}

	private void arm(int side) {
		// The bone of the arm sits at the shoulder: out is +x on the left.
		int lames = essence.elder() ? 4 : level;
		for (int i = lames - 1; i >= 0; i--) {
			float lift = essence.elder() ? 0.62f - i * 0.2f : 0.3f - i * 0.14f;
			float wide = essence.elder() ? 7.2f - i * 0.75f : 5.2f - i * 0.25f;
			float deep = 3.8f - i * 0.12f;
			push();
			at.translate(-0.6f * side, -3.3f + i * 1.75f, 0).rotateZ(-lift * side);
			if (!glow) {
				plate(side, i == 0 ? -1.7f : 0.6f, 0, -deep, wide, 1.9f, deep);
			}
			// Light along the lower edge.
			seam(side, wide - 0.35f, 1.5f, -deep + 0.5f, wide + 0.15f, 1.95f, deep - 0.5f);
			pop();
		}
		if (!glow) {
			plate(side, 1.2f, 5.4f, -3.3f, 4.6f, 9.2f, 3.3f);
			if (level >= 2) {
				push();
				at.translate(4.3f * side, 5f, 0).rotateZ(-0.14f * side);
				plate(side, -0.3f, 0, -2.4f, 0.8f, 2.6f, 2.4f);
				pop();
			}
		}
		seam(side, 4.3f, 7.4f, -1.6f, 4.75f, 9f, -1.1f);
		seam(side, 4.3f, 7.4f, 1.1f, 4.75f, 9f, 1.6f);
		List<DragonKind> kinds = essence.kinds();
		if (essence.elder()) {
			crystal(side, 2.4f, -6.2f, 0, 0, 14, 3.2f, 1.8f);
		} else if (level >= 3 && !kinds.isEmpty()) {
			push();
			at.translate(2.6f * side, -4.5f, 0).rotateZ(0.15f * side).scale(1.45f);
			emblem(kinds.getLast(), side);
			pop();
		}
	}

	private void leg(int side) {
		crystal(side, 0, 6.6f, -3.6f, 0, 0, 1.6f, 1.2f);
		for (int i = level - 1; i >= 0; i--) {
			// Plates that hang from the hip.
			push();
			at.translate(1.9f * side, -0.8f + i * 2f, 0).rotateZ((-0.16f + i * 0.03f) * side);
			if (!glow) {
				plate(side, -0.9f, 0, -2.95f + i * 0.1f, 1.2f, 2.6f, 2.95f - i * 0.1f);
			}
			seam(side, 1f, 0.6f, -0.3f, 1.35f, 2.6f, 0.3f);
			pop();
		}
		if (!glow) {
			plate(side, -1.6f, 4.6f, -3.4f, 1.6f, 7.4f, -2.3f);
		}
	}

	private void foot(int side) {
		if (!glow) {
			plate(side, -2.6f, 7.2f, -3.6f, 2.6f, 10.6f, -2.8f);
			plate(side, -3f, 10.4f, -4.2f, 3f, 12.7f, 0.4f);
			if (level >= 2) {
				plate(side, 1.9f, 7.6f, -2.4f, 3.1f, 10.4f, 2.4f);
			}
			// Claws.
			for (int i = -1; i <= 1; i++) {
				push();
				at.translate(i * 1.8f, 12.2f, -4f).rotateX(1.72f);
				spike(HORN, WHITE, -0.5f, -1.5f, -0.5f, 0.5f, 0, 0.5f, 0.15f, 0, 0);
				pop();
			}
		}
		seam(side, -0.35f, 7.6f, -3.85f, 0.35f, 10.3f, -3.5f);
		seam(side, 2.9f, 8f, -0.3f, 3.3f, 10.2f, 0.3f);
	}
}
