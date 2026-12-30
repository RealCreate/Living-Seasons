package net.livingseasons.client.bosses;

import net.livingseasons.bosses.CinderGiant;
import net.livingseasons.bosses.FrostMatriarch;
import net.livingseasons.bosses.HollowReaper;
import net.livingseasons.bosses.SeasonBoss;
import net.livingseasons.bosses.ThornStag;
import net.livingseasons.client.end.CreatureShape;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** How the season bosses move. Everything is added to the pose that tools/boss/build_bosses.py wrote down. */
abstract class BossModel extends EntityModel<BossState> {
	private final CreatureShape shape;

	BossModel(String name) {
		this(CreatureShape.read(name));
	}

	private BossModel(CreatureShape shape) {
		super(shape.root);
		this.shape = shape;
	}

	ModelPart part(String name) {
		return shape.part(name);
	}

	/** 0 before a time, 1 after another, and smooth in between. */
	static float ease(float t, float from, float to) {
		float x = Math.clamp((t - from) / (to - from), 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** Up to 1 and back again. */
	static float hump(float t, float from, float full, float until, float back) {
		return ease(t, from, full) * (1 - ease(t, until, back));
	}

	@Override
	public final void setupAnim(BossState s) {
		super.setupAnim(s);
		float t = s.ageInTicks;
		move(s, t);
		if (s.act == SeasonBoss.ROAR) {
			roar(hump(s.time, 0, 12, 34, 45), t);
		} else if (s.act == SeasonBoss.STUN) {
			slump(ease(s.time, 0, 9), t);
		}
		if (s.dying > 0) {
			slump(ease(s.dying, 0, 30), t);
		}
	}

	abstract void move(BossState s, float t);

	abstract void roar(float k, float t);

	abstract void slump(float k, float t);

	void look(ModelPart head, BossState s, float much) {
		head.yRot += s.yRot * Mth.DEG_TO_RAD * much;
		head.xRot += s.xRot * Mth.DEG_TO_RAD * much;
	}

	/** Four legs, the ones across from each other together. */
	void trot(BossState s, float speed, float wide) {
		float a = s.walkAnimationPos * speed, k = s.walkAnimationSpeed * wide;
		leg("left_front", a, k);
		leg("right_back", a, k);
		leg("right_front", a + Mth.PI, k);
		leg("left_back", a + Mth.PI, k);
		part("body").y += Mth.sin(a * 2) * k * 1.2f;
	}

	private void leg(String name, float a, float k) {
		part(name).xRot += Mth.cos(a) * k;
		part(name + "_low").xRot += Math.max(0, Mth.sin(a)) * k * 1.3f * (name.endsWith("front") ? 1 : 1.1f);
	}

	/** Turns the body around its hind legs, while they stay where they are. */
	void rear(float angle, float behind) {
		ModelPart body = part("body");
		body.xRot -= angle;
		body.y -= Mth.sin(angle) * behind;
		body.z += (1 - Mth.cos(angle)) * behind;
		part("left_back").xRot += angle;
		part("right_back").xRot += angle;
	}

	static final class Stag extends BossModel {
		Stag() {
			super("thorn_stag");
		}

		@Override
		void move(BossState s, float t) {
			ModelPart neck = part("neck"), head = part("head");
			boolean runs = s.act == ThornStag.CHARGE && s.time >= 26 && s.time < 56;
			trot(s, runs ? 0.55f : 0.42f, runs ? 1.1f : 0.75f);
			look(head, s, 0.6f);
			neck.xRot += 0.03f * Mth.sin(t * 0.06f);
			head.xRot -= 0.03f * Mth.sin(t * 0.06f);
			part("body").y += 0.25f * Mth.sin(t * 0.06f);
			part("tail").zRot += 0.3f * Mth.sin(t * 0.13f);
			for (int i = 0; i < 4; i++) {
				part("vine_" + i).xRot += 0.12f * Mth.sin(t * 0.08f + i) + 0.5f * s.walkAnimationSpeed;
			}
			for (int side = -1; side <= 1; side += 2) {
				String n = side > 0 ? "left" : "right";
				part(n + "_ear").zRot += side * 0.12f * Mth.sin(t * 0.11f + side);
				part(n + "_crown").yRot += 0.1f * Mth.sin(t * 0.05f);
			}
			switch (s.act) {
				case ThornStag.CHARGE -> {
					float low = hump(s.time, 0, 14, 54, 66);
					neck.xRot += 0.75f * low;
					head.xRot += 0.55f * low;
					// Paws the ground.
					float paw = hump(s.time, 0, 5, 22, 27);
					part("right_front").xRot -= paw * (0.55f + 0.5f * Mth.sin(s.time * 0.8f));
					part("right_front_low").xRot += paw * 0.8f;
				}
				case ThornStag.THORNS, ThornStag.STAMP -> {
					float up = hump(s.time, 0, 11, 15, 20);
					rear(0.55f * up, 16);
					part("left_front").xRot -= 0.7f * up;
					part("right_front").xRot -= 0.9f * up;
					part("left_front_low").xRot += 1.2f * up;
					part("right_front_low").xRot += 1.3f * up;
					neck.xRot += 0.35f * hump(s.time, 18, 21, 30, 38);
				}
				case ThornStag.BLOOM -> {
					float up = hump(s.time, 0, 16, 38, 50);
					neck.xRot -= 0.35f * up;
					head.xRot -= 0.25f * up;
					head.zRot += 0.12f * up * Mth.sin(t * 0.25f);
				}
				default -> {
				}
			}
		}

		@Override
		void roar(float k, float t) {
			rear(0.5f * k, 16);
			part("left_front").xRot -= (0.8f + 0.25f * Mth.sin(t * 0.5f)) * k;
			part("right_front").xRot -= (0.8f - 0.25f * Mth.sin(t * 0.5f)) * k;
			part("left_front_low").xRot += k;
			part("right_front_low").xRot += k;
			part("jaw").xRot += 0.5f * k;
			part("head").xRot += 0.3f * k;
		}

		@Override
		void slump(float k, float t) {
			// Down on its front knees.
			part("body").y += 7 * k;
			part("body").xRot += 0.18f * k;
			for (String leg : new String[]{"left_front", "right_front"}) {
				part(leg).xRot -= 1.05f * k;
				part(leg + "_low").xRot += 1.9f * k;
			}
			for (String leg : new String[]{"left_back", "right_back"}) {
				part(leg).xRot -= 0.75f * k;
				part(leg + "_low").xRot += 0.9f * k;
			}
			part("neck").xRot += 0.6f * k;
			part("head").zRot += 0.25f * k + 0.05f * k * Mth.sin(t * 0.1f);
			part("jaw").xRot += 0.25f * k;
		}
	}

	static final class Giant extends BossModel {
		Giant() {
			super("cinder_giant");
		}

		private void arms(float x, float z) {
			part("left_arm").xRot += x;
			part("right_arm").xRot += x;
			part("left_arm").zRot -= z;
			part("right_arm").zRot += z;
		}

		@Override
		void move(BossState s, float t) {
			ModelPart body = part("body"), chest = part("chest"), head = part("head");
			float a = s.walkAnimationPos * 0.4f, k = s.walkAnimationSpeed;
			part("left_leg").xRot += Mth.cos(a) * k * 0.7f;
			part("right_leg").xRot -= Mth.cos(a) * k * 0.7f;
			part("left_leg_low").xRot += Math.max(0, -Mth.sin(a)) * k * 0.7f;
			part("right_leg_low").xRot += Math.max(0, Mth.sin(a)) * k * 0.7f;
			part("left_arm").xRot -= Mth.cos(a) * k * 0.5f;
			part("right_arm").xRot += Mth.cos(a) * k * 0.5f;
			body.zRot += 0.06f * Mth.cos(a) * k;
			look(head, s, 0.7f);
			float breath = Mth.sin(t * 0.05f);
			chest.xRot += 0.05f + 0.02f * breath;
			chest.y += 0.4f * breath;
			arms(-0.05f, 0.08f + 0.03f * breath);
			part("left_fist").xRot -= 0.2f;
			part("right_fist").xRot -= 0.2f;
			switch (s.act) {
				case CinderGiant.SLAM -> {
					float up = ease(s.time, 0, 18), down = ease(s.time, 22, 26), back = 1 - ease(s.time, 36, 50);
					arms((-2.8f * up + 1.9f * down) * back, -0.15f * up * back);
					chest.xRot += (-0.3f * up + 1.0f * down) * back;
					head.xRot -= 0.5f * down * back;
				}
				case CinderGiant.EMBERS -> {
					float down = hump(s.time, 0, 12, 60, 78);
					chest.xRot += 0.6f * down + 0.05f * down * Mth.sin(t * 1.9f);
					arms(-0.7f * down, 0.35f * down);
					head.xRot -= 0.3f * down;
				}
				case CinderGiant.HEAT -> {
					float in = hump(s.time, 0, 20, 62, 70), out = hump(s.time, 68, 72, 84, 92);
					chest.xRot += 0.35f * in - 0.45f * out;
					arms(-1.0f * in - 0.4f * out, -0.55f * in + 1.35f * out);
					head.xRot += 0.35f * in - 0.6f * out;
					chest.x += in * 0.5f * Mth.sin(t * 2.3f);
				}
				case CinderGiant.SWEEP -> {
					float back = hump(s.time, 0, 14, 16, 21), over = hump(s.time, 16, 22, 25, 34);
					chest.yRot += 0.8f * back - 0.9f * over;
					part("right_arm").xRot -= 1.4f * Math.max(back, over);
					part("right_arm").zRot += 0.9f * back;
					if (s.stage > 0) {
						float again = hump(s.time, 27, 34, 35, 39), then = hump(s.time, 35, 40, 43, 54);
						chest.yRot += -0.8f * again + 0.9f * then;
						part("left_arm").xRot -= 1.4f * Math.max(again, then);
						part("left_arm").zRot -= 0.9f * again;
					}
				}
				default -> {
				}
			}
		}

		@Override
		void roar(float k, float t) {
			part("chest").xRot -= 0.35f * k;
			part("head").xRot -= 0.3f * k;
			part("jaw").xRot += 0.6f * k;
			part("jaw").y += 2 * k;
			arms(-0.4f * k, (0.9f + 0.05f * Mth.sin(t * 1.5f)) * k);
		}

		@Override
		void slump(float k, float t) {
			part("body").y += 11 * k;
			part("left_leg").xRot -= 1.4f * k;
			part("left_leg_low").xRot += 1.5f * k;
			part("right_leg").xRot += 0.2f * k;
			part("right_leg_low").xRot += 1.25f * k;
			part("chest").xRot += 0.55f * k;
			part("head").xRot += 0.4f * k + 0.05f * k * Mth.sin(t * 0.12f);
			arms(-0.75f * k, 0.12f * k);
		}
	}

	static final class Reaper extends BossModel {
		Reaper() {
			super("hollow_reaper");
		}

		@Override
		void move(BossState s, float t) {
			ModelPart body = part("body"), left = part("left_arm"), right = part("right_arm"), head = part("head");
			look(head, s, 0.7f);
			float lean = Math.min(0.45f, s.walkAnimationSpeed * 0.5f);
			body.xRot += lean + 0.02f * Mth.sin(t * 0.07f);
			head.xRot -= lean;
			part("cloak").xRot += 0.08f * Mth.sin(t * 0.09f) + lean;
			part("cloak_mid").xRot += 0.1f * Mth.sin(t * 0.09f - 0.8f) + lean * 0.6f;
			for (int side = -1; side <= 1; side += 2) {
				String n = side > 0 ? "left" : "right";
				part(n + "_cloak").zRot -= side * (0.05f + 0.06f * Mth.sin(t * 0.08f + side));
				part(n + "_cloak").xRot += lean * 0.7f;
				part(n + "_front").xRot += 0.06f * Mth.sin(t * 0.1f + side) + lean * 0.8f;
			}
			for (int i = 0; i < 5; i++) {
				part("root_" + i).xRot += 0.12f * Mth.sin(t * 0.09f + i * 1.3f) + lean * 0.8f;
				part("root_" + i).zRot += 0.08f * Mth.sin(t * 0.07f + i);
				part("root_" + i + "_low").xRot += 0.2f * Mth.sin(t * 0.09f + i * 1.3f - 0.9f);
			}
			left.xRot += 0.06f * Mth.sin(t * 0.06f);
			right.xRot += 0.04f * Mth.sin(t * 0.06f + 1);
			switch (s.act) {
				case HollowReaper.SCYTHE -> {
					float turn = s.time % 22;
					cut(hump(turn, 0, 12, 14, 18), hump(turn, 14, 18, 19, 22), (int) (s.time / 22) % 2 == 0 ? 1 : -1);
				}
				case HollowReaper.FOG -> cut(ease(s.time, 40, 85) * (1 - ease(s.time, 102, 106)), hump(s.time, 102, 106, 109, 117), 1);
				case HollowReaper.CROWS -> {
					float up = hump(s.time, 0, 11, 46, 60);
					left.xRot -= 2.0f * up;
					left.zRot -= 0.5f * up;
					part("left_hand").xRot += 0.9f * up;
					head.xRot -= 0.3f * up;
				}
				case HollowReaper.HARVEST -> {
					float up = hump(s.time, 0, 20, 54, 60), spin = ease(s.time, 56, 68);
					right.xRot -= 1.6f * up;
					left.xRot -= 1.5f * up;
					left.yRot += 0.5f * up;
					body.yRot -= Mth.TWO_PI * spin;
					right.xRot -= 0.8f * hump(s.time, 54, 58, 66, 76);
					body.y -= 4 * up;
				}
				default -> {
				}
			}
		}

		/** Swings the scythe out to a side and through. */
		private void cut(float back, float through, int side) {
			ModelPart body = part("body"), right = part("right_arm"), left = part("left_arm"), scythe = part("scythe");
			body.yRot += side * (0.75f * back - 0.9f * through);
			body.xRot += 0.25f * through;
			right.xRot -= 0.9f * back + 0.7f * through;
			right.zRot += 0.5f * back * side;
			left.xRot -= 0.7f * Math.max(back, through);
			left.yRot -= 0.6f * Math.max(back, through);
			scythe.xRot += 0.6f * through + 0.3f * back;
			scythe.zRot += side * (0.9f * back - 1.0f * through);
			part("head").yRot -= side * (0.6f * back - 0.7f * through);
		}

		@Override
		void roar(float k, float t) {
			part("left_arm").xRot -= 1.2f * k;
			part("left_arm").zRot -= 0.9f * k;
			part("right_arm").xRot -= 1.0f * k;
			part("right_arm").zRot += 0.9f * k;
			part("head").xRot -= 0.5f * k;
			part("head").zRot += 0.06f * k * Mth.sin(t * 1.7f);
			part("body").xRot -= 0.15f * k;
		}

		@Override
		void slump(float k, float t) {
			part("body").y += 9 * k;
			part("body").xRot += 0.45f * k;
			part("neck").xRot += 0.3f * k;
			part("head").xRot += 0.3f * k + 0.06f * k * Mth.sin(t * 0.13f);
			part("left_arm").xRot += 0.1f * k;
			part("right_arm").xRot -= 0.3f * k;
			for (int i = 0; i < 5; i++) {
				part("root_" + i).xRot += 0.5f * k;
			}
		}
	}

	static final class Matriarch extends BossModel {
		Matriarch() {
			super("frost_matriarch");
		}

		@Override
		void move(BossState s, float t) {
			ModelPart head = part("head");
			trot(s, 0.32f, 0.55f);
			look(head, s, 0.4f);
			float breath = Mth.sin(t * 0.045f);
			part("body").y += 0.3f * breath;
			head.xRot += 0.03f * breath;
			part("tail").zRot += 0.25f * Mth.sin(t * 0.09f);
			for (int i = 0; i < 6; i++) {
				part("trunk_" + i).xRot += 0.07f * Mth.sin(t * 0.07f - i * 0.6f);
				part("trunk_" + i).zRot += 0.05f * Mth.sin(t * 0.05f - i * 0.5f);
			}
			for (int side = -1; side <= 1; side += 2) {
				String n = side > 0 ? "left" : "right";
				part(n + "_ear").yRot -= side * (0.12f + 0.14f * Mth.sin(t * 0.08f));
				part(n + "_coat").zRot -= side * 0.05f * (1 + Mth.sin(t * 0.07f + side)) * (0.5f + s.walkAnimationSpeed);
				part(n + "_coat_top").zRot -= side * 0.03f * (1 + Mth.sin(t * 0.07f + side));
			}
			switch (s.act) {
				case FrostMatriarch.STOMP -> {
					float turn = s.time % 32;
					up(hump(turn, 2, 19, 21, 26));
				}
				case FrostMatriarch.TUSKS -> {
					float down = hump(s.time, 0, 18, 24, 28), lift = hump(s.time, 24, 29, 32, 44);
					toss(down, lift);
					if (s.stage > 1) {
						toss(hump(s.time, 34, 44, 46, 50), hump(s.time, 46, 51, 54, 66));
					}
				}
				case FrostMatriarch.ICICLES -> trumpet(hump(s.time, 0, 12, 52, 72));
				case FrostMatriarch.BLIZZARD -> {
					float k = hump(s.time, 0, 20, 195, 215);
					trumpet(k);
					head.yRot += 0.25f * k * Mth.sin(t * 0.06f);
				}
				default -> {
				}
			}
		}

		private void toss(float down, float lift) {
			part("head").xRot += 0.5f * down - 0.75f * lift;
			part("body").xRot += 0.08f * down - 0.06f * lift;
			curl(0.25f * down + 0.1f * lift);
		}

		private void curl(float k) {
			for (int i = 0; i < 6; i++) {
				part("trunk_" + i).xRot -= k * (0.6f + 0.25f * i);
			}
		}

		private void trumpet(float k) {
			part("head").xRot -= 0.35f * k;
			part("jaw").xRot += 0.35f * k;
			curl(0.42f * k);
		}

		private void up(float k) {
			rear(0.5f * k, 18);
			part("left_front").xRot -= 0.6f * k;
			part("right_front").xRot -= 0.8f * k;
			part("left_front_low").xRot += 0.9f * k;
			part("right_front_low").xRot += 1.1f * k;
			curl(0.3f * k);
		}

		@Override
		void roar(float k, float t) {
			up(0.8f * k);
			part("jaw").xRot += 0.4f * k;
			for (int side = -1; side <= 1; side += 2) {
				part(side > 0 ? "left_ear" : "right_ear").yRot -= side * 0.5f * k * (1 + 0.3f * Mth.sin(t * 0.8f));
			}
		}

		@Override
		void slump(float k, float t) {
			part("body").y += 11 * k;
			for (String leg : new String[]{"left_front", "right_front", "left_back", "right_back"}) {
				part(leg).xRot += (leg.endsWith("front") ? -1.1f : 1.0f) * k;
				part(leg + "_low").xRot += (leg.endsWith("front") ? 1.2f : 0.3f) * k;
				part(leg).y -= 4 * k;
			}
			part("head").xRot += 0.3f * k + 0.03f * k * Mth.sin(t * 0.1f);
			curl(0.16f * k);
		}
	}
}
