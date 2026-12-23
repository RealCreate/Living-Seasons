package com.yungnickyoung.minecraft.yungsapi.api.autoregister;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.feature.Feature;

/** A feature type to register, see {@link StructureProcessorCodec}. */
public record FeatureCodec(MapCodec<? extends Feature> codec) {
}
