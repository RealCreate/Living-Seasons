package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.Gait;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.animal.equine.AbstractEquineModel;
import net.minecraft.client.model.animal.llama.LlamaModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * An animal in front of a cart, as its harness needs it. The places come from the model that is about to be drawn, in the
 * pose that it is drawn in, so straps lie on the coat and reins end at the mouth whatever the animal does.
 *
 * @param trunk where its body is: x to its left, y up from the ground and z ahead, in blocks of its own size
 * @param head  the same for its head, from where the neck begins. Null if this animal has none that we know
 * @param lean  how hard it pulls, see {@link Gait#lean}
 */
record Harnessed(Build build, Matrix4f trunk, @Nullable Matrix4f head, boolean saddled, float lean, float stride) {
	/** The measures of a body, in blocks of its own size: half its width, its belly, its back, its chest, its rump, and the corner of its mouth. */
	record Build(float half, float low, float high, float front, float back, float mouthX, float mouthY, float mouthZ) {
	}

	private static final Build HORSE = new Build(5 / 16f, 11 / 16f, 21 / 16f, 12 / 16f, -10 / 16f, 2.3f / 16, 7.4f / 16, 4.6f / 16);
	private static final Build LLAMA = new Build(6 / 16f, 12 / 16f, 22 / 16f, 8 / 16f, -10 / 16f, 2.3f / 16, 11.5f / 16, 8.2f / 16);

	/** The place of a point of its body, on the cart. */
	Vector3f onTrunk(float x, float y, float z) {
		return trunk.transformPosition(x, y, z, new Vector3f());
	}

	Vector3f mouth(int side) {
		return head == null ? onTrunk(side * 0.15f, build.high, build.front) : head.transformPosition(side * build.mouthX, build.mouthY, build.mouthZ, new Vector3f());
	}

	/** @param from where the cart is drawn, and {@code yaw} where it looks */
	static Harnessed of(Cart cart, Mob mob, Vec3 from, float yaw, float partial) {
		PoseStack stack = new PoseStack();
		stack.rotateDegrees(Axis.YP, yaw);
		stack.translate(mob.getPosition(partial).subtract(from));
		Gait gait = cart.gait(mob);
		float lean = gait == null ? 0 : gait.lean(partial);
		boolean saddled = !mob.getItemBySlot(EquipmentSlot.SADDLE).isEmpty();
		if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob) instanceof LivingEntityRenderer<?, ?, ?> renderer) {
			Harnessed out = of(renderer, mob, stack, saddled, lean, partial);
			if (out != null) {
				return out;
			}
		}
		// An animal of another mod, with a model that we know nothing about.
		stack.rotateDegrees(Axis.YP, -mob.getPreciseBodyRotation(partial));
		float size = mob.getBbHeight() / 1.6f;
		stack.scale(size, size, size);
		return new Harnessed(HORSE, new Matrix4f(stack.last().pose()), null, saddled, lean, 0);
	}

	@SuppressWarnings("unchecked")
	private static <S extends LivingEntityRenderState> @Nullable Harnessed of(LivingEntityRenderer<?, S, ?> any, Mob mob, PoseStack stack, boolean saddled, float lean, float partial) {
		LivingEntityRenderer<Mob, S, EntityModel<S>> renderer = (LivingEntityRenderer<Mob, S, EntityModel<S>>) any;
		EntityModel<S> model = renderer.getModel();
		boolean llama = model instanceof LlamaModel;
		if (!llama && !(model instanceof AbstractEquineModel<?>)) {
			return null;
		}
		S state = renderer.createRenderState(mob, partial);
		model.setupAnim(state);
		// The way of LivingEntityRenderer.submit.
		stack.scale(state.scale, state.scale, state.scale);
		stack.rotateDegrees(Axis.YP, 180 - state.bodyRot);
		PullingPose.apply(state, stack);
		stack.scale(-1, -1, 1);
		stack.translate(0, -1.501f, 0);
		ModelPart root = model.root();
		root.translateAndRotate(stack);

		stack.pushPose();
		root.getChild(llama ? "head" : "head_parts").translateAndRotate(stack);
		Matrix4f head = upright(stack);
		stack.popPose();
		if (!llama) {
			// It may stand on its hind legs.
			ModelPart body = root.getChild("body");
			PartPose rest = body.getInitialPose();
			body.translateAndRotate(stack);
			stack.translate(-rest.x() / 16, -rest.y() / 16, -rest.z() / 16);
		}
		stack.translate(0, 1.5f, 0);
		return new Harnessed(llama ? LLAMA : HORSE, upright(stack), head, saddled, lean, state.walkAnimationSpeed);
	}

	/** In a model y points down and z backwards. */
	private static Matrix4f upright(PoseStack stack) {
		return new Matrix4f(stack.last().pose()).rotateX((float) Math.PI);
	}
}
