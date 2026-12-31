package net.livingseasons.client.bosses;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bosses.BossProp;
import net.livingseasons.bosses.Bosses;
import net.livingseasons.bosses.CinderGiant;
import net.livingseasons.bosses.Harvestwing;
import net.livingseasons.bosses.SeasonBoss;
import net.livingseasons.client.end.CreatureShape;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** The looks of the four season bosses, and of what they throw. */
public final class BossRenderer<T extends SeasonBoss> extends MobRenderer<T, BossState, BossModel> {
	private final Identifier skin;
	private final float scale;

	public static void init() {
		register(Bosses.THORN_STAG, "thorn_stag", BossModel.Stag::new, 2.3f, 1.5f);
		register(Bosses.CINDER_GIANT, "cinder_giant", BossModel.Giant::new, 2.8f, 1.7f);
		register(Bosses.HOLLOW_REAPER, "harvestwing", BossModel.Wing::new, 2.0f, 1.25f);
		register(Bosses.FROST_MATRIARCH, "frost_matriarch", BossModel.Matriarch::new, 3.3f, 1.6f);
		EntityRenderers.register(renderers(), Bosses.PROP, Props::new);
	}

	@SuppressWarnings("unchecked")
	private static WritableRegistry<EntityRendererProvider<?>> renderers() {
		return (WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER;
	}

	private static <B extends SeasonBoss> void register(EntityType<B> type, String name, Supplier<BossModel> model, float shadow, float scale) {
		EntityRenderers.register(renderers(), type, context -> new BossRenderer<B>(context, name, model.get(), shadow, scale));
	}

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/boss/" + name + ".png");
	}

	private BossRenderer(EntityRendererProvider.Context context, String name, BossModel model, float shadow, float scale) {
		super(context, model, shadow);
		this.scale = scale;
		skin = texture(name);
		RenderType glow = RenderTypes.eyes(texture(name + "_glow"));
		addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return glow;
			}

			@Override
			public void submit(PoseStack pose, SubmitNodeCollector out, int light, BossState state, float yRot, float xRot) {
				// The false turkeys have no light in them, and a cold giant goes dark. It flickers before it goes out.
				boolean dark = state.shade || state.cold > 0.98f || state.cold > 0.4f && Mth.sin(state.ageInTicks * 0.9f) + Mth.sin(state.ageInTicks * 0.37f) < state.cold * 3 - 2.4f;
				if (!dark && !state.gone) {
					super.submit(pose, out, light, state, yRot, xRot);
				}
			}
		});
	}

	@Override
	public BossState createRenderState() {
		return new BossState();
	}

	@Override
	public Identifier getTextureLocation(BossState state) {
		return skin;
	}

	@Override
	public void extractRenderState(T boss, BossState state, float partial) {
		super.extractRenderState(boss, state, partial);
		state.act = boss.act();
		state.stage = boss.stage();
		state.time = boss.tickCount - boss.actSince + partial;
		state.dying = boss.deathTime > 0 ? boss.deathTime + partial : 0;
		state.deathTime = 0; // it does not tip over
		state.hasRedOverlay = boss.hurtTime > 0;
		state.cold = boss instanceof CinderGiant giant ? giant.cold() / (float) CinderGiant.COLD_ENOUGH : 0;
		state.shade = boss instanceof Harvestwing wing && wing.isShade();
		state.gone = boss instanceof Harvestwing wing && wing.isGone();
	}

	@Override
	protected AABB getBoundingBoxForCulling(T boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(4);
	}

	@Override
	protected float getShadowRadius(BossState state) {
		return state.gone ? 0 : super.getShadowRadius(state);
	}

	@Override
	public void submit(BossState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		if (!state.gone) {
			super.submit(state, pose, out, camera);
		}
	}

	@Override
	protected void scale(BossState state, PoseStack pose) {
		pose.scale(scale, scale, scale);
		// Comes up out of the ground, and sinks back into it.
		float rise = state.act == SeasonBoss.RISE ? 1 - BossModel.ease(state.time, 12, SeasonBoss.RISING - 26) : 0;
		float sink = state.dying > 0 ? BossModel.ease(state.dying, 35, SeasonBoss.DYING) : 0;
		pose.translate(0, 6.6f * rise + 5.5f * sink, 0);
		if (rise > 0 && rise < 1) {
			pose.rotate(Axis.YP, 0.03f * Mth.sin(state.ageInTicks * 2));
		}
	}

	// --- What they throw ---

	static final class PropState extends EntityRenderState {
		BossProp.Kind kind = BossProp.Kind.THORN;
		float age, wait, size, yaw, pitch, peck;
	}

	static final class PropModel extends EntityModel<PropState> {
		private final CreatureShape shape;
		private final boolean turkey;

		PropModel(CreatureShape shape, boolean turkey) {
			super(shape.root);
			this.shape = shape;
			this.turkey = turkey;
		}

		@Override
		public void setupAnim(PropState state) {
			super.setupAnim(state);
			if (turkey) {
				Fowl o = new Fowl();
				o.step = state.age * 0.075f;
				o.walk = state.age > state.wait ? 1 : 0;
				o.stride = 22;
				o.fan = 0.6f;
				o.roar = 1 - BossModel.ease(state.age, 0, state.wait + 4);
				o.peck = BossModel.hump(state.peck, 0, 2, 4, 9);
				o.pose(shape::part, state.ageInTicks, false);
			}
		}
	}

	private static final class Props extends EntityRenderer<BossProp, PropState> {
		private final Map<BossProp.Kind, PropModel> models = new EnumMap<>(BossProp.Kind.class);

		Props(EntityRendererProvider.Context context) {
			super(context);
			for (BossProp.Kind kind : BossProp.Kind.values()) {
				models.put(kind, new PropModel(CreatureShape.read(name(kind)), kind == BossProp.Kind.TURKEY));
			}
		}

		private static String name(BossProp.Kind kind) {
			return "boss_" + kind.name().toLowerCase(Locale.ROOT);
		}

		@Override
		public PropState createRenderState() {
			return new PropState();
		}

		@Override
		public void extractRenderState(BossProp prop, PropState state, float partial) {
			super.extractRenderState(prop, state, partial);
			state.kind = prop.kind();
			state.age = prop.tickCount + partial;
			state.wait = prop.waiting();
			state.size = prop.size();
			state.yaw = prop.getViewYRot(partial);
			state.pitch = prop.getViewXRot(partial);
			state.peck = prop.tickCount - prop.peck + partial;
		}

		@Override
		protected AABB getBoundingBoxForCulling(BossProp prop, float partial) {
			return prop.getBoundingBox().inflate(2).expandTowards(0, 30, 0);
		}

		@Override
		public void submit(PropState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
			float left = state.wait - state.age, size = state.size;
			pose.pushPose();
			switch (state.kind) {
				case THORN, ICE_SPIKE -> {
					// Shoots up in the last ticks, and goes back slowly.
					float up = 1 - Math.clamp(left / 3, 0, 1), back = Math.clamp((-left - 6) / 8, 0, 1);
					if (up <= 0) {
						pose.popPose();
						return;
					}
					pose.translate(0, -2.4f * size * 0.7f * (1 - up * (1 - back)), 0);
					size *= 0.7f;
				}
				case EMBER_ROCK, ICICLE -> {
					if (left > 26) {
						pose.popPose();
						return;
					}
					pose.translate(0, Math.max(0, left) * 1.1f, 0);
					size *= state.kind == BossProp.Kind.ICICLE ? 0.8f : 0.5f;
				}
				case TURKEY -> size = 0.3f * (0.4f + 0.6f * Math.min(1, state.age / 10));
				case QUILL -> size = 0.9f;
				case FLOWER -> size = 1.6f * BossModel.ease(state.age, 0, 25) * (1 + 0.04f * Mth.sin(state.age * 0.2f));
			}
			pose.rotateDegrees(Axis.YP, 180 - state.yaw);
			if (state.kind == BossProp.Kind.QUILL) {
				pose.rotateDegrees(Axis.XP, -state.pitch);
			}
			pose.scale(-size, -size, size);
			pose.translate(0, state.kind == BossProp.Kind.QUILL ? -1 : -1.501f, 0);
			PropModel model = models.get(state.kind);
			Identifier skin = texture(name(state.kind));
			out.submitModel(model, state, pose, RenderTypes.entityCutout(skin), state.kind == BossProp.Kind.EMBER_ROCK ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
			out.order(1).submitModel(model, state, pose, RenderTypes.eyes(texture(name(state.kind) + "_glow")), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
			pose.popPose();
			super.submit(state, pose, out, camera);
		}
	}
}
