package net.livingseasons.mixin;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseColumn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NoiseColumn.class)
public interface NoiseColumnAccessor {
	@Accessor("blocks")
	BlockState[] livingseasons$blocks();

	@Accessor("surfaceGradientX")
	void livingseasons$surfaceGradientX(int gradient);

	@Accessor("surfaceGradientZ")
	void livingseasons$surfaceGradientZ(int gradient);
}
