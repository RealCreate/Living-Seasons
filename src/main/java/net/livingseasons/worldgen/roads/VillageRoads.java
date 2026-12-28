package net.livingseasons.worldgen.roads;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.LivingWorlds;
import net.livingseasons.worldgen.WorldSettings;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;

/**
 * Roads that connect villages. Each world decides once, when it is created, whether it has roads, and keeps
 * that in livingseasons/roads.json inside the world folder. A world without that file was made before
 * roads existed and never gets any, so its new chunks stay exactly as they were.
 *
 * <p>Roads are planned from the world seed and the generator's own terrain heights, then each chunk draws its own
 * part while it generates: after villages, before trees.
 */
public final class VillageRoads {
	/**
	 * The road layout rules a world was created with. Raise this, and keep the old rules, if a change would move roads.
	 * 1: version 1.2.1, few links. 2: every village is linked to its neighbours all around, and roads are mined through mountains.
	 * 3: roads to the same village join on the way, and go round buildings, bays and holes. 4: every kind of wood, routes as in 3.
	 * 5: runestones stand in villages and where roads join, also in worlds without roads; routes and woods as in 4.
	 * 6: roads also go round buildings that a mod places late, such as the outposts of Towns and Towers, and leave ship villages alone.
	 * 7: roads know how the land is shaped around the houses of villages.
	 * 8: roads, bridges and mines are wide and high enough for two carts to pass each other.
	 * 9: more villages in steep land get their roads. Routes climb no faster than a road can, and go through a mine where a slope is too steep.
	 * 10: a village with fewer than two roads gets a second try, with roads from the side of a street, long sea bridges and long mines.
	 */
	private static final int LAYOUT = 10;
	private static final int FIRST_WITH_STONES = 5;
	/** How high the trunks of other people's trees are looked at. */
	private static final int TRUNK = 20;
	/** The rules for worlds that are created from now on. Tests set this to make a world with older rules. */
	static int newLayout = LAYOUT;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static volatile boolean enabled;
	private static volatile int layout;
	/** Whether villages and junctions of this world have runestones. */
	private static volatile boolean stones;
	private static volatile @Nullable Path folder;
	private static volatile @Nullable RoadNetwork network;

	private VillageRoads() {
	}

	private static final class WorldFile {
		boolean enabled;
		int layout = newLayout;
	}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTING.register(VillageRoads::start);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			enabled = false;
			stones = false;
			RoadNetwork roads = network;
			if (roads != null) {
				roads.close();
			}
			network = null;
			folder = null;
		});
	}

	/** Whether the running world has village roads. */
	public static boolean enabled() {
		return enabled;
	}

	private static void start(MinecraftServer server) {
		network = null;
		enabled = false;
		stones = false;
		Path dir = server.getWorldPath(LevelResource.ROOT).resolve(LivingSeasons.MOD_ID);
		Path file = dir.resolve("roads.json");
		folder = dir.resolve("roads");
		try {
			if (Files.exists(file)) {
				WorldFile saved = GSON.fromJson(Files.readString(file), WorldFile.class);
				enabled = saved != null && saved.enabled && saved.layout >= 1 && saved.layout <= LAYOUT;
				layout = saved == null ? LAYOUT : saved.layout;
				stones = saved != null && saved.layout >= FIRST_WITH_STONES && saved.layout <= LAYOUT;
			} else if (!server.getWorldData().overworldData().isInitialized()) {
				WorldFile fresh = new WorldFile();
				fresh.enabled = chosen(server);
				Files.createDirectories(dir);
				Files.writeString(file, GSON.toJson(fresh));
				enabled = fresh.enabled;
				layout = fresh.layout;
				stones = fresh.layout >= FIRST_WITH_STONES;
			}
		} catch (IOException | RuntimeException e) {
			LivingSeasons.LOGGER.error("Could not read or write {}, this world gets no new roads for now", file, e);
		}
	}

	/** What the world settings page, or the settings file of a server, says for the world that is being made. */
	private static boolean chosen(MinecraftServer server) {
		boolean ourTerrain = server.getPackRepository().getSelectedIds().contains(LivingWorlds.PACK);
		return (ourTerrain ? WorldSettings.active() : WorldSettings.picked()).villageRoads;
	}

	/** The road network of a level, or null if it has none. */
	static @Nullable RoadNetwork network(ServerLevel level) {
		Path dir = folder;
		if (!enabled || dir == null || level.dimension() != Level.OVERWORLD) {
			return null;
		}
		RoadNetwork current = network;
		if (current == null) {
			synchronized (VillageRoads.class) {
				current = network;
				if (current == null) {
					current = new RoadNetwork(level, dir, layout);
					network = current;
				}
			}
		}
		return current;
	}

	/** A place on a road, and which bridge that is on, if any. */
	public record Spot(@Nullable String bridge) {
	}

	/** The road under someone's feet, or null. Never waits: a road that is not known yet is looked up in the background. */
	public static @Nullable Spot at(ServerLevel level, BlockPos pos) {
		RoadNetwork roads = network(level);
		if (roads == null) {
			return null;
		}
		int chunkX = pos.getX() >> 4;
		int chunkZ = pos.getZ() >> 4;
		for (Road road : roads.known(chunkX, chunkZ)) {
			IntArrayList points = road.pointsNear(chunkX, chunkZ);
			for (int i = 0; points != null && i < points.size(); i++) {
				int at = points.getInt(i);
				boolean bridge = road.kind[at] == Road.BRIDGE;
				// The deck of an arched bridge is higher than the line of its road.
				if (Math.hypot(road.x[at] - pos.getX() - 0.5, road.z[at] - pos.getZ() - 0.5) <= 2.5
						&& pos.getY() >= road.y[at] - 1 && pos.getY() <= road.y[at] + (bridge ? 12 : 3)) {
					return new Spot(bridge ? road.id + "." + road.bridgeStart[at] : null);
				}
			}
		}
		return null;
	}

	/**
	 * How many layers of snow may lie on top of a block: people keep the roads clear, so only a thin patch stays here and there.
	 * Never waits for a road that is still being planned.
	 */
	public static int snowLimit(ServerLevel level, BlockPos base) {
		RoadNetwork roads = network(level);
		short[] surface = roads == null ? null : roads.surface(base.getX() >> 4, base.getZ() >> 4);
		int road = surface == null ? RoadNetwork.NO_ROAD : surface[(base.getX() & 15) << 4 | base.getZ() & 15];
		// Not on a branch above the road. Near villages it lies a few blocks higher or lower than planned.
		if (road == RoadNetwork.NO_ROAD || base.getY() - road < -4 || base.getY() - road > 5) {
			return Integer.MAX_VALUE;
		}
		return RoadBuilder.hash(level.getSeed(), base.getX(), base.getZ(), 81) < 0.13 ? 1 : 0;
	}

	/** Lays this chunk's stretch of road. Runs after villages are placed and before anything grows. */
	public static void build(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
		RoadNetwork roads = network(level.getLevel());
		if (roads != null) {
			new RoadBuilder(roads, level, chunk, structures).build(roads.near(chunk.getPos().x(), chunk.getPos().z()));
		}
	}

	/** What the roads around a tree would cut away from it, or null if there are none that close. */
	public static @Nullable RoadClearance clearance(WorldGenLevel level, int x, int z, int reach) {
		RoadNetwork roads = network(level.getLevel());
		return roads == null ? null : RoadClearance.around(roads, x, z, reach);
	}

	/** Whether a tree here would crowd the runestone on a village's square or where roads join. */
	public static boolean byStone(WorldGenLevel level, int x, int z) {
		if (onSquare(level, x, z)) {
			return true;
		}
		RoadNetwork roads = stones && level instanceof WorldGenRegion ? network(level.getLevel()) : null;
		return roads != null && OldStones.atWayshrine(roads, x, z);
	}

	/** Whether a tree of Minecraft or of another mod may grow here: not where a road would cut its trunk, nor over a runestone. */
	public static boolean mayGrow(WorldGenLevel level, BlockPos origin, int from, int to) {
		if (!(level instanceof WorldGenRegion)) {
			return true; // a sapling that a player planted
		}
		if (byStone(level, origin.getX(), origin.getZ())) {
			return false;
		}
		RoadClearance roads = clearance(level, origin.getX(), origin.getZ(), Math.max(-from, to));
		if (roads == null) {
			return true;
		}
		for (int x = origin.getX() + from; x <= origin.getX() + to; x++) {
			for (int z = origin.getZ() + from; z <= origin.getZ() + to; z++) {
				if (roads.undermines(x, origin.getY() - 1, z)) {
					return false;
				}
				// The road next door may lie higher than this ground. It keeps at least four blocks free, so no gap is missed.
				for (int up = 0; up <= TRUNK; up += 2) {
					if (roads.cuts(x, origin.getY() + up, z)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/** Whether a tree here would crowd the runestone on a village's square. */
	private static boolean onSquare(WorldGenLevel level, int x, int z) {
		return stones && level instanceof WorldGenRegion region && level.getLevel().dimension() == Level.OVERWORLD
				&& OldStones.onSquare(level, level.getLevel().structureManager().forWorldGenRegion(region), x, z);
	}

	/** The same, but only in worlds that have our own villages: the others keep every plant they have. */
	public static boolean inOwnVillage(WorldGenLevel level, int x, int z) {
		return WorldSettings.active().villages != WorldSettings.VILLAGES_GAME && onSquare(level, x, z);
	}

	/** Trims leaves and branches that this chunk's trees hung over a road at head height. Runs once its trees have grown. */
	public static void trim(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
		RoadNetwork roads = network(level.getLevel());
		if (roads != null) {
			new RoadBuilder(roads, level, chunk, structures).trim();
		}
		if (stones && level.getLevel().dimension() == Level.OVERWORLD) {
			OldStones.place(level, chunk, structures, roads);
		}
	}

	/** Draws every road that is planned by now, as lines of x and z. Reads files, so not for the server thread. */
	public static void eachRoad(ServerLevel level, int minX, int minZ, int maxX, int maxZ, BiConsumer<float[], float[]> lines) {
		RoadNetwork roads = network(level);
		if (roads != null) {
			for (Road road : roads.planned(minX, minZ, maxX, maxZ)) {
				lines.accept(road.x, road.z);
			}
		}
	}
}
