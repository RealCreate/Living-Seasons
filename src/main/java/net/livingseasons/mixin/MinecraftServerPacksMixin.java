package net.livingseasons.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.LivingWorlds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keeps new terrain out of worlds that already exist. */
@Mixin(MinecraftServer.class)
public class MinecraftServerPacksMixin {
	@ModifyVariable(method = "configurePackRepository", at = @At("HEAD"), argsOnly = true)
	private static WorldDataConfiguration livingseasons$keepExistingWorld(WorldDataConfiguration config,
			@Local(argsOnly = true, ordinal = 0) boolean newWorld) {
		return newWorld ? config : LivingWorlds.keepExistingWorld(config);
	}
}
