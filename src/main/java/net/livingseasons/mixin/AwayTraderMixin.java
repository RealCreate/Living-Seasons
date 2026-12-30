package net.livingseasons.mixin;

import net.livingseasons.work.Errands;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** A trader who is on the road can't be clicked or bumped into at home. */
@Mixin(Villager.class)
public abstract class AwayTraderMixin extends AbstractVillager {
	protected AwayTraderMixin(EntityType<? extends AbstractVillager> type, Level level) {
		super(type, level);
	}

	@Override
	public boolean isPickable() {
		return !hasAttached(Errands.AWAY) && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return !hasAttached(Errands.AWAY) && super.isPushable();
	}
}
