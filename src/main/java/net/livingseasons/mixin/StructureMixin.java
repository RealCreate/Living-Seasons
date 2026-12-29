package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.worldgen.Elbowroom;
import net.livingseasons.worldgen.Monuments;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

/** Keeps ocean monuments out of the land and away from each other, and all structures out of each other. */
@Mixin(Structure.class)
public abstract class StructureMixin {
	@ModifyReturnValue(method = "findValidGenerationPoint", at = @At("RETURN"))
	private Optional<Structure.GenerationStub> livingseasons$monuments(Optional<Structure.GenerationStub> place,
			@Local(argsOnly = true) Structure.GenerationContext context) {
		return place.filter(p -> Monuments.keep((Structure) (Object) this, context, p) && Elbowroom.keep((Structure) (Object) this, context));
	}
}
