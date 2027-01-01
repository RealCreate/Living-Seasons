package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Cragback;
import net.livingseasons.dragon.Species;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Rolls up: the six bands of its back become a wheel, and everything soft goes inside. */
class CragbackModel extends DrakeModel {
	private final ModelPart[] bands = new ModelPart[6];
	private final List<ModelPart> soft = new ArrayList<>();

	CragbackModel(ModelPart root) {
		super(root, Species.CRAGBACK);
		for (int i = 0; i < bands.length; i++) {
			bands[i] = body.getChild("band" + i);
		}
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
			part.visible = s.curl < 0.8f;
		}
		if (s.curl <= 0) {
			return;
		}
		float t = Mth.smoothstep(s.curl);
		// First the head and the tail go down between the legs.
		for (ModelPart bone : neck) {
			bone.xRot += 0.9f * t;
		}
		for (ModelPart bone : tail) {
			bone.xRot -= 0.7f * t;
		}
		for (ModelPart part : soft) {
			part.xScale = part.yScale = part.zScale = 1 - 0.75f * t;
			part.z *= 1 - 0.7f * t;
		}
		for (int i = 0; i < bands.length; i++) {
			float a = (2.5f - i) * Mth.PI / 3;
			ModelPart band = bands[i];
			band.xRot = Mth.lerp(t, band.xRot, a);
			band.y = Mth.lerp(t, band.y, 4 * Mth.sin(a));
			band.z = Mth.lerp(t, band.z, -4 * Mth.cos(a));
		}
		saddle.visible &= t < 0.5f;
		body.x *= 1 - t;
		body.y = Mth.lerp(t, body.y, 24 - Cragback.BALL);
		body.xRot = body.xRot * (1 - t) + s.spin;
		body.yRot *= 1 - t;
		body.zRot *= 1 - t;
	}
}
