package net.livingseasons.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.BiomeLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Draws the coastlines on treasure and explorer maps without stopping the game.
 *
 * <p>Minecraft asks for the biome of all 16384 points of the map the moment the chest opens. Nearly all of them lie in land
 * that does not exist yet, so each has to be worked out from the terrain noise, which took seconds. Here the map is handed
 * over at once and other threads work the biomes out. Then Minecraft's own code draws the map with them, back on the game's
 * thread.
 */
public final class MapSketches {
	private static final int SIZE = 128;
	/** Rows of the map that one thread does at a time. */
	private static final int ROWS = 16;

	private record Sketch(ServerLevel level, ItemStack map, int left, int top, int scale, CompletableFuture<Holder<Biome>[]> biomes) {
	}

	/** Only used on the server thread. */
	private static final List<Sketch> PENDING = new ArrayList<>();
	private static @Nullable Sketch drawing;

	private MapSketches() {
	}

	public static void init() {
		// A map that is still being worked out when the world closes would stay empty.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (Sketch sketch : List.copyOf(PENDING)) {
				finish(sketch);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
	}

	/** Minecraft wants to draw a map. Returns true if that now happens later, false to let it go ahead. */
	public static boolean postpone(ServerLevel level, ItemStack map) {
		MinecraftServer server = level.getServer();
		if (drawing != null || !server.isSameThread() || !server.isRunning()) {
			return false;
		}
		MapItemSavedData data = MapItem.getSavedData(map, level);
		if (data == null || data.dimension != level.dimension()) {
			return false;
		}
		int scale = 1 << data.scale;
		int left = data.centerX / scale - SIZE / 2;
		int top = data.centerZ / scale - SIZE / 2;
		@SuppressWarnings("unchecked")
		Holder<Biome>[] biomes = new Holder[SIZE * SIZE];
		List<CompletableFuture<Void>> parts = new ArrayList<>();
		for (int row = 0; row < SIZE; row += ROWS) {
			int from = row;
			parts.add(CompletableFuture.runAsync(() -> lookUp(level, biomes, left, top, scale, from), Util.backgroundExecutor()));
		}
		CompletableFuture<Holder<Biome>[]> all = CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).thenApply(done -> biomes);
		// The stack may be merged into another or used up before the map is ready.
		Sketch sketch = new Sketch(level, map.copy(), left, top, scale, all);
		PENDING.add(sketch);
		all.whenComplete((done, error) -> server.execute(() -> finish(sketch)));
		return true;
	}

	private static void lookUp(ServerLevel level, Holder<Biome>[] biomes, int left, int top, int scale, int from) {
		ServerChunkCache chunks = level.getChunkSource();
		// Each thread has its own lookup, because it remembers the last place it was asked about.
		BiomeLookup land = Compat.biomeLookup(chunks.getGenerator(), chunks.randomState());
		BiomeManager manager = new BiomeManager(land::at, BiomeManager.obfuscateSeed(level.getSeed()));
		int y = level.getSeaLevel();
		for (int row = from; row < from + ROWS; row++) {
			for (int column = 0; column < SIZE; column++) {
				biomes[row * SIZE + column] = manager.getBiome(new BlockPos((left + column) * scale, y, (top + row) * scale));
			}
		}
	}

	private static void finish(Sketch sketch) {
		if (!PENDING.remove(sketch)) {
			return;
		}
		try {
			sketch.biomes.join();
			drawing = sketch;
			MapItem.renderBiomePreviewMap(sketch.level, sketch.map);
		} catch (RuntimeException e) {
			// The map still leads to its treasure, only without coastlines.
			LivingSeasons.LOGGER.error("Could not draw the land on a map", e);
		} finally {
			drawing = null;
		}
	}

	/** The biome for one point of the map being drawn. */
	public static Holder<Biome> biome(ServerLevel level, BlockPos pos, Operation<Holder<Biome>> original) {
		Sketch sketch = drawing;
		if (sketch == null) {
			return original.call(level, pos);
		}
		if (isLoaded(level, pos)) {
			// Before 26.3 Minecraft asks at height 0, where caves have biomes of their own and hide the coast.
			return original.call(level, pos.atY(level.getSeaLevel()));
		}
		int column = pos.getX() / sketch.scale - sketch.left;
		int row = pos.getZ() / sketch.scale - sketch.top;
		return sketch.biomes.join()[row * SIZE + column];
	}

	/** Land that exists is quick to ask, and knows of biomes that were changed. A biome can reach over from 2 blocks away. */
	private static boolean isLoaded(ServerLevel level, BlockPos pos) {
		int x = pos.getX(), z = pos.getZ();
		return level.hasChunk(x - 2 >> 4, z - 2 >> 4) && level.hasChunk(x + 2 >> 4, z - 2 >> 4)
			&& level.hasChunk(x - 2 >> 4, z + 2 >> 4) && level.hasChunk(x + 2 >> 4, z + 2 >> 4);
	}

	/** What the player has explored in the meantime stays on the map. */
	public static boolean mayDraw(MapItemSavedData data, int x, int y) {
		return drawing == null || data.colors[x + y * SIZE] == 0;
	}
}
