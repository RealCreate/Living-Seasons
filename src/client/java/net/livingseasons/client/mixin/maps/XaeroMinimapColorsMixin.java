package net.livingseasons.client.mixin.maps;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.livingseasons.client.maps.MapColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import xaero.common.minimap.write.biome.BiomeBlendCalculator;

/** Fall leaves and bare trees on Xaero's Minimap. Grass comes by itself, since it asks the game for it. */
@Pseudo
@Mixin(targets = "xaero.common.minimap.write.MinimapWriter", remap = false)
public abstract class XaeroMinimapColorsMixin {
	@Shadow
	private BiomeBlendCalculator biomeBlendCalculator;
	@Shadow
	private int loadingColours;

	@WrapMethod(method = "addBlockColorMultipliers")
	private int livingseasons$leaves(int color, BlockState state, Level level, BlockPos pos, Operation<Integer> original) {
		int normal = original.call(color, state, level, pos);
		return loadingColours == 0 && MapColors.isLeaves(state) ? MapColors.leaves(state, biomeBlendCalculator, pos, normal) : normal;
	}
}
