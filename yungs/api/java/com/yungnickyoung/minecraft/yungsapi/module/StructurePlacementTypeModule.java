package com.yungnickyoung.minecraft.yungsapi.module;

import com.yungnickyoung.minecraft.yungsapi.YungsApiCommon;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructurePlacementCodec;
import com.yungnickyoung.minecraft.yungsapi.world.structure.placement.EnhancedRandomSpread;

@AutoRegister(YungsApiCommon.MOD_ID)
public class StructurePlacementTypeModule {
    @AutoRegister("enhanced_random_spread")
    public static final StructurePlacementCodec ENHANCED_RANDOM_SPREAD =
            new StructurePlacementCodec(EnhancedRandomSpread.CODEC);
}
