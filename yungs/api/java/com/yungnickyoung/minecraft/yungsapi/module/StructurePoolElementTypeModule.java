package com.yungnickyoung.minecraft.yungsapi.module;

import com.yungnickyoung.minecraft.yungsapi.YungsApiCommon;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.world.structure.jigsaw.element.YungJigsawSinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;

@AutoRegister(YungsApiCommon.MOD_ID)
public class StructurePoolElementTypeModule {
    @AutoRegister("yung_single_element")
    public static StructurePoolElementType<YungJigsawSinglePoolElement> YUNG_SINGLE_ELEMENT =
            () -> YungJigsawSinglePoolElement.CODEC;

}
