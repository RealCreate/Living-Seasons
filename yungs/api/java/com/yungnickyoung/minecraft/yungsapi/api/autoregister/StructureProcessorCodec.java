package com.yungnickyoung.minecraft.yungsapi.api.autoregister;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;

/**
 * A structure processor to register. Added for Living Seasons: since 26.4 the registry holds bare codecs, which can't be
 * told apart from those of other registries, so {@link AutoRegister} fields wrap them in this.
 */
public record StructureProcessorCodec(MapCodec<? extends StructureProcessor> codec) {
}
