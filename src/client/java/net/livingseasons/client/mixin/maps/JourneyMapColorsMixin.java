package net.livingseasons.client.mixin.maps;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import journeymap.client.model.block.BlockMD;
import journeymap.client.model.chunk.ChunkMD;
import journeymap.client.world.JmBlockAccess;
import net.livingseasons.client.SeasonalColors;
import net.livingseasons.client.maps.MapColors;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** JourneyMap works out grass and leaves by itself, without asking the game for their colors. */
@Pseudo
@Mixin(targets = "journeymap.client.mod.vanilla.VanillaBlockColorProxy", remap = false)
public abstract class JourneyMapColorsMixin {
	@ModifyReturnValue(method = "getColorMultiplier", at = @At("RETURN"))
	private int livingseasons$grass(int color, ChunkMD chunk, BlockMD block, BlockPos pos) {
		return block.isGrass() ? SeasonalColors.grass(JmBlockAccess.INSTANCE, pos, color | 0xFF000000) & 0xFFFFFF : color;
	}

	@ModifyReturnValue(method = "getBlockColor", at = @At("RETURN"))
	private int livingseasons$leaves(int color, ChunkMD chunk, BlockMD block, BlockPos pos) {
		return MapColors.isLeaves(block.getBlockState()) ? MapColors.leaves(block.getBlockState(), JmBlockAccess.INSTANCE, pos, color) : color;
	}
}
