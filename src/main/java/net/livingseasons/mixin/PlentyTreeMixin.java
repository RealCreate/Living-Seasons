package net.livingseasons.mixin;

import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The trees and giant flowers of Biomes O' Plenty, if it is installed, stay off roads, runestones and the streets of our own villages, as all others do. */
@Pseudo
@Mixin(targets = {"biomesoplenty.worldgen.feature.tree.BOPTreeFeature", "biomesoplenty.worldgen.feature.misc.HugeFlowerFeature",
	"biomesoplenty.worldgen.feature.misc.HugeCloverFeature", "biomesoplenty.worldgen.feature.misc.BigPumpkinFeature"}, remap = false)
public class PlentyTreeMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true, require = 0)
	private void livingseasons$clearOfRoads(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, CallbackInfoReturnable<Boolean> cir) {
		// The widest trunks are four blocks wide around the middle.
		if (!VillageRoads.mayGrow(level, origin, -1, 2)) {
			cir.setReturnValue(false);
		}
	}
}
