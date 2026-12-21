package net.livingseasons.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lots of falling leaves while trees turn in fall, none from bare winter branches. */
@Mixin(LeavesBlock.class)
public abstract class LeafFallMixin {
	@ModifyExpressionValue(method = "makeFallingLeavesParticles",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/LeavesBlock;leafParticleChance:F"))
	private float livingseasons$seasonalLeafFall(float chance, Level level, BlockPos pos, RandomSource random, BlockState state, BlockPos below) {
		return Climate.leafFallChance(chance, level, pos, (Block) (Object) this);
	}
}
