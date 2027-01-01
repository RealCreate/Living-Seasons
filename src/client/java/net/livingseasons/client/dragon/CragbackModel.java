package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Cragback;
import net.livingseasons.dragon.Species;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Rolls up: its back bends round until the first plate meets the last one, and everything soft goes inside. */
class CragbackModel extends DrakeModel {
	/** From the middle of the ball to where the plates hang, and to their outside. */
	private static final float RING = 10;
	private static final int PLATES = 12;
	/** How high the plates of the back are, from the front to the tail, and how wide. */
	private static final float[] HIGH = {15, 18, 20, 20, 18, 14}, WIDE = {24, 28, 30, 30, 28, 23};
	private final ModelPart[] bands = new ModelPart[PLATES];
	private final ModelPart core;
	private final List<ModelPart> soft = new ArrayList<>();

	CragbackModel(ModelPart root) {
		super(root, Species.CRAGBACK);
		for (int i = 0; i < PLATES; i++) {
			bands[i] = body.getChild((i % 2 == 0 ? "band" : "slip") + i / 2);
		}
		core = body.getChild("core");
		soft.add(neck[0]);
		soft.add(tail[0]);
		soft.add(body.getChild("ends"));
		for (String leg : new String[]{"arm", "thigh"}) {
			soft.add(body.getChild(leg + "_left"));
			soft.add(body.getChild(leg + "_right"));
		}
	}

	@Override
	protected void pose(DragonRenderState state) {
		super.pose(state);
		DrakeState s = (DrakeState) state;
		for (ModelPart part : soft) {
			part.visible = s.curl < 0.9f;
		}
		core.visible = s.curl > 0.3f;
		if (s.curl <= 0) {
			return;
		}
		// The head, the tail and the legs go first, then the back closes over them.
		float tuck = Mth.smoothstep(Math.min(1, s.curl * 1.8f)), t = Mth.smoothstep(Math.clamp((s.curl - 0.15f) / 0.85f, 0f, 1f));
		for (ModelPart bone : neck) {
			bone.xRot += 0.75f * tuck;
		}
		for (ModelPart bone : tail) {
			bone.xRot -= 0.6f * tuck;
		}
		float in = 1 - 0.7f * t;
		for (ModelPart part : soft) {
			part.xScale = part.yScale = part.zScale = in;
			part.y = Mth.lerp(t, part.y, 0);
			part.z *= 1 - 0.8f * t;
		}
		core.xScale = core.yScale = core.zScale = 0.4f + 0.6f * t;
		float whole = Math.max(0.05f, t * Mth.TWO_PI), from = Math.min(1, t * 4);
		float round = Mth.lerp(t, 48, RING * Mth.TWO_PI) / whole, top = Mth.lerp(t, -4, -RING), stretch = 1 + 0.55f * t;
		for (int i = 0; i < PLATES; i++) {
			ModelPart plate = bands[i];
			// Every plate reaches equally far out in the ball.
			float even = (13 - HIGH[i / 2] * 0.5f - 3 + i % 2) * t;
			float a = ((i + 0.5f) / PLATES - 0.5f) * whole, far = round + even;
			float y = top + round - far * Mth.cos(a), z = far * Mth.sin(a);
			plate.y = Mth.lerp(from, plate.y, y - Mth.sin(a) * 4 * stretch);
			plate.z = Mth.lerp(from, plate.z, z - Mth.cos(a) * 4 * stretch);
			plate.xRot = Mth.lerp(from, plate.xRot, -a);
			plate.zScale = stretch;
			plate.xScale = Mth.lerp(t, 1, 29 / WIDE[i / 2]);
		}
		saddle.visible &= t < 0.3f;
		body.x *= 1 - t;
		body.y = Mth.lerp(t, body.y, 24 - Cragback.BALL);
		body.xRot = body.xRot * (1 - t) + s.spin;
		body.yRot *= 1 - t;
		body.zRot *= 1 - t;
	}
}
