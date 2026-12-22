package net.livingseasons.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Looks for the nearest structure without reading the disk for chunks that cannot have one.
 *
 * <p>The search for a buried treasure goes through ten thousand chunks. Minecraft waits for the disk for every one of them,
 * and only then does the quick sum that rules out 99 in 100. This does the sum first. The outcome is the same.
 */
@Mixin(StructureCheck.class)
public abstract class StructureCheckMixin {
	@Shadow
	@Final
	private Long2ObjectMap<Object2IntMap<Structure>> loadedChunks;

	@Shadow
	@Final
	private long seed;

	@Inject(method = "checkStart", at = @At("HEAD"), cancellable = true)
	private void livingseasons$ruleOutFirst(ChunkPos pos, Structure structure, StructurePlacement placement, boolean requireUnreferenced,
			CallbackInfoReturnable<StructureCheckResult> cir) {
		if (!this.loadedChunks.containsKey(pos.pack()) && !placement.applyAdditionalChunkRestrictions(pos.x(), pos.z(), this.seed)) {
			cir.setReturnValue(StructureCheckResult.START_NOT_PRESENT);
		}
	}
}
