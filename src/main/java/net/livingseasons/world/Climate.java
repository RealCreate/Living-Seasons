package net.livingseasons.world;

import net.livingseasons.LivingSeasons;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.mixin.BiomeAccessor;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Small, cheap questions about the climate at a position. Shared by server logic and client visuals. */
public final class Climate {
	private Climate() {
	}

	public static final float FREEZING = 0.15f;

	private static final Set<Block> DECIDUOUS = deciduous();

	private static Set<Block> deciduous() {
		Set<Block> set = new HashSet<>(List.of(
			Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.CHERRY_LEAVES, Blocks.PALE_OAK_LEAVES,
			Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES));
		// Poplars only exist from Minecraft 26.3 on, so look them up by id.
		for (String id : List.of("red_poplar_leaves", "orange_poplar_leaves", "yellow_poplar_leaves")) {
			BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(id)).ifPresent(set::add);
		}
		return Set.copyOf(set);
	}

	/** Other leaf blocks can join by adding this block tag (datapacks, mods, our own new trees). */
	public static final TagKey<Block> DECIDUOUS_TAG = TagKey.create(Registries.BLOCK, LivingSeasons.id("deciduous_leaves"));

	/** Leaves that lose their leaves in winter. Conifers and tropical trees stay green. */
	public static boolean isDeciduous(BlockState state) {
		return DECIDUOUS.contains(state.getBlock()) || state.is(DECIDUOUS_TAG);
	}

	/** Works out the climate zone of every biome. Called when a world's biomes and their tags are ready. */
	public static void assignZones(RegistryAccess registries) {
		assignZones(registries.lookupOrThrow(Registries.BIOME));
	}

	public static void assignZones(HolderLookup<Biome> biomes) {
		biomes.listElements()
			.forEach(h -> ((ClimateZone.Holding) (Object) h.value()).livingseasons$setZone(ClimateZone.classify(h)));
	}

	// --- Rivers ---

	/** Rivers all share one biome with one temperature, wherever they flow. Per 16x16 column: the land around them. */
	private static final Map<Long, Holder<Biome>> SERVER_RIVERS = new ConcurrentHashMap<>();
	private static final Map<Long, Holder<Biome>> CLIENT_RIVERS = new ConcurrentHashMap<>();
	private static final int[] RIVER_RINGS = {16, 32, 56, 88, 128};

	public static void clearRivers(boolean client) {
		(client ? CLIENT_RIVERS : SERVER_RIVERS).clear();
		if (!client) {
			WaterSim.clearCache();
		}
	}

	/** The biome whose climate applies here: the biome itself, or for a river the nearest land. */
	public static Holder<Biome> localBiome(Level level, BlockPos pos) {
		Holder<Biome> here = level.getBiome(pos);
		if (ClimateZone.of(here.value()) != ClimateZone.RIVER || level.dimension() != Level.OVERWORLD) {
			return here;
		}
		Map<Long, Holder<Biome>> cache = level.isClientSide() ? CLIENT_RIVERS : SERVER_RIVERS;
		long key = ((long) (pos.getX() >> 4) << 32) | ((pos.getZ() >> 4) & 0xFFFFFFFFL);
		Holder<Biome> cached = cache.get(key);
		if (cached != null) {
			return cached;
		}
		Holder<Biome> found = nearestLand(level, pos);
		if (found == null) {
			return here;
		}
		if (cache.size() > 16384) {
			cache.clear();
		}
		cache.put(key, found);
		return found;
	}

	private static Holder<Biome> nearestLand(Level level, BlockPos pos) {
		// Measured from the middle of the 16x16 column, so every block in it agrees.
		int cx = (pos.getX() & ~15) + 8;
		int cz = (pos.getZ() & ~15) + 8;
		int y = level.getSeaLevel() + 1;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int ring : RIVER_RINGS) {
			Holder<Biome> best = null;
			int bestCount = 0;
			List<Holder<Biome>> seen = new ArrayList<>(8);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dz == 0) {
						continue;
					}
					p.set(cx + dx * ring, y, cz + dz * ring);
					if (level.isClientSide() && !level.hasChunkAt(p)) {
						continue;
					}
					Holder<Biome> biome = level.getBiome(p);
					ClimateZone zone = ClimateZone.of(biome.value());
					if (zone != ClimateZone.RIVER && !biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_BEACH) && !biome.is(BiomeTags.IS_RIVER)) {
						seen.add(biome);
					}
				}
			}
			for (Holder<Biome> b : seen) {
				int count = Collections.frequency(seen, b);
				if (count > bestCount) {
					bestCount = count;
					best = b;
				}
			}
			if (best != null) {
				return best;
			}
		}
		return null;
	}

	public static ClimateZone zone(Level level, BlockPos pos) {
		return ClimateZone.of(localBiome(level, pos).value());
	}

	/** Season-adjusted temperature (the biome mixin adds the seasonal and height offset). */
	public static float temperature(Level level, BlockPos pos) {
		return ((BiomeAccessor) (Object) localBiome(level, pos).value()).livingseasons$getTemperature(pos, level.getSeaLevel());
	}

	public static boolean isFreezing(Level level, BlockPos pos) {
		return temperature(level, pos) < FREEZING;
	}

	/** What falls here when the weather is bad. */
	public static Biome.Precipitation precipitation(Level level, BlockPos pos) {
		if (!level.getBiome(pos).value().hasPrecipitation()) {
			return Biome.Precipitation.NONE;
		}
		return isFreezing(level, pos) ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
	}

	// --- Leaves ---

	public static float leafStage(Level level, BlockPos pos, float jitter) {
		Biome biome = localBiome(level, pos).value();
		return SeasonClock.leafStage(pos.getY(), level.getSeaLevel(), jitter, ClimateZone.of(biome).leafSwing, biome.getBaseTemperature());
	}

	/** Crops, saplings and berries stop growing outdoors while it is freezing. Greenhouses (no sky) still work. */
	public static boolean canGrow(Level level, BlockPos pos) {
		if (!SeasonsConfig.INSTANCE.winterStopsGrowth || !SeasonClock.isActive()) {
			return true;
		}
		if (!isFreezing(level, pos)) {
			return true;
		}
		return isSheltered(level, pos);
	}

	/** Under any roof, as in a greenhouse: glass lets the light through but keeps the cold out. */
	public static boolean isSheltered(Level level, BlockPos pos) {
		return !level.canSeeSky(pos) || level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 1;
	}

	/** True when it is snowing hard enough to be a blizzard at this spot (and the spot is outdoors). */
	public static boolean isBlizzardAt(Level level, BlockPos pos) {
		if (!SeasonsConfig.INSTANCE.blizzards || !SeasonClock.isActive() || !SeasonClock.stormy() || !level.isRaining()) {
			return false;
		}
		if (!level.canSeeSky(pos)) {
			return false;
		}
		return precipitation(level, pos) == Biome.Precipitation.SNOW;
	}

	/** Terrain that is not part of a building: dirt, stone, sand, snow, ice and so on. */
	public static boolean isNaturalGround(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND)
			|| state.is(BlockTags.SNOW) || state.is(BlockTags.ICE) || state.is(BlockTags.SUBSTRATE_OVERWORLD)
			|| state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
			|| state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.FARMLAND)
			|| state.is(Blocks.DIRT_PATH) || state.is(Blocks.MOSS_BLOCK);
	}

	/** How often a leaf block drops a falling leaf particle: lots while trees turn in fall, none from bare winter branches. */
	public static float leafFallChance(float chance, Level level, BlockPos pos, Block block) {
		if (!SeasonClock.isActive() || !isDeciduous(block.defaultBlockState())) {
			return chance;
		}
		float stage = leafStage(level, pos, SeasonClock.leafJitter(pos.getX(), pos.getY(), pos.getZ()));
		if (stage > 1.05f) {
			return 0f; // bare
		}
		if (SeasonClock.coolingHalf() && stage > 0.25f) {
			return chance * (1f + SeasonsConfig.INSTANCE.leafParticleMultiplier * Math.min(1f, stage));
		}
		return chance;
	}
}
