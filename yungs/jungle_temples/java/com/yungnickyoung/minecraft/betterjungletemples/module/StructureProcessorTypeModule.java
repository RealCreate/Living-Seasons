package com.yungnickyoung.minecraft.betterjungletemples.module;

import com.yungnickyoung.minecraft.betterjungletemples.BetterJungleTemplesCommon;
import com.yungnickyoung.minecraft.betterjungletemples.services.Services;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.BlastFurnaceProcessor;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.BlockReplaceProcessor;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.CaveVineDecorationProcessor;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.EmptyDispenserProcessor;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.FireballDispenserProcessor;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.PillarProcessor;
import com.yungnickyoung.minecraft.betterjungletemples.world.processor.TorchProcessor;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterJungleTemplesCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("pillar_processor")
    public static StructureProcessorCodec PILLAR_PROCESSOR = new StructureProcessorCodec(PillarProcessor.CODEC);

    @AutoRegister("block_replace_processor")
    public static StructureProcessorCodec BLOCK_REPLACE_PROCESSOR = new StructureProcessorCodec(BlockReplaceProcessor.CODEC);

    @AutoRegister("empty_dispenser_processor")
    public static StructureProcessorCodec EMPTY_DISPENSER_PROCESSOR = new StructureProcessorCodec(EmptyDispenserProcessor.CODEC);

    @AutoRegister("fireball_dispenser_processor")
    public static StructureProcessorCodec FIREBALL_DISPENSER_PROCESSOR = new StructureProcessorCodec(FireballDispenserProcessor.CODEC);

    @AutoRegister("cave_vine_decoration_processor")
    public static StructureProcessorCodec CAVE_VINE_DECORATION_PROCESSOR = new StructureProcessorCodec(CaveVineDecorationProcessor.CODEC);

    @AutoRegister("torch_processor")
    public static StructureProcessorCodec TORCH_PROCESSOR = new StructureProcessorCodec(TorchProcessor.CODEC);

    @AutoRegister("blast_furnace_processor")
    public static StructureProcessorCodec BLAST_FURNACE_PROCESSOR = new StructureProcessorCodec(BlastFurnaceProcessor.CODEC);

    @AutoRegister("item_frame_processor")
    public static StructureProcessorCodec ITEM_FRAME_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.itemFrameProcessorCodec());
}
