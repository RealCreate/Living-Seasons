package com.yungnickyoung.minecraft.yungsapi.api.autoregister;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/** A structure placement to register, see {@link StructureProcessorCodec}. */
public record StructurePlacementCodec(MapCodec<? extends StructurePlacement> codec) {
}
