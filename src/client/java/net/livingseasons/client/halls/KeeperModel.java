package net.livingseasons.client.halls;

import net.livingseasons.client.end.CreatureShape;
import net.livingseasons.halls.House;
import net.livingseasons.halls.Keeper;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/** How the keepers move. All five have the same frame, from tools/halls/build_keepers.py. */
final class KeeperModel extends EntityModel<KeeperModel.State> {
	static final class State extends LivingEntityRenderState {
		int act;
		House form = House.THORN;
		float time, dying;
	}

	private final CreatureShape shape;
	private final House house;
	private final ModelPart body, chest, head, right, left, rightHand, leftHand;

	KeeperModel(House house) {
		this(CreatureShape.read("keeper_" + house.id), house);
	}

	private KeeperModel(CreatureShape shape, House house) {
		super(shape.root);
		this.shape = shape;
		this.house = house;
		body = shape.part("body");
		chest = shape.part("chest");
		head = shape.part("head");
		right = shape.part("right_arm");
		left = shape.part("left_arm");
		rightHand = shape.part("right_hand");
		leftHand = shape.part("left_hand");
	}

	static float ease(float t, float from, float to) {
		float x = Math.clamp((t - from) / (to - from), 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** Up to 1 and back again. */
	private static float hump(float t, float from, float full, float until, float back) {
		return ease(t, from, full) * (1 - ease(t, until, back));
	}

	@Override
	public void setupAnim(State s) {
		super.setupAnim(s);
		float t = s.ageInTicks, breath = Mth.sin(t * 0.06f), a = s.walkAnimationPos * 0.45f, k = Math.min(1, s.walkAnimationSpeed);
		head.yRot += s.yRot * Mth.DEG_TO_RAD * 0.8f;
		head.xRot += s.xRot * Mth.DEG_TO_RAD * 0.7f;
		chest.xRot += 0.02f * breath;
		chest.y += 0.2f * breath;
		right.zRot += 0.02f * breath;
		left.zRot -= 0.02f * breath;
		shape.part("front").xRot -= 0.35f * k * Math.abs(Mth.sin(a));
		shape.part("back").xRot += 0.3f * k;
		if (house == House.CINDER) {
			shape.part("apron").xRot -= 0.05f * k * Math.abs(Mth.sin(a)); // no cape near a forge
		} else {
			shape.part("cape").xRot += 0.35f * k + 0.04f * Mth.sin(t * 0.08f);
		}
		if (house == House.HOLLOW) {
			// It does not walk.
			body.y += -2 + 0.8f * Mth.sin(t * 0.07f);
			body.xRot += 0.25f * k;
		} else {
			shape.part("left_leg").xRot += Mth.cos(a) * k * 0.8f;
			shape.part("right_leg").xRot -= Mth.cos(a) * k * 0.8f;
			shape.part("left_leg_low").xRot += Math.max(0, -Mth.sin(a)) * k * 0.9f;
			shape.part("right_leg_low").xRot += Math.max(0, Mth.sin(a)) * k * 0.9f;
			left.xRot -= Mth.cos(a) * k * 0.4f;
			right.xRot += Mth.cos(a) * k * 0.3f;
			body.zRot += 0.05f * Mth.cos(a) * k;
		}
		if (house == House.CLOSED) {
			shape.part("ring").yRot += t * 0.03f;
			for (int i = 0; i < 4; i++) {
				ModelPart stone = shape.part("stone_" + i);
				stone.y += 1.6f * Mth.sin(t * 0.09f + i * 1.6f) - (i == s.form.ordinal() ? 5 : 0);
			}
		}
		switch (s.act) {
			case Keeper.SMASH -> blow(hump(s.time, 0, 15, 18, 22), hump(s.time, 18, 22, 30, 38));
			case Keeper.SPREAD -> {
				float up = hump(s.time, 0, 9, 11, 15), down = hump(s.time, 11, 15, 32, 46);
				left.xRot -= 2.7f * up + 0.9f * down;
				right.xRot -= 2.2f * up + 0.5f * down;
				chest.xRot += -0.25f * up + 0.55f * down;
				body.y += 3 * down;
				bend(0.8f * down);
				head.xRot -= 0.3f * down;
			}
			case Keeper.OWN -> own(s, t);
			case Keeper.ROAR -> roar(hump(s.time, 0, 10, 26, 36), t);
			case Keeper.RISE -> roar(hump(s.time, 38, 46, 54, 60), t);
			case Keeper.STUN -> slump(ease(s.time, 0, 7), t);
			default -> {
			}
		}
		if (s.dying > 0) {
			slump(ease(s.dying, 0, 16), t);
			body.y += 4 * ease(s.dying, 16, 34);
			chest.xRot += 0.5f * ease(s.dying, 16, 34);
		}
	}

	/** Lifts what it holds over its head with both hands, and brings it down. */
	private void blow(float up, float down) {
		right.xRot -= 2.7f * up + 0.75f * down;
		right.zRot += 0.35f * up;
		left.xRot -= 2.4f * up + 0.7f * down;
		left.zRot -= 0.45f * up + 0.35f * down;
		rightHand.xRot -= 0.5f * up - 0.2f * down;
		chest.xRot += -0.3f * up + 0.6f * down;
		head.xRot += 0.2f * up - 0.45f * down;
		body.y += 2.5f * down;
		bend(0.7f * down);
	}

	/** Its knees, so that its feet stay on the ground when it goes down. */
	private void bend(float k) {
		for (String side : new String[]{"left", "right"}) {
			shape.part(side + "_leg").xRot -= 0.8f * k;
			shape.part(side + "_leg_low").xRot += 1.3f * k;
		}
	}

	private void own(State s, float t) {
		float time = s.time;
		switch (s.form) {
			case THORN -> {
				// Swings the hook, throws it, and pulls.
				float aim = hump(time, 0, 8, 20, 24), out = hump(time, 21, 24, 27, 34), pull = hump(time, 27, 34, 40, 50);
				left.xRot -= 2.4f * aim + 1.55f * out + 0.8f * pull;
				left.zRot -= 0.5f * aim * (1 + 0.3f * Mth.sin(t * 0.9f));
				leftHand.zRot += 0.6f * aim * Mth.sin(t * 0.9f);
				chest.yRot += 0.4f * aim - 0.45f * out + 0.4f * pull;
				chest.xRot += 0.2f * out - 0.25f * pull;
				leftHand.xRot -= 0.9f * pull;
			}
			case CINDER -> {
				float beat = time % 26;
				if (time < 78) {
					blow(hump(beat, 0, 14, 17, 20), hump(beat, 17, 20, 22, 26));
				}
			}
			case HOLLOW -> {
				float up = time < 60 ? hump(time, 0, 6, 8, 10) : 1 - ease(time, 74, 78);
				blow(up, hump(time, 74, 78, 82, 90));
			}
			default -> {
				float up = hump(time, 2, 16, 58, 70), blows = hump(time, 32, 35, 54, 62);
				left.xRot -= 1.75f * up;
				left.yRot += 0.75f * up;
				left.zRot += 0.15f * up;
				leftHand.xRot -= 1.0f * up;
				chest.xRot += -0.22f * up + 0.4f * blows;
				head.xRot += 0.12f * up;
				chest.x += 0.25f * blows * Mth.sin(t * 2.4f);
				right.zRot += 0.3f * up;
			}
		}
	}

	private void roar(float k, float t) {
		right.xRot -= 0.5f * k;
		left.xRot -= 0.5f * k;
		right.zRot += (1.0f + 0.04f * Mth.sin(t * 1.6f)) * k;
		left.zRot -= (1.0f + 0.04f * Mth.sin(t * 1.6f)) * k;
		chest.xRot -= 0.3f * k;
		head.xRot -= 0.35f * k;
	}

	private void slump(float k, float t) {
		body.y += (house == House.HOLLOW ? 5 : 6.5f) * k;
		shape.part("left_leg").xRot -= 1.35f * k;
		shape.part("left_leg_low").xRot += 1.45f * k;
		shape.part("right_leg").xRot += 0.15f * k;
		shape.part("right_leg_low").xRot += 1.35f * k;
		chest.xRot += 0.45f * k;
		head.xRot += 0.35f * k + 0.05f * k * Mth.sin(t * 0.12f);
		right.xRot -= 0.8f * k;
		left.xRot -= 0.35f * k;
	}
}
