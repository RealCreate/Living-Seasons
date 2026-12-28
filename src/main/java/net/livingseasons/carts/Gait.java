package net.livingseasons.carts;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * How one animal in front of a cart moves for the eye: its legs, how it leans into the harness, follows the slope and holds
 * its head. Where it really is, is up to the {@link Cart}. Kept only where someone sees it.
 */
public final class Gait {
	/** Blocks that a hoof covers for one unit of phase, at full stride. */
	private static final double REACH = 0.23;
	/** From the middle of an animal to where its front and hind legs stand. */
	static final double LEGS = 0.55;

	private final int seed;
	private @Nullable Vec3 last;
	private double height;
	private float phase;
	private float phaseO;
	private float stride;
	private float strideO;
	private float lean;
	private float leanO;
	private float slope;
	private float slopeO;
	private float rise;
	private float riseO;

	Gait(int seed) {
		this.seed = seed * 37 % 101;
		phase = phaseO = this.seed * 0.7f;
	}

	/**
	 * @param front the ground under its front legs
	 * @param back  the ground under its hind legs
	 * @param haste how much faster the cart gets, in blocks per tick every tick. Less than 0 when it brakes
	 */
	void tick(Mob mob, double front, double back, double haste) {
		phaseO = phase;
		strideO = stride;
		leanO = lean;
		slopeO = slope;
		riseO = rise;
		Vec3 now = mob.position();
		double y = now.y;
		if (!(Math.abs(front - y) < 1.3) || !(Math.abs(back - y) < 1.3)) {
			front = y;
			back = y;
		}
		double ground = (front + back) / 2;
		if (last == null || last.distanceToSqr(now) > 9) {
			last = now;
			height = ground;
		}
		Vec3 way = now.subtract(last);
		last = now;
		double far = way.horizontalDistance();
		Vec3 ahead = Vec3.directionFromRotation(0, mob.yBodyRot);
		boolean backwards = way.x * ahead.x + way.z * ahead.z < -0.3 * far;

		stride += ((float) Math.min(far * 4, 1) - stride) * 0.4f;
		// As many steps as it takes for the hooves not to slide, up to a trot.
		float steps = far < 0.002 ? 0 : (float) Math.min(far / (REACH * Math.max(stride, 0.12)), 1.5);
		phase += backwards ? -steps : steps;

		float tilt = (float) Math.toDegrees(Math.atan2(front - back, LEGS * 2));
		slope += (Math.clamp(tilt, -26, 26) - slope) * 0.22f;
		height += (ground - height) * 0.4;
		rise = (float) Math.clamp(height - y, -0.7, 0.7);

		float pull = (float) (haste * 45) + (stride > 0.1f ? 0.2f + slope * 0.03f : 0);
		lean += (Math.clamp(pull, -1, 1) - lean) * 0.16f;
	}

	boolean stands() {
		return strideO < 0.03f;
	}

	/** 0 when the traces hang, 1 when the animal pulls as hard as it can, less than 0 when it holds the cart back. */
	public float lean(float partial) {
		return Mth.lerp(partial, leanO, lean);
	}

	/**
	 * One moment of it.
	 *
	 * @param walk   where its legs are, in the game's own measure, and {@code stride} how far they swing, 0 to 1
	 * @param x      to its left, y up and z ahead, in blocks
	 * @param pitch  nose up, in degrees
	 * @param neck   how much lower it holds its head, in degrees
	 * @param look   how far it turns its head to the right, in degrees
	 * @param moving 0 when it stands, 1 when it walks
	 */
	public record Pose(float walk, float stride, float x, float y, float z, float pitch, float roll, float yaw, float neck, float look, float moving) {
	}

	/** @param steer how far the shafts are turned, in degrees */
	public Pose pose(float partial, float time, float steer) {
		float walk = Mth.lerp(partial, phaseO, phase);
		float s = Mth.lerp(partial, strideO, stride);
		float pull = lean(partial);
		float up = Mth.lerp(partial, slopeO, slope);
		float moving = Math.min(1, s * 3);
		// The legs swing with the cosine of this, so the body goes up and down twice for every step.
		float step = walk * 0.6662f;
		float t = time + seed * 13;
		float still = 1 - moving;
		float x = moving * 0.022f * Mth.sin(t * 0.031f);
		float z = 0.07f * pull + moving * 0.045f * Mth.sin(t * 0.043f + 1);
		float y = Mth.lerp(partial, riseO, rise) + s * 0.03f * (1 - Mth.cos(2 * step));
		float pitch = up - 2 * Math.max(pull, 0) + s * 1.1f * Mth.sin(2 * step);
		float roll = s * 1.4f * Mth.cos(step) + still * 0.7f * Mth.sin(t * 0.021f);
		float yaw = moving * 1.4f * Mth.sin(t * 0.027f + 2);
		float neck = 11 * Math.max(pull, 0) + 9 * Math.min(pull, 0) + up * 0.45f + s * 3 * Mth.sin(2 * step + 0.7f) + still * 2 * Mth.sin(t * 0.037f);
		return new Pose(walk, s, x, y, z, pitch, roll, yaw, neck, Math.clamp(steer * 0.7f, -18, 18), moving);
	}
}
