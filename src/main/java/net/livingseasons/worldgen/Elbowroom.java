package net.livingseasons.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.mixin.StructureAccessor;
import net.livingseasons.worldgen.ground.GroundShape;
import net.livingseasons.worldgen.rivers.RiverCaves;
import net.livingseasons.worldgen.villages.VillageStructure;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps structures of the overworld out of each other: where the buildings of two would touch, only one of them is built. Villages stay
 * first, then whatever is rarer. This only ever takes structures away before any part of them stands, so it is safe in worlds that exist
 * already. Only two villages that run into each other are left alone there, because roads lead to both.
 */
public final class Elbowroom {
	/** The furthest that a structure reaches from the chunk it starts in, in blocks: the game allows eight chunks. */
	private static final int REACH = 144;
	/** Free blocks between two structures, beside and above each other. */
	private static final int BESIDE = 4, ABOVE = 3;
	/** Closer together than this are only mineshafts and buried treasure. They run into everything, and are meant to. */
	private static final int COMMON = 4;

	private record Kind(int index, String name, StructureSet set, RandomSpreadStructurePlacement placement, boolean village) {
	}

	private record Place(int set, long chunk) {
	}

	/** @param land whether it stands on the ground, where heights are not always known before it is built */
	private record Standing(List<BoundingBox> parts, boolean land) {
		boolean touches(Standing other) {
			for (BoundingBox a : parts) {
				for (BoundingBox b : other.parts) {
					if (a.maxX() + BESIDE >= b.minX() && a.minX() - BESIDE <= b.maxX() && a.maxZ() + BESIDE >= b.minZ() && a.minZ() - BESIDE <= b.maxZ()
							&& (land && other.land || a.maxY() + ABOVE >= b.minY() && a.minY() - ABOVE <= b.maxY())) {
						return true;
					}
				}
			}
			return false;
		}
	}

	/** What one world has: its kinds of structures, those that go first in front, and what is known about each place. */
	private record Known(ChunkGeneratorStructureState state, List<Kind> kinds, Map<Place, Optional<Standing>> standing) {
	}

	/** Weak on both sides, because the state of a world holds on to its random numbers. */
	private static final Cache<RandomState, ChunkGeneratorStructureState> STATES = CacheBuilder.newBuilder().weakKeys().weakValues().build();
	private static final Cache<ChunkGeneratorStructureState, Known> KNOWN = CacheBuilder.newBuilder().weakKeys().softValues().build();

	private Elbowroom() {
	}

	/** Called for every dimension that gets ready. */
	public static void remember(ChunkGeneratorStructureState state, BiomeSource biomes) {
		if (biomes.possibleBiomes().stream().anyMatch(biome -> biome.is(BiomeTags.IS_OVERWORLD))) {
			STATES.put(state.randomState(), state);
		}
	}

	private static @Nullable Known known(RandomState random) {
		ChunkGeneratorStructureState state = STATES.getIfPresent(random);
		if (state == null) {
			return null;
		}
		Known known = KNOWN.getIfPresent(state);
		if (known == null) {
			List<Kind> kinds = new ArrayList<>();
			for (Holder<StructureSet> holder : state.possibleStructureSets()) {
				StructureSet set = holder.value();
				if (set.placement() instanceof RandomSpreadStructurePlacement placement && placement.spacing() >= COMMON) {
					boolean village = set.structures().stream().anyMatch(e -> e.structure().is(StructureTags.VILLAGE) || e.structure().value() instanceof VillageStructure);
					kinds.add(new Kind(0, holder.unwrapKey().map(key -> key.identifier().toString()).orElse("?"), set, placement, village));
				}
			}
			kinds.sort(Comparator.comparing(Kind::village).reversed().thenComparing(kind -> -kind.placement.spacing()).thenComparing(Kind::name));
			for (int i = 0; i < kinds.size(); i++) {
				Kind kind = kinds.get(i);
				kinds.set(i, new Kind(i, kind.name, kind.set, kind.placement, kind.village));
			}
			known = new Known(state, List.copyOf(kinds), new ConcurrentHashMap<>());
			KNOWN.put(state, known);
		}
		return known;
	}

	/** Whether nothing that goes first stands where a structure would be built, nor a river runs through there underground. */
	public static boolean keep(Structure structure, Structure.GenerationContext context) {
		Known known = known(context.randomState());
		if (known == null) {
			return true;
		}
		ChunkPos chunk = context.chunkPos();
		Kind own = null;
		for (Kind kind : known.kinds) {
			// Someone who places one by command gets it wherever they want.
			if (kind.set.structures().stream().anyMatch(e -> e.structure().value() == structure)
					&& kind.placement.getPotentialStructureChunk(context.seed(), chunk.x(), chunk.z()).equals(chunk)) {
				own = kind;
				break;
			}
		}
		if (own == null) {
			return true;
		}
		try {
			Standing here = null;
			RiverCaves caves = RiverCaves.of(context.chunkGenerator(), context.randomState());
			if (caves != null && !own.village) {
				here = standing(structure, context);
				if (here == null || here.parts.stream().anyMatch(caves::meets)) {
					return here == null;
				}
			}
			for (Kind kind : known.kinds) {
				if (kind.index > own.index || kind == own && (!own.village || WorldSettings.active().villageRoom == 0)) {
					break;
				}
				int cell = kind.placement.spacing(), far = 2 * REACH / 16;
				for (int x = Math.floorDiv(chunk.x() - far, cell); x <= Math.floorDiv(chunk.x() + far, cell); x++) {
					for (int z = Math.floorDiv(chunk.z() - far, cell); z <= Math.floorDiv(chunk.z() + far, cell); z++) {
						ChunkPos other = kind.placement.getPotentialStructureChunk(context.seed(), x * cell, z * cell);
						if (Math.max(Math.abs(other.x() - chunk.x()), Math.abs(other.z() - chunk.z())) > far
								|| kind == own && (other.equals(chunk) || rank(context.seed(), other) <= rank(context.seed(), chunk))) {
							continue;
						}
						if (here == null) {
							here = standing(structure, context);
							if (here == null) {
								return true;
							}
						}
						BoundingBox start = new BoundingBox(other.getMinBlockX() - REACH, 0, other.getMinBlockZ() - REACH, other.getMaxBlockX() + REACH, 0, other.getMaxBlockZ() + REACH);
						if (here.parts.stream().noneMatch(b -> b.intersects(start.minX(), start.minZ(), start.maxX(), start.maxZ()))) {
							continue;
						}
						Standing there = at(known, kind, other, context).orElse(null);
						if (there != null && there.touches(here)) {
							LivingSeasons.LOGGER.debug("{} at {} makes room for {} at {}", own.name, chunk, kind.name, other);
							return false;
						}
					}
				}
			}
		} catch (RuntimeException e) {
			// Structures of other mods run their own code here. Without an answer they are built as the game would.
			LivingSeasons.LOGGER.debug("Could not tell what stands around chunk {}", chunk, e);
		}
		return true;
	}

	/** What a set of structures puts in a chunk, if anything. Asks {@link #keep} in turn, but only ever about those that go before it. */
	private static Optional<Standing> at(Known known, Kind kind, ChunkPos chunk, Structure.GenerationContext context) {
		Place place = new Place(kind.index, ChunkPos.pack(chunk.x(), chunk.z()));
		Optional<Standing> found = known.standing.get(place);
		if (found == null) {
			found = kind.placement.isStructureChunk(known.state, chunk.x(), chunk.z()) ? pick(kind.set, chunk, context) : Optional.empty();
			known.standing.put(place, found);
		}
		return found;
	}

	/** Makes the same draw as ChunkGenerator.createStructures. */
	private static Optional<Standing> pick(StructureSet set, ChunkPos chunk, Structure.GenerationContext context) {
		List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.structures());
		WorldgenRandom draw = new WorldgenRandom(new LegacyRandomSource(0L));
		draw.setLargeFeatureSeed(context.seed(), chunk.x(), chunk.z());
		int total = left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
		while (!left.isEmpty()) {
			int index = 0;
			if (set.structures().size() > 1) {
				int choice = draw.nextInt(total);
				while ((choice -= left.get(index).weight()) >= 0) {
					index++;
				}
			}
			StructureSet.StructureSelectionEntry picked = left.remove(index);
			total -= picked.weight();
			Structure structure = picked.structure().value();
			Structure.GenerationStub stub = structure.findValidGenerationPoint(fresh(context, chunk, structure)).orElse(null);
			if (stub != null) {
				return Optional.ofNullable(parts(structure, stub));
			}
		}
		return Optional.empty();
	}

	/** What would be built here. Uses random numbers of its own, so the real one comes out the same. */
	private static @Nullable Standing standing(Structure structure, Structure.GenerationContext context) {
		return ((StructureAccessor) structure).livingseasons$findGenerationPoint(fresh(context, context.chunkPos(), structure)).map(stub -> parts(structure, stub)).orElse(null);
	}

	private static @Nullable Standing parts(Structure structure, Structure.GenerationStub stub) {
		List<BoundingBox> parts = stub.getPiecesBuilder().build().pieces().stream().map(StructurePiece::getBoundingBox).toList();
		return parts.isEmpty() ? null : new Standing(parts, GroundShape.standsOnLand(structure));
	}

	private static Structure.GenerationContext fresh(Structure.GenerationContext context, ChunkPos chunk, Structure structure) {
		return new Structure.GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(), context.climateSampler(),
			context.randomState(), context.structureTemplateManager(), context.seed(), chunk, context.heightAccessor(), structure.biomes()::contains);
	}

	private static long rank(long seed, ChunkPos chunk) {
		long h = seed ^ chunk.x() * 0x9E3779B97F4A7C15L ^ chunk.z() * 0xC2B2AE3D27D4EB4FL;
		h = (h ^ h >>> 33) * 0xFF51AFD7ED558CCDL;
		return h ^ h >>> 33;
	}
}
