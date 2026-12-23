package net.livingseasons.carving;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.mixin.LootContextAccessor;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.SkillLoot;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Upgrade;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Where runes come from: treasure chests, monsters you fought yourself, and enchanted books. Better ones further out. */
public final class RuneDrops {
	private RuneDrops() {
	}

	static void init() {
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (!RuneConfig.INSTANCE.runes || SkillLoot.isRolling()) {
				return;
			}
			Entity self = Compat.lootEntity(context, LootContextParams.THIS_ENTITY);
			if (self == null || !((LootContextAccessor) context).livingseasons$visited().isEmpty()) {
				return;
			}
			String path = table.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
			if (self instanceof ServerPlayer player) {
				if (SkillLoot.isTreasure(path)) {
					find(player, player.level(), far(player), true, context.getRandom(), drops);
				}
			} else if (self instanceof Enemy && path.startsWith("entities/") && Compat.lootEntity(context, LootContextParams.ATTACKING_ENTITY) instanceof ServerPlayer player) {
				int level = Fights.rewardLevel(self);
				if (level >= 0) {
					find(player, player.level(), Danger.on() ? level : far(player), false, context.getRandom(), drops);
				}
			}
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack book = player.getItemInHand(hand);
			if (!RuneConfig.INSTANCE.runes || !book.is(Items.ENCHANTED_BOOK) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			List<ItemStack> runes = Carving.fromBook(book);
			if (runes.isEmpty()) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer) {
				book.shrink(1);
				runes.add(new ItemStack(Items.BOOK));
				runes.forEach(s -> player.getInventory().placeItemBackInInventory(s, Prediction.SERVER_ONLY));
				level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
			}
			return InteractionResult.SUCCESS;
		});
	}

	/** The danger level, or what it would be here if danger by distance is turned off: runes still get better further out. */
	private static int far(ServerPlayer player) {
		return Danger.on() ? Danger.level(player.level(), player.blockPosition()) : Danger.levelAt(Math.hypot(player.getX(), player.getZ()));
	}

	private static void find(ServerPlayer player, ServerLevel level, int far, boolean chest, RandomSource random, List<ItemStack> drops) {
		RuneConfig cfg = RuneConfig.INSTANCE;
		SkillData data = Skills.data(player);
		float chance = chest ? cfg.chestRuneChance + far * cfg.chestRuneChancePerLevel : cfg.monsterRuneChance + far * cfg.monsterRuneChancePerLevel;
		if (data.has(Perk.RUNE_FINDER)) {
			chance *= 1.5f;
		}
		// A chance of more than one is one for sure and maybe another.
		int n = (int) chance + (random.nextFloat() < chance - (int) chance ? 1 : 0);
		for (int i = 0; i < n; i++) {
			Holder<Enchantment> rune = random(level, random);
			if (rune == null) {
				return;
			}
			drops.add(Carving.stack(rune, random.nextFloat() < greaterChance(far, data), 1));
			Skills.addXp(player, Skill.ENCHANTING, 20, false);
		}
	}

	/** The chance that a rune found this far out is a greater one. */
	static float greaterChance(int far, SkillData data) {
		RuneConfig cfg = RuneConfig.INSTANCE;
		float chance = far < cfg.greaterRunesFromLevel ? 0 : cfg.greaterRuneChance * (1 + (far - cfg.greaterRunesFromLevel) / 3f);
		return Math.min(0.9f, chance + data.value(Upgrade.KEEN_EYE));
	}

	/** Any enchantment but a curse. The common ones of the game are common here too. */
	public static @Nullable Holder<Enchantment> random(ServerLevel level, RandomSource random) {
		List<Holder.Reference<Enchantment>> all = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().filter(e -> !Runes.isCurse(e)).toList();
		int left = 0;
		for (Holder<Enchantment> e : all) {
			left += e.value().getWeight();
		}
		if (left <= 0) {
			return null;
		}
		left = random.nextInt(left);
		for (Holder<Enchantment> e : all) {
			left -= e.value().getWeight();
			if (left < 0) {
				return e;
			}
		}
		return null;
	}
}
