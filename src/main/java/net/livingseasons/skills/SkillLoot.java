package net.livingseasons.skills;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.compat.Compat;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.Paths;
import net.livingseasons.mixin.LootContextAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everything the skills do to loot: Luck in treasure chests and vaults, what a Fishing catch brings up, and the perks
 * that make mobs drop more. It adds to whatever the loot table rolled, so data packs and other mods keep their loot.
 */
public final class SkillLoot {
	/** Set while we roll a table ourselves, so that our own rolls don't earn or add anything. Server thread only. */
	private static boolean rolling;

	private SkillLoot() {
	}

	/** Whether a table is rolled only to pick something from it, and nothing should be added. */
	public static boolean isRolling() {
		return rolling;
	}

	static void init() {
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (rolling || !SkillsConfig.INSTANCE.skills) {
				return;
			}
			Entity self = Compat.lootEntity(context, LootContextParams.THIS_ENTITY);
			if (self == null || !((LootContextAccessor) context).livingseasons$visited().isEmpty()) {
				return; // nobody is behind this roll, or it is a table inside another table
			}
			String path = table.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
			if (self instanceof ServerPlayer player) {
				if (isTreasure(path)) {
					onChest(player, path, table.value(), context, drops);
				} else if (path.startsWith("archaeology/")) {
					Skills.addXp(player, Skill.LUCK, 25);
				}
			} else if (self instanceof FishingHook hook) {
				if (path.equals(BuiltInLootTables.FISHING.identifier().getPath()) && hook.getPlayerOwner() instanceof ServerPlayer player) {
					onCatch(player, hook, context, drops);
				}
			} else if (path.startsWith("entities/") && Compat.lootEntity(context, LootContextParams.ATTACKING_ENTITY) instanceof ServerPlayer player) {
				onKill(player, self, context.getRandom(), drops);
			}
		});
	}

	/** Chests, barrels, chest minecarts and vaults that hold generated treasure. Dispensers in traps use these tables too. */
	public static boolean isTreasure(String table) {
		return (table.startsWith("chests/") || table.contains("/chests/")) && !table.contains("dispenser");
	}

	/** The kind of place a chest stands in: "village", "stronghold", "bastion" and so on. */
	static String place(String table) {
		int folder = table.indexOf("/chests/");
		if (folder > 0) {
			return table.substring(0, folder); // zombie_dungeon/chests/common, in YUNG's dungeons
		}
		String name = table.substring("chests/".length());
		int slash = name.indexOf('/');
		if (slash > 0) {
			return name.substring(0, slash);
		}
		for (String place : new String[]{"stronghold", "bastion", "shipwreck", "underwater_ruin", "ancient_city"}) {
			if (name.startsWith(place)) {
				return place;
			}
		}
		return name;
	}

	private static int chestXp(String place) {
		return switch (place) {
			case "miners_barrel" -> 20;
			case "village", "igloo_chest", "spawn_bonus_chest" -> 50;
			case "end_city_treasure", "ancient_city", "bastion", "stronghold", "trial_chambers", "woodland_mansion" -> 160;
			default -> 80;
		};
	}

	private static void onChest(ServerPlayer player, String path, LootTable table, LootContext context, List<ItemStack> drops) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		String place = place(path);
		Skills.addXp(player, Skill.LUCK, chestXp(place));
		Skills.trialEvent(player, Skill.LUCK, Trial.Kind.CHEST, place, 1, 0);

		SkillData data = Skills.data(player);
		List<ItemStack> found = new ArrayList<>();
		if (context.getRandom().nextFloat() < Leveling.bonus(data, Skill.LUCK, SkillsConfig.INSTANCE.luckyFindChanceAtMax)) {
			found.add(bestOf(table, context, 2));
		}
		if (Paths.has(player, PathPerk.KEEN_EYE) && context.getRandom().nextFloat() < 0.2f) {
			found.add(bestOf(table, context, 2));
		}
		if (data.has(Perk.JACKPOT) && context.getRandom().nextFloat() < 0.1f) {
			found.add(bestOf(table(player, context.getRandom().nextBoolean() ? BuiltInLootTables.END_CITY_TREASURE : BuiltInLootTables.BASTION_TREASURE), context, 3));
		}
		found.removeIf(ItemStack::isEmpty);
		if (found.isEmpty()) {
			return;
		}
		drops.addAll(found);
		var text = Component.literal("Lucky find: ").withStyle(ChatFormatting.GOLD);
		for (int i = 0; i < found.size(); i++) {
			ItemStack s = found.get(i);
			text.append(Component.literal((i > 0 ? ", " : "") + (s.getCount() > 1 ? s.getCount() + " " : "")).withStyle(ChatFormatting.WHITE))
				.append(Component.empty().withStyle(ChatFormatting.WHITE).append(s.getHoverName()));
		}
		player.sendSystemMessage(text);
		player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.2f);
	}

	private static void onCatch(ServerPlayer player, FishingHook hook, LootContext context, List<ItemStack> drops) {
		if (drops.isEmpty() || player.isCreative()) {
			return;
		}
		SkillData data = Skills.data(player);
		RandomSource random = context.getRandom();
		String kind = catchKind(drops.getFirst());
		// A second 5% chance, on top of the game's own.
		if (data.has(Perk.TREASURE_ANGLER) && !kind.equals("treasure") && hook.isOpenWaterFishing() && random.nextFloat() < 0.053f) {
			List<ItemStack> treasure = roll(table(player, BuiltInLootTables.FISHING_TREASURE), context);
			if (!treasure.isEmpty()) {
				drops.clear();
				drops.addAll(treasure);
				kind = "treasure";
			}
		}
		Skills.addXp(player, Skill.FISHING, switch (kind) {
			case "treasure" -> 40;
			case "junk" -> 8;
			default -> 15;
		});
		Skills.trialEvent(player, Skill.FISHING, Trial.Kind.CATCH, kind, 1, 0);
		if (kind.equals("treasure")) {
			Skills.addXp(player, Skill.LUCK, 15);
		}
		if (random.nextFloat() < (data.has(Perk.DOUBLE_CATCH) ? 0.2f : 0f) + data.value(Upgrade.FULL_CREEL)) {
			drops.add(drops.getFirst().copy());
		}
		if (data.has(Perk.SALVAGER) && random.nextFloat() < 0.05f) {
			ItemStack salvage = bestOf(table(player, BuiltInLootTables.SHIPWRECK_TREASURE), context, 1);
			if (!salvage.isEmpty()) {
				drops.add(salvage);
			}
		}
	}

	/** The fish's id, "treasure" or "junk". */
	static String catchKind(ItemStack stack) {
		if (stack.is(ItemTags.FISHES)) {
			return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		}
		return stack.isEnchanted() || stack.is(Items.ENCHANTED_BOOK) || stack.is(Items.NAME_TAG) || stack.is(Items.SADDLE) || stack.is(Items.NAUTILUS_SHELL)
			? "treasure" : "junk";
	}

	private static void onKill(ServerPlayer player, Entity killed, RandomSource random, List<ItemStack> drops) {
		SkillData data = Skills.data(player);
		if (killed instanceof Animal && random.nextFloat() < data.value(Upgrade.PLENTY)) {
			for (ItemStack s : List.copyOf(drops)) {
				drops.add(s.copy());
			}
		}
		if (killed instanceof Enemy && random.nextFloat() < data.value(Upgrade.GEM_EYE)) {
			drops.add(new ItemStack(Items.EMERALD));
		}
		if (killed instanceof Enemy && data.has(Perk.LUCKY_STRIKE) && random.nextFloat() < 0.1f) {
			for (ItemStack s : List.copyOf(drops)) {
				drops.add(s.copy());
			}
		} else if (killed instanceof Animal && data.has(Perk.BUTCHER)) {
			for (ItemStack s : List.copyOf(drops)) {
				if (!s.isEmpty() && s.getMaxStackSize() > 1) {
					drops.add(s.copyWithCount(1));
				}
			}
		}
	}

	private static LootTable table(ServerPlayer player, ResourceKey<LootTable> key) {
		return player.level().getServer().reloadableRegistries().getLootTable(key);
	}

	private static List<ItemStack> roll(LootTable table, LootContext context) {
		List<ItemStack> out = new ArrayList<>();
		rolling = true;
		try {
			table.getRandomItemsRaw(context, out::add);
		} finally {
			rolling = false;
		}
		return out;
	}

	/** Rolls a table a few times and keeps only the best stack of it all. */
	private static ItemStack bestOf(LootTable table, LootContext context, int rolls) {
		ItemStack best = ItemStack.EMPTY;
		for (int i = 0; i < rolls; i++) {
			for (ItemStack s : roll(table, context)) {
				if (!s.isEmpty() && (best.isEmpty() || worth(s) > worth(best))) {
					best = s;
				}
			}
		}
		return best;
	}

	/** A rough idea of how glad a player is to find this. Works for items of other mods through their rarity. */
	static int worth(ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
		int base = switch (id) {
			case "enchanted_golden_apple", "heavy_core" -> 100;
			case "netherite_ingot", "netherite_upgrade_smithing_template" -> 90;
			case "ancient_debris", "netherite_scrap", "trident", "totem_of_undying" -> 80;
			case "diamond", "golden_apple", "netherite_block", "diamond_block" -> 60;
			case "enchanted_book" -> 50;
			case "emerald", "emerald_block", "saddle", "name_tag", "ender_pearl", "golden_carrot" -> 30;
			case "gold_ingot", "gold_block", "iron_block" -> 25;
			case "iron_ingot", "lapis_lazuli", "obsidian" -> 20;
			default -> id.startsWith("diamond_") ? 65 : id.startsWith("music_disc") || id.endsWith("smithing_template") ? 45
				: id.endsWith("horse_armor") || id.startsWith("iron_") ? 22 : 5;
		};
		return base + stack.getRarity().ordinal() * 5 + (stack.isEnchanted() ? 10 : 0);
	}
}
