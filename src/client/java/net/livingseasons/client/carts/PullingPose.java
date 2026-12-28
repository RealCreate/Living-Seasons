package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.Gait;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.Llama;

/** Lets animals walk, lean and nod while they pull a cart. The game itself keeps the legs of everyone who rides something still. */
public final class PullingPose {
	private static final RenderStateDataKey<Gait.Pose> KEY = RenderStateDataKey.create(() -> "livingseasons pulling pose");

	private PullingPose() {
	}

	public static void extract(LivingEntity entity, LivingEntityRenderState state, float partial) {
		if (!(entity.getVehicle() instanceof Cart cart) || !Cart.isPulling(entity) || !entity.isAlive() || !(cart.gait(entity) instanceof Gait gait)) {
			return;
		}
		Gait.Pose pose = gait.pose(partial, state.ageInTicks, Mth.lerp(partial, cart.steerO, cart.steer));
		boolean llama = entity instanceof Llama;
		state.setData(KEY, pose);
		state.walkAnimationPos = pose.walk();
		// The legs of a llama swing nearly twice as far.
		state.walkAnimationSpeed = pose.stride() * (llama ? 0.6f : 1);
		state.xRot = state.xRot * (1 - pose.moving() * 0.7f) + pose.neck() * (llama ? 0.6f : 1);
		state.yRot = Mth.lerp(pose.moving(), state.yRot, pose.look());
	}

	/** After the animal was turned to where it looks, before its model is drawn: z points backwards. */
	public static void apply(LivingEntityRenderState state, PoseStack stack) {
		Gait.Pose pose = state.getData(KEY);
		if (pose == null) {
			return;
		}
		stack.translate(-pose.x(), pose.y(), -pose.z());
		stack.rotateDegrees(Axis.YP, -pose.yaw());
		stack.rotateDegrees(Axis.XP, pose.pitch());
		stack.rotateDegrees(Axis.ZP, pose.roll());
	}
}
