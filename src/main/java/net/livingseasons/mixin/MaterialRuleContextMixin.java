package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.worldgen.ground.LoweredSurface;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Lets grass and sand grow where the land was lowered: normally nothing far below the generator's own surface gets any. */
@Mixin(MaterialRuleContext.class)
public abstract class MaterialRuleContextMixin implements LoweredSurface {
	@Unique
	private int livingseasons$surface = Integer.MAX_VALUE;

	@Override
	public void livingseasons$surfaceAt(int y) {
		this.livingseasons$surface = y;
	}

	@ModifyReturnValue(method = "getMinSurfaceLevel", at = @At("RETURN"))
	private int livingseasons$lower(int level) {
		return Math.min(level, this.livingseasons$surface);
	}
}
