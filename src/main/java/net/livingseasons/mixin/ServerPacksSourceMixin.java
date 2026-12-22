package net.livingseasons.mixin;

import net.livingseasons.worldgen.LivingWorlds;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers which world a pack list was made for, so that world's settings can be read. */
@Mixin(ServerPacksSource.class)
public class ServerPacksSourceMixin {
	@Inject(method = "createPackRepository(Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;)Lnet/minecraft/server/packs/repository/PackRepository;",
			at = @At("RETURN"))
	private static void livingseasons$rememberWorld(LevelStorageSource.LevelStorageAccess world, CallbackInfoReturnable<PackRepository> info) {
		LivingWorlds.onWorldPacks(info.getReturnValue(), world.getLevelPath(LevelResource.ROOT));
	}
}
