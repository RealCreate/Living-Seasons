package net.livingseasons.halls;

import net.livingseasons.bosses.BossItems;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneDrops;
import net.livingseasons.danger.Danger;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.together.Company;
import net.livingseasons.together.Owed;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.List;
import java.util.UUID;

/** What the coffers hold beside the usual, and what everyone who helped against a keeper gets. */
public final class HallRewards {
	private HallRewards() {
	}

	static void init() {
		Owed.register("hall_keeper", HallRewards::pay);
	}

	/** What the season boss of a house leaves, or any of them in the last place. Never a heart. */
	static ItemStack material(ServerLevel level, House house) {
		House of = house == House.CLOSED ? House.FOUR[level.getRandom().nextInt(4)] : house;
		return new ItemStack(BossItems.material(of.beast));
	}

	/** How much of that lies in a coffer. */
	static int more(ServerLevel level, ServerPlayer player, Halls.Found hall, boolean rich) {
		int danger = Danger.worth(Danger.feltBy(player, Halls.danger(level, hall)));
		float many = (rich ? 1.2f : 0.35f) + 0.05f * danger + (Halls.strong(hall.plan().house) ? 0.7f : 0);
		return (int) many + (level.getRandom().nextFloat() < many % 1 ? 1 : 0);
	}

	static void won(ServerLevel level, Keeper keeper, int danger, List<UUID> fighters) {
		MutableComponent names = Component.empty();
		int said = 0;
		for (UUID who : fighters) {
			CompoundTag about = Company.won(new CompoundTag(), fighters.size());
			about.putString("house", keeper.house.id);
			about.putInt("danger", danger);
			Owed.pay(level.getServer(), who, "hall_keeper", about);
			if (level.getServer().getPlayerList().getPlayer(who) instanceof ServerPlayer p) {
				names.append(said++ == 0 ? "" : ", ").append(p.getDisplayName());
			}
		}
		if (said > 0) {
			level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("livingseasons.keeper.won", names, keeper.getType().getDescription()).withStyle(ChatFormatting.GOLD), false);
		}
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		if (!stack.isEmpty()) {
			player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
		}
	}

	private static void pay(ServerPlayer player, CompoundTag about, boolean late) {
		House house = null;
		for (House h : House.values()) {
			house = h.id.equals(about.getStringOr("house", "")) ? h : house;
		}
		if (house == null) {
			return;
		}
		ServerLevel level = player.level();
		int danger = about.getIntOr("danger", 0), worth = Danger.worth(danger);
		boolean first = Deeds.count(player, "keeper/" + house.id) == 0;
		if (first) {
			give(player, new ItemStack(HallItems.relic(house)));
		}
		if (house != House.CLOSED) {
			give(player, new ItemStack(HallItems.SEALS.get(house)));
			give(player, new ItemStack(BossItems.material(house.beast), 3 + worth / 4));
		} else {
			for (House h : House.FOUR) {
				give(player, new ItemStack(BossItems.material(h.beast), 3 + worth / 5));
			}
			give(player, new ItemStack(Items.NETHERITE_INGOT, 2));
		}
		give(player, new ItemStack(Items.DIAMOND, 2 + worth / 5));
		if (RuneConfig.INSTANCE.runes) {
			for (int i = 0; i < (house == House.CLOSED ? 4 : 1 + worth / 8); i++) {
				Holder<Enchantment> rune = RuneDrops.random(level, false, player.getRandom());
				if (rune != null) {
					give(player, Carving.stack(rune, house == House.CLOSED || danger >= RuneConfig.INSTANCE.greaterRunesFromLevel, 1));
				}
			}
		}
		if (SkillsConfig.INSTANCE.skills) {
			int xp = (house == House.CLOSED ? 1500 : 400) + 40 * worth;
			Skills.addXp(player, MountDemand.bestWeapon(Skills.data(player)), xp);
			Skills.addXp(player, Skill.TOUGHNESS, xp);
		}
		if (first) {
			player.sendSystemMessage(Component.translatable("livingseasons.keeper.relic", new ItemStack(HallItems.relic(house)).getHoverName()).withColor(house.color));
		}
		Deeds.event(player, "keeper", house.id, 1);
		Deeds.max(player, "max/keeper_danger", danger);
		if (Halls.strong(house)) {
			Deeds.event(player, "keeper_season", house.id, 1);
		}
		Company.paid(player, about, "keeper");
	}
}
