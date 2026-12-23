package net.livingseasons.yungs.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.yungs.Yungs;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla's fortresses share a set with the bastions, so the set stays and only fortresses are passed over. */
@Mixin(StructureSet.class)
public class StructureSetMixin {
	@Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
	private static void livingseasons$replacedFortress(CallbackInfoReturnable<StructureStart> cir, @Local(argsOnly = true) Holder<Structure> structure) {
		if (Yungs.has(Yungs.FORTRESSES) && structure.is(BuiltinStructures.FORTRESS)) {
			cir.setReturnValue(null);
		}
	}
}
