package net.livingseasons.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Set;

/**
 * The skin of one wing. It is a single sheet between the bones: neighbouring parts share their edges, so that nothing
 * gapes or overlaps however the wing is bent. The texture is still that of three flat sails, from tools/dragon.
 *
 * <p>Ribs hold it. One runs along the body, one starts at each of the two joints, and behind the last bone they fan out
 * from the second joint. On the ground the ribs lie together along the flank, and the skin between them falls in pleats.
 *
 * <p>All places are in the space of the whole model, in its pixels.
 */
final class Membrane extends ModelPart.Cube {
	/** One of the three sails: its place in the texture, its size, and where its corner is on the bone. */
	record Sheet(float u, float v, float wide, float deep, float x, float z) {
	}

	private static final int ALONG = 4;
	private static final int DOWN = 4;
	private static final int SIDES = 4;
	/** The fan is cut every 15 degrees. Every second cut is a finger. */
	static final int FAN = 6;

	/** Whether the bones in the skin stand out of it, instead of being painted on. */
	boolean ribs;
	private final Sheet[] sheets;
	private final float textureWidth;
	private final float textureHeight;
	private final Vector3f[][] inner = grid(ALONG + 1), outer = grid(ALONG + 1), fan = grid(FAN + 1);
	/** From the shoulder, from the two joints, and the directions of the fan from the last bone (0) to the second joint's rib. */
	private final Vector3f root = new Vector3f(), first = new Vector3f(), second = new Vector3f();
	final Vector3f[] fingers = row(FAN + 1);
	/** How long the skin is on each of them, as a part of its full length. */
	final float[] lengths = new float[FAN + 1];

	Membrane(Sheet[] sheets, int textureWidth, int textureHeight) {
		super(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, textureWidth, textureHeight, Set.of());
		this.sheets = sheets;
		this.textureWidth = textureWidth;
		this.textureHeight = textureHeight;
	}

	private static Vector3f[] row(int n) {
		Vector3f[] row = new Vector3f[n];
		for (int i = 0; i < n; i++) {
			row[i] = new Vector3f();
		}
		return row;
	}

	private static Vector3f[][] grid(int n) {
		Vector3f[][] grid = new Vector3f[n][];
		for (int i = 0; i < n; i++) {
			grid[i] = row(DOWN + 1);
		}
		return grid;
	}

	private static Vector3f column(Matrix4f m, int k) {
		return m.getColumn(k, new Vector3f()).normalize();
	}

	private static Vector3f place(Matrix4f m) {
		return m.getTranslation(new Vector3f()).mul(16);
	}

	/** How the ribs lie when the wing is folded, on the left side: x away from the body, y down, z back. And how much of their length is left. */
	record Fold(Vector3f root, Vector3f first, Vector3f second, float rootLength, float firstLength, float secondLength, float fanLength) {
	}

	/**
	 * Stretches the skin over the bones.
	 *
	 * @param air 0 folded, 1 spread
	 * @param rootLength how much of its length it keeps along the body when it is spread
	 * @param puff how far the wind bulges it out upwards, in pixels
	 */
	void stretch(Matrix4f body, Matrix4f wing, Matrix4f mid, Matrix4f tip, float sign, float air, Fold fold, float rootLength, float puff, float scale) {
		Vector3f shoulder = place(wing), elbow = place(mid), wrist = place(tip);
		// The bones run away from the body, on the right side against x.
		Vector3f bone = column(tip, 0).mul(sign);
		rib(root, body, fold.root, sign, air, column(body, 2));
		rib(first, body, fold.first, sign, air, column(wing, 2).add(column(mid, 2)));
		rib(second, body, fold.second, sign, air, column(mid, 2).add(column(tip, 2)));
		// The fan opens from the bone to the rib of the second joint, by equal steps.
		float wide = (float) Math.acos(Math.clamp(bone.dot(second), -0.999f, 0.9999f));
		for (int i = 0; i <= FAN; i++) {
			float t = i / (float) FAN;
			float a = Mth.sin((1 - t) * wide) / Mth.sin(wide), b = Mth.sin(t * wide) / Mth.sin(wide);
			fingers[i].set(bone).mul(a).add(second.x * b, second.y * b, second.z * b).normalize();
			lengths[i] = Mth.lerp(air, Mth.lerp(t, 1, fold.fanLength), 1) * scale;
		}
		lengths[FAN] = Mth.lerp(air, fold.secondLength, 1) * scale;
		float k0 = Mth.lerp(air, fold.rootLength, rootLength) * scale, k1 = Mth.lerp(air, fold.firstLength, 1) * scale, k2 = lengths[FAN];
		// Out of the body and up: that is where the wind pushes it, and where the pleats go.
		Vector3f up = column(body, 1).negate(), out = column(body, 0).mul(sign);
		Vector3f bulge = up.mul(air * puff).add(out.mul((1 - air) * 1.1f * scale));
		panel(inner, sheets[0], shoulder, elbow, root, first, k0, k1, bulge);
		panel(outer, sheets[1], elbow, wrist, first, second, k1, k2, bulge);
		Sheet s = sheets[2];
		for (int i = 0; i <= FAN; i++) {
			float reach = reach(s, i);
			for (int j = 0; j <= DOWN; j++) {
				float t = j / (float) DOWN;
				fan[i][j].set(fingers[i]).mul(reach * t * lengths[i]).add(wrist);
				if (i % 2 == 1) {
					// Between two fingers.
					float much = t * (1 - 0.35f * t) * 1.3f;
					fan[i][j].add(bulge.x * much, bulge.y * much, bulge.z * much);
				}
			}
		}
	}

	/** Folded a rib lies along the body, and spread it halves the angle between its two bones. */
	private static void rib(Vector3f to, Matrix4f body, Vector3f folded, float sign, float air, Vector3f spread) {
		Vector3f rest = body.transformDirection(new Vector3f(folded.x * sign, folded.y, folded.z)).normalize();
		to.set(rest).lerp(spread.normalize(), air).normalize();
	}

	private static void panel(Vector3f[][] grid, Sheet s, Vector3f from, Vector3f to, Vector3f a, Vector3f b, float ka, float kb, Vector3f bulge) {
		Vector3f bone = new Vector3f(), rib = new Vector3f();
		for (int i = 0; i <= ALONG; i++) {
			float t = i / (float) ALONG;
			bone.set(from).lerp(to, t);
			rib.set(a).lerp(b, t).normalize().mul(Mth.lerp(t, ka, kb));
			float between = Mth.sin(Mth.PI * t);
			for (int j = 0; j <= DOWN; j++) {
				float down = j / (float) DOWN;
				float much = between * down * (1 - 0.35f * down) * 1.3f;
				// The skin begins in the middle of the bone, so that nothing shows between them.
				grid[i][j].set(rib).mul(down * (s.deep + s.z)).add(bone).add(bulge.x * much, bulge.y * much, bulge.z * much);
			}
		}
	}

	/** How far the picture of the fan goes at a cut: to the edge of its place in the texture. */
	private static float reach(Sheet s, int cut) {
		float a = Mth.HALF_PI * cut / FAN;
		float most = Math.max(s.wide, s.deep) * 1.04f;
		return Math.min(most, Math.min(cut == FAN ? most : s.wide / Mth.cos(a), cut == 0 ? most : s.deep / Mth.sin(a)));
	}

	@Override
	public void compile(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
		for (int part = 0; part < 3; part++) {
			Sheet s = sheets[part];
			Vector3f[][] grid = part == 0 ? inner : part == 1 ? outer : fan;
			for (int i = 0; i + 1 < grid.length; i++) {
				for (int j = 0; j < DOWN; j++) {
					Vector3f a = grid[i][j], b = grid[i + 1][j], c = grid[i + 1][j + 1], d = grid[i][j + 1];
					Vector3f normal = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
					if (normal.lengthSquared() < 1e-6f) {
						continue;
					}
					// Both sides are lit as the upper one. In the model up is where y gets smaller.
					normal.normalize().mul(normal.y > 0 ? -1 : 1);
					pose.transformNormal(normal, normal);
					corner(pose, out, light, overlay, color, s, part, i, j, a, normal);
					corner(pose, out, light, overlay, color, s, part, i, j + 1, d, normal);
					corner(pose, out, light, overlay, color, s, part, i + 1, j + 1, c, normal);
					corner(pose, out, light, overlay, color, s, part, i + 1, j, b, normal);
				}
			}
		}
		if (ribs) {
			rod(pose, out, light, overlay, color, 0, ALONG, 0.95f);
			rod(pose, out, light, overlay, color, 1, ALONG, 0.85f);
			for (int i = 2; i < FAN; i += 2) {
				rod(pose, out, light, overlay, color, 2, i, 0.75f);
			}
		}
	}

	/** A bone along a cut of the skin, thin at its end. It takes its colors from the one that is painted there. */
	private void rod(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, int part, int i, float thick) {
		Vector3f[] line = (part == 0 ? inner : part == 1 ? outer : fan)[i];
		Vector3f along = new Vector3f(line[DOWN]).sub(line[0]);
		if (along.lengthSquared() < 1) {
			return;
		}
		along.normalize();
		Vector3f side = new Vector3f(along).cross(Math.abs(along.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).normalize(), up = new Vector3f(side).cross(along).normalize();
		// It ends where the skin does between two bones, so that no tip sticks out where the picture is cut away.
		for (int j = 0; j < DOWN; j++) {
			for (int k = 0; k < SIDES; k++) {
				for (int n = 0; n < 4; n++) {
					int down = j + (n == 1 || n == 2 ? 1 : 0);
					float a = Mth.TWO_PI * (k + (n > 1 ? 1 : 0)) / SIDES, flat = Mth.TWO_PI * (k + 0.5f) / SIDES, r = thick * (1 - 0.85f * down / DOWN);
					Vector3f normal = new Vector3f(side).mul(Mth.cos(a)).add(up.x * Mth.sin(a), up.y * Mth.sin(a), up.z * Mth.sin(a));
					Vector3f at = new Vector3f(line[down]).add(normal.x * r, normal.y * r, normal.z * r);
					if (down == DOWN) {
						at.sub(along.x * 0.6f, along.y * 0.6f, along.z * 0.6f);
					}
					normal.set(side).mul(Mth.cos(flat)).add(up.x * Mth.sin(flat), up.y * Mth.sin(flat), up.z * Mth.sin(flat));
					pose.transformNormal(normal, normal);
					corner(pose, out, light, overlay, color, sheets[part], part, i, down, at, normal);
				}
			}
		}
	}

	private void corner(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, Sheet s, int part, int i, int j, Vector3f at, Vector3f normal) {
		float x, z;
		float down = j / (float) DOWN;
		if (part < 2) {
			x = s.wide * i / ALONG;
			z = Math.max(0, down * (s.deep + s.z) - s.z);
		} else {
			float a = Mth.HALF_PI * i / FAN, r = reach(s, i) * down;
			x = r * Mth.cos(a);
			z = r * Mth.sin(a);
		}
		Vector3f p = pose.pose().transformPosition(at.x / 16, at.y / 16, at.z / 16, new Vector3f());
		// The picture is stored from the back to the front.
		out.addVertex(p.x, p.y, p.z, color, (s.u + Math.clamp(x, 0.02f, s.wide - 0.02f)) / textureWidth, (s.v + s.deep - Math.clamp(z, 0.02f, s.deep - 0.02f)) / textureHeight, overlay, light, normal.x, normal.y, normal.z);
	}

	/** The lowest and the highest place of the skin at this distance from the middle of the body. For tests. */
	float[] heights(float x) {
		float[] found = {Float.MAX_VALUE, -Float.MAX_VALUE};
		for (Vector3f[][] grid : new Vector3f[][][]{inner, outer, fan}) {
			for (Vector3f[] row : grid) {
				for (Vector3f p : row) {
					if (Math.abs(Math.abs(p.x) - x) < 3) {
						found[0] = Math.min(found[0], p.y);
						found[1] = Math.max(found[1], p.y);
					}
				}
			}
		}
		return found;
	}
}
