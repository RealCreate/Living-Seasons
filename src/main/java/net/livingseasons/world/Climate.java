package net.livingseasons.world;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.mixin.BiomeAccessor;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Small, cheap questions about the climate at a position. Shared by server logic and client visuals. */
public final class Climate {
	private Climate() {
	}

	public static final float FREEZING = 0.15f;

	private static final Set<Block> DECIDUOUS = deciduous();

	private static Set<Block> deciduous() {
		Set<Block> set = new HashSet<>(List.of(
			Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.CHERRY_LEAVES,
			Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES));
		// Poplars only exist from Minecraft 26.3 on, so look them up by id.
		for (String id : List.of("red_poplar_leaves", "orange_poplar_leaves", "yellow_poplar_leaves")) {
			BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(id)).ifPresent(set::add);
		}
		return Set.copyOf(set);
	}

	/** Leaves that lose their leaves in winter. Conifers and tropical trees stay green. */
	public static boolean isDeciduous(Block block) {
		return DECIDUOUS.contains(block);
	}

	/** Season-adjusted temperature (the biome mixin adds the seasonal and height offset). */
	public static float temperature(Level level, BlockPos pos) {
		Biome biome = level.getBiome(pos).value();
		return ((BiomeAccessor) (Object) biome).livingseasons$getTemperature(pos, level.getSeaLevel());
	}

	public static boolean isFreezing(Level level, BlockPos pos) {
		return temperature(level, pos) < FREEZING;
	}

	/** Crops, saplings and berries stop growing outdoors while it is freezing. Greenhouses (no sky) still work. */
	public static boolean canGrow(Level level, BlockPos pos) {
		if (!SeasonsConfig.INSTANCE.winterStopsGrowth || !SeasonClock.isActive()) {
			return true;
		}
		if (!isFreezing(level, pos)) {
			return true;
		}
		return !level.canSeeSky(pos);
	}

	/** True when it is snowing hard enough to be a blizzard at this spot (and the spot is outdoors). */
	public static boolean isBlizzardAt(Level level, BlockPos pos) {
		if (!SeasonsConfig.INSTANCE.blizzards || !SeasonClock.isActive() || !SeasonClock.stormy() || !level.isRaining()) {
			return false;
		}
		if (!level.canSeeSky(pos)) {
			return false;
		}
		Biome biome = level.getBiome(pos).value();
		return biome.getPrecipitationAt(pos, level.getSeaLevel()) == Biome.Precipitation.SNOW;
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
		if (!SeasonClock.isActive() || !isDeciduous(block)) {
			return chance;
		}
		float jitter = (SeasonClock.hash01(pos.getX(), pos.getY(), pos.getZ()) - 0.5f) * 0.12f;
		float stage = SeasonClock.leafStage(pos.getY(), level.getSeaLevel(), jitter);
		if (stage > 1.05f) {
			return 0f; // bare
		}
		if (SeasonClock.coolingHalf() && stage > 0.25f) {
			return chance * (1f + SeasonsConfig.INSTANCE.leafParticleMultiplier * Math.min(1f, stage));
		}
		return chance;
	}
}
