package net.livingseasons.danger;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.mixin.LootContextAccessor;
import net.livingseasons.skills.SkillLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Better loot further out: more in treasure chests, and more from mobs that a player beat in a fair fight. What there is to
 * find is in the loot tables danger/chest_1 to 8 and danger/fight_1 to 8, one for every tier of {@link Danger#tier}, made by
 * tools/danger/build_loot.py. It adds to what a table rolled, so near spawn everything is as in the game itself.
 */
final class DangerLoot {
	private DangerLoot() {
	}

	static void init() {
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (!((LootContextAccessor) context).livingseasons$visited().isEmpty()) {
				return;
			}
			String path = table.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
			if (path.startsWith("entities/")) {
				if (Compat.lootEntity(context, LootContextParams.THIS_ENTITY) instanceof Mob mob && context.getOptional(LootContextParams.LAST_DAMAGE_PLAYER) instanceof ServerPlayer player) {
					onWin(mob, player, context, drops);
				}
			} else if (path.equals("pots/village")) {
				// A pot holds one kind of thing, so further out it is sometimes something better instead of something more.
				Vec3 at = context.getOptional(LootContextParams.ORIGIN);
				if (at != null && Danger.level(context.getLevel(), BlockPos.containing(at)) > 0 && context.getRandom().nextFloat() < 0.2f) {
					List<ItemStack> better = new ArrayList<>();
					onChest(path, Danger.level(context.getLevel(), BlockPos.containing(at)), context, better);
					better.removeIf(ItemStack::isEmpty);
					if (!better.isEmpty()) {
						drops.clear();
						drops.add(better.getFirst());
					}
				}
			} else if (SkillLoot.isTreasure(path)) {
				Vec3 at = context.getOptional(LootContextParams.ORIGIN);
				if (at != null) {
					ServerPlayer player = Compat.lootEntity(context, LootContextParams.THIS_ENTITY) instanceof ServerPlayer p ? p : null;
					onChest(path, Danger.feltBy(player, Danger.level(context.getLevel(), BlockPos.containing(at))), context, drops);
				}
			}
		});
	}

	private static void onWin(Mob mob, ServerPlayer player, LootContext context, List<ItemStack> drops) {
		int danger = Fights.rewardLevel(mob, player);
		if (danger < 0) {
			return;
		}
		ServerLevel level = context.getLevel();
		RandomSource random = context.getRandom();
		Fights.won(level, mob.blockPosition());
		if (danger == 0 || !Danger.on()) {
			return;
		}
		int worth = Danger.worth(danger);
		List<ItemStack> usual = List.copyOf(drops);
		for (float more = 0.05f * worth; random.nextFloat() < more; more--) {
			for (ItemStack s : usual) {
				if (s.getMaxStackSize() > 1) {
					drops.add(s.copyWithCount(1));
				}
			}
		}
		if (random.nextFloat() < 0.04f + 0.008f * worth) {
			roll("fight_" + Danger.tier(danger), context, drops);
		}
		if (random.nextFloat() < 0.03f + 0.005f * worth) {
			ItemStack trophy = MobArmor.trophy(mob, level, danger, random);
			if (!trophy.isEmpty()) {
				drops.add(trophy);
			}
		}
		DragonMarks.loot(mob, player, danger, random, drops);
	}

	private static void onChest(String path, int danger, LootContext context, List<ItemStack> drops) {
		// There are many barrels in the mines along our roads, so only some have more.
		if (danger > 0 && (!path.endsWith("miners_barrel") || context.getRandom().nextFloat() < 0.25f)) {
			roll("chest_" + Danger.tier(danger), context, drops);
		}
	}

	private static void roll(String name, LootContext context, List<ItemStack> drops) {
		LootTable table = context.getLevel().getServer().reloadableRegistries()
			.getLootTable(ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("danger/" + name)));
		table.getRandomItemsRaw(context, drops::add);
	}
}
