package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.DeedsScreen;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.DeedBook;
import net.livingseasons.deeds.Deeds;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Function;

/** The advancements: every one loads and can be earned, counting works, rewards arrive once, and pictures of what players see. */
public class DeedsTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set noon",
				"weather clear", "forceload add -32 -32 48 48", "fill -16 " + (Y - 1) + " -16 16 " + (Y - 1) + " 16 grass_block",
				"tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p", "effect give @p resistance infinite 255 true", "season set fall"}) {
				server.runCommand(c);
			}
			context.waitTicks(60);
			everythingLoads(server);
			check(done(server, "year/fall"), "Being there in fall must count");
			context.takeScreenshot("deeds_toast_first");

			world(context, server);
			counting(context, server);
			catchingUp(context, server);
			pictures(context, server);
			exploring(context, server);
			ventures(context, server);
			everythingCanBeEarned(context, server);
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
			SeasonsConfig.INSTANCE.leaderboardPinned = false;
		}
		realWorld(context);
	}

	private static void everythingLoads(TestServerContext server) {
		String missing = on(server, p -> {
			StringBuilder out = new StringBuilder();
			for (DeedBook.Chapter c : DeedBook.CHAPTERS) {
				if (!holder(p, c.id() + "/root").value().display().isPresent()) {
					out.append(c.id()).append(' ');
				}
				for (DeedBook.Deed d : c.deeds()) {
					AdvancementHolder h = p.level().getServer().getAdvancements().get(DeedBook.id(c, d));
					if (h == null) {
						out.append(DeedBook.id(c, d)).append(' ');
						continue;
					}
					if (d.goals() != null && h.value().criteria().size() != d.goals().stream().mapToInt(DeedBook.Goal::steps).sum()) {
						out.append(DeedBook.id(c, d)).append(" has other steps ");
					}
					for (DeedBook.Goal g : d.goals() == null ? java.util.List.<DeedBook.Goal>of() : d.goals()) {
						for (String stat : g.stats()) {
							out.append(unknown(stat));
						}
					}
					if (BuiltInRegistries.ITEM.getOptional(Identifier.parse(d.icon())).isEmpty()) {
						out.append("icon ").append(d.icon()).append(' ');
					}
				}
			}
			return out.toString();
		});
		check(missing.isEmpty(), "Missing: " + missing);
		String reward = on(server, p -> new DeedBook.Reward("minecraft:potion", null, 2, "fire_resistance").text().getString());
		check(reward.equals("2x Potion of Fire Resistance"), "A potion must be called by its name, not " + reward);
	}

	/** Names in stats that do not exist on this Minecraft version. */
	private static String unknown(String stat) {
		String[] parts = stat.replaceAll("@.*", "").split("/");
		String name = parts[parts.length - 1];
		boolean ok = switch (parts[0]) {
			case "mc" -> switch (parts[1]) {
				case "custom" -> BuiltInRegistries.CUSTOM_STAT.getOptional(Identifier.withDefaultNamespace(name)).isPresent();
				case "mined" -> BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(name)).isPresent();
				default -> BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(name)).isPresent();
			};
			case "kill", "breed", "tame", "spot" -> parts.length == 1 || BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace(name)).isPresent()
				|| BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("livingseasons", name)).isPresent();
			case "eat", "have" -> parts.length == 1 || BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(name)).isPresent()
				|| BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("livingseasons", name)).isPresent();
			default -> true;
		};
		return ok ? "" : stat + " ";
	}

	/** Things that happen in the world, not just numbers we report ourselves. */
	private static void world(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("kill @e[type=!player]");
		// Snow, thin ice, scorched earth, mud and leaves under your feet.
		server.runCommand("season set winter");
		server.runCommand("setblock 0 " + Y + " 0 livingseasons:leaf_pile[layers=3]");
		context.waitTicks(25);
		check(done(server, "year/leaf_pile"), "Standing in leaves must count");
		server.runCommand("setblock 0 " + Y + " 0 snow[layers=5]");
		server.runCommand("tp @p 0.5 " + (Y + 1) + " 0.5 0 0");
		context.waitTicks(45);
		check(done(server, "winter/snow_ankle"), "Standing in snow must count");
		server.runCommand("setblock 0 " + Y + " 0 air");
		server.runCommand("setblock 0 " + (Y - 1) + " 0 livingseasons:scorched_earth");
		context.waitTicks(45);
		check(done(server, "wild/scorched"), "Standing on scorched earth must count");
		server.runCommand("setblock 0 " + (Y - 1) + " 0 livingseasons:thin_ice");
		context.waitTicks(25);
		check(done(server, "winter/thin_ice"), "Standing on thin ice must count");
		server.runCommand("setblock 0 " + (Y - 1) + " 0 grass_block");
		// A slay, by the game's own path.
		server.runCommand("summon zombie 2 " + Y + " 2 {NoAI:1b}");
		server.runCommand("damage @e[type=zombie,limit=1] 100 player_attack by @p");
		context.waitTicks(2);
		check(tally(server, "kill/zombie") == 1 && tally(server, "kill@winter") == 1 && tally(server, "kinds/kill") == 1, "A slain zombie must count once");
		// Something hot on a winter day.
		int stew = on(server, p -> {
			ItemStack food = new ItemStack(Items.MUSHROOM_STEW);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, food);
			p.getFoodData().setFoodLevel(5);
			return 0;
		});
		context.getInput().holdKeyFor(o -> o.keyUse, 45);
		context.waitTicks(5);
		check(done(server, "winter/soup"), "A hot meal in winter must count " + stew);
		// A fall into deep leaves.
		server.runCommand("setblock 0 " + Y + " 0 livingseasons:leaf_pile[layers=8]");
		server.runCommand("tp @p 0.5 " + (Y + 20) + " 0.5 0 0");
		context.waitTicks(60);
		check(done(server, "year/leaf_landing"), "A soft landing must count");
		server.runCommand("setblock 0 " + Y + " 0 air");
	}

	/** What you see and carry: a spyglass, a saddle, a chest full of finds. */
	private static void exploring(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		server.runCommand("clear @p");
		server.runCommand("season set winter");
		server.runCommand("effect clear @p");
		server.runCommand("effect give @p resistance infinite 255 true");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 5");
		server.runCommand("summon fox 0.5 " + Y + " 14.5 {NoAI:1b}");
		server.runCommand("summon wolf 8.5 " + Y + " 14.5 {NoAI:1b}");
		server.runCommand("summon panda 0.5 " + Y + " -10.5 {NoAI:1b}");
		server.runCommand("item replace entity @p weapon.mainhand with spyglass");
		context.waitTicks(30);
		check(tally(server, "spot") == 0, "Without a spyglass nothing is spotted");
		context.getInput().holdKeyFor(o -> o.keyUse, 45);
		context.waitTicks(2);
		check(tally(server, "spot/fox") == 1 && tally(server, "spot/fox@winter") == 1 && tally(server, "kinds/spot") == 1, "Only the fox in the spyglass must count, once");
		server.runCommand("season set spring");
		server.runCommand("setblock 0 " + (Y + 1) + " 5 stone");
		context.getInput().holdKeyFor(o -> o.keyUse, 45);
		check(tally(server, "spot/fox@spring") == 0, "Nobody sees through stone");
		server.runCommand("setblock 0 " + (Y + 1) + " 5 air");
		context.getInput().holdKeyFor(o -> o.keyUse, 45);
		check(tally(server, "spot/fox@spring") == 1 && tally(server, "kinds/spot") == 1, "The same fox in another season must count for that season");
		server.runCommand("kill @e[type=!player]");

		server.runCommand("give @p music_disc_cat 2");
		server.runCommand("give @p music_disc_far");
		server.runCommand("give @p angler_pottery_sherd");
		server.runCommand("give @p coast_armor_trim_smithing_template");
		server.runCommand("give @p livingseasons:dragon_wings");
		for (String part : new String[]{"head with diamond_helmet", "chest with diamond_chestplate", "legs with diamond_leggings", "feet with iron_boots"}) {
			server.runCommand("item replace entity @p armor." + part);
		}
		server.runCommand("experience set @p 12 levels");
		server.runCommand("effect give @p speed 60");
		server.runCommand("summon camel 0.5 " + Y + " 3.5 {Tame:1b}");
		server.runCommand("ride @p mount @e[type=camel,limit=1]");
		context.waitTicks(65);
		check(tally(server, "kinds/disc") == 2 && tally(server, "kinds/sherd") == 1 && tally(server, "kinds/trim") == 1 && tally(server, "have/dragon_wings") == 1, "Finds must count once for each kind");
		check(tally(server, "wear/diamond") == 0, "Iron boots do not belong to diamond armor");
		check(tally(server, "max/level") >= 12, "Levels must count");
		check(tally(server, "max/effects") >= 2, "Effects must count: " + tally(server, "max/effects"));
		check(tally(server, "ride/camel") == 1 && tally(server, "kinds/ride") == 1, "Riding must count once");
		server.runCommand("ride @p dismount");
		server.runCommand("item replace entity @p armor.feet with diamond_boots");
		on(server, p -> {
			p.awardStat(Stats.ITEM_CRAFTED.get(Items.CRAFTING_TABLE), 1);
			return 0;
		});
		context.waitTicks(45);
		check(tally(server, "wear/diamond") > 0 && tally(server, "wear/trimmed") == 0, "A full set of diamond armor must count");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @p");
	}

	/** Carts, dragons, danger and the rest that only Living Seasons has. */
	private static void ventures(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("season set summer");
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		context.waitTicks(25);
		check(tally(server, "kinds/land@summer") == 1 && tally(server, "max/map") > 50 && tally(server, "max/pages") > 0, "Land, map and pages must count: " + tally(server, "kinds/land@summer") + " " + tally(server, "max/map") + " " + tally(server, "max/pages"));

		on(server, p -> {
			var cart = net.livingseasons.carts.Carts.spawn(p.level(), new net.minecraft.world.phys.Vec3(0.5, Y, 0.5), 0, net.livingseasons.carts.CartLook.DEFAULT.withTier(net.livingseasons.carts.CartTier.WAGON));
			p.startRiding(cart, true, true);
			return 0;
		});
		for (int i = 1; i <= 6; i++) {
			int z = i * 5;
			on(server, p -> {
				p.getVehicle().setPos(0.5, Y, z);
				return 0;
			});
			context.waitTicks(20);
		}
		check(tally(server, "cart") >= 15 && tally(server, "max/cart") == 3 && tally(server, "caravan_ride") == 0, "Driving a cart must count: " + tally(server, "cart") + " blocks, level " + tally(server, "max/cart"));
		server.runCommand("ride @p dismount");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @p");

		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		on(server, p -> {
			var dragon = net.livingseasons.dragon.Dragons.DRAGON.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
			dragon.snapTo(3.5, Y, 3.5, 0, 0);
			dragon.tame(p);
			dragon.setKind(net.livingseasons.dragon.DragonKind.FROST);
			dragon.setGrowth(1);
			dragon.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			p.level().addFreshEntity(dragon);
			return 0;
		});
		context.waitTicks(120);
		check(tally(server, "dragon_raised/frost") == 1 && tally(server, "max/dragon") >= 100, "A grown dragon of your own must count");
		on(server, p -> {
			var dragon = p.level().getEntitiesOfClass(net.livingseasons.dragon.Dragon.class, p.getBoundingBox().inflate(40)).getFirst();
			dragon.setPos(0.5, Y + 30, 0.5);
			p.startRiding(dragon, true, true);
			return 0;
		});
		for (int i = 1; i <= 6; i++) {
			int z = i * 5;
			on(server, p -> {
				if (p.getVehicle() instanceof net.livingseasons.dragon.Dragon dragon) {
					dragon.setFlying(true);
					dragon.setPos(0.5, Y + 30, z);
				}
				return 0;
			});
			context.waitTicks(20);
		}
		check(tally(server, "dragon_flight") > 0 && tally(server, "dragon_flown/frost") == 1, "Flying it must count: " + tally(server, "dragon_flight"));
		server.runCommand("ride @p dismount");
		server.runCommand("kill @e[type=!player]");

		// Far out. Nobody walked there, so it is no day trip.
		int trip = tally(server, "max/day_trip");
		server.runCommand("forceload add 6000 0");
		server.runCommand("fill 5996 " + (Y - 1) + " -4 6004 " + (Y - 1) + " 4 stone");
		server.runCommand("tp @p 6000.5 " + Y + " 0.5 0 0");
		server.runCommand("give @p iron_sword[livingseasons:fire_opal={}]");
		context.waitTicks(120);
		check(tally(server, "max/danger") == net.livingseasons.danger.Danger.levelAt(6000 / SeasonsConfig.INSTANCE.dangerDistance), "Danger must count: " + tally(server, "max/danger"));
		check(tally(server, "max/day_trip") < trip + 50, "Magic is no day trip: " + tally(server, "max/day_trip"));
		check(tally(server, "opal_set") == 1, "A set opal must count");
		server.runCommand("summon zombie 6002 " + Y + " 2 {NoAI:1b}");
		context.waitTicks(2);
		on(server, p -> {
			var zombie = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(8)).getFirst();
			net.livingseasons.danger.Fights.setFought(zombie, 5);
			zombie.hurtServer(p.level(), p.damageSources().playerAttack(p), 10000);
			return 0;
		});
		check(tally(server, "kill_far") == 1 && tally(server, "max/kill_danger") == 5, "A fight far out must count: " + tally(server, "max/kill_danger"));
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @p");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		context.waitTicks(20);
	}

	/** Our own terrain: a village, a road with a bridge, and whether every place we ask for is there to be found. */
	private static void realWorld(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			String nowhere = server.computeOnServer(DeedsTest::nowhere);
			check(nowhere.isEmpty(), "Not in this world: " + nowhere);
			server.runCommand("gamemode creative @p");
			server.runCommand("gamerule spawn_mobs false");
			double[] at = server.computeOnServer(net.livingseasons.worldgen.roads.RoadsVisualTest::overABridge);
			server.runCommand("tp @p " + at[0] + " " + (at[1] + 2) + " " + at[2]);
			// Players are looked at every 20 ticks, and only what they walk on the ground counts. 33 ticks at each end make
			// sure that one of the looks comes after the landing: with 30 it could be always the same one, in the air.
			for (int i = 0; i < 40 && tally(server, "kinds/bridge") == 0; i++) {
				int to = i % 2 == 0 ? 3 : 0;
				server.runCommand("tp @p " + at[to] + " " + (at[to + 1] + 2) + " " + at[to + 2]);
				context.waitTicks(33);
			}
			context.takeScreenshot("deeds_on_a_bridge");
			check(tally(server, "kinds/bridge") == 1 && tally(server, "road") > 0, "Walking over a bridge must count once");
			check(tally(server, "max/far") >= (int) Math.hypot(at[0], at[2]) - 10 && tally(server, "kinds/region") > 0, "The distance must count");
			server.runCommand("tp @p " + at[6] + " 200 " + at[7]);
			for (int i = 0; i < 40 && tally(server, "sites/village") == 0; i++) {
				context.waitTicks(20);
				server.runCommand("execute positioned " + at[6] + " 0 " + at[7] + " positioned over motion_blocking run tp @p ~ ~ ~");
			}
			context.waitTicks(60);
			context.takeScreenshot("deeds_in_a_village");
			check(tally(server, "sites/village") == 1 && tally(server, "sites") == 1 && tally(server, "kinds/place") == 1 && tally(server, "kinds/village_style") == 1 && done(server, "places/village"), "A village must count once: " + tally(server, "sites/village") + " of " + tally(server, "sites"));
		}
	}

	/** Lands and buildings that an advancement asks for, but that no world of ours has. */
	private static String nowhere(net.minecraft.server.MinecraftServer server) {
		java.util.Set<String> found = new java.util.HashSet<>();
		java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> biomes = new java.util.HashSet<>();
		for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
			biomes.addAll(level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes());
		}
		biomes.forEach(b -> found.add("biome/" + b.unwrapKey().orElseThrow().identifier().getPath()));
		var structures = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
		// Only what is really placed. A structure can also stay in the game while another one takes its place in every world.
		java.util.Set<net.minecraft.world.level.levelgen.structure.Structure> placed = new java.util.HashSet<>();
		for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
			level.getChunkSource().getGeneratorState().possibleStructureSets().forEach(set -> set.value().structures().forEach(e -> placed.add(e.structure().value())));
		}
		structures.forEach(s -> {
			if (placed.contains(s) && s.biomes().stream().anyMatch(biomes::contains)) {
				String name = structures.getKey(s).getPath();
				found.add("place/" + name);
				found.add("sites/" + Deeds.placeGroup(name));
			}
		});
		StringBuilder out = new StringBuilder();
		for (DeedBook.Chapter c : DeedBook.CHAPTERS) {
			for (DeedBook.Deed d : c.deeds()) {
				for (DeedBook.Goal g : d.goals() == null ? java.util.List.<DeedBook.Goal>of() : d.goals()) {
					if (g.stats().stream().allMatch(s -> s.matches("(biome|place|sites)/.*")) && g.stats().stream().noneMatch(s -> found.contains(s.replaceAll("@.*", "")))) {
						out.append(c.id()).append('/').append(d.id()).append(' ');
					}
				}
			}
		}
		return out.toString();
	}

	private static void counting(ClientGameTestContext context, TestServerContext server) {
		// 9 trees do not make 10, and the bar shows it.
		on(server, p -> {
			for (int i = 0; i < 9; i++) {
				Deeds.event(p, "fell", "oak", 1);
			}
			return 0;
		});
		check(done(server, "woods/fell") && done(server, "woods/oak") && !done(server, "woods/fell_ten"), "9 trees are not 10");
		check(Math.abs(on(server, p -> p.getAdvancements().getOrStartProgress(holder(p, "woods/fell_ten")).getPercent()) - 0.9f) < 0.01f, "9 of 10 must show");
		server.runCommand("clear @p");
		on(server, p -> {
			Deeds.event(p, "fell", "oak", 1);
			return 0;
		});
		check(done(server, "woods/fell_ten"), "10 trees are 10");
		check(on(server, p -> p.getInventory().countItem(Items.IRON_AXE)) == 1, "The reward must arrive");
		// Taken away and earned again: no second reward.
		server.runCommand("advancement revoke @p only livingseasons:woods/fell_ten");
		server.runCommand("advancement grant @p only livingseasons:woods/fell_ten");
		check(on(server, p -> p.getInventory().countItem(Items.IRON_AXE)) == 1, "The reward must come once");
		context.waitTicks(20);
	}

	/** Someone who installs the mod in an old world: past work counts, in one line of chat. */
	private static void catchingUp(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(260);
		on(server, p -> {
			p.getStats().setValue(p, Stats.CUSTOM.get(Stats.TRADED_WITH_VILLAGER), 30);
			p.getStats().setValue(p, Stats.CUSTOM.get(Stats.RAID_WIN), 1);
			p.getStats().setValue(p, Stats.ITEM_PICKED_UP.get(Items.APPLE), 40);
			Deeds.joined(p);
			return 0;
		});
		check(done(server, "deeds/villager") && done(server, "deeds/raid") && done(server, "woods/apples"), "Past work must count");
		context.waitTicks(10);
		context.takeScreenshot("deeds_catching_up");
	}

	private static void pictures(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		// Let older pop-ups go away.
		context.waitTicks(700);
		server.runCommand("advancement grant @p only livingseasons:winter/avalanche");
		context.waitTicks(16);
		context.takeScreenshot("deeds_toast_opening");
		context.waitTicks(20);
		context.takeScreenshot("deeds_toast_feat");
		context.waitTicks(140);
		server.runCommand("advancement grant @p only livingseasons:winter/blizzard_hour");
		server.runCommand("advancement grant @p only minecraft:story/mine_diamond");
		context.waitTicks(45);
		context.takeScreenshot("deeds_toast_legend");
		context.waitTicks(200);

		// Two banners and a note about recipes, right below each other. When the first one leaves, the rest moves up.
		server.runCommand("advancement grant @p only minecraft:story/enter_the_nether");
		context.waitTicks(20);
		server.runCommand("recipe give @p minecraft:bread");
		server.runCommand("recipe give @p minecraft:blue_ice");
		server.runCommand("recipe give @p minecraft:cartography_table");
		context.waitTicks(4);
		server.runCommand("advancement grant @p only livingseasons:beyond/warped");
		context.waitTicks(30);
		check(noteAt(context) == 46, "The recipes must hang right below the banner, not at " + noteAt(context));
		context.takeScreenshot("deeds_toast_stack");
		for (int i = 0; i < 100 && noteAt(context) > 0; i++) {
			context.waitTick();
		}
		check(noteAt(context) == 0, "The recipes must move up when the banner is gone, not stay at " + noteAt(context));
		context.takeScreenshot("deeds_toast_stack_moved_up");
		context.waitTicks(200);

		context.runOnClient(mc -> net.livingseasons.client.deeds.Leaderboard.onSync(new net.livingseasons.deeds.StandingsPayload(java.util.List.of(
			entry("Aldric", 88, 214), entry("Rowena", 71, 180), entry(mc.player.getScoreboardName(), 40, 97), entry("Osbert", 22, 41), entry("AVeryLongPlayerName", 9, 12)))));
		context.getInput().holdKey(o -> o.keyPlayerList);
		context.waitTicks(3);
		context.takeScreenshot("deeds_leaderboard");
		context.getInput().releaseKey(o -> o.keyPlayerList);

		context.getInput().pressKey(InputConstants.KEY_L);
		context.waitTicks(5);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof DeedsScreen), "L must open the trophy hall");
		context.getInput().pressKey(InputConstants.KEY_L);
		context.waitTicks(2);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) == null), "L must close it again");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.clickScreenButton("gui.advancements");
		context.waitTicks(3);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof DeedsScreen), "The pause menu must open the trophy hall");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof net.minecraft.client.gui.screens.PauseScreen), "It must go back to the pause menu");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.KEY_L);
		context.waitTicks(5);
		context.takeScreenshot("deeds_book_year");
		pennant(context, 1);
		hover(context, 25 + 13, 114 + 13);
		context.takeScreenshot("deeds_book_winter");
		for (int i = 4; i < 9; i++) {
			pennant(context, i);
			context.takeScreenshot("deeds_book_" + DeedBook.CHAPTERS.get(i).id());
		}
		click(context, 377, 55);
		context.takeScreenshot("deeds_book_second_page");
		for (int i = 11; i < Math.min(22, DeedBook.CHAPTERS.size()); i++) {
			pennant(context, i - 11);
			context.takeScreenshot("deeds_book_" + DeedBook.CHAPTERS.get(i).id());
		}
		if (DeedBook.CHAPTERS.size() + 1 >= 22) {
			click(context, 377, 55);
		}
		pennant(context, (DeedBook.CHAPTERS.size() + 1) % 11);
		context.takeScreenshot("deeds_book_vanilla");
		click(context, 48, 12);
		hover(context, 5, 224);
		context.takeScreenshot("deeds_book_hall");
		click(context, 200, 206);
		check(SeasonsConfig.INSTANCE.leaderboardPinned, "The pin must keep the leaderboard on screen");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		context.waitTicks(3);
		context.takeScreenshot("deeds_leaderboard_pinned");
	}

	private static float noteAt(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			var note = mc.gui.toastManager().getToast(net.minecraft.client.gui.components.toasts.RecipeToast.class, net.minecraft.client.gui.components.toasts.Toast.NO_TOKEN);
			return note == null ? -1f : net.livingseasons.client.deeds.ToastStack.y(note, -1f);
		});
	}

	private static net.livingseasons.deeds.Standings.Entry entry(String name, int done, int renown) {
		return new net.livingseasons.deeds.Standings.Entry(name, done, renown);
	}

	/** Reports every stat as high as it needs to be. All advancements have to follow, the last of each chapter too. */
	private static void everythingCanBeEarned(ClientGameTestContext context, TestServerContext server) {
		String left = on(server, p -> {
			for (DeedBook.Chapter c : DeedBook.CHAPTERS) {
				for (DeedBook.Deed d : c.deeds()) {
					if (d.goals() != null) {
						d.goals().forEach(g -> Deeds.max(p, g.stats().getLast(), g.need()));
					}
				}
			}
			StringBuilder out = new StringBuilder();
			for (DeedBook.Chapter c : DeedBook.CHAPTERS) {
				for (DeedBook.Deed d : c.deeds()) {
					if (!p.getAdvancements().getOrStartProgress(holder(p, c.id() + "/" + d.id())).isDone()) {
						out.append(c.id()).append('/').append(d.id()).append(' ');
					}
				}
			}
			return out.toString();
		});
		check(left.isEmpty(), "Can not be earned: " + left);
		context.waitTicks(30);
		context.getInput().pressKey(InputConstants.KEY_L);
		context.waitTicks(5);
		click(context, 23, 55);
		click(context, 23, 55);
		pennant(context, 1);
		hover(context, 5, 224);
		context.takeScreenshot("deeds_book_all_done");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	private static void hover(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int w = mc.getWindow().getGuiScaledWidth();
			int h = mc.getWindow().getGuiScaledHeight();
			double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0));
			double gui = mc.getWindow().getScreenWidth() / (double) w;
			return new double[]{((w - 400 * scale) / 2 + x * scale) * gui, ((h - 228 * scale) / 2 + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
	}

	/** Clicks one of the pennants that hang in the trophy hall now. */
	private static void pennant(ClientGameTestContext context, int i) {
		click(context, 36 + i * 30 + 13, 53);
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		hover(context, x, y);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static AdvancementHolder holder(ServerPlayer p, String path) {
		return java.util.Objects.requireNonNull(p.level().getServer().getAdvancements().get(LivingSeasons.id(path)), path);
	}

	private static boolean done(TestServerContext server, String path) {
		return on(server, p -> p.getAdvancements().getOrStartProgress(holder(p, path)).isDone());
	}

	private static int tally(TestServerContext server, String stat) {
		return on(server, p -> p.getAttachedOrCreate(Deeds.TALLY).get(stat));
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
