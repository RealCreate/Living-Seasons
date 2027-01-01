package net.livingseasons.client.distant;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.methods.events.DhApiEventRegister;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockColorOverrideEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockStateWrapperCreatedEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.livingseasons.client.maps.MapColors;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Seasons on the far land of Distant Horizons, through its own interface for other mods. Only the colors change and
 * nothing is saved: land that was explored in winter is green again in summer. Each player's own game does this, so it
 * works on every server that has our mod.
 */
public final class DistantLand {
	private DistantLand() {
	}

	public static void init() {
		// Nothing below may load without Distant Horizons.
		if (FarTints.INSTALLED) {
			Link.connect();
		}
	}

	private static final class Link {
		/** What the far land was last drawn for. */
		private static int drawn;
		private static ClientLevel level;

		private static void connect() {
			DhApiEventRegister.on(DhApiBlockStateWrapperCreatedEvent.class, new DhApiBlockStateWrapperCreatedEvent() {
				@Override
				public void blockStateWrapperCreated(DhApiEventParam<EventParam> event) {
					if (!event.value.getBlockStateWrapper().isAir()) {
						event.value.setAllowApiColorOverride(true);
						// Their grass blocks have sides of bare dirt, which draw dark lines on every snowy slope.
						if (SeasonsConfig.INSTANCE.distantSeasons && event.value.getBlockStateWrapper().getWrappedMcObject() instanceof BlockState state && state.is(Blocks.GRASS_BLOCK)) {
							event.value.setBlockMaterial(EDhApiBlockMaterial.DIRT);
						}
					}
				}
			});
			DhApiEventRegister.on(DhApiBlockColorOverrideEvent.class, new DhApiBlockColorOverrideEvent() {
				@Override
				public void onBlockColorOverridden(DhApiEventParam<EventParam> event) {
					color(event.value);
				}
			});
			ClientTickEvents.END_CLIENT_TICK.register(Link::tick);
		}

		private static boolean enabled() {
			return SeasonClock.isActive() && SeasonsConfig.INSTANCE.distantSeasons;
		}

		private static void color(DhApiBlockColorOverrideEvent.EventParam block) {
			if (!enabled() || !(block.getBlockStateWrapper().getWrappedMcObject() instanceof BlockState state)) {
				return;
			}
			Biome biome = DistantColors.biome(block.getBiomeWrapper());
			if (biome == null) {
				return;
			}
			int normal = block.getColorAsInt();
			int color = DistantColors.color(state, biome, block.getDataSource(), block.getBlockPosX(), block.getBlockPosY(), block.getBlockPosZ(),
				normal, block.getBaseColorAsInt(), block.getTintColorAsInt());
			if (color != normal) {
				block.setColor(color >>> 24, color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF);
			}
		}

		/** Has the far land drawn again when the year has moved on far enough to see it. */
		private static void tick(Minecraft client) {
			if (client.level != level) {
				level = client.level;
				DistantColors.forget();
			}
			if (level == null || DhApi.Delayed.renderProxy == null) {
				return;
			}
			SeasonsConfig config = SeasonsConfig.INSTANCE;
			int now = enabled() ? MapColors.step() * 4 + (config.seasonalColors ? 1 : 0) + (config.bareTreesInWinter ? 2 : 0) : 0;
			if (now != drawn && DhApi.Delayed.renderProxy.reloadRenderDataCache().success) {
				drawn = now;
			}
		}
	}
}
