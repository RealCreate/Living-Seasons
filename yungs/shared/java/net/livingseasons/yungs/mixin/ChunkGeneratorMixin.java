package net.livingseasons.yungs.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.yungs.Yungs;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.stream.Stream;

/**
 * The game gives each structure random numbers by its place in the list of all of them. Counting the ones a world was
 * made without would change the details of its other structures.
 */
@Mixin(ChunkGenerator.class)
public class ChunkGeneratorMixin {
	@ModifyExpressionValue(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;stream()Ljava/util/stream/Stream;"))
	private Stream<Structure> livingseasons$onlyThisWorlds(Stream<Structure> structures, @Local(argsOnly = true) WorldGenLevel level) {
		Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		return structures.filter(structure -> {
			var id = registry.getKey(structure);
			return id == null || Yungs.allows(id);
		});
	}
}
