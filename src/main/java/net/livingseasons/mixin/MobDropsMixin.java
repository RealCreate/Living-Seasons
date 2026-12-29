package net.livingseasons.mixin;

import net.livingseasons.carving.Salvage;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.DropChances;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor from mobs in farms drops as always, but remembers that nobody fought for its enchantments. */
@Mixin(Mob.class)
public abstract class MobDropsMixin {
	@Shadow
	private DropChances dropChances;

	@Inject(method = "dropCustomDeathLoot", at = @At("HEAD"))
	private void livingseasons$markFarmed(ServerLevel level, DamageSource source, boolean byPlayer, CallbackInfo ci) {
		Mob self = (Mob) (Object) this;
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			// What it picked up belongs to somebody, and is given back as it was.
			if (!dropChances.isPreserved(slot)) {
				Salvage.mark(self, self.getItemBySlot(slot));
			}
		}
	}
}
