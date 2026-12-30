package net.livingseasons.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.DragonMarks;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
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

import java.util.Map;

/** The burnt skin and the glowing cracks of mobs with the mark of a dragon. They start at the feet and climb with every elder dragon that was beaten, and flare up before it breathes. */
public final class MarkLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
	private static final RenderStateDataKey<Look> MARK = RenderStateDataKey.create(() -> "livingseasons dragon mark");
	/** What is known of a marked mob in one frame. */
	private record Look(DragonKind kind, int step, boolean flares) {
	}

	/** Of the mobs that wear rags the cracks go through those: {@link net.livingseasons.client.mixin.MarkedRagsMixin}. */
	private static final Map<String, Marks> RAGS = Map.of("stray", new Marks("rags"), "bogged", new Marks("rags"), "drowned", new Marks("zombie"));
	private final Marks marks;

	private MarkLayer(RenderLayerParent<S, M> renderer, Marks marks) {
		super(renderer);
		this.marks = marks;
	}

	/** The textures for one shape of body. */
	private static final class Marks {
		private final Identifier[] burnt = new Identifier[DragonMarks.STEPS], core = new Identifier[DragonMarks.STEPS], halo = new Identifier[DragonMarks.STEPS];

		private Marks(String shape) {
			for (int i = 0; i < DragonMarks.STEPS; i++) {
				burnt[i] = texture(shape + "_burnt_" + i);
				core[i] = texture(shape + "_core_" + i);
				halo[i] = texture(shape + "_halo_" + i);
			}
		}
	}

	/** The texture has to fit the body, because it starts at the feet. */
	private static String shape(String mob) {
		return switch (mob) {
			case "skeleton", "stray", "bogged", "parched", "wither_skeleton" -> "skeleton";
			case "spider", "cave_spider" -> "spider";
			case "enderman" -> "enderman";
			case "piglin", "piglin_brute", "zombified_piglin" -> "piglin";
			case "zombie_villager" -> "villager";
			default -> "zombie";
		};
	}

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/dragon_mark/" + name + ".png");
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>) type);
			if (id.getNamespace().equals("minecraft") && !id.getPath().equals("player") && !RAGS.containsKey(id.getPath())) {
				((LivingEntityRenderLayerRegistrationCallback.RegistrationHelper) helper).register(new MarkLayer((RenderLayerParent) renderer, new Marks(shape(id.getPath()))));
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
		state.setData(MARK, new Look(kind, Math.clamp(entity.getAttachedOrElse(DragonMarks.STEP, 0), 0, DragonMarks.STEPS - 1), entity.getAttachedOrElse(DragonMarks.BREATHING, false)));
	}

	/** Draws the cracks over the rags of a mob. */
	public static <S extends LivingEntityRenderState> void overRags(Model<? super S> model, PoseStack stack, SubmitNodeCollector out, int light, S state) {
		Marks marks = RAGS.get(BuiltInRegistries.ENTITY_TYPE.getKey(state.entityType).getPath());
		if (marks != null) {
			draw(marks, model, stack, out, light, state);
		}
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector out, int light, S state, float yRot, float xRot) {
		draw(marks, getParentModel(), stack, out, light, state);
	}

	private static <S extends LivingEntityRenderState> void draw(Marks marks, Model<? super S> model, PoseStack stack, SubmitNodeCollector out, int light, S state) {
		Look look = state.getData(MARK);
		if (look == null || state.isInvisible) {
			return;
		}
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
		int color = 0xFF000000 | look.kind.color, hot = 0xFF000000 | look.kind.hot;
		float pulse = look.flares ? 1 : 0.8f + 0.2f * Mth.sin(state.ageInTicks * 0.09f);
		out.order(1).submitModel(model, state, stack, RenderTypes.entityTranslucent(marks.burnt[look.step]), light, overlay, -1, null, state.outlineColor);
		out.order(2).submitModel(model, state, stack, RenderTypes.eyes(marks.halo[look.step]), LightCoordsUtil.FULL_BRIGHT, overlay, ARGB.scaleRGB(color, pulse * 0.8f), null, state.outlineColor);
		out.order(3).submitModel(model, state, stack, RenderTypes.eyes(marks.core[look.step]), LightCoordsUtil.FULL_BRIGHT, overlay, look.flares ? hot : ARGB.scaleRGB(ARGB.linearLerp(0.2f, color, hot), pulse), null, state.outlineColor);
	}
}
