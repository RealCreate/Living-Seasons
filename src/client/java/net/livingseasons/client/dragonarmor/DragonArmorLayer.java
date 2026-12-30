package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Draws scales over the armor that someone wears, and their wings. */
final class DragonArmorLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	static final RenderStateDataKey<WingMotion.Pose> WINGS = RenderStateDataKey.create(() -> "Living Seasons dragon wings");
	private static final Identifier SKIN = LivingSeasons.id("textures/entity/dragon_armor.png");
	private static final Identifier GLOW = LivingSeasons.id("textures/entity/dragon_armor_glow.png");
	private static final Identifier FLAMES = LivingSeasons.id("textures/entity/dragon_flames.png");
	private static final int BRIGHT = 0xF000F0;

	DragonArmorLayer(RenderLayerParent<S, M> renderer) {
		super(renderer);
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector out, int light, S state, float yRot, float xRot) {
		if (state.isInvisible) {
			return;
		}
		M model = getParentModel();
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
		part(stack, out, light, overlay, state.headEquipment, model.head, ArmorShape.Part.HEAD, 1);
		part(stack, out, light, overlay, state.chestEquipment, model.body, ArmorShape.Part.BODY, 1);
		part(stack, out, light, overlay, state.chestEquipment, model.leftArm, ArmorShape.Part.ARM, 1);
		part(stack, out, light, overlay, state.chestEquipment, model.rightArm, ArmorShape.Part.ARM, -1);
		part(stack, out, light, overlay, state.legsEquipment, model.leftLeg, ArmorShape.Part.LEG, 1);
		part(stack, out, light, overlay, state.legsEquipment, model.rightLeg, ArmorShape.Part.LEG, -1);
		part(stack, out, light, overlay, state.feetEquipment, model.leftLeg, ArmorShape.Part.FOOT, 1);
		part(stack, out, light, overlay, state.feetEquipment, model.rightLeg, ArmorShape.Part.FOOT, -1);

		DragonGear chest = DragonGear.of(state.chestEquipment);
		if (chest.wings()) {
			boolean elder = DragonEssence.of(state.chestEquipment).elder();
			WingMotion.Pose move = state.getDataOrDefault(WINGS, WingMotion.Pose.STILL);
			stack.pushPose();
			model.body.translateAndRotate(stack);
			out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(SKIN), (pose, buffer) -> WingShape.draw(move, chest.shards(), elder, false, pose, buffer, light, overlay));
			out.order(1).submitCustomGeometry(stack, RenderTypes.eyes(GLOW), (pose, buffer) -> WingShape.draw(move, chest.shards(), elder, true, pose, buffer, BRIGHT, overlay));
			stack.popPose();
		}
	}

	static void flames(HumanoidModel<?> model, DragonEssence essence, PoseStack stack, SubmitNodeCollector out, int overlay) {
		flame(model.head, ArmorShape.Part.HEAD, 1, essence, stack, out, overlay);
		flame(model.body, ArmorShape.Part.BODY, 1, essence, stack, out, overlay);
		flame(model.leftArm, ArmorShape.Part.ARM, 1, essence, stack, out, overlay);
		flame(model.rightArm, ArmorShape.Part.ARM, -1, essence, stack, out, overlay);
		flame(model.leftLeg, ArmorShape.Part.LEG, 1, essence, stack, out, overlay);
		flame(model.rightLeg, ArmorShape.Part.LEG, -1, essence, stack, out, overlay);
	}

	private static void flame(ModelPart bone, ArmorShape.Part part, int side, DragonEssence essence, PoseStack stack, SubmitNodeCollector out, int overlay) {
		stack.pushPose();
		bone.translateAndRotate(stack);
		out.order(2).submitCustomGeometry(stack, RenderTypes.eyes(FLAMES), (pose, buffer) -> ArmorFlames.draw(part, side, essence, pose, buffer, BRIGHT, overlay));
		stack.popPose();
	}

	private static void part(PoseStack stack, SubmitNodeCollector out, int light, int overlay, ItemStack armor, ModelPart bone, ArmorShape.Part part, int side) {
		int level = DragonGear.of(armor).scales();
		if (level == 0 || !bone.visible) {
			return;
		}
		DragonEssence essence = DragonEssence.of(armor);
		stack.pushPose();
		bone.translateAndRotate(stack);
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(SKIN), (pose, buffer) -> ArmorShape.draw(part, side, level, essence, false, pose, buffer, light, overlay));
		if (level >= DragonGear.MAX) {
			out.order(1).submitCustomGeometry(stack, RenderTypes.eyes(GLOW), (pose, buffer) -> ArmorShape.draw(part, side, level, essence, true, pose, buffer, BRIGHT, overlay));
		}
		if (!essence.isEmpty()) {
			out.order(2).submitCustomGeometry(stack, RenderTypes.eyes(FLAMES), (pose, buffer) -> ArmorFlames.draw(part, side, essence, pose, buffer, BRIGHT, overlay));
		}
		stack.popPose();
	}
}
