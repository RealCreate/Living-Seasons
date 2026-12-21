package net.livingseasons.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingParticlesLeavesBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lots of falling leaves while trees turn in fall, none from bare winter branches. */
@Mixin(FallingParticlesLeavesBlock.class)
public abstract class LeafFallMixin {
	@ModifyExpressionValue(method = "makeFallingLeavesParticles",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/FallingParticlesLeavesBlock;leafParticleChance:F"))
	private float livingseasons$seasonalLeafFall(float chance, Level level, BlockPos pos, RandomSource random) {
		return Climate.leafFallChance(chance, level, pos, (Block) (Object) this);
	}
}
