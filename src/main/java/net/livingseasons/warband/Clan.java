package net.livingseasons.warband;

import net.livingseasons.season.Season;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The four peoples of marauders. Each marches in its own season. */
public enum Clan {
	THORN("thorn", Season.SPRING, DyeColor.GREEN, BossEvent.BossBarColor.GREEN, Items.IRON_SPEAR, Items.IRON_AXE),
	CINDER("cinder", Season.SUMMER, DyeColor.ORANGE, BossEvent.BossBarColor.YELLOW, Items.GOLDEN_SWORD, Items.GOLDEN_AXE),
	HOLLOW("hollow", Season.FALL, DyeColor.PURPLE, BossEvent.BossBarColor.PURPLE, Items.STONE_SWORD, Items.STONE_AXE),
	FROST("frost", Season.WINTER, DyeColor.LIGHT_BLUE, BossEvent.BossBarColor.BLUE, Items.IRON_SWORD, Items.IRON_AXE);

	public final String id;
	private final Season season;
	final DyeColor color;
	final BossEvent.BossBarColor bar;
	final Item blade;
	final Item axe;

	Clan(String id, Season season, DyeColor color, BossEvent.BossBarColor bar, Item blade, Item axe) {
		this.id = id;
		this.season = season;
		this.color = color;
		this.bar = bar;
		this.blade = blade;
		this.axe = axe;
	}

	static Clan of(Season season) {
		for (Clan clan : values()) {
			if (clan.season == season) {
				return clan;
			}
		}
		return HOLLOW;
	}

	public Component title() {
		return Component.translatable("livingseasons.army." + id);
	}
}
