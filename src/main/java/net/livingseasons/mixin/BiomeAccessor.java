package net.livingseasons.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Biome.class)
public interface BiomeAccessor {
	@Invoker("getTemperature")
	float livingseasons$getTemperature(BlockPos pos, int seaLevel);
}
