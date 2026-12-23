package net.livingseasons.client.end;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** How each creature of the End moves. */
abstract class CreatureModel extends EntityModel<CreatureState> {
	private final CreatureShape shape;

	private CreatureModel(CreatureShape shape) {
		super(shape.root);
		this.shape = shape;
	}

	ModelPart part(String name) {
		return shape.part(name);
	}

	void look(ModelPart head, CreatureState state) {
		head.yRot = state.yRot * Mth.DEG_TO_RAD;
		head.xRot = state.xRot * Mth.DEG_TO_RAD;
	}

	/** Swings the legs, and the arms against them. */
	void walk(CreatureState state, float arms, float legs) {
		float swing = Mth.cos(state.walkAnimationPos * 0.6662f) * state.walkAnimationSpeed;
		part("left_leg").xRot = -swing * legs;
		part("right_leg").xRot = swing * legs;
		part("left_arm").xRot = swing * arms;
		part("right_arm").xRot = -swing * arms;
	}

	static final class SkyrayModel extends CreatureModel {
		SkyrayModel() {
			super(CreatureShape.read("skyray"));
		}

		@Override
		public void setupAnim(CreatureState state) {
			super.setupAnim(state);
			float t = state.ageInTicks * 0.13f;
			part("body").xRot = state.xRot * Mth.DEG_TO_RAD;
			part("body").y += Mth.sin(t - 0.8f) * 0.8f;
			for (int s = -1; s <= 1; s += 2) {
				String side = s > 0 ? "left" : "right";
				part(side + "_wing").zRot = -s * 0.42f * Mth.sin(t);
				part(side + "_tip").zRot = -s * 0.5f * Mth.sin(t - 0.7f);
				part(side + "_fin").zRot = -s * 0.5f * Mth.sin(t - 1.4f);
			}
			for (int i = 0; i < 4; i++) {
				part("tail_" + i).xRot = 0.14f * Mth.sin(t - 0.8f * i);
				part("tail_" + i).yRot = 0.1f * Mth.sin(t * 0.6f - 0.7f * i);
			}
		}
	}

	static final class StalkerModel extends CreatureModel {
		StalkerModel() {
			super(CreatureShape.read("void_stalker"));
		}

		@Override
		public void setupAnim(CreatureState state) {
			super.setupAnim(state);
			look(part("head"), state);
			walk(state, 0.5f, 0.9f);
			float t = state.ageInTicks * 0.07f;
			part("body").xRot = 0.12f;
			part("cloak").xRot = 0.05f * Mth.sin(t) + 0.25f * state.walkAnimationSpeed;
			for (int s = -1; s <= 1; s += 2) {
				String side = s > 0 ? "left" : "right";
				ModelPart arm = part(side + "_arm");
				arm.zRot = -s * (0.12f + 0.05f * Mth.sin(t + s));
				part(side + "_hand").xRot = -0.35f - 0.08f * Mth.sin(t * 1.3f);
				if (state.angry) {
					arm.xRot = -1.35f + 0.1f * Mth.sin(t * 2 + s);
				}
				arm.xRot -= Mth.sin(state.swing * Mth.PI) * 1.1f;
			}
		}
	}

	static final class ShardlingModel extends CreatureModel {
		ShardlingModel() {
			super(CreatureShape.read("shardling"));
		}

		@Override
		public void setupAnim(CreatureState state) {
			super.setupAnim(state);
			float swing = Mth.cos(state.walkAnimationPos * 1.3f) * state.walkAnimationSpeed * 0.9f;
			part("front_left").xRot = part("back_right").xRot = swing;
			part("front_right").xRot = part("back_left").xRot = -swing;
			part("body").zRot = swing * 0.12f;
			part("body").y += Mth.sin(state.ageInTicks * 0.1f) * 0.3f;
			part("body").xRot = -0.5f * Mth.sin(state.swing * Mth.PI);
		}
	}

	static final class ColossusModel extends CreatureModel {
		ColossusModel() {
			super(CreatureShape.read("crystal_colossus"));
		}

		@Override
		public void setupAnim(CreatureState state) {
			super.setupAnim(state);
			look(part("head"), state);
			walk(state, 0.5f, 0.7f);
			float t = state.ageInTicks * 0.05f;
			ModelPart body = part("body"), left = part("left_arm"), right = part("right_arm");
			body.zRot = 0.05f * Mth.cos(state.walkAnimationPos * 0.6662f) * state.walkAnimationSpeed;
			left.zRot = -0.12f - 0.03f * Mth.sin(t);
			right.zRot = 0.12f + 0.03f * Mth.sin(t);
			float blow = Mth.sin(state.swing * Mth.PI) * 1.4f;
			left.xRot -= blow;
			right.xRot -= blow;
			switch (state.act) {
				case 1 -> {
					// Up slowly, then down at once.
					float up = Math.clamp(state.actTime / 16, 0, 1), down = Math.clamp((state.actTime - 19) / 3, 0, 1), back = Math.clamp((state.actTime - 28) / 12, 0, 1);
					float lift = (-2.7f * up + 2.1f * down) * (1 - back);
					left.xRot = right.xRot = lift;
					body.xRot = (-0.2f * up + 0.55f * down) * (1 - back);
				}
				case 2 -> {
					float down = Math.clamp(state.actTime / 10, 0, 1) * (1 - Math.clamp((state.actTime - 36) / 12, 0, 1));
					right.xRot = -1.3f * down;
					right.zRot = 0.12f - 0.4f * down;
					body.xRot = 0.25f * down;
				}
				case 3 -> {
					float up = Math.clamp(state.actTime / 10, 0, 1) * (1 - Math.clamp((state.actTime - 58) / 12, 0, 1));
					left.zRot = -0.12f - 2.3f * up;
					right.zRot = 0.12f + 2.3f * up;
					part("head").xRot -= 0.5f * up;
				}
				case 4 -> {
					// Kneels behind its arms.
					float down = Math.clamp(state.actTime / 12, 0, 1);
					left.xRot = right.xRot = -1.5f * down;
					left.yRot = 0.75f * down;
					right.yRot = -0.75f * down;
					body.xRot = 0.2f * down;
					part("head").xRot += 0.4f * down;
				}
				default -> {
				}
			}
			// The legs stay on the ground when the body bends.
			part("left_leg").xRot -= body.xRot;
			part("right_leg").xRot -= body.xRot;
		}
	}

	static final class EndlingModel extends CreatureModel {
		EndlingModel() {
			super(CreatureShape.read("endling"));
		}

		@Override
		public void setupAnim(CreatureState state) {
			super.setupAnim(state);
			look(part("head"), state);
			walk(state, 0.5f, 0.8f);
			float t = state.ageInTicks * 0.06f;
			part("skirt").xRot = 0.12f * state.walkAnimationSpeed;
			// Hands folded while it stands.
			float fold = 1 - Math.min(1, state.walkAnimationSpeed * 3);
			for (int s = -1; s <= 1; s += 2) {
				String side = s > 0 ? "left" : "right";
				ModelPart arm = part(side + "_arm");
				arm.xRot -= fold * (0.75f + 0.03f * Mth.sin(t));
				arm.yRot = s * fold * 0.55f;
				part(side + "_crest").zRot += s * 0.06f * Mth.sin(t * 1.7f);
			}
		}
	}
}
