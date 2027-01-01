package net.livingseasons.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Cragback;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.Drake;
import net.livingseasons.dragon.Emberlash;
import net.livingseasons.dragon.Mossback;
import net.livingseasons.dragon.Species;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Draws the dragons of the wild, each in its coat. */
public class DrakeRenderer extends DragonRenderer {
	private static final Map<String, Identifier> PICTURES = new HashMap<>();

	private final Species species;

	public DrakeRenderer(EntityRendererProvider.Context context, Species species) {
		super(context, DrakeModel.of(context.bakeLayer(DrakeModel.layer(species)), species));
		this.species = species;
		shadowRadius = 0.6f * species.type().getWidth();
		if (species == Species.MOSSBACK) {
			addLayer(new RenderLayer<>(this) {
				@Override
				public void submit(PoseStack stack, SubmitNodeCollector out, int light, DragonRenderState state, float yRot, float xRot) {
					if (!state.isInvisible) {
						out.order(1).submitModel(getParentModel(), state, stack, RenderTypes.entityCutout(picture(((DrakeState) state).season.name().toLowerCase(Locale.ROOT))), light,
							getOverlayCoords(state, 0), -1, null, state.outlineColor);
					}
				}
			});
		}
		addLayer(new SaddleLayer(this, context));
		addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack stack, SubmitNodeCollector out, int light, DragonRenderState state, float yRot, float xRot) {
				if (state.isInvisible) {
					return;
				}
				float glow = Math.min(1, 0.8f + 0.2f * Mth.sin(state.ageInTicks * 0.06f) + state.jaw * 0.2f) * (1 - 0.7f * state.doze);
				out.order(2).submitModel(getParentModel(), state, stack, RenderTypes.entityTranslucentEmissive(picture(((DrakeState) state).coat + "_glow")), LightCoordsUtil.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, ARGB.white(glow), null, state.outlineColor);
			}
		});
	}

	private Identifier picture(String name) {
		return PICTURES.computeIfAbsent(species.id + "_" + name, n -> LivingSeasons.id("textures/entity/dragon/wild/" + n + ".png"));
	}

	@Override
	public Identifier getTextureLocation(DragonRenderState state) {
		return picture(((DrakeState) state).coat);
	}

	@Override
	public DragonRenderState createRenderState() {
		return new DrakeState();
	}

	@Override
	public void extractRenderState(Dragon dragon, DragonRenderState state, float partial) {
		super.extractRenderState(dragon, state, partial);
		DrakeState s = (DrakeState) state;
		s.species = species;
		s.coat = ((Drake) dragon).coat();
		if (dragon instanceof Mossback mossback) {
			s.garden = mossback.hasGarden();
			s.season = SeasonClock.isActive() ? SeasonClock.season() : Season.SUMMER;
			s.rear = Mth.lerp(partial, mossback.rearO, mossback.rear);
		}
		if (dragon instanceof Cragback cragback) {
			s.curl = Mth.lerp(partial, cragback.curlO, cragback.curl);
			s.spin = Mth.lerp(partial, cragback.spinO, cragback.spin);
		}
		if (dragon instanceof Emberlash emberlash) {
			s.whip = Mth.lerp(partial, emberlash.whipO, emberlash.whip);
		}
	}
}
