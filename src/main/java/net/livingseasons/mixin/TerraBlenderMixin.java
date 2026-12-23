package net.livingseasons.mixin;

import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.world.level.biome.BiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TerraBlender, when it is installed, cuts the overworld into patches with a biome map for each mod. A world made with our
 * Biomes O' Plenty pack already has that mod's biomes on its one map, so it is left whole, and so is one that was made to do
 * without those biomes. Other worlds are not touched.
 */
@Pseudo
@Mixin(targets = "terrablender.util.LevelUtils", remap = false)
public class TerraBlenderMixin {
	@Inject(method = "shouldApplyToBiomeSource", at = @At("HEAD"), cancellable = true, require = 0)
	private static void livingseasons$keepOneMap(BiomeSource source, CallbackInfoReturnable<Boolean> info) {
		boolean ours = false, theirs = false;
		for (var biome : source.possibleBiomes()) {
			String namespace = biome.unwrapKey().map(key -> key.identifier().getNamespace()).orElse("");
			ours |= namespace.equals("livingseasons");
			theirs |= namespace.equals("biomesoplenty");
		}
		if (ours && (theirs || WorldSettings.active().biomesOPlenty != WorldSettings.PLENTY_BIOMES)) {
			info.setReturnValue(false);
		}
	}
}
