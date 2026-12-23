package com.yungnickyoung.minecraft.betterwitchhuts.module;

import com.yungnickyoung.minecraft.betterwitchhuts.BetterWitchHutsCommon;
import com.yungnickyoung.minecraft.betterwitchhuts.world.processor.*;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterWitchHutsCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("leg_processor")
    public static StructureProcessorCodec LEG_PROCESSOR = new StructureProcessorCodec(LegProcessor.CODEC);

    @AutoRegister("fence_leg_processor")
    public static StructureProcessorCodec FENCE_LEG_PROCESSOR = new StructureProcessorCodec(FenceLegProcessor.CODEC);

    @AutoRegister("witch_circle_processor")
    public static StructureProcessorCodec WITCH_CIRCLE_PROCESSOR = new StructureProcessorCodec(WitchCircleProcessor.CODEC);

    @AutoRegister("brewing_stand_processor")
    public static StructureProcessorCodec BREWING_STAND_PROCESSOR = new StructureProcessorCodec(BrewingStandProcessor.CODEC);

    @AutoRegister("potted_mushroom_processor")
    public static StructureProcessorCodec POTTED_MUSHROOM_PROCESSOR = new StructureProcessorCodec(PottedMushroomProcessor.CODEC);
}
