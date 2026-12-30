package net.livingseasons.client.carts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Draws carts, and the rope between a cart and the one it follows. */
public class CartRenderer extends EntityRenderer<Cart, CartRenderState> {
	private static final double FAR = 40 * 40;

	public CartRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.1f;
	}

	@Override
	public CartRenderState createRenderState() {
		return new CartRenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(Cart cart, float partial) {
		// The harness is drawn with the cart, up to the first animal.
		AABB box = super.getBoundingBoxForCulling(cart, partial).inflate(cart.tier().length + 1, 1.4, cart.tier().length + 1);
		for (Mob animal : cart.animals()) {
			box = box.minmax(animal.getBoundingBox().inflate(0.5));
		}
		return box;
	}

	@Override
	public void extractRenderState(Cart cart, CartRenderState state, float partial) {
		super.extractRenderState(cart, state, partial);
		skins(state, cart.look());
		state.yaw = cart.getYRot(partial);
		state.pitch = Mth.lerp(partial, cart.pitchO, cart.pitch);
		state.lift = (float) Mth.lerp(partial, cart.liftO, cart.lift);
		state.steer = Mth.lerp(partial, cart.steerO, cart.steer);
		state.rolled = Mth.lerp(partial, cart.rolledO, cart.rolled);
		state.load = cart.load();
		List<Mob> animals = cart.animals();
		Vec3 at = cart.getPosition(partial);
		state.team = animals.stream().map(m -> Harnessed.of(cart, m, at, state.yaw, partial)).toList();
		state.carrying = !cart.cargo().isEmpty();
		state.bedRows = cart.bedRows();
		List<Entity> riders = cart.riders();
		state.hands = riders.isEmpty() ? CartRenderState.Hands.NONE : riders.getFirst() instanceof AbstractVillager ? CartRenderState.Hands.FOLDED : CartRenderState.Hands.HELD;
		state.driver = cart.tier().benchSeats() > 1 ? 0.32f : 0;
		state.crack = cart.crack(partial);
		state.hurtTime = cart.getHurtTime() - partial;
		state.hurtDir = cart.getHurtDir();
		state.damage = Math.max(cart.getDamage() - partial, 0);
		state.far = state.distanceToCameraSq > FAR;
		rope(cart, state, partial);
	}

	public static TextureAtlasSprite sprite(String name) {
		return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS).getSprite(Identifier.withDefaultNamespace("block/" + name));
	}

	public static TextureAtlasSprite sprite(Block block) {
		return Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(block.defaultBlockState()).sprite();
	}

	public static TextureAtlasSprite metal(CartLook.Metal metal) {
		return sprite(switch (metal) {
			case IRON -> "iron_block";
			case COPPER -> "copper_block";
			case GOLD -> "gold_block";
			case NETHERITE -> "netherite_block";
		});
	}

	/** Finds the textures for a look. Also used for the picture in the book, which has no cart in the world. */
	static void skins(CartRenderState state, CartLook look) {
		state.look = look;
		state.wood = sprite(look.wood());
		state.metal = metal(look.metal());
		state.cloth = sprite(Blocks.WOOL.pick(look.cloth()));
		state.stripes = sprite(Blocks.WOOL.pick(look.stripes()));
		state.leather = sprite("brown_wool");
		state.fur = sprite("white_wool");
		state.sack = sprite("white_wool");
		state.lamp = sprite(look.lamp() == CartLook.Lamp.SOUL ? "soul_lantern" : "lantern");
		state.barrelSide = sprite("barrel_side");
		state.barrelTop = sprite("barrel_top");
		state.hay = sprite("hay_block_side");
		state.hayTop = sprite("hay_block_top");
	}

	private void rope(Cart cart, CartRenderState state, float partial) {
		Entity leader = cart.leader();
		if (leader == null) {
			state.leashStates = null;
			return;
		}
		if (state.leashStates == null || state.leashStates.size() != 1) {
			state.leashStates = new ArrayList<>(List.of(new EntityRenderState.LeashState()));
		}
		EntityRenderState.LeashState rope = state.leashStates.getFirst();
		rope.offset = cart.nose().add(0, state.lift, 0);
		rope.start = cart.getPosition(partial).add(rope.offset);
		rope.end = leader instanceof Cart front ? front.hook(partial) : leader.getRopeHoldPosition(partial);
		BlockPos start = BlockPos.containing(rope.start);
		BlockPos end = BlockPos.containing(rope.end);
		rope.startBlockLight = cart.level().getBrightness(LightLayer.BLOCK, start);
		rope.endBlockLight = cart.level().getBrightness(LightLayer.BLOCK, end);
		rope.startSkyLight = cart.level().getBrightness(LightLayer.SKY, start);
		rope.endSkyLight = cart.level().getBrightness(LightLayer.SKY, end);
	}

	@Override
	public void submit(CartRenderState state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		stack.translate(0, state.lift, 0);
		stack.rotateDegrees(Axis.YP, -state.yaw);
		stack.rotateDegrees(Axis.XP, -state.pitch);
		if (state.hurtTime > 0) {
			stack.rotateDegrees(Axis.ZP, Mth.sin(state.hurtTime) * state.hurtTime * state.damage / 60f * state.hurtDir);
		}
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), (pose, buffer) -> CartShape.draw(state, pose, buffer));
		stack.popPose();
		stack.pushPose();
		stack.rotateDegrees(Axis.YP, -state.yaw);
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), (pose, buffer) -> HarnessShape.draw(state, pose, buffer));
		stack.popPose();
		super.submit(state, stack, out, camera);
	}
}
