package net.livingseasons.client.dragon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The skin of a dragon, from tools/dragon/sculpt.py. It lies over many bones, and a corner can be held by
 * two of them, so that what is drawn over a joint bends and does not break. The bones themselves are the parts of the model.
 */
public final class Sculpture extends ModelPart.Cube {
	private static final int CORNER = 6, QUAD = 12;

	private final ModelPart[] bones;
	/** Where each bone is in the model, as in ModelPart.visit. */
	private final String[] paths;
	/** The bone that each one hangs on, or -1. They come before it. */
	private final int[] parents;
	private final Matrix4f[] rest;
	private final Matrix4f[] now;
	private final boolean[] shown;
	/** Place and normal of every corner at rest, the two bones that hold it, and the share of the first. */
	private final float[] corners;
	private final int[][] holders;
	private final float[] shares;
	/** Four corners and their places in the picture, from 0 to 1. */
	private final int[][] quads;
	private final float[] pictures;
	/** Corners as they are now. */
	private final float[] posed;
	/** Whether the skins of the wings have ribs that stand out. */
	final boolean ribs;

	Sculpture(JsonObject mesh, JsonArray shape, ModelPart root, int width, int height) {
		super(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, width, height, Set.of());
		int count = shape.size();
		bones = new ModelPart[count];
		paths = new String[count];
		parents = new int[count];
		rest = new Matrix4f[count];
		now = new Matrix4f[count];
		shown = new boolean[count];
		Map<String, Integer> numbers = new HashMap<>();
		for (int i = 0; i < count; i++) {
			JsonObject bone = shape.get(i).getAsJsonObject();
			String name = bone.get("name").getAsString();
			parents[i] = bone.has("parent") ? numbers.get(bone.get("parent").getAsString()) : -1;
			bones[i] = (parents[i] < 0 ? root : bones[parents[i]]).getChild(name);
			paths[i] = (parents[i] < 0 ? "" : paths[parents[i]]) + "/" + name;
			numbers.put(name, i);
			PartPose at = bones[i].getInitialPose();
			now[i] = place(parents[i] < 0 ? new Matrix4f() : new Matrix4f(now[parents[i]]), at.x(), at.y(), at.z(), at.xRot(), at.yRot(), at.zRot(), 1, 1, 1);
			rest[i] = now[i].invert(new Matrix4f());
		}
		JsonArray names = mesh.getAsJsonArray("bones"), points = mesh.getAsJsonArray("corners"), faces = mesh.getAsJsonArray("quads");
		corners = new float[points.size() * CORNER];
		posed = new float[corners.length];
		holders = new int[points.size()][2];
		shares = new float[points.size()];
		for (int i = 0; i < shares.length; i++) {
			JsonArray point = points.get(i).getAsJsonArray();
			for (int k = 0; k < CORNER; k++) {
				corners[i * CORNER + k] = point.get(k).getAsFloat();
			}
			for (int k = 0; k < 2; k++) {
				holders[i][k] = numbers.get(names.get(point.get(CORNER + k).getAsInt()).getAsString());
			}
			shares[i] = point.get(CORNER + 2).getAsFloat();
		}
		quads = new int[faces.size()][4];
		pictures = new float[faces.size() * 8];
		int n = 0;
		for (JsonElement element : faces) {
			JsonArray face = element.getAsJsonArray();
			for (int k = 0; k < QUAD; k++) {
				if (k < 4) {
					quads[n][k] = face.get(k).getAsInt();
				} else {
					pictures[n * 8 + k - 4] = face.get(k).getAsFloat() / (k % 2 == 0 ? width : height);
				}
			}
			n++;
		}
		ribs = mesh.get("ribs").getAsBoolean();
	}

	/** As the game places a part of a model on the one that holds it. Lengths are in pixels. */
	private static Matrix4f place(Matrix4f on, float x, float y, float z, float xRot, float yRot, float zRot, float xScale, float yScale, float zScale) {
		return on.translate(x, y, z).rotate(new Quaternionf().rotationZYX(zRot, yRot, xRot)).scale(xScale, yScale, zScale);
	}

	/** Brings the skin to where the bones are now. */
	void follow() {
		Matrix4f[] moves = new Matrix4f[bones.length];
		for (int i = 0; i < bones.length; i++) {
			ModelPart p = bones[i];
			int parent = parents[i];
			shown[i] = p.visible && (parent < 0 || shown[parent]);
			if (parent < 0) {
				now[i].identity();
			} else {
				now[i].set(now[parent]);
			}
			place(now[i], p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, p.xScale, p.yScale, p.zScale);
			moves[i] = now[i].mul(rest[i], new Matrix4f());
		}
		Vector3f a = new Vector3f(), b = new Vector3f();
		for (int i = 0; i < shares.length; i++) {
			int c = i * CORNER;
			Matrix4f first = moves[holders[i][0]], second = moves[holders[i][1]];
			float share = shares[i];
			for (int k = 0; k < CORNER; k += 3) {
				float x = corners[c + k], y = corners[c + k + 1], z = corners[c + k + 2];
				if (k == 0) {
					first.transformPosition(x, y, z, a);
				} else {
					first.transformDirection(x, y, z, a);
				}
				if (share < 1) {
					if (k == 0) {
						second.transformPosition(x, y, z, b);
					} else {
						second.transformDirection(x, y, z, b);
					}
					b.lerp(a, share, a);
				}
				if (k > 0 && a.lengthSquared() > 1e-9f) {
					a.normalize();
				}
				posed[c + k] = a.x;
				posed[c + k + 1] = a.y;
				posed[c + k + 2] = a.z;
			}
		}
	}

	@Override
	public void compile(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
		Vector3f at = new Vector3f(), normal = new Vector3f();
		for (int i = 0; i < quads.length; i++) {
			if (!shown[holders[quads[i][0]][0]]) {
				continue;
			}
			for (int k = 0; k < 4; k++) {
				int c = quads[i][k] * CORNER;
				pose.pose().transformPosition(posed[c] / 16, posed[c + 1] / 16, posed[c + 2] / 16, at);
				pose.transformNormal(posed[c + 3], posed[c + 4], posed[c + 5], normal);
				out.addVertex(at.x, at.y, at.z, color, pictures[i * 8 + 2 * k], pictures[i * 8 + 2 * k + 1], overlay, light, normal.x, normal.y, normal.z);
			}
		}
	}

	/** Where every corner that shows is now, and its bone. For tests. */
	public void corners(PoseStack.Pose pose, Corner each) {
		for (int i = 0; i < shares.length; i++) {
			if (shown[holders[i][0]]) {
				int c = i * CORNER;
				each.at(paths[holders[i][0]], pose.pose().transformPosition(posed[c] / 16, posed[c + 1] / 16, posed[c + 2] / 16, new Vector3f()));
			}
		}
	}

	/** Where a bone is now: its place, and the way that its front looks. For tests. */
	public Vector3f[] bone(PoseStack.Pose pose, String name) {
		for (int i = 0; i < paths.length; i++) {
			if (paths[i].endsWith("/" + name)) {
				Vector3f at = now[i].getTranslation(new Vector3f()).div(16);
				return new Vector3f[] {pose.pose().transformPosition(at), pose.transformNormal(now[i].transformDirection(new Vector3f(0, 0, -1)), new Vector3f())};
			}
		}
		throw new IllegalArgumentException(name);
	}

	public interface Corner {
		void at(String path, Vector3f place);
	}
}
