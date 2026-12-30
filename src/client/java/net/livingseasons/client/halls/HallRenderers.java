package net.livingseasons.client.halls;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.end.CreatureShape;
import net.livingseasons.halls.House;
import net.livingseasons.halls.Keeper;
import net.livingseasons.halls.WayDoor;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** The keepers of the halls, and the door that the Waymaker's Key opens. */
public final class HallRenderers {
	private HallRenderers() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		var registry = (WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER;
		Keeper.TYPES.forEach((house, type) -> EntityRenderers.register(registry, type, context -> new Keepers(context, house)));
		EntityRenderers.register(registry, WayDoor.TYPE, Doors::new);
	}

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/boss/" + name + ".png");
	}

	private static final class Keepers extends MobRenderer<Keeper, KeeperModel.State, KeeperModel> {
		private final Identifier skin;
		private final float scale;

		Keepers(EntityRendererProvider.Context context, House house) {
			super(context, new KeeperModel(house), 1.1f);
			skin = texture("keeper_" + house.id);
			scale = house == House.CLOSED ? 1.75f : 1.5f;
			RenderType glow = RenderTypes.eyes(texture("keeper_" + house.id + "_glow"));
			addLayer(new EyesLayer<>(this) {
				@Override
				public RenderType renderType() {
					return glow;
				}

				@Override
				public void submit(PoseStack pose, SubmitNodeCollector out, int light, KeeperModel.State state, float yRot, float xRot) {
					if (!state.isInvisible) {
						super.submit(pose, out, light, state, yRot, xRot);
					}
				}
			});
		}

		@Override
		public KeeperModel.State createRenderState() {
			return new KeeperModel.State();
		}

		@Override
		public Identifier getTextureLocation(KeeperModel.State state) {
			return skin;
		}

		@Override
		public void extractRenderState(Keeper keeper, KeeperModel.State state, float partial) {
			super.extractRenderState(keeper, state, partial);
			state.act = keeper.act();
			state.form = keeper.form();
			state.time = keeper.tickCount - keeper.actSince + partial;
			state.dying = keeper.deathTime > 0 ? keeper.deathTime + partial : 0;
			state.deathTime = 0; // it does not tip over
			state.hasRedOverlay = keeper.hurtTime > 0;
		}

		@Override
		protected AABB getBoundingBoxForCulling(Keeper keeper, float partial) {
			return super.getBoundingBoxForCulling(keeper, partial).inflate(2);
		}

		@Override
		protected float getShadowRadius(KeeperModel.State state) {
			return state.isInvisible ? 0 : super.getShadowRadius(state);
		}

		@Override
		protected void scale(KeeperModel.State state, PoseStack pose) {
			pose.scale(scale, scale, scale);
			// Comes up out of the ground, and sinks back into it.
			float rise = state.act == Keeper.RISE ? 1 - KeeperModel.ease(state.time, 4, Keeper.RISING - 16) : 0;
			float sink = state.dying > 0 ? KeeperModel.ease(state.dying, 34, Keeper.DYING) : 0;
			pose.translate(0, 3 * rise + 2.4f * sink, 0);
		}
	}

	private static final class DoorState extends EntityRenderState {
		float age, yaw;
	}

	private static final class DoorModel extends EntityModel<DoorState> {
		DoorModel(CreatureShape shape) {
			super(shape.root);
		}
	}

	private static final class Doors extends EntityRenderer<WayDoor, DoorState> {
		private final DoorModel model = new DoorModel(CreatureShape.read("way_door"));

		Doors(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public DoorState createRenderState() {
			return new DoorState();
		}

		@Override
		public void extractRenderState(WayDoor door, DoorState state, float partial) {
			super.extractRenderState(door, state, partial);
			state.age = door.tickCount + partial;
			state.yaw = door.getViewYRot(partial);
		}

		@Override
		protected AABB getBoundingBoxForCulling(WayDoor door, float partial) {
			return door.getBoundingBox().inflate(1);
		}

		@Override
		public void submit(DoorState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
			float open = KeeperModel.ease(state.age, 0, WayDoor.OPENS) * (1 - KeeperModel.ease(state.age, WayDoor.STAYS - 12, WayDoor.STAYS));
			if (open > 0.01f) {
				pose.pushPose();
				pose.rotateDegrees(Axis.YP, 180 - state.yaw);
				pose.scale(-1.15f * open, -1.15f * Math.min(1, open * 1.6f), 1.15f);
				pose.translate(0, -1.501f + 0.01f * Mth.sin(state.age * 0.1f), 0);
				out.submitModel(model, state, pose, RenderTypes.entityCutout(texture("way_door")), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
				out.order(1).submitModel(model, state, pose, RenderTypes.eyes(texture("way_door_glow")), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
				pose.popPose();
			}
			super.submit(state, pose, out, camera);
		}
	}
}
