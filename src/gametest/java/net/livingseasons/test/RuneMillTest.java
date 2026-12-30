package net.livingseasons.test;

import net.livingseasons.LivingSeasons;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.carving.MillPayloads;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneMill;
import net.livingseasons.carving.Runes;
import net.livingseasons.carving.Salvage;
import net.livingseasons.client.carving.MillScreen;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Fights;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.Work;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/** The rune mill: what comes out of armor, that nobody gains by it, what it takes, and that mob farms give no runes. LS_PART=acts, looks or photo for one part, photo only by its name. */
public class RuneMillTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos MILL = new BlockPos(0, Y, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set noon", "weather clear",
				"season set summer", "difficulty normal", "fill -10 " + (Y - 1) + " -10 10 " + (Y - 1) + " 10 smooth_stone", "setblock 0 " + Y + " 2 livingseasons:rune_mill",
				"tp @p 0.5 " + Y + " 0.0 0 35", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(120);
			if ("photo".equals(System.getenv("LS_PART"))) {
				photo(context, server);
				return;
			}
			if (!"looks".equals(System.getenv("LS_PART"))) {
				yields(server);
				noProfit(server);
				work(context, server);
				farm(context, server);
				trade(server);
				together(context, server);
				System.out.println("[LivingSeasonsTest] rune mill: all passed");
			}
			if (!"acts".equals(System.getenv("LS_PART"))) {
				looks(context, server);
			}
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	// --- What comes out ---

	private static void yields(TestServerContext server) {
		on(server, p -> {
			gives(p, "coarse iron", new ItemStack(Items.IRON_CHESTPLATE), 0, "iron_ingot 4");
			gives(p, "fine iron", new ItemStack(Items.IRON_CHESTPLATE), 1, "iron_ingot 6");
			gives(p, "flawless iron", new ItemStack(Items.IRON_CHESTPLATE), 2, "iron_ingot 8");
			gives(p, "coarse gold boots", new ItemStack(Items.GOLDEN_BOOTS), 0, "gold_ingot 2");
			gives(p, "copper helmet", new ItemStack(Items.COPPER_HELMET), 0, "copper_ingot 2, copper_nugget 4");
			gives(p, "leather", new ItemStack(Items.LEATHER_LEGGINGS), 0, "leather 3");
			gives(p, "chainmail", new ItemStack(Items.CHAINMAIL_CHESTPLATE), 0, "iron_ingot 2");
			gives(p, "turtle", new ItemStack(Items.TURTLE_HELMET), 2, "turtle_scute 5");
			gives(p, "netherite", new ItemStack(Items.NETHERITE_LEGGINGS), 2, "diamond 7, netherite_scrap 4");
			ItemStack worn = new ItemStack(Items.IRON_CHESTPLATE);
			worn.setDamageValue(worn.getMaxDamage() * 3 / 4);
			gives(p, "a quarter left", worn, 2, "iron_ingot 2");
			worn.setDamageValue(worn.getMaxDamage() - 1);
			check(Salvage.of(worn, Salvage.Rules.current(), RuneConfig.INSTANCE.mill.get(0)).isEmpty(), "Nearly broken armor gives nothing");
			for (Item no : new Item[]{Items.IRON_SWORD, Items.IRON_HORSE_ARMOR, Items.WOLF_ARMOR, Items.SHIELD, Items.CARVED_PUMPKIN, Items.ELYTRA, Items.IRON_INGOT}) {
				check(!Salvage.fits(new ItemStack(no)), no + " is no armor for the mill");
			}

			// Protection V took 1 + 2 + 3 + 4 + 5 runes, VI one greater rune, VII two and VIII three.
			ItemStack carved = carved(p, Items.DIAMOND_HELMET, "protection", 5);
			gives(p, "protection V, coarse", carved, 0, "diamond 2, rune 5, rune_dust 1");
			gives(p, "protection V, flawless", carved, 2, "diamond 5, rune 10, rune_dust 2");
			gives(p, "protection VIII", carved(p, Items.DIAMOND_HELMET, "protection", 8), 1, "diamond 3, greater_rune 3, rune 7, rune_dust 2");
			ItemStack cursed = carved(p, Items.DIAMOND_HELMET, "binding_curse", 1);
			gives(p, "a curse", cursed, 2, "diamond 5");
			// What a season boss gave never comes back, whatever else is on the piece.
			ItemStack legendary = carved(p, Items.DIAMOND_HELMET, "protection", 5);
			EnchantmentHelper.updateEnchantments(legendary, e -> e.set(p.registryAccess().getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, LivingSeasons.id("second_spring"))), 3));
			check(Salvage.legendary(legendary) && !Salvage.legendary(carved), "The mill must know a legendary rune");
			gives(p, "a legendary rune", legendary, 2, "diamond 5, rune 10, rune_dust 2");
			ItemStack bright = FireOpal.set(new ItemStack(Items.DIAMOND_BOOTS));
			bright.setDamageValue(bright.getMaxDamage() - 1);
			gives(p, "a fire opal", bright, 0, "fire_opal 1");

			ItemStack dragon = new ItemStack(Items.NETHERITE_CHESTPLATE);
			for (int i = 0; i < 3; i++) {
				DragonArmor.apply(dragon, Work.SCALES, null);
			}
			DragonArmor.apply(dragon, Work.WINGS, null);
			DragonArmor.apply(dragon, Work.SHARDS, null);
			gives(p, "scales and wings", dragon, 1, "diamond 6, dragon_scale 7, dragon_shard 3, dragon_wings 1, netherite_scrap 3");
			for (DragonKind kind : DragonKind.values()) {
				DragonArmor.apply(dragon, Work.ELEMENT, kind);
			}
			DragonArmor.apply(dragon, Work.ELDER, null);
			var all = Salvage.of(dragon, Salvage.Rules.current(), RuneConfig.INSTANCE.mill.get(2));
			check(all.stream().anyMatch(s -> s.is(DragonArmor.ELDER_SCALE) && s.getCount() == 11), "Elder armor gives 11 of its 16 scales, not " + all);
			for (DragonKind kind : DragonKind.values()) {
				check(all.stream().anyMatch(s -> s.is(DragonArmor.SCALES.get(kind))), "No scales of " + kind);
			}
			return 0;
		});
	}

	private static void gives(ServerPlayer p, String what, ItemStack gear, int grind, String expected) {
		TreeMap<String, Integer> made = new TreeMap<>();
		Salvage.of(gear, Salvage.Rules.current(), RuneConfig.INSTANCE.mill.get(grind)).forEach(s -> made.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getCount(), Integer::sum));
		String got = String.join(", ", made.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList());
		check(got.equals(expected), what + " gives " + got + ", not " + expected);
	}

	/** Whatever is carved to whatever step, the mill gives back less than it took, dust counted as the part of a rune it is. Legendary runes give nothing. */
	private static void noProfit(TestServerContext server) {
		on(server, p -> {
			var cfg = RuneConfig.INSTANCE;
			for (Holder<Enchantment> rune : Runes.choices(p.registryAccess(), new ItemStack(Items.NETHERITE_BOOTS))) {
				for (int level = 1; level <= Runes.top(rune); level++) {
					double[] took = new double[2];
					for (int l = 1; l <= level; l++) {
						var step = cfg.steps.get(Runes.step(rune, l) - 1);
						took[step.greater() ? 1 : 0] += step.runes();
					}
					ItemStack gear = new ItemStack(Items.NETHERITE_BOOTS);
					int to = level;
					EnchantmentHelper.updateEnchantments(gear, e -> e.set(rune, to));
					double[] gave = new double[2];
					for (ItemStack s : Salvage.of(gear, Salvage.Rules.current(), cfg.mill.get(2))) {
						gave[0] += s.is(Carving.SIMPLE) ? s.getCount() : s.is(Carving.DUST) ? s.getCount() / (double) cfg.dustPerRune : 0;
						gave[1] += s.is(Carving.GREATER) ? s.getCount() : s.is(Carving.GREATER_DUST) ? s.getCount() / (double) cfg.dustPerRune : 0;
					}
					for (int i = 0; i < 2; i++) {
						check(took[i] == 0 || Runes.isLegendary(rune) ? gave[i] == 0 : gave[i] < took[i] * 0.8 && gave[i] > 0, rune.getRegisteredName() + " " + level + " took " + took[i] + " and gave " + gave[i]);
					}
				}
			}
			return 0;
		});
	}

	// --- The work ---

	private static void work(ClientGameTestContext context, TestServerContext server) {
		clear(server);
		on(server, p -> {
			p.getInventory().setItem(0, carved(p, Items.DIAMOND_CHESTPLATE, "protection", 3));
			return 0;
		});
		context.waitTicks(5);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof MillScreen), "The mill must open its book");
		click(context, 320, 197);
		check(count(server, Items.DIAMOND_CHESTPLATE) == 1, "One click must not be enough");
		click(context, 320, 197);
		check(count(server, Items.DIAMOND_CHESTPLATE) == 0 && count(server, Items.DIAMOND) == 4 && count(server, Carving.SIMPLE) == 2, "The coarse grind gives 4 diamonds and 2 runes");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));

		// The finer grinds are paid for, and nothing happens without.
		context.waitTicks(30);
		clear(server);
		on(server, p -> {
			p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_CHESTPLATE));
			return 0;
		});
		grind(context, 0, 1, Items.DIAMOND_CHESTPLATE);
		check(count(server, Items.DIAMOND_CHESTPLATE) == 1, "The fine grind takes amethyst");
		on(server, p -> p.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 5)));
		grind(context, 0, 1, Items.IRON_CHESTPLATE);
		check(count(server, Items.DIAMOND_CHESTPLATE) == 1, "A late click must not take something else");
		grind(context, 0, 1, Items.DIAMOND_CHESTPLATE);
		check(count(server, Items.DIAMOND) == 6 && count(server, Items.AMETHYST_SHARD) == 1, "The fine grind takes 4 amethyst and gives 6 diamonds");

		// Not what is worn, and with all plain pieces only those.
		context.waitTicks(30);
		clear(server);
		on(server, p -> {
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			for (int i = 0; i < 6; i++) {
				ItemStack worn = new ItemStack(Items.IRON_BOOTS);
				worn.setDamageValue(i * 10);
				p.getInventory().setItem(9 + i, worn);
			}
			p.getInventory().setItem(0, carved(p, Items.IRON_CHESTPLATE, "thorns", 1));
			ItemStack named = new ItemStack(Items.IRON_LEGGINGS);
			named.set(DataComponents.CUSTOM_NAME, Component.literal("Old Friend"));
			p.getInventory().setItem(1, named);
			p.getInventory().setItem(2, new ItemStack(Items.IRON_SWORD));
			return 0;
		});
		grind(context, 39, 0, Items.IRON_HELMET);
		check(on(server, p -> p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)), "What is worn stays on");
		context.runOnClient(mc -> ClientPlayNetworking.send(new MillPayloads.Mill(MILL, MillPayloads.ALL_PLAIN, 0, 0)));
		context.waitTicks(5);
		check(count(server, Items.IRON_BOOTS) == 0 && count(server, Items.IRON_CHESTPLATE) == 1 && count(server, Items.IRON_LEGGINGS) == 1 && count(server, Items.IRON_SWORD) == 1
			&& on(server, p -> p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)), "All plain armor means only that");
		check(count(server, Items.IRON_INGOT) > 0, "Six pairs of boots give iron");

		// From too far away.
		server.runCommand("tp @p 9.5 " + Y + " -9.5");
		context.waitTicks(5);
		grind(context, 0, 0, Items.IRON_CHESTPLATE);
		check(count(server, Items.IRON_CHESTPLATE) == 1, "The mill has to be close");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		on(server, p -> {
			p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
			var drops = net.minecraft.world.level.block.Block.getDrops(RuneMill.BLOCK.defaultBlockState(), p.level(), MILL, null, p, new ItemStack(Items.IRON_PICKAXE));
			check(drops.size() == 1 && drops.getFirst().is(RuneMill.BLOCK.asItem()), "The mill drops " + drops);
			return 0;
		});
		context.waitTicks(5);
	}

	// --- Farms ---

	/** A zombie of a farm drops its enchanted armor as ever, but only one that a player fought leaves runes in it. */
	private static void farm(ClientGameTestContext context, TestServerContext server) {
		for (int danger : new int[]{0, -1}) {
			for (boolean pickedUp : new boolean[]{false, true}) {
				ItemStack found = ItemStack.EMPTY;
				// The game wears dropped armor down by chance, and about one piece in sixty so far that nothing drops.
				for (int tries = 0; tries < 4 && found.isEmpty(); tries++) {
					server.runCommand("kill @e[type=item]");
					server.runCommand("summon zombie 4.5 " + Y + " 4.5 {NoAI:1b,Silent:1b}");
					context.waitTicks(5);
					found = on(server, p -> {
						var box = p.getBoundingBox().inflate(12);
						Zombie zombie = p.level().getEntitiesOfClass(Zombie.class, box, Zombie::isAlive).getFirst();
						zombie.setItemSlot(EquipmentSlot.CHEST, carved(p, Items.IRON_CHESTPLATE, "protection", 4));
						if (pickedUp) {
							zombie.setGuaranteedDrop(EquipmentSlot.CHEST);
						} else {
							zombie.setDropChance(EquipmentSlot.CHEST, 1);
						}
						Fights.setFought(zombie, danger);
						zombie.setHealth(1);
						zombie.setInvulnerableTime(0);
						zombie.hurtServer(p.level(), p.damageSources().playerAttack(p), 50);
						return p.level().getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(Items.IRON_CHESTPLATE)).stream().map(e -> e.getItem().copy()).findFirst().orElse(ItemStack.EMPTY);
					});
				}
				ItemStack drop = found;
				String what = "Armor from a zombie with danger " + danger + (pickedUp ? " that had picked it up" : "");
				check(!drop.isEmpty() && drop.isEnchanted(), what + " must drop with its enchantments");
				on(server, p -> {
					drop.setDamageValue(0);
					RuneConfig.Grind best = RuneConfig.INSTANCE.mill.get(2);
					int runes = runes(Salvage.of(drop, Salvage.Rules.current(), best));
					boolean farmed = danger < 0 && !pickedUp;
					check(runes == (farmed ? 0 : 7), what + " gave " + runes + " runes");
					check(Salvage.of(drop, Salvage.Rules.current(), best).stream().anyMatch(s -> s.is(Items.IRON_INGOT) && s.getCount() == 8), what + " must give its iron");
					if (farmed) {
						// What a player adds counts: the fifth step took 5 runes, and Unbreaking I took one.
						EnchantmentHelper.updateEnchantments(drop, e -> {
							e.set(rune(p, "protection"), 5);
							e.set(rune(p, "unbreaking"), 1);
						});
						runes = runes(Salvage.of(drop, Salvage.Rules.current(), best));
						check(runes == 3, "Carved on top of it, 3 runes must come back, not " + runes);
					}
					return 0;
				});
			}
		}
		server.runCommand("kill @e[type=item]");
	}

	/** An armorer's enchanted armor gives no runes, not even by way of an anvil, and what a player carves later counts again. */
	private static void trade(TestServerContext server) {
		on(server, p -> {
			RuneConfig.Grind best = RuneConfig.INSTANCE.mill.get(2);
			ItemStack sold = new MerchantOffer(new ItemCost(Items.EMERALD, 20), carved(p, Items.DIAMOND_CHESTPLATE, "protection", 4), 3, 1, 0).assemble();
			check(runes(Salvage.of(sold, Salvage.Rules.current(), best)) == 0, "Bought armor must give no runes");
			check(Salvage.of(sold, Salvage.Rules.current(), best).stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 8), "Bought armor must give its diamonds");
			check(!new MerchantOffer(new ItemCost(Items.EMERALD, 20), new ItemStack(Items.IRON_CHESTPLATE), 3, 1, 0).assemble().has(Salvage.FARMED), "Plain armor stays plain");

			AnvilMenu anvil = new AnvilMenu(0, p.getInventory(), ContainerLevelAccess.NULL);
			for (boolean turned : new boolean[]{false, true}) {
				ItemStack own = carved(p, Items.DIAMOND_CHESTPLATE, "unbreaking", 3);
				anvil.getSlot(0).set(turned ? sold.copy() : own);
				anvil.getSlot(1).set(turned ? own : sold.copy());
				ItemStack joined = anvil.getSlot(2).getItem();
				check(joined.isEnchanted() && EnchantmentHelper.getEnchantmentsForCrafting(joined).getLevel(rune(p, "protection")) == 4, "The anvil must join them, not " + joined);
				int runes = runes(Salvage.of(joined, Salvage.Rules.current(), best));
				check(runes == 4, "Only the 6 runes of Unbreaking III count after the anvil, which gives 4 and not " + runes);
			}
			anvil.getSlot(0).set(ItemStack.EMPTY);
			anvil.getSlot(1).set(ItemStack.EMPTY);

			EnchantmentHelper.updateEnchantments(sold, e -> e.set(rune(p, "protection"), 0));
			Salvage.settle(sold);
			check(!sold.has(Salvage.FARMED), "What was scraped off is forgotten");
			return 0;
		});
	}

	// --- Several players ---

	/** Two others at the same mill in the same tick: each gets their own, and nobody grinds from afar. */
	private static void together(ClientGameTestContext context, TestServerContext server) {
		clear(server);
		Bot[] bots = server.computeOnServer(s -> new Bot[]{Bot.join(s, "Anna"), Bot.join(s, "Ben"), Bot.join(s, "Cara")});
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				bot.player().teleportTo(s.overworld(), bot == bots[2] ? 9.5 : 1.5, Y, bot == bots[2] ? -9.5 : 1, Set.of(), 0, 0, true);
				bot.player().setGameMode(GameType.SURVIVAL);
				bot.player().getInventory().clearContent();
				bot.player().getInventory().setItem(0, carved(bot.player(), Items.DIAMOND_HELMET, "protection", 5));
			}
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			for (int twice = 0; twice < 2; twice++) {
				for (Bot bot : bots) {
					bot.player().connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new MillPayloads.Mill(MILL, 0, 0, Item.getId(Items.DIAMOND_HELMET))));
				}
			}
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				var inventory = bot.player().getInventory();
				boolean far = bot == bots[2];
				check(inventory.countItem(Items.DIAMOND_HELMET) == (far ? 1 : 0) && inventory.countItem(Items.DIAMOND) == (far ? 0 : 2) && inventory.countItem(Carving.SIMPLE) == (far ? 0 : 5),
					bot.name + " has " + inventory.countItem(Items.DIAMOND_HELMET) + " helmets, " + inventory.countItem(Items.DIAMOND) + " diamonds and " + inventory.countItem(Carving.SIMPLE) + " runes");
				bot.leave();
			}
		});
		check(count(server, Items.DIAMOND) == 0, "Nothing may go to somebody else");
	}

	private static int runes(List<ItemStack> made) {
		return made.stream().filter(s -> s.is(Carving.SIMPLE) || s.is(Carving.GREATER)).mapToInt(ItemStack::getCount).sum();
	}

	// --- Pictures ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(100);
		clear(server);
		server.runCommand("tp @p 1.6 " + Y + " 0.7 38 38");
		context.waitTicks(20);
		tidy(context);
		context.takeScreenshot("mill_block");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		on(server, p -> {
			ItemStack chest = carved(p, Items.NETHERITE_CHESTPLATE, "protection", 8);
			EnchantmentHelper.updateEnchantments(chest, e -> {
				e.set(rune(p, "unbreaking"), 4);
				e.set(rune(p, "thorns"), 3);
				e.set(rune(p, "mending"), 1);
			});
			chest.setDamageValue(chest.getMaxDamage() / 8);
			p.getInventory().setItem(0, chest);
			ItemStack helmet = carved(p, Items.DIAMOND_HELMET, "protection", 4);
			helmet.setDamageValue(200);
			p.getInventory().setItem(1, helmet);
			ItemStack dragon = carved(p, Items.NETHERITE_CHESTPLATE, "protection", 10);
			EnchantmentHelper.updateEnchantments(dragon, e -> {
				for (String s : new String[]{"fire_protection", "blast_protection", "projectile_protection", "unbreaking", "mending"}) {
					e.set(rune(p, s), Runes.top(rune(p, s)));
				}
			});
			for (int i = 0; i < 3; i++) {
				DragonArmor.apply(dragon, Work.SCALES, null);
			}
			DragonArmor.apply(dragon, Work.WINGS, null);
			for (DragonKind kind : DragonKind.values()) {
				DragonArmor.apply(dragon, Work.ELEMENT, kind);
			}
			DragonArmor.apply(dragon, Work.ELDER, null);
			p.getInventory().setItem(2, dragon);
			ItemStack farmed = carved(p, Items.IRON_CHESTPLATE, "protection", 3);
			farmed.set(Salvage.FARMED, EnchantmentHelper.getEnchantmentsForCrafting(farmed));
			farmed.setDamageValue(60);
			p.getInventory().setItem(3, farmed);
			Item[] plain = {Items.IRON_HELMET, Items.GOLDEN_BOOTS, Items.CHAINMAIL_LEGGINGS, Items.LEATHER_CHESTPLATE, Items.COPPER_HELMET, Items.IRON_BOOTS, Items.GOLDEN_HELMET, Items.IRON_LEGGINGS};
			for (int i = 0; i < plain.length; i++) {
				ItemStack s = new ItemStack(plain[i]);
				s.setDamageValue(s.getMaxDamage() * (i + 1) / 10);
				p.getInventory().setItem(9 + i, s);
			}
			p.getInventory().setItem(20, new ItemStack(Items.AMETHYST_SHARD, 23));
			p.getInventory().setItem(21, new ItemStack(DragonArmor.glue(), 3));
			return 0;
		});
		context.getInput().resizeWindow(1720, 968);
		context.runOnClient(mc -> mc.options.guiScale().set(4));
		context.waitTicks(10);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		click(context, 172, 195);
		hover(context, 172, 215);
		tidy(context);
		context.takeScreenshot("mill_carved");
		click(context, 218, 195);
		tidy(context);
		context.takeScreenshot("mill_flawless_hint");
		click(context, 82, 51);
		hover(context, 172, 215);
		context.takeScreenshot("mill_elder");
		click(context, 126, 195);
		click(context, 28, 78);
		hover(context, 172, 215);
		context.takeScreenshot("mill_farmed");
		hover(context, 50, 193);
		context.takeScreenshot("mill_all");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** The mill in a workshop, and what the picture of its recipe is made from. */
	private static void photo(ClientGameTestContext context, TestServerContext server) {
		clear(server);
		int f = Y - 1;
		for (String c : new String[]{
			"fill -5 " + f + " -4 5 " + f + " 6 spruce_planks", "fill -1 " + f + " 0 1 " + f + " 4 polished_andesite",
			"fill -5 " + Y + " 6 5 " + (Y + 4) + " 6 stone_bricks", "fill -5 " + Y + " -4 -5 " + (Y + 4) + " 6 stone_bricks", "fill 5 " + Y + " -4 5 " + (Y + 4) + " 6 stone_bricks",
			"fill -5 " + Y + " 6 -5 " + (Y + 4) + " 6 stripped_spruce_log", "fill 5 " + Y + " 6 5 " + (Y + 4) + " 6 stripped_spruce_log",
			"fill -5 " + (Y + 4) + " 5 5 " + (Y + 4) + " 5 stripped_spruce_log[axis=x]", "fill -1 " + (Y + 1) + " 6 1 " + (Y + 2) + " 6 light_blue_stained_glass_pane",
			"setblock 0 " + Y + " 2 livingseasons:rune_mill[facing=north]", "setblock -3 " + Y + " 5 barrel[facing=up]", "setblock -4 " + Y + " 5 barrel[facing=north]", "setblock -4 " + (Y + 1) + " 5 lantern",
			"setblock 3 " + Y + " 5 anvil[facing=west]", "setblock 4 " + Y + " 5 bookshelf", "setblock 4 " + (Y + 1) + " 5 bookshelf", "setblock 4 " + Y + " 4 enchanting_table",
			"setblock -2 " + (Y + 3) + " 5 lantern[hanging=true]", "setblock 2 " + (Y + 3) + " 5 lantern[hanging=true]", "setblock 4 " + (Y + 2) + " 5 amethyst_cluster[facing=up]",
			"summon armor_stand -2.2 " + Y + " 4.3 {Rotation:[155f,0f],ShowArms:1b,equipment:{head:{id:\"minecraft:iron_helmet\"},chest:{id:\"minecraft:iron_chestplate\"},legs:{id:\"minecraft:iron_leggings\"},feet:{id:\"minecraft:iron_boots\"}}}",
			"summon armor_stand 2.2 " + Y + " 4.3 {Rotation:[205f,0f],ShowArms:1b,equipment:{head:{id:\"minecraft:netherite_helmet\"},chest:{id:\"minecraft:netherite_chestplate\"},legs:{id:\"minecraft:diamond_leggings\"},feet:{id:\"minecraft:diamond_boots\"}}}",
			"tp @p 1.7 " + Y + " 0.5 31 24"}) {
			server.runCommand(c);
		}
		context.getInput().resizeWindow(1720, 968);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(4);
			mc.gui.hud.toggle();
		});
		context.waitTicks(60);
		TestCompat.clearToasts(context);
		context.takeScreenshot("mill_photo");
		context.runOnClient(mc -> mc.gui.hud.toggle());
		on(server, p -> {
			p.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT));
			p.getInventory().setItem(10, new ItemStack(Items.GRINDSTONE));
			p.getInventory().setItem(11, new ItemStack(Items.STONE_BRICKS));
			p.getInventory().setItem(12, new ItemStack(Carving.DUST));
			p.getInventory().setItem(13, new ItemStack(RuneMill.BLOCK));
			return 0;
		});
		context.waitTicks(5);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		context.waitTicks(10);
		context.getInput().setCursorPos(5, 5);
		context.waitTicks(3);
		TestCompat.clearToasts(context);
		context.takeScreenshot("mill_icons");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	// --- Helpers ---

	private static void clear(TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			return 0;
		});
	}

	private static int count(TestServerContext server, Item item) {
		return on(server, p -> p.getInventory().countItem(item));
	}

	private static void grind(ClientGameTestContext context, int slot, int grind, Item item) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new MillPayloads.Mill(MILL, slot, grind, Item.getId(item))));
		context.waitTicks(4);
	}

	private static void tidy(ClientGameTestContext context) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
	}

	private static Holder<Enchantment> rune(ServerPlayer p, String name) {
		return p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(name)));
	}

	private static ItemStack carved(ServerPlayer p, Item item, String name, int level) {
		ItemStack stack = new ItemStack(item);
		EnchantmentHelper.updateEnchantments(stack, e -> e.set(rune(p, name), level));
		return stack;
	}

	/** Points at a spot of the drawn screen. */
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

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
