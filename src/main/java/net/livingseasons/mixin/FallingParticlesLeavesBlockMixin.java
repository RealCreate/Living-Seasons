package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingParticlesLeavesBlock;
import net.minecraft.world.level.block.LeavesBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lots of falling leaves while trees turn in fall, none from bare winter branches. */
@Mixin(FallingParticlesLeavesBlock.class)
public abstract class FallingParticlesLeavesBlockMixin {
	@ModifyExpressionValue(method = "makeFallingLeavesParticles",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/FallingParticlesLeavesBlock;leafParticleChance:F"))
	private float livingseasons$seasonalLeafFall(float chance, Level level, BlockPos pos, RandomSource random) {
		if (!SeasonClock.isActive() || !Climate.isDeciduous((LeavesBlock) (Object) this)) {
			return chance;
		}
		float jitter = (SeasonClock.hash01(pos.getX(), pos.getY(), pos.getZ()) - 0.5f) * 0.12f;
		float stage = SeasonClock.leafStage(pos.getY(), level.getSeaLevel(), jitter);
		if (stage > 1.05f) {
			return 0f; // bare
		}
		if (SeasonClock.coolingHalf() && stage > 0.25f) {
			return chance * (1f + SeasonsConfig.INSTANCE.leafParticleMultiplier * Math.min(1f, stage));
		}
		return chance;
	}
}
