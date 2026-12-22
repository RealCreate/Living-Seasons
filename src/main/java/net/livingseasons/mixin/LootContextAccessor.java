package net.livingseasons.mixin;

import java.util.Set;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Tells a roll of a whole loot table apart from a table rolled inside another one. */
@Mixin(LootContext.class)
public interface LootContextAccessor {
	@Accessor("visitedElements")
	Set<LootContext.VisitedEntry<?>> livingseasons$visited();
}
