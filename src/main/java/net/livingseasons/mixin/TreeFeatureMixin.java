package net.livingseasons.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft's own trees, in worlds without our terrain, do not grow where a road would cut their trunk, or over a runestone. Ours check this in TreePlacer. */
@Mixin(TreeFeature.class)
public abstract class TreeFeatureMixin {
	@Inject(method = "doPlace", at = @At("HEAD"), cancellable = true)
	private void livingseasons$clearOfRoads(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) WorldGenLevel level, @Local(argsOnly = true) BlockPos origin) {
		// Wide trunks also take the next block to the east and south.
		if (!VillageRoads.mayGrow(level, origin, 0, 1)) {
			cir.setReturnValue(false);
		}
	}
}
