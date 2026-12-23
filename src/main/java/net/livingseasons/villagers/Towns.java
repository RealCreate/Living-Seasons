package net.livingseasons.villagers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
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

	/** @param id the same for as long as the world exists */
	public record Town(String id, String name, ResourceKey<Level> dimension, BlockPos center) {
		static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(Town::id),
			Codec.STRING.fieldOf("name").forGetter(Town::name),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Town::dimension),
			BlockPos.CODEC.fieldOf("center").forGetter(Town::center)
		).apply(i, Town::new));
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

	public static @Nullable Town get(MinecraftServer server, String id) {
		return book(server).get(id);
	}

	/** The village at a place, or null. Only looks at chunks that are there. */
	public static @Nullable Town at(ServerLevel level, BlockPos pos) {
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
		Town town = new Town(id, name(level, start.getBoundingBox(), center), level.dimension(), center);
		Map<String, Town> book = book(server);
		book.put(id, town);
		server.overworld().setAttached(BOOK, book); // marks it for saving
		return town;
	}

	/** Whether a block is part of a village's own buildings, and not of something a player built next to them. */
	static boolean inHouse(ServerLevel level, BlockPos pos) {
		return level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE) != null;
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
