package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.livingseasons.worldgen.WildRuins;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.nether.NetherPlacer;
import net.livingseasons.worldgen.rivers.RiverCaves;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.livingseasons.worldgen.villages.VillageStructure;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.stream.Stream;

/**
 * Places small ruins, the large things of our Nether and village roads between two steps of chunk decoration. They are not a feature in the biomes' feature lists on
 * purpose: adding one there reshuffles the random numbers of other features, which would change existing worlds.
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
	/**
	 * The game gives each structure random numbers by its place in the list of all of them. Counting our villages in a world that was made
	 * without them would change the details of its other structures.
	 */
	@ModifyExpressionValue(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;stream()Ljava/util/stream/Stream;"))
	private Stream<Structure> livingseasons$onlyItsOwnVillages(Stream<Structure> structures) {
		return WorldSettings.active().villages != WorldSettings.VILLAGES_GAME ? structures : structures.filter(structure -> !(structure instanceof VillageStructure));
	}

	// Runs at the start of every decoration step, so counting the calls tells which step comes next.
	@Inject(method = "applyBiomeDecoration", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/StructureManager;shouldGenerateStructures()Z"))
	private void livingseasons$villageRoads(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci,
			@Share("step") LocalIntRef step) {
		int next = step.get();
		step.set(next + 1);
		if (next == GenerationStep.Decoration.SURFACE_STRUCTURES.ordinal() + 1) {
			NetherPlacer.place(level, chunk, (ChunkGenerator) (Object) this, structures.shouldGenerateStructures());
		}
		if (next == GenerationStep.Decoration.VEGETAL_DECORATION.ordinal() + 1 && level.getLevel().dimension() == Level.OVERWORLD) {
			RiverCaves caves = RiverCaves.of((ChunkGenerator) (Object) this, level.getLevel().getChunkSource().randomState());
			if (caves != null) {
				caves.furnish(level, chunk);
			}
		}
		if (!structures.shouldGenerateStructures()) {
			return;
		}
		if (next == GenerationStep.Decoration.SURFACE_STRUCTURES.ordinal() + 1) {
			WildRuins.place(level, chunk, (ChunkGenerator) (Object) this);
			VillageRoads.build(level, chunk, structures);
		} else if (next == GenerationStep.Decoration.UNDERGROUND_ORES.ordinal()) {
			VillagePieces.keepOreOut(level, chunk.getPos());
		} else if (next == GenerationStep.Decoration.UNDERGROUND_ORES.ordinal() + 1) {
			VillagePieces.letOreIn();
		} else if (next == GenerationStep.Decoration.VEGETAL_DECORATION.ordinal() + 1) {
			VillageRoads.trim(level, chunk, structures);
		}
	}
}
