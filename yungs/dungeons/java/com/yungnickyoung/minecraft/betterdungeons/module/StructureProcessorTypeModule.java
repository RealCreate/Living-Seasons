package com.yungnickyoung.minecraft.betterdungeons.module;

import com.yungnickyoung.minecraft.betterdungeons.BetterDungeonsCommon;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.CandleProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.HeadProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.MobSpawnerProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.NetherBlockProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.skeleton_dungeon.RuinedStoneBrickProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.skeleton_dungeon.SkeletonDungeonLegProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.skeleton_dungeon.SkeletonMobSpawnerProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonBannerProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonCeilingLampPropProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonCeilingProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonCeilingPropProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonChestProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonCobblestoneProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonLegProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_dungeon.SmallDungeonOreProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_nether_dungeon.SmallNetherDungeonBannerProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_nether_dungeon.SmallNetherDungeonEntranceStairsProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_nether_dungeon.SmallNetherDungeonHeadProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_nether_dungeon.SmallNetherDungeonLavaBlockProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_nether_dungeon.SmallNetherDungeonLegProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.small_nether_dungeon.SmallNetherDungeonMobSpawner;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieDungeonCubbyProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieDungeonFlowerPotProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieDungeonLegProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieDungeonStairProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieMainStairsProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieMobSpawnerProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieRotProcessor;
import com.yungnickyoung.minecraft.betterdungeons.world.processor.zombie_dungeon.ZombieTombstoneSpawnerProcessor;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;

@AutoRegister(BetterDungeonsCommon.MOD_ID)
public class StructureProcessorTypeModule {
    @AutoRegister("mob_spawner_processor")
    public static StructureProcessorCodec MOB_SPAWNER_PROCESSOR = new StructureProcessorCodec(MobSpawnerProcessor.CODEC);

    @AutoRegister("head_processor")
    public static StructureProcessorCodec HEAD_PROCESSOR = new StructureProcessorCodec(HeadProcessor.CODEC);

    @AutoRegister("nether_block_processor")
    public static StructureProcessorCodec NETHER_BLOCK_PROCESSOR = new StructureProcessorCodec(NetherBlockProcessor.CODEC);

    @AutoRegister("candle_processor")
    public static StructureProcessorCodec CANDLE_PROCESSOR = new StructureProcessorCodec(CandleProcessor.CODEC);

    /* Small dungeons */
    @AutoRegister("small_dungeon_ceiling_prop_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_CEILING_PROP_PROCESSOR = new StructureProcessorCodec(SmallDungeonCeilingPropProcessor.CODEC);

    @AutoRegister("small_dungeon_ceiling_lamp_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_CEILING_LAMP_PROCESSOR = new StructureProcessorCodec(SmallDungeonCeilingLampPropProcessor.CODEC);

    @AutoRegister("small_dungeon_banner_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_BANNER_PROCESSOR = new StructureProcessorCodec(SmallDungeonBannerProcessor.CODEC);

    @AutoRegister("small_dungeon_chest_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_CHEST_PROCESSOR = new StructureProcessorCodec(SmallDungeonChestProcessor.CODEC);

    @AutoRegister("small_dungeon_cobblestone_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_COBBLE_PROCESSOR = new StructureProcessorCodec(SmallDungeonCobblestoneProcessor.CODEC);

    @AutoRegister("small_dungeon_leg_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_LEG_PROCESSOR = new StructureProcessorCodec(SmallDungeonLegProcessor.CODEC);

    @AutoRegister("small_dungeon_ceiling_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_CEILING_PROCESSOR = new StructureProcessorCodec(SmallDungeonCeilingProcessor.CODEC);

    @AutoRegister("small_dungeon_ore_processor")
    public static StructureProcessorCodec SMALL_DUNGEON_ORE_PROCESSOR = new StructureProcessorCodec(SmallDungeonOreProcessor.CODEC);

    /* Small Nether Dungeons */
    @AutoRegister("small_nether_dungeon_banner_processor")
    public static StructureProcessorCodec SMALL_NETHER_DUNGEON_BANNER_PROCESSOR = new StructureProcessorCodec(SmallNetherDungeonBannerProcessor.CODEC);

    @AutoRegister("small_nether_dungeon_head_processor")
    public static StructureProcessorCodec SMALL_NETHER_DUNGEON_HEAD_PROCESSOR = new StructureProcessorCodec(SmallNetherDungeonHeadProcessor.CODEC);

    @AutoRegister("small_nether_dungeon_lava_block_processor")
    public static StructureProcessorCodec SMALL_NETHER_DUNGEON_LAVA_BLOCK_PROCESSOR = new StructureProcessorCodec(SmallNetherDungeonLavaBlockProcessor.CODEC);

    @AutoRegister("small_nether_dungeon_entrance_stairs_processor")
    public static StructureProcessorCodec SMALL_NETHER_DUNGEON_ENTRANCE_STAIRS_PROCESSOR = new StructureProcessorCodec(SmallNetherDungeonEntranceStairsProcessor.CODEC);

    @AutoRegister("small_nether_dungeon_leg_processor")
    public static StructureProcessorCodec SMALL_NETHER_DUNGEON_LEG_PROCESSOR = new StructureProcessorCodec(SmallNetherDungeonLegProcessor.CODEC);

    @AutoRegister("small_nether_dungeon_mob_spawner_processor")
    public static StructureProcessorCodec SMALL_NETHER_DUNGEON_MOB_SPAWNER_PROCESSOR = new StructureProcessorCodec(SmallNetherDungeonMobSpawner.CODEC);

    /* Skeleton dungeons */
    @AutoRegister("skeleton_dungeon_ruined_stone_bricks_processor")
    public static StructureProcessorCodec SKELETON_DUNGEON_RUINED_STONE_BRICKS_PROCESSOR = new StructureProcessorCodec(RuinedStoneBrickProcessor.CODEC);

    @AutoRegister("skeleton_mob_spawner_processor")
    public static StructureProcessorCodec SKELETON_MOB_SPAWNER_PROCESSOR = new StructureProcessorCodec(SkeletonMobSpawnerProcessor.CODEC);

    @AutoRegister("skeleton_dungeon_leg_processor")
    public static StructureProcessorCodec SKELETON_DUNGEON_LEG_PROCESSOR = new StructureProcessorCodec(SkeletonDungeonLegProcessor.CODEC);

    /* Zombie dungeons */

    @AutoRegister("zombie_dungeon_cubby_processor")
    public static StructureProcessorCodec ZOMBIE_DUNGEON_CUBBY_PROCESSOR = new StructureProcessorCodec(ZombieDungeonCubbyProcessor.CODEC);

    @AutoRegister("zombie_dungeon_stair_processor")
    public static StructureProcessorCodec ZOMBIE_DUNGEON_STAIR_PROCESSOR = new StructureProcessorCodec(ZombieDungeonStairProcessor.CODEC);

    @AutoRegister("zombie_mob_spawner_processor")
    public static StructureProcessorCodec ZOMBIE_MOB_SPAWNER_PROCESSOR = new StructureProcessorCodec(ZombieMobSpawnerProcessor.CODEC);

    @AutoRegister("zombie_tombstone_spawner_processor")
    public static StructureProcessorCodec ZOMBIE_TOMBSTONE_SPAWNER_PROCESSOR = new StructureProcessorCodec(ZombieTombstoneSpawnerProcessor.CODEC);

    @AutoRegister("zombie_main_stairs_processor")
    public static StructureProcessorCodec ZOMBIE_MAIN_STAIRS_PROCESSOR = new StructureProcessorCodec(ZombieMainStairsProcessor.CODEC);

    @AutoRegister("zombie_rot_processor")
    public static StructureProcessorCodec ZOMBIE_ROT_PROCESSOR = new StructureProcessorCodec(ZombieRotProcessor.CODEC);

    @AutoRegister("zombie_dungeon_leg_processor")
    public static StructureProcessorCodec ZOMBIE_DUNGEON_LEG_PROCESSOR = new StructureProcessorCodec(ZombieDungeonLegProcessor.CODEC);

    @AutoRegister("zombie_dungeon_flower_pot_processor")
    public static StructureProcessorCodec ZOMBIE_DUNGEON_FLOWER_POT_PROCESSOR = new StructureProcessorCodec(ZombieDungeonFlowerPotProcessor.CODEC);
}
