package com.yungnickyoung.minecraft.betteroceanmonuments.module;

import com.yungnickyoung.minecraft.betteroceanmonuments.BetterOceanMonumentsCommon;
import com.yungnickyoung.minecraft.betteroceanmonuments.world.processor.*;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterOceanMonumentsCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("air_processor")
    public static StructureProcessorCodec AIR_PROCESSOR = new StructureProcessorCodec(AirProcessor.CODEC);

    @AutoRegister("waterlog_processor")
    public static StructureProcessorCodec WATERLOG_PROCESSOR = new StructureProcessorCodec(WaterlogProcessor.CODEC);

    @AutoRegister("random_prismarine_slab_decoration_processor")
    public static StructureProcessorCodec RANDOM_PRISMARINE_SLAB_DECORATION_PROCESSOR = new StructureProcessorCodec(RandomPrismarineSlabDecorationProcessor.CODEC);

    @AutoRegister("random_dark_prismarine_slab_decoration_processor")
    public static StructureProcessorCodec RANDOM_DARK_PRISMARINE_SLAB_DECORATION_PROCESSOR = new StructureProcessorCodec(RandomDarkPrismarineSlabDecorationProcessor.CODEC);

    @AutoRegister("structure_void_processor")
    public static StructureProcessorCodec STRUCTURE_VOID_PROCESSOR = new StructureProcessorCodec(StructureVoidProcessor.CODEC);

    @AutoRegister("sand_gravel_processor")
    public static StructureProcessorCodec SAND_GRAVEL_PROCESSOR = new StructureProcessorCodec(SandGravelProcessor.CODEC);

    @AutoRegister("random_oxidization_processor")
    public static StructureProcessorCodec RANDOM_OXIDIZATION_PROCESSOR = new StructureProcessorCodec(RandomOxidizationProcessor.CODEC);

    @AutoRegister("seagrass_processor")
    public static StructureProcessorCodec SEAGRASS_PROCESSOR = new StructureProcessorCodec(SeagrassProcessor.CODEC);

    @AutoRegister("random_sponge_processor")
    public static StructureProcessorCodec SPONGE_PROCESSOR = new StructureProcessorCodec(RandomSpongeProcessor.CODEC);

    @AutoRegister("leg_processor")
    public static StructureProcessorCodec LEG_PROCESSOR = new StructureProcessorCodec(LegProcessor.CODEC);
}
