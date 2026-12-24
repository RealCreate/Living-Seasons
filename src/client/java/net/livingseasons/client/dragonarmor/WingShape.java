package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * A pair of dragon wings: an upper arm, a forearm, a claw at the wrist and four fingers with skin between them. Every bone
 * points along two angles, one in the plane of the wing and one around the body, and a pose is a set of those.
 */
final class WingShape extends DragonShape {
	private static final int FINGERS = 4;
	/** Pieces that each finger bends in. */
	private static final int JOINTS = 6;
	/** Strips of skin between two fingers. */
	private static final int STRIPS = 4;
	private static final float ARM = 8;
	private static final float FOREARM = 13;
	private static final float[] FINGER = {31, 29, 25, 19};

	/**
	 * Angles in degrees. In the plane 0 is straight out, 90 down along the back and -90 up. Around the body 0 is straight to
	 * the side, 90 to the back and -90 to the front.
	 */
	private record Bones(float arm, float forearm, float[] fingers, float armTurn, float forearmTurn, float fingerTurn, float length, float bend) {
		Bones to(Bones o, float t) {
			float[] f = new float[FINGERS];
			for (int i = 0; i < FINGERS; i++) {
				f[i] = Mth.lerp(t, fingers[i], o.fingers[i]);
			}
			return new Bones(Mth.lerp(t, arm, o.arm), Mth.lerp(t, forearm, o.forearm), f, Mth.lerp(t, armTurn, o.armTurn), Mth.lerp(t, forearmTurn, o.forearmTurn),
				Mth.lerp(t, fingerTurn, o.fingerTurn), Mth.lerp(t, length, o.length), Mth.lerp(t, bend, o.bend));
		}
	}

	private static final Bones FOLDED = new Bones(52, -78, new float[]{72, 77, 82, 87}, 46, 60, 62, 0.72f, 6);
	private static final Bones OPEN = new Bones(12, -30, new float[]{-10, 20, 49, 78}, 8, 5, 2, 1f, 14);
	private static final Bones DIVING = new Bones(42, 14, new float[]{62, 68, 75, 83}, 24, 20, 14, 0.85f, 6);
	private static final Bones WRAPPED = new Bones(-10, 2, new float[]{20, 42, 62, 84}, 24, -88, -166, 0.7f, 8);

	private final WingMotion.Pose move;
	private final int shards;
	private final boolean glow;
	private final boolean elder;

	private WingShape(WingMotion.Pose move, int shards, boolean elder, boolean glow, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		super(pose, out, light, overlay);
		this.move = move;
		this.shards = shards;
		this.glow = glow;
		this.elder = elder;
	}

	/** @param glow draw only what glows */
	static void draw(WingMotion.Pose move, int shards, boolean elder, boolean glow, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		WingShape shape = new WingShape(move, shards, elder, glow, pose, out, light, overlay);
		if (elder) {
			shape.wash = glow ? EssenceLook.elder(0) : 0xFF6E687C;
		}
		shape.wing(1);
		shape.wing(-1);
	}

	/** Up, then a hard push down, then back to rest. In degrees. */
	private static float beat(float t) {
		if (t <= 0 || t >= 1) {
			return 0;
		}
		if (t < 0.22f) {
			return 48 * Mth.sin(t / 0.22f * Mth.HALF_PI);
		}
		if (t < 0.55f) {
			return Mth.lerp((1 - Mth.cos((t - 0.22f) / 0.33f * Mth.PI)) / 2, 48, -52);
		}
		return -52 * (1 + Mth.cos((t - 0.55f) / 0.45f * Mth.PI)) / 2;
	}

	/** The beat that a part of the wing feels: the further out, the later. */
	private float lift(float late) {
		float slow = Mth.sin(move.paddle() - late * 7) * 26 * move.effort();
		float sway = Mth.sin(move.age() * 0.09f - late * 5) * 3.5f;
		return (beat(move.stroke() - late) + (slow + sway) * (1 - 0.7f * move.dive())) * move.spread() * (1 - move.wrap());
	}

	private static Vector3f way(float plane, float turn, float length) {
		float a = plane * Mth.DEG_TO_RAD;
		float b = turn * Mth.DEG_TO_RAD;
		return new Vector3f(Mth.cos(a) * Mth.cos(b), Mth.sin(a), Mth.cos(a) * Mth.sin(b)).mul(length);
	}

	private void wing(int side) {
		Bones b = FOLDED.to(OPEN.to(DIVING, move.dive()), move.spread()).to(WRAPPED, move.wrap());
		float rest = 1 - Math.max(move.spread(), move.wrap());
		float breath = Mth.sin(move.age() * 0.07f) * 2 * rest;
		float shake = Mth.sin(move.age() * 2.2f) * move.shake() * 5;
		float bank = move.bank() * side;
		// One wing lies over the other when both close around the body.
		float over = side > 0 ? 0 : -0.9f * move.wrap();

		Vector3f shoulder = new Vector3f(2.4f, 1.8f, 2.6f);
		Vector3f elbow = new Vector3f(shoulder).add(way(b.arm, b.armTurn + lift(0) + bank + breath, ARM));
		Vector3f wrist = new Vector3f(elbow).add(way(b.forearm + breath * 0.5f, b.forearmTurn + lift(0.07f) * 1.1f + bank + breath + shake, FOREARM * Mth.lerp(move.spread(), 0.92f, 1f)));
		wrist.z += over;
		Vector3f[][] finger = new Vector3f[FINGERS][JOINTS + 1];
		for (int f = 0; f < FINGERS; f++) {
			Vector3f joint = new Vector3f(wrist);
			finger[f][0] = new Vector3f(joint);
			for (int j = 1; j <= JOINTS; j++) {
				float t = (j - 0.5f) / JOINTS;
				float turn = b.fingerTurn + lift(0.12f + 0.1f * t) * (1.1f + 0.35f * t) + bank + breath + shake;
				joint.add(way(b.fingers[f] + b.bend * (t - 0.3f), turn, FINGER[f] * b.length / JOINTS));
				finger[f][j] = new Vector3f(joint);
			}
		}
		Vector3f hip = new Vector3f(1.6f, 11.2f, 2.4f);
		Vector3f[] inner = new Vector3f[JOINTS + 1];
		for (int j = 0; j <= JOINTS; j++) {
			float t = j / (float) JOINTS;
			inner[j] = t < 0.4f ? new Vector3f(wrist).lerp(elbow, t / 0.4f) : new Vector3f(elbow).lerp(hip, (t - 0.4f) / 0.6f);
		}

		// The skin hangs a little, and fills with air on the way down.
		float air = (2.2f - lift(0.1f) * 0.05f) * move.spread() + 0.5f * rest;
		for (int f = 0; f + 1 < FINGERS; f++) {
			skin(side, MEMBRANE, finger[f], finger[f + 1], air, 0.2f, f % 2 == 1);
		}
		skin(side, INNER, finger[FINGERS - 1], inner, air * 0.8f, 0.24f, false);
		if (!glow) {
			// The small sail in front of the elbow.
			Vector3f a = turned(side, shoulder);
			Vector3f c = turned(side, wrist);
			quad(WHITE, a, turned(side, elbow), c, new Vector3f(a).lerp(c, 0.5f).lerp(turned(side, elbow), 0.25f), INNER.u(), INNER.v() + 12, INNER.u() + 8, INNER.v() + 2, INNER.u() + 20, INNER.v() + 12, INNER.u() + 10, INNER.v() + 8, true);
			bones(side, shoulder, elbow, wrist, finger, b);
		}
		if (shards > 0) {
			shards(side, shoulder, elbow, wrist, finger);
		}
	}

	private Vector3f turned(int side, Vector3f v) {
		return new Vector3f(v.x * side, v.y, v.z);
	}

	/** Skin between two bones, with an edge that curves in between their tips. */
	private void skin(int side, Skin skin, Vector3f[] a, Vector3f[] b, float air, float scallop, boolean mirrored) {
		Vector3f[][] net = new Vector3f[STRIPS + 1][JOINTS + 1];
		Vector3f n = new Vector3f(a[JOINTS]).sub(a[0]).cross(new Vector3f(b[JOINTS]).sub(a[0]));
		if (n.lengthSquared() > 1e-6f) {
			n.normalize();
		}
		if (n.z < 0) {
			n.negate();
		}
		for (int s = 0; s <= STRIPS; s++) {
			float u = s / (float) STRIPS;
			float mid = Mth.sin(u * Mth.PI);
			for (int j = 0; j <= JOINTS; j++) {
				float v = j / (float) JOINTS;
				Vector3f p = new Vector3f(a[j]).lerp(b[j], u);
				p.lerp(a[0], scallop * mid * v * v);
				p.add(n.x * air * mid * v, n.y * air * mid * v, n.z * air * mid * v);
				net[s][j] = turned(side, p);
			}
		}
		for (int s = 0; s < STRIPS; s++) {
			float u0 = skin.u() + skin.w() * (mirrored ? 1 - s / (float) STRIPS : s / (float) STRIPS);
			float u1 = skin.u() + skin.w() * (mirrored ? 1 - (s + 1) / (float) STRIPS : (s + 1) / (float) STRIPS);
			for (int j = 0; j < JOINTS; j++) {
				float v0 = skin.v() + skin.h() * j / (float) JOINTS;
				float v1 = skin.v() + skin.h() * (j + 1) / (float) JOINTS;
				quad(WHITE, net[s][j], net[s + 1][j], net[s + 1][j + 1], net[s][j + 1], u0, v0, u1, v0, u1, v1, u0, v1, true);
			}
		}
	}

	private void bones(int side, Vector3f shoulder, Vector3f elbow, Vector3f wrist, Vector3f[][] finger, Bones b) {
		limb(SCALES, WHITE, turned(side, shoulder), turned(side, elbow), 3.2f, 2.3f);
		limb(SCALES, WHITE, turned(side, elbow), turned(side, wrist), 2.4f, 1.8f);
		knot(side, elbow, 1.5f);
		knot(side, wrist, 1.3f);
		for (int f = 0; f < FINGERS; f++) {
			for (int j = 0; j < JOINTS; j++) {
				float t = j / (float) JOINTS;
				limb(BONE, WHITE, turned(side, finger[f][j]), turned(side, finger[f][j + 1]), Mth.lerp(t, 1.3f, 0.6f), Mth.lerp(t + 1f / JOINTS, 1.3f, 0.6f));
			}
			Vector3f tip = finger[f][JOINTS];
			Vector3f on = new Vector3f(tip).sub(finger[f][JOINTS - 1]).normalize(2.4f).add(tip);
			limb(HORN, WHITE, turned(side, tip), turned(side, on), 0.8f, 0.05f);
		}
		// The claw at the wrist points on, away from the elbow, and curves up.
		Vector3f on = new Vector3f(wrist).sub(elbow).normalize(3.2f).add(wrist);
		on.y -= 0.8f;
		Vector3f end = new Vector3f(on).add(way(b.fingers[0] + 25, b.fingerTurn, 2f));
		limb(HORN, WHITE, turned(side, wrist), turned(side, on), 1.5f, 1f);
		limb(HORN, WHITE, turned(side, on), turned(side, end), 1f, 0.05f);
	}

	private void knot(int side, Vector3f p, float r) {
		push();
		at.translate(p.x * side, p.y, p.z).rotateY(0.7f).rotateX(0.7f);
		box(SCALES, WHITE, -r, -r, -r, r, r, r);
		pop();
	}

	/** Shards stand along the bones like the plates of a crocodile: on the forearm, then the upper arm, then the fingers. */
	private void shards(int side, Vector3f shoulder, Vector3f elbow, Vector3f wrist, Vector3f[][] finger) {
		row(side, elbow, wrist, finger[1][3], 5, 3.4f);
		if (shards >= 2) {
			row(side, shoulder, elbow, finger[3][3], 3, 3f);
			for (int j = 0; j < 3; j++) {
				row(side, finger[0][j], finger[0][j + 1], finger[1][j + 1], 1, 2.6f);
			}
		}
		if (shards >= 3) {
			for (int f = 1; f < FINGERS; f++) {
				for (int j = 0; j < 3; j++) {
					row(side, finger[f][j], finger[f][j + 1], finger[0][j + 1], 1, 2.2f);
				}
			}
		}
	}

	/** A row of shards from one point to another, pointing away from the skin on both of its sides. */
	private void row(int side, Vector3f from, Vector3f to, Vector3f skin, int n, float size) {
		Vector3f along = new Vector3f(to).sub(from).normalize();
		Vector3f out = new Vector3f(along).cross(new Vector3f(skin).sub(from));
		if (out.lengthSquared() < 1e-6f) {
			return;
		}
		out.normalize();
		if (out.z < 0) {
			out.negate();
		}
		for (int i = 0; i < n; i++) {
			Vector3f root = new Vector3f(from).lerp(to, (i + 0.5f) / n);
			float s = size * (i % 2 == 0 ? 1f : 0.75f);
			Vector3f tip = new Vector3f(root).add(out.x * s - along.x * s * 0.45f, out.y * s - along.y * s * 0.45f, out.z * s - along.z * s * 0.45f);
			// Those on elder armor shine in its colors, which run along the wing.
			limb(elder ? PALE_LIGHT : SHARD, elder ? EssenceLook.elder((from.x + root.y) * 0.02f) : glow && shards < 3 ? 0xFF585858 : WHITE, turned(side, root), turned(side, tip), 1.7f, 0.15f);
		}
	}
}
