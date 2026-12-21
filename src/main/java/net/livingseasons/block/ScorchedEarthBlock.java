package net.livingseasons.block;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ground left behind by a wildfire. Ash-rich soil: saplings sprout on it by themselves and grow
 * several times faster on it than anywhere else. It turns back into grass over time.
 */
public class ScorchedEarthBlock extends Block {
	public ScorchedEarthBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return true;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockPos above = pos.above();
		BlockState aboveState = level.getBlockState(above);
		if (aboveState.getBlock() instanceof SaplingBlock) {
			return;
		}
		if (!aboveState.isAir()) {
			if (random.nextInt(8) == 0) {
				level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
			}
			return;
		}
		if (SeasonsConfig.INSTANCE.burnedGroundRegrows && Climate.canGrow(level, above) && random.nextInt(10) == 0 && noSaplingNear(level, pos)) {
			BlockState sapling = saplingFor(level.getBiome(pos));
			if (sapling.canSurvive(level, above)) {
				level.setBlockAndUpdate(above, sapling);
				return;
			}
		}
		if (random.nextInt(40) == 0 && level.getMaxLocalRawBrightness(above) >= 9) {
			level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
		}
	}

	private static boolean noSaplingNear(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				for (int dy = 0; dy <= 6; dy++) {
					p.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
					BlockState s = level.getBlockState(p);
					if (s.getBlock() instanceof SaplingBlock || s.is(net.minecraft.tags.BlockTags.LOGS)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static BlockState saplingFor(Holder<Biome> biome) {
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.GROVE) || biome.is(Biomes.SNOWY_PLAINS)) {
			return Blocks.SPRUCE_SAPLING.defaultBlockState();
		}
		if (biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)) {
			return Blocks.BIRCH_SAPLING.defaultBlockState();
		}
		if (biome.is(BiomeTags.IS_SAVANNA)) {
			return Blocks.ACACIA_SAPLING.defaultBlockState();
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return Blocks.JUNGLE_SAPLING.defaultBlockState();
		}
		return Blocks.OAK_SAPLING.defaultBlockState();
	}
}
