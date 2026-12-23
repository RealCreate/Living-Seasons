package net.livingseasons.client.dragonarmor;

import net.livingseasons.dragonarmor.DragonWings;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** How the dragon wings of one player move: every change of pose takes its time, so that they open, beat and fold like something alive. */
final class WingMotion {
	private static final int STROKE = 16;

	private float spread;
	private float spreadO;
	private float dive;
	private float diveO;
	private float wrap;
	private float wrapO;
	/** Ticks since the last wingbeat began. */
	private float stroke = STROKE;
	private float strokeO = STROKE;
	/** Beats of a slow climb, which cost nothing and are only for show. */
	private float paddle;
	private float paddleO;
	private float effort;
	private float effortO;
	private float bank;
	private float bankO;
	/** Shakes for a moment when an arrow is stopped. */
	private float shake;
	private float shakeO;
	private float age;
	private int strokes = -1;
	private int hits;
	/** After a take-off the wings stay open until the ground or a glide. */
	private boolean leaping;

	/**
	 * What the wings look like in one frame.
	 *
	 * @param spread 0 folded on the back, 1 wide open
	 * @param dive   1 tucked in for a dive
	 * @param wrap   1 closed around the body
	 * @param stroke how far a wingbeat is, 0 to 1
	 * @param paddle phase of the slow beats of a climb, and effort is how strong they are
	 * @param bank   how much one wing leans into a turn
	 */
	record Pose(float spread, float dive, float wrap, float stroke, float paddle, float effort, float bank, float shake, float age) {
		/** For whoever has wings but does not move them, such as an armor stand. */
		static final Pose STILL = new Pose(0, 0, 0, 1, 0, 0, 0, 0, 0);
	}

	void tick(LivingEntity wearer) {
		spreadO = spread;
		diveO = dive;
		wrapO = wrap;
		strokeO = stroke;
		paddleO = paddle;
		effortO = effort;
		bankO = bank;
		shakeO = shake;
		age++;
		if (wearer instanceof Player player) {
			var state = DragonWings.state(player);
			if (strokes >= 0 && state.strokes() > strokes) {
				stroke = strokeO = 0;
				leaping |= !player.isFallFlying();
			}
			if (state.hits() > hits) {
				shake = 1;
			}
			strokes = state.strokes();
			hits = state.hits();
		}
		boolean flying = wearer.isFallFlying();
		if (flying || wearer.onGround() && stroke > 4 || wearer.isInWater() || wearer.isPassenger()) {
			leaping = false;
		}
		boolean falling = !wearer.onGround() && wearer.getDeltaMovement().y < -0.6 && !wearer.isInWater();
		double speed = wearer.getDeltaMovement().length();
		float pitch = wearer.getXRot();
		spread = toward(spread, flying || leaping ? 1f : falling ? 0.45f : 0f, leaping ? 0.3f : flying ? 0.17f : 0.09f);
		dive = toward(dive, flying && pitch > 28 ? Math.clamp((pitch - 28) / 30f, 0f, 1f) : 0f, 0.1f);
		boolean wrapped = DragonWings.wrapped(wearer) && !leaping;
		wrap = toward(wrap, wrapped ? 1f : 0f, wrapped ? 0.14f : 0.25f);
		stroke = Math.min(STROKE, stroke + 1);
		boolean climbing = flying && (pitch < -12 || speed < 0.55) && stroke >= STROKE;
		effort = toward(effort, climbing ? 1f : 0f, 0.08f);
		paddle += 0.36f;
		bank = Mth.lerp(0.2f, bank, flying ? Math.clamp(Mth.wrapDegrees(wearer.getYRot() - wearer.yRotO) * 2.4f, -22f, 22f) : 0f);
		shake = Math.max(0, shake - 0.12f);
	}

	private static float toward(float now, float goal, float step) {
		return now < goal ? Math.min(goal, now + step) : Math.max(goal, now - step);
	}

	private static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	Pose at(float partial) {
		return new Pose(smooth(Mth.lerp(partial, spreadO, spread)), smooth(Mth.lerp(partial, diveO, dive)), smooth(Mth.lerp(partial, wrapO, wrap)),
			Mth.lerp(partial, strokeO, stroke) / STROKE, Mth.lerp(partial, paddleO, paddle), Mth.lerp(partial, effortO, effort), Mth.lerp(partial, bankO, bank),
			Mth.lerp(partial, shakeO, shake), age + partial);
	}
}
