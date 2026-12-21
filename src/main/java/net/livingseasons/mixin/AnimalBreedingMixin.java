package net.livingseasons.mixin;

import net.livingseasons.life.SeasonalLife;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spring is when the babies come: animals often have twins. */
@Mixin(Animal.class)
public abstract class AnimalBreedingMixin {
	@Inject(method = "spawnChildFromBreeding", at = @At("TAIL"))
	private void livingseasons$springTwins(ServerLevel level, Animal partner, CallbackInfo ci) {
		Animal self = (Animal) (Object) this;
		if (!SeasonalLife.twins(self.getRandom())) {
			return;
		}
		AgeableMob twin = self.getBreedOffspring(level, partner);
		if (twin != null) {
			twin.setBaby(true);
			twin.snapTo(self.getX(), self.getY(), self.getZ(), 0.0F, 0.0F);
			level.addFreshEntityWithPassengers(twin);
		}
	}
}
