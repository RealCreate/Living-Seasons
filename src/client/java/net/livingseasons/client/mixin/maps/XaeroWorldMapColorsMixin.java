package net.livingseasons.client.mixin.maps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.livingseasons.client.maps.MapColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import xaero.lib.client.level.block.BlockTextureColorUtils;
import xaero.map.biome.BlockTintProvider;
import xaero.map.region.MapTile;

/**
 * Fall leaves and bare trees on Xaero's World Map. It multiplies the color of the texture with the tint, which can
 * only make a color darker, so leaves get white for the first and their whole color as the second.
 */
@Pseudo
@Mixin(targets = "xaero.map.region.MapPixel", remap = false)
public abstract class XaeroWorldMapColorsMixin {
	@WrapOperation(method = "getPixelColours", at = @At(value = "INVOKE",
		target = "Lxaero/lib/client/level/block/BlockTextureColorUtils;getBlockTextureColor(Lnet/minecraft/world/level/block/state/BlockState;ZLnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/core/Registry;Lnet/minecraft/core/BlockPos;)I"))
	private int livingseasons$texture(BlockTextureColorUtils colors, BlockState state, boolean convert, ClientLevel level, Registry<Block> blocks, BlockPos pos, Operation<Integer> original,
			@Share("texture") LocalIntRef texture, @Share("leaves") LocalBooleanRef leaves) {
		int color = original.call(colors, state, convert, level, blocks, pos);
		if (!MapColors.isLeaves(state)) {
			return color;
		}
		texture.set(color);
		leaves.set(true);
		return color | 0xFFFFFF;
	}

	@WrapOperation(method = "getPixelColours", at = @At(value = "INVOKE",
		target = "Lxaero/map/biome/BlockTintProvider;getBiomeColor(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;ZLxaero/map/region/MapTile;ILnet/minecraft/world/level/dimension/DimensionType;)I"))
	private int livingseasons$leaves(BlockTintProvider tints, BlockPos pos, BlockState state, boolean overlay, MapTile tile, int layer, DimensionType dimension, Operation<Integer> original,
			@Share("texture") LocalIntRef texture, @Share("leaves") LocalBooleanRef leaves) {
		int tint = original.call(tints, pos, state, overlay, tile, layer, dimension);
		return leaves.get() ? MapColors.leaves(state, tints, pos, ARGB.multiply(texture.get(), tint | 0xFF000000)) : tint;
	}
}
