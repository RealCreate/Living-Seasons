package com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.aquiferoverride;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseColumn;

/**
 * Turns aquifer fluids into the dimension's solid block.
 */
public class SolidifyAquiferOverride implements AquiferOverride {
    private static final SolidifyAquiferOverride INSTANCE = new SolidifyAquiferOverride();
    public static final MapCodec<SolidifyAquiferOverride> CODEC = MapCodec.unit(() -> INSTANCE);

    @Override
    public AquiferOverrideType<?> type() {
        return AquiferOverrideType.SOLIDIFY;
    }

    @Override
    public BlockState getBlockState(BlockState defaultBlockState) {
        // Since 26.4 the terrain builder replaces this marker with the default block itself.
        return NoiseColumn.SOLID;
    }
}
