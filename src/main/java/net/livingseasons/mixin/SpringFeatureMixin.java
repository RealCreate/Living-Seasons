package net.livingseasons.mixin;

import net.livingseasons.worldgen.rivers.RiverCaves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.SpringFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No springs on long open slopes. Water spreads out at every step that it runs down, so on hillsides as long as ours a single spring turns
 * into a cone of water as wide as the mountain, and lava does the same. Waterfalls over a cliff onto level ground stay, and so do springs in
 * caves, except in those that rivers run through.
 */
@Mixin(SpringFeature.class)
public class SpringFeatureMixin {
	/** How far below the place where the water lands the land may go on falling. */
	@Unique
	private static final int DROP = 5;

	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void livingseasons$notOnSlopes(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, CallbackInfoReturnable<Boolean> cir) {
		if (level.getLevel().dimension() != Level.OVERWORLD) {
			return;
		}
		RiverCaves caves = RiverCaves.of(generator, level.getLevel().getChunkSource().randomState());
		if (caves != null && caves.isNear(origin) || livingseasons$runsFar(level, origin)) {
			cir.setReturnValue(false);
		}
	}

	@Unique
	private static boolean livingseasons$runsFar(WorldGenLevel level, BlockPos origin) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			int x = origin.getX() + side.getStepX(), z = origin.getZ() + side.getStepZ();
			int lands = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
			if (lands > origin.getY()) {
				continue;
			}
			Direction across = side.getClockWise();
			for (int far = 3; far <= 12; far += 3) {
				for (int off = -far; off <= far; off += far) {
					int there = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x + far * side.getStepX() + off * across.getStepX(), z + far * side.getStepZ() + off * across.getStepZ());
					if (lands - there >= DROP) {
						return true;
					}
				}
			}
		}
		return false;
	}
}
