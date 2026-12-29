package net.livingseasons.villagers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.guards.Hiring;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.people.Talks;
import net.livingseasons.paths.Paths;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Changes to trading: prices by reputation, goods of the season for friends, and librarians without enchanted books. */
public final class Trading {
	/** What a villager has for friends this season. Offers remember themselves how often they were used. */
	private record Stock(int season, List<MerchantOffer> offers) {
		static final Codec<Stock> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("season").forGetter(Stock::season),
			MerchantOffer.CODEC.listOf().fieldOf("offers").forGetter(Stock::offers)
		).apply(i, Stock::new));
	}

	private static final AttachmentType<Stock> STOCK = AttachmentRegistry.<Stock>create(LivingSeasons.id("season_goods"), b -> b.persistent(Stock.CODEC));

	private Trading() {
	}

	/**
	 * Someone wants to trade.
	 *
	 * @return false if this villager wants nothing to do with them
	 */
	public static boolean begin(Villager villager, ServerPlayer player) {
		sellNoBooks(villager);
		putAway(villager);
		Town town = Villages.townOf(villager);
		if (town == null || player.isCreative() && !VillagerConfig.INSTANCE.reputation) {
			return true;
		}
		Standing standing = Villages.standing(player, town);
		if (standing == Standing.OUTLAW && !player.isCreative()) {
			villager.setUnhappyCounter(40);
			villager.playSound(net.minecraft.sounds.SoundEvents.VILLAGER_NO);
			if (VillagerConfig.INSTANCE.quests && !QuestBook.of(Quests.job(villager)).isEmpty()) {
				Quests.open(player, villager, town);
			} else {
				player.sendSystemMessage(Component.translatable("livingseasons.village.refused", town.name()).withStyle(ChatFormatting.RED), true);
			}
			return false;
		}
		if (standing.atLeast(Standing.FRIEND) && VillagerConfig.INSTANCE.seasonalTrades && SeasonClock.isActive()) {
			villager.getOffers().addAll(stock(villager).offers());
		}
		villager.getOffers().addAll(Hiring.offers(Quests.job(villager), standing));
		return true;
	}

	/** The trading screen is open. */
	public static void opened(Villager villager, ServerPlayer player) {
		Talks.atCounter(player, villager);
		Town town = Villages.townOf(villager);
		if (town != null) {
			Quests.atCounter(player, villager, town);
		}
	}

	/** Called whenever the game works out its own discounts, which stay as they are. */
	public static void price(Villager villager, Player player) {
		if (!(player instanceof ServerPlayer sp)) {
			return;
		}
		if (Paths.has(sp, PathPerk.HAGGLER)) {
			for (MerchantOffer offer : villager.getOffers()) {
				offer.addToSpecialPriceDiff(-Math.round(offer.getBaseCostA().getCount() * 0.1f));
			}
		}
		Town town = Villages.townOf(villager);
		if (town == null) {
			return;
		}
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		float part = switch (Villages.standing(sp, town)) {
			case OUTLAW, DISTRUSTED -> cfg.distrustedPrice;
			case STRANGER -> 0f;
			case FRIEND -> cfg.friendPrice;
			case HERO -> cfg.heroPrice;
		};
		if (part != 0f) {
			for (MerchantOffer offer : villager.getOffers()) {
				int change = Math.round(offer.getBaseCostA().getCount() * part);
				offer.addToSpecialPriceDiff(change == 0 && part > 0 ? 1 : change);
			}
		}
	}

	// --- Goods of the season ---

	/** Takes the goods of the season off the counter, so that only friends see them and none stays when the season is over. */
	public static void putAway(Villager villager) {
		MerchantOffers offers = villager.getOffers();
		offers.removeIf(o -> SeasonGoods.isSeasonal(o) || Hiring.isOffer(o));
	}

	private static Stock stock(Villager villager) {
		int now = SeasonClock.season().ordinal();
		Stock stock = villager.getAttached(STOCK);
		if (stock == null || stock.season != now) {
			stock = new Stock(now, SeasonGoods.of(Quests.job(villager), Season.values()[now]));
			villager.setAttached(STOCK, stock);
		}
		return stock;
	}

	/** New goods every day, together with those of the game. */
	public static void restocked(Villager villager) {
		Stock stock = villager.getAttached(STOCK);
		if (stock != null) {
			stock.offers.forEach(MerchantOffer::resetUses);
		}
	}

	// --- Librarians ---

	/** Puts other things a librarian sells in the place of enchanted books. */
	public static void sellNoBooks(Villager villager) {
		if (VillagerConfig.INSTANCE.librariansSellBooks || !RuneConfig.INSTANCE.runes || !(villager.level() instanceof ServerLevel level) || !Quests.job(villager).equals("librarian")) {
			return;
		}
		MerchantOffers offers = villager.getOffers();
		if (offers.stream().noneMatch(o -> o.getResult().is(Items.ENCHANTED_BOOK))) {
			return;
		}
		Set<Item> have = new HashSet<>();
		offers.forEach(o -> have.add(shown(o)));
		List<MerchantOffer> others = others(villager, level);
		for (int i = 0; i < offers.size(); i++) {
			if (offers.get(i).getResult().is(Items.ENCHANTED_BOOK)) {
				Optional<MerchantOffer> other = others.stream().filter(o -> have.add(shown(o))).findFirst();
				if (other.isPresent()) {
					offers.set(i, other.get());
				} else {
					offers.remove(i--);
				}
			}
		}
	}

	/** What makes a trade different from the others: what a villager sells, or buys for emeralds. */
	private static Item shown(MerchantOffer offer) {
		return offer.getResult().is(Items.EMERALD) ? offer.getBaseCostA().getItem() : offer.getResult().getItem();
	}

	/** Every trade without enchanted books that this villager could have by now, in random order. */
	private static List<MerchantOffer> others(Villager villager, ServerLevel level) {
		List<Holder<VillagerTrade>> trades = new ArrayList<>();
		for (int i = 1; i <= villager.getVillagerData().level(); i++) {
			ResourceKey<TradeSet> set = villager.getVillagerData().profession().value().getTrades(i);
			if (set != null) {
				level.registryAccess().lookupOrThrow(Registries.TRADE_SET).getOptional(set).ifPresent(s -> s.trades().forEach(trades::add));
			}
		}
		RandomSource random = villager.getRandom();
		LootContext context = new LootContext.Builder(new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, villager.position())
			.withParameter(LootContextParams.THIS_ENTITY, villager)
			.withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
			.create(LootContextParamSets.VILLAGER_TRADE)).create(Optional.empty());
		List<MerchantOffer> out = new ArrayList<>();
		while (!trades.isEmpty()) {
			MerchantOffer offer = trades.remove(random.nextInt(trades.size())).value().getOffer(context);
			if (offer != null && !offer.getResult().is(Items.ENCHANTED_BOOK)) {
				out.add(offer);
			}
		}
		return out;
	}

}
