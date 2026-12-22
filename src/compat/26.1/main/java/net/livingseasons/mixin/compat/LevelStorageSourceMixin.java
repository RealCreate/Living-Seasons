package net.livingseasons.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A Living Worlds world saves its whole biome list in world_gen_settings.dat, just over the 2 MB that Minecraft 26.1
 * agrees to read back, so the world could be created but never opened again. Later versions have no such limit here,
 * and this drops it for 26.1 too.
 */
@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceMixin {
	@WrapOperation(method = "readExistingSavedData", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtAccounter;defaultQuota()Lnet/minecraft/nbt/NbtAccounter;"))
	private static NbtAccounter livingseasons$readLargeWorldSettings(Operation<NbtAccounter> original) {
		return NbtAccounter.uncompressedQuota();
	}
}
