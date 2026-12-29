package net.livingseasons.chat;

import net.livingseasons.band.Role;
import net.livingseasons.people.Mayors;
import net.livingseasons.villagers.Quests;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.Map;

/** How people sound in the chat: a bold name and a colon, everyone in the color of their trade. */
public final class Voices {
	/** One color for each trade and each companion, light enough for the dark chat. ChatTest checks that no two are the same. */
	public static final Map<String, Integer> COLORS = Map.ofEntries(
		Map.entry("rowan", 0x6FA8FF), Map.entry("tolk", 0xE8A23C), Map.entry("wren", 0x7FCF5F), Map.entry("maren", 0xF7E29A), Map.entry("bjorn", 0xC98A5A), Map.entry("ember", 0xFF7A3C),
		Map.entry("footman", 0x9AA8B8), Map.entry("archer", 0xA8C070),
		Map.entry("mayor", 0xFFC83C), Map.entry("child", 0xA8F0B0), Map.entry("guard", 0x86B0E8), Map.entry("none", 0xCFC4A0), Map.entry("nitwit", 0x8FE04A),
		Map.entry("armorer", 0xA9BCD0), Map.entry("butcher", 0xF08A80), Map.entry("cartographer", 0x7FD4C8), Map.entry("cleric", 0xD79BF0), Map.entry("farmer", 0xE6CF4F),
		Map.entry("fisherman", 0x5CC0F2), Map.entry("fletcher", 0xC9A97A), Map.entry("leatherworker", 0xD98B4E), Map.entry("librarian", 0xF2D0A8), Map.entry("mason", 0xB8B0A8),
		Map.entry("shepherd", 0xF7B8D8), Map.entry("toolsmith", 0x9C9CF0), Map.entry("weaponsmith", 0xE05A5A));

	private Voices() {
	}

	/** The color of a trade, or that of people without one, also for trades of other mods. */
	public static int color(String who) {
		return COLORS.getOrDefault(who, COLORS.get("none"));
	}

	public static int color(Villager villager) {
		return color(villager.isBaby() ? "child" : Mayors.isMayor(villager) ? "mayor" : Quests.job(villager));
	}

	/** A line in the chat. The words are in a lighter tone of the same color. */
	public static MutableComponent say(Component name, int color, Component words) {
		return Component.empty().append(Component.empty().append(name).append(":").withStyle(s -> s.withColor(color).withBold(true)))
			.append(" ").append(Component.empty().append(words).withStyle(s -> s.withColor(ARGB.srgbLerp(0.45f, 0xFF000000 | color, 0xFFFFFFFF) & 0xFFFFFF)));
	}

	public static MutableComponent say(Role who, Component words) {
		return say(who.title(), color(who.getSerializedName()), words);
	}
}
