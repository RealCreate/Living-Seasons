package com.yungnickyoung.minecraft.yungsextras.module;

import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.FeatureCodec;
import com.yungnickyoung.minecraft.yungsextras.YungsExtrasCommon;
import com.yungnickyoung.minecraft.yungsextras.world.feature.desert.*;
import com.yungnickyoung.minecraft.yungsextras.world.feature.swamp.*;

@AutoRegister(YungsExtrasCommon.MOD_ID)
public class FeatureModule {
    /* Desert Features */
    @AutoRegister("desert_well")
    public static FeatureCodec DESERT_WELL = new FeatureCodec(DesertWellFeature.CODEC);

    @AutoRegister("desert_obelisk")
    public static FeatureCodec DESERT_OBELISK = new FeatureCodec(DesertObeliskFeature.CODEC);

    @AutoRegister("desert_giant_torch")
    public static FeatureCodec DESERT_GIANT_TORCH = new FeatureCodec(DesertGiantTorchFeature.CODEC);

    @AutoRegister("desert_ruins_0")
    public static FeatureCodec DESERT_RUINS_0 = new FeatureCodec(DesertSmallRuinsFeature.CODEC);

    @AutoRegister("desert_chillzone")
    public static FeatureCodec DESERT_CHILLZONE = new FeatureCodec(ChillzoneDesertFeature.CODEC);

    /* Swamp Features */
    @AutoRegister("swamp_pillar")
    public static FeatureCodec SWAMP_PILLAR = new FeatureCodec(SwampPillarFeature.CODEC);

    @AutoRegister("swamp_ogre")
    public static FeatureCodec SWAMP_OGRE = new FeatureCodec(SwampOgreFeature.CODEC);

    @AutoRegister("swamp_cubby")
    public static FeatureCodec SWAMP_CUBBY = new FeatureCodec(SwampCubbyFeature.CODEC);

    @AutoRegister("swamp_arch")
    public static FeatureCodec SWAMP_ARCH = new FeatureCodec(SwampArchFeature.CODEC);

    @AutoRegister("swamp_double_arch")
    public static FeatureCodec SWAMP_DOUBLE_ARCH = new FeatureCodec(SwampDoubleArchFeature.CODEC);

    @AutoRegister("swamp_church")
    public static FeatureCodec SWAMP_CHURCH = new FeatureCodec(SwampChurchFeature.CODEC);
}
