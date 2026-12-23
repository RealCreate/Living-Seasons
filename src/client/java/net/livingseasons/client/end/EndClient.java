package net.livingseasons.client.end;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.end.CrystalColossus;
import net.livingseasons.end.EndCreatures;
import net.livingseasons.end.Endling;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.function.Supplier;

/** The looks of the End's creatures. */
public final class EndClient {
	private EndClient() {
	}

	public static void init() {
		register(EndCreatures.SKYRAY, "skyray", CreatureModel.SkyrayModel::new, 0.9f, 1.25f);
		register(EndCreatures.VOID_STALKER, "void_stalker", CreatureModel.StalkerModel::new, 0.5f, 1);
		register(EndCreatures.SHARDLING, "shardling", CreatureModel.ShardlingModel::new, 0.4f, 1);
		register(EndCreatures.CRYSTAL_COLOSSUS, "crystal_colossus", CreatureModel.ColossusModel::new, 1.6f, 1.05f);
		register(EndCreatures.ENDLING, "endling", CreatureModel.EndlingModel::new, 0.45f, 1);
	}

	@SuppressWarnings("unchecked")
	private static <T extends Mob> void register(EntityType<T> type, String name, Supplier<CreatureModel> model, float shadow, float scale) {
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, type, context -> new Renderer<T>(context, name, model.get(), shadow, scale));
	}

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/end/" + name + ".png");
	}

	private static final class Renderer<T extends Mob> extends MobRenderer<T, CreatureState, CreatureModel> {
		private final Identifier[] skins = new Identifier[Endling.Trade.values().length];
		private final float scale;

		Renderer(EntityRendererProvider.Context context, String name, CreatureModel model, float shadow, float scale) {
			super(context, model, shadow);
			this.scale = scale;
			for (int i = 0; i < skins.length; i++) {
				skins[i] = texture(i == 0 ? name : name + "_" + i);
			}
			RenderType glow = RenderTypes.eyes(texture(name + "_glow"));
			addLayer(new EyesLayer<>(this) {
				@Override
				public RenderType renderType() {
					return glow;
				}
			});
		}

		@Override
		public CreatureState createRenderState() {
			return new CreatureState();
		}

		@Override
		public Identifier getTextureLocation(CreatureState state) {
			return skins[state.skin];
		}

		@Override
		public void extractRenderState(T mob, CreatureState state, float partial) {
			super.extractRenderState(mob, state, partial);
			state.angry = mob.isAggressive();
			state.swing = mob.getSwingAnimation(partial);
			state.skin = mob instanceof Endling endling ? endling.trade().ordinal() : 0;
			if (mob instanceof CrystalColossus colossus) {
				state.act = colossus.act();
				state.actTime = colossus.tickCount - colossus.actSince + partial;
			}
		}

		@Override
		protected void scale(CreatureState state, PoseStack pose) {
			pose.scale(scale, scale, scale);
		}
	}
}
