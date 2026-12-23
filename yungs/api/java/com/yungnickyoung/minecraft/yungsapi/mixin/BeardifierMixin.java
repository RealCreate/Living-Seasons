package com.yungnickyoung.minecraft.yungsapi.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.yungnickyoung.minecraft.yungsapi.world.structure.YungJigsawStructure;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.adaptations.EnhancedTerrainAdaptation;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier.EnhancedBeardifier;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier.EnhancedBeardifierData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Injects behavior required for using {@link EnhancedTerrainAdaptation} with {@link YungJigsawStructure}.
 */
@Mixin(Beardifier.class)
@NullMarked
public abstract class BeardifierMixin implements EnhancedBeardifierData {
    @Unique
    private @Nullable EnhancedBeardifier yungsapi_enhanced;

    @WrapMethod(method = "forStructuresInChunk")
    private static Beardifier yungsapi_supportCustomTerrainAdaptations(final StructureManager structureManager, final ChunkPos chunkPos, final Operation<Beardifier> original) {
        Beardifier beardifier = original.call(structureManager, chunkPos);
        EnhancedBeardifier enhanced = EnhancedBeardifier.forStructuresInChunk(structureManager, chunkPos);
        if (enhanced == null) {
            return beardifier;
        }
        // Chunks without vanilla adaptations all share this one, so it must stay empty.
        if (beardifier == Beardifier.EMPTY) {
            beardifier = new Beardifier(List.of(), List.of(), null);
        }
        ((EnhancedBeardifierData) beardifier).yungsapi_setEnhanced(enhanced);
        return beardifier;
    }

    @Inject(method = "sampleVolume", at = @At("RETURN"))
    private void yungsapi_sampleVolume(final SamplerContext context, final DensityBuffer outputBuffer, final DensityVolume volume, final CallbackInfo ci) {
        if (this.yungsapi_enhanced != null) {
            this.yungsapi_enhanced.addTo(outputBuffer, volume);
        }
    }

    @Inject(method = "sampleValue", at = @At("RETURN"), cancellable = true)
    private void yungsapi_sampleValue(final SamplerContext context, final int blockX, final int blockY, final int blockZ, final CallbackInfoReturnable<Float> cir) {
        if (this.yungsapi_enhanced != null) {
            cir.setReturnValue(cir.getReturnValue() + this.yungsapi_enhanced.density(blockX, blockY, blockZ));
        }
    }

    @Override
    public @Nullable EnhancedBeardifier yungsapi_getEnhanced() {
        return this.yungsapi_enhanced;
    }

    @Override
    public void yungsapi_setEnhanced(EnhancedBeardifier enhanced) {
        this.yungsapi_enhanced = enhanced;
    }
}
