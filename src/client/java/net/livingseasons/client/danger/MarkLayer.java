package net.livingseasons.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.DragonMarks;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.Set;

/** The scales, the light between them and the horns of mobs with the mark of a dragon. */
public final class MarkLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
	private static final RenderStateDataKey<DragonKind> MARK = RenderStateDataKey.create(() -> "livingseasons dragon mark");
	/** Those whose texture is half as high. */
	private static final Set<String> FLAT = Set.of("skeleton", "stray", "bogged", "parched", "wither_skeleton", "spider", "cave_spider", "enderman");
	private static final Identifier HORN = texture("horn");
	private final Identifier scales, glow;

	private MarkLayer(RenderLayerParent<S, M> renderer, boolean flat) {
		super(renderer);
		scales = texture(flat ? "scales_flat" : "scales");
		glow = texture(flat ? "glow_flat" : "glow");
	}

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/dragon_mark/" + name + ".png");
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>) type);
			if (id.getNamespace().equals("minecraft") && !id.getPath().equals("player")) {
				((LivingEntityRenderLayerRegistrationCallback.RegistrationHelper) helper).register(new MarkLayer((RenderLayerParent) renderer, FLAT.contains(id.getPath())));
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level == null || client.player == null || client.isPaused()) {
				return;
			}
			for (var entity : client.level.entitiesForRendering()) {
				if (entity instanceof Mob mob && (mob.tickCount + mob.getId()) % 6 == 0 && mob.isAlive() && !mob.isInvisible() && mob.distanceToSqr(client.player) < 1024) {
					DragonKind kind = mob.getAttached(DragonMarks.MARK);
					if (kind != null) {
						client.level.addParticle(kind.breath(), mob.getRandomX(0.7), mob.getRandomY(), mob.getRandomZ(0.7), 0, 0.02, 0);
					}
				}
			}
		});
	}

	public static void extract(LivingEntity entity, LivingEntityRenderState state) {
		state.setData(MARK, entity instanceof Mob ? entity.getAttached(DragonMarks.MARK) : null);
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector out, int light, S state, float yRot, float xRot) {
		DragonKind kind = state.getData(MARK);
		if (kind == null || state.isInvisible) {
			return;
		}
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
		int color = 0xFF000000 | kind.color;
		int dark = ARGB.linearLerp(0.35f, color, 0xFF1C1428);
		float pulse = 0.72f + 0.28f * Mth.sin(state.ageInTicks * 0.09f);
		out.order(1).submitModel(getParentModel(), state, stack, RenderTypes.entityCutout(scales), light, overlay, dark, null, state.outlineColor);
		out.order(2).submitModel(getParentModel(), state, stack, RenderTypes.entityTranslucentEmissive(glow), LightCoordsUtil.FULL_BRIGHT, overlay, ARGB.color(pulse, 0xFF000000 | ARGB.linearLerp(0.3f, color, 0xFF000000 | kind.hot)), null, state.outlineColor);
		if (getParentModel() instanceof HumanoidModel<?> model) {
			stack.pushPose();
			model.head.translateAndRotate(stack);
			for (int side = -1; side <= 1; side += 2) {
				int s = side;
				out.order(1).submitCustomGeometry(stack, RenderTypes.entityCutout(HORN), (pose, buffer) -> {
					// Three pieces, each thinner than the last, that sweep back.
					box(pose, buffer, s * 3.4f, -8.4f, -1.5f, 1.3f, 1.6f, dark, light, overlay);
					box(pose, buffer, s * 4.2f, -10f, -0.4f, 1.0f, 1.6f, dark, light, overlay);
					box(pose, buffer, s * 4.6f, -11.4f, 1.2f, 0.65f, 1.4f, color, LightCoordsUtil.FULL_BRIGHT, overlay);
				});
			}
			stack.popPose();
		}
	}

	/** A box around x, z with its middle at y, in pixels of the model. */
	private static void box(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float half, float high, int color, int light, int overlay) {
		float x0 = (x - half) / 16, x1 = (x + half) / 16, y0 = (y - high) / 16, y1 = (y + high) / 16, z0 = (z - half) / 16, z1 = (z + half) / 16;
		quad(pose, buffer, color, light, overlay, 0, 0, -1, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
		quad(pose, buffer, color, light, overlay, 0, 0, 1, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
		quad(pose, buffer, color, light, overlay, -1, 0, 0, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
		quad(pose, buffer, color, light, overlay, 1, 0, 0, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
		quad(pose, buffer, color, light, overlay, 0, -1, 0, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
		quad(pose, buffer, color, light, overlay, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int color, int light, int overlay, float nx, float ny, float nz, float... p) {
		for (int i = 0; i < 4; i++) {
			buffer.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(color).setUv(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
		}
	}
}
