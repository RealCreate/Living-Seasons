package net.livingseasons.client;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Season tints for leaves and grass. Pure arithmetic on top of the vanilla color, so it costs almost nothing
 * during chunk building. Colors are only recomputed when chunks are rebuilt (see {@link ClientSeasons}).
 */
public final class SeasonalColors {
	private SeasonalColors() {
	}

	/** Blended biome base temperature, encoded in the red channel (0-255 = 0.0-2.55). */
	public static final ColorResolver CLIMATE_RESOLVER = (biome, x, z) -> {
		int t = Math.clamp(Math.round(biome.getBaseTemperature() * 100f), 0, 255);
		return ARGB.color(255, t, 0, 0);
	};

	private static final int YELLOW = 0xFFE0B528;
	private static final int ORANGE = 0xFFDB6A1C;
	private static final int RED = 0xFFB0261A;
	private static final int BROWN = 0xFF8A4F22;
	private static final int FRESH_GREEN = 0xFF7FD04A;
	private static final int STRAW = 0xFFC9B25E;
	private static final int DRY_BROWN = 0xFFA48A4E;

	private static float baseTemperature(BlockAndTintGetter level, BlockPos pos) {
		return ARGB.red(level.getBlockTint(pos, CLIMATE_RESOLVER)) / 100f;
	}

	private static boolean enabled() {
		return SeasonClock.isActive() && SeasonsConfig.INSTANCE.seasonalColors;
	}

	private static float jitter(BlockPos pos) {
		return SeasonClock.leafJitter(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Which autumn color a tree ends up at: groups of blocks (roughly one tree) share it. */
	private static int autumnTarget(Block block, BlockPos pos) {
		if (block == Blocks.BIRCH_LEAVES || block == Blocks.AZALEA_LEAVES || block == Blocks.FLOWERING_AZALEA_LEAVES) {
			return YELLOW;
		}
		if (block == Blocks.DARK_OAK_LEAVES) {
			return BROWN;
		}
		float h = SeasonClock.hash01(pos.getX() >> 2, 0, pos.getZ() >> 2);
		return h < 0.3f ? YELLOW : h < 0.65f ? ORANGE : RED;
	}

	public static int leaves(BlockState state, BlockAndTintGetter level, BlockPos pos, int base) {
		if (!enabled() || !Climate.isDeciduous(state.getBlock())) {
			return base;
		}
		float stage = SeasonClock.leafStage(pos.getY(), ClientSeasons.seaLevel(), jitter(pos));
		if (stage < 0f) {
			// Fresh spring leaves.
			return ARGB.srgbLerp(0.35f * SeasonClock.springFreshness(), base, FRESH_GREEN);
		}
		if (stage < 0.1f) {
			return base;
		}
		int target = autumnTarget(state.getBlock(), pos);
		float s = Math.min(1f, (stage - 0.1f) / 0.9f);
		if (target == YELLOW) {
			return ARGB.srgbLerp(s, base, YELLOW);
		}
		if (s < 0.4f) {
			return ARGB.srgbLerp(s / 0.4f, base, YELLOW);
		}
		if (target == ORANGE || target == BROWN) {
			return ARGB.srgbLerp((s - 0.4f) / 0.6f, YELLOW, target);
		}
		if (s < 0.7f) {
			return ARGB.srgbLerp((s - 0.4f) / 0.3f, YELLOW, ORANGE);
		}
		return ARGB.srgbLerp((s - 0.7f) / 0.3f, ORANGE, RED);
	}

	/** Savannas: straw-colored in the dry season (summer and fall), lush in the wet season. */
	private static int savannaGrass(int base) {
		float p = SeasonClock.phase();
		// Dry peaks around the end of summer; wettest around the end of winter.
		float dry = 0.5f + 0.5f * net.minecraft.util.Mth.cos((p - 0.45f) * net.minecraft.util.Mth.TWO_PI);
		if (dry > 0.5f) {
			return ARGB.srgbLerp((dry - 0.5f) * 0.9f, base, STRAW);
		}
		return ARGB.srgbLerp((0.5f - dry) * 0.5f, base, FRESH_GREEN);
	}

	public static int grass(BlockAndTintGetter level, BlockPos pos, int base) {
		if (!enabled()) {
			return base;
		}
		float temp = baseTemperature(level, pos);
		if (temp >= 1.5f) {
			return savannaGrass(base);
		}
		if (temp < 0.3f || temp >= 0.95f) {
			return base; // cold and tropical biomes keep their own look
		}
		int color = base;
		float dry = SeasonClock.summerDryness() * Math.clamp((temp - 0.45f) / 0.35f, 0f, 1f);
		if (dry > 0f) {
			color = ARGB.srgbLerp(0.55f * dry, color, STRAW);
		}
		if (SeasonClock.coolingHalf()) {
			float stage = SeasonClock.leafStage(pos.getY(), ClientSeasons.seaLevel(), 0f);
			float brown = Math.clamp((stage - 0.2f) * 0.8f, 0f, 0.6f);
			if (brown > 0f) {
				color = ARGB.srgbLerp(brown, color, DRY_BROWN);
			}
		} else {
			float fresh = SeasonClock.springFreshness();
			float stillWinter = Math.clamp((SeasonClock.coldness(pos.getY(), ClientSeasons.seaLevel()) - 0.45f) * 1.5f, 0f, 0.5f);
			color = ARGB.srgbLerp(stillWinter, color, DRY_BROWN);
			color = ARGB.srgbLerp(0.3f * fresh * (1f - stillWinter * 2f), color, FRESH_GREEN);
		}
		return color;
	}

	/** Fallen leaf piles: a mix of autumn colors. */
	public static int leafPile(BlockPos pos) {
		float h = SeasonClock.hash01(pos.getX(), pos.getY(), pos.getZ());
		int c = h < 0.3f ? YELLOW : h < 0.6f ? ORANGE : h < 0.85f ? RED : BROWN;
		// Old piles fade toward brown in winter and spring.
		float fade = SeasonClock.coolingHalf() ? Math.clamp(SeasonClock.coldness(pos.getY(), ClientSeasons.seaLevel()) - 0.6f, 0f, 0.5f) : 0.5f;
		return ARGB.srgbLerp(fade, c, BROWN);
	}

	/** Should these leaves render as bare branches right now? */
	public static boolean isBare(BlockState state, BlockPos pos) {
		if (!SeasonClock.isActive() || !SeasonsConfig.INSTANCE.bareTreesInWinter) {
			return false;
		}
		if (!(state.getBlock() instanceof LeavesBlock) || !Climate.isDeciduous(state.getBlock()) || state.getValue(LeavesBlock.PERSISTENT)) {
			return false;
		}
		return SeasonClock.leafBare(pos.getY(), ClientSeasons.seaLevel(), jitter(pos));
	}
}
