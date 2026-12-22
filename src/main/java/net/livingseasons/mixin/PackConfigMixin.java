package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.livingseasons.worldgen.LivingWorlds;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Adds the world's own terrain settings on top of our terrain pack while a world loads. */
@Mixin(WorldLoader.PackConfig.class)
public class PackConfigMixin {
	@Shadow
	@Final
	private PackRepository packRepository;

	@ModifyExpressionValue(method = "createResourceManager", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/PackRepository;openAllSelected()Ljava/util/List;"))
	private List<PackResources> livingseasons$applySettings(List<PackResources> opened) {
		return LivingWorlds.applySettings(packRepository, opened);
	}
}
