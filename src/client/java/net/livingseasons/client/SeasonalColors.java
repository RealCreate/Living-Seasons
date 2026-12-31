package net.livingseasons.client;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.livingseasons.world.ClimateZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Season tints for leaves and grass. Pure arithmetic on top of the vanilla color, so it costs almost nothing
 * during chunk building. Colors are only recomputed when chunks are rebuilt (see {@link ClientSeasons}).
 */
public final class SeasonalColors {
	private SeasonalColors() {
	}

	/**
	 * Blended climate: biome base temperature in red (0-255 = 0.0-2.55), how strongly trees feel the
	 * seasons in green (0-255 = 0-1). Rivers use the climate of the land around them.
	 */
	public static final ColorResolver CLIMATE_RESOLVER = (biome, x, z) -> {
		Biome local = biome;
		ClientLevel level = Minecraft.getInstance().level;
		if (level != null && ClimateZone.of(biome) == ClimateZone.RIVER) {
			local = Climate.localBiome(level, BlockPos.containing(x, level.getSeaLevel() + 1, z)).value();
		}
		return climate(local);
	};

	/** What {@link #CLIMATE_RESOLVER} says for a biome. */
	public static int climate(Biome biome) {
		int t = Math.clamp(Math.round(biome.getBaseTemperature() * 100f), 0, 255);
		return ARGB.color(255, t, Math.round(ClimateZone.of(biome).leafSwing * 255f), 0);
	}

	/** The seasonal tint of each leaf block that has one. Filled in by BlockColorsMixin. */
	public static final Map<Block, LeafTint> TINTS = new ConcurrentHashMap<>();

	private static final int YELLOW = 0xFFF0B838;
	private static final int ORANGE = 0xFFE88428;
	private static final int RED = 0xFFC84626;
	private static final int BROWN = 0xFF8A5A34;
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

	/** Where in its fall this spot is, see {@link SeasonClock#leafStage}. */
	private static float stage(BlockAndTintGetter level, BlockPos pos, float jitter) {
		int climate = level.getBlockTint(pos, CLIMATE_RESOLVER);
		return SeasonClock.leafStage(pos.getY(), ClientSeasons.seaLevel(), jitter, ARGB.green(climate) / 255f, ARGB.red(climate) / 100f);
	}

	// --- Leaves that turn in fall ---

	/** Soft patches a few blocks wide, 0..1, so colors change in clumps and not block by block. */
	public static float patches(BlockPos pos, int salt) {
		final float size = 3f;
		float x = pos.getX() / size;
		float y = pos.getY() / size;
		float z = pos.getZ() / size;
		int x0 = Mth.floor(x);
		int y0 = Mth.floor(y);
		int z0 = Mth.floor(z);
		float fx = (float) Mth.smoothstep(x - x0);
		float fy = (float) Mth.smoothstep(y - y0);
		float fz = (float) Mth.smoothstep(z - z0);
		int s = salt * 7919;
		float v = Mth.lerp(fy,
			Mth.lerp(fz, Mth.lerp(fx, SeasonClock.hash01(x0 + s, y0, z0), SeasonClock.hash01(x0 + 1 + s, y0, z0)),
				Mth.lerp(fx, SeasonClock.hash01(x0 + s, y0, z0 + 1), SeasonClock.hash01(x0 + 1 + s, y0, z0 + 1))),
			Mth.lerp(fz, Mth.lerp(fx, SeasonClock.hash01(x0 + s, y0 + 1, z0), SeasonClock.hash01(x0 + 1 + s, y0 + 1, z0)),
				Mth.lerp(fx, SeasonClock.hash01(x0 + s, y0 + 1, z0 + 1), SeasonClock.hash01(x0 + 1 + s, y0 + 1, z0 + 1))));
		// Smooth noise huddles around the middle; spread it out so every color shows up.
		return Math.clamp((v - 0.5f) * 1.9f + 0.5f, 0f, 1f);
	}

	/** 0 = still its summer color, 1 = fully turned. Some patches of a tree start earlier than others. */
	private static float turned(float stage, BlockPos pos) {
		if (stage < 0.1f) {
			return 0f;
		}
		return Math.clamp((stage - 0.1f - 0.35f * patches(pos, 1)) / 0.4f, 0f, 1f);
	}

	/** The seasonal copy of the leaf texture to draw here, or null to keep the original. */
	public static SeasonalLeaves.@Nullable Look seasonalLook(BlockState state, BlockAndTintGetter level, BlockPos pos) {
		SeasonalLeaves.Look look = SeasonalLeaves.look(state.getBlock());
		if (look == null || !look.ready() || !enabled()) {
			return null;
		}
		return turned(stage(level, pos, jitter(pos)), pos) > 0f || look.poplar && poplarSpring(level, pos) > 0f ? look : null;
	}

	/** Color for a leaf block that turns in fall. {@code base} is its vanilla tint, white if it has none. */
	public static int leaves(BlockState state, BlockAndTintGetter level, BlockPos pos, int base) {
		SeasonalLeaves.Look look = SeasonalLeaves.look(state.getBlock());
		if (look == null || !enabled()) {
			return base;
		}
		float stage = stage(level, pos, jitter(pos));
		float turned = look.ready() ? turned(stage, pos) : 0f;
		if (turned <= 0f) {
			if (look.poplar) {
				// Poplars are always in their fall colors in vanilla. In spring they come out in a fresh green.
				float green = look.ready() ? poplarSpring(level, pos) : 0f;
				return green > 0f ? ARGB.srgbLerp(green, look.matching(base), FRESH_GREEN) : base;
			}
			// Fresh spring leaves.
			return stage < 0f && base != -1 ? ARGB.srgbLerp(0.35f * SeasonClock.springFreshness() * (1f - unearthly(base)), base, FRESH_GREEN) : base;
		}
		int[] fall = look.fall;
		float along = Math.clamp(patches(pos, 2) + jitter(pos) * 2f, 0f, 1f) * (fall.length - 1);
		int i = Math.min(fall.length - 2, (int) along);
		int target = ARGB.srgbLerp(along - i, fall[i], fall[i + 1]);
		// Through the tree's first color, so green never fades to red by way of mud.
		int color = turned < 0.45f ? ARGB.srgbLerp(turned / 0.45f, look.matching(base), fall[0])
			: ARGB.srgbLerp((turned - 0.45f) / 0.55f, fall[0], target);
		// The last leaves dry out before they drop.
		return ARGB.srgbLerp(Math.clamp((stage - 0.85f) * 1.5f, 0f, 0.3f), color, BROWN);
	}

	private static float poplarSpring(BlockAndTintGetter level, BlockPos pos) {
		float swing = ARGB.green(level.getBlockTint(pos, CLIMATE_RESOLVER)) / 255f;
		// Gone by early summer, patch by patch.
		return Math.clamp((0.3f - SeasonClock.phase()) / 0.08f - patches(pos, 3) * 0.5f, 0f, 1f) * 0.75f * swing;
	}

	// --- Evergreens: they change color but keep their leaves ---

	private static final int SPRUCE_TIPS = 0xFF8FCB62;
	private static final int SPRUCE_FROST = 0xFF86AEB4;
	private static final int SPRUCE_FALL = 0xFF8C9A4C;
	private static final int JUNGLE_WET = 0xFF35C81E;
	private static final int JUNGLE_DRY = 0xFFD0CC44;
	private static final int ACACIA_DRY = 0xFFFFD45A;
	private static final int MANGROVE_OLD = 0xFFE0A23C;

	/** Spruce: bright new tips in spring, olive in fall, frosted blue-green in the cold. */
	public static int spruce(BlockAndTintGetter level, BlockPos pos, int base) {
		if (!enabled()) {
			return base;
		}
		float swing = ARGB.green(level.getBlockTint(pos, CLIMATE_RESOLVER)) / 255f;
		float cold = SeasonClock.coldness(pos.getY(), ClientSeasons.seaLevel());
		int color = ARGB.srgbLerp(0.5f * SeasonClock.springFreshness() * patches(pos, 1) * swing, base, SPRUCE_TIPS);
		if (SeasonClock.coolingHalf()) {
			float fall = Math.clamp(1f - Math.abs(cold - 0.4f) / 0.4f, 0f, 1f);
			color = ARGB.srgbLerp(0.45f * fall * (0.4f + 0.6f * patches(pos, 2)) * swing, color, SPRUCE_FALL);
		}
		return ARGB.srgbLerp(0.6f * Math.clamp((cold - 0.5f) / 0.45f, 0f, 1f) * swing, color, SPRUCE_FROST);
	}

	/** Jungle: deep green in the summer monsoon, paler and yellower in the dry winter months. */
	public static int jungle(BlockPos pos, int base) {
		if (!enabled()) {
			return base;
		}
		float wet = Mth.cos((SeasonClock.phase() - 0.4f) * Mth.TWO_PI);
		return wet > 0f ? ARGB.srgbLerp(0.3f * wet, base, JUNGLE_WET)
			: ARGB.srgbLerp(-wet * (0.2f + 0.35f * patches(pos, 1)), base, JUNGLE_DRY);
	}

	/** Acacia: golden in the dry season, green when the rain comes. */
	public static int acacia(BlockPos pos, int base) {
		if (!enabled()) {
			return base;
		}
		float dry = Mth.cos((SeasonClock.phase() - 0.5f) * Mth.TWO_PI);
		return dry > 0f ? ARGB.srgbLerp(dry * (0.4f + 0.45f * patches(pos, 1)), base, ACACIA_DRY)
			: ARGB.srgbLerp(-dry * 0.3f, base, FRESH_GREEN);
	}

	/** Mangroves drop their oldest leaves in the dry months: yellow patches in an evergreen crown. */
	public static int mangrove(BlockPos pos, int base) {
		if (!enabled()) {
			return base;
		}
		float dry = Math.max(0f, Mth.cos((SeasonClock.phase() - 0.85f) * Mth.TWO_PI));
		return ARGB.srgbLerp(dry * 0.75f * Math.clamp(patches(pos, 1) * 2f - 0.8f, 0f, 1f), base, MANGROVE_OLD);
	}

	/** Savannas: straw-colored in the dry season (summer and fall), lush in the wet season. */
	private static int savannaGrass(int base) {
		float p = SeasonClock.phase();
		// Dry peaks around the end of summer; wettest around the end of winter.
		float dry = 0.5f + 0.5f * Mth.cos((p - 0.45f) * Mth.TWO_PI);
		if (dry > 0.5f) {
			return ARGB.srgbLerp((dry - 0.5f) * 0.9f, base, STRAW);
		}
		return ARGB.srgbLerp((0.5f - dry) * 0.5f, base, FRESH_GREEN);
	}

	/** 1 for the turquoise and violet of the fairy tale biomes, 0 for any natural green. Green mixed into those turns to mud. */
	private static float unearthly(int color) {
		return Math.clamp((ARGB.blue(color) / Math.max(1f, ARGB.green(color)) - 0.77f) * 10f, 0f, 1f);
	}

	public static int grass(BlockAndTintGetter level, BlockPos pos, int base) {
		if (!enabled()) {
			return base;
		}
		float unearthly = unearthly(base);
		return unearthly >= 1f ? base : ARGB.srgbLerp(unearthly, naturalGrass(level, pos, base), base);
	}

	private static int naturalGrass(BlockAndTintGetter level, BlockPos pos, int base) {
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
			float stage = stage(level, pos, 0f);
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
	public static boolean isBare(BlockState state, BlockAndTintGetter level, BlockPos pos) {
		if (!SeasonClock.isActive() || !SeasonsConfig.INSTANCE.bareTreesInWinter) {
			return false;
		}
		if (!(state.getBlock() instanceof LeavesBlock) || !Climate.isDeciduous(state) || state.getValue(LeavesBlock.PERSISTENT)) {
			return false;
		}
		return stage(level, pos, jitter(pos)) > 1.05f;
	}
}
