package net.livingseasons.villagers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.people.Growth;
import net.livingseasons.runes.RuneNames;
import net.livingseasons.runes.Runestones;
import net.livingseasons.runes.StoneBook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypeIds;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The villages that players have been to, with their names. A village is a structure of the game's village tag, so those of other
 * mods count too. Villagers that a player keeps somewhere else belong to no village and are the game's own in every way.
 */
public final class Towns {
	/** How far around its houses a village reaches. */
	private static final int AROUND = 10;

	/**
	 * @param id     the same for as long as the world exists
	 * @param radius how far a place that players founded reaches, or 0 for a village that the world made
	 */
	public record Town(String id, String name, ResourceKey<Level> dimension, BlockPos center, int radius) {
		static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(Town::id),
			Codec.STRING.fieldOf("name").forGetter(Town::name),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Town::dimension),
			BlockPos.CODEC.fieldOf("center").forGetter(Town::center),
			Codec.INT.optionalFieldOf("radius", 0).forGetter(Town::radius)
		).apply(i, Town::new));

		public boolean isFounded() {
			return radius > 0;
		}

		private boolean reaches(BlockPos pos) {
			return Math.abs(pos.getX() - center.getX()) <= radius && Math.abs(pos.getZ() - center.getZ()) <= radius && Math.abs(pos.getY() - center.getY()) <= 24;
		}
	}

	private static final AttachmentType<Map<String, Town>> BOOK = AttachmentRegistry.create(LivingSeasons.id("villages"), b -> b.persistent(
		Town.CODEC.listOf().xmap(list -> {
			Map<String, Town> out = new LinkedHashMap<>();
			list.forEach(t -> out.put(t.id(), t));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	private Towns() {
	}

	static void init() {
	}

	private static Map<String, Town> book(MinecraftServer server) {
		return server.overworld().getAttachedOrCreate(BOOK);
	}

	/** Every village that someone has found. */
	public static List<Town> all(MinecraftServer server) {
		return List.copyOf(book(server).values());
	}

	public static @Nullable Town get(MinecraftServer server, String id) {
		return book(server).get(id);
	}

	/** The village at a place, or null. Only looks at chunks that are there. */
	public static @Nullable Town at(ServerLevel level, BlockPos pos) {
		for (Town town : book(level.getServer()).values()) {
			if (town.isFounded() && town.dimension() == level.dimension() && town.reaches(pos)) {
				return town;
			}
		}
		// A village that players live in reaches as far as its border.
		String grown = Growth.at(level, pos);
		if (grown != null && book(level.getServer()).get(grown) instanceof Town town) {
			return town;
		}
		StructureStart start = start(level, pos);
		if (start == null) {
			return null;
		}
		ChunkPos chunk = start.getChunkPos();
		String id = level.dimension().identifier() + "/" + chunk.x() + "," + chunk.z();
		MinecraftServer server = level.getServer();
		Town known = book(server).get(id);
		if (known != null) {
			return known;
		}
		BlockPos center = start.getBoundingBox().getCenter();
		Town town = new Town(id, name(level, start.getBoundingBox(), center), level.dimension(), center, 0);
		Map<String, Town> book = book(server);
		book.put(id, town);
		server.overworld().setAttached(BOOK, book); // marks it for saving
		return town;
	}

	/** Players begin a place of their own. */
	public static Town found(ServerLevel level, BlockPos center, int radius) {
		MinecraftServer server = level.getServer();
		Town town = new Town(level.dimension().identifier() + "/camp/" + center.getX() + "," + center.getZ(), name(level, new BoundingBox(center), center), level.dimension(), center.immutable(), radius);
		Map<String, Town> book = book(server);
		book.put(town.id(), town);
		server.overworld().setAttached(BOOK, book);
		return town;
	}

	/** Whether a village that someone knows is this close. */
	public static boolean isNear(ServerLevel level, BlockPos pos, int distance) {
		return book(level.getServer()).values().stream().anyMatch(t -> t.dimension() == level.dimension() && Math.hypot(t.center().getX() - pos.getX(), t.center().getZ() - pos.getZ()) < distance);
	}

	/** The land a village stands on, or null while it can't be read. */
	public static @Nullable BoundingBox land(ServerLevel level, Town town) {
		if (town.isFounded()) {
			return new BoundingBox(town.center()).inflatedBy(town.radius());
		}
		StructureStart start = start(level, town.center());
		return start == null ? null : start.getBoundingBox();
	}

	/** The style of the houses in a village of ours, or null for others and while it can't be read. */
	public static @Nullable String style(ServerLevel level, Town town) {
		StructureStart start = town.isFounded() ? null : start(level, town.center());
		return start == null ? null : start.getPieces().stream().filter(VillagePieces.Heart.class::isInstance).map(p -> ((VillagePieces.Heart) p).style()).findFirst().orElse(null);
	}

	/** How many homes a village has: counted for ours and for what builders put up, and guessed from the beds elsewhere. */
	public static int homes(ServerLevel level, Town town) {
		StructureStart start = town.isFounded() ? null : start(level, town.center());
		int homes = start == null ? -1 : VillagePieces.homes(start);
		Growth growth = Growth.of(level.getServer(), town.id());
		int built = growth == null ? 0 : growth.homes();
		if (homes >= 0) {
			return homes + built;
		}
		BoundingBox land = growth != null ? growth.border() : land(level, town);
		if (land == null) {
			return built;
		}
		int reach = Math.max(land.getXSpan(), land.getZSpan()) / 2 + 1;
		return built + (int) (level.getPoiManager().getInSquare(p -> p.is(PoiTypeIds.HOME), land.getCenter(), reach, PoiManager.Occupancy.ANY)
			.filter(p -> growth == null || !growth.covers(p.getPos())).count() + 1) / 2;
	}

	/** The buildings that a village of ours has had from the start. */
	public static java.util.Set<net.livingseasons.worldgen.villages.Blueprint.Model> models(ServerLevel level, Town town) {
		StructureStart start = town.isFounded() ? null : start(level, town.center());
		return start == null ? java.util.Set.of() : VillagePieces.models(start);
	}

	/** Every building of a village as the world made it, for a map. */
	public static List<BoundingBox> buildings(ServerLevel level, Town town) {
		StructureStart start = town.isFounded() ? null : start(level, town.center());
		return start == null ? List.of() : start.getPieces().stream().filter(p -> p instanceof VillagePieces.House || !(p instanceof VillagePieces.OnLand)).map(net.minecraft.world.level.levelgen.structure.StructurePiece::getBoundingBox).toList();
	}

	/** Whether a block is part of a village's own buildings, and not of something a player built next to them. */
	public static boolean inHouse(ServerLevel level, BlockPos pos) {
		return level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE) != null || Growth.inHouse(level, pos);
	}

	private static @Nullable StructureStart start(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return null;
		}
		Registry<Structure> kinds = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		StructureStart best = null;
		for (StructureStart start : Compat.structuresAt(level.structureManager(), ChunkPos.containing(pos))) {
			if (kinds.wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) {
				BoundingBox box = start.getBoundingBox();
				if (pos.getX() >= box.minX() - AROUND && pos.getX() <= box.maxX() + AROUND && pos.getZ() >= box.minZ() - AROUND && pos.getZ() <= box.maxZ() + AROUND
					&& pos.getY() >= box.minY() - 16 && pos.getY() <= box.maxY() + 24) {
					if (best == null || box.getCenter().distSqr(pos) < best.getBoundingBox().getCenter().distSqr(pos)) {
						best = start;
					}
				}
			}
		}
		return best;
	}

	/** The name of the runestone on its square, or one of its own. */
	private static String name(ServerLevel level, BoundingBox box, BlockPos center) {
		for (StoneBook.Stone stone : Runestones.book(level.getServer()).all()) {
			if (stone.dimension() == level.dimension() && stone.owner().isEmpty() && box.isInside(stone.pos())) {
				return stone.name();
			}
		}
		Set<String> taken = new HashSet<>();
		book(level.getServer()).values().forEach(t -> taken.add(t.name()));
		return RuneNames.name(level, center, taken);
	}

	/** Other villages that hear what happens in this one. */
	static List<Town> near(MinecraftServer server, Town town, int distance) {
		List<Town> out = new ArrayList<>();
		for (Town other : book(server).values()) {
			if (!other.id().equals(town.id()) && other.dimension() == town.dimension() && other.center().closerThan(town.center(), distance)) {
				out.add(other);
			}
		}
		return out;
	}
}
