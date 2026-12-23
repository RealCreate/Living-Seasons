package com.yungnickyoung.minecraft.yungsapi.mixin;

import com.yungnickyoung.minecraft.yungsapi.module.TagModule;
import com.yungnickyoung.minecraft.yungsapi.util.MixinUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.SteppedColumnClusterFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Basalt columns; the feature got a more general name in 26.x and is only used for those. */
@Mixin(SteppedColumnClusterFeature.class)
public class NoBasaltColumnsInStructuresMixin {
    @Inject(method = "canPlaceAt", at = @At(value = "HEAD"), cancellable = true)
    private void yungsapi_noBasaltColumnsInStructures(WorldGenLevel level, BlockPos.MutableBlockPos cursor, CallbackInfoReturnable<Boolean> cir) {
        if (!(level instanceof WorldGenRegion worldGenRegion)) return;

        if (MixinUtils.isPositionInTaggedStructure(worldGenRegion, cursor, TagModule.NO_BASALT)) {
            cir.setReturnValue(false);
        }
    }
}
