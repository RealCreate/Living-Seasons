package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.livingseasons.alchemy.Alchemy;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Alchemy: a finished brew counts for the player who put the ingredient in, and Quick Boil shortens it. */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandMixin {
	@ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Ljava/lang/Math;ceil(D)D"))
	private static double livingseasons$quickBoil(double ticks, @Local(argsOnly = true) BrewingStandBlockEntity stand) {
		return Alchemy.brewTime(stand, ticks);
	}

	@WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/block/entity/BrewingStandBlockEntity;doBrew(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BrewingStandBlockEntity;)V"))
	private static void livingseasons$brewed(ServerLevel level, BlockPos pos, BrewingStandBlockEntity stand, Operation<Void> original) {
		ServerPlayer player = SkillsConfig.INSTANCE.skills ? Alchemy.brewer(stand) : null;
		List<ItemStack> before = Alchemy.look(stand);
		original.call(level, pos, stand);
		Alchemy.brewed(level, pos, stand, before, player);
	}
}
