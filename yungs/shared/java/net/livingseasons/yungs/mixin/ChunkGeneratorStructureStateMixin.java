package net.livingseasons.yungs.mixin;

import net.livingseasons.yungs.Yungs;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** Leaves out the structures that this world was made without, so worlds from older versions stay as they are. */
@Mixin(ChunkGeneratorStructureState.class)
public class ChunkGeneratorStructureStateMixin {
	@ModifyVariable(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER), argsOnly = true)
	private List<Holder<StructureSet>> livingseasons$onlyThisWorlds(List<Holder<StructureSet>> sets) {
		return sets.stream().filter(Yungs::allows).toList();
	}
}
