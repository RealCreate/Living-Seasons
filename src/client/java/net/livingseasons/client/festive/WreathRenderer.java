package net.livingseasons.client.festive;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.festive.Wreath;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** Draws a wreath with the model of its item. */
public class WreathRenderer extends EntityRenderer<Wreath, WreathRenderer.State> {
	public static class State extends EntityRenderState {
		final ItemStackRenderState item = new ItemStackRenderState();
		Vec3 at = Vec3.ZERO;
		float yaw;
	}

	private final ItemModelResolver models;

	public WreathRenderer(EntityRendererProvider.Context context) {
		super(context);
		models = context.getItemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Wreath wreath, State state, float partial) {
		super.extractRenderState(wreath, state, partial);
		models.updateForNonLiving(state.item, wreath.getPickResult(), ItemDisplayContext.NONE, wreath);
		Vec3 out = wreath.facing().getUnitVec3();
		Vec3 spot = wreath.spot();
		state.at = spot.add(out.scale(0.09)).subtract(wreath.position());
		state.yaw = -wreath.facing().toYRot();
		// The light in front of it. The block it hangs on is dark inside.
		state.lightCoords = LightCoordsUtil.getLightCoords(wreath.level(), BlockPos.containing(spot.add(out.scale(0.3))));
	}

	@Override
	public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		stack.translate(state.at.x, state.at.y, state.at.z);
		stack.rotateDegrees(Axis.YP, state.yaw);
		stack.scale(0.88f, 0.88f, 0.88f);
		state.item.submit(stack, out, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		stack.popPose();
		super.submit(state, stack, out, camera);
	}
}
