package net.livingseasons.client.maps;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.runes.Runestones;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** The runestones that the player has woken, for the maps of other mods. Does nothing when none is installed. */
public final class MapStones {
	/** A map that can show them. */
	interface Marks {
		/**
		 * Shows these stones and no others.
		 *
		 * @return false if the map is not ready yet
		 */
		boolean show(List<RunePayloads.Entry> stones, ResourceKey<Level> dimension) throws Exception;

		/** Whether it only knows the marks of the dimension where the player is, so that it has to hear of them again in another. */
		boolean oneDimension();
	}

	private static final boolean XAERO = FabricLoader.getInstance().isModLoaded("xaerominimap");
	/** The colors on Xaero's Minimap are of this {@link MapColors#step}. The other maps notice it themselves. */
	private static int step = -1;
	private static List<RunePayloads.Entry> stones = List.of();
	private static final Keeper XAEROS = new Keeper(), JOURNEYS = new Keeper();

	/** Tells one map what is new, and leaves it alone once it has failed. */
	private static final class Keeper {
		private @Nullable Marks marks;
		private List<RunePayloads.Entry> shown = List.of();
		private @Nullable ResourceKey<Level> where;

		void update(List<RunePayloads.Entry> wanted, ResourceKey<Level> dimension) {
			if (marks == null || shown.equals(wanted) && (!marks.oneDimension() || dimension == where)) {
				return;
			}
			try {
				if (marks.show(wanted, dimension)) {
					shown = wanted;
					where = dimension;
				}
			} catch (Exception | LinkageError e) {
				LivingSeasons.LOGGER.warn("The runestones can't be shown on this version of a map mod", e);
				marks = null;
			}
		}
	}

	private MapStones() {
	}

	public static void init() {
		if (XAERO && FabricLoader.getInstance().isModLoaded("xaeroworldmap")) {
			XAEROS.marks = new XaeroStones();
		}
		ClientPlayNetworking.registerGlobalReceiver(RunePayloads.Known.TYPE, (payload, context) -> stones = List.copyOf(payload.stones()));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != null && mc.player != null && mc.player.tickCount % 10 == 0) {
				List<RunePayloads.Entry> wanted = SeasonsConfig.INSTANCE.runestonesOnMaps ? stones : List.of();
				XAEROS.update(wanted, mc.level.dimension());
				JOURNEYS.update(wanted, mc.level.dimension());
				if (XAERO && step != MapColors.step()) {
					step = MapColors.step();
					try {
						XaeroStones.redrawMinimap();
					} catch (LinkageError e) {
						LivingSeasons.LOGGER.warn("This version of Xaero's Minimap can't be drawn again for a new season", e);
					}
				}
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			stones = List.of();
			XAEROS.shown = List.of();
			JOURNEYS.shown = List.of();
		}));
	}

	/** JourneyMap makes its plugins itself. */
	static void journeyMap(Marks marks) {
		JOURNEYS.marks = marks;
	}

	/** The kind of stone, under its name. */
	static Component kind(RunePayloads.Entry stone) {
		return Runestones.BLOCKS.get(stone.kind()).get(stone.rock()).getName();
	}
}
