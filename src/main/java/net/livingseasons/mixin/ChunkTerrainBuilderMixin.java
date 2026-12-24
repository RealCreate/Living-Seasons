package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.worldgen.ground.GroundShape;
import net.livingseasons.worldgen.ground.LoweredSurface;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the ground around large structures, column by column, before the game picks grass, sand and stone for it. */
@Mixin(ChunkTerrainBuilder.class)
public abstract class ChunkTerrainBuilderMixin implements GroundShape.Target {
	@Shadow
	@Final
	private MaterialRuleContext ruleContext;

	@Unique
	private @Nullable GroundShape livingseasons$shape;

	@Override
	public void livingseasons$shape(@Nullable GroundShape shape) {
		this.livingseasons$shape = shape;
	}

	@Inject(method = "fillColumn", at = @At("HEAD"))
	private void livingseasons$shapeGround(ChunkAccess chunk, NoiseColumn column, int blockX, int blockZ, CarvingMask.@Nullable Column carving,
			Aquifer aquifer, CallbackInfo ci) {
		if (this.livingseasons$shape != null) {
			((LoweredSurface) (Object) this.ruleContext).livingseasons$surfaceAt(this.livingseasons$shape.apply(chunk, column, blockX, blockZ));
		}
	}

	@WrapOperation(method = "fillColumn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/CarvingMask$Column;isCarved(I)Z"))
	private boolean livingseasons$keepSeaFloor(CarvingMask.Column carving, int y, Operation<Boolean> isCarved) {
		return isCarved.call(carving, y) && (this.livingseasons$shape == null || this.livingseasons$shape.canDig(y));
	}
}
