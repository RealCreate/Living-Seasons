package net.livingseasons.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.ground.GroundShape;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
	@WrapOperation(method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;Lnet/minecraft/world/level/levelgen/NoiseSettings;)Lnet/minecraft/world/level/chunk/ChunkAccess;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/ChunkTerrainBuilder;fillChunk(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;Lnet/minecraft/world/level/chunk/CarvingMask;)V"))
	private void livingseasons$groundAroundStructures(ChunkTerrainBuilder builder, ChunkAccess chunk, NoiseChunk noise, @Nullable CarvingMask carving,
			Operation<Void> fill, @Local(argsOnly = true) @Nullable WorldGenRegion region, @Local(argsOnly = true) RandomState random) {
		if (region != null) {
			((GroundShape.Target) builder).livingseasons$shape(GroundShape.of(region, (ChunkGenerator) (Object) this, random, chunk.getPos()));
		}
		fill.call(builder, chunk, noise, carving);
	}
}
