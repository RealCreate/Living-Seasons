package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Species;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Its tail swings round to one side and comes back as a whip: the root goes first, and the tip is the last and the fastest. */
class EmberlashModel extends DrakeModel {
	EmberlashModel(ModelPart root) {
		super(root, Species.EMBERLASH);
	}

	@Override
	protected void pose(DragonRenderState state) {
		super.pose(state);
		float whip = ((DrakeState) state).whip;
		if (whip <= 0) {
			return;
		}
		float on = Mth.sin(Mth.PI * whip);
		body.yRot += 0.5f * on * Mth.sin(Mth.TWO_PI * whip);
		for (int i = 0; i < tail.length; i++) {
			float late = Math.clamp(whip * 1.5f - 0.5f * i / tail.length, 0, 1);
			// Out to the left, and then all the way over to the right.
			tail[i].yRot += 0.42f * Mth.sin(Mth.TWO_PI * late);
			tail[i].xRot -= tail[i].xRot * 0.5f * on;
		}
	}
}
