package net.livingseasons.client.wild;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.end.CreatureShape;
import net.livingseasons.wild.StorkNest;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;

/** A bowl of branches on a roof. */
final class StorkNestRenderer extends EntityRenderer<StorkNest, EntityRenderState> {
	private static final Identifier SKIN = LivingSeasons.id("textures/entity/wild/stork_nest.png");
	private final Model.Simple model = new Model.Simple(CreatureShape.read("wild_stork_nest").root, RenderTypes::entityCutout);

	StorkNestRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0;
	}

	@Override
	public EntityRenderState createRenderState() {
		return new EntityRenderState();
	}

	@Override
	public void submit(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.scale(-1, -1, 1);
		pose.translate(0, -1.501f, 0);
		collector.submitModel(model, Unit.INSTANCE, pose, model.renderType(SKIN), state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
