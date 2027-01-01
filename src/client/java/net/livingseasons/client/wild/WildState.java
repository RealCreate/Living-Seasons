package net.livingseasons.client.wild;

import net.livingseasons.wild.WildAnimal;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** What the animals move by, between two ticks. See {@link net.livingseasons.wild.Motion}. */
class WildState extends LivingEntityRenderState {
	/** Which of the shapes of its kind, and which skin on it. */
	int shape, skin;
	float size = 1;
	/** Seconds that differ from one animal to the next, so that no two do the same. */
	double time;
	float step, stride, going, running, air, flap, power, climb, lean, swim;
	final float[] acts = new float[WildAnimal.ACTS];
	/** Seconds since each act began. */
	final float[] since = new float[WildAnimal.ACTS];
	/** 0 on its feet, 1 up a trunk, 2 down it. */
	int trunk;
	/** Hangs on the side of a trunk. */
	boolean cling;
	boolean water, falling, night, fish, stick, sea;
	/** The large one where two kinds share their moves. */
	boolean deep;
	float swing;
}
