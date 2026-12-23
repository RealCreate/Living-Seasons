package com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.aquiferoverride;

import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier.EnhancedBeardifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import org.jspecify.annotations.Nullable;

/**
 * A chunk's own aquifer, with {@link AquiferOverride}s applied to the fluids it puts near structures that ask for it.
 */
public record OverriddenAquifer(Aquifer original, EnhancedBeardifier enhanced) implements Aquifer {
    @Override
    public @Nullable BlockState computeSubstance(int blockX, int blockY, int blockZ, double density) {
        BlockState state = this.original.computeSubstance(blockX, blockY, blockZ, density);
        if (state == null || state.getFluidState().isEmpty()) {
            return state;
        }
        return this.enhanced.aquiferOverride(blockX, blockY, blockZ).getBlockState(state);
    }

    @Override
    public boolean shouldScheduleFluidUpdate() {
        return this.original.shouldScheduleFluidUpdate();
    }
}
