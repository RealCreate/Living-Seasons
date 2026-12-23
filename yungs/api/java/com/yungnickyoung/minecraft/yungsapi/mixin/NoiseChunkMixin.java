package com.yungnickyoung.minecraft.yungsapi.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.aquiferoverride.OverriddenAquifer;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier.EnhancedBeardifier;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier.EnhancedBeardifierData;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin {
    /**
     * Modify water/lava from aquifers in positions that are also carved by EnhancedTerrainAdaptations.
     * Note that this only ends up being applied if the EnhancedTerrainAdaptation has the "aquifer_override" property set.
     */
    @ModifyExpressionValue(method = "<init>", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/Aquifer$Config;create(Lnet/minecraft/world/level/levelgen/densityfunction/DensitySamplerSet;Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;)Lnet/minecraft/world/level/levelgen/Aquifer;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/Aquifer;createDisabled(Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;)Lnet/minecraft/world/level/levelgen/Aquifer;")})
    private Aquifer yungsapi_overrideAquifer(Aquifer original, @Local(argsOnly = true) ContextMap samplerFields) {
        Beardifier beardifier = samplerFields.get(Beardifier.CONTEXT_KEY);
        EnhancedBeardifier enhanced = beardifier == null ? null : ((EnhancedBeardifierData) beardifier).yungsapi_getEnhanced();
        return enhanced != null && enhanced.overridesAquifers() ? new OverriddenAquifer(original, enhanced) : original;
    }
}
