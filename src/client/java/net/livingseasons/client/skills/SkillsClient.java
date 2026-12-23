package net.livingseasons.client.skills;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.dragonfight.PortalGate;
import net.livingseasons.skills.MountDemand;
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

/** The K key for the skills screen, the J key for the season dial, the H key for the whistle, and your skill level in tool and armor tooltips. */
public final class SkillsClient {
	/** The keys of this mod, in one group. */
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(LivingSeasons.id("skills"));
	private static KeyMapping openKey;
	private static KeyMapping dialKey;
	private static KeyMapping callKey;

	private SkillsClient() {
	}

	private static Component line(SkillData data, Skill skill) {
		return Component.literal(skill.displayName + " Lv " + data.level(skill) + " " + data.title(skill))
			.withStyle(data.bestLevel(skill) >= Skill.MAX_LEVEL ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD);
	}

	public static void init() {
		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.skills", InputConstants.KEY_K, CATEGORY));
		dialKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.season_dial", InputConstants.KEY_J, CATEGORY));
		callKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.whistle", InputConstants.KEY_H, CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (callKey.consumeClick()) {
				if (client.player != null && SkillsConfig.INSTANCE.skills) {
					client.player.connection.sendCommand("skills call");
				}
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(MountDemand.Refused.TYPE, (payload, context) -> MountCard.show(payload));
		ClientPlayNetworking.registerGlobalReceiver(PortalGate.Demand.TYPE, (payload, context) -> MountCard.show(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> MountCard.reset());
		ClientCompat.registerMountCard();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openKey.consumeClick()) {
				if (client.player != null && ClientCompat.screen(client) == null && SkillsConfig.INSTANCE.skills) {
					ClientCompat.setScreen(client, new SkillsScreen(null));
				}
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (dialKey.consumeClick()) {
				SeasonsConfig.INSTANCE.seasonDialPinned = !SeasonsConfig.INSTANCE.seasonDialPinned;
				SeasonsConfig.INSTANCE.save();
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
			SkillData data = Skills.data(player);
			if (skill != null) {
				lines.add(line(data, skill));
			}
			Skill weapon = Skill.forWeapon(stack);
			if (weapon != null && weapon != skill) {
				lines.add(line(data, weapon));
			}
		});
	}
}
