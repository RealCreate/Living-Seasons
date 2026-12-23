package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.dragonarmor.DragonPowers;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Endermen don't mind the eyes of someone in a dragon helmet. */
@Mixin(Enderman.class)
public abstract class DragonArmorEndermanMixin {
	@ModifyReturnValue(method = "isBeingStaredBy", at = @At("RETURN"))
	private boolean livingseasons$calm(boolean stared, Player player) {
		return stared && DragonPowers.scales(player, EquipmentSlot.HEAD) == 0;
	}
}
