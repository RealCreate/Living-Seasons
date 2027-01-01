package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.villagers.VillageCard;
import net.livingseasons.client.villagers.VillageScreen;
import net.livingseasons.season.Season;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.villagers.QuestBook;
import net.livingseasons.villagers.Quests;
import net.livingseasons.villagers.Renown;
import net.livingseasons.villagers.SeasonGoods;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Villages;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.function.Function;

/**
 * A real village and what it thinks of you: the start in the middle, good and bad deeds, prices, quests from the first click to
 * the reward, goods of the season, librarians without enchanted books, and villagers elsewhere, who stay as the game made them.
 */
public class VillagersTest implements FabricClientGameTest {
	private static final int START = 500;

	/** The middle of the platform above the village where most of it happens. */
	private BlockPos stage;
	private String town;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String part = System.getenv("LS_VILLAGERS"); // deeds, help, page, quests or outlaw for one part of it
		TestWorldSave save;
		int points;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set noon", "weather clear",
				"season set summer", "difficulty normal", "gamemode spectator @p"}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(6));
			arrive(context, server);
			if (part == null || part.equals("deeds")) {
				on(server, p -> book());
				deeds(context, server);
				trades(context, server);
				elsewhere(context, server);
			}
			if ("chest".equals(part)) {
				chest(context, server);
			}
			if (part == null || part.equals("help")) {
				help(context, server);
			}
			if (part == null || part.equals("page")) {
				page(context, server);
			}
			if (part == null || part.equals("quests")) {
				quests(context, server);
			}
			if (part == null || part.equals("outlaw")) {
				amends(context, server);
				pictures(context, server);
			}
			points = points(server);
		}
		if ("deeds".equals(part) || "chest".equals(part) || "help".equals(part) || "page".equals(part)) {
			return;
		}
		try (TestSingleplayerContext sp = save.open()) {
			context.waitTicks(40);
			check(points(sp.getServer()) == points, "Reputation must be saved: " + points + " became " + points(sp.getServer()));
			check(on(sp.getServer(), p -> Quests.log(p).active().size()) > 0, "Quests must be saved");
		}
	}

	/** Every item in the lists of quests and goods must exist. */
	private static int book() {
		StringBuilder wrong = new StringBuilder();
		for (QuestBook.Quest q : QuestBook.all()) {
			if (q.item() == Items.AIR) {
				wrong.append(q.id()).append(" has no icon\n");
			}
			String extra = q.extra() == null ? "dust" : q.extra().split(" x ")[0];
			if (!extra.equals("dust") && !extra.equals("rune") && !BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(extra))) {
				wrong.append(q.id()).append(" pays ").append(extra).append('\n');
			}
		}
		for (String job : SeasonGoods.jobs()) {
			for (Season season : Season.values()) {
				if (SeasonGoods.of(job, season).size() != SeasonGoods.lines(job, season)) {
					wrong.append(job).append(" lacks goods in ").append(season).append('\n');
				}
			}
		}
		check(wrong.isEmpty(), wrong.toString());
		return 0;
	}

	private void arrive(ClientGameTestContext context, TestServerContext server) {
		BlockPos at = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 50, false));
		check(at != null, "No village near the start");
		server.runCommand("tp @p " + at.getX() + " 140 " + at.getZ());
		context.waitTicks(160);
		server.runCommand("effect give @p slow_falling infinite 0 true");
		server.runCommand("effect give @p saturation infinite 0 true");
		int y = on(server, p -> p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() + 3, at.getZ() + 3));
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p " + (at.getX() + 3.5) + " " + y + " " + (at.getZ() + 3.5) + " 30 5");
		context.waitTicks(5);
		int waited = 5;
		while (on(server, p -> Towns.at(p.level(), p.blockPosition())) == null && waited++ < 60) {
			context.waitTick();
		}
		Towns.Town found = on(server, p -> Towns.at(p.level(), p.blockPosition()));
		check(found != null, "This must be a village");
		town = found.id();
		card(context, "village_welcome");
		check(points(server) == START, "Everyone starts in the middle, not at " + points(server));
		stage = new BlockPos(found.center().getX(), found.center().getY() + 20, found.center().getZ());
		int x = stage.getX();
		int z = stage.getZ();
		server.runCommand("fill " + (x - 9) + " " + stage.getY() + " " + (z - 9) + " " + (x + 9) + " " + (stage.getY() + 9) + " " + (z + 9) + " air");
		server.runCommand("fill " + (x - 9) + " " + (stage.getY() - 1) + " " + (z - 9) + " " + (x + 9) + " " + (stage.getY() - 1) + " " + (z + 9) + " smooth_stone");
		home(server);
		context.waitTicks(20);
		check(town.equals(on(server, p -> Towns.at(p.level(), p.blockPosition()).id())), "The platform must be in the village");
	}

	private void deeds(ClientGameTestContext context, TestServerContext server) {
		// Hurt, and kill.
		villager(server, "none", 1);
		context.waitTicks(3);
		on(server, p -> stab(p, near(p, Villager.class), 1));
		check(points(server) == START - 40, "Hurting a villager costs 40, not " + (START - points(server)));
		context.waitTicks(20);
		context.runOnClient(mc -> VillageCard.reset()); // only the welcome may still be there
		on(server, p -> stab(p, near(p, Villager.class), 0.5f));
		card(context, "village_hurt");
		set(server, START - 40);
		on(server, p -> stab(p, near(p, Villager.class), 100));
		check(points(server) == START - 200, "Killing a villager costs 160 more: " + points(server));
		check(standing(server) == Standing.DISTRUSTED, "That must make you distrusted");

		// Golems: that of the village, one you built, and one in a farm.
		set(server, START);
		server.runCommand("summon iron_golem " + (stage.getX() + 3) + " " + stage.getY() + " " + stage.getZ() + " {NoAI:1b,PlayerCreated:1b}");
		context.waitTicks(2);
		on(server, p -> stab(p, near(p, IronGolem.class), 500));
		check(points(server) == START, "A golem you built is yours");
		context.waitTicks(30);
		int x = stage.getX() + 5;
		int z = stage.getZ() + 5;
		int y = stage.getY();
		server.runCommand("fill " + (x - 1) + " " + y + " " + (z - 1) + " " + (x + 1) + " " + (y + 5) + " " + (z + 1) + " glass hollow");
		server.runCommand("summon iron_golem " + (x + 0.5) + " " + (y + 1) + " " + (z + 0.5) + " {NoAI:1b}");
		context.waitTicks(2);
		on(server, p -> stab(p, near(p, IronGolem.class), 500));
		check(points(server) == START, "A golem in a farm is nobody's guard: " + points(server));
		server.runCommand("fill " + (x - 1) + " " + y + " " + (z - 1) + " " + (x + 1) + " " + (y + 5) + " " + (z + 1) + " air");
		context.waitTicks(30);
		server.runCommand("summon iron_golem " + (stage.getX() + 3) + " " + y + " " + stage.getZ() + " {NoAI:1b}");
		context.waitTicks(2);
		on(server, p -> stab(p, near(p, IronGolem.class), 500));
		check(points(server) == START - 120, "The golem of the village costs 120: " + points(server));

		// Monsters, up to the most of one day.
		set(server, START);
		for (int i = 0; i < 12; i++) {
			server.runCommand("summon husk " + (stage.getX() + 3) + " " + y + " " + stage.getZ() + " {NoAI:1b,Silent:1b}");
			context.waitTicks(2);
			on(server, p -> {
				Entity husk = near(p, net.minecraft.world.entity.monster.zombie.Husk.class);
				net.livingseasons.danger.Fights.setFought((net.minecraft.world.entity.Mob) husk, 0);
				return stab(p, husk, 500);
			});
		}
		check(points(server) == START + 40, "Monsters give up to 40 a day: " + points(server));

		chest(context, server);
	}

	/** A chest of the village: looking is free, taking is not, and what you put in is yours. */
	private void chest(ClientGameTestContext context, TestServerContext server) {
		set(server, START);
		BlockPos house = on(server, p -> {
			var level = p.level();
			for (var start : net.livingseasons.compat.Compat.structuresAt(level.structureManager(), new net.minecraft.world.level.ChunkPos(Integer.parseInt(town.split("/")[1].split(",")[0]), Integer.parseInt(town.split(",")[1])))) {
				if (level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) {
					return start.getPieces().getFirst().getBoundingBox().getCenter();
				}
			}
			return null;
		});
		check(house != null, "No houses");
		String at = house.getX() + " " + house.getY() + " " + house.getZ();
		server.runCommand("setblock " + at + " chest{LootTable:\"minecraft:chests/village/village_weaponsmith\"} replace");
		server.runCommand("setblock " + house.getX() + " " + (house.getY() + 1) + " " + house.getZ() + " air");
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p " + (house.getX() + 0.5) + " " + (house.getY() + 1) + " " + (house.getZ() + 0.5) + " 0 90");
		boolean lootr = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lootr");
		context.waitTicks(lootr ? 80 : 20);
		check(lootr == on(server, p -> net.livingseasons.compat.PersonalChests.is(p.level().getBlockState(house))), "Lootr takes the chests over");
		check(open(context, server, house, -1) == START, "Looking into a chest is free");
		check(open(context, server, house, 0) == START - 30, "Taking from it costs 30");
		if (lootr) {
			home(server);
			context.waitTicks(10);
			return;
		}
		set(server, START);
		on(server, p -> {
			p.getInventory().clearContent();
			var chest = (net.minecraft.world.Container) p.level().getBlockEntity(house);
			for (int i = 0; i < chest.getContainerSize(); i++) {
				if (chest.getItem(i).isEmpty()) {
					chest.setItem(i, new net.minecraft.world.item.ItemStack(Items.DIRT, 3));
					return i;
				}
			}
			return -1;
		});
		int slot = on(server, p -> {
			var chest = (net.minecraft.world.Container) p.level().getBlockEntity(house);
			for (int i = 0; i < chest.getContainerSize(); i++) {
				if (chest.getItem(i).is(Items.DIRT)) {
					return i;
				}
			}
			return -1;
		});
		check(open(context, server, house, slot) == START, "What you put in is yours");
		home(server);
		context.waitTicks(10);
	}

	/** Opens a chest with a real click, takes one slot if asked to, and closes it. */
	private int open(ClientGameTestContext context, TestServerContext server, BlockPos chest, int slot) {
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(8);
		check(on(server, ServerPlayer::hasContainerOpen), "The chest must open");
		if (slot >= 0) {
			on(server, p -> {
				int s = slot;
				while (p.containerMenu.getSlot(s).getItem().isEmpty()) {
					s++;
				}
				p.containerMenu.getSlot(s).set(net.minecraft.world.item.ItemStack.EMPTY);
				return s;
			});
		}
		on(server, p -> {
			p.closeContainer();
			return 0;
		});
		context.waitTicks(5);
		return points(server);
	}

	/** A cure, a gift for a hero, and a real raid from the first wave to the last. */
	private void help(ClientGameTestContext context, TestServerContext server) {
		set(server, START);
		String spot = (stage.getX() + 0.5) + " " + stage.getY() + " " + (stage.getZ() + 2.5);
		on(server, p -> {
			int[] id = net.minecraft.core.UUIDUtil.uuidToIntArray(p.getUUID());
			p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack(),
				"summon zombie_villager " + spot + " {Silent:1b,ConversionTime:5,ConversionPlayer:[I;" + id[0] + "," + id[1] + "," + id[2] + "," + id[3] + "]}");
			return 0;
		});
		context.waitTicks(60);
		check(points(server) == START + 100, "A cure gives 100: " + points(server));

		villager(server, "farmer", 2);
		on(server, p -> {
			near(p, Villager.class).setNoAi(false);
			p.getInventory().clearContent();
			Renown.Entry e = Villages.renown(p).get(town);
			java.util.Map<String, Renown.Entry> all = new java.util.HashMap<>(Villages.renown(p).towns());
			all.put(town, new Renown.Entry(e.name(), 950, e.day(), 0, 0, e.day() - 5));
			p.setAttached(Villages.RENOWN, new Renown(java.util.Map.copyOf(all)));
			return 0;
		});
		context.waitTicks(60);
		check(on(server, p -> Villages.renown(p).get(town).gift() == Villages.renown(p).get(town).day()), "A hero must get a gift");
		check(on(server, p -> !p.getInventory().isEmpty() || !p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(9)).isEmpty()), "The gift must be there");

		server.runCommand("execute at @p run kill @e[type=villager,distance=..9]");
		server.runCommand("effect give @p resistance infinite 4 true");
		server.runCommand("difficulty easy");
		set(server, START);
		on(server, p -> {
			p.level().getRaids().createOrExtendRaid(p, p.blockPosition());
			return 0;
		});
		check(on(server, p -> p.level().getRaidAt(p.blockPosition()) != null), "A raid must begin");
		int waited = 0;
		int slain = 0;
		while (!on(server, p -> p.hasEffect(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE)) && waited < 6000) {
			context.waitTicks(20);
			waited += 20;
			slain += on(server, p -> {
				var raid = p.level().getRaidAt(p.blockPosition());
				int n = 0;
				if (raid != null) {
					for (var raider : java.util.List.copyOf(raid.getAllRaiders())) {
						n += stab(p, raider, 1000) + 1;
					}
				}
				return n;
			});
		}
		context.waitTicks(40);
		log("The raid took " + waited + " ticks and " + slain + " raiders, and brought " + (points(server) - START));
		check(points(server) >= START + 200 && points(server) <= START + 240, "A raid gives 200, and up to 40 for its raiders: " + points(server));
		server.runCommand("effect clear @p");
	}

	private void trades(ClientGameTestContext context, TestServerContext server) {
		villager(server, "fletcher", 2);
		context.waitTicks(3);
		int[] prices = new int[5];
		int[] seasonal = new int[5];
		int i = 0;
		for (int points : new int[]{50, 250, 500, 700, 950}) {
			set(server, points);
			context.waitTicks(2);
			talk(context);
			if (i > 0) {
				check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof MerchantScreen), "Trading must open at " + points);
				prices[i] = on(server, p -> near(p, Villager.class).getOffers().stream().filter(o -> !SeasonGoods.isSeasonal(o) && !net.livingseasons.guards.Hiring.isOffer(o)).mapToInt(o -> o.getCostA().getCount()).sum());
				seasonal[i] = on(server, p -> (int) near(p, Villager.class).getOffers().stream().filter(SeasonGoods::isSeasonal).count());
				if (points == 700) {
					check(context.computeOnClient(mc -> ((MerchantScreen) ClientCompat.screen(mc)).getMenu().getOffers().stream().anyMatch(SeasonGoods::isSeasonal)
						|| ((MerchantScreen) ClientCompat.screen(mc)).getMenu().getOffers().getLast().getResult().getCount() == 48), "The client must see the goods of the season");
					tidy(context);
					context.takeScreenshot("village_trade");
				}
			} else {
				check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof VillageScreen), "An outlaw must get the book of amends instead of trades");
				check(!on(server, ServerPlayer::hasContainerOpen), "Nobody trades with outlaws");
			}
			context.runOnClient(mc -> mc.player.closeContainer());
			context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
			context.waitTicks(3);
			i++;
		}
		log("Prices of a fletcher: " + java.util.Arrays.toString(prices) + ", goods of the season: " + java.util.Arrays.toString(seasonal));
		check(prices[1] > prices[2] && prices[2] > prices[3] && prices[3] > prices[4], "Prices must fall with every level");
		check(seasonal[1] == 0 && seasonal[2] == 0 && seasonal[3] == 1 && seasonal[4] == 1, "Only friends get goods of the season");
		check(on(server, p -> near(p, Villager.class).getOffers().stream().noneMatch(SeasonGoods::isSeasonal)), "They must be put away again");

		// Trading: 2 points each, up to 20 a day.
		set(server, START);
		on(server, p -> {
			near(p, Villager.class).setNoAi(false);
			return 0;
		});
		for (int n = 0; n < 15; n++) {
			on(server, p -> {
				Villager v = near(p, Villager.class);
				MerchantOffer offer = v.getOffers().getFirst();
				v.setTradingPlayer(p);
				v.notifyTrade(offer);
				return 0;
			});
			context.waitTicks(2);
		}
		on(server, p -> {
			near(p, Villager.class).setTradingPlayer(null);
			return 0;
		});
		check(points(server) == START + 20, "Trades give up to 20 a day: " + points(server));

		// Librarians.
		int books = 0;
		int fewest = 99;
		for (int n = 0; n < 12; n++) {
			villager(server, "librarian", 5);
			context.waitTicks(2);
			int[] got = on(server, p -> {
				Villager v = near(p, Villager.class);
				for (int l = 1; l <= 5; l++) {
					v.setVillagerData(v.getVillagerData().withLevel(l));
					v.getOffers();
				}
				v.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
				p.closeContainer();
				return new int[]{(int) v.getOffers().stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count(), v.getOffers().size()};
			});
			books += got[0];
			fewest = Math.min(fewest, got[1]);
		}
		log("12 librarians sell " + books + " enchanted books and have at least " + fewest + " trades");
		check(books == 0 && fewest > 0, "Librarians must sell other things");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	private void quests(ClientGameTestContext context, TestServerContext server) {
		set(server, START);
		villager(server, "farmer", 2);
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			p.getInventory().clearContent();
			return 0;
		});
		server.runCommand("item replace entity @p weapon.offhand with air");
		context.waitTicks(5);
		talk(context);
		// The scroll at the side of the trading window.
		double[] scroll = context.computeOnClient(mc -> {
			double gui = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
			return new double[]{((mc.getWindow().getGuiScaledWidth() + 276) / 2.0 - 20) * gui, ((mc.getWindow().getGuiScaledHeight() - 166) / 2.0 - 9) * gui};
		});
		context.getInput().setCursorPos(scroll[0], scroll[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof VillageScreen), "The scroll must open the quests");
		hover(context, 200, 5);
		tidy(context);
		context.takeScreenshot("village_quests");
		click(context, 300, 40 + 33 + 10); // 24 carrots
		context.waitTicks(6);
		check(on(server, p -> Quests.log(p).active().size()) == 1, "A click must take the quest");
		click(context, 300, 40 + 2 * 33 + 10); // for friends
		context.waitTicks(4);
		check(on(server, p -> Quests.log(p).active().size()) == 1, "Quests for friends are locked");
		String first = on(server, p -> Quests.log(p).active().getFirst().what().text());
		check(first.equals("Bring 24 carrots"), "Took " + first);
		// The first is now the one under way. Without the carrots nothing happens, and one with a name is not taken.
		click(context, 280, 50);
		context.waitTicks(4);
		check(points(server) == START, "Nothing comes for nothing");
		server.runCommand("give @p carrot 30");
		context.waitTicks(3);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		context.waitTicks(3);
		on(server, p -> near(p, Villager.class).getId());
		talk(context);
		context.getInput().setCursorPos(scroll[0], scroll[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
		hover(context, 300, 55);
		tidy(context);
		context.takeScreenshot("village_quest_ready");
		click(context, 300, 55);
		context.waitTicks(6);
		check(points(server) == START + 30, "The quest gives 30: " + points(server));
		check(on(server, p -> p.getInventory().countItem(Items.CARROT)) == 6 && on(server, p -> p.getInventory().countItem(Items.EMERALD)) >= 4, "24 carrots for 4 emeralds");
		check(on(server, p -> Skills.data(p).xp(Skill.FARMING)) >= 40, "And XP in Farming");
		check(on(server, p -> Quests.log(p).active().size()) == 0, "It is done");
		click(context, 300, 40 + 33 + 10);
		context.waitTicks(4);
		click(context, 300, 50); // 32 ripe crops
		context.waitTicks(6);
		check(on(server, p -> Quests.log(p).active().size()) == 1, "Only the other one can be taken: " + on(server, p -> Quests.log(p).active().toString()));
		on(server, p -> {
			Quests.happened(p, net.livingseasons.skills.Trial.Kind.HARVEST, "wheat", 20);
			return 0;
		});
		check(on(server, p -> Quests.log(p).active().getFirst().progress()) == 20, "Crops must count");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** An outlaw is hunted, and can make up for it. */
	private void amends(ClientGameTestContext context, TestServerContext server) {
		set(server, 100);
		server.runCommand("effect give @p resistance infinite 4 true");
		server.runCommand("execute at @p run kill @e[type=villager,distance=..12]");
		server.runCommand("summon iron_golem " + (stage.getX() + 7) + " " + stage.getY() + " " + stage.getZ() + " {Silent:1b}");
		context.waitTicks(45);
		check(on(server, p -> near(p, IronGolem.class).getTarget() == p), "The golem must go after an outlaw");
		server.runCommand("kill @e[type=iron_golem]");
		server.runCommand("effect clear @p slow_falling");
		context.waitTicks(40); // the blows threw us high up
		home(server);
		set(server, 100);
		villager(server, "mason", 1);
		context.waitTicks(5);
		talk(context);
		context.takeScreenshot("village_outlaw_first");
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof VillageScreen), "An outlaw must see what they can do");
		hover(context, 200, 5);
		tidy(context);
		context.takeScreenshot("village_outlaw");
		click(context, 300, 55);
		context.waitTicks(6);
		QuestBook.Quest quest = on(server, p -> Quests.log(p).active().getLast().what());
		check(quest.isAmends(), "This must be a quest of amends: " + quest);
		on(server, p -> {
			if (quest.kind() == QuestBook.Kind.BRING) {
				p.getInventory().add(new net.minecraft.world.item.ItemStack(quest.item(), quest.amount()));
			}
			return 0;
		});
		if (quest.kind() == QuestBook.Kind.SLAY) {
			for (int i = 0; i < quest.amount(); i++) {
				server.runCommand("summon husk " + (stage.getX() + 3) + " " + stage.getY() + " " + stage.getZ() + " {NoAI:1b,Silent:1b}");
				context.waitTicks(2);
				on(server, p -> {
					Entity husk = near(p, net.minecraft.world.entity.monster.zombie.Husk.class);
					net.livingseasons.danger.Fights.setFought((net.minecraft.world.entity.Mob) husk, 0);
					return stab(p, husk, 500);
				});
			}
		}
		int before = points(server);
		context.waitTicks(5);
		click(context, 300, 55);
		context.waitTicks(4);
		if (points(server) == before) { // the first click only asked again
			click(context, 300, 55);
			context.waitTicks(4);
		}
		check(points(server) == before + 80, "Making up gives 80: " + before + " became " + points(server));
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** The page of the trades with a real trade by hand: choose, take, and what is left. */
	private void page(ClientGameTestContext context, TestServerContext server) {
		// The village is on the map of the book, for whoever has seen it.
		check(on(server, p -> net.livingseasons.villagers.Towns.all(p.level().getServer()).stream().filter(t -> net.livingseasons.book.Explored.has(p, t.dimension(), t.center().getX(), t.center().getZ())).count()) > 0,
			"The village must be on the map");
		double[] here = on(server, p -> new double[]{p.getX(), p.getY(), p.getZ()});
		server.runCommand("gamemode spectator @p");
		server.runCommand("execute at @p run tp @p ~200 ~60 ~40");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new net.livingseasons.client.book.OpenBook(net.livingseasons.client.book.OpenBook.Part.MAP)));
		context.waitTicks(60);
		tidy(context);
		context.takeScreenshot("village_on_the_map");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		server.runCommand("tp @p " + here[0] + " " + here[1] + " " + here[2]);
		server.runCommand("gamemode survival @p");
		context.waitTicks(3);
		set(server, 780);
		villager(server, "farmer", 5);
		for (int i = 0; i < 30 && on(server, p -> p.getInventory().countItem(Items.EMERALD)) == 0; i++) {
			context.waitTicks(10); // the emeralds for becoming a friend come first, or they would upset the count below
		}
		on(server, p -> {
			Villager v = near(p, Villager.class);
			for (Object[] o : new Object[][]{{Items.POTATO, 26, Items.EMERALD, 1}, {Items.PUMPKIN, 6, Items.EMERALD, 1}, {Items.EMERALD, 1, Items.PUMPKIN_PIE, 4}, {Items.EMERALD, 3, Items.COOKIE, 18},
				{Items.MELON, 14, Items.EMERALD, 1}, {Items.EMERALD, 4, Items.GLISTERING_MELON_SLICE, 3}}) {
				v.getOffers().add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost((net.minecraft.world.item.Item) o[0], (int) o[1]),
					new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item) o[2], (int) o[3]), 12, 5, 0.05f));
			}
			v.setVillagerData(v.getVillagerData().withLevel(3));
			v.setVillagerXp(100);
			v.getOffers().addFirst(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 5), java.util.Optional.of(new net.minecraft.world.item.trading.ItemCost(Items.WHEAT, 2)),
				new net.minecraft.world.item.ItemStack(Items.GOLDEN_CARROT, 3), 1, 5, 0.05f));
			p.getInventory().clearContent();
			p.getInventory().setItem(9, new net.minecraft.world.item.ItemStack(Items.EMERALD, 12));
			p.getInventory().setItem(10, new net.minecraft.world.item.ItemStack(Items.WHEAT, 20));
			return 0;
		});
		talk(context);
		window(context, 40, 28, false);
		tidy(context);
		context.takeScreenshot("trading_page");
		window(context, 40, 28, true);
		context.waitTicks(5);
		window(context, 60, 120, false);
		context.takeScreenshot("trading_page_chosen");
		int[] cost = context.computeOnClient(mc -> new int[]{((MerchantScreen) ClientCompat.screen(mc)).getMenu().getOffers().getFirst().getCostA().getCount()});
		window(context, 228, 45, true); // take it
		context.waitTicks(5);
		window(context, 170, -10, true); // on the rim: what is held must stay in hand
		context.waitTicks(5);
		check(on(server, p -> p.containerMenu.getCarried().is(Items.GOLDEN_CARROT) && p.containerMenu.getCarried().getCount() == 3), "The trade must give 3 golden carrots, and the rim must not throw them away");
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);
		check(on(server, p -> p.getInventory().countItem(Items.EMERALD)) == 12 - cost[0] && on(server, p -> p.getInventory().countItem(Items.WHEAT)) == 18, "It must cost " + cost[0] + " emeralds and 2 wheat");
		talk(context);
		window(context, 40, 28, true);
		context.waitTicks(5);
		tidy(context);
		context.takeScreenshot("trading_page_sold_out");
		context.getInput().resizeWindow(640, 480);
		context.waitTicks(5);
		context.takeScreenshot("trading_page_small");
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(5);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(3);
		// Someone without a village or a job.
		server.runCommand("execute at @p run kill @e[type=villager,distance=..9]");
		server.runCommand("summon wandering_trader " + (stage.getX() + 0.5) + " " + stage.getY() + " " + (stage.getZ() + 2 + 0.5) + " {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
		talk(context);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof MerchantScreen), "The wandering trader must trade");
		tidy(context);
		context.takeScreenshot("trading_page_wanderer");
		context.runOnClient(mc -> mc.player.closeContainer());
		server.runCommand("kill @e[type=wandering_trader]");
	}

	/** Points at, or clicks, a spot in the window of the trades, as the game counts. */
	private static void window(ClientGameTestContext context, int x, int y, boolean click) {
		double[] at = context.computeOnClient(mc -> {
			double gui = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
			return new double[]{((mc.getWindow().getGuiScaledWidth() - 276) / 2 + x) * gui, ((mc.getWindow().getGuiScaledHeight() - 166) / 2 + y) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		if (click) {
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);
		}
	}

	/** Far from any village nothing changes. */
	private void elsewhere(ClientGameTestContext context, TestServerContext server) {
		int before = points(server);
		int y = 250;
		int x = stage.getX();
		int z = stage.getZ();
		server.runCommand("fill " + (x - 3) + " " + (y - 1) + " " + (z - 3) + " " + (x + 3) + " " + (y - 1) + " " + (z + 3) + " smooth_stone");
		server.runCommand("tp @p " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 0 20");
		context.waitTicks(10);
		check(on(server, p -> Towns.at(p.level(), p.blockPosition())) == null, "This is no village");
		server.runCommand("summon villager " + (x + 0.5) + " " + y + " " + (z + 2 + 0.5) + " {NoAI:1b,Silent:1b,Rotation:[180f,0f],VillagerData:{profession:\"minecraft:fletcher\",level:2,type:\"minecraft:plains\"}}");
		context.waitTicks(3);
		talk(context);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof MerchantScreen), "Trading must open");
		check(on(server, p -> near(p, Villager.class).getOffers().stream().allMatch(o -> o.getSpecialPriceDiff() == 0 && !SeasonGoods.isSeasonal(o))), "Prices must be the game's own");
		tidy(context);
		context.takeScreenshot("village_none");
		context.runOnClient(mc -> mc.player.closeContainer());
		on(server, p -> stab(p, near(p, Villager.class), 1));
		check(points(server) == before, "No village hears of it");
		server.runCommand("execute at @p run kill @e[type=villager,distance=..6]");
		home(server);
		context.waitTicks(5);
	}

	private void pictures(ClientGameTestContext context, TestServerContext server) {
		// Some more villages for the journal.
		on(server, p -> {
			Renown.Entry here = Villages.renown(p).get(town);
			java.util.Map<String, Renown.Entry> all = new java.util.HashMap<>(Villages.renown(p).towns());
			int i = 0;
			for (Object[] v : new Object[][]{{"Oakhollow", 930}, {"Frostmere", 610}, {"Sunward", 720}, {"Mossgate", 260}, {"Redcliff", 90}}) {
				all.put("test/" + i++ + ",0", new Renown.Entry((String) v[0], (int) v[1], here.day(), 0, 0, 0));
			}
			p.setAttached(Villages.RENOWN, new Renown(java.util.Map.copyOf(all)));
			return 0;
		});
		set(server, 780);
		villager(server, "weaponsmith", 3);
		context.waitTicks(150);
		talk(context);
		context.waitTicks(4);
		context.runOnClient(mc -> mc.player.closeContainer());
		int id = on(server, p -> near(p, Villager.class).getId());
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.livingseasons.villagers.VillagePayloads.Ask(net.livingseasons.villagers.VillagePayloads.Wish.OPEN, id, "")));
		context.waitTicks(10);
		click(context, 300, 55);
		click(context, 300, 40 + 2 * 33 + 10);
		hover(context, 200, 5);
		tidy(context);
		context.takeScreenshot("village_master");
		hover(context, 300, 40 + 33 + 10);
		context.takeScreenshot("village_master_tip");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(5);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof VillageScreen), "V must open the journal");
		hover(context, 200, 5);
		tidy(context);
		context.takeScreenshot("village_journal");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		// The card for every level, in the village itself.
		int i = 0;
		for (int[] move : new int[][]{{180, 80}, {360, 320}, {500, 530}, {640, 685}, {890, 935}}) {
			set(server, move[0]);
			String why = new String[]{"murder", "theft", "quest", "raid", "cure"}[i];
			context.runOnClient(mc -> VillageCard.reset());
			context.runOnClient(mc -> VillageCard.show(
				new net.livingseasons.villagers.VillagePayloads.News("Oakhollow", move[0], move[1], why, new int[]{150, 350, 650, 900})));
			card(context, "village_card_" + i++);
		}
	}

	// --- Helpers ---

	/** Waits for the card at the edge, which goes by the clock on the wall and not by ticks, and takes a picture of it. */
	private static void card(ClientGameTestContext context, String name) {
		for (int i = 0; i < 400; i++) {
			long age = context.computeOnClient(mc -> VillageCard.age());
			if (age > 1700) {
				tidy(context);
				context.takeScreenshot(name);
				return;
			}
			context.waitTick();
		}
		throw new AssertionError("No card for " + name);
	}

	private void home(TestServerContext server) {
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p " + (stage.getX() + 0.5) + " " + stage.getY() + " " + (stage.getZ() + 0.5) + " 0 20");
	}

	/** Puts a villager in front of the player, in the place of the last. */
	private void villager(TestServerContext server, String job, int level) {
		server.runCommand("execute at @p run kill @e[type=villager,distance=..9]");
		server.runCommand("summon villager " + (stage.getX() + 0.5) + " " + stage.getY() + " " + (stage.getZ() + 2 + 0.5) + " {NoAI:1b,Silent:1b,Rotation:[180f,0f],VillagerData:{profession:\"minecraft:"
			+ job + "\",level:" + level + ",type:\"minecraft:plains\"}}");
	}

	private static void talk(ClientGameTestContext context) {
		context.waitTicks(20); // the last one falls over first
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
	}

	private static <E extends Entity> E near(ServerPlayer p, Class<E> type) {
		return p.level().getEntitiesOfClass(type, p.getBoundingBox().inflate(9), Entity::isAlive).stream()
			.min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElseThrow(() -> new AssertionError("No " + type.getSimpleName()));
	}

	private static int stab(ServerPlayer p, Entity target, float damage) {
		target.setInvulnerableTime(0);
		target.hurtServer(p.level(), p.damageSources().playerAttack(p), damage);
		return 0;
	}

	private int points(TestServerContext server) {
		return on(server, p -> Villages.renown(p).get(town) == null ? -1 : Villages.renown(p).get(town).points());
	}

	private Standing standing(TestServerContext server) {
		return on(server, p -> Villages.renown(p).get(town).standing());
	}

	/** With the counters of the day at nothing. */
	private void set(TestServerContext server, int points) {
		on(server, p -> {
			Renown.Entry e = Villages.renown(p).get(town);
			java.util.Map<String, Renown.Entry> all = new java.util.HashMap<>(Villages.renown(p).towns());
			all.put(town, new Renown.Entry(e.name(), points, e.day(), 0, 0, e.day()));
			p.setAttached(Villages.RENOWN, new Renown(java.util.Map.copyOf(all)));
			return 0;
		});
	}

	private static void tidy(ClientGameTestContext context) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
	}

	/** Points at a spot given in book coordinates. */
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

	private static void click(ClientGameTestContext context, int x, int y) {
		hover(context, x, y);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[VillagersTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
