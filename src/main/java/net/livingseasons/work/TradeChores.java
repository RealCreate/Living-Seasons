package net.livingseasons.work;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.work.TradePayloads.TradeAsk;
import net.livingseasons.work.TradePayloads.TradePage;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** What a trader does at the stall: puts a load together and goes to the next village with it, or sells to a caravan where no road leads away. */
final class TradeChores {
	/** They leave before this time of day, to be back by the evening. */
	private static final int LATEST = 5000;
	/** Longer ways are only taken if there is no other. */
	private static final int LONG = 800;
	/** A caravan pays less, and has room for less. */
	private static final float CARAVAN_PRICE = 0.8f;
	private static final int MOST_LISTED = 40;
	/** The ways that lead out of a village, while they are looked up. */
	static final Map<String, CompletableFuture<List<Trip>>> WAYS = new HashMap<>();

	static void clear() {
		WAYS.clear();
	}

	private TradeChores() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(TradePage.TYPE, TradePage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(TradeAsk.TYPE, TradeAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TradeAsk.TYPE, (payload, context) -> asked(context.player(), payload));
	}

	static void look(Site site, Consumer<Chore> found) {
		found.accept(new Pack(site.post.pos()));
	}

	/** Why a trader stays at home. */
	static Component idle(Hand hand) {
		MinecraftServer server = hand.level.getServer();
		Market market = Market.of(server, hand.town());
		String why = !VillagerConfig.INSTANCE.trading ? "off" : hand.store() == null ? "no_store" : market.sells.isEmpty() && market.buys.isEmpty() ? "no_list"
			: !market.mayGo(hand.self.getUUID(), Villages.today(server)) ? "was" : plan(hand, market, true, 1).isEmpty() ? "nothing" : "tomorrow";
		return why.equals("no_store") ? Component.translatable("livingseasons.doing.no_store").withStyle(net.minecraft.ChatFormatting.RED) : Component.translatable("livingseasons.doing.trade_" + why);
	}

	private static Market.Load plan(Hand hand, Market market, boolean road, float price) {
		int limit = Market.limit(hand.rank());
		return market.plan(hand.store(), hand.works().orders(), road ? limit : limit / 2, Villages.today(hand.level.getServer()), road, price);
	}

	private static @Nullable List<Trip> ways(ServerLevel level, String town) {
		CompletableFuture<List<Trip>> asked = WAYS.get(town);
		if (asked == null) {
			Town at = Towns.get(level.getServer(), town);
			String[] chunk = town.substring(town.lastIndexOf('/') + 1).split(",");
			if (at == null || at.isFounded() || chunk.length != 2 || !chunk[0].matches("-?\\d+") || !chunk[1].matches("-?\\d+")) {
				return List.of();
			}
			WAYS.put(town, asked = Errands.ask(level, at, Integer.parseInt(chunk[0]), Integer.parseInt(chunk[1])));
		}
		if (!asked.isDone()) {
			return null;
		}
		// Asked again the next time, because more land and more roads become known.
		WAYS.remove(town);
		return Errands.done(asked);
	}

	private static final class Pack extends Chore {
		Pack(BlockPos post) {
			super("pack", post, 160, 30, 0, null);
			reach = 3;
		}

		@Override
		boolean ready(Hand hand) {
			if (hand.chore == this) {
				return hand.store() != null;
			}
			MinecraftServer server = hand.level.getServer();
			Market market = Market.of(server, hand.town());
			return VillagerConfig.INSTANCE.trading && hand.me().job() == Job.TRADER && hand.store() != null && hand.level.getOverworldClockTime() % 24000 < LATEST && market.errand(hand.self.getUUID()) == null
				&& market.mayGo(hand.self.getUUID(), Villages.today(server)) && !plan(hand, market, true, 1).isEmpty();
		}

		@Override
		boolean begin(Hand hand) {
			// Only asks. What comes of it is taken once everything is packed.
			if (!WAYS.containsKey(hand.town())) {
				ways(hand.level, hand.town());
			}
			return true;
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 30 == 10) {
				hand.level.playSound(null, at, SoundEvents.BARREL_CLOSE, SoundSource.NEUTRAL, 0.5f, 1.1f);
				hand.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 3, 0.5, 0.3, 0.5, 0);
			}
		}

		@Override
		boolean stays() {
			return true;
		}

		@Override
		void finish(Hand hand) {
			MinecraftServer server = hand.level.getServer();
			Store store = hand.store();
			Market market = Market.of(server, hand.town());
			long today = Villages.today(server);
			List<Trip> ways = ways(hand.level, hand.town());
			// Not known yet: they ask again in a moment.
			if (store == null || ways == null || !market.mayGo(hand.self.getUUID(), today)) {
				return;
			}
			Trip trip = choose(hand, ways);
			Market.Load load = plan(hand, market, trip != null, trip != null ? 1 : CARAVAN_PRICE);
			List<ItemStack> goods = load.isEmpty() ? null : take(store, load);
			if (goods == null) {
				return;
			}
			market.goes(hand.self.getUUID(), load, today);
			String name = People.of(hand.self).fullName();
			if (trip == null) {
				Errands.coins(load.emeralds()).forEach(hand::carry);
				Errands.back(hand.level, market, name, Errands.CARAVAN, load.emeralds(), List.of(), false);
				return;
			}
			Town to = Towns.get(server, hand.level.dimension().identifier() + "/" + trip.to().chunkX() + "," + trip.to().chunkZ());
			Errand errand = new Errand(hand.self.getUUID(), name, to == null ? "" : to.name(), trip.to().chunkX(), trip.to().chunkZ(), trip.length(), goods, load.bought(), load.emeralds(), -1, false, false);
			market.errands.add(errand);
			market.save(server);
			Errands.begin(errand, trip);
		}

		/** One of the villages that are not too far, by chance. */
		private static @Nullable Trip choose(Hand hand, List<Trip> ways) {
			List<Trip> near = ways.stream().filter(t -> t.length() <= LONG).toList();
			return !near.isEmpty() ? near.get(hand.level.getRandom().nextInt(near.size())) : ways.stream().min(Comparator.comparingInt(Trip::length)).orElse(null);
		}

		/** Takes a load out of the storehouse, or nothing at all if a part of it is gone. */
		private static @Nullable List<ItemStack> take(Store store, Market.Load load) {
			if (load.paid() > store.plain(net.minecraft.world.item.Items.EMERALD) || load.sold().entrySet().stream().anyMatch(e -> store.plain(e.getKey()) < e.getValue())) {
				return null;
			}
			List<ItemStack> goods = new ArrayList<>();
			load.sold().forEach((item, count) -> pull(store, item, count, goods));
			pull(store, net.minecraft.world.item.Items.EMERALD, load.paid(), new ArrayList<>());
			return goods;
		}

		private static void pull(Store store, Item item, int count, List<ItemStack> into) {
			while (count > 0) {
				ItemStack got = store.take(s -> s.is(item) && s.getComponentsPatch().isEmpty(), count);
				if (got.isEmpty()) {
					return;
				}
				count -= got.getCount();
				into.add(got);
			}
		}
	}

	// --- The page ---

	private static void asked(ServerPlayer player, TradeAsk ask) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		if (lives == null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		Market market = Market.of(server, lives.town());
		Map<Item, Integer> list = ask.buy() ? market.buys : market.sells;
		if (ask.much() >= -1 && (ask.buy() ? Market.BUYS : Market.SELLS).containsKey(ask.item())) {
			// For what is sold, 0 is a number too: nothing of it stays.
			if (ask.much() < 0 || ask.buy() && ask.much() == 0) {
				list.remove(ask.item());
			} else if (list.containsKey(ask.item()) || list.size() < MOST_LISTED) {
				list.put(ask.item(), Math.min(ask.much(), 4096));
				Deeds.event(player, "trade", ask.buy() ? "wanted" : "offered", 1);
			}
			market.save(server);
		}
		open(player, lives, market);
	}

	private static void open(ServerPlayer player, HomeVillages.Residence lives, Market market) {
		MinecraftServer server = player.level().getServer();
		Town town = Towns.get(server, lives.town());
		ServerLevel level = town == null ? null : server.getLevel(town.dimension());
		if (level == null) {
			return;
		}
		Store store = Store.of(level, Works.of(server, lives.town()));
		long today = Villages.today(server);
		List<TradePage.Ware> wares = new ArrayList<>();
		Market.SELLS.forEach((item, per) -> wares.add(new TradePage.Ware(item, false, per, store == null ? 0 : store.count(item), market.sells.getOrDefault(item, -1), Math.round(market.worth(item, today) * 100))));
		Market.BUYS.forEach((item, per) -> wares.add(new TradePage.Ware(item, true, per, store == null ? 0 : store.count(item), market.buys.getOrDefault(item, 0), 100)));
		List<Component> news = new ArrayList<>();
		for (Errand e : market.errands) {
			news.add(Component.translatable("livingseasons.trade.news." + (e.walked < 0 ? "packs" : e.isBack() ? "back" : e.isThere() ? "there" : "out"), e.name, Errands.place(e.to)));
		}
		for (Market.Report r : market.reports) {
			int things = r.bought().stream().mapToInt(ItemStack::getCount).sum();
			news.add(Component.translatable("livingseasons.trade.report" + (r.robbed() ? ".robbed" : things > 0 ? ".with" : ""), r.town().equals(Errands.CARAVAN) ? Component.translatable("livingseasons.trade.a_caravan") : Errands.place(r.town()), r.emeralds(), things));
		}
		boolean trader = Work.workers(level, lives.town()).stream().anyMatch(v -> v.getAttachedOrThrow(Work.WORKER).job() == Job.TRADER);
		Work.send(player, new TradePage(lives.name(), store != null, trader, wares, news));
	}
}
