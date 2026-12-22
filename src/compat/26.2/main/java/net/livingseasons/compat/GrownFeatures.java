package net.livingseasons.compat;

import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.rocks.RockPlacer;
import net.livingseasons.worldgen.trees.TreePlacer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** Our tree and rock features. Before Minecraft 26.3 a feature gets its settings from a separate configuration. */
public final class GrownFeatures {
	private GrownFeatures() {
	}

	public static void register() {
		ColumnCache.register();
		Registry.register(BuiltInRegistries.FEATURE, LivingSeasons.id("tree"), new Tree());
		Registry.register(BuiltInRegistries.FEATURE, LivingSeasons.id("rock"), new Rock());
	}

	public record TreeSettings(TreePlacer.Config config) implements FeatureConfiguration {
	}

	public record RockSettings(RockPlacer.Config config) implements FeatureConfiguration {
	}

	private static final class Tree extends Feature<TreeSettings> {
		Tree() {
			super(TreePlacer.Config.CODEC.xmap(TreeSettings::new, TreeSettings::config).codec());
		}

		@Override
		public boolean place(FeaturePlaceContext<TreeSettings> context) {
			return TreePlacer.place(context.level(), context.random(), context.origin(), context.config().config());
		}
	}

	private static final class Rock extends Feature<RockSettings> {
		Rock() {
			super(RockPlacer.Config.CODEC.xmap(RockSettings::new, RockSettings::config).codec());
		}

		@Override
		public boolean place(FeaturePlaceContext<RockSettings> context) {
			return RockPlacer.place(context.level(), context.random(), context.origin(), context.config().config());
		}
	}
}
