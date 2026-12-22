package net.livingseasons.client;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Track;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.equipment.Equippable;

/** Shows your rank for a tool or armor piece in its tooltip. */
public final class RankTooltips {
	private RankTooltips() {
	}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			Player player = Minecraft.getInstance().player;
			if (player == null || !SkillsConfig.INSTANCE.ranks) {
				return;
			}
			Track track = Track.forTool(stack);
			if (track == null) {
				Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
				if (equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
					track = Track.ARMOR;
				}
			}
			if (track != null) {
				int rank = Skills.ranks(player).rank(track);
				lines.add(Component.literal(track.displayName + " rank: " + Track.RANK_NAMES[rank])
					.withStyle(rank == Track.MAX_RANK ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD));
			}
		});
	}
}
