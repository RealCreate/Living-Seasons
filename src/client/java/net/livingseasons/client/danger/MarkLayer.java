package net.livingseasons.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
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
	private record Look(DragonKind kind, int step, boolean flares, int color) {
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

	/** The cracks glow in a brighter shade of the mob's own skin or eyes. */
	private static int color(String mob) {
		return switch (mob) {
			case "zombie" -> 0xFF7BDC55;
			case "zombie_villager" -> 0xFF8FD060;
			case "husk" -> 0xFFE9B766;
			case "drowned" -> 0xFF45D9C0;
			case "frostbite" -> 0xFF8FDCFF;
			case "skeleton" -> 0xFFEDE6CC;
			case "stray" -> 0xFFA9D3EA;
			case "bogged" -> 0xFFA5C95A;
			case "parched" -> 0xFFE3C98F;
			case "wither_skeleton" -> 0xFFAEB2C2;
			case "piglin", "piglin_brute" -> 0xFFFFA078;
			case "zombified_piglin" -> 0xFFF08A92;
			case "spider" -> 0xFFFF4B38;
			case "cave_spider" -> 0xFF35B5C4;
			case "enderman" -> 0xFFD66BFF;
			default -> 0xFFFFFFFF;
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
	}

	public static void extract(LivingEntity entity, LivingEntityRenderState state) {
		DragonKind kind = entity instanceof Mob ? entity.getAttached(DragonMarks.MARK) : null;
		if (kind == null) {
			state.setData(MARK, null);
			return;
		}
		state.setData(MARK, new Look(kind, Math.clamp(entity.getAttachedOrElse(DragonMarks.STEP, 0), 0, DragonMarks.STEPS - 1), entity.getAttachedOrElse(DragonMarks.BREATHING, false),
			color(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath())));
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
		// Before it breathes the color of its dragon breaks through, so that you see what is coming.
		int color = look.flares ? 0xFF000000 | look.kind.color : look.color, hot = 0xFF000000 | look.kind.hot;
		float pulse = look.flares ? 1 : 0.8f + 0.2f * Mth.sin(state.ageInTicks * 0.09f);
		out.order(1).submitModel(model, state, stack, RenderTypes.entityTranslucent(marks.burnt[look.step]), light, overlay, -1, null, state.outlineColor);
		out.order(2).submitModel(model, state, stack, RenderTypes.eyes(marks.halo[look.step]), LightCoordsUtil.FULL_BRIGHT, overlay, ARGB.scaleRGB(color, pulse * 0.8f), null, state.outlineColor);
		out.order(3).submitModel(model, state, stack, RenderTypes.eyes(marks.core[look.step]), LightCoordsUtil.FULL_BRIGHT, overlay, look.flares ? hot : ARGB.scaleRGB(color, pulse), null, state.outlineColor);
	}
}
