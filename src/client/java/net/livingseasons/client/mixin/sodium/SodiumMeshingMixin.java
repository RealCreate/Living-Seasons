package net.livingseasons.client.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.livingseasons.client.SeasonalLeaves;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Sodium builds the chunks with code of its own, so turning leaves and bare trees need a place there too. See SectionCompilerMixin. */
@Pseudo
@Mixin(ChunkBuilderMeshingTask.class)
public abstract class SodiumMeshingMixin {
	@WrapOperation(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"))
	private BlockStateModel livingseasons$seasonalModel(BlockStateModelSet models, BlockState state, Operation<BlockStateModel> original,
		@Local LevelSlice slice, @Local(ordinal = 0) BlockPos.MutableBlockPos pos) {
		BlockStateModel model = SeasonalLeaves.seasonalModel(models, state, slice, pos);
		return model != null ? model : original.call(models, state);
	}
}
