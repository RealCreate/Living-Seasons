package net.livingseasons.compat;

import com.mojang.serialization.MapCodec;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.nether.NetherNoise;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.ConditionEvaluator;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;

/**
 * Where bare rock shows on a hillside: always on cliffs, in patches on steep ground, hardly ever on gentle slopes. The game's own
 * "steep" only looks at the north and east sides of hills and knows nothing between grass and rock.
 */
public enum HillsideCondition implements MaterialCondition {
	INSTANCE;

	public static final MapCodec<HillsideCondition> CODEC = MapCodec.unit(INSTANCE);
	private static final double BARE = 1.5;

	@Override
	public MapCodec<HillsideCondition> codec() {
		return CODEC;
	}

	@Override
	public ConditionEvaluator compile(MaterialRuleContext context) {
		long seed = context.getOrCreateRandomFactory(LivingSeasons.id("hillside")).at(0, 0, 0).nextLong();
		return new MaterialRuleContext.LazyXZCondition(context) {
			@Override
			protected boolean compute() {
				// Both are the difference over two blocks.
				double slope = Math.hypot(context.surfaceGradientX(), context.surfaceGradientZ()) / 2;
				if (slope < 0.5 || slope > 2.2) {
					return slope > 1;
				}
				int x = context.blockX(), z = context.blockZ();
				return slope + 0.95 * NetherNoise.at(seed, x / 34.0, z / 34.0) + 0.4 * NetherNoise.at(seed + 1, x / 9.0, z / 9.0) > BARE;
			}
		};
	}
}
