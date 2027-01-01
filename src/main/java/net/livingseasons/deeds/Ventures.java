package net.livingseasons.deeds;

import net.livingseasons.book.Explored;
import net.livingseasons.book.Waypoints;
import net.livingseasons.carts.Cage;
import net.livingseasons.carts.Cart;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.carving.Runes;
import net.livingseasons.danger.Danger;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.Drake;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.PathData;
import net.livingseasons.paths.Paths;
import net.livingseasons.story.Lore;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Villages;
import net.livingseasons.world.SeasonServer;
import net.livingseasons.worldgen.rivers.RiverCaves;
import net.livingseasons.worldgen.rivers.RiverNetwork.Tunnel;
import net.livingseasons.ships.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/** The part of {@link Watcher} that is about what Living Seasons adds to the game: carts, dragons, danger, paths and the book. */
final class Ventures {
	/** Nothing we count is faster than this many blocks a second. Whoever moved further was carried by magic. */
	private static final double FASTEST = 100;
	/** From here on it counts as far out: monsters wear armor and hit hard. */
	static final int FAR = 5;

	/** Where a player was when the day began, or where a runestone or a portal took them since. */
	private record Morning(long day, ResourceKey<Level> dimension, Vec3 place) {
	}

	/** Someone on a river inside a mountain: at which of its two mouths they came in, if they did not start in the middle. */
	private record Sailing(Tunnel tunnel, boolean first, boolean fromMouth) {
	}

	private static final Map<ServerPlayer, Sailing> SAILING = new WeakHashMap<>();
	private static final Map<ServerPlayer, Morning> MORNINGS = new WeakHashMap<>();

	private Ventures() {
	}

	/** Once a second. */
	static void look(ServerPlayer player, ServerLevel level, BlockPos pos, @Nullable Vec3 before) {
		double way = before == null ? 0 : player.position().subtract(before).horizontalDistance();
		boolean jumped = way > FASTEST;
		int moved = jumped ? 0 : (int) Math.round(way);
		day(player, level, jumped);
		danger(player, level, pos);
		if (player.getVehicle() instanceof Cart cart) {
			cart(player, cart, moved);
		} else if (player.getVehicle() instanceof Ship ship) {
			ship(player, level, ship, moved);
		} else if (player.getVehicle() instanceof Dragon dragon && !(dragon instanceof ElderDragon)) {
			flight(player, dragon, moved);
		}
		riverCave(player, level, pos, jumped);
		if (player.tickCount / 20 % 5 == 1) {
			now(player, level);
		}
	}

	/** How far from where the day began, as the crow flies. */
	private static void day(ServerPlayer player, ServerLevel level, boolean jumped) {
		long day = level.getServer().overworld().getOverworldClockTime() / 24000;
		Morning morning = MORNINGS.get(player);
		if (morning == null || jumped || morning.day != day || morning.dimension != level.dimension()) {
			MORNINGS.put(player, new Morning(day, level.dimension(), player.position()));
		} else {
			Deeds.max(player, "max/day_trip", (int) player.position().subtract(morning.place).horizontalDistance());
		}
	}

	private static void danger(ServerPlayer player, ServerLevel level, BlockPos pos) {
		if (level.dimension() == Level.NETHER) {
			Deeds.max(player, "max/nether_far", (int) Math.hypot(pos.getX(), pos.getZ()));
		} else if (level.dimension() == Level.END) {
			Deeds.max(player, "max/end_far", (int) Math.hypot(pos.getX(), pos.getZ()));
		}
		int danger = Danger.feltBy(player, Danger.level(level, pos));
		Deeds.max(player, "max/danger", danger);
		if (danger >= FAR && level.dimension() == Level.OVERWORLD && level.isDarkOutside() && level.canSeeSky(BlockPos.containing(player.getEyePosition()))) {
			Deeds.add(player, "far_night", 1);
		}
	}

	private static void cart(ServerPlayer player, Cart cart, int moved) {
		if (moved == 0) {
			return;
		}
		if (cart.isGuided()) {
			Deeds.add(player, "caravan_ride", moved);
			return;
		}
		if (cart.getControllingPassenger() != player) {
			return;
		}
		Deeds.add(player, "cart", moved);
		Deeds.max(player, "max/cart", cart.tier().ordinal() + 1);
		Deeds.max(player, "max/cart_team", cart.animals().size());
		if (cart.load() >= 8) {
			Deeds.add(player, "cart_full", moved);
		}
		for (Entity cargo : cart.cargo()) {
			Entity who = cargo instanceof Cage cage ? cage.occupant() : cargo;
			if (who != null) {
				Explorer.once(player, "haul", BuiltInRegistries.ENTITY_TYPE.getKey(who.getType()).getPath());
			}
		}
	}

	private static void ship(ServerPlayer player, ServerLevel level, Ship ship, int moved) {
		if (moved == 0 || ship.getControllingPassenger() != player) {
			return;
		}
		Deeds.add(player, "sail", moved);
		Deeds.max(player, "max/ship", ship.tier().level());
		Deeds.max(player, "max/ship_pace", moved);
		if (ship.load() >= 8) {
			Deeds.add(player, "ship_full", moved);
		}
		if (ship.tailwind() > 0.25) {
			Deeds.add(player, "tailwind", moved);
		}
		if (level.isDarkOutside()) {
			Deeds.add(player, "sail_night", moved);
		}
		Deeds.max(player, "max/ship_animals", ship.cargo().size());
		for (Entity cargo : ship.cargo()) {
			Entity who = cargo instanceof Cage cage ? cage.occupant() : cargo;
			if (who != null) {
				Explorer.once(player, "ferry", BuiltInRegistries.ENTITY_TYPE.getKey(who.getType()).getPath());
			}
		}
	}

	/** By boat into the caves that rivers run through, and out at the other end. */
	private static void riverCave(ServerPlayer player, ServerLevel level, BlockPos pos, boolean jumped) {
		RiverCaves caves = level.dimension() == Level.OVERWORLD ? RiverCaves.of(level.getChunkSource().getGenerator(), level.getChunkSource().randomState()) : null;
		if (caves == null || jumped || !(player.getVehicle() instanceof AbstractBoat || player.getVehicle() instanceof Ship)) {
			SAILING.remove(player);
			return;
		}
		Sailing sailing = SAILING.get(player);
		if (caves.isOpen(pos.getX(), pos.getY() + 1, pos.getZ())) {
			if (!level.canSeeSky(pos.above(2))) {
				Deeds.add(player, "river_cave", 1);
			}
			if (sailing == null) {
				Tunnel tunnel = caves.nearest(pos, 500);
				if (tunnel != null) {
					SAILING.put(player, new Sailing(tunnel, isFirst(tunnel, pos), tunnel.away(pos.getX(), pos.getZ()) < 40));
				}
			}
		} else if (sailing != null) {
			SAILING.remove(player);
			Tunnel tunnel = sailing.tunnel;
			if (sailing.fromMouth && isFirst(tunnel, pos) != sailing.first && tunnel.away(pos.getX(), pos.getZ()) < 60) {
				Explorer.once(player, "river_cave_through", tunnel.x0() + "_" + tunnel.z0());
				Deeds.max(player, "max/river_cave", tunnel.length());
			}
		}
	}

	private static boolean isFirst(Tunnel tunnel, BlockPos pos) {
		return Math.hypot(tunnel.x0() - pos.getX(), tunnel.z0() - pos.getZ()) < Math.hypot(tunnel.x1() - pos.getX(), tunnel.z1() - pos.getZ());
	}

	private static void flight(ServerPlayer player, Dragon dragon, int moved) {
		if (dragon.getControllingPassenger() != player || moved == 0) {
			return;
		}
		if (dragon instanceof Drake drake) {
			Deeds.event(player, "wild_dragon_ride", drake.species().id, moved);
		}
		if (!dragon.isFlying()) {
			return;
		}
		Deeds.add(player, "dragon_flight", moved);
		if (!(dragon instanceof Drake)) {
			Explorer.once(player, "dragon_flown", dragon.kind().getSerializedName());
		}
		if (player.level().dimension() == Level.OVERWORLD) {
			Deeds.max(player, "max/dragon_high", player.getBlockY());
		}
		if (SeasonServer.isInBlizzard(player)) {
			Deeds.add(player, "dragon_storm", 1);
		}
	}

	/** How many of their dragons lie near a player, or even sleep. */
	static int resting(ServerPlayer player, double near, int how) {
		return player.level().getEntitiesOfClass(Dragon.class, player.getBoundingBox().inflate(near), d -> d.isTame() && d.isOwnedBy(player) && !d.isPassenger() && d.resting() >= how).size();
	}

	/** What does not change from one second to the next. */
	private static void now(ServerPlayer player, ServerLevel level) {
		for (Dragon dragon : level.getEntitiesOfClass(Dragon.class, player.getBoundingBox().inflate(24), d -> !(d instanceof ElderDragon) && !(d instanceof Drake) && d.isTame() && d.isOwnedBy(player) && !d.isWild())) {
			Deeds.max(player, "max/dragon", (int) (dragon.growth() * 100));
			String kind = dragon.kind().getSerializedName();
			if (dragon.isGrown() && Deeds.tally(player).get("dragon_raised/" + kind) == 0) {
				Deeds.event(player, "dragon_raised", kind, 1);
			}
		}

		Deeds.max(player, "dragon_asleep", Math.min(1, resting(player, 24, Dragon.ASLEEP)));
		Deeds.max(player, "max/dragons_resting", resting(player, 24, Dragon.LYING));

		if (Paths.on()) {
			PathData paths = Paths.data(player);
			int best = 0;
			int all = Integer.MAX_VALUE;
			for (Path path : Path.values()) {
				best = Math.max(best, paths.level(path));
				all = Math.min(all, paths.level(path));
			}
			Deeds.max(player, "max/path", best);
			Deeds.max(player, "max/all_paths", all);
			Deeds.max(player, "path_chosen", paths.mainPath() == null ? 0 : 1);
		}
		Deeds.max(player, "max/pages", (int) Lore.PAGES.stream().filter(page -> Lore.has(player, page)).count());
		Deeds.max(player, "max/map", Explored.seen(player));
		Deeds.max(player, "max/waypoints", Waypoints.of(player).points().size());
		var towns = Villages.renown(player).towns().values();
		Deeds.max(player, "max/friends", (int) towns.stream().filter(t -> t.standing().atLeast(Standing.FRIEND)).count());
		Deeds.max(player, "max/heroes", (int) towns.stream().filter(t -> t.standing() == Standing.HERO).count());

		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (FireOpal.isSet(stack)) {
				Deeds.max(player, "opal_set", 1);
			}
			if (Runes.carvable(stack)) {
				Deeds.max(player, "max/runes", Runes.used(stack));
			}
		}
	}

	static void forget(ServerPlayer player) {
		MORNINGS.remove(player);
	}
}
