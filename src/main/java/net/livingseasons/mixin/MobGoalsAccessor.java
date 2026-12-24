package net.livingseasons.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** So that a dragon of any mod can learn to be shy, and to watch over a village. */
@Mixin(Mob.class)
public interface MobGoalsAccessor {
	@Accessor("goalSelector")
	GoalSelector livingseasons$goals();

	@Accessor("targetSelector")
	GoalSelector livingseasons$targets();
}
