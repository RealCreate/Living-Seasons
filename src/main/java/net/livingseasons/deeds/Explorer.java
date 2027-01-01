package net.livingseasons.deeds;

import net.livingseasons.challenges.Challenges;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.livingseasons.worldgen.villages.VillagePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The part of {@link Watcher} that is about seeing the world: places, roads, distance, creatures, and what you bring home. */
final class Explorer {
	/** How close to a building you have to be. A little outside its walls counts. */
	private static final int PLACE_REACH = 3;
	private static final double SPOT_RANGE = 128;
	/** A creature has to be within about 3 degrees of the middle of the spyglass. */
	private static final double SPOT_AIM = Math.cos(Math.toRadians(3));
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** Items that some advancement asks you to have, as "have/totem_of_undying". */
	private static final Map<Item, String> WANTED = new HashMap<>();
	/** Items you can collect the kinds of, as kind and key. */
	private static final Map<Item, String[]> COLLECTIONS = new HashMap<>();

	private Explorer() {
	}

	static void init(Set<String> stats) {
		for (Item item : BuiltInRegistries.ITEM) {
			String name = BuiltInRegistries.ITEM.getKey(item).getPath();
			if (stats.contains("have/" + name)) {
				WANTED.put(item, "have/" + name);
			}
			if (name.startsWith("music_disc_")) {
				COLLECTIONS.put(item, new String[]{"disc", name});
			} else if (name.endsWith("_pottery_sherd")) {
				COLLECTIONS.put(item, new String[]{"sherd", name});
			} else if (name.endsWith("_armor_trim_smithing_template")) {
				COLLECTIONS.put(item, new String[]{"trim", name});
			}
		}
	}

	/** Once a second. */
	static void look(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 before) {
		places(player, level, pos);
		if (level.dimension() == Level.OVERWORLD) {
			distance(player, pos);
			road(player, level, pos, before);
		}
		if (player.isScoping()) {
			spot(player, level);
		}
		Entity vehicle = player.getVehicle();
		if (vehicle instanceof LivingEntity) {
			once(player, "ride", name(vehicle));
		}
		Deeds.max(player, "max/effects", player.getActiveEffects().size());
		Deeds.max(player, "max/level", player.experienceLevel);
		if (player.tickCount / 20 % 2 == 0) {
			belongings(player);
		}
	}

	private static String name(Entity entity) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
	}

	/** Counts a kind of thing the first time, and the first time in each season. */
	static void once(ServerPlayer player, String kind, String key) {
		if (Deeds.tally(player).get(kind + "/" + key + Deeds.seasonSuffix()) == 0) {
			Deeds.event(player, kind, key, 1);
		}
	}

	private static void places(ServerPlayer player, ServerLevel level, BlockPos pos) {
		var structures = level.structureManager();
		var here = structures.getAllStructuresAt(pos);
		if (here.isEmpty()) {
			return;
		}
		Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		here.forEach((structure, references) -> {
			Identifier id = registry.getKey(structure);
			if (id != null) {
				structures.fillStartsForStructure(structure, references, start -> {
					if (isIn(start, pos)) {
						found(player, id.getPath(), start);
						style(player, id.getPath(), start);
					}
				});
			}
		});
	}

	/** Near one of its buildings or rooms. The box around a whole mineshaft would also count for people walking far above it. */
	private static boolean isIn(StructureStart start, BlockPos pos) {
		return start.getPieces().stream().anyMatch(p -> p.getBoundingBox().inflatedBy(PLACE_REACH).isInside(pos));
	}

	private static void found(ServerPlayer player, String name, StructureStart start) {
		String group = group(name);
		String site = "at/" + group + "/" + start.getChunkPos().x() + "." + start.getChunkPos().z();
		if (Deeds.tally(player).get(site) > 0) {
			return;
		}
		Deeds.tally(player).set(site, 1);
		Deeds.event(player, "place", name, 1);
		Deeds.add(player, "sites/" + group, 1);
		if (!group.equals("giant") && !group.equals("nether_fossil")) { // those are not something that people built
			Deeds.add(player, "sites", 1);
		}
	}

	/** What a village is built like. Ours remember it, and the game's have it in their name. */
	private static void style(ServerPlayer player, String name, StructureStart start) {
		if (!group(name).equals("village")) {
			return;
		}
		String style = start.getPieces().stream().filter(VillagePieces.Heart.class::isInstance).map(p -> ((VillagePieces.Heart) p).style().replace("+", "")).findFirst()
			.orElse(name.replace("village_", ""));
		if (Deeds.tally(player).get("village_style/" + style) == 0) {
			Deeds.event(player, "village_style", style, 1);
		}
	}

	/** The same kind of place has a name for every land it can be in, and another one if YUNG's builds it. */
	static String group(String name) {
		for (String group : List.of("village", "mineshaft", "ruined_portal", "shipwreck", "ocean_ruin", "giant", "abandoned_camp")) {
			if (name.equals(group) || name.startsWith(group + "_")) {
				return group;
			}
		}
		return switch (name) {
			case "desert_temple" -> "desert_pyramid";
			case "jungle_temple" -> "jungle_pyramid";
			case "ocean_monument" -> "monument";
			case "witch_hut" -> "swamp_hut";
			default -> name;
		};
	}

	private static void distance(ServerPlayer player, BlockPos pos) {
		Deeds.max(player, "max/far", (int) Math.hypot(pos.getX(), pos.getZ()));
		Deeds.max(player, "max/north", -pos.getZ());
		Deeds.max(player, "max/south", pos.getZ());
		Deeds.max(player, "max/east", pos.getX());
		Deeds.max(player, "max/west", -pos.getX());
		if (player.onGround() || player.isPassenger()) {
			String region = (pos.getX() >> 9) + "." + (pos.getZ() >> 9);
			if (Deeds.tally(player).get("region/" + region) == 0) {
				Deeds.event(player, "region", region, 1);
			}
		}
	}

	private static void road(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 before) {
		if (before == null || !(player.onGround() || player.isPassenger())) {
			return;
		}
		int moved = (int) Math.round(Math.hypot(player.getX() - before.x, player.getZ() - before.z));
		if (moved == 0 || moved > 40) { // more than that was not on foot or on a horse
			return;
		}
		VillageRoads.Spot spot = VillageRoads.at(level, pos);
		if (spot != null) {
			Deeds.add(player, "road", moved);
			if (spot.bridge() != null && Deeds.tally(player).get("bridge/" + spot.bridge()) == 0) {
				Deeds.event(player, "bridge", spot.bridge(), 1);
			}
		}
	}

	/** The creature closest to the middle of the spyglass, if nothing is in the way. */
	private static void spot(ServerPlayer player, ServerLevel level) {
		Vec3 eyes = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		LivingEntity best = null;
		double bestAim = SPOT_AIM;
		var ahead = player.getBoundingBox().expandTowards(look.scale(SPOT_RANGE)).inflate(8);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, ahead, e -> e != player && !(e instanceof ServerPlayer) && e.isAlive() && !e.isInvisible())) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eyes);
			double aim = to.normalize().dot(look);
			// Up close a creature fills the glass, even when its middle is not in the middle.
			boolean fills = e.getBoundingBox().inflate(0.3).clip(eyes, eyes.add(look.scale(SPOT_RANGE))).isPresent();
			if ((fills || aim > bestAim) && to.length() <= SPOT_RANGE && player.hasLineOfSight(e)) {
				best = e;
				bestAim = Math.max(aim, bestAim);
			}
		}
		if (best != null) {
			once(player, "spot", name(best));
			Challenges.happened(player, "spotted", name(best), 1);
			if (best instanceof net.livingseasons.wild.WildAnimal wild) {
				wild.watched(player);
			}
		}
	}

	private static void belongings(ServerPlayer player) {
		var inventory = player.getInventory();
		Tally tally = Deeds.tally(player);
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			String wanted = WANTED.get(stack.getItem());
			if (wanted != null && tally.get(wanted) == 0) {
				Deeds.max(player, wanted, 1);
			}
			String[] kind = COLLECTIONS.get(stack.getItem());
			if (kind != null && tally.get(kind[0] + "/" + kind[1]) == 0) {
				Deeds.event(player, kind[0], kind[1], 1);
			}
		}

		String set = null;
		boolean trimmed = true;
		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = player.getItemBySlot(slot);
			String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			String material = name.contains("_") ? name.substring(0, name.lastIndexOf('_')) : name;
			set = slot == EquipmentSlot.HEAD || material.equals(set) ? material : "";
			trimmed &= stack.has(DataComponents.TRIM);
		}
		if (!set.isEmpty() && !set.equals("air") && tally.get("wear/" + set + Deeds.seasonSuffix()) == 0) {
			Deeds.add(player, "wear/" + set, 1);
		}
		if (trimmed) {
			Deeds.max(player, "wear/trimmed", 1);
		}
	}
}
