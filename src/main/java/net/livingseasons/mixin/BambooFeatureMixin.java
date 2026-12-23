package net.livingseasons.mixin;

import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.BambooFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bamboo stays out of the streets of our own villages, as trees do. */
@Mixin(BambooFeature.class)
public class BambooFeatureMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void livingseasons$clearOfVillages(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, CallbackInfoReturnable<Boolean> cir) {
		if (VillageRoads.inOwnVillage(level, origin.getX(), origin.getZ())) {
			cir.setReturnValue(false);
		}
	}
}
