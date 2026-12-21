package net.livingseasons.mixin;

import net.livingseasons.life.SeasonalLife;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sheep's thick winter coat gives an extra block of wool. */
@Mixin(Sheep.class)
public abstract class SheepShearMixin {
	@Inject(method = "shear", at = @At("TAIL"))
	private void livingseasons$winterWool(ServerLevel level, SoundSource source, ItemStack tool, CallbackInfo ci) {
		Sheep self = (Sheep) (Object) this;
		if (SeasonalLife.winterCoat(level, self)) {
			var wool = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(self.getColor().getName() + "_wool"));
			self.spawnAtLocation(level, new ItemStack(wool), 1.0F);
		}
	}
}
