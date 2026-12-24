package net.livingseasons.guards;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.Bands;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** People you can hire: friends of a village find a guide at its cartographer, and heroes find guards at its smiths. */
public final class Hiring {
	/** Tells these offers from all others. */
	private static final float MARK = 0.0541f;
	/** How far from a road a guide still finds it. */
	private static final int ROAD_NEAR = 160;

	public static final Item GUARD_CONTRACT = register("guard_contract", false);
	public static final Item GUIDE_CONTRACT = register("guide_contract", true);

	private record Wait(UUID player, CompletableFuture<List<Trip>> trips) {
	}

	private static final List<Wait> WAITING = new ArrayList<>();

	private Hiring() {
	}

	private static Item register(String name, boolean guide) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Contract(new Item.Properties().setId(key).stacksTo(16), guide));
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(GUIDE_CONTRACT);
			output.accept(GUARD_CONTRACT);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Wait wait : List.copyOf(WAITING)) {
				if (wait.trips.isDone()) {
					WAITING.remove(wait);
					ServerPlayer player = server.getPlayerList().getPlayer(wait.player);
					if (player != null) {
						if (wait.trips.isCompletedExceptionally()) {
							LivingSeasons.LOGGER.warn("Looking for a road for a guide failed", wait.trips.exceptionNow());
						}
						guide(player, wait.trips.isCompletedExceptionally() ? List.of() : wait.trips.join());
					}
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> WAITING.clear());
	}

	// --- At the counter ---

	/** What this villager can arrange for someone with this standing. */
	public static List<MerchantOffer> offers(String job, Standing standing) {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		List<MerchantOffer> offers = new ArrayList<>();
		if (job.equals("cartographer") && cfg.guides && standing.atLeast(Standing.FRIEND)) {
			offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, cfg.guidePrice), new ItemStack(GUIDE_CONTRACT), 3, 4, MARK));
		}
		if ((job.equals("weaponsmith") || job.equals("armorer")) && cfg.guards && standing.atLeast(Standing.HERO)) {
			offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, cfg.guardPrice), new ItemStack(GUARD_CONTRACT), 3, 4, MARK));
		}
		// Soldiers, who stay for as long as they live.
		boolean smith = job.equals("weaponsmith") || job.equals("armorer");
		if ((smith || job.equals("fletcher")) && BandConfig.INSTANCE.soldiers && standing.atLeast(Standing.FRIEND)) {
			offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, BandConfig.INSTANCE.soldierPrice), new ItemStack(smith ? Bands.FOOTMAN_OATH : Bands.ARCHER_OATH), 4, 4, MARK));
		}
		return offers;
	}

	public static boolean isOffer(MerchantOffer offer) {
		return offer.getPriceMultiplier() == MARK;
	}

	// --- The contracts ---

	private static final class Contract extends Item {
		private final boolean guide;

		Contract(Properties properties, boolean guide) {
			super(properties);
			this.guide = guide;
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (!(player instanceof ServerPlayer server)) {
				return InteractionResult.SUCCESS;
			}
			if (guide) {
				if (WAITING.stream().noneMatch(w -> w.player.equals(player.getUUID()))) {
					WAITING.add(new Wait(player.getUUID(), RoadTrips.passing(server.level(), player.getX(), player.getZ(), ROAD_NEAR)));
				}
				return InteractionResult.SUCCESS_SERVER;
			}
			if (hired(server).size() >= VillagerConfig.INSTANCE.mostGuards) {
				say(player, Component.translatable("livingseasons.hire.enough"), false);
				return InteractionResult.FAIL;
			}
			Guard guard = come(server);
			if (guard == null) {
				return InteractionResult.FAIL;
			}
			guard.enlist(player, level.getRandom().nextInt(Guard.LOOKS));
			guard.hire(level.getGameTime() + VillagerConfig.INSTANCE.guardDays * 24000L);
			player.getItemInHand(hand).consume(1, player);
			Deeds.event(server, "guard", "", 1);
			say(player, Component.translatable("livingseasons.hire.guard", VillagerConfig.INSTANCE.guardDays), true);
			return InteractionResult.SUCCESS_SERVER;
		}
	}

	/** The guards of a player who are around. */
	static List<Guard> hired(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Guard.class, player.getBoundingBox().inflate(64), g -> g.isHired() && !g.isGuide() && g.post() == player);
	}

	static void say(Player player, Component text, boolean good) {
		player.sendOverlayMessage(text.copy().withStyle(good ? ChatFormatting.GREEN : ChatFormatting.GOLD));
	}

	/** Someone new beside the player. */
	private static @Nullable Guard come(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 at = Guard.placeNear(level, player.blockPosition(), 3);
		Guard guard = at == null ? null : Guard.TYPE.create(level, EntitySpawnReason.EVENT);
		if (guard == null) {
			say(player, Component.translatable("livingseasons.hire.no_place"), false);
			return null;
		}
		guard.snapTo(at.x, at.y, at.z, player.getYRot() + 180, 0);
		level.addFreshEntity(guard);
		guard.playSound(SoundEvents.VILLAGER_YES);
		return guard;
	}

	/** Picks a village that the player has not been to, the closest along the roads from here. */
	private static void guide(ServerPlayer player, List<Trip> trips) {
		InteractionHand hand = player.getMainHandItem().is(GUIDE_CONTRACT) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		if (!player.getItemInHand(hand).is(GUIDE_CONTRACT)) {
			return;
		}
		String level = player.level().dimension().identifier() + "/";
		Trip best = trips.stream().flatMap(t -> java.util.stream.Stream.of(t, t.back()))
			.filter(t -> Villages.renown(player).get(level + t.to().chunkX() + "," + t.to().chunkZ()) == null)
			.filter(t -> t.length() - t.nearest(player.getX(), player.getZ()) > 60)
			.min(Comparator.comparingInt(t -> t.length() - t.nearest(player.getX(), player.getZ()))).orElse(null);
		if (best == null) {
			say(player, Component.translatable("livingseasons.hire.nowhere"), false);
			return;
		}
		Guard guard = come(player);
		if (guard != null) {
			guard.guide(player, best);
			player.getItemInHand(hand).consume(1, player);
			say(player, Component.translatable("livingseasons.hire.guide", best.length() - best.nearest(player.getX(), player.getZ())), true);
		}
	}
}
