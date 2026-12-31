package net.livingseasons.client.ships;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.carts.CartLook;
import net.livingseasons.client.carts.CartRenderer;
import net.livingseasons.ships.Ship;
import net.livingseasons.ships.ShipLook;
import net.livingseasons.ships.ShipTier;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Draws ships. */
public class ShipRenderer extends EntityRenderer<Ship, ShipRenderState> {
	private static final double FAR = 56 * 56;

	public ShipRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0;
	}

	@Override
	public ShipRenderState createRenderState() {
		return new ShipRenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(Ship ship, float partial) {
		ShipTier tier = ship.tier();
		double top = tier.masts.stream().mapToDouble(ShipTier.Mast::top).max().orElse(2);
		return super.getBoundingBoxForCulling(ship, partial).inflate(tier.length / 2 + 1.5, 1, tier.length / 2 + 1.5).expandTowards(0, top, 0);
	}

	@Override
	public void extractRenderState(Ship ship, ShipRenderState state, float partial) {
		super.extractRenderState(ship, state, partial);
		skins(state, ship.look());
		state.yaw = ship.getYRot(partial);
		state.pitch = Mth.lerp(partial, ship.pitchO, ship.pitch);
		state.roll = Mth.lerp(partial, ship.rollO, ship.roll);
		state.lift = (float) Mth.lerp(partial, ship.liftO, ship.lift);
		state.gone = Mth.lerp(partial, ship.goneO, ship.gone);
		state.rowed = Math.abs(ship.gone - ship.goneO) > 0.02;
		state.sails = Mth.lerp(partial, ship.sailsO, ship.sails);
		state.down = Mth.lerp(partial, ship.downO, ship.down);
		state.load = ship.load();
		state.carrying = !ship.cargo().isEmpty();
		state.hurtTime = ship.getHurtTime() - partial;
		state.hurtDir = ship.getHurtDir();
		state.damage = Math.max(ship.getDamage() - partial, 0);
		state.far = state.distanceToCameraSq > FAR;
	}

	/** Finds the textures for a look. Also used for the picture in the book. */
	static void skins(ShipRenderState state, ShipLook look) {
		state.look = look;
		state.wood = CartRenderer.sprite(look.wood());
		state.metal = CartRenderer.metal(look.metal());
		state.iron = CartRenderer.metal(CartLook.Metal.NETHERITE);
		state.sail = CartRenderer.sprite(Blocks.WOOL.pick(look.sail()));
		state.stripes = CartRenderer.sprite(Blocks.WOOL.pick(look.stripes()));
		state.rope = CartRenderer.sprite("white_wool");
		state.lamp = CartRenderer.sprite(look.lamp() == CartLook.Lamp.SOUL ? "soul_lantern" : "lantern");
		state.barrelSide = CartRenderer.sprite("barrel_side");
		state.barrelTop = CartRenderer.sprite("barrel_top");
		state.hay = CartRenderer.sprite("hay_block_side");
		state.hayTop = CartRenderer.sprite("hay_block_top");
	}

	@Override
	public void submit(ShipRenderState state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		stack.translate(0, state.lift, 0);
		stack.rotateDegrees(Axis.YP, -state.yaw);
		stack.rotateDegrees(Axis.XP, -state.pitch);
		stack.rotateDegrees(Axis.ZP, state.roll);
		if (state.hurtTime > 0) {
			stack.rotateDegrees(Axis.ZP, Mth.sin(state.hurtTime) * state.hurtTime * state.damage / 90f * state.hurtDir);
		}
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), (pose, buffer) -> ShipShape.draw(state, pose, buffer));
		stack.popPose();
		super.submit(state, stack, out, camera);
	}
}
