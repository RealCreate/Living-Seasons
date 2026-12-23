package net.livingseasons.client.dragon;

import net.livingseasons.dragon.DragonKind;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Everything about a dragon that its drawing depends on. */
public class DragonRenderState extends LivingEntityRenderState {
	DragonKind kind = DragonKind.VOID;
	float size = 1;
	/** 1 for a hatchling, with its large head and short wings, and 0 for a grown one. */
	float childish;
	/** 0 on the ground, 1 in the air. */
	float air;
	/** Wing beats so far, and how hard they are. */
	float wing;
	float beat;
	/** Its steps, see Dragon. */
	float stride;
	float gait;
	float haste;
	float ahead;
	float pitch;
	float roll;
	float jaw;
	float sit;
	boolean saddled;
}
