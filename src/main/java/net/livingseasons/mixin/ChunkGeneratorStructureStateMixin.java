package net.livingseasons.mixin;

import net.livingseasons.worldgen.villages.VillageStructure;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** A world has either the game's villages or ours, whichever it was made with. */
@Mixin(ChunkGeneratorStructureState.class)
public class ChunkGeneratorStructureStateMixin {
	@ModifyVariable(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER), argsOnly = true)
	private List<Holder<StructureSet>> livingseasons$oneKindOfVillage(List<Holder<StructureSet>> sets) {
		return VillageStructure.setsOf(sets);
	}
}
