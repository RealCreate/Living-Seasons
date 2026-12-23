package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.skills.Adventuring;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** Luck, Fishing, Agility and Husbandry in a real world: XP, what the level does, and the perks. */
public class AdventuringTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos CHEST = new BlockPos(4, Y, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		float twins = cfg.twinChanceAtMax;
		float bite = cfg.biteSpeedAtMax;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"gamerule natural_health_regeneration false", "time set noon", "weather clear", "season set fall", "forceload add -32 -32 48 48",
				"fill -16 " + (Y - 1) + " -16 40 " + (Y - 1) + " 16 grass_block", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(20);

			luck(server);
			husbandry(server);
			treasureSense(context, server);
			movement(context, server);
			fishing(context, server);
			nineLives(context, server);
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
			cfg.twinChanceAtMax = twins;
			cfg.biteSpeedAtMax = bite;
		}
	}

	// --- Luck ---

	private static void luck(TestServerContext server) {
		// The same 150 dungeon chests for a beginner and for a Grandmaster. Without runes, which are found without luck too.
		reset(server);
		RuneConfig.INSTANCE.runes = false;
		int[] beginner = on(server, p -> openChests(p, "chests/simple_dungeon", 150));
		int xp = on(server, p -> Skills.data(p).xp(Skill.LUCK));
		int kinds = on(server, p -> Skills.data(p).trialCount(Skill.LUCK.trials.get(0)));
		server.runCommand("skills set @p luck 100");
		int[] master = on(server, p -> openChests(p, "chests/simple_dungeon", 150));
		RuneConfig.INSTANCE.runes = true;
		log("150 dungeon chests: lucky finds in " + beginner[1] + " for a beginner who reaches level 20, in " + master[1] + " at level 100. Items " + beginner[0] + " and " + master[0] + ". XP at the cap " + xp + ", kinds of places " + kinds);
		check(beginner[1] < 45, "A beginner must get few lucky finds");
		check(xp == Leveling.totalXpFor(20), "150 chests must fill the first tier");
		check(kinds == 1, "The same place must count once");
		check(master[1] > 90 && master[1] < 135, "Level 100 must be lucky in 75% of 150 chests");

		reset(server);
		on(server, p -> openChests(p, "chests/simple_dungeon", 1));
		check(on(server, p -> Skills.data(p).xp(Skill.LUCK)) == 80, "One chest is 80 XP");
		// A vault's table holds tables of its own. It is still one treasure.
		reset(server);
		on(server, p -> table(p, "chests/trial_chambers/reward").getRandomItems(new LootParams.Builder(p.level())
			.withParameter(LootContextParams.ORIGIN, p.position()).withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.CHEST)).size());
		check(on(server, p -> Skills.data(p).xp(Skill.LUCK)) == 160, "A vault must count once, got " + on(server, p -> Skills.data(p).xp(Skill.LUCK)));
		// Loot that a hopper pulls out belongs to nobody.
		reset(server);
		on(server, p -> {
			chest(p, "chests/simple_dungeon", 1).unpackLootTable(null);
			return 0;
		});
		check(on(server, p -> Skills.data(p).xp(Skill.LUCK)) == 0, "Loot without a player must not count");

		perks(server, Skill.LUCK, Perk.LUCKY_STRIKE, Perk.JACKPOT);
		int[] jackpot = on(server, p -> openChests(p, "chests/simple_dungeon", 150));
		log("With Jackpot: " + jackpot[0] + " items");
		check(on(server, p -> p.getAttributeValue(Attributes.LUCK)) > 1.5, "Luck must reach the game's own luck attribute");
	}

	/** Opens this many fresh chests. Returns the items found, and how many chests held more than the same seed gives nobody. */
	private static int[] openChests(ServerPlayer p, String table, int count) {
		int items = 0;
		int lucky = 0;
		for (int i = 0; i < count; i++) {
			int plain = count(chestAfter(p, table, i + 1, null));
			int found = count(chestAfter(p, table, i + 1, p));
			items += found;
			lucky += found > plain ? 1 : 0;
		}
		p.level().removeBlock(CHEST, false);
		return new int[]{items, lucky};
	}

	private static RandomizableContainerBlockEntity chestAfter(ServerPlayer p, String table, long seed, ServerPlayer opener) {
		RandomizableContainerBlockEntity be = chest(p, table, seed);
		be.unpackLootTable(opener);
		return be;
	}

	private static RandomizableContainerBlockEntity chest(ServerPlayer p, String table, long seed) {
		p.level().removeBlock(CHEST, false);
		p.level().setBlockAndUpdate(CHEST, net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
		var be = (RandomizableContainerBlockEntity) p.level().getBlockEntity(CHEST);
		be.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace(table)));
		be.setLootTableSeed(seed);
		return be;
	}

	private static int count(RandomizableContainerBlockEntity be) {
		int n = 0;
		for (int i = 0; i < be.getContainerSize(); i++) {
			n += be.getItem(i).getCount();
		}
		be.clearContent();
		return n;
	}

	private static LootTable table(ServerPlayer p, String id) {
		return p.level().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace(id)));
	}

	private static void treasureSense(ClientGameTestContext context, TestServerContext server) {
		perks(server, Skill.LUCK, Perk.TREASURE_SENSE, Perk.JACKPOT);
		BlockPos far = new BlockPos(0, Y, 14);
		server.runCommand("setblock 0 " + Y + " 14 chest{LootTable:\"minecraft:chests/village/village_weaponsmith\"}");
		server.runCommand("setblock 2 " + Y + " 6 chest");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		check(far.equals(on(server, Adventuring::nearestTreasure)), "Must sense the unopened chest and not the plain one");
		context.waitTicks(20);
		for (int i = 0; i < 100 && server.computeOnServer(s -> s.getTickCount() % 100 != 3); i++) {
			context.waitTick();
		}
		context.takeScreenshot("treasure_sense");
		server.runCommand("setblock 0 " + Y + " 14 air");
		server.runCommand("setblock 2 " + Y + " 6 air");
		check(on(server, p -> Adventuring.nearestTreasure(p) == null), "Nothing left to sense");
	}

	private static void nineLives(ClientGameTestContext context, TestServerContext server) {
		perks(server, Skill.LUCK, Perk.TREASURE_SENSE, Perk.NINE_LIVES);
		server.runCommand("damage @p 100 minecraft:generic");
		context.waitTicks(2);
		check(on(server, p -> p.isAlive() && p.getHealth() == 2f), "Nine Lives must leave 1 heart");
		context.waitTicks(80);
		server.runCommand("damage @p 100 minecraft:generic");
		context.waitTicks(2);
		check(on(server, LivingEntity::isDeadOrDying), "Nine Lives must not work twice in a row");
	}

	// --- Husbandry ---

	private static void husbandry(TestServerContext server) {
		reset(server);
		// The 15 XP lift a beginner to level 4, where a sure chance at level 100 is already a small one.
		SkillsConfig.INSTANCE.twinChanceAtMax = 0f;
		int one = breed(server);
		int xp = on(server, p -> Skills.data(p).xp(Skill.HUSBANDRY));
		SkillsConfig.INSTANCE.twinChanceAtMax = 1f;
		perks(server, Skill.HUSBANDRY, Perk.SHEPHERD, Perk.NURSERY);
		int two = breed(server);
		int age = on(server, p -> animals(p).stream().filter(LivingEntity::isBaby).mapToInt(net.minecraft.world.entity.AgeableMob::getAge).min().orElse(0));
		log("Babies: " + one + " at level 1, " + two + " at level 100. XP " + xp + ". Age with Nursery " + age);
		check(one == 1 && two == 2, "Level 100 with a sure chance must give twins");
		check(xp == 15, "Breeding is 15 XP");
		check(age >= -12000 && age < -11000, "Nursery must halve the time to grow up");

		reset(server);
		server.runCommand("kill @e[type=!player]");
		server.runCommand("summon wolf 3 " + Y + " 3");
		on(server, p -> {
			((net.minecraft.world.entity.TamableAnimal) animals(p).getFirst()).tame(p);
			return 0;
		});
		check(on(server, p -> Skills.data(p).xp(Skill.HUSBANDRY)) == 25, "Taming is 25 XP");

		perks(server, Skill.HUSBANDRY, Perk.SHEPHERD, Perk.NURSERY);
		server.runCommand("kill @e[type=!player]");
		server.runCommand("summon sheep 3 " + Y + " 3");
		server.runCommand("item replace entity @p weapon.mainhand with shears");
		int wool = on(server, p -> {
			animals(p).getFirst().mobInteract(p, InteractionHand.MAIN_HAND);
			return drops(p);
		});
		check(wool >= 3, "A Shepherd gets at least 3 wool, got " + wool);

		perks(server, Skill.HUSBANDRY, Perk.BUTCHER, Perk.LOYAL_PACK);
		server.runCommand("kill @e[type=!player]");
		server.runCommand("summon chicken 3 " + Y + " 3");
		int meat = on(server, p -> {
			animals(p).getFirst().hurtServer(p.level(), p.damageSources().playerAttack(p), 100f);
			return p.level().getEntitiesOfClass(ItemEntity.class, area(p)).stream().filter(e -> e.getItem().is(net.minecraft.world.item.Items.CHICKEN)).mapToInt(e -> e.getItem().getCount()).sum();
		});
		check(meat == 2, "A Butcher gets 2 chicken, got " + meat);
		server.runCommand("kill @e[type=!player]");
	}

	private static int breed(TestServerContext server) {
		server.runCommand("kill @e[type=!player]");
		server.runCommand("summon cow 3 " + Y + " 3");
		server.runCommand("summon cow 4 " + Y + " 3");
		return on(server, p -> {
			List<Animal> cows = animals(p);
			cows.forEach(c -> c.setInLove(p));
			cows.get(0).spawnChildFromBreeding(p.level(), cows.get(1));
			return (int) animals(p).stream().filter(LivingEntity::isBaby).count();
		});
	}

	private static AABB area(ServerPlayer p) {
		return new AABB(Vec3.atCenterOf(new BlockPos(3, Y, 3)), Vec3.atCenterOf(new BlockPos(3, Y, 3))).inflate(10);
	}

	private static List<Animal> animals(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Animal.class, area(p), LivingEntity::isAlive);
	}

	private static int drops(ServerPlayer p) {
		return p.level().getEntitiesOfClass(ItemEntity.class, area(p)).stream().mapToInt(e -> e.getItem().getCount()).sum();
	}

	// --- Agility ---

	private static void movement(ClientGameTestContext context, TestServerContext server) {
		reset(server);
		context.waitTicks(210);
		on(server, p -> {
			p.awardStat(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM), 100000);
			return 0;
		});
		context.waitTicks(210);
		String ran = on(server, p -> Skills.data(p).xp(Skill.AGILITY) + " XP, " + Skills.data(p).trialCount(Skill.AGILITY.trials.getFirst()) + " blocks");
		check(ran.equals("50 XP, 1000 blocks"), "Running 1000 blocks gave " + ran);

		float beginner = fall(context, server, 13);
		perks(server, Skill.AGILITY, Perk.SOFT_LANDING, Perk.MARATHON);
		float soft = fall(context, server, 8);
		perks(server, Skill.AGILITY, Perk.MOUNTAIN_GOAT, Perk.MARATHON);
		float master = fall(context, server, 13);
		log("A fall of 13 blocks: " + beginner + " damage at level 1, " + master + " at level 100. 8 blocks with Soft Landing: " + soft);
		check(beginner >= 9 && master <= beginner * 0.6f, "Agility must halve fall damage");
		check(soft == 0, "Soft Landing must take 8 blocks");
		server.runCommand("skills set @p agility 30");
		fall(context, server, 13);
		check(on(server, p -> Skills.data(p).trialCount(Skill.AGILITY.trials.get(1))) == 1, "The fall must count for the trial");

		// Mountain Goat: walk straight up a block, no jumping.
		perks(server, Skill.AGILITY, Perk.MOUNTAIN_GOAT, Perk.MARATHON);
		server.runCommand("fill -2 " + Y + " 3 2 " + Y + " 8 stone");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		context.waitTicks(10);
		context.getInput().holdKeyFor(o -> o.keyUp, 20);
		context.waitTicks(5);
		double y = on(server, ServerPlayer::getY);
		check(y == Y + 1, "Mountain Goat must step up a block, stands at " + y);
		server.runCommand("fill -2 " + Y + " 3 2 " + Y + " 8 air");
	}

	private static float fall(ClientGameTestContext context, TestServerContext server, int height) {
		server.runCommand("tp @p 0.5 " + (Y + height) + " 0.5 0 0");
		on(server, p -> {
			p.setHealth(p.getMaxHealth());
			return 0;
		});
		context.waitTicks(60);
		float lost = on(server, p -> p.getMaxHealth() - p.getHealth());
		on(server, p -> {
			p.setHealth(p.getMaxHealth());
			return 0;
		});
		return lost;
	}

	// --- Fishing ---

	/** Casts a real rod into a real pond and reels in when something bites. */
	private static void fishing(ClientGameTestContext context, TestServerContext server) {
		SkillsConfig.INSTANCE.biteSpeedAtMax = 5f;
		perks(server, Skill.FISHING, Perk.DOUBLE_CATCH, Perk.SALVAGER);
		on(server, p -> {
			Skills.set(p, Skills.data(p).withXp(Skill.FISHING, Leveling.totalXpFor(99)));
			return 0;
		});
		int before = on(server, p -> Skills.data(p).xp(Skill.FISHING));
		server.runCommand("fill -5 " + (Y - 4) + " 2 5 " + (Y - 1) + " 14 stone");
		server.runCommand("fill -4 " + (Y - 3) + " 3 4 " + (Y - 1) + " 13 water");
		server.runCommand("clear @p");
		server.runCommand("item replace entity @p weapon.mainhand with fishing_rod");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 10");
		context.waitTicks(20);
		context.getInput().pressKey(o -> o.keyUse);
		int waited = 0;
		while (waited < 260 && !on(server, AdventuringTest::bites)) {
			context.waitTick();
			waited++;
		}
		context.takeScreenshot("fishing");
		check(waited < 260, "Nothing bit in 260 ticks at six times the speed");
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(40);
		int gained = on(server, p -> Skills.data(p).xp(Skill.FISHING)) - before;
		log("A bite after " + waited + " ticks, " + gained + " XP");
		check(gained == 15 || gained == 8 || gained == 40, "A catch gave " + gained + " XP");
	}

	private static boolean bites(ServerPlayer p) {
		if (p.fishing == null) {
			return false;
		}
		try {
			var nibble = FishingHook.class.getDeclaredField("nibble");
			nibble.setAccessible(true);
			return nibble.getInt(p.fishing) > 0;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	// --- Helpers ---

	private static void reset(TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			return 0;
		});
	}

	/** Level 100 in this skill, with these two perks. */
	private static void perks(TestServerContext server, Skill skill, Perk journeyman, Perk master) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY.withPassed(skill, 4).withXp(skill, Leveling.totalXpFor(100)).withPerk(skill, 0, journeyman).withPerk(skill, 1, master));
			return 0;
		});
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[AdventuringTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
