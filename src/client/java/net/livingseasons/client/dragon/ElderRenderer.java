package net.livingseasons.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.Elder;
import net.livingseasons.dragon.ElderDragon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Draws the elder dragon, for those who can see it: the hide, three layers of shimmer whose colors move over it, and what glows. */
public class ElderRenderer extends DragonRenderer {
	private static final Identifier HIDE = texture("");
	private static final Identifier GLOW = texture("_glow");
	private static final Identifier[] SHIMMER = {texture("_shimmer0"), texture("_shimmer1"), texture("_shimmer2")};

	private static Identifier texture(String suffix) {
		return LivingSeasons.id("textures/entity/dragon/elder" + suffix + ".png");
	}

	public ElderRenderer(EntityRendererProvider.Context context) {
		super(context, new ElderModel(context.bakeLayer(ElderModel.LAYER)));
		addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack stack, SubmitNodeCollector out, int light, DragonRenderState state, float yRot, float xRot) {
				if (state.isInvisible) {
					return;
				}
				ElderState s = (ElderState) state;
				float wave = 0.92f + 0.08f * Mth.sin(s.ageInTicks * 0.05f);
				for (int i = 0; i < SHIMMER.length; i++) {
					layer(out, stack, s, SHIMMER[i], ARGB.color(s.shimmer * wave, 0xff000000 | s.colors[i]), 1 + i);
				}
				layer(out, stack, s, GLOW, ARGB.white(Math.max(1 - s.sleep * 0.85f, 0.1f)), 1 + SHIMMER.length);
			}

			private void layer(SubmitNodeCollector out, PoseStack stack, ElderState s, Identifier texture, int color, int order) {
				out.order(order).submitModel(getParentModel(), s, stack, RenderTypes.entityTranslucentEmissive(texture), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, s.outlineColor);
			}
		});
	}

	/** Until it has accepted someone, only the potion shows it. Whoever watches from outside the game sees everything. */
	private static boolean seen(ElderDragon dragon) {
		LocalPlayer me = Minecraft.getInstance().player;
		return dragon.isTame() || me == null || me.isSpectator() || me.hasEffect(Elder.SIGHT);
	}

	@Override
	public boolean shouldRender(Dragon dragon, Frustum frustum, double x, double y, double z, float partial) {
		return seen((ElderDragon) dragon) && super.shouldRender(dragon, frustum, x, y, z, partial);
	}

	@Override
	protected AABB getBoundingBoxForCulling(Dragon dragon, float partial) {
		return super.getBoundingBoxForCulling(dragon, partial).inflate(8, 6, 8);
	}

	@Override
	public Identifier getTextureLocation(DragonRenderState state) {
		return HIDE;
	}

	@Override
	public DragonRenderState createRenderState() {
		return new ElderState();
	}

	@Override
	public void extractRenderState(Dragon dragon, DragonRenderState state, float partial) {
		super.extractRenderState(dragon, state, partial);
		ElderDragon elder = (ElderDragon) dragon;
		ElderState s = (ElderState) state;
		s.childish = 0;
		s.ring = Mth.lerp(partial, elder.ringO, elder.ring);
		s.flare = Mth.lerp(partial, elder.flareO, elder.flare);
		s.shimmer = Mth.lerp(partial, elder.shimmerO, elder.shimmer);
		s.sleep = Mth.lerp(partial, elder.sleepO, elder.sleep);
		s.sit = Math.max(s.sit, Mth.smoothstep(s.sleep));
		s.dash = Mth.lerp(partial, elder.dashO, elder.dash);
		for (int i = 0; i < 3; i++) {
			s.colors[i] = elder.shimmerColor(i, s.ageInTicks);
		}
	}
}
