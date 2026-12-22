package net.livingseasons.mixin;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.life.SeasonalLife;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A sheep's thick winter coat gives an extra block of wool. */
@Mixin(Sheep.class)
public abstract class SheepShearMixin {
	@Inject(method = "shear", at = @At("TAIL"))
	private void livingseasons$winterWool(ServerLevel level, SoundSource source, ItemStack tool, CallbackInfo ci) {
		Sheep self = (Sheep) (Object) this;
		if (SeasonalLife.winterCoat(level, self)) {
			self.spawnAtLocation(level, new ItemStack(livingseasons$wool(self)), 1.0F);
		}
	}

	/** Husbandry: shearing by hand trains it, and a Shepherd gets more wool. */
	@Inject(method = "mobInteract", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
		target = "Lnet/minecraft/world/entity/animal/sheep/Sheep;shear(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/sounds/SoundSource;Lnet/minecraft/world/item/ItemStack;)V"))
	private void livingseasons$shepherd(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		Sheep self = (Sheep) (Object) this;
		if (player instanceof ServerPlayer sp) {
			Deeds.add(sp, "shear", 1);
			if (SeasonClock.season() == Season.FALL || SeasonClock.season() == Season.WINTER) {
				Deeds.add(sp, "shear_coat", 1);
			}
		}
		if (player instanceof ServerPlayer sp && self.level() instanceof ServerLevel level && SkillsConfig.INSTANCE.skills) {
			Skills.addXp(sp, Skill.HUSBANDRY, 5);
			if (Skills.data(sp).has(Perk.SHEPHERD)) {
				self.spawnAtLocation(level, new ItemStack(livingseasons$wool(self), 2), 1.0F);
			}
		}
	}

	@Unique
	private static Item livingseasons$wool(Sheep sheep) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(sheep.getColor().getName() + "_wool"));
	}
}
