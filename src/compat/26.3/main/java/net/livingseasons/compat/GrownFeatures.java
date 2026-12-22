package net.livingseasons.compat;

import com.mojang.serialization.MapCodec;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.rocks.RockPlacer;
import net.livingseasons.worldgen.trees.TreePlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Our tree and rock features. Since Minecraft 26.3 a feature is a record that carries its own settings. */
public final class GrownFeatures {
	private GrownFeatures() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("tree"), Tree.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, LivingSeasons.id("rock"), Rock.CODEC);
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
