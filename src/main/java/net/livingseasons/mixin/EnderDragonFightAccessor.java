package net.livingseasons.mixin;

import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EnderDragonFight.class)
public interface EnderDragonFightAccessor {
	@Accessor("dragonEvent")
	ServerBossEvent livingseasons$event();

	@Accessor("hasPreviouslyKilledDragon")
	void livingseasons$setKilledBefore(boolean before);

	@Invoker("updateCrystalCount")
	void livingseasons$countCrystals();
}
