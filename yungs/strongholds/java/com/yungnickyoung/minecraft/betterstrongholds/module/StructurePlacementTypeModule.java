package com.yungnickyoung.minecraft.betterstrongholds.module;

import com.yungnickyoung.minecraft.betterstrongholds.BetterStrongholdsCommon;
import com.yungnickyoung.minecraft.betterstrongholds.world.placement.BetterStrongholdsPlacement;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructurePlacementCodec;

@AutoRegister(BetterStrongholdsCommon.MOD_ID)
public class StructurePlacementTypeModule {
    @AutoRegister("stronghold")
    public static final StructurePlacementCodec BETTER_STRONGHOLD_PLACEMENT = new StructurePlacementCodec(BetterStrongholdsPlacement.CODEC);
}
