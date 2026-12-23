package net.livingseasons.client.guards;

import net.livingseasons.LivingSeasons;
import net.livingseasons.guards.Guard;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;

/** A guard: the shape of a player with the nose of a villager. tools/guards/build_guards.py draws them. */
public final class GuardRenderer extends HumanoidMobRenderer<Guard, GuardRenderer.State, HumanoidModel<GuardRenderer.State>> {
	private static final Identifier[] TEXTURES = new Identifier[Guard.LOOKS + 1];

	static {
		for (int i = 0; i < TEXTURES.length; i++) {
			TEXTURES[i] = LivingSeasons.id("textures/entity/guard/guard_" + i + ".png");
		}
	}

	public static final class State extends HumanoidRenderState {
		int look;
	}

	private GuardRenderer(EntityRendererProvider.Context context) {
		super(context, new HumanoidModel<>(shape().bakeRoot()), 0.5f);
		addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new), context.getEquipmentRenderer()));
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Guard.TYPE, GuardRenderer::new);
	}

	private static LayerDefinition shape() {
		MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
		mesh.getRoot().getChild("head").addOrReplaceChild("nose", CubeListBuilder.create().texOffs(24, 0).addBox(-1, -3, -6, 2, 4, 2), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURES[state.look];
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Guard guard, State state, float partialTicks) {
		super.extractRenderState(guard, state, partialTicks);
		state.look = guard.look();
	}
}
