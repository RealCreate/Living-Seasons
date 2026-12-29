package net.livingseasons.client.backpack;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.livingseasons.LivingSeasons;
import net.livingseasons.backpack.PackLook;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.client.dragon.DragonModel;
import net.livingseasons.client.dragonarmor.EssenceLook;
import net.livingseasons.client.dragonarmor.PackLights;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/** Draws the backpack that a player wears: over their armor, and between their wings. */
final class PackLayer<M extends HumanoidModel<HumanoidRenderState>> extends RenderLayer<HumanoidRenderState, M> {
	static final RenderStateDataKey<PackLook> LOOK = RenderStateDataKey.create(() -> "Living Seasons backpack");
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("backpack"), "main");
	private static final Identifier PLAIN = LivingSeasons.id("textures/entity/backpack/backpack.png");
	private static final Identifier CLOTH = LivingSeasons.id("textures/entity/backpack/backpack_cloth.png");
	private static final Identifier GLOW = LivingSeasons.id("textures/entity/backpack/backpack_glow.png");
	/** The texture of the light on dragon armor. */
	private static final Identifier LIGHT = LivingSeasons.id("textures/entity/dragon_armor_glow.png");

	private final Model model;

	PackLayer(RenderLayerParent<HumanoidRenderState, M> parent, EntityRendererProvider.Context context) {
		super(parent);
		model = new Model(context.bakeLayer(LAYER));
	}

	static LayerDefinition create() {
		return DragonModel.create("backpack", 128, 192);
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector out, int light, HumanoidRenderState state, float yRot, float xRot) {
		PackLook look = state.getDataOrDefault(LOOK, null);
		if (look == null || state.isInvisible) {
			return;
		}
		stack.pushPose();
		getParentModel().body.translateAndRotate(stack);
		if (!state.chestEquipment.isEmpty()) {
			// On top of the armor, and further out over scales.
			DragonGear gear = DragonGear.of(state.chestEquipment);
			stack.translate(0, 0, (gear.scales() > 0 ? 1.7f : 1.05f) / 16);
		}
		int overlay = OverlayTexture.NO_OVERLAY;
		out.order(1).submitModel(model, state, stack, RenderTypes.entityCutout(PLAIN), light, overlay, -1, null, state.outlineColor);
		out.order(1).submitModel(model, state, stack, RenderTypes.entityCutout(CLOTH), light, overlay, 0xff000000 | look.cloth(), null, state.outlineColor);
		if (look.tier() != PackTier.TRAVELER && look.tier() != PackTier.ROYAL) {
			int color = look.tier() == PackTier.ELDER ? EssenceLook.elder(0) : -1;
			out.order(2).submitModel(model, state, stack, RenderTypes.entityTranslucentEmissive(GLOW), LightCoordsUtil.FULL_BRIGHT, overlay, color, null, state.outlineColor);
		}
		if (look.tier().scaled()) {
			out.order(3).submitCustomGeometry(stack, RenderTypes.eyes(LIGHT), (pose, buffer) -> PackLights.draw(look, pose, buffer, LightCoordsUtil.FULL_BRIGHT, overlay));
		}
		stack.popPose();
	}

	/** All six, of which one shows. It bounces with every step. */
	private static final class Model extends EntityModel<HumanoidRenderState> {
		private final Map<PackTier, ModelPart> tiers = new EnumMap<>(PackTier.class);
		private final ModelPart pack, lamp;

		Model(ModelPart root) {
			super(root);
			pack = root.getChild("pack");
			for (PackTier tier : PackTier.values()) {
				tiers.put(tier, pack.getChild(tier.id));
			}
			lamp = tiers.get(PackTier.IRONBOUND).getChild("ironbound_lamp");
		}

		@Override
		public void setupAnim(HumanoidRenderState state) {
			super.setupAnim(state);
			PackLook look = state.getDataOrDefault(LOOK, null);
			tiers.forEach((tier, part) -> part.visible = look != null && look.tier() == tier);
			float walk = Math.min(1, state.walkAnimationSpeed), step = Mth.sin(state.walkAnimationPos * 1.3324f);
			pack.y += 0.18f * walk * step;
			pack.xRot += 0.012f * walk * (1 + step);
			lamp.xRot += 0.35f * walk * Mth.sin(state.walkAnimationPos * 0.6662f) + 0.04f * Mth.sin(state.ageInTicks * 0.07f);
			lamp.zRot += 0.12f * walk * step;
		}
	}
}
