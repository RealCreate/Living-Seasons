package com.yungnickyoung.minecraft.betterfortresses.module;

import com.yungnickyoung.minecraft.betterfortresses.BetterFortressesCommon;
import com.yungnickyoung.minecraft.betterfortresses.services.Services;
import com.yungnickyoung.minecraft.betterfortresses.world.processor.BridgeArchProcessor;
import com.yungnickyoung.minecraft.betterfortresses.world.processor.LiquidBlockProcessor;
import com.yungnickyoung.minecraft.betterfortresses.world.processor.NetherWartProcessor;
import com.yungnickyoung.minecraft.betterfortresses.world.processor.PillarProcessor;
import com.yungnickyoung.minecraft.betterfortresses.world.processor.RedSandstoneStairsProcessor;
import com.yungnickyoung.minecraft.betterfortresses.world.processor.StairPillarProcessor;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterFortressesCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("pillar_processor")
    public static StructureProcessorCodec PILLAR_PROCESSOR = new StructureProcessorCodec(PillarProcessor.CODEC);

    @AutoRegister("stair_pillar_processor")
    public static StructureProcessorCodec STAIR_PILLAR_PROCESSOR = new StructureProcessorCodec(StairPillarProcessor.CODEC);

    @AutoRegister("red_sandstone_stairs_processor")
    public static StructureProcessorCodec RED_SANDSTONE_STAIRS_PROCESSOR = new StructureProcessorCodec(RedSandstoneStairsProcessor.CODEC);

    @AutoRegister("bridge_arch_processor")
    public static StructureProcessorCodec BRIDGE_ARCH_PROCESSOR = new StructureProcessorCodec(BridgeArchProcessor.CODEC);

    @AutoRegister("liquid_block_processor")
    public static StructureProcessorCodec LIQUID_BLOCK_PROCESSOR = new StructureProcessorCodec(LiquidBlockProcessor.CODEC);

    @AutoRegister("nether_wart_processor")
    public static StructureProcessorCodec NETHER_WART_PROCESSOR = new StructureProcessorCodec(NetherWartProcessor.CODEC);

    @AutoRegister("item_frame_processor")
    public static StructureProcessorCodec ITEM_FRAME_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.itemFrameProcessorCodec());
}
