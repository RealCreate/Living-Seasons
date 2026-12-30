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
	/** Rings along a horn that sweeps out, back and up: x, y, z and how thick, in pixels of the model. */
	private static final float[][] HORNS = {{3.4f, -6.6f, -1.2f, 1.5f}, {5.6f, -7.8f, 0, 1.25f}, {6.9f, -9.8f, 1.6f, 0.95f}, {6.7f, -12f, 3, 0.6f}, {5.9f, -13.8f, 3.4f, 0.12f}};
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
		int bone = ARGB.linearLerp(0.55f, color, 0xFF1C1428), bright = 0xFF000000 | kind.hot;
		if (getParentModel() instanceof HumanoidModel<?> model) {
			stack.pushPose();
			model.head.translateAndRotate(stack);
			for (int side = -1; side <= 1; side += 2) {
				int s = side;
				out.order(1).submitCustomGeometry(stack, RenderTypes.entityCutout(HORN), (pose, buffer) -> {
					for (int i = 1; i < HORNS.length; i++) {
						// The tip glows.
						boolean tip = i == HORNS.length - 1;
						piece(pose, buffer, s, HORNS[i - 1], HORNS[i], tip ? bright : bone, tip ? LightCoordsUtil.FULL_BRIGHT : light, overlay);
					}
				});
			}
			stack.popPose();
		}
	}

	/** One piece of a horn, from ring to ring. */
	private static void piece(PoseStack.Pose pose, VertexConsumer buffer, int side, float[] from, float[] to, int color, int light, int overlay) {
		int[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
		for (int i = 0; i < 4; i++) {
			int[] a = corners[i], b = corners[(i + 1) % 4];
			quad(pose, buffer, color, light, overlay, side * (a[0] + b[0]) / 2f, 0, (a[1] + b[1]) / 2f,
				side * (to[0] + a[0] * to[3]) / 16, to[1] / 16, (to[2] + a[1] * to[3]) / 16, side * (to[0] + b[0] * to[3]) / 16, to[1] / 16, (to[2] + b[1] * to[3]) / 16,
				side * (from[0] + b[0] * from[3]) / 16, from[1] / 16, (from[2] + b[1] * from[3]) / 16, side * (from[0] + a[0] * from[3]) / 16, from[1] / 16, (from[2] + a[1] * from[3]) / 16);
		}
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int color, int light, int overlay, float nx, float ny, float nz, float... p) {
		for (int i = 0; i < 4; i++) {
			buffer.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(color).setUv(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
		}
	}
}
