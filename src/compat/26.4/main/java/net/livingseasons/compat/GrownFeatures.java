package net.livingseasons.compat;

import com.mojang.serialization.MapCodec;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.end.EndGarden;
import net.livingseasons.worldgen.rocks.RockPlacer;
import net.livingseasons.worldgen.trees.TreePlacer;
import net.livingseasons.worldgen.volcano.VolcanoPlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Our tree and rock features. Since Minecraft 26.3 a feature is a record that carries its own settings. */
public final class GrownFeatures {
	private GrownFeatures() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("tree"), Tree.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("rock"), Rock.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("volcano"), VolcanoGround.CODEC);
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("volcano"), VolcanoFunction.CODEC);
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("rivers"), RiverFunction.CODEC);
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("peaks"), PeakFunction.CODEC);
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("relief"), ReliefFunction.CODEC);
		Registry.register(BuiltInRegistries.MATERIAL_CONDITION_TYPE, LivingSeasons.id("hillside"), HillsideCondition.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("end_ground"), EndGround.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("end_garden"), EndPlants.CODEC);
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("end_land"), EndLandFunction.CODEC);
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("nether"), NetherFunction.CODEC);
	}

	public record Tree(TreePlacer.Config config) implements Feature {
		static final MapCodec<Tree> CODEC = TreePlacer.Config.CODEC.xmap(Tree::new, Tree::config);

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			return TreePlacer.place(level, random, origin, config);
		}
	}

	/** @param shape the function that raises the volcanoes; it knows where they are */
	public record VolcanoGround(Holder<DensityFunction> shape) implements Feature {
		static final MapCodec<VolcanoGround> CODEC = DensityFunction.REFERENCE_CODEC.fieldOf("shape").xmap(VolcanoGround::new, VolcanoGround::shape);

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			return shape.value() instanceof VolcanoFunction f
					&& level.getLevel().getChunkSource().randomState().getSampler(f.forLookup()) instanceof VolcanoFunction.Sampler s
					&& VolcanoPlacer.place(level, s.volcanoes(), origin);
		}
	}

	/** The ground of our End, see {@link EndGarden}. */
	public record EndGround() implements Feature {
		static final MapCodec<EndGround> CODEC = MapCodec.unit(new EndGround());

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			return EndGarden.ground(level, EndLandFunction.land(level.getLevel().getChunkSource().randomState()), random, origin);
		}
	}

	/** What grows in our End. */
	public record EndPlants() implements Feature {
		static final MapCodec<EndPlants> CODEC = MapCodec.unit(new EndPlants());

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			return EndGarden.plants(level, EndLandFunction.land(level.getLevel().getChunkSource().randomState()), random, origin);
		}
	}

	public record Rock(RockPlacer.Config config) implements Feature {
		static final MapCodec<Rock> CODEC = RockPlacer.Config.CODEC.xmap(Rock::new, Rock::config);

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			return RockPlacer.place(level, random, origin, config);
		}
	}
}
