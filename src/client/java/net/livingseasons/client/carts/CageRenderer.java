package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.carts.Cage;
import net.livingseasons.carts.Cart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** Draws cages, and the ropes to the dragon that carries one. */
public class CageRenderer extends EntityRenderer<Cage, CageRenderState> {
	private static final double FAR = 40 * 40;

	public CageRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.8f;
	}

	@Override
	public CageRenderState createRenderState() {
		return new CageRenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(Cage cage, float partial) {
		return super.getBoundingBoxForCulling(cage, partial).inflate(1.5, cage.isHung() ? 6 : 0.5, 1.5);
	}

	@Override
	public void extractRenderState(Cage cage, CageRenderState state, float partial) {
		super.extractRenderState(cage, state, partial);
		state.wood = CartRenderer.sprite("spruce_planks");
		state.iron = CartRenderer.sprite("iron_block");
		state.hay = CartRenderer.sprite("hay_block_top");
		state.rope = CartRenderer.sprite("white_wool");
		state.width = cage.getBbWidth();
		state.height = cage.getBbHeight();
		state.depth = cage.depth();
		state.yaw = cage.getYRot(partial);
		Entity on = cage.getVehicle();
		state.pitch = on instanceof Cart cart ? Mth.lerp(partial, cart.pitchO, cart.pitch) : 0;
		state.knot = cage.isHung() ? on.getPosition(partial).add(0, Cage.knot(on), 0).subtract(cage.getPosition(partial)).yRot(state.yaw * Mth.DEG_TO_RAD) : null;
		state.hurtTime = cage.getHurtTime() - partial;
		state.hurtDir = cage.getHurtDir();
		state.damage = Math.max(cage.getDamage() - partial, 0);
		state.far = state.distanceToCameraSq > FAR;
	}

	@Override
	public void submit(CageRenderState state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		stack.rotateDegrees(Axis.YP, -state.yaw);
		stack.rotateDegrees(Axis.XP, -state.pitch);
		if (state.hurtTime > 0) {
			stack.rotateDegrees(Axis.ZP, Mth.sin(state.hurtTime) * state.hurtTime * state.damage / 60f * state.hurtDir);
		}
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), (pose, buffer) -> new CageShape(state, pose, buffer).cage());
		stack.popPose();
		super.submit(state, stack, out, camera);
	}
}
