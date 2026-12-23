package net.livingseasons.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.livingseasons.worldgen.WildRuins;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Places small ruins and lays village roads between two steps of chunk decoration. They are not a feature in the biomes' feature lists on
 * purpose: adding one there reshuffles the random numbers of other features, which would change existing worlds.
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
	// Runs at the start of every decoration step, so counting the calls tells which step comes next.
	@Inject(method = "applyBiomeDecoration", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/StructureManager;shouldGenerateStructures()Z"))
	private void livingseasons$villageRoads(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci,
			@Share("step") LocalIntRef step) {
		int next = step.get();
		step.set(next + 1);
		if (!structures.shouldGenerateStructures()) {
			return;
		}
		if (next == GenerationStep.Decoration.SURFACE_STRUCTURES.ordinal() + 1) {
			WildRuins.place(level, chunk, (ChunkGenerator) (Object) this);
			VillageRoads.build(level, chunk, structures);
		} else if (next == GenerationStep.Decoration.VEGETAL_DECORATION.ordinal() + 1) {
			VillageRoads.trim(level, chunk, structures);
		}
	}
}
