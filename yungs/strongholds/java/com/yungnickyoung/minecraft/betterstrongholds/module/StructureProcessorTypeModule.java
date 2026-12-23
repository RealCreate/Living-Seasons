package com.yungnickyoung.minecraft.betterstrongholds.module;

import com.yungnickyoung.minecraft.betterstrongholds.BetterStrongholdsCommon;
import com.yungnickyoung.minecraft.betterstrongholds.services.Services;
import com.yungnickyoung.minecraft.betterstrongholds.world.processor.*;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterStrongholdsCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("ruin_processor")
    public static StructureProcessorCodec RUIN_PROCESSOR = new StructureProcessorCodec(RuinProcessor.CODEC);

    @AutoRegister("banner_processor")
    public static StructureProcessorCodec BANNER_PROCESSOR = new StructureProcessorCodec(BannerProcessor.CODEC);

    @AutoRegister("ore_processor")
    public static StructureProcessorCodec ORE_PROCESSOR = new StructureProcessorCodec(OreProcessor.CODEC);

    @AutoRegister("rare_block_processor")
    public static StructureProcessorCodec RARE_BLOCK_PROCESSOR = new StructureProcessorCodec(RareBlockProcessor.CODEC);

    @AutoRegister("redstone_processor")
    public static StructureProcessorCodec REDSTONE_PROCESSOR = new StructureProcessorCodec(RedstoneProcessor.CODEC);

    @AutoRegister("leg_processor")
    public static StructureProcessorCodec LEG_PROCESSOR = new StructureProcessorCodec(LegProcessor.CODEC);

    @AutoRegister("end_portal_frame_processor")
    public static StructureProcessorCodec END_PORTAL_FRAME_PROCESSOR = new StructureProcessorCodec(EndPortalFrameProcessor.CODEC);

    @AutoRegister("armorstand_processor")
    public static StructureProcessorCodec ARMORSTAND_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.armorStandProcessorCodec());

    @AutoRegister("itemframe_processor")
    public static StructureProcessorCodec ITEMFRAME_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.itemFrameProcessorCodec());
}
