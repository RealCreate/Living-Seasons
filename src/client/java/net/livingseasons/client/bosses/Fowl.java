package net.livingseasons.client.bosses;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.function.Function;

/** How the Harvestwing and its flock hold themselves. Both have the same parts, the young ones fewer feathers. */
final class Fowl {
	/** 0 to 1: how much it walks, opens its tail, calls, ducks, flies, shakes its tail, strikes down with its beak, beats its wings, and hangs its head. */
	float walk, fan, roar, crouch, air, shake, peck, beat, tired;
	/** Where in its step it is, in whole steps, and how long these are. */
	float step, stride = 17.4f;
	float yaw, pitch;
	/** Which wing leads a beat, -1 or 1. */
	int side = 1;

	private static float bell(float v) {
		return Mth.sin(Mth.PI * Math.clamp(v, 0, 1));
	}

	/** t in ticks. */
	void pose(Function<String, ModelPart> parts, float t, boolean king) {
		float sway = Mth.sin(Mth.TWO_PI * step), bob = Mth.sin(2 * Mth.TWO_PI * step), breath = Mth.sin(t * 0.085f);
		ModelPart body = parts.apply("body"), neck = parts.apply("neck"), mid = parts.apply("neck_mid"), top = parts.apply("neck_top"), head = parts.apply("head");
		body.x += 1.4f * sway * walk;
		body.y += 5 - 1.2f * bob * walk + 9 * crouch - 0.5f * breath + 8 * tired;
		body.xRot += -0.06f + 0.1f * crouch - 0.16f * roar - 0.22f * air + 0.38f * peck + 0.12f * tired;
		body.zRot += 0.035f * sway * walk + 0.05f * shake * Mth.sin(t * 1.7f);
		body.yRot += side * 0.35f * beat;
		// The head stays behind for a moment with every step, as birds do.
		float f = Mth.frac(2 * step), nod = walk * (f < 0.3f ? BossModel.ease(f, 0, 0.3f) * 2 - 1 : 1 - (f - 0.3f) / 0.7f * 2);
		neck.xRot += 0.13f * nod - 0.38f * roar + 0.5f * crouch - 0.1f + 0.75f * peck + 0.6f * tired;
		neck.yRot += yaw * 0.35f;
		mid.xRot += -0.05f * nod - 0.02f * roar - 0.2f * crouch + 0.3f * peck + 0.35f * tired;
		mid.yRot += yaw * 0.3f;
		top.xRot += -0.08f * nod + 0.45f * roar + 0.1f + 0.1f * Mth.sin(t * 0.04f) - 0.35f * peck + 0.1f * tired;
		head.xRot += 0.03f * breath - 0.3f * roar + 0.1f + pitch * 0.6f - 0.3f * peck + 0.2f * tired + 0.05f * tired * Mth.sin(t * 0.13f);
		head.yRot += yaw * 0.35f + 0.08f * Mth.sin(t * 0.055f);
		parts.apply("jaw").xRot += 0.1f + 0.5f * roar * (0.8f + 0.2f * Mth.sin(t * 2)) + 0.4f * peck;
		parts.apply("wattle").xRot += 0.2f * nod + 0.25f * roar * Mth.sin(t * 1.2f);
		parts.apply("wattle").zRot += 0.15f * sway * walk;
		parts.apply("snood").zRot += 0.2f * Mth.sin(t * 0.115f) + 0.3f * roar * Mth.sin(t * 1.3f);
		parts.apply("beard").xRot += 0.12f * sway * walk + 0.3f * air;

		float open = Math.clamp(fan * (1 - 0.8f * tired), 0, 1);
		parts.apply("fan").xRot += -0.95f * (1 - open) - 0.08f * roar + 0.06f * breath * open;
		int feathers = king ? 15 : 5;
		for (int i = 0; i < feathers; i++) {
			ModelPart p = parts.apply("fan_" + i);
			float rest = p.getInitialPose().zRot();
			p.zRot = rest * Mth.lerp(open, 0.16f, 1) + 0.02f * Mth.sin(t * 0.1f + i) + 0.05f * (roar + shake) * Mth.sin(t * 2.2f + i * 2);
			p.xRot = -0.1f * Mth.cos(rest) * open;
		}
		if (king) {
			for (int i = 0; i < 11; i++) {
				ModelPart p = parts.apply("small_" + i);
				p.zRot = p.getInitialPose().zRot() * Mth.lerp(open, 0.16f, 1);
			}
			for (int i = 0; i < 5; i++) {
				parts.apply("wheat_" + i).xRot += 0.05f * Mth.sin(t * 0.12f + i) + 0.1f * nod;
			}
		}
		// Each wing lies folded in three on its side, and opens to a long one.
		float lift = Math.max(Math.max(0.25f * open * (1 - air), 0.75f * roar), Math.max(air * (1 + 0.35f * Mth.sin(t * 0.8f)), Math.max(0.35f * crouch, 0.85f * beat))) + 0.15f * tired;
		float out = Math.clamp(Math.max(Math.max(roar * 0.8f, air), beat), 0, 1);
		for (int s = -1; s <= 1; s += 2) {
			String n = s > 0 ? "left" : "right";
			ModelPart wing = parts.apply(n + "_wing");
			wing.xRot += 0.12f * open;
			wing.yRot += s * 0.9f * beat * Mth.sin(t * 0.55f);
			wing.zRot -= s * 1.75f * lift;
			parts.apply(n + "_wing_mid").zRot -= s * Mth.lerp(out, 3.08f, 0.12f);
			parts.apply(n + "_wing_tip").zRot += s * Mth.lerp(out, 3.08f, -0.12f);
			leg(parts, n, s, body);
		}
	}

	private void leg(Function<String, ModelPart> parts, String n, int s, ModelPart body) {
		float x = 8 * s, y = 22, z = 2 - 10 * air, tilt = 0.5f * air;
		if (air > 0) {
			y = 22 - 5 * air + (body.y - body.getInitialPose().y() - 5) * air;
		} else if (walk > 0.02f) {
			float u = Mth.frac(step + (s > 0 ? 0 : 0.5f)), wide = stride * walk;
			if (u < 0.6f) {
				z += Mth.lerp(u / 0.6f, -wide / 2, wide / 2);
				tilt = 0.5f * BossModel.ease(u / 0.6f, 0.7f, 1) * walk;
				y -= 3 * tilt;
			} else {
				float v = (u - 0.6f) / 0.4f;
				z += Mth.lerp(v * v * (3 - 2 * v), wide / 2, -wide / 2);
				y -= walk * (0.52f * stride * bell(v) + 1.5f * (1 - v));
				tilt = walk * (0.9f * bell(v) * (1 - v) + 0.5f * (1 - v));
			}
		}
		// The leg finds its own bend from where its foot stands, however the body turns above it.
		ModelPart up = parts.apply(n + "_leg"), low = parts.apply(n + "_leg_low"), foot = parts.apply(n + "_leg_foot");
		Vector3f v = new Vector3f(x - body.x, y - body.y, z - body.z).rotate(new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot).conjugate()).sub(up.x, up.y, up.z);
		float a = low.y, b = foot.y, side = (float) Math.atan2(-v.x, v.y), down = (float) Math.hypot(v.x, v.y);
		float far = Math.clamp((float) Math.hypot(down, v.z), Math.abs(a - b) + 0.5f, a + b - 0.02f);
		float hip = (float) Math.acos(Math.clamp((a * a + far * far - b * b) / (2 * a * far), -1, 1));
		float knee = Mth.PI - (float) Math.acos(Math.clamp((a * a + b * b - far * far) / (2 * a * b), -1, 1));
		up.setRotation((float) Math.atan2(v.z, down) + hip, 0, side);
		low.setRotation(-knee, 0, 0);
		foot.setRotation(tilt - up.xRot - low.xRot - body.xRot, 0, 0);
	}
}
