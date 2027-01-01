package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Species;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Two heads. The second neck does what the first one does, later and not quite, and its head looks where it likes. */
class TwinreedModel extends DrakeModel {
	private final ModelPart[] neckb;
	private final ModelPart headb, jawb;
	private final ModelPart[] lidsb;

	TwinreedModel(ModelPart root) {
		super(root, Species.TWINREED);
		neckb = chain(body, "neckb");
		headb = neckb[neckb.length - 1].getChild("headb");
		jawb = headb.getChild("jawb");
		lidsb = new ModelPart[]{headb.getChild("lidb_left"), headb.getChild("lidb_right")};
	}

	@Override
	protected void pose(DragonRenderState state) {
		super.pose(state);
		float time = state.ageInTicks, awake = 1 - Mth.smoothstep(state.doze), ground = 1 - Mth.smoothstep(state.air);
		// It looks around in turns: a while to one side, a while to the other.
		float way = Mth.sin(time * 0.031f) + 0.6f * Mth.sin(time * 0.0173f + 2);
		way = Math.clamp(way * 1.6f, -1, 1) * awake * (1 - state.jaw) * (0.4f + 0.6f * ground);
		for (int i = 0; i < neckb.length; i++) {
			float on = i / (neckb.length - 1f);
			neckb[i].setRotation(neck[i].xRot, neck[i].yRot, neck[i].zRot);
			neckb[i].xRot += awake * ((i == 0 ? 0.2f : i == neckb.length - 1 ? -0.2f : 0) * ground + 0.05f * Mth.sin(time * 0.043f - i * 0.7f));
			neckb[i].yRot += i < 2 ? 0.16f : -0.09f;
			neckb[i].yRot += 0.14f * way * on;
			// The first neck leaves it some room.
			neck[i].yRot -= i < 2 ? 0.1f : -0.05f;
		}
		headb.setRotation(head.xRot + 0.08f * Mth.sin(time * 0.037f) * awake, head.yRot * (1 - 0.6f * awake * (1 - state.jaw)) + 0.45f * way, head.zRot);
		jawb.xRot = jaw.xRot;
		float blink = state.doze > 0.5f ? state.lids : Mth.sin(time * 0.071f) > 0.995f ? 1 : 0;
		for (ModelPart lid : lidsb) {
			lid.visible = blink > 0.05f;
			lid.yScale = Math.max(0.05f, blink);
		}
	}
}
