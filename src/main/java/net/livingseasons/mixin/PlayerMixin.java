package net.livingseasons.mixin;

import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.world.SeasonServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Blizzards make you burn through food twice as fast. Exploration makes food last longer, and the Marathon perk halves hunger while sprinting. */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float livingseasons$hunger(float amount) {
		if ((Object) this instanceof ServerPlayer player) {
			if (SeasonServer.isInBlizzard(player)) {
				amount *= 2f;
			}
			if (SkillsConfig.INSTANCE.skills) {
				SkillData data = Skills.data(player);
				amount *= 1f - Leveling.reduction(data, Skill.EXPLORATION, SkillsConfig.INSTANCE.hungerSavingAtMax);
				if (player.isSprinting() && data.has(Perk.MARATHON)) {
					amount *= 0.5f;
				}
				if (Paths.has(player, PathPerk.LIGHT_PACK)) {
					amount *= 0.7f;
				}
			}
		}
		return amount;
	}
}
