package net.livingseasons.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.DragonSaddle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Map;

/** Draws dragons: the hide with the light of the place, and over it the marks that glow by themselves. */
public class DragonRenderer extends MobRenderer<Dragon, DragonRenderState, DragonModel> {
	private static final Map<DragonKind, Identifier> HIDE = textures("");
	private static final Map<DragonKind, Identifier> GLOW = textures("_glow");
	/** The middle of the body above the feet, which it turns around in the air. In blocks, for a size of 1. */
	private static final float MIDDLE = 1.7f;

	private static Map<DragonKind, Identifier> textures(String suffix) {
		Map<DragonKind, Identifier> map = new EnumMap<>(DragonKind.class);
		for (DragonKind kind : DragonKind.values()) {
			map.put(kind, LivingSeasons.id("textures/entity/dragon/" + kind.getSerializedName() + suffix + ".png"));
		}
		return map;
	}

	public DragonRenderer(EntityRendererProvider.Context context) {
		this(context, new DragonModel(context.bakeLayer(DragonModel.LAYER)));
		addLayer(new SaddleLayer(this, context));
		addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack stack, SubmitNodeCollector out, int light, DragonRenderState state, float yRot, float xRot) {
				if (state.isInvisible) {
					return;
				}
				// It breathes slowly, and flares up with the fire in its throat.
				float glow = Math.min(1, 0.82f + 0.18f * Mth.sin(state.ageInTicks * 0.06f) + state.jaw * 0.2f) * (1 - 0.55f * state.doze);
				out.order(1).submitModel(getParentModel(), state, stack, RenderTypes.entityTranslucentEmissive(GLOW.get(state.kind)), LightCoordsUtil.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, ARGB.white(glow), null, state.outlineColor);
			}
		});
	}

	/** For a dragon with looks of its own: without the marks of the others. */
	protected DragonRenderer(EntityRendererProvider.Context context, DragonModel model) {
		super(context, model, 1.4f);
		addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack stack, SubmitNodeCollector out, int light, DragonRenderState state, float yRot, float xRot) {
				// Nothing to draw: it tells the dragon where its mouth is, for its breath.
				if (state.dragon != null && (state.jaw > 0 || state.dragon.isBreathing())) {
					Vector3f at = getParentModel().mouth(stack);
					state.dragon.drawMouth(Minecraft.getInstance().gameRenderer.mainCamera().position().add(at.x, at.y, at.z));
				}
			}
		});
	}

	@Override
	public Identifier getTextureLocation(DragonRenderState state) {
		return HIDE.get(state.kind);
	}

	@Override
	public DragonRenderState createRenderState() {
		return new DragonRenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(Dragon dragon, float partial) {
		return super.getBoundingBoxForCulling(dragon, partial).inflate(5 * dragon.size(), 2.5 * dragon.size(), 5 * dragon.size());
	}

	@Override
	public void extractRenderState(Dragon dragon, DragonRenderState state, float partial) {
		super.extractRenderState(dragon, state, partial);
		state.kind = dragon.kind();
		state.size = dragon.size();
		state.childish = 1 - Math.clamp((dragon.growth() - 0.02f) / (Dragon.GROWN * 0.8f), 0, 1);
		state.air = Mth.lerp(partial, dragon.airO, dragon.air);
		state.wing = Mth.lerp(partial, dragon.wingO, dragon.wing);
		state.beat = Mth.lerp(partial, dragon.beatO, dragon.beat);
		state.stride = Mth.lerp(partial, dragon.strideO, dragon.stride);
		state.gait = Mth.lerp(partial, dragon.gaitO, dragon.gait);
		state.haste = Mth.lerp(partial, dragon.hasteO, dragon.haste);
		state.ahead = Mth.lerp(partial, dragon.aheadO, dragon.ahead);
		state.pitch = Mth.lerp(partial, dragon.pitchO, dragon.pitch);
		state.roll = Mth.lerp(partial, dragon.rollO, dragon.roll);
		state.jaw = Mth.lerp(partial, dragon.jawO, dragon.jaw);
		state.haunch = Mth.lerp(partial, dragon.haunchO, dragon.haunch);
		state.lie = Mth.lerp(partial, dragon.lieO, dragon.lie);
		state.doze = Mth.lerp(partial, dragon.dozeO, dragon.doze);
		state.carry = Mth.lerp(partial, dragon.carryO, dragon.carry);
		state.lids = Mth.lerp(partial, dragon.lidsO, dragon.lids);
		state.slope = Mth.lerp(partial, dragon.slopeO, dragon.slope);
		state.lean = Mth.lerp(partial, dragon.leanO, dragon.lean);
		state.sink = Mth.lerp(partial, dragon.sinkO, dragon.sink);
		for (int leg = 0; leg < 4; leg++) {
			state.stand[leg] = Mth.lerp(partial, dragon.standO[leg], dragon.stand[leg]);
		}
		for (int i = 0; i < state.before.length; i++) {
			state.before[i] = Mth.lerp(partial, dragon.beforeO[i], dragon.before[i]);
		}
		for (int i = 0; i < state.behind.length; i++) {
			state.behind[i] = Mth.lerp(partial, dragon.behindO[i], dragon.behind[i]);
		}
		state.yRot = Mth.lerp(partial, dragon.gazeYawO, dragon.gazeYaw);
		state.xRot = Mth.lerp(partial, dragon.gazePitchO, dragon.gazePitch);
		state.gesture = dragon.gesture;
		state.gestureAt = Mth.lerp(partial, dragon.gestureAtO, dragon.gestureAt);
		state.gestureSide = dragon.gestureSide;
		Minecraft game = Minecraft.getInstance();
		state.ridden = game.options.getCameraType().isFirstPerson() && game.getCameraEntity() != null && game.getCameraEntity().getVehicle() == dragon;
		state.dragon = dragon;
		ItemStack saddle = dragon.getItemBySlot(EquipmentSlot.SADDLE);
		state.look = dragon.hasDragonSaddle() ? DragonSaddle.look(saddle) : null;
		state.cloth = DragonSaddle.cloth(saddle);
		state.saddled = state.look == null && dragon.isSaddled();
	}

	@Override
	protected float getShadowRadius(DragonRenderState state) {
		return super.getShadowRadius(state) * state.size;
	}

	@Override
	protected void setupRotations(DragonRenderState state, PoseStack stack, float bodyRot, float scale) {
		super.setupRotations(state, stack, bodyRot, scale);
		float middle = MIDDLE * state.size;
		stack.translate(0, middle, 0);
		stack.rotateDegrees(Axis.XP, state.pitch);
		stack.rotateDegrees(Axis.ZP, state.roll);
		stack.translate(0, -middle, 0);
	}

	@Override
	protected void scale(DragonRenderState state, PoseStack stack) {
		stack.scale(state.size, state.size, state.size);
	}
}
