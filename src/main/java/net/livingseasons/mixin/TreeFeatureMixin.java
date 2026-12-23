package net.livingseasons.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.roads.RoadClearance;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft's own trees, in worlds without our terrain, do not grow where a road would cut their trunk, or on a village's square. Ours check this in TreePlacer. */
@Mixin(TreeFeature.class)
public abstract class TreeFeatureMixin {
	@Inject(method = "doPlace", at = @At("HEAD"), cancellable = true)
	private void livingseasons$clearOfRoads(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) WorldGenLevel level, @Local(argsOnly = true) BlockPos origin) {
		if (!(level instanceof WorldGenRegion)) {
			return;
		}
		if (VillageRoads.onSquare(level, origin.getX(), origin.getZ())) {
			cir.setReturnValue(false);
			return;
		}
		RoadClearance roads = VillageRoads.clearance(level, origin.getX(), origin.getZ(), 1);
		if (roads == null) {
			return;
		}
		// Wide trunks also take the next block to the east and south.
		for (int x = origin.getX(); x <= origin.getX() + 1; x++) {
			for (int z = origin.getZ(); z <= origin.getZ() + 1; z++) {
				for (int up = 0; up < 4; up++) {
					if (roads.cuts(x, origin.getY() + up, z)) {
						cir.setReturnValue(false);
						return;
					}
				}
			}
		}
		if (roads.undermines(origin.getX(), origin.getY() - 1, origin.getZ())) {
			cir.setReturnValue(false);
		}
	}
}
