package com.yungnickyoung.minecraft.betterdeserttemples.module;

import com.yungnickyoung.minecraft.betterdeserttemples.BetterDesertTemplesCommon;
import com.yungnickyoung.minecraft.betterdeserttemples.services.Services;
import com.yungnickyoung.minecraft.betterdeserttemples.world.processor.*;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterDesertTemplesCommon.MOD_ID)
public class StructureProcessorModule {
    @AutoRegister("polished_diorite_processor")
    public static StructureProcessorCodec POLISHED_DIORITE_PROCESSOR = new StructureProcessorCodec(PolishedDioriteProcessor.CODEC);

    @AutoRegister("diorite_processor")
    public static StructureProcessorCodec DIORITE_PROCESSOR = new StructureProcessorCodec(DioriteProcessor.CODEC);

    @AutoRegister("sponge_processor")
    public static StructureProcessorCodec SPONGE_PROCESSOR = new StructureProcessorCodec(SpongeProcessor.CODEC);

    @AutoRegister("end_stone_brick_wall_processor")
    public static StructureProcessorCodec END_STONE_BRICK_WALL_PROCESSOR = new StructureProcessorCodec(EndStoneBrickWallProcessor.CODEC);

    @AutoRegister("white_stained_glass_processor")
    public static StructureProcessorCodec WHITE_STAINED_GLASS_PROCESSOR = new StructureProcessorCodec(WhiteStainedGlassProcessor.CODEC);

    @AutoRegister("lime_banner_processor")
    public static StructureProcessorCodec LIME_BANNER_PROCESSOR = new StructureProcessorCodec(LimeBannerProcessor.CODEC);

    @AutoRegister("red_banner_processor")
    public static StructureProcessorCodec RED_BANNER_PROCESSOR = new StructureProcessorCodec(RedBannerProcessor.CODEC);

    @AutoRegister("purpur_pillar_processor")
    public static StructureProcessorCodec PURPUR_PILLAR_PROCESSOR = new StructureProcessorCodec(PurpurPillarProcessor.CODEC);

    @AutoRegister("quartz_pillar_processor")
    public static StructureProcessorCodec QUARTZ_PILLAR_PROCESSOR = new StructureProcessorCodec(QuartzPillarProcessor.CODEC);

    @AutoRegister("acacia_wood_processor")
    public static StructureProcessorCodec ACACIA_WOOD_PROCESSOR = new StructureProcessorCodec(AcaciaWoodProcessor.CODEC);

    @AutoRegister("infested_cracked_stone_bricks_processor")
    public static StructureProcessorCodec INFESTED_CRACKED_STONE_BRICKS_PROCESSOR = new StructureProcessorCodec(InfestedCrackedStoneBricksProcessor.CODEC);

    @AutoRegister("bone_block_processor")
    public static StructureProcessorCodec BONE_BLOCK_PROCESSOR = new StructureProcessorCodec(BoneBlockProcessor.CODEC);

    @AutoRegister("yellow_wool_processor")
    public static StructureProcessorCodec YELLOW_WOOL_PROCESSOR = new StructureProcessorCodec(YellowWoolProcessor.CODEC);

    @AutoRegister("yellow_concrete_processor")
    public static StructureProcessorCodec YELLOW_CONCRETE_PROCESSOR = new StructureProcessorCodec(YellowConcreteProcessor.CODEC);

    @AutoRegister("blue_concrete_processor")
    public static StructureProcessorCodec BLUE_CONCRETE_PROCESSOR = new StructureProcessorCodec(BlueConcreteProcessor.CODEC);

    @AutoRegister("gravel_processor")
    public static StructureProcessorCodec GRAVEL_PROCESSOR = new StructureProcessorCodec(GravelProcessor.CODEC);

    @AutoRegister("torch_processor")
    public static StructureProcessorCodec TORCH_PROCESSOR = new StructureProcessorCodec(TorchProcessor.CODEC);

    @AutoRegister("lit_campfire_processor")
    public static StructureProcessorCodec LIT_CAMPFIRE_PROCESSOR = new StructureProcessorCodec(LitCampfireProcessor.CODEC);

    @AutoRegister("yellow_stained_glass_processor")
    public static StructureProcessorCodec YELLOW_STAINED_GLASS_PROCESSOR = new StructureProcessorCodec(YellowStainedGlassProcessor.CODEC);

    @AutoRegister("orange_stained_glass_processor")
    public static StructureProcessorCodec ORANGE_STAINED_GLASS_PROCESSOR = new StructureProcessorCodec(OrangeStainedGlassProcessor.CODEC);

    @AutoRegister("red_stained_glass_processor")
    public static StructureProcessorCodec RED_STAINED_GLASS_PROCESSOR = new StructureProcessorCodec(RedStainedGlassProcessor.CODEC);

    @AutoRegister("red_wool_processor")
    public static StructureProcessorCodec RED_WOOL_PROCESSOR = new StructureProcessorCodec(RedWoolProcessor.CODEC);

    @AutoRegister("pot_processor")
    public static StructureProcessorCodec POT_PROCESSOR = new StructureProcessorCodec(PotProcessor.CODEC);

    @AutoRegister("armor_stand_processor")
    public static StructureProcessorCodec ARMOR_STAND_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.armorStandProcessorCodec());

    @AutoRegister("item_frame_processor")
    public static StructureProcessorCodec ITEM_FRAME_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.itemFrameProcessorCodec());

    @AutoRegister("pharaoh_processor")
    public static StructureProcessorCodec PHARAOH_PROCESSOR = new StructureProcessorCodec(Services.PROCESSORS.pharaohProcessorCodec());
}
