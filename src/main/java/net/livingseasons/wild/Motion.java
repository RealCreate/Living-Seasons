package net.livingseasons.wild;

import it.unimi.dsi.fastutil.ints.Int2FloatFunction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** What a player's own game keeps in mind about how an animal moves, so that every pose flows into the next one. */
public final class Motion {
	/** Rounds of steps, how long one is in blocks, how much it walks and how much of that is a run. */
	public float step, stepO, stride, strideO, going, goingO, running, runningO;
	/** In the air, beats of the wings, how strong they are, which way it climbs and leans. */
	public float air, airO, flap, flapO, power, powerO, climb, climbO, lean, leanO;
	/** How much it swims below the water. */
	public float swim, swimO;
	/** How much it does each of the things that {@link WildAnimal#act} knows. */
	public final float[] acts = new float[WildAnimal.ACTS], actsO = new float[WildAnimal.ACTS];
	/** Ticks since the last of each began. */
	public final int[] since = new int[WildAnimal.ACTS];
	/** For those who keep the time themselves: the last tick, and how many it has stood still. */
	public int tick, still;
	private float speed;
	private int last;

	void tick(WildAnimal a) {
		keep();
		float dx = (float) (a.getX() - a.xo), dy = (float) (a.getY() - a.yo), dz = (float) (a.getZ() - a.zo), far = Mth.sqrt(dx * dx + dz * dz);
		float turn = Mth.wrapDegrees(a.yBodyRot - a.yBodyRotO);
		if (far > 3) { // it was put somewhere else
			far = dy = 0;
		}
		boolean flying = a.isFlying(), diving = !flying && a.isDiving();
		// Feet also step when it turns on the spot.
		float way = flying || diving ? 0 : a.isClimbing() ? Math.abs(dy) : far + Math.min(Math.abs(turn), 20) * Mth.DEG_TO_RAD * a.getBbWidth() * 0.3f;
		steps(way, a.gait(), a.isBaby() ? 0.62f : 1);
		air = Mth.approach(air, flying ? 1 : 0, 0.2f);
		swim = Mth.approach(swim, diving ? 1 : 0, 0.12f);
		if (diving) {
			// Stronger strokes the faster it goes.
			float fast = Mth.sqrt(far * far + dy * dy) * 20;
			power += (Math.min(1, fast / 3) - power) * 0.12f;
			flap += a.beatsPerTick() * (0.35f + 0.65f * power);
			climb += (Math.clamp((float) Mth.atan2(dy, far + 0.03f), -1.2f, 1.2f) - climb) * 0.15f;
			lean += (Math.clamp(turn * 0.04f, -0.5f, 0.5f) - lean) * 0.1f;
		} else if (flying || air > 0) {
			// Down it glides, up and slowly it works harder.
			float effort = Math.clamp(0.55f + dy * 6 + (0.25f - far) * 1.6f, 0, 1);
			power += (Math.max(effort, a.restless()) - power) * 0.2f;
			flap += a.beatsPerTick() * (0.75f + 0.25f * power);
			climb += (Math.clamp((float) Mth.atan2(dy, far + 0.02f), -1, 1) - climb) * 0.2f;
			lean += (Math.clamp(turn * 0.05f, -0.6f, 0.6f) - lean) * 0.15f;
		} else {
			power = climb = lean = 0;
		}
		doing(a.act(), a::actPace);
	}

	/** Everything stays as it is until the next step. */
	private void keep() {
		stepO = step;
		strideO = stride;
		goingO = going;
		runningO = running;
		airO = air;
		flapO = flap;
		powerO = power;
		climbO = climb;
		leanO = lean;
		swimO = swim;
		System.arraycopy(acts, 0, actsO, 0, acts.length);
	}

	/** The same for an animal that is not ours: it walks with this gait, maybe beats its wings, and does one of its acts. */
	public void tick(LivingEntity a, Gait gait, float size, float beats, int act, float pace) {
		keep();
		float dx = (float) (a.getX() - a.xo), dz = (float) (a.getZ() - a.zo), far = Mth.sqrt(dx * dx + dz * dz);
		float turn = Mth.wrapDegrees(a.yBodyRot - a.yBodyRotO);
		if (far > 3 || a.isPassenger()) { // put somewhere else, or it rides
			far = 0;
		}
		steps(far + Math.min(Math.abs(turn), 20) * Mth.DEG_TO_RAD * a.getBbWidth() * 0.3f + (a.isInWater() ? 0.03f : 0), gait, size);
		air = Mth.approach(air, beats > 0 ? 1 : 0, 0.25f);
		flap += beats;
		doing(act, i -> pace);
	}

	/** Lets its feet go this far. */
	private void steps(float way, Gait gait, float size) {
		speed += (way * 20 - speed) * 0.45f;
		if (speed < 0.02f) {
			speed = 0;
		}
		going += (Math.min(1, speed / gait.walk() / size * 1.8f) - going) * 0.35f;
		float between = (gait.walk() * 1.5f + gait.run()) / 2.4f;
		running = Mth.approach(running, speed > between * size ? 1 : 0, 0.16f);
		stride = gait.stride(speed / size, running) * size;
		if (stride > 0.01f) {
			step += way / stride;
		}
	}

	private void doing(int now, Int2FloatFunction pace) {
		if (now != last) {
			last = now;
			since[now] = 0;
		}
		for (int i = 1; i < acts.length; i++) {
			since[i]++;
			acts[i] = Mth.approach(acts[i], i == now ? 1 : 0, pace.get(i));
		}
	}

	/** In blocks a second. */
	public float speed() {
		return speed;
	}

	public float act(int i, float partial) {
		float v = Math.clamp(Mth.lerp(partial, actsO[i], acts[i]), 0, 1);
		return v * v * (3 - 2 * v);
	}
}
