package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.ground.GroundShape;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** The game's own mounds and hollows at the houses of a village would get in the way of the slopes that take their place. */
@Mixin(Beardifier.class)
public abstract class BeardifierMixin {
	@ModifyExpressionValue(method = "forStructuresInChunk", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/StructureManager;startsForStructure(IILjava/util/function/Predicate;)Ljava/util/List;"))
	private static List<StructureStart> livingseasons$leaveVillages(List<StructureStart> starts, @Local(argsOnly = true) StructureManager structures) {
		if (starts.isEmpty() || !(((StructureManagerAccessor) structures).livingseasons$level() instanceof ServerLevelAccessor level)) {
			return starts;
		}
		return starts.stream().filter(start -> !GroundShape.replacesOwn(level.getLevel(), start)).toList();
	}
}
