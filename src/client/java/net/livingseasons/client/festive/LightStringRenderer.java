package net.livingseasons.client.festive;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.LivingSeasons;
import net.livingseasons.festive.LightString;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws a string of lights: a dark cord that hangs through and moves a little in the wind, with small glowing bulbs. */
public class LightStringRenderer extends EntityRenderer<LightString, LightStringRenderer.State> {
	/** One texture: the left half is the cord, the right half white for the bulbs. */
	private static final Identifier CORD = LivingSeasons.id("textures/entity/festive/cord.png");
	private static final Identifier GLOW = LivingSeasons.id("textures/entity/festive/glow.png");
	private static final int CORD_COLOR = 0xFFFFFFFF;
	private static final int WARM = 0xFFC46A;
	private static final int[] COLORS = {0xFF4A3D, 0xFFC447, 0x4FD65A, 0x4C9BFF, 0xE66BFF};
	/** How far apart the bulbs are, in blocks. */
	private static final float GAP = 0.5f;
	private static final double FAR = 40 * 40;

	public static class State extends EntityRenderState {
		boolean first, colored, far;
		Vector3f at = new Vector3f(), span = new Vector3f();
		float sag, time, wind;
		int seed;
	}

	public LightStringRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	/** How far a string hangs through in its middle. */
	private static float sag(double length) {
		return (float) Math.min(1.1, 0.06 + length * 0.05);
	}

	@Override
	protected AABB getBoundingBoxForCulling(LightString string, float partial) {
		if (!string.isFirst()) {
			return super.getBoundingBoxForCulling(string, partial);
		}
		Vec3 a = string.hook(), b = a.add(string.span());
		return new AABB(a, b).inflate(0.3).expandTowards(0, -sag(string.span().length()), 0);
	}

	@Override
	public void extractRenderState(LightString string, State state, float partial) {
		super.extractRenderState(string, state, partial);
		state.first = string.isFirst();
		state.colored = string.isColored();
		state.at = string.hook().subtract(string.position()).toVector3f();
		state.span = string.span().toVector3f();
		state.sag = sag(string.span().length());
		state.time = string.level().getGameTime() % 72000 + partial;
		state.wind = SeasonClock.windStrength();
		state.seed = string.getPos().hashCode();
		state.far = state.distanceToCameraSq > FAR;
		state.lightCoords = LightCoordsUtil.getLightCoords(string.level(), BlockPos.containing(string.hook()));
	}

	@Override
	public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (state.first) {
			Quaternionf turn = new Quaternionf(camera.orientation);
			out.submitCustomGeometry(stack, RenderTypes.entityCutout(CORD), (pose, buffer) -> string(state, pose, buffer));
			out.submitCustomGeometry(stack, RenderTypes.eyes(GLOW), (pose, buffer) -> glow(state, pose, buffer, turn));
		}
		super.submit(state, stack, out, camera);
	}

	private static Vector3f point(State s, float t) {
		float hang = 4 * t * (1 - t);
		Vector3f p = new Vector3f(s.span).mul(t).add(s.at);
		float swing = (Mth.sin(s.time * 0.06f + s.seed % 100) + 0.4f * Mth.sin(s.time * 0.17f + t * 5)) * (0.02f + 0.08f * s.wind) * hang * Math.min(1, s.sag * 1.5f);
		float flat = Math.max(0.001f, Mth.sqrt(s.span.x * s.span.x + s.span.z * s.span.z));
		return p.add(-s.span.z / flat * swing, -s.sag * hang * Math.min(1, flat / s.span.length() + 0.05f), s.span.x / flat * swing);
	}

	private static int bulbs(State s) {
		return Math.max(1, Math.round(s.span.length() / GAP));
	}

	/** The color of a bulb now. Colored ones go up and down a little, each at its own time. */
	private static int color(State s, int i) {
		int c = s.colored ? COLORS[Math.floorMod(i + s.seed, COLORS.length)] : WARM;
		float bright = 0.88f + 0.12f * Mth.sin(s.time * (s.colored ? 0.09f : 0.04f) + i * 2.4f);
		return 0xFF000000 | (int) ((c >> 16 & 255) * bright) << 16 | (int) ((c >> 8 & 255) * bright) << 8 | (int) ((c & 255) * bright);
	}

	private static void string(State s, PoseStack.Pose pose, VertexConsumer out) {
		int n = bulbs(s), parts = s.far ? Math.max(2, n / 3) : Math.max(4, n);
		Vector3f from = point(s, 0);
		float t = s.far ? 0.016f : 0.011f;
		for (int i = 1; i <= parts; i++) {
			Vector3f to = point(s, i / (float) parts);
			// Two bands across each other look round enough for something so thin.
			band(pose, out, from, to, new Vector3f(0, t, 0), s.lightCoords);
			Vector3f side = new Vector3f(to).sub(from).cross(0, 1, 0);
			if (side.lengthSquared() < 1e-6f) {
				side.set(1, 0, 0);
			}
			band(pose, out, from, to, side.normalize(t), s.lightCoords);
			from = to;
		}
		for (int i = 0; i < n; i++) {
			Vector3f p = point(s, (i + 0.5f) / n);
			if (!s.far) {
				box(pose, out, p.x, p.y - 0.035f, p.z, 0.02f, 0.03f, CORD_COLOR, s.lightCoords, 0.1f);
			}
			box(pose, out, p.x, p.y - 0.1f, p.z, s.far ? 0.045f : 0.033f, 0.045f, color(s, i), LightCoordsUtil.FULL_BRIGHT, 0.6f);
		}
		for (Vector3f end : new Vector3f[]{point(s, 0), point(s, 1)}) {
			box(pose, out, end.x, end.y, end.z, 0.03f, 0.03f, 0xFFB0B0B0, s.lightCoords, 0.1f);
		}
	}

	private static void glow(State s, PoseStack.Pose pose, VertexConsumer out, Quaternionf turn) {
		int n = bulbs(s);
		float r = 0.2f;
		for (int i = 0; i < n; i++) {
			Vector3f p = point(s, (i + 0.5f) / n);
			int c = color(s, i);
			for (int k = 0; k < 4; k++) {
				float u = k == 1 || k == 2 ? 1 : 0, v = k > 1 ? 0 : 1;
				Vector3f q = new Vector3f((u * 2 - 1) * r, (1 - v * 2) * r, 0.05f).rotate(turn).add(p.x, p.y - 0.1f, p.z);
				vertex(pose, out, q, c, u, v, LightCoordsUtil.FULL_BRIGHT, 0, 1, 0);
			}
		}
	}

	private static void band(PoseStack.Pose pose, VertexConsumer out, Vector3f a, Vector3f b, Vector3f up, int light) {
		vertex(pose, out, new Vector3f(a).sub(up), CORD_COLOR, 0.05f, 1, light, 0, 1, 0);
		vertex(pose, out, new Vector3f(b).sub(up), CORD_COLOR, 0.45f, 1, light, 0, 1, 0);
		vertex(pose, out, new Vector3f(b).add(up), CORD_COLOR, 0.45f, 0, light, 0, 1, 0);
		vertex(pose, out, new Vector3f(a).add(up), CORD_COLOR, 0.05f, 0, light, 0, 1, 0);
	}

	/** A small box around a point. */
	private static void box(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float w, float h, int color, int light, float u) {
		for (int f = 0; f < 6; f++) {
			int axis = f / 2, sign = f % 2 * 2 - 1;
			for (int k = 0; k < 4; k++) {
				int a = (k == 1 || k == 2 ? 1 : -1) * sign, b = k > 1 ? 1 : -1;
				Vector3f p = axis == 0 ? new Vector3f(sign * w, b * h, -a * w) : axis == 1 ? new Vector3f(a * w, sign * h, -b * w) : new Vector3f(a * w, b * h, sign * w);
				// Bulbs shine, so all their sides are lit from above.
				vertex(pose, out, p.add(x, y, z), color, u + (a + 1) * 0.1f, (b + 1) * 0.5f, light, 0, 1, 0);
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vector3f p, int color, float u, float v, int light, float nx, float ny, float nz) {
		out.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
	}
}
