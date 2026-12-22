package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.world.MapSketches;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opening a chest with a treasure map no longer freezes the game, see {@link MapSketches}. */
@Mixin(MapItem.class)
public abstract class MapItemMixin {
	@Inject(method = "renderBiomePreviewMap", at = @At("HEAD"), cancellable = true)
	private static void livingseasons$drawLater(ServerLevel level, ItemStack map, CallbackInfo ci) {
		if (MapSketches.postpone(level, map)) {
			ci.cancel();
		}
	}

	@WrapOperation(method = "renderBiomePreviewMap", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/level/ServerLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private static Holder<Biome> livingseasons$biome(ServerLevel level, BlockPos pos, Operation<Holder<Biome>> original) {
		return MapSketches.biome(level, pos, original);
	}

	@WrapWithCondition(method = "renderBiomePreviewMap", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;setColor(IIB)V"))
	private static boolean livingseasons$keepExplored(MapItemSavedData data, int x, int y, byte color) {
		return MapSketches.mayDraw(data, x, y);
	}
}
