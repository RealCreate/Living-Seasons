package com.yungnickyoung.minecraft.betterendisland.module;

import com.yungnickyoung.minecraft.betterendisland.BetterEndIslandCommon;
import com.yungnickyoung.minecraft.betterendisland.world.processor.BlockReplaceProcessor;
import com.yungnickyoung.minecraft.betterendisland.world.processor.DragonEggProcessor;
import com.yungnickyoung.minecraft.betterendisland.world.processor.ObsidianProcessor;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterEndIslandCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("block_replace_processor")
    public static StructureProcessorCodec BLOCK_REPLACE_PROCESSOR = new StructureProcessorCodec(BlockReplaceProcessor.CODEC);

    @AutoRegister("obsidian_processor")
    public static StructureProcessorCodec OBSIDIAN_PROCESSOR = new StructureProcessorCodec(ObsidianProcessor.CODEC);

    @AutoRegister("dragon_egg_processor")
    public static StructureProcessorCodec DRAGON_EGG_PROCESSOR = new StructureProcessorCodec(DragonEggProcessor.CODEC);
}
