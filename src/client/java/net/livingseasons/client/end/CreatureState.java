package net.livingseasons.client.end;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** What the models of the End's creatures move by. */
class CreatureState extends LivingEntityRenderState {
	/** Which act a boss is in, and for how many ticks. */
	int act;
	float actTime;
	/** How far along its blow is, from 0 to 1. */
	float swing;
	boolean angry;
	int skin;
}
