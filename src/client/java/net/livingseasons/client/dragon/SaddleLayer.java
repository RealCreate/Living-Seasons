package net.livingseasons.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Build;
import net.livingseasons.dragon.DragonSaddle;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/** The saddles that are made for dragons: the leather, the cloth in the color it was dyed in, and what glows on it. */
final class SaddleLayer extends RenderLayer<DragonRenderState, DragonModel> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("dragon_saddle"), "main");
	private static final Map<DragonSaddle.Look, Identifier> PLAIN = textures(""), CLOTH = textures("_cloth"), GLOW = textures("_glow");

	private final Model model;

	SaddleLayer(RenderLayerParent<DragonRenderState, DragonModel> parent, EntityRendererProvider.Context context) {
		super(parent);
		model = new Model(context.bakeLayer(LAYER));
	}

	private static Map<DragonSaddle.Look, Identifier> textures(String suffix) {
		Map<DragonSaddle.Look, Identifier> map = new EnumMap<>(DragonSaddle.Look.class);
		for (DragonSaddle.Look look : DragonSaddle.Look.values()) {
			map.put(look, LivingSeasons.id("textures/entity/dragon/saddle/" + look.id + suffix + ".png"));
		}
		return map;
	}

	static LayerDefinition create() {
		return DragonModel.create("saddle", 128, 128);
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector out, int light, DragonRenderState state, float yRot, float xRot) {
		DragonSaddle.Look look = state.look;
		if (look == null || state.isInvisible) {
			return;
		}
		stack.pushPose();
		getParentModel().toBody(stack);
		if (state.build != Build.HATCHED) {
			// It is made for the hatched ones, so it has to be fitted to others.
			stack.translate(0, Build.HATCHED.seatUp() - state.build.seatUp(), Build.HATCHED.seatBack() - state.build.seatBack());
			stack.scale(state.build.wide(), 1, 1);
		}
		int overlay = OverlayTexture.NO_OVERLAY;
		out.order(1).submitModel(model, state, stack, RenderTypes.entityCutout(PLAIN.get(look)), light, overlay, -1, null, state.outlineColor);
		out.order(1).submitModel(model, state, stack, RenderTypes.entityCutout(CLOTH.get(look)), light, overlay, 0xff000000 | state.cloth, null, state.outlineColor);
		if (look == DragonSaddle.Look.VOIDFORGED || look == DragonSaddle.Look.TRAVELER) {
			out.order(2).submitModel(model, state, stack, RenderTypes.entityTranslucentEmissive(GLOW.get(look)), LightCoordsUtil.FULL_BRIGHT, overlay, -1, null, state.outlineColor);
		}
		stack.popPose();
	}

	/** It hangs on the body of the dragon, and some of it swings. */
	private static final class Model extends EntityModel<DragonRenderState> {
		private final Map<DragonSaddle.Look, ModelPart> looks = new EnumMap<>(DragonSaddle.Look.class);
		private final ModelPart lamp, apronLeft, apronRight, dropLeft, dropRight, stirrupLeft, stirrupRight, bannerLeft, bannerRight;

		Model(ModelPart root) {
			super(root);
			ModelPart saddle = root.getChild("saddle");
			for (DragonSaddle.Look look : DragonSaddle.Look.values()) {
				looks.put(look, saddle.getChild("look_" + look.id));
			}
			lamp = looks.get(DragonSaddle.Look.TRAVELER).getChild("lamp");
			apronLeft = saddle.getChild("apron_left");
			apronRight = saddle.getChild("apron_right");
			dropLeft = saddle.getChild("drop_left");
			dropRight = saddle.getChild("drop_right");
			stirrupLeft = saddle.getChild("stirrup_left");
			stirrupRight = saddle.getChild("stirrup_right");
			bannerLeft = looks.get(DragonSaddle.Look.ROYAL).getChild("pole_left").getChild("banner_left");
			bannerRight = looks.get(DragonSaddle.Look.ROYAL).getChild("pole_right").getChild("banner_right");
		}

		@Override
		public void setupAnim(DragonRenderState s) {
			super.setupAnim(s);
			looks.forEach((look, part) -> part.visible = look == s.look);
			float time = s.ageInTicks, air = Mth.smoothstep(s.air), walk = s.gait * (1 - air);
			float step = Mth.sin(s.stride * 2 * Mth.TWO_PI);
			lamp.xRot += -s.pitch * Mth.DEG_TO_RAD * 0.7f + 0.1f * Mth.sin(time * 0.09f) + walk * 0.2f * step + air * 0.35f;
			lamp.zRot += -s.roll * Mth.DEG_TO_RAD * 0.7f;
			float flap = air * (0.12f + 0.06f * Mth.sin(time * 0.5f)) + walk * 0.05f * (1 + step) + 0.01f * Mth.sin(time * 0.07f);
			dropLeft.zRot -= flap;
			dropRight.zRot += flap;
			apronLeft.zRot -= flap * 0.6f;
			apronRight.zRot += flap * 0.6f;
			stirrupLeft.xRot += air * 0.35f + walk * 0.18f * step;
			stirrupRight.xRot += air * 0.35f - walk * 0.18f * step;
			float wind = 0.12f + 0.2f * air;
			bannerLeft.yRot += wind * Mth.sin(time * (0.13f + 0.25f * air));
			bannerRight.yRot += wind * Mth.sin(time * (0.13f + 0.25f * air) + 1.4f);
		}
	}
}
