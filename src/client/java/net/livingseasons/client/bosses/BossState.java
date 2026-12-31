package net.livingseasons.client.bosses;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** What the models of the season bosses move by. */
class BossState extends LivingEntityRenderState {
	int act, stage;
	/** Ticks in this act, and since it was beaten. */
	float time, dying;
	/** 0 to 1: how far the giant has cooled down. */
	float cold;
	boolean shade, gone;
}
