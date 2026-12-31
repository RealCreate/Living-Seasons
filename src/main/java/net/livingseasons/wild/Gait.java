package net.livingseasons.wild;

/**
 * How an animal gets along: the speed in blocks a second at which it walks and runs by itself, and how long one round of all legs
 * takes then. Slower and faster ones make their steps shorter and longer, so feet always keep up with the ground.
 */
public record Gait(float walk, float walkCycle, float run, float runCycle) {
	public Gait(float walk, float walkCycle) {
		this(walk, walkCycle, 1000, 1);
	}

	/** How far one round of steps gets, in blocks. */
	float stride(float speed, float running) {
		float slow = walk * walkCycle * (float) Math.sqrt(Math.min(speed / walk, 2.5f)), fast = run * runCycle * (float) Math.sqrt(speed / run);
		return slow + (fast - slow) * running;
	}
}
