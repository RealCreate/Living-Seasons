package net.livingseasons.client.distant;

import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.client.ClientSeasons;
import net.livingseasons.client.LeafTint;
import net.livingseasons.client.SeasonalColors;
import net.livingseasons.client.SeasonalLeaves;
import net.livingseasons.mixin.BiomeAccessor;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.livingseasons.world.ClimateZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a block of far land looks like in this season. It follows the rules that {@link net.livingseasons.world.CatchUp}
 * has for real land, so that both look the same where they meet. Called on the threads of Distant Horizons.
 */
final class DistantColors {
	private static final int SNOW = 0xFFF4F9FB;
	private static final int ICE = 0xFF9DBDF2;
	/** The average gray of water. */
	private static final int WATER = 0xFFB0B0B0;
	private static final int BARE = 0xFF7D6A54;
	/** Ice from last winter is gone above this temperature, and snow a little earlier. */
	private static final float THAW = 0.25f;
	private static final float SNOW_THAW = Climate.FREEZING + 0.02f;
	/** Over how many degrees the first patches of snow grow together. */
	private static final float PATCHY = 0.08f;

	private static final Set<Block> GRASSES = Set.of(Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN, Blocks.BUSH, Blocks.SUGAR_CANE);
	/** The average gray of the top of a grass block, taken from the first one that is drawn. */
	private static volatile int grassTexture = 0xFF939393;

	/** Rivers have the climate of the land around them. The last land biome that was drawn in each 64 by 64 blocks. */
	private static final Map<Long, Biome> LAND = new ConcurrentHashMap<>();

	private static final Map<Biome, Boolean> BEACHES = new ConcurrentHashMap<>();

	private DistantColors() {
	}

	static void forget() {
		LAND.clear();
		BEACHES.clear();
	}

	/** Where a thread is in the column of blocks it is drawing, from the top down. */
	private static final class Column {
		private IDhApiFullDataSource source;
		/** What {@link #landNear} found in the source. */
		private Biome land;
		private int x, y, z;
		private boolean open;
		private boolean openBelow;

		/** Whether nothing solid lies above this block. */
		private boolean enter(IDhApiFullDataSource source, int x, int y, int z, BlockState state) {
			if (source != this.source) {
				this.land = null;
			}
			if (source != this.source || x != this.x || z != this.z || y > this.y) {
				this.source = source;
				this.x = x;
				this.z = z;
				this.open = true;
			} else if (y < this.y) {
				this.open = this.openBelow;
			}
			this.y = y;
			this.openBelow = this.open && (state.is(Blocks.SNOW) || state.getBlock() instanceof LeavesBlock || state.canBeReplaced() && state.getFluidState().isEmpty());
			return this.open;
		}

		/** The block below a layer of snow. Their interface does not say how wide a column is, so this tries each width until the snow is there. */
		private @Nullable BlockState under(int x, int y, int z) {
			int width = this.source.getWidthInDataColumns();
			for (int size = 1; size <= 64; size *= 2) {
				List<DhApiTerrainDataPoint> column = this.source.getApiDataPointColumn(Math.floorMod(x, width * size) / size, Math.floorMod(z, width * size) / size);
				for (int i = 0; column != null && i < column.size(); i++) {
					DhApiTerrainDataPoint point = column.get(i);
					if (y >= point.bottomYBlockPos && y < point.topYBlockPos && point.blockStateWrapper.getWrappedMcObject() instanceof BlockState snow && snow.is(Blocks.SNOW)) {
						for (DhApiTerrainDataPoint below : column) {
							if (below.topYBlockPos == point.bottomYBlockPos) {
								return below.blockStateWrapper.getWrappedMcObject() instanceof BlockState state ? state : null;
							}
						}
					}
				}
			}
			return null;
		}

		/** Land may not have been drawn yet when its river is. Then this looks for some in the same piece of far land. */
		private Biome landNear(Biome river) {
			if (this.land == null) {
				this.land = river;
				int width = this.source.getWidthInDataColumns();
				for (int i = 0; i < 25 && this.land == river; i++) {
					List<DhApiTerrainDataPoint> column = this.source.getApiDataPointColumn((i % 5 * 2 + 1) * width / 10, (i / 5 * 2 + 1) * width / 10);
					for (int j = column == null ? 0 : column.size(); --j >= 0 && this.land == river; ) {
						Biome biome = column.get(j).biomeWrapper == null ? null : biome(column.get(j).biomeWrapper);
						if (biome != null && isLand(biome)) {
							this.land = biome;
						}
					}
				}
			}
			return this.land;
		}
	}

	private static boolean isLand(Biome biome) {
		ClimateZone zone = ClimateZone.of(biome);
		return biome.hasPrecipitation() && zone != ClimateZone.COASTAL && zone != ClimateZone.RIVER;
	}

	private static final ThreadLocal<Column> COLUMN = ThreadLocal.withInitial(Column::new);

	/**
	 * @param normal  the color without seasons
	 * @param texture the average color of the block's texture
	 * @param tint    the tint of the biome, white for a block without one
	 */
	static int color(BlockState state, Biome biome, IDhApiFullDataSource source, int x, int y, int z, int normal, int texture, int tint) {
		boolean open = COLUMN.get().enter(source, x, y, z, state);
		Biome climate = climate(biome, source, x, z);
		BlockPos pos = new BlockPos(x, y, z);
		int color = grown(state, climate, pos, normal, texture, tint);
		if (!open || !biome.hasPrecipitation()) {
			return color;
		}
		ClimateZone zone = ClimateZone.of(climate);
		float temperature = temperature(climate, zone, pos.above());
		if (state.is(Blocks.SNOW)) {
			if (temperature <= SNOW_THAW) {
				return normal;
			}
			BlockState under = COLUMN.get().under(x, y, z);
			LeafTint leaves = under == null ? null : SeasonalColors.TINTS.get(under.getBlock());
			if (leaves != null) {
				// A leaf texture is about as gray as that of grass.
				return grown(under, climate, pos, normal, grassTexture, climate.getFoliageColor());
			}
			return ARGB.multiply(grassTexture, SeasonalColors.grass(new Air(climate), pos, climate.getGrassColor(x, z)));
		}
		if (state.is(Blocks.ICE) || state.is(ModBlocks.THIN_ICE)) {
			return temperature > THAW || !freezes(biome, zone) ? ARGB.multiply(WATER, ARGB.opaque(climate.getWaterColor())) : normal;
		}
		if (state.getFluidState().is(Fluids.WATER)) {
			return freezes(biome, zone) && temperature < -0.05f ? ICE : color;
		}
		float cover = (Climate.FREEZING - temperature) / PATCHY;
		if (cover <= 0f || cover < 1f && cover < SeasonalColors.patches(pos, 4)) {
			return color;
		}
		// The sides of a tree show too, and those stay dark.
		return state.getBlock() instanceof LeavesBlock ? ARGB.srgbLerp(0.65f, color, SNOW) : SNOW;
	}

	/** Whether water ever freezes here. The sea at a snowy beach stays open, as on real land. */
	private static boolean freezes(Biome biome, ClimateZone zone) {
		return ClimateZone.of(biome) == ClimateZone.RIVER ? zone.riversFreeze() : zone.lakesFreeze() && !BEACHES.computeIfAbsent(biome, DistantColors::isBeach);
	}

	private static boolean isBeach(Biome biome) {
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && level.registryAccess().lookupOrThrow(Registries.BIOME).wrapAsHolder(biome).is(BiomeTags.IS_BEACH);
	}

	/** Leaves and grass in the color of the season. */
	private static int grown(BlockState state, Biome climate, BlockPos pos, int normal, int texture, int tint) {
		Air air = new Air(climate);
		if (GRASSES.contains(state.getBlock())) {
			if (state.is(Blocks.GRASS_BLOCK)) {
				grassTexture = texture;
			}
			return ARGB.multiply(texture, SeasonalColors.grass(air, pos, tint));
		}
		LeafTint season = SeasonalColors.TINTS.get(state.getBlock());
		if (season == null) {
			return normal;
		}
		if (SeasonalColors.isBare(state, air, pos)) {
			return BARE;
		}
		int color = season.color(state, air, pos, tint);
		SeasonalLeaves.Look look = SeasonalColors.seasonalLook(state, air, pos);
		if (look == null) {
			return ARGB.multiply(texture, color);
		}
		float bright = look.brightness();
		return ARGB.color(255, Math.round(ARGB.red(color) * bright), Math.round(ARGB.green(color) * bright), Math.round(ARGB.blue(color) * bright));
	}

	private static float temperature(Biome biome, ClimateZone zone, BlockPos pos) {
		int sea = ClientSeasons.seaLevel();
		// Biomes only add the season themselves when the game's own threads ask.
		return ((BiomeAccessor) (Object) biome).livingseasons$getTemperature(pos, sea)
			+ SeasonClock.temperatureOffset(zone, biome.getBaseTemperature(), pos.getY(), sea);
	}

	private static Biome climate(Biome biome, IDhApiFullDataSource source, int x, int z) {
		int cx = x >> 6;
		int cz = z >> 6;
		if (ClimateZone.of(biome) != ClimateZone.RIVER) {
			if (isLand(biome)) {
				LAND.putIfAbsent(cell(cx, cz), biome);
			}
			return biome;
		}
		for (int ring = 0; ring <= 2; ring++) {
			for (int dx = -ring; dx <= ring; dx++) {
				for (int dz = -ring; dz <= ring; dz++) {
					Biome land = Math.max(Math.abs(dx), Math.abs(dz)) == ring ? LAND.get(cell(cx + dx, cz + dz)) : null;
					if (land != null) {
						return land;
					}
				}
			}
		}
		return COLUMN.get().landNear(biome);
	}

	/** The biome of a block of theirs. */
	static @Nullable Biome biome(IDhApiBiomeWrapper wrapper) {
		Object biome = wrapper.getWrappedMcObject();
		return (biome instanceof Holder<?> holder ? holder.value() : biome) instanceof Biome found ? found : null;
	}

	private static long cell(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	/** Enough of a world for the season colors: one biome everywhere and no blocks. */
	private record Air(Biome biome) implements BlockAndTintGetter {
		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			if (resolver == SeasonalColors.CLIMATE_RESOLVER) {
				return SeasonalColors.climate(this.biome);
			}
			return resolver.getColor(this.biome, pos.getX(), pos.getZ());
		}

		@Override
		public CardinalLighting cardinalLighting() {
			return EMPTY.cardinalLighting();
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return EMPTY.getLightEngine();
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return Blocks.AIR.defaultBlockState();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return Fluids.EMPTY.defaultFluidState();
		}

		@Override
		public int getHeight() {
			return EMPTY.getHeight();
		}

		@Override
		public int getMinY() {
			return EMPTY.getMinY();
		}
	}
}
