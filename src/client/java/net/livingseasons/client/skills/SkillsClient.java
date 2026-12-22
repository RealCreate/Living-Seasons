package net.livingseasons.client.skills;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.DeedsScreen;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.equipment.Equippable;

/** The K key for the skills screen, the J key for the Chronicle, and your skill level in tool and armor tooltips. */
public final class SkillsClient {
	private static KeyMapping openKey;
	private static KeyMapping chronicleKey;

	private SkillsClient() {
	}

	public static void init() {
		KeyMapping.Category category = KeyMapping.Category.register(LivingSeasons.id("skills"));
		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.skills", InputConstants.KEY_K, category));
		chronicleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.chronicle", InputConstants.KEY_J, category));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openKey.consumeClick()) {
				if (client.player != null && ClientCompat.screen(client) == null && SkillsConfig.INSTANCE.skills) {
					ClientCompat.setScreen(client, new SkillsScreen(null));
				}
			}
			while (chronicleKey.consumeClick()) {
				if (client.player != null && ClientCompat.screen(client) == null) {
					ClientCompat.setScreen(client, new DeedsScreen());
				}
			}
		});
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			Player player = Minecraft.getInstance().player;
			if (player == null || !SkillsConfig.INSTANCE.skills) {
				return;
			}
			Skill skill = Skill.forTool(stack);
			if (skill == null) {
				Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
				if (equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
					skill = Skill.TOUGHNESS;
				}
			}
			if (skill != null) {
				SkillData data = Skills.data(player);
				lines.add(Component.literal(skill.displayName + " Lv " + data.level(skill) + " " + data.title(skill))
					.withStyle(data.level(skill) >= Skill.MAX_LEVEL ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD));
			}
		});
	}
}
