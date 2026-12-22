package net.livingseasons.world;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.livingseasons.compat.Mobs;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Dry summer grass burns. A fire on grassland spreads with the wind (fast downwind, barely upwind)
 * until it runs out of grass, which usually means water. Burned grass becomes scorched earth.
 */
public final class Wildfires {
	private Wildfires() {
	}

	/** Savannas have a long dry season: summer and fall. */
	private static boolean drySavanna(ServerLevel level, BlockPos pos) {
		Season season = SeasonClock.season();
		return (season == Season.SUMMER || season == Season.FALL)
			&& level.getBiome(pos).is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags.IS_SAVANNA);
	}

	private static boolean dryAt(ServerLevel level, BlockPos pos) {
		if (!SeasonsConfig.INSTANCE.wildfires || !SeasonClock.isActive() || level.isRaining()) {
			return false;
		}
		return dryConditions(level) && Climate.zone(level, pos) != ClimateZone.TROPICAL || drySavanna(level, pos);
	}

	private static boolean dryConditions(ServerLevel level) {
		return SeasonsConfig.INSTANCE.wildfires && SeasonClock.isActive() && SeasonClock.season() == Season.SUMMER
			&& !level.isRaining() && SeasonClock.summerDryness() > 0.25f;
	}

	/** Called at the start of every fire block tick. */
	public static void onFireTick(ServerLevel level, BlockPos firePos, RandomSource random) {
		BlockPos below = firePos.below();
		BlockState belowState = level.getBlockState(below);
		if (SeasonsConfig.INSTANCE.burnedGroundRegrows && belowState.is(Blocks.GRASS_BLOCK) && random.nextInt(4) == 0) {
			level.setBlockAndUpdate(below, ModBlocks.SCORCHED_EARTH.defaultBlockState());
		}
		if (!dryAt(level, firePos) || !level.canSpreadFireAround(firePos)) {
			return;
		}
		float dry = SeasonClock.summerDryness();
		float wind = SeasonClock.windStrength();
		int wx = Wind.dx();
		int wz = Wind.dz();
		// Downwind: one or two blocks ahead, a little sideways jitter.
		for (int k = 1; k <= 2; k++) {
			if (random.nextFloat() < (0.12f + 0.5f * wind) * dry / k) {
				int jx = wz != 0 ? random.nextInt(3) - 1 : 0;
				int jz = wx != 0 ? random.nextInt(3) - 1 : 0;
				tryIgnite(level, firePos.offset(wx * k + jx, 0, wz * k + jz));
			}
		}
		// Upwind and sideways it only creeps.
		if (random.nextFloat() < 0.04f * dry) {
			int s = random.nextBoolean() ? 1 : -1;
			tryIgnite(level, firePos.offset(wz * s - wx, 0, wx * s - wz));
		}
	}

	private static void tryIgnite(ServerLevel level, BlockPos pos) {
		for (int dy = 1; dy >= -1; dy--) {
			BlockPos p = pos.above(dy);
			BlockState s = level.getBlockState(p);
			BlockState below = level.getBlockState(p.below());
			boolean fuelBelow = below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.PODZOL);
			if (!fuelBelow) {
				continue;
			}
			boolean open = s.isAir() || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.SHORT_DRY_GRASS)
				|| s.is(Blocks.TALL_DRY_GRASS) || s.is(Blocks.FERN) || s.is(ModBlocks.LEAF_PILE) || s.is(Blocks.BUSH);
			if (!open) {
				continue;
			}
			if (!s.isAir()) {
				level.removeBlock(p, false);
			}
			BlockState fire = BaseFireBlock.getState(level, p);
			if (fire.canSurvive(level, p)) {
				level.setBlockAndUpdate(p, fire);
				Deeds.near(level, p, 32, "wildfire");
				if (drySavanna(level, p)) {
					Deeds.near(level, p, 32, "wildfire_savanna");
				}
			}
			return;
		}
	}

	/** Hot, clear summer days: now and then dry lightning hits grassland near a player. */
	public static void maybeDryLightning(ServerLevel level, ServerPlayer player, RandomSource random) {
		boolean savanna = drySavanna(level, player.blockPosition());
		if (level.isRaining() || !SeasonsConfig.INSTANCE.wildfires || !SeasonClock.isActive()) {
			return;
		}
		if (!savanna && (!dryConditions(level) || SeasonClock.summerDryness() < 0.45f)) {
			return;
		}
		// Called every 20 ticks; an in-game hour is 1000 ticks. Savanna grass fires are much more common.
		if (random.nextFloat() >= SeasonsConfig.INSTANCE.dryLightningChancePerHour * (savanna ? 3f : 1f) / 50f) {
			return;
		}
		int x = player.getBlockX() + random.nextInt(161) - 80;
		int z = player.getBlockZ() + random.nextInt(161) - 80;
		if (Math.abs(x - player.getBlockX()) < 24 && Math.abs(z - player.getBlockZ()) < 24) {
			return; // never right on top of the player
		}
		if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
			return;
		}
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
		if (!level.getBlockState(top.below()).is(Blocks.GRASS_BLOCK) || Climate.temperature(level, top) < 0.5f
			|| Climate.zone(level, top) == ClimateZone.TROPICAL) {
			return;
		}
		LightningBolt bolt = Mobs.<LightningBolt>as(Mobs.LIGHTNING_BOLT).create(level, EntitySpawnReason.EVENT);
		if (bolt != null) {
			bolt.snapTo(Vec3.atBottomCenterOf(top));
			level.addFreshEntity(bolt);
			tryIgnite(level, top);
			Deeds.add(player, "dry_lightning", 1);
		}
	}
}
