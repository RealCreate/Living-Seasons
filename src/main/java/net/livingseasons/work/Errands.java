package net.livingseasons.work;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.caravans.TradeCart;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Traders on their way. They are really at home, unseen and out of harm's way, and come back into view when the trip is over. */
public final class Errands {
	/** On a trader who is on the road. */
	public static final AttachmentType<Boolean> AWAY = AttachmentRegistry.<Boolean>create(LivingSeasons.id("trader_away"), b -> b.persistent(Codec.BOOL).syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	/** Blocks in a tick, as fast as a caravan. */
	private static final double PACE = 0.17;

	/** What is known of a trip only while the game runs. */
	private static final class Track {
		@Nullable CompletableFuture<List<Trip>> asked;
		@Nullable Trip out, back;
		@Nullable TradeCart cart;
		long later;
	}

	private static final Map<UUID, Track> TRACKS = new HashMap<>();

	private Errands() {
	}

	static void init() {
	}

	static void clear() {
		TRACKS.clear();
	}

	// --- Leaving ---

	/** Whether someone has loaded their things and only has to go. */
	static boolean waits(Hand hand) {
		Errand errand = Market.of(hand.level.getServer(), hand.town()).errand(hand.self.getUUID());
		return errand != null && !hand.self.hasAttached(AWAY);
	}

	/** @param trip the way there, which was just looked up */
	static void begin(Errand errand, Trip trip) {
		Track track = new Track();
		track.out = trip;
		track.back = trip.back();
		TRACKS.put(errand.trader, track);
	}

	/** They walk to where the road leaves the village, and go. */
	static Chore leave(Hand hand) {
		Track track = TRACKS.get(hand.self.getUUID());
		BlockPos at = hand.self.blockPosition();
		if (track != null && track.out != null) {
			BlockPos gate = BlockPos.containing(track.out.x()[0], track.out.y()[0] + 1, track.out.z()[0]);
			var land = HomeVillages.land(hand.level.getServer(), hand.town());
			if (land != null && gate.getX() > land.minX() - 24 && gate.getX() < land.maxX() + 24 && gate.getZ() > land.minZ() - 24 && gate.getZ() < land.maxZ() + 24 && hand.level.isLoaded(gate)) {
				at = hand.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gate);
			}
		}
		return new Chore("set_off", at, 10, 0, 0, null) {
			@Override
			boolean ready(Hand hand) {
				return waits(hand);
			}

			@Override
			boolean must() {
				return true;
			}

			/** Nobody finds a way across a whole village at once, so they go from corner to corner. */
			@Override
			Vec3 way(Hand hand) {
				Vec3 to = where(), from = hand.self.position();
				double far = Math.hypot(to.x - from.x, to.z - from.z);
				if (far < 24) {
					return to;
				}
				BlockPos next = BlockPos.containing(from.x + (to.x - from.x) * 20 / far, 0, from.z + (to.z - from.z) * 20 / far);
				return Vec3.atBottomCenterOf(hand.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, next));
			}

			@Override
			void finish(Hand hand) {
				Errand errand = Market.of(hand.level.getServer(), hand.town()).errand(hand.self.getUUID());
				if (errand != null) {
					errand.walked = Math.max(0, errand.walked);
					hide(hand.self);
				}
			}
		};
	}

	private static void hide(Villager self) {
		self.setAttached(AWAY, true);
		self.setNoAi(true);
		self.setInvisible(true);
		self.setPermanentlyInvulnerable(true);
	}

	private static void show(Villager self) {
		self.removeAttached(AWAY);
		self.setNoAi(false);
		self.setInvisible(false);
		self.setPermanentlyInvulnerable(false);
		if (self.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.POOF, self.getX(), self.getY() + 1, self.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
		}
	}

	// --- On the way ---

	static void tick(Villager self) {
		if (!(self.level() instanceof ServerLevel level) || People.of(self) == null) {
			return;
		}
		MinecraftServer server = level.getServer();
		Market market = Market.of(server, People.of(self).home());
		Errand errand = market.errand(self.getUUID());
		// Nobody plays here any more, or they are no trader now.
		if (errand == null || !self.hasAttached(Work.WORKER) || HomeVillages.land(server, market.town) == null) {
			market.errands.removeIf(e -> e.trader.equals(self.getUUID()));
			end(self);
			return;
		}
		Track track = TRACKS.computeIfAbsent(self.getUUID(), id -> new Track());
		boolean there = errand.isThere(), back = errand.isBack();
		if (track.cart != null) {
			drive(level, market, errand, track, back);
		} else {
			errand.walked += PACE;
			if (level.getGameTime() % 10 == 0 && !errand.isThere() && !errand.isDone() && level.getGameTime() >= track.later && look(level, errand, track)) {
				Trip trip = back ? track.back : track.out;
				int at = Math.clamp((int) (errand.walked - (back ? errand.length + Errand.STAY : 0)), 0, trip.length() - 1);
				// Near either village it would only drive around the houses.
				if (at < trip.length() - 12) {
					track.cart = TradeCart.appear(level, trip, at, self, back ? errand.bought : errand.goods);
				}
			}
		}
		if (errand.isDone()) {
			home(self, level, market, errand);
		} else if (level.getGameTime() % 200 == 0 || there != errand.isThere()) {
			market.save(server);
		}
	}

	private static void drive(ServerLevel level, Market market, Errand errand, Track track, boolean back) {
		TradeCart cart = track.cart;
		Trip trip = back ? track.back : track.out;
		boolean goes = cart.tick(level);
		int start = back ? errand.length + Errand.STAY : 0, end = trip.length() - 1;
		errand.walked = Math.max(errand.walked, start + (double) cart.index());
		if (cart.fell()) {
			errand.rob();
			tell(level, market.town, Component.translatable("livingseasons.trade.robbed", errand.name).withStyle(ChatFormatting.RED));
			HomeVillages.residents(level.getServer(), market.town).forEach(p -> Deeds.event(p, "trade", "robbed", 1));
		}
		if (!errand.met && level.getGameTime() % 100 == 0 && cart.index() > 60 && end - cart.index() > 60 && trip.onLand(cart.index())) {
			// Only while someone who lives there is close enough to help.
			ServerPlayer near = HomeVillages.residents(level.getServer(), market.town).stream().filter(p -> p.level() == level && p.gameMode.isSurvival() && p.distanceTo(cart.cart()) < 40).findFirst().orElse(null);
			if (near != null && level.getRandom().nextInt(6) == 0) {
				errand.met = level.getRandom().nextFloat() >= VillagerConfig.INSTANCE.caravanRobbers || cart.ambush(level);
				if (cart.isAlarmed(level)) {
					near.sendSystemMessage(Component.translatable("livingseasons.trade.attacked", errand.name).withStyle(ChatFormatting.RED), true);
				}
			}
		}
		if (cart.index() >= end) {
			errand.walked = start + errand.length;
			goes = false;
		}
		if (!goes) {
			cart.vanish();
			track.cart = null;
			track.later = level.getGameTime() + 600;
		}
	}

	/** After the world was loaded again, the way has to be looked up. @return whether it is known */
	private static boolean look(ServerLevel level, Errand errand, Track track) {
		if (track.out != null) {
			return true;
		}
		if (track.asked == null) {
			// From the other end, because the village they come from may have more than one.
			track.asked = ask(level, Towns.get(level.getServer(), level.dimension().identifier() + "/" + errand.chunkX + "," + errand.chunkZ), errand.chunkX, errand.chunkZ);
		}
		if (!track.asked.isDone()) {
			return false;
		}
		for (Trip trip : done(track.asked)) {
			if (Math.abs(trip.length() - errand.length) <= 2) {
				track.back = trip;
				track.out = trip.back();
			}
		}
		track.asked = null;
		if (track.out == null) {
			track.later = level.getGameTime() + 6000;
		}
		return track.out != null;
	}

	static CompletableFuture<List<Trip>> ask(ServerLevel level, Towns.@Nullable Town town, int chunkX, int chunkZ) {
		return RoadTrips.from(level, chunkX, chunkZ, town == null ? chunkX * 16 + 8 : town.center().getX(), town == null ? chunkZ * 16 + 8 : town.center().getZ());
	}

	static List<Trip> done(CompletableFuture<List<Trip>> asked) {
		return asked.isCompletedExceptionally() ? List.of() : asked.join();
	}

	// --- Coming home ---

	private static void end(Villager self) {
		Track track = TRACKS.remove(self.getUUID());
		if (track != null && track.cart != null) {
			track.cart.vanish();
		}
		show(self);
	}

	private static void home(Villager self, ServerLevel level, Market market, Errand errand) {
		MinecraftServer server = level.getServer();
		market.errands.remove(errand);
		end(self);
		List<ItemStack> bag = new ArrayList<>(self.getAttachedOrElse(Work.BAG, List.of()));
		coins(errand.emeralds).forEach(bag::add);
		errand.bought.forEach(s -> bag.add(s.copy()));
		self.setAttached(Work.BAG, List.copyOf(bag));
		back(level, market, errand.name, errand.to, errand.emeralds, errand.bought, errand.robbed);
		for (ServerPlayer player : HomeVillages.residents(server, market.town)) {
			Deeds.event(player, "trade", "trip", 1);
			if (errand.met && !errand.robbed) {
				Deeds.event(player, "trade", "safe", 1);
			}
		}
	}

	static List<ItemStack> coins(int emeralds) {
		List<ItemStack> out = new ArrayList<>();
		for (int n = emeralds; n > 0; n -= 64) {
			out.add(new ItemStack(Items.EMERALD, Math.min(64, n)));
		}
		return out;
	}

	/** Writes down how it went, and tells those who live there. */
	static void back(ServerLevel level, Market market, String name, String to, int emeralds, List<ItemStack> bought, boolean robbed) {
		market.report(new Market.Report(name, to, emeralds, bought, robbed, Villages.today(level.getServer())));
		market.save(level.getServer());
		int things = bought.stream().mapToInt(ItemStack::getCount).sum();
		tell(level, market.town, Component.translatable("livingseasons.trade." + (to.equals(CARAVAN) ? "caravan" : things > 0 ? "back_with" : "back"), name, emeralds, things).withStyle(ChatFormatting.GOLD));
		for (ServerPlayer player : HomeVillages.residents(level.getServer(), market.town)) {
			Deeds.event(player, "trade", "emeralds", emeralds);
			Deeds.event(player, "trade", "bought", things);
		}
	}

	/** Stands for the name of a village in a report when a caravan came by. */
	static final String CARAVAN = "#caravan";

	private static void tell(ServerLevel level, String town, Component what) {
		HomeVillages.residents(level.getServer(), town).forEach(p -> p.sendSystemMessage(what));
	}

	/** What a trader on the road is doing, or null for all others. */
	static @Nullable Component doing(Villager villager) {
		if (!villager.hasAttached(AWAY) || !(villager.level() instanceof ServerLevel level)) {
			return null;
		}
		Errand errand = Market.of(level.getServer(), People.of(villager).home()).errand(villager.getUUID());
		return errand == null ? null : Component.translatable("livingseasons.doing.trade_" + (errand.isBack() ? "back" : errand.isThere() ? "there" : "out"), place(errand.to));
	}

	static Component place(String town) {
		return town.isEmpty() ? Component.translatable("livingseasons.trade.next_village") : Component.literal(town);
	}

	/** For tests: what is on the road for someone now. */
	static @Nullable TradeCart cart(Villager trader) {
		Track track = TRACKS.get(trader.getUUID());
		return track == null ? null : track.cart;
	}
}
