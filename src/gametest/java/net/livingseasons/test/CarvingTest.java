package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.CarvingPayloads;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneItem;
import net.livingseasons.carving.Runes;
import net.livingseasons.client.carving.CarvingScreen;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.function.Function;

/**
 * Rune carving in a real world: the book of the rune table, what a step takes, what stops it, that no other way leads
 * around it, and where runes are found.
 */
public class CarvingTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos TABLE = new BlockPos(0, Y, 2);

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
				"season set summer", "difficulty normal", "fill -10 " + (Y - 1) + " -10 10 " + (Y - 1) + " 10 smooth_stone", "setblock 0 " + Y + " 2 enchanting_table",
				"tp @p 0.5 " + Y + " 0.0 0 35", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(120);
			rules(server);
			opal(server);
			carving(context, server);
			severalSteps(context, server);
			noWayAround(server);
			together(context, server);
			extras(context, server);
			finds(server);
			fights(context, server);
			books(server);
			pictures(context, server);
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	private static void rules(TestServerContext server) {
		String wrong = on(server, p -> {
			StringBuilder out = new StringBuilder();
			for (Object[] c : new Object[][]{{Items.LEATHER_BOOTS, 2}, {Items.WOODEN_SWORD, 2}, {Items.STONE_PICKAXE, 2}, {Items.IRON_SWORD, 3}, {Items.COPPER_AXE, 3}, {Items.GOLDEN_HELMET, 4},
				{Items.DIAMOND_CHESTPLATE, 5}, {Items.NETHERITE_SWORD, 7}, {Items.BOW, 5}, {Items.TRIDENT, 5}, {Items.MACE, 5}, {Items.ELYTRA, 5}, {Items.FISHING_ROD, 5}}) {
				int n = Runes.slots(new ItemStack((Item) c[0]), SkillData.EMPTY);
				if (n != (int) c[1]) {
					out.append(c[0]).append(" holds ").append(n).append('\n');
				}
			}
			for (Object[] c : new Object[][]{{"sharpness", 20}, {"protection", 10}, {"efficiency", 10}, {"fortune", 5}, {"mending", 1}, {"feather_falling", 4}}) {
				if (Runes.top(rune(p, (String) c[0])) != (int) c[1]) {
					out.append(c[0]).append(" goes to ").append(Runes.top(rune(p, (String) c[0]))).append('\n');
				}
			}
			if (Runes.step(rune(p, "mending"), 1) != 5 || Runes.step(rune(p, "sharpness"), 13) != 13 || Runes.step(rune(p, "looting"), 3) != 3) {
				out.append("steps\n");
			}
			for (RuneConfig.Step s : RuneConfig.INSTANCE.steps.subList(0, Runes.HIGHEST)) { // the rest are for legendary runes, which take what their boss leaves
				if (s.item() == Items.AIR) {
					out.append("no material ").append(s.material()).append('\n');
				}
			}
			return out.toString();
		});
		check(wrong.isEmpty(), wrong);
	}

	/** A fire opal at a smithing table: no template, everything kept, one more rune, and never two in one piece. */
	private static void opal(TestServerContext server) {
		on(server, p -> {
			ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
			sword.setDamageValue(7);
			sword.enchant(rune(p, "sharpness"), 3);
			var menu = new net.minecraft.world.inventory.SmithingMenu(1, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(p.level(), p.blockPosition()));
			menu.getSlot(1).set(sword);
			menu.getSlot(2).set(new ItemStack(FireOpal.OPAL, 2));
			ItemStack out = menu.getSlot(3).getItem().copy();
			check(FireOpal.isSet(out) && out.getDamageValue() == 7 && EnchantmentHelper.getEnchantmentsForCrafting(out).getLevel(rune(p, "sharpness")) == 3, "The sword must keep what it had, got " + out);
			check(Runes.slots(out, SkillData.EMPTY) == 6, "Room for six runes, not " + Runes.slots(out, SkillData.EMPTY));
			menu.getSlot(1).set(out);
			check(menu.getSlot(3).getItem().isEmpty(), "One opal for each piece");
			for (Item plain : new Item[]{Items.STICK, Items.DIAMOND}) {
				menu.getSlot(1).set(new ItemStack(plain));
				check(menu.getSlot(3).getItem().isEmpty(), "Only gear takes an opal");
			}
			menu.getSlot(1).set(ItemStack.EMPTY);
			menu.getSlot(2).set(ItemStack.EMPTY);
			ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE), iron = new ItemStack(Items.IRON_PICKAXE);
			check(pick.isCorrectToolForDrops(FireOpal.ORE.defaultBlockState()) && !iron.isCorrectToolForDrops(FireOpal.ORE.defaultBlockState()), "Takes a diamond pickaxe");
			var drops = net.minecraft.world.level.block.Block.getDrops(FireOpal.ORE.defaultBlockState(), p.level(), p.blockPosition(), null, p, pick);
			check(drops.size() == 1 && drops.getFirst().is(FireOpal.OPAL), "The ore drops " + drops);
			return 0;
		});
	}

	private static void carving(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			p.getInventory().clearContent();
			p.setExperienceLevels(30);
			p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
			return p.addItem(Carving.stack(rune(p, "sharpness"), false, 1));
		});
		context.waitTicks(5);
		// A real click on the table, and one on the button. Without the iron nothing may happen.
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof CarvingScreen), "The enchanting table must open the book of runes");
		// Whoever never carved anything is told how it works first.
		tidy(context);
		context.takeScreenshot("carving_explained");
		click(context, 285, 197);
		context.takeScreenshot("carving_understood");
		click(context, 285, 197);
		check(level(server, 0, "sharpness") == 0, "Without iron no rune can be carved");
		server.runCommand("give @p iron_ingot 20");
		context.waitTicks(5);
		tidy(context);
		context.takeScreenshot("carving_first");
		click(context, 285, 197);
		context.waitTicks(10);
		check(level(server, 0, "sharpness") == 1, "The rune must be carved");
		check(on(server, p -> p.getInventory().countItem(Items.IRON_INGOT)) == 16 && on(server, p -> p.experienceLevel) == 28
			&& on(server, p -> p.getInventory().countItem(Carving.SIMPLE)) == 0, "A step must take a rune, 4 iron and 2 levels");
		check(on(server, p -> Skills.data(p).xp(Skill.ENCHANTING)) > 0, "Carving must give XP");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));

		// The second step needs level 5, and dust stands in for runes.
		server.runCommand("give @p livingseasons:rune_dust 6");
		on(server, p -> level(p, 1));
		carve(context, 0, "sharpness", 1, false);
		check(level(server, 0, "sharpness") == 1, "Step II needs Enchanting level 5");
		on(server, p -> level(p, 5));
		carve(context, 0, "sharpness", 1, false);
		check(level(server, 0, "sharpness") == 2 && on(server, p -> p.getInventory().countItem(Carving.DUST)) == 0, "Dust must stand in for two runes");
		// A click that comes late, for a level it no longer has.
		server.runCommand("give @p iron_ingot 64");
		server.runCommand("give @p livingseasons:rune_dust 64");
		carve(context, 0, "sharpness", 1, false);
		check(level(server, 0, "sharpness") == 2, "A late click must do nothing");
		for (String s : new String[]{"knockback", "unbreaking", "looting"}) {
			carve(context, 0, s, 0, false);
		}
		check(level(server, 0, "knockback") == 0, "Knockback is worth step III, which needs level 12");
		on(server, p -> level(p, 40));
		server.runCommand("give @p gold_ingot 64");
		server.runCommand("give @p livingseasons:rune_dust 64");
		carve(context, 0, "knockback", 0, false);
		check(level(server, 0, "unbreaking") == 1 && level(server, 0, "looting") == 1 && level(server, 0, "knockback") == 0, "Iron holds three runes");
		carve(context, 0, "looting", 1, true);
		carve(context, 0, "knockback", 0, false);
		check(level(server, 0, "looting") == 0 && level(server, 0, "knockback") == 1, "Scraping must make room");

		// All the way up, in creative without paying.
		server.runCommand("gamemode creative @p");
		for (int i = 2; i < 21; i++) {
			carve(context, 0, "sharpness", i, false);
		}
		check(level(server, 0, "sharpness") == 20, "Sharpness must go up to XX and no further, not " + level(server, 0, "sharpness"));
		server.runCommand("gamemode survival @p");

		// Dust is not enough for the first rune of a mace.
		on(server, p -> {
			p.getInventory().setItem(1, new ItemStack(Items.MACE));
			p.getInventory().add(new ItemStack(Carving.DUST, 30));
			p.setExperienceLevels(60);
			return p.getInventory().add(new ItemStack(Items.IRON_INGOT, 64));
		});
		carve(context, 1, "density", 0, false);
		check(level(server, 1, "density") == 0, "The first Density rune must be a real one");
		on(server, p -> p.getInventory().add(Carving.stack(rune(p, "density"), false, 1)));
		carve(context, 1, "density", 0, false);
		carve(context, 1, "density", 1, false);
		check(level(server, 1, "density") == 2, "After the first rune, dust must do for Density");

		// The high steps ask for prestige.
		on(server, p -> {
			p.getInventory().setItem(1, enchanted(p, Items.NETHERITE_SWORD, "sharpness", 10));
			p.getInventory().add(Carving.stack(rune(p, "sharpness"), true, 20));
			p.getInventory().add(new ItemStack(Items.IRON_BLOCK, 64));
			p.setExperienceLevels(60);
			return level(p, 100);
		});
		carve(context, 1, "sharpness", 10, false);
		check(level(server, 1, "sharpness") == 10, "Step XI needs a prestige");
		server.runCommand("skills set @p enchanting 1 1");
		carve(context, 1, "sharpness", 10, false);
		check(level(server, 1, "sharpness") == 11, "Prestige I opens step XI");
		check(on(server, p -> p.getInventory().countItem(Items.IRON_BLOCK)) == 40 && on(server, p -> p.getInventory().countItem(Carving.GREATER)) == 15, "Step XI takes 24 blocks and 5 greater runes");
	}

	/** Several steps in one go: all or nothing, for the same price as one by one. */
	private static void severalSteps(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
			p.getInventory().add(Carving.stack(rune(p, "sharpness"), false, 8));
			p.getInventory().add(new ItemStack(Carving.DUST, 25));
			p.getInventory().add(new ItemStack(Items.IRON_INGOT, 16));
			p.getInventory().add(new ItemStack(Items.GOLD_INGOT, 12));
			p.getInventory().add(new ItemStack(Items.IRON_BLOCK, 4));
			p.setExperienceLevels(60);
			return level(p, 40);
		});
		int xp = on(server, p -> Skills.data(p).xp(Skill.ENCHANTING));
		carveTo(context, 0, "sharpness", 0, 5);
		check(level(server, 0, "sharpness") == 0 && on(server, p -> p.getInventory().countItem(Items.IRON_INGOT)) == 16, "Without the gold blocks for V nothing may be carved or taken");
		carveTo(context, 0, "sharpness", 0, 6);
		check(level(server, 0, "sharpness") == 0, "Step VI needs Enchanting 50");
		server.runCommand("give @p gold_block 4");
		int levels = on(server, p -> Runes.bill(RuneConfig.INSTANCE.steps, 3, Skills.data(p), rune(p, "sharpness"), 0, 5, 8, 0).xp());
		carveTo(context, 0, "sharpness", 0, 5);
		check(level(server, 0, "sharpness") == 5, "Five steps must be carved in one go, not " + level(server, 0, "sharpness"));
		// 15 runes: 8 are there, and 3 dust stand in for each of the other 7.
		String left = on(server, p -> p.getInventory().countItem(Carving.SIMPLE) + " " + p.getInventory().countItem(Carving.DUST) + " " + p.getInventory().countItem(Items.IRON_INGOT) + " "
			+ p.getInventory().countItem(Items.GOLD_INGOT) + " " + p.getInventory().countItem(Items.IRON_BLOCK) + " " + p.getInventory().countItem(Items.GOLD_BLOCK) + " " + p.experienceLevel);
		check(left.equals("0 4 0 0 0 0 " + (60 - levels)), "The five steps must take all but 4 dust, not leave " + left);
		check(on(server, p -> Skills.data(p).xp(Skill.ENCHANTING)) - xp >= 900, "Every step must give its XP");
		carveTo(context, 0, "sharpness", 5, 3);
		check(level(server, 0, "sharpness") == 5, "A rune can't go down");
	}

	/** Anvils and books lead nowhere, and nothing that was enchanted before is lost. */
	private static void noWayAround(TestServerContext server) {
		String wrong = on(server, p -> {
			StringBuilder out = new StringBuilder();
			ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
			EnchantmentHelper.updateEnchantments(book, e -> e.set(rune(p, "sharpness"), 5));
			if (!anvil(p, new ItemStack(Items.DIAMOND_SWORD), book).isEmpty()) {
				out.append("a book went onto a sword\n");
			}
			ItemStack two = anvil(p, enchanted(p, Items.DIAMOND_SWORD, "sharpness", 4), enchanted(p, Items.DIAMOND_SWORD, "sharpness", 4));
			if (at(p, two, "sharpness") != 4) {
				out.append("two swords with IV gave ").append(at(p, two, "sharpness")).append('\n');
			}
			ItemStack high = anvil(p, enchanted(p, Items.DIAMOND_SWORD, "sharpness", 15), enchanted(p, Items.DIAMOND_SWORD, "looting", 1));
			if (at(p, high, "sharpness") != 15 || at(p, high, "looting") != 1) {
				out.append("a sword with XV became ").append(at(p, high, "sharpness")).append('\n');
			}
			// The first repair costs as much as the twentieth, and even the best gear is never too expensive.
			ItemStack worn = enchanted(p, Items.IRON_SWORD, "sharpness", 5);
			for (int i = 0; i < 20 && !worn.isEmpty(); i++) {
				worn = anvil(p, worn, new ItemStack(Items.IRON_INGOT));
			}
			if (worn.isEmpty()) {
				out.append("a sword can't be repaired any more\n");
			}
			ItemStack second = enchanted(p, Items.NETHERITE_SWORD, "sharpness", 20);
			EnchantmentHelper.updateEnchantments(second, e -> e.set(rune(p, "looting"), 5));
			ItemStack best = anvil(p, enchanted(p, Items.NETHERITE_SWORD, "sharpness", 20), second);
			if (at(p, best, "sharpness") != 20 || at(p, best, "looting") != 5) {
				out.append("two of the best swords are too expensive\n");
			}
			p.setItemInHand(InteractionHand.MAIN_HAND, book);
			int before = p.getInventory().countItem(Carving.SIMPLE);
			net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND);
			if (p.getInventory().countItem(Carving.SIMPLE) != before + 3 || p.getInventory().countItem(Items.ENCHANTED_BOOK) != 0) {
				out.append("a book with Sharpness V must give 3 runes\n");
			}
			return out.toString();
		});
		check(wrong.isEmpty(), wrong);
	}

	private static ItemStack anvil(ServerPlayer p, ItemStack left, ItemStack right) {
		AnvilMenu menu = new AnvilMenu(0, p.getInventory(), ContainerLevelAccess.create(p.level(), p.blockPosition()));
		left.setDamageValue(100);
		menu.getSlot(0).set(left);
		menu.getSlot(1).set(right);
		menu.createResult();
		return menu.getSlot(2).getItem();
	}

	/** The kinds of protection share a piece of armor, and those of damage a sword, without anyone becoming unkillable. */
	private static void together(ClientGameTestContext context, TestServerContext server) {
		String[] kinds = {"protection", "fire_protection", "blast_protection", "projectile_protection"};
		String[] damage = {"sharpness", "smite", "bane_of_arthropods"};
		on(server, p -> {
			p.getInventory().clearContent();
			p.getInventory().setItem(0, new ItemStack(Items.NETHERITE_CHESTPLATE));
			p.getInventory().setItem(1, new ItemStack(Items.NETHERITE_SWORD));
			p.getInventory().setItem(2, enchanted(p, Items.NETHERITE_PICKAXE, "fortune", 1));
			return 0;
		});
		server.runCommand("gamemode creative @p");
		context.waitTicks(5);
		for (String s : kinds) {
			carve(context, 0, s, 0, false);
			check(level(server, 0, s) == 1, "All kinds of protection must fit on one piece, not " + s);
		}
		for (String s : damage) {
			carve(context, 1, s, 0, false);
			check(level(server, 1, s) == 1, "All kinds of damage must fit on one sword, not " + s);
		}
		carve(context, 2, "silk_touch", 0, false);
		check(level(server, 2, "silk_touch") == 0, "Silk Touch still doesn't go with Fortune");
		server.runCommand("gamemode survival @p");

		// Hits with a full set of armor: only Protection, and then all four at their top.
		var types = java.util.List.of(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO, net.minecraft.world.damagesource.DamageTypes.EXPLOSION,
			net.minecraft.world.damagesource.DamageTypes.LAVA);
		float[][] taken = new float[2][types.size()];
		for (int i = 0; i < 2; i++) {
			boolean all = i == 1;
			on(server, p -> {
				Item[] set = {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
				var slots = new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
					net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
				for (int k = 0; k < 4; k++) {
					ItemStack piece = new ItemStack(set[k]);
					EnchantmentHelper.updateEnchantments(piece, e -> {
						for (String s : kinds) {
							if (all || s.equals("protection")) {
								e.set(rune(p, s), Runes.top(rune(p, s)));
							}
						}
					});
					p.setItemSlot(slots[k], piece);
				}
				return 0;
			});
			context.waitTicks(25);
			for (int k = 0; k < types.size(); k++) {
				var type = types.get(k);
				context.waitTicks(22); // a second hit right after another does nothing
				taken[i][k] = on(server, p -> {
					p.removeAllEffects();
					Skills.set(p, SkillData.EMPTY); // hits train Toughness
					p.setHealth(p.getMaxHealth());
					p.setInvulnerableTime(0);
					float before = p.getHealth();
					p.hurtServer(p.level(), p.damageSources().source(type), 40);
					return before - p.getHealth();
				});
			}
		}
		log("A hit of 40 by a mob, an explosion and lava: " + java.util.Arrays.toString(taken[0]) + " with Protection X, " + java.util.Arrays.toString(taken[1]) + " with all four");
		check(Math.abs(taken[1][0] - taken[0][0]) < 0.05, "The other kinds must not help against a mob's blow");
		for (int k = 1; k < types.size(); k++) {
			check(taken[1][k] < taken[0][k] && taken[1][k] > taken[0][k] * 0.5f, "All kinds together must help, but stop at the game's own 80%");
		}

		// Blows with a sword: Sharpness XX alone, Smite XX alone, and all three.
		float[][] dealt = new float[3][3];
		String[] targets = {"zombie", "spider", "iron_golem"};
		for (int k = 0; k < 3; k++) {
			String target = targets[k];
			for (int i = 0; i < 3; i++) {
				int which = i;
				server.runCommand("summon " + target + " 0.5 " + Y + " 5.5 {NoAI:1b,Silent:1b,attributes:[{id:max_health,base:1000},{id:armor,base:0}],Health:1000f}");
				context.waitTicks(3);
				dealt[i][k] = on(server, p -> {
					ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
					EnchantmentHelper.updateEnchantments(sword, e -> {
						for (int n = 0; n < 3; n++) {
							if (which == 2 || n == which) {
								e.set(rune(p, damage[n]), 20);
							}
						}
					});
					p.setItemInHand(InteractionHand.MAIN_HAND, sword);
					var mob = p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(12), e -> e != p).getFirst();
					float bonus = EnchantmentHelper.modifyDamage(p.level(), sword, mob, p.damageSources().playerAttack(p), 8);
					mob.discard();
					return bonus;
				});
			}
		}
		log("Netherite sword against a zombie, a spider and a golem: " + java.util.Arrays.toString(dealt[0]) + " with Sharpness XX, " + java.util.Arrays.toString(dealt[1])
			+ " with Smite XX, " + java.util.Arrays.toString(dealt[2]) + " with all three");
		check(dealt[2][0] <= dealt[1][0] + dealt[0][0] - 8 + 0.01f, "Bane of Arthropods must not add to Smite");
		server.runCommand("clear @p");
		context.waitTicks(5);
	}

	/** Protection and Efficiency: as before up to their old limit, then something else. */
	private static void extras(ClientGameTestContext context, TestServerContext server) {
		float[] taken = new float[3];
		int[] levels = {0, 4, 10};
		double[] health = new double[3];
		for (int i = 0; i < 3; i++) {
			int n = levels[i];
			on(server, p -> {
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, n == 0 ? new ItemStack(Items.DIAMOND_CHESTPLATE) : enchanted(p, Items.DIAMOND_CHESTPLATE, "protection", n));
				return 0;
			});
			context.waitTicks(25);
			taken[i] = on(server, p -> {
				p.setHealth(p.getMaxHealth());
				p.setInvulnerableTime(0);
				float before = p.getHealth();
				p.hurtServer(p.level(), p.damageSources().source(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO), 8);
				return before - p.getHealth();
			});
			health[i] = on(server, p -> p.getAttributeValue(Attributes.MAX_HEALTH));
		}
		log("Protection 0, IV, X: damage " + java.util.Arrays.toString(taken) + ", health " + java.util.Arrays.toString(health));
		check(taken[1] < taken[0] && Math.abs(taken[2] - taken[1]) < 0.05, "Protection X must keep off as much as IV");
		check(health[1] == health[0] && health[2] == health[0] + 3, "Protection X must give 3 more health");
		on(server, p -> {
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
			p.setHealth(p.getMaxHealth());
			return 0;
		});
		double[] reach = new double[2];
		double[] speed = new double[2];
		for (int i = 0; i < 2; i++) {
			int n = i == 0 ? 5 : 10;
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, enchanted(p, Items.DIAMOND_PICKAXE, "efficiency", n));
				return 0;
			});
			context.waitTicks(5);
			reach[i] = on(server, p -> p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE));
			speed[i] = on(server, p -> p.getAttributeValue(Attributes.MINING_EFFICIENCY));
		}
		log("Efficiency V, X: reach " + java.util.Arrays.toString(reach) + ", speed " + java.util.Arrays.toString(speed));
		check(speed[0] == 26 && speed[1] == 26 && Math.abs(reach[1] - reach[0] - 2) < 0.01, "Efficiency X must be as fast as V and reach 2 blocks further");
	}

	private static void finds(TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			return 0;
		});
		int[] near = on(server, p -> chests(p, 400));
		on(server, p -> {
			p.snapTo(20000, Y, 0);
			return 0;
		});
		int[] far = on(server, p -> chests(p, 400));
		on(server, p -> {
			p.snapTo(0.5, Y, 0.0);
			return 0;
		});
		log("400 dungeon chests: " + near[0] + " runes and " + near[1] + " greater ones near the start, " + far[0] + " and " + far[1] + " far away");
		check(near[0] > 260 && near[0] < 400 && near[1] == 0, "Near the start 60% of chests hold a loose rune and one in six a book's, never a greater one");
		check(far[0] + far[1] > 500 && far[1] > far[0], "Far away most runes are greater ones");
	}

	/** Every monster beaten in a fight drops a rune here, and one from a farm never does. */
	private static void fights(ClientGameTestContext context, TestServerContext server) {
		float chance = RuneConfig.INSTANCE.monsterRuneChance;
		RuneConfig.INSTANCE.monsterRuneChance = 1;
		try {
			for (int danger : new int[]{0, -1}) {
				server.runCommand("kill @e[type=item]");
				server.runCommand("summon zombie 4.5 " + Y + " 4.5 {NoAI:1b,Silent:1b}");
				context.waitTicks(5);
				int runes = on(server, p -> {
					var box = p.getBoundingBox().inflate(12);
					var zombie = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, box).getFirst();
					net.livingseasons.danger.Fights.setFought(zombie, danger);
					zombie.setHealth(1);
					zombie.setInvulnerableTime(0);
					zombie.hurtServer(p.level(), p.damageSources().playerAttack(p), 50);
					return p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box, e -> RuneItem.rune(e.getItem()) != null).size();
				});
				check(runes == (danger < 0 ? 0 : 1), "A zombie with danger " + danger + " dropped " + runes + " runes");
			}
		} finally {
			RuneConfig.INSTANCE.monsterRuneChance = chance;
		}
		server.runCommand("kill @e[type=item]");
	}

	/** No table of treasure gives enchanted books, ominous vaults always hold a greater rune, and the mace's runes are only in trial chambers. */
	private static void books(TestServerContext server) {
		String wrong = on(server, p -> {
			StringBuilder out = new StringBuilder();
			for (String id : new String[]{"chests/stronghold_library", "chests/ancient_city", "chests/simple_dungeon", "livingseasons-test:odd/place", "chests/trial_chambers/reward", "chests/trial_chambers/reward_ominous"}) {
				LootTable table = p.level().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(id)));
				boolean chamber = id.contains("trial");
				int[] n = new int[4]; // books, runes, runes of the mace, rolls without a greater rune
				for (int i = 0; i < 300; i++) {
					boolean greater = false;
					for (ItemStack s : table.getRandomItems(new LootParams.Builder(p.level()).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(p.blockPosition()))
						.withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.CHEST))) {
						n[0] += s.is(Items.ENCHANTED_BOOK) ? 1 : 0;
						n[1] += RuneItem.rune(s) != null ? 1 : 0;
						n[2] += RuneItem.rune(s) != null && Runes.fromChambers(RuneItem.rune(s)) ? 1 : 0;
						greater |= s.is(Carving.GREATER);
					}
					n[3] += greater ? 0 : 1;
				}
				log("300 of " + id + ": " + n[0] + " books, " + n[1] + " runes, " + n[2] + " of the mace, " + n[3] + " without a greater one");
				if (n[0] > 0 || n[1] == 0 || chamber != n[2] > 0 || id.endsWith("ominous") && n[3] > 0) {
					out.append(id).append(' ');
				}
			}
			return out.toString();
		});
		check(wrong.isEmpty(), "Wrong runes in " + wrong);
	}

	private static int[] chests(ServerPlayer p, int times) {
		LootTable table = p.level().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/simple_dungeon")));
		int[] out = new int[2];
		for (int i = 0; i < times; i++) {
			for (ItemStack s : table.getRandomItems(new LootParams.Builder(p.level()).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(p.blockPosition()))
				.withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.CHEST))) {
				if (RuneItem.rune(s) != null) {
					out[s.is(Carving.GREATER) ? 1 : 0] += s.getCount();
				}
			}
		}
		return out;
	}

	private static void pictures(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY.withPassed(Skill.ENCHANTING, 4).withXp(Skill.ENCHANTING, Leveling.totalXpFor(78)).withPerk(Skill.ENCHANTING, 0, Perk.FINE_GRINDER).withPerk(Skill.ENCHANTING, 1, Perk.DEEP_CARVER));
			return 0;
		});
		server.runCommand("tp @p 1.9 " + Y + " 0.4 42 34");
		server.runCommand("clear @p");
		context.waitTicks(130); // rewards of advancements come first
		tidy(context);
		context.takeScreenshot("carving_table_block");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		context.waitTicks(5);
		on(server, p -> {
			p.getInventory().clearContent();
			ItemStack sword = enchanted(p, Items.NETHERITE_SWORD, "sharpness", 7);
			for (Object[] e : new Object[][]{{"looting", 3}, {"unbreaking", 5}, {"fire_aspect", 2}}) {
				EnchantmentHelper.updateEnchantments(sword, m -> m.set(rune(p, (String) e[0]), (int) e[1]));
			}
			p.getInventory().setItem(0, sword);
			p.getInventory().setItem(1, enchanted(p, Items.DIAMOND_PICKAXE, "efficiency", 5));
			p.getInventory().setItem(2, enchanted(p, Items.BOW, "power", 4));
			int i = 9;
			for (Item item : new Item[]{Items.TRIDENT, Items.MACE, Items.CROSSBOW, Items.DIAMOND_AXE, Items.IRON_SHOVEL, Items.FISHING_ROD, Items.SHIELD, Items.ELYTRA, Items.DIAMOND_SPEAR}) {
				p.getInventory().setItem(i++, new ItemStack(item));
			}
			for (Item item : new Item[]{Items.NETHERITE_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.IRON_BOOTS}) {
				p.getInventory().setItem(i++, new ItemStack(item));
			}
			p.getInventory().setItem(i++, Carving.stack(rune(p, "sharpness"), true, 2));
			p.getInventory().setItem(i++, Carving.stack(rune(p, "protection"), false, 6));
			p.getInventory().setItem(i++, Carving.stack(rune(p, "efficiency"), true, 1));
			p.getInventory().setItem(i++, Carving.stack(rune(p, "mending"), false, 2));
			p.getInventory().setItem(i++, new ItemStack(Carving.DUST, 24));
			p.getInventory().setItem(i++, new ItemStack(Carving.GREATER_DUST, 9));
			p.getInventory().setItem(i, new ItemStack(Items.IRON_BLOCK, 40));
			p.setExperienceLevels(34);
			p.inventoryMenu.broadcastChanges();
			return p.getInventory().getSelectedSlot();
		});
		context.waitTicks(20);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		hover(context, 200, 3);
		tidy(context);
		context.takeScreenshot("carving_screen");
		hover(context, 285, 154);
		context.takeScreenshot("carving_screen_price");
		hover(context, 174, 55);
		context.takeScreenshot("carving_screen_rune");
		click(context, 285, 197);
		context.waitTicks(4);
		hover(context, 200, 3);
		context.takeScreenshot("carving_screen_done");
		check(level(server, 0, "sharpness") == 8, "The button must carve step VIII");
		// A new sword, three steps in one click, and then all the way to VIII, which takes nine different things.
		on(server, p -> {
			p.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
			p.getInventory().add(Carving.stack(rune(p, "sharpness"), false, 9));
			p.getInventory().add(new ItemStack(Items.GOLD_INGOT, 12));
			return p.getInventory().add(new ItemStack(Items.IRON_INGOT, 30));
		});
		context.waitTicks(5);
		click(context, 174, 55);
		click(context, 373, 51);
		click(context, 373, 51);
		hover(context, 200, 3);
		tidy(context);
		context.takeScreenshot("carving_screen_three_steps");
		click(context, 285, 197);
		context.waitTicks(4);
		check(level(server, 0, "sharpness") == 3, "The button must carve three steps at once");
		on(server, p -> {
			p.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
			return 0;
		});
		context.waitTicks(5);
		click(context, 174, 55);
		click(context, 262 + 7 * 118 / 20 + 3, 108);
		hover(context, 200, 3);
		tidy(context);
		context.takeScreenshot("carving_screen_many_steps");
		hover(context, 262 + 10 * 118 / 20 + 3, 108);
		context.takeScreenshot("carving_screen_step_tip");
		// Boots, with a rune that is still locked, in a small window.
		context.getInput().resizeWindow(640, 480);
		context.waitTicks(5);
		hover(context, 200, 3);
		tidy(context);
		context.takeScreenshot("carving_screen_small");
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(5);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		context.waitTicks(10);
		tidy(context);
		context.takeScreenshot("carving_inventory");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	// --- Helpers ---

	private static void tidy(ClientGameTestContext context) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
	}

	private static void carve(ClientGameTestContext context, int slot, String rune, int level, boolean scrape) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new CarvingPayloads.Carve(TABLE, slot,
			mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key(rune)), level, scrape ? 0 : level + 1)));
		context.waitTicks(4);
	}

	private static void carveTo(ClientGameTestContext context, int slot, String rune, int level, int to) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new CarvingPayloads.Carve(TABLE, slot,
			mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key(rune)), level, to)));
		context.waitTicks(4);
	}

	private static ResourceKey<Enchantment> key(String name) {
		return ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(name));
	}

	private static Holder<Enchantment> rune(ServerPlayer p, String name) {
		return p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key(name));
	}

	private static ItemStack enchanted(ServerPlayer p, Item item, String name, int level) {
		ItemStack stack = new ItemStack(item);
		EnchantmentHelper.updateEnchantments(stack, e -> e.set(rune(p, name), level));
		return stack;
	}

	private static int at(ServerPlayer p, ItemStack stack, String name) {
		return EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(rune(p, name));
	}

	private static int level(TestServerContext server, int slot, String name) {
		return on(server, p -> at(p, p.getInventory().getItem(slot), name));
	}

	/** Puts the player at a level of Enchanting, with the trials below it passed. */
	private static int level(ServerPlayer p, int level) {
		Skills.set(p, SkillData.EMPTY.withPassed(Skill.ENCHANTING, 4).withXp(Skill.ENCHANTING, Leveling.totalXpFor(level)));
		return 0;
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
		System.out.println("[CarvingTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
