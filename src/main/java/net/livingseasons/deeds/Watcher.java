package net.livingseasons.deeds;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.LivingSeasons;
import net.livingseasons.block.LeafPileBlock;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.survival.BodyTemperature;
import net.livingseasons.survival.TerrainEffects;
import net.livingseasons.world.Climate;
import net.livingseasons.world.SeasonServer;
import net.livingseasons.ships.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Looks at each player once a second: where they stand, how they feel, and what the game's own statistics say. */
final class Watcher {
	/** What we remember between looks. Nothing here needs to be saved. */
	private static final class Memory {
		Season season;
		Vec3 position;
		boolean wasCold;
		boolean wasHot;
		final Map<String, Integer> seen = new HashMap<>();
	}

	private static final Map<ServerPlayer, Memory> MEMORY = new WeakHashMap<>();
	/** Stats of the game that advancements ask for, such as "mc/killed/zombie". */
	private static final Map<String, Stat<?>> GAME_STATS = new HashMap<>();

	private Watcher() {
	}

	static void watchGameStats(Set<String> stats) {
		for (String name : stats) {
			if (!name.startsWith("mc/")) {
				continue;
			}
			String[] parts = name.split("/", 3);
			Identifier id = Identifier.withDefaultNamespace(parts[2]);
			Stat<?> stat = switch (parts[1]) {
				case "custom" -> Stats.CUSTOM.get(BuiltInRegistries.CUSTOM_STAT.getValue(id));
				case "crafted" -> Stats.ITEM_CRAFTED.get(BuiltInRegistries.ITEM.getValue(id));
				case "mined" -> Stats.BLOCK_MINED.get(BuiltInRegistries.BLOCK.getValue(id));
				case "used" -> Stats.ITEM_USED.get(BuiltInRegistries.ITEM.getValue(id));
				case "picked_up" -> Stats.ITEM_PICKED_UP.get(BuiltInRegistries.ITEM.getValue(id));
				default -> throw new IllegalArgumentException(name);
			};
			GAME_STATS.put(name, stat);
		}
	}

	static void forget(ServerPlayer player) {
		MEMORY.remove(player);
		Ventures.forget(player);
	}

	static void look(ServerPlayer player) {
		if (!SeasonClock.isActive()) {
			return;
		}
		Memory memory = MEMORY.computeIfAbsent(player, p -> new Memory());
		ServerLevel level = player.level();
		Season season = SeasonClock.season();
		if (memory.season != season) {
			if (memory.season != null) {
				Deeds.add(player, "seasons_passed", 1);
			}
			memory.season = season;
			Deeds.max(player, "season/" + season.id(), 1);
		}

		BlockPos pos = player.blockPosition();
		BlockState feet = level.getBlockState(pos);
		BlockState below = level.getBlockState(pos.below());
		Holder<Biome> biome = level.getBiome(pos);
		body(player, memory, level, pos, biome);
		if (level.dimension() == Level.OVERWORLD) {
			overworld(player, memory, level, season, pos, feet, below, biome);
		} else if (level.dimension() == Level.NETHER) {
			Deeds.add(player, "nether", 1);
		} else if (level.dimension() == Level.END) {
			Deeds.add(player, "end", 1);
		}
		biome.unwrapKey().ifPresent(key -> {
			String name = key.identifier().getPath();
			if (level.dimension() == Level.OVERWORLD) {
				Explorer.once(player, "land", name);
			}
			if (Deeds.tally(player).get("biome/" + name) == 0) {
				Deeds.event(player, "biome", name, 1);
				if (biome.is(BiomeTags.IS_OCEAN)) {
					Deeds.event(player, "sea", name, 1);
				}
				if (key.identifier().getNamespace().equals(LivingSeasons.MOD_ID)) {
					Deeds.add(player, "own_biomes", 1);
				}
			}
		});
		statistics(player, memory, level, pos, biome);
		Explorer.look(player, level, pos, memory.position);
		net.livingseasons.together.Company.look(player);
		Ventures.look(player, level, pos, memory.position);
		if (player.tickCount / 20 % 5 == 0) {
			skills(player);
		}
		memory.position = player.position();
	}

	private static void body(ServerPlayer player, Memory memory, ServerLevel level, BlockPos pos, Holder<Biome> biome) {
		float body = BodyTemperature.body(player);
		Deeds.max(player, "max/cold", Math.round(-body * 100));
		Deeds.max(player, "max/heat", Math.round(body * 100));
		if (body <= -BodyTemperature.COLD) {
			memory.wasCold = true;
		} else if (memory.wasCold && body > -0.1f && !player.isCreative()) {
			memory.wasCold = false;
			Deeds.add(player, "recovered_cold", 1);
		}
		if (body >= BodyTemperature.COLD) {
			memory.wasHot = true;
		} else if (memory.wasHot && body < 0.1f && !player.isCreative()) {
			memory.wasHot = false;
			Deeds.add(player, "recovered_heat", 1);
		}
		if (body <= -BodyTemperature.CHILLY && biome.is(ConventionalBiomeTags.IS_DESERT)) {
			Deeds.add(player, "desert_cold", 1);
		}
		if (body >= BodyTemperature.FREEZING && level.dimension() == Level.NETHER) {
			Deeds.add(player, "nether_overheat", 1);
		}
	}

	private static void overworld(ServerPlayer player, Memory memory, ServerLevel level, Season season, BlockPos pos, BlockState feet, BlockState below,
		Holder<Biome> biome) {
		boolean outside = level.canSeeSky(BlockPos.containing(player.getEyePosition()));
		boolean dark = level.isDarkOutside();
		Biome.Precipitation falling = level.isRaining() ? Climate.precipitation(level, pos) : Biome.Precipitation.NONE;
		if (outside) {
			if (falling == Biome.Precipitation.RAIN) {
				Deeds.add(player, "rain", 1);
			}
			if (falling != Biome.Precipitation.NONE && level.isThundering()) {
				Deeds.add(player, "thunder", 1);
			}
			if (dark) {
				Deeds.add(player, "night", 1);
			}
			if (SeasonClock.windStrength() > 0.8f) {
				Deeds.add(player, "gale", 1);
			}
			if (player.onGround()) {
				Deeds.max(player, "max/y", pos.getY());
				if (pos.getY() >= 180 && !dark && falling == Biome.Precipitation.NONE) {
					Deeds.add(player, "vista", 1);
				}
			}
		}
		if (SeasonServer.isInBlizzard(player)) {
			Deeds.add(player, "blizzard", 1);
		}
		if (falling == Biome.Precipitation.SNOW && !player.isCreative() && BodyTemperature.body(player) > -0.15f) {
			Deeds.add(player, "warm_in_storm", 1);
		}
		Deeds.max(player, "max/depth", -pos.getY());
		if (biome.is(BiomeTags.IS_FOREST)) {
			Deeds.add(player, "forest", 1);
		}

		if (feet.is(ModBlocks.LEAF_PILE)) {
			Deeds.max(player, "max/leaves", feet.getValue(LeafPileBlock.LAYERS));
		}
		if (player.onGround()) {
			Deeds.max(player, "max/snow", TerrainEffects.snowDepth(level, pos));
			if (below.is(ModBlocks.THIN_ICE)) {
				Deeds.add(player, "thin_ice", 1);
			}
			if (below.is(ModBlocks.SCORCHED_EARTH)) {
				Deeds.add(player, "scorched", 1);
			}
			// Mud is a little lower than a block, so you stand inside it.
			if ((feet.is(Blocks.MUD) || below.is(Blocks.MUD)) && (biome.is(ConventionalBiomeTags.IS_JUNGLE) || biome.is(ConventionalBiomeTags.IS_SWAMP))) {
				Deeds.add(player, "mud", 1);
			}
			if (below.is(BlockTags.LEAVES) || below.is(BlockTags.LOGS)) {
				Deeds.max(player, "max/treetop", treetop(level, pos));
			}
		}
		if (player.getVehicle() instanceof AbstractBoat boat) {
			BlockState under = level.getBlockState(BlockPos.containing(boat.getX(), boat.getY() - 0.2, boat.getZ()));
			boolean moving = memory.position != null && memory.position.distanceToSqr(player.position()) > 9;
			if (season == Season.WINTER && moving && (under.is(BlockTags.ICE) || under.is(ModBlocks.THIN_ICE))) {
				Deeds.add(player, "ice_boat", 1);
			}
			if (TerrainEffects.isRoughSea(level, boat)) {
				Deeds.add(player, "rough_sea", 1);
			}
		}
		if (player.getVehicle() instanceof Ship ship && TerrainEffects.isRoughSea(level, ship)) {
			Deeds.add(player, "rough_sea", 1);
		}
		if (season == Season.SPRING && biome.is(ConventionalBiomeTags.IS_DESERT) && Deeds.tally(player).get("desert_bloom") == 0
			&& around(level, pos, 3, 3, s -> s.is(Blocks.CACTUS_FLOWER))) {
			Deeds.add(player, "desert_bloom", 1);
		}
		if (season == Season.WINTER && dark && Deeds.tally(player).get("campfire@winter") < 30
			&& around(level, pos, 4, 1, s -> s.getBlock() instanceof CampfireBlock && s.getValue(CampfireBlock.LIT))) {
			Deeds.add(player, "campfire", 1);
		}
	}

	private static boolean around(ServerLevel level, BlockPos center, int reach, int height, Predicate<BlockState> test) {
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-reach, -height, -reach), center.offset(reach, height, reach))) {
			if (test.test(level.getBlockState(p))) {
				return true;
			}
		}
		return false;
	}

	/** How far down the ground is from a branch: through leaves, wood and air. */
	private static int treetop(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos p = pos.mutable();
		for (int down = 1; down < 160; down++) {
			p.move(0, -1, 0);
			BlockState s = level.getBlockState(p);
			if (!s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !s.getCollisionShape(level, p).isEmpty()) {
				return down - 1;
			}
		}
		return 0;
	}

	/** The game keeps these counts anyway. We only look at how they changed, and note the season. */
	private static void statistics(ServerPlayer player, Memory memory, ServerLevel level, BlockPos pos, Holder<Biome> biome) {
		var stats = player.getStats();
		int walked = blocks(memory, "walk", stats.getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM)) + stats.getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM)));
		if (walked > 0) {
			Deeds.add(player, "walked", walked);
			if (biome.is(ConventionalBiomeTags.IS_DESERT)) {
				Deeds.add(player, "desert_walk", walked);
			}
		}
		int swam = blocks(memory, "swim", stats.getValue(Stats.CUSTOM.get(Stats.SWIM_ONE_CM)));
		if (swam > 0) {
			Deeds.add(player, "swam", swam);
		}
		int glided = blocks(memory, "glide", stats.getValue(Stats.CUSTOM.get(Stats.AVIATE_ONE_CM)));
		if (glided > 0) {
			Deeds.add(player, "glided", glided);
		}
		if (change(memory, "sleep", stats.getValue(Stats.CUSTOM.get(Stats.SLEEP_IN_BED))) > 0) {
			Deeds.add(player, "slept", 1);
			if (Ventures.resting(player, 16, Dragon.LYING) > 0) {
				Deeds.add(player, "slept_dragon", 1);
			}
			if (SeasonClock.season() == Season.WINTER && level.isRaining() && Climate.precipitation(level, pos) == Biome.Precipitation.SNOW) {
				Deeds.add(player, "slept_snow", 1);
			}
		}
		if (change(memory, "snowball", stats.getValue(Stats.ITEM_USED.get(Items.SNOWBALL))) > 0 && level.dimension() == Level.NETHER) {
			Deeds.add(player, "nether_snowball", 1);
		}
		int planted = 0;
		for (var item : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.SAPLINGS)) {
			planted += stats.getValue(Stats.ITEM_USED.get(item.value()));
		}
		int saplings = change(memory, "saplings", planted);
		if (saplings > 0) {
			Deeds.add(player, "saplings", saplings);
		}
		gameStats(player);
	}

	/** What the game counted, before and after this mod was installed. */
	static void gameStats(ServerPlayer player) {
		GAME_STATS.forEach((name, stat) -> Deeds.max(player, name, player.getStats().getValue(stat)));
	}

	/** How much a number grew since the last look. 0 on the first look. */
	private static int change(Memory memory, String name, int now) {
		Integer before = memory.seen.put(name, now);
		return before == null ? 0 : Math.max(0, now - before);
	}

	/** Whole blocks moved since the last look. The rest waits for the next one. */
	private static int blocks(Memory memory, String name, int centimeters) {
		Integer before = memory.seen.get(name);
		if (before == null || centimeters < before) {
			memory.seen.put(name, centimeters);
			return 0;
		}
		int moved = (centimeters - before) / 100;
		memory.seen.put(name, before + moved * 100);
		return moved;
	}

	static void skills(ServerPlayer player) {
		SkillData data = Skills.data(player);
		int best = 0;
		int passed = 0;
		int title = 0;
		int prestige = 0;
		int[] levels = new int[Skill.values().length];
		for (Skill skill : Skill.values()) {
			int level = data.bestLevel(skill);
			prestige = Math.max(prestige, data.prestige(skill));
			levels[skill.ordinal()] = level;
			Deeds.max(player, "skill/" + skill.id, level);
			best = Math.max(best, level);
			passed += data.passed(skill);
			title = Math.max(title, data.passed(skill));
		}
		Deeds.max(player, "max/skill", best);
		Deeds.max(player, "max/title", title);
		Deeds.max(player, "max/prestige", prestige);
		Deeds.max(player, "trials", passed);
		Deeds.max(player, "perks", data.perks().size());
		for (int at : new int[]{10, 40}) {
			Deeds.max(player, "skills_at/" + at, (int) java.util.Arrays.stream(levels).filter(l -> l >= at).count());
		}
	}
}
