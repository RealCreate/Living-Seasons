package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import org.joml.Vector3f;

import java.util.List;

/**
 * The flames around armor with the scales of the seven kinds, as thin sheets that stand out from the outline of the
 * body, so that the armor itself stays free. They burn higher
 * with every kind. The texture is textures/entity/dragon_flames.png from tools/dragonarmor/build_dragon_armor.py: a column for
 * each moment and a row for each kind, then two for the elder dragon, whose flames are dark with a rim of flowing light.
 */
final class ArmorFlames extends DragonShape {
	private static final int TILE = 16;
	private static final int FRAMES = 12;
	private static final int ROWS = 9;

	private final DragonEssence essence;
	private final List<DragonKind> kinds;
	private final int frame = (int) (Util.getMillis() / 90 % FRAMES);
	private final float high;
	private int count;

	private ArmorFlames(DragonEssence essence, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		super(pose, out, light, overlay);
		this.essence = essence;
		this.kinds = essence.kinds();
		this.high = essence.elder() ? 1.25f : 0.7f + 0.06f * kinds.size();
	}

	static void draw(ArmorShape.Part part, int side, DragonEssence essence, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		ArmorFlames f = new ArmorFlames(essence, pose, out, light, overlay);
		f.count = part.ordinal() * 2;
		switch (part) {
			case HEAD -> {
				f.sheet(-4.6f, -8.6f, 1, 4.6f, -8.6f, 1, 0, -7, 0.5f);
				f.sheet(0, -8.6f, -4, 0, -8.6f, 5, 0, -7, 1);
				f.sheet(0, 0, 4.8f, 0, -9, 4.8f, 0, -4, 4);
				f.sheet(5.2f, -1, 1.5f, 5.2f, -9.4f, 1.5f, 4, -4, 0.5f);
				f.sheet(-5.2f, -1, 1.5f, -5.2f, -9.4f, 1.5f, -4, -4, 0.5f);
			}
			case BODY -> {
				f.sheet(3, 12, 3.4f, 3, 0, 3.4f, 0.5f, -4, 5);
				f.sheet(-3, 12, 3.4f, -3, 0, 3.4f, -0.5f, -4, 5);
			}
			case ARM -> {
				float wide = essence.elder() ? 5.6f : 4.2f;
				for (int s = -1; s <= 1; s += 2) {
					f.sheet(wide * side, 9.5f, 1.6f * s, wide * side, -3, 1.6f * s, 4.5f * side, -4, 0.8f * s);
					f.sheet(2 * side, 9, 3.2f * s, 2 * side, -3, 3.2f * s, 0.5f * side, -4, 4 * s);
				}
				f.sheet(0, -4, 0, (wide + 1) * side, -4, 0, 1.2f * side, -6.5f, 0);
			}
			case LEG -> {
				f.sheet(2.4f * side, 11.5f, 0, 2.4f * side, -0.5f, 0, 4 * side, -4, 0);
				f.sheet(0, 11.5f, 2.6f, 0, -0.5f, 2.6f, 0, -4, 3.8f);
			}
			case FOOT -> {
				f.sheet(3.2f * side, 12.4f, -4, 3.2f * side, 12.4f, 3.4f, 2.4f * side, -5, 0);
				f.sheet(-3, 12.4f, 3.2f, 3, 12.4f, 3.2f, 0, -5, 2.2f);
				f.sheet(-3, 12.4f, -4.4f, 3, 12.4f, -4.4f, 0, -3, -1.6f);
			}
		}
	}

	/** Flames that stand on a line from one point to another and reach as far as the last three say. */
	private void sheet(float x0, float y0, float z0, float x1, float y1, float z1, float dx, float dy, float dz) {
		int n = count++;
		Vector3f a = p(x0, y0, z0);
		Vector3f b = p(x1, y1, z1);
		Vector3f way = new Vector3f(dx, dy, dz).mul(high);
		if (essence.elder()) {
			sheet(DragonKind.values().length, WHITE, n, a, b, way);
			sheet(DragonKind.values().length + 1, ARGB.color(235, EssenceLook.elder(n * 0.06f)), n, a, b, way);
		} else {
			sheet(kinds.get(n % kinds.size()).ordinal(), WHITE, n, a, b, way);
		}
	}

	private void sheet(int row, int color, int n, Vector3f a, Vector3f b, Vector3f way) {
		// Places in the texture count as if it had the size of the one of the scales.
		float across = 64f / (FRAMES * TILE);
		float down = 128f / (ROWS * TILE);
		float u0 = (frame + n * 5) % FRAMES * TILE * across;
		float u1 = u0 + Math.min(TILE, a.distance(b) * 1.3f) * across;
		float v0 = row * TILE * down;
		float v1 = v0 + TILE * down;
		quad(color, new Vector3f(a).add(way), new Vector3f(b).add(way), b, a, u0, v0, u1, v0, u1, v1, u0, v1, true);
	}
}
