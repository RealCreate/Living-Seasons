package net.livingseasons.client.viewers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.Runes;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Elder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.ArrayList;
import java.util.List;

/**
 * Where everything comes from that can't be crafted, as pages of text for item viewers. A new item without a recipe needs a
 * line here and a text in "livingseasons.viewer.from.". ViewersTest fails for an item of ours that has neither.
 */
public final class Sources {
	/** @param items what the text is about. They share one page */
	public record Source(List<ItemStack> items, Component text) {
	}

	/** The key of the text, then the items it is about. */
	private static final String[][] FROM = {
		{"rune_dust", "rune_dust"}, {"greater_rune_dust", "greater_rune_dust"},
		{"fire_opal", "fire_opal"}, {"fire_opal_ore", "fire_opal_ore"},
		{"footman_oath", "footman_oath"}, {"archer_oath", "archer_oath"}, {"guide_contract", "guide_contract"}, {"guard_contract", "guard_contract"},
		{"star_shard", "star_shard"}, {"lumen_fruit", "lumen_fruit"}, {"ender_amber", "ender_amber"}, {"gale_heart", "gale_heart"}, {"star_compass", "star_compass"},
		{"dragon_scroll", "dragon_scroll"}, {"dragon_scale", "dragon_scale"}, {"dragon_wings", "dragon_wings"}, {"battle_scrap", "battle_scrap"},
		{"elder_scale", "elder_scale"}, {"elder_horn", "elder_horn"}, {"waking_dragon_egg", "waking_dragon_egg"},
		{"voidstone", "voidstone"}, {"turf", "chorus_moss", "starlit_turf", "amber_turf"},
		{"duskwood", "duskwood_log"}, {"amberwood", "amberwood_log"}, {"stripped", "stripped_duskwood_log", "stripped_amberwood_log"},
		{"weeping_amberwood_log", "weeping_amberwood_log"},
		{"leaves", "duskwood_leaves", "amberwood_leaves"},
		{"dusk_sprouts", "dusk_sprouts"}, {"starlit_grass", "starlit_grass"}, {"amber_fern", "amber_fern"}, {"starbloom", "starbloom"}, {"glowcap", "glowcap"}, {"lumen_vines", "lumen_vines"},
		{"crystal", "azure_crystal", "rose_crystal"}, {"crystal_cluster", "azure_crystal_cluster", "rose_crystal_cluster"},
		{"gale_vent", "gale_vent"}, {"star_altar", "star_altar"}, {"season_altar", "season_altar"},
		{"hall_chart", "hall_chart"}, {"hall_seal", "thorn_seal", "cinder_seal", "hollow_seal", "frost_seal"}, {"fourfold_seal", "fourfold_seal"},
		{"hall_relic", "vine_hook", "forge_hammer", "seeing_lantern", "frost_horn"}, {"waymakers_key", "waymakers_key"},
		{"season_material", "living_thorn", "ember_slag", "hollow_wood", "eternal_ice"}, {"season_heart", "thornheart", "cinderheart", "hollowheart", "frostheart"},
		{"season_feast", "feast_turkey", "feast_pie", "feast_corn"},
		{"leaf_pile", "leaf_pile"}, {"scorched_earth", "scorched_earth"},
	};

	private Sources() {
	}

	public static List<Source> all(HolderLookup.Provider registries) {
		List<Source> out = new ArrayList<>();
		if (RuneConfig.INSTANCE.runes) {
			for (boolean greater : new boolean[]{false, true}) {
				List<ItemStack> anywhere = new ArrayList<>(), chambers = new ArrayList<>();
				Pages.runes(registries).stream().filter(e -> !Runes.isLegendary(e)).forEach(e -> (Runes.fromChambers(e) ? chambers : anywhere).add(Carving.stack(e, greater, 1)));
				out.add(new Source(anywhere, text(greater ? "greater_rune" : "rune")));
				out.add(new Source(chambers, text("chamber_rune")));
			}
			out.add(new Source(Pages.runes(registries).stream().filter(Runes::isLegendary).map(e -> Carving.stack(e, true, 1)).toList(), text("legendary_rune")));
		}
		for (String[] from : FROM) {
			List<ItemStack> items = new ArrayList<>();
			for (int i = 1; i < from.length; i++) {
				items.add(ours(from[i]));
			}
			out.add(new Source(items, text(from[0])));
		}
		for (DragonKind kind : DragonKind.values()) {
			String id = kind.getSerializedName();
			out.add(new Source(List.of(ours(id + "_scale")), text("kind_scale", name(kind))));
			out.add(new Source(List.of(ours(id + "_morsel")), text("morsel", name(kind))));
			out.add(new Source(List.of(ours(id + "_memory")), text("memory", name(kind))));
		}
		out.add(new Source(List.of(new ItemStack(Items.DRAGON_EGG)), text("dragon_egg")));
		out.add(new Source(List.of(PotionContents.createItemStack(Items.POTION, Elder.POTION)), text("elder_sight")));
		return out;
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("livingseasons.viewer.from." + key, args);
	}

	/** Without its color, which is hard to read on the pages of the viewers. */
	private static Component name(DragonKind kind) {
		return Component.translatable("livingseasons.dragon.kind." + kind.getSerializedName());
	}

	private static ItemStack ours(String name) {
		Item item = BuiltInRegistries.ITEM.getValue(LivingSeasons.id(name));
		return new ItemStack(item);
	}
}
