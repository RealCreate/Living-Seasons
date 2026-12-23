package net.livingseasons.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Optional;

/** Gives a single mob its own loot, which the game itself can only read from saved data. */
@Mixin(Mob.class)
public interface MobLootAccessor {
	@Accessor("lootTable")
	void livingseasons$setLootTable(Optional<ResourceKey<LootTable>> table);
}
