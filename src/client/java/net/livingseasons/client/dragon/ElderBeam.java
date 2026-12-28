package net.livingseasons.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.ElderDragon;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The breath of the elder dragon. First seven threads of light wind into its jaws and a star grows there. Then the star
 * bursts into a beam: a white core in two coats of racing fire, with a ribbon for each of the seven wound around it and
 * rings of light that shoot along it. Where it ends, a dome of fire swells and waves run out over the ground.
 *
 * <p>All of it is light that is added to what is behind it. The pictures are made by tools/dragon/build_beam.py.
 */
final class ElderBeam {
	private static final Identifier FIRE = texture("fire"), STAR = texture("star"), RING = texture("ring"), COAT = texture("coat");
	private static final int WIND = ElderDragon.WIND_UP;
	private static final int ROUND = 12;

	private final ElderState s;
	private final ElderDragon elder;
	/** Relative to the dragon: its mouth, the way of the beam, two ways across it, and the ways of the screen. */
	private final Vec3 mouth, aim, side, up, right, top;
	private final float age;

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/dragon/beam_" + name + ".png");
	}

	private ElderBeam(ElderState s, ElderDragon elder, Vec3 mouth, CameraRenderState camera) {
		this.s = s;
		this.elder = elder;
		this.mouth = mouth;
		aim = s.beamAim;
		side = Math.abs(aim.y) > 0.98 ? new Vec3(1, 0, 0) : aim.cross(new Vec3(0, 1, 0)).normalize();
		up = side.cross(aim);
		Vec3 look = Vec3.directionFromRotation(camera.xRot, camera.yRot);
		right = Vec3.directionFromRotation(0, camera.yRot + 90);
		top = right.cross(look);
		age = s.beamAge;
	}

	static void draw(ElderState s, ElderDragon elder, Vec3 mouth, CameraRenderState camera, PoseStack stack, SubmitNodeCollector out) {
		ElderBeam beam = new ElderBeam(s, elder, mouth, camera);
		// The fire runs along its picture, the outer coat slower than the inner one.
		float t = beam.age;
		if (t > WIND) {
			// First one that covers what is behind it: against a bright sky light alone would only be white.
			out.order(4).submitCustomGeometry(stack, RenderTypes.entityTranslucentEmissive(COAT), (pose, buffer) -> beam.coat(pose, buffer, 1.95f, -0.4f, 0, 1, 2, t * 0.085f));
			out.order(5).submitCustomGeometry(stack, RenderTypes.energySwirl(FIRE, t * 0.013f % 1, -t * 0.06f % 1), (pose, buffer) -> beam.coat(pose, buffer, 2.5f, 0.5f, 0, 0.55f, 2, 0));
			out.order(5).submitCustomGeometry(stack, RenderTypes.energySwirl(FIRE, -t * 0.021f % 1, -t * 0.11f % 1), (pose, buffer) -> {
				beam.coat(pose, buffer, 1.6f, 0.8f, 1, 0.9f, 2, 0);
				beam.dome(pose, buffer);
			});
			out.order(5).submitCustomGeometry(stack, RenderTypes.lightning(), (pose, buffer) -> {
				beam.core(pose, buffer);
				beam.ribbons(pose, buffer);
			});
		} else {
			out.order(5).submitCustomGeometry(stack, RenderTypes.lightning(), beam::threads);
		}
		out.order(5).submitCustomGeometry(stack, RenderTypes.energySwirl(STAR, 0, 0), beam::stars);
		out.order(5).submitCustomGeometry(stack, RenderTypes.energySwirl(RING, 0, 0), beam::rings);
	}

	/** How wide it is at a place, as a part of its full width: narrow between the teeth, and trembling. */
	private float wide(float far) {
		float open = Math.clamp((age - WIND) / 4, 0, 1);
		// The first moment it is wider than it will stay.
		float burst = 1 + 0.7f * Math.max(0, 1 - (age - WIND) / 9);
		float mouthful = 0.22f + 0.78f * Mth.smoothstep(Math.clamp(far / 7, 0, 1));
		return open * burst * s.beamFade * mouthful * (1 + far / 85) * (1 + 0.09f * Mth.sin(far * 0.8f - age * 1.9f) + 0.05f * Mth.sin(age * 4.1f));
	}

	private Vec3 around(double far, double turn, double r) {
		return mouth.add(aim.scale(far)).add(side.scale(Math.cos(turn) * r)).add(up.scale(Math.sin(turn) * r));
	}

	private int color(float far, float bright) {
		return ARGB.color(1f, shade(elder.beamColor(age, far), bright));
	}

	private static int shade(int color, float bright) {
		return ARGB.color(Math.round((color >> 16 & 255) * bright), Math.round((color >> 8 & 255) * bright), Math.round((color & 255) * bright)) & 0xffffff;
	}

	private static int whiter(int color, float much) {
		return ARGB.srgbLerp(much, 0xff000000 | color, 0xffffffff) & 0xffffff;
	}

	/** A tube of fire around the beam. */
	private void coat(PoseStack.Pose pose, VertexConsumer out, float r, float twist, float white, float bright, int repeat, float run) {
		int parts = Math.max(2, Mth.ceil(s.beamLong / 2.2));
		for (int i = 0; i < parts; i++) {
			float a = (float) (s.beamLong * i / parts), b = (float) (s.beamLong * (i + 1) / parts);
			float ra = r * wide(a), rb = r * wide(b);
			// It thins out at its end when nothing stops it.
			float la = bright * end(a), lb = bright * end(b);
			int ca = ARGB.color(1f, shade(whiter(elder.beamColor(age, a), white * 0.3f), la)), cb = ARGB.color(1f, shade(whiter(elder.beamColor(age, b), white * 0.3f), lb));
			for (int k = 0; k < ROUND; k++) {
				float t0 = Mth.TWO_PI * k / ROUND, t1 = Mth.TWO_PI * (k + 1) / ROUND;
				float u0 = repeat * k / (float) ROUND, u1 = repeat * (k + 1f) / ROUND;
				vertex(pose, out, around(a, t0 + a * twist * 0.1f, ra), ca, u0, a / 9 - run);
				vertex(pose, out, around(b, t0 + b * twist * 0.1f, rb), cb, u0, b / 9 - run);
				vertex(pose, out, around(b, t1 + b * twist * 0.1f, rb), cb, u1, b / 9 - run);
				vertex(pose, out, around(a, t1 + a * twist * 0.1f, ra), ca, u1, a / 9 - run);
			}
		}
	}

	private float end(float far) {
		return elder.beamHit != null ? 1 : Math.clamp((float) (s.beamLong - far) / 9, 0, 1);
	}

	/** The white heart of it: three tubes in each other, so that it is brightest in the middle. */
	private void core(PoseStack.Pose pose, VertexConsumer out) {
		int parts = Math.max(2, Mth.ceil(s.beamLong / 3));
		for (float r : new float[]{0.34f, 0.6f, 0.95f}) {
			for (int i = 0; i < parts; i++) {
				float a = (float) (s.beamLong * i / parts), b = (float) (s.beamLong * (i + 1) / parts);
				int ca = ARGB.color(0.5f * end(a), whiter(elder.beamColor(age, a), 0.8f)), cb = ARGB.color(0.5f * end(b), whiter(elder.beamColor(age, b), 0.8f));
				for (int k = 0; k < 8; k++) {
					float t0 = Mth.TWO_PI * k / 8, t1 = Mth.TWO_PI * (k + 1) / 8;
					light(pose, out, around(a, t0, r * wide(a)), ca);
					light(pose, out, around(b, t0, r * wide(b)), cb);
					light(pose, out, around(b, t1, r * wide(b)), cb);
					light(pose, out, around(a, t1, r * wide(a)), ca);
				}
			}
		}
	}

	/** One ribbon of light for each of the seven, wound around the beam. */
	private void ribbons(PoseStack.Pose pose, VertexConsumer out) {
		DragonKind[] kinds = DragonKind.values();
		int parts = Math.max(4, Mth.ceil(s.beamLong / 0.9));
		for (int n = 0; n < kinds.length; n++) {
			int tint = elder.isManyColored() ? kinds[n].color : n % 2 == 0 ? elder.kind().color : elder.kind().hot;
			for (int i = 0; i < parts; i++) {
				float a = (float) (s.beamLong * i / parts), b = (float) (s.beamLong * (i + 1) / parts);
				int ca = ARGB.color(0.75f * end(a), tint), cb = ARGB.color(0.75f * end(b), tint);
				float ta = turn(n, a), tb = turn(n, b);
				// Two bands: a bright thin one in a wide dim one.
				for (int band = 0; band < 2; band++) {
					float w = band == 0 ? 0.16f : 0.05f, r = 2.75f + (n % 2) * 0.35f;
					light(pose, out, around(a, ta - w, r * wide(a)), ca);
					light(pose, out, around(b, tb - w, r * wide(b)), cb);
					light(pose, out, around(b, tb + w, r * wide(b)), cb);
					light(pose, out, around(a, ta + w, r * wide(a)), ca);
				}
			}
		}
	}

	private float turn(int n, float far) {
		return Mth.TWO_PI * n / 7 + far * 0.24f - age * 0.5f;
	}

	/** Before it burns: seven threads wind from far out into its jaws. */
	private void threads(PoseStack.Pose pose, VertexConsumer out) {
		float t = Math.clamp(age / WIND, 0, 1);
		DragonKind[] kinds = DragonKind.values();
		for (int n = 0; n < kinds.length; n++) {
			int tint = elder.isManyColored() ? kinds[n].color : n % 2 == 0 ? elder.kind().color : elder.kind().hot;
			int parts = 26;
			for (int i = 0; i < parts; i++) {
				float a = i / (float) parts, b = (i + 1f) / parts;
				float seen = 0.85f * Mth.smoothstep(Math.clamp(t * 2.5f - a, 0, 1));
				int ca = ARGB.color(seen * (1 - a), tint), cb = ARGB.color(seen * (1 - b), tint);
				// From both sides, as only the front of a face is drawn.
				for (float w : new float[]{-0.1f, 0.1f}) {
					light(pose, out, thread(n, a, w), ca);
					light(pose, out, thread(n, b, w), cb);
					light(pose, out, thread(n, b, -w), cb);
					light(pose, out, thread(n, a, -w), ca);
				}
			}
		}
	}

	private Vec3 thread(int n, float a, float off) {
		float t = age / WIND;
		float r = a * (12 - 4 * t);
		return around(0.4 + a * a * 7, Mth.TWO_PI * n / 7 + a * 4.2f + age * (0.12f + 0.16f * t) + off / Math.max(0.12f, a), r);
	}

	/** The star between its jaws and the one where the beam strikes. */
	private void stars(PoseStack.Pose pose, VertexConsumer out) {
		float t = age / WIND;
		int tint = whiter(elder.beamColor(age, 0), 0.35f);
		Vec3 at = mouth.add(aim.scale(0.4));
		if (t < 1) {
			float r = 2.8f * t * t * (1 + 0.15f * Mth.sin(age * 2.6f));
			facing(pose, out, at, r, age * 0.05f, ARGB.color(1f, tint));
			facing(pose, out, at, r * 0.6f, -age * 0.09f, 0xffffffff);
			return;
		}
		// The burst, and then a flame that flickers.
		float burst = Math.max(0, 1 - (age - WIND) / 8);
		float r = (2.6f + 9 * burst * burst + 0.4f * Mth.sin(age * 3.3f)) * s.beamFade;
		facing(pose, out, at, r, age * 0.07f, ARGB.color(1f, tint));
		facing(pose, out, at, r * 0.55f, -age * 0.11f, 0xffffffff);
		BlockHitResult hit = elder.beamHit;
		if (hit != null) {
			Vec3 end = mouth.add(aim.scale(s.beamLong - 0.6));
			int there = elder.beamColor(age, (float) s.beamLong);
			float big = (7.5f + 1.1f * Mth.sin(age * 2.2f) + 0.7f * Mth.sin(age * 5.1f)) * s.beamFade;
			facing(pose, out, end, big, age * 0.05f, ARGB.color(1f, there));
			facing(pose, out, end, big * 0.6f, -age * 0.08f, ARGB.color(1f, whiter(there, 0.8f)));
		}
	}

	/** A dome of fire over the place that it hits. */
	private void dome(PoseStack.Pose pose, VertexConsumer out) {
		BlockHitResult hit = elder.beamHit;
		if (hit == null) {
			return;
		}
		Vec3 end = mouth.add(aim.scale(s.beamLong));
		int tint = elder.beamColor(age, (float) s.beamLong);
		float r = (4.2f + 0.5f * Mth.sin(age * 1.3f)) * s.beamFade;
		for (int i = 0; i < 5; i++) {
			float a = Mth.HALF_PI * i / 5, b = Mth.HALF_PI * (i + 1) / 5;
			int ca = ARGB.color(1f, shade(tint, 0.95f - 0.13f * i)), cb = ARGB.color(1f, shade(tint, 0.95f - 0.13f * (i + 1)));
			for (int k = 0; k < ROUND; k++) {
				float t0 = Mth.TWO_PI * k / ROUND, t1 = Mth.TWO_PI * (k + 1) / ROUND;
				vertex(pose, out, sphere(hit, end, r, t0, a), ca, k / 4f, i / 5f);
				vertex(pose, out, sphere(hit, end, r, t0, b), cb, k / 4f, (i + 1) / 5f);
				vertex(pose, out, sphere(hit, end, r, t1, b), cb, (k + 1) / 4f, (i + 1) / 5f);
				vertex(pose, out, sphere(hit, end, r, t1, a), ca, (k + 1) / 4f, i / 5f);
			}
		}
	}

	private static Vec3 sphere(BlockHitResult hit, Vec3 at, float r, float turn, float high) {
		Vec3 n = new Vec3(hit.getDirection().getUnitVec3f());
		Vec3 a = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), b = n.cross(a);
		return at.add(a.scale(Math.cos(turn) * Math.cos(high) * r)).add(b.scale(Math.sin(turn) * Math.cos(high) * r)).add(n.scale(Math.sin(high) * r));
	}

	/** Rings of light: into the jaws, then out along the beam, and over the ground where it strikes. */
	private void rings(PoseStack.Pose pose, VertexConsumer out) {
		if (age <= WIND) {
			for (int i = 0; i < 4; i++) {
				float t = (age * 0.075f + i / 4f) % 1;
				float seen = Math.min(1, t * 4) * age / WIND;
				int tint = elder.isManyColored() ? ElderDragon.color(i / 4f + age / 60) : elder.kind().color;
				across(pose, out, mouth.add(aim.scale(0.4 + 5 * (1 - t))), side, up, 0.4f + 9 * (1 - t), ARGB.color(1f, shade(tint, seen * 0.8f)));
			}
			return;
		}
		float burning = age - WIND;
		if (burning < 14) {
			// The blow of the first moment.
			float t = burning / 14;
			for (int i = 0; i < 3; i++) {
				across(pose, out, mouth.add(aim.scale(1.5 + i * 2.5)), side, up, (4 + 15 * Mth.sqrt(t)) * (1 - 0.22f * i), color(i * 8, (1 - t) * 0.9f));
			}
		}
		for (int i = 0; i < 5; i++) {
			float t = (burning * 0.055f + i / 5f) % 1;
			double far = t * 46;
			if (far < s.beamLong && far < burning * 3) {
				across(pose, out, mouth.add(aim.scale(far)), side, up, 2.2f + 4.6f * t, ARGB.color(1f, shade(whiter(elder.beamColor(age, (float) far), 0.3f), (1 - t * 0.6f) * s.beamFade)));
			}
		}
		BlockHitResult hit = elder.beamHit;
		if (hit != null) {
			Vec3 n = new Vec3(hit.getDirection().getUnitVec3f());
			Vec3 a = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), b = n.cross(a);
			Vec3 end = mouth.add(aim.scale(s.beamLong));
			for (int i = 0; i < 3; i++) {
				float t = (burning * 0.07f + i / 3f) % 1;
				across(pose, out, end.add(n.scale(0.15 + 0.1 * i)), a, b, 2 + 13 * t, ARGB.color(1f, shade(elder.beamColor(age, (float) s.beamLong), (1 - t) * s.beamFade)));
			}
		}
	}

	// --- Corners ---

	private void facing(PoseStack.Pose pose, VertexConsumer out, Vec3 at, float r, float turn, int color) {
		Vec3 x = right.scale(Math.cos(turn)).add(top.scale(Math.sin(turn))), y = top.scale(Math.cos(turn)).subtract(right.scale(Math.sin(turn)));
		across(pose, out, at, x, y, r, color);
	}

	private static void across(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Vec3 x, Vec3 y, float r, int color) {
		vertex(pose, out, at.add(x.scale(-r)).add(y.scale(-r)), color, 0, 0);
		vertex(pose, out, at.add(x.scale(r)).add(y.scale(-r)), color, 1, 0);
		vertex(pose, out, at.add(x.scale(r)).add(y.scale(r)), color, 1, 1);
		vertex(pose, out, at.add(x.scale(-r)).add(y.scale(r)), color, 0, 1);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 at, int color, float u, float v) {
		out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
	}

	private static void light(PoseStack.Pose pose, VertexConsumer out, Vec3 at, int color) {
		out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color);
	}
}
