package net.livingseasons.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.DragonMarks;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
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

/** The burnt skin and the glowing cracks of mobs with the mark of a dragon. The cracks spread as the mob is hurt, and flare up before it breathes. */
public final class MarkLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
	private static final RenderStateDataKey<Look> MARK = RenderStateDataKey.create(() -> "livingseasons dragon mark");
	/** Those whose texture is half as high. */
	private static final Set<String> FLAT = Set.of("skeleton", "stray", "bogged", "parched", "wither_skeleton", "spider", "cave_spider", "enderman");
	private static final int STEPS = 4;

	/** What is known of a marked mob in one frame. */
	private record Look(DragonKind kind, int step, boolean flares) {
	}

	private final Identifier burnt;
	private final Identifier[] core = new Identifier[STEPS], halo = new Identifier[STEPS];

	private MarkLayer(RenderLayerParent<S, M> renderer, boolean flat) {
		super(renderer);
		String end = flat ? "_flat" : "";
		burnt = texture("burnt" + end);
		for (int i = 0; i < STEPS; i++) {
			core[i] = texture("core" + end + "_" + i);
			halo[i] = texture("halo" + end + "_" + i);
		}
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
		DragonKind kind = entity instanceof Mob ? entity.getAttached(DragonMarks.MARK) : null;
		if (kind == null) {
			state.setData(MARK, null);
			return;
		}
		int step = Math.clamp((int) ((1 - entity.getHealth() / entity.getMaxHealth()) * STEPS), 0, STEPS - 1);
		boolean flares = entity.getAttachedOrElse(DragonMarks.BREATHING, false);
		state.setData(MARK, new Look(kind, flares ? Math.min(step + 1, STEPS - 1) : step, flares));
	}

	/** Whether the cracks show on this one. Then it wears no rags over them. */
	public static boolean shows(EntityRenderState state) {
		return state.getData(MARK) != null;
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector out, int light, S state, float yRot, float xRot) {
		Look look = state.getData(MARK);
		if (look == null || state.isInvisible) {
			return;
		}
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
		int color = 0xFF000000 | look.kind.color, hot = 0xFF000000 | look.kind.hot;
		float pulse = look.flares ? 1 : 0.8f + 0.2f * Mth.sin(state.ageInTicks * 0.09f);
		out.order(1).submitModel(getParentModel(), state, stack, RenderTypes.entityTranslucent(burnt), light, overlay, -1, null, state.outlineColor);
		out.order(2).submitModel(getParentModel(), state, stack, RenderTypes.eyes(halo[look.step]), LightCoordsUtil.FULL_BRIGHT, overlay, ARGB.scaleRGB(color, pulse * 0.8f), null, state.outlineColor);
		out.order(3).submitModel(getParentModel(), state, stack, RenderTypes.eyes(core[look.step]), LightCoordsUtil.FULL_BRIGHT, overlay, look.flares ? hot : ARGB.scaleRGB(ARGB.linearLerp(0.2f, color, hot), pulse), null, state.outlineColor);
	}
}
