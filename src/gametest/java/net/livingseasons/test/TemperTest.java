package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.bosses.BossKind;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.Salvage;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.dragonarmor.DragonForgeScreen;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Fights;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonPayloads;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.dragonarmor.Tempering;
import net.livingseasons.dragonarmor.Work;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** The endless steps of netherite armor. LS_PART=acts for the rules, looks for pictures. */
public class TemperTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos FORGE = new BlockPos(0, Y, 2);
	private static final Item[] SET = {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		String part = System.getenv().getOrDefault("LS_PART", "");
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 4000", "weather clear",
				"season set summer", "difficulty normal", "fill -14 " + (Y - 1) + " -14 14 " + (Y - 1) + " 14 end_stone_bricks", "setblock 0 " + Y + " 2 livingseasons:dragon_forge",
				"tp @p 0.5 " + Y + " 0.0 0 35", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(100);
			if (!part.equals("looks")) {
				costs(server);
				steps(context, server);
				guard(context, server);
				mill(server);
				anvil(server);
				wins(server);
				together(context, server);
				System.out.println("[LivingSeasonsTest] temper: all passed");
			}
			if (!part.equals("acts")) {
				looks(context, server);
			}
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	private static ItemStack at(Item item, int steps) {
		ItemStack s = new ItemStack(item);
		if (steps > 0) {
			s.set(Tempering.STEPS, steps);
		}
		return s;
	}

	private static void pay(ServerPlayer p, int step, EquipmentSlot slot) {
		Tempering.cost(step, slot, 1).forEach(c -> p.getInventory().placeItemBackInInventory(new ItemStack(c.item(), c.count()), net.minecraft.util.Prediction.SERVER_ONLY));
	}

	/** Every step costs at least as much as the one before, and a whole set asks for all four bosses. */
	private static void costs(TestServerContext server) {
		on(server, p -> {
			for (int step = 2; step < 300; step++) {
				int scrap = Tempering.cost(step, EquipmentSlot.HEAD, 1).getFirst().count();
				check(scrap >= Tempering.cost(step - 1, EquipmentSlot.HEAD, 1).getFirst().count(), "Step " + step + " must not be cheaper");
				check(Tempering.through(step, 0.01f) < Tempering.through(step - 1, 0.01f) && Tempering.through(step, 0.01f) > 0, "Step " + step + " must help, and never stop everything");
			}
			for (BossKind kind : BossKind.values()) {
				check(java.util.stream.Stream.of(DragonGear.SLOTS).anyMatch(s -> Tempering.cost(5, s, 1).stream().anyMatch(c -> c.item() == BossItems.material(kind))
					&& Tempering.cost(10, s, 1).stream().anyMatch(c -> c.item() == BossItems.heart(kind))), kind + " must be needed");
			}
			check(Tempering.cost(4, EquipmentSlot.HEAD, 1).size() == 3 && Tempering.cost(5, EquipmentSlot.HEAD, 1).size() == 4 && Tempering.cost(10, EquipmentSlot.HEAD, 1).size() == 5, "Bosses are asked for at 5 and 10");
			return 0;
		});
	}

	private static void steps(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, Dragoncraft.learned(SkillData.EMPTY));
			p.getInventory().clearContent();
			p.setExperienceLevels(200);
			p.getInventory().setItem(0, new ItemStack(Items.NETHERITE_HELMET));
			p.getInventory().setItem(1, new ItemStack(Items.DIAMOND_HELMET));
			p.getInventory().setItem(2, new ItemStack(Items.NETHERITE_SWORD));
			return 0;
		});
		ask(context, 0, 1);
		check(steps(server, 0) == 0, "Nothing is free");
		on(server, p -> {
			pay(p, 1, EquipmentSlot.HEAD);
			return 0;
		});
		for (int slot = 1; slot <= 2; slot++) {
			ask(context, slot, 1);
			check(steps(server, slot) == 0, "Only netherite armor takes steps");
		}
		ask(context, 0, 2);
		check(steps(server, 0) == 0, "No step can be jumped over");
		ask(context, 0, 1);
		check(steps(server, 0) == 1 && on(server, p -> p.experienceLevel) < 197 && have(server, DragonArmor.BATTLE_SCRAP) == 0, "The first step must take all that it asks for");
		ask(context, 0, 1);
		check(steps(server, 0) == 1, "A late click must do nothing");
		for (int step = 2; step <= 12; step++) {
			int to = step;
			on(server, p -> {
				p.setExperienceLevels(200);
				pay(p, to, EquipmentSlot.HEAD);
				return 0;
			});
			if (step == 10) {
				on(server, p -> p.getInventory().clearOrCountMatchingItems(s -> s.is(BossItems.heart(BossKind.FROST_MATRIARCH)), false, -1, p.inventoryMenu.getCraftSlots()));
				ask(context, 0, 10);
				check(steps(server, 0) == 9 && have(server, DragonArmor.BATTLE_SCRAP) == 3, "Without the heart nothing may happen, and nothing be lost");
				on(server, p -> p.addItem(new ItemStack(BossItems.heart(BossKind.FROST_MATRIARCH))));
			}
			ask(context, 0, step);
			check(steps(server, 0) == step, "Step " + step + " must work, not leave it at " + steps(server, 0));
		}
		for (String page : new String[]{"scrap", "step", "step_five", "step_ten"}) {
			boolean done = page.equals("scrap") || on(server, p -> p.getAdvancements().getOrStartProgress(p.level().getServer().getAdvancements().get(net.livingseasons.LivingSeasons.id("temper/" + page))).isDone());
			check(done, "The advancement " + page + " must be there");
		}
	}

	private static float hit(ClientGameTestContext context, TestServerContext server, int steps) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			for (Item item : SET) {
				ItemStack s = at(item, steps);
				p.setItemSlot(DragonGear.slot(s), s);
			}
			return 0;
		});
		context.waitTicks(22);
		return on(server, p -> {
			p.setHealth(p.getMaxHealth());
			p.setInvulnerableTime(0);
			float before = p.getHealth();
			p.hurtServer(p.level(), p.damageSources().magic(), 12);
			float lost = before - p.getHealth();
			p.setHealth(p.getMaxHealth());
			return lost;
		});
	}

	private static void guard(ClientGameTestContext context, TestServerContext server) {
		float plain = hit(context, server, 0), half = hit(context, server, 25), third = hit(context, server, 50);
		check(plain > 5 && Math.abs(half / plain - 0.5f) < 0.02f && Math.abs(third / plain - 1 / 3f) < 0.02f, "Harm with no steps, +25 and +50: " + plain + ", " + half + ", " + third);
		on(server, p -> {
			p.getInventory().clearContent();
			return 0;
		});
	}

	private static int back(ItemStack gear, int grind, Item item) {
		return Salvage.of(gear, Salvage.Rules.current(), RuneConfig.INSTANCE.mill.get(grind)).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static void mill(TestServerContext server) {
		on(server, p -> {
			ItemStack mined = new ItemStack(Items.NETHERITE_HELMET), won = mined.copy();
			won.set(Tempering.WON, Unit.INSTANCE);
			check(back(mined, 2, DragonArmor.BATTLE_SCRAP) == 0, "Mined netherite gives no battle scrap");
			check(back(won, 2, DragonArmor.BATTLE_SCRAP) == 24 && back(won, 0, DragonArmor.BATTLE_SCRAP) == 12 && back(won, 2, Items.NETHERITE_SCRAP) == 4, "Won armor must give battle scrap beside its material");
			won.setDamageValue(won.getMaxDamage() - 1);
			check(back(won, 0, DragonArmor.BATTLE_SCRAP) == 1, "Won armor is never for nothing");
			// Steps 1 to 10 took 1 + 1 + 1 + 1 + 2 + 2 + 2 + 2 + 2 + 3 = 17 scrap, 4 and 6 ice, and a heart.
			ItemStack ten = at(Items.NETHERITE_HELMET, 10);
			check(back(ten, 2, DragonArmor.BATTLE_SCRAP) == 11 && back(ten, 2, BossItems.material(BossKind.FROST_MATRIARCH)) == 7 && back(ten, 2, BossItems.heart(BossKind.FROST_MATRIARCH)) == 0,
				"The mill gives part of the steps back, not " + Salvage.of(ten, Salvage.Rules.current(), RuneConfig.INSTANCE.mill.get(2)));
			return 0;
		});
	}

	private static void anvil(TestServerContext server) {
		on(server, p -> {
			ItemStack worn = at(Items.NETHERITE_HELMET, 7);
			worn.setDamageValue(200);
			AnvilMenu anvil = new AnvilMenu(0, p.getInventory(), ContainerLevelAccess.create(p.level(), p.blockPosition()));
			anvil.getSlot(0).set(worn);
			anvil.getSlot(1).set(new ItemStack(Items.NETHERITE_INGOT));
			anvil.createResult();
			check(Tempering.steps(anvil.getSlot(2).getItem()) == 7, "Mending must keep the steps");
			DragonArmor.apply(worn, Work.SCALES, null);
			check(Tempering.steps(worn) == 7 && DragonGear.of(worn).scales() == 1, "Scales and steps go together");
			return 0;
		});
	}

	/** Armor that mobs wear is won in fights, and never comes out of a farm. */
	private static void wins(TestServerContext server) {
		int fought = kills(server, 20), farmed = kills(server, -1);
		System.out.println("[LivingSeasonsTest] temper: " + fought + " pieces from 500 fights, " + farmed + " from a farm");
		check(fought > 2, "Fights far out must give netherite armor that was won");
		check(farmed == 0, "A farm must not give any");
	}

	/** Many wins at one place count as a farm, so each of these is the first there. */
	private static void forget() {
		try {
			var wins = Fights.class.getDeclaredField("WINS");
			wins.setAccessible(true);
			((java.util.Map<?, ?>) wins.get(null)).clear();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static int kills(TestServerContext server, int danger) {
		return on(server, p -> {
			var box = p.getBoundingBox().inflate(12);
			int won = 0;
			for (int i = 0; i < 500; i++) {
				forget();
				Zombie zombie = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
				zombie.setPos(4.5, Y, 4.5);
				zombie.setNoAi(true);
				p.level().addFreshEntity(zombie);
				for (Item item : SET) {
					ItemStack s = new ItemStack(item);
					s.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
					zombie.setItemSlot(DragonGear.slot(new ItemStack(item)), s);
					zombie.setDropChance(DragonGear.slot(new ItemStack(item)), 0);
				}
				Fights.setFought(zombie, danger);
				zombie.setHealth(1);
				zombie.setInvulnerableTime(0);
				zombie.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
				zombie.discard();
				for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, box)) {
					if (Tempering.netherite(e.getItem())) {
						check(e.getItem().has(Tempering.WON), "What was won must say so");
						won++;
					}
					e.discard();
				}
			}
			return won;
		});
	}

	/** Three players at one forge: each pays for their own, and one is too far away. */
	private static void together(ClientGameTestContext context, TestServerContext server) {
		Bot[] bots = server.computeOnServer(s -> new Bot[]{Bot.join(s, "Anna"), Bot.join(s, "Ben"), Bot.join(s, "Cara")});
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				ServerPlayer p = bot.player();
				p.teleportTo(s.overworld(), bot == bots[2] ? 9.5 : 1.5, Y, bot == bots[2] ? -9.5 : 1, Set.of(), 0, 0, true);
				p.setGameMode(GameType.SURVIVAL);
				Skills.set(p, Dragoncraft.learned(SkillData.EMPTY));
				p.setExperienceLevels(50);
				p.getInventory().clearContent();
				p.getInventory().setItem(0, new ItemStack(Items.NETHERITE_BOOTS));
				if (bot != bots[1]) {
					pay(p, 1, EquipmentSlot.FEET);
				}
			}
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			for (int twice = 0; twice < 2; twice++) {
				for (Bot bot : bots) {
					bot.player().connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new DragonPayloads.Graft(FORGE, Work.TEMPER, null, 0, 1)));
				}
			}
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				int steps = Tempering.steps(bot.player().getInventory().getItem(0)), scrap = bot.player().getInventory().countItem(DragonArmor.BATTLE_SCRAP);
				check(steps == (bot == bots[0] ? 1 : 0) && scrap == (bot == bots[2] ? 1 : 0), bot.name + " has step " + steps + " and " + scrap + " scrap");
				bot.leave();
			}
		});
	}

	// --- Pictures ---

	private static void stands(TestServerContext server, int[] steps, int scales, boolean elder, int turn) {
		server.runCommand("kill @e[type=armor_stand]");
		on(server, p -> {
			for (int i = 0; i < steps.length; i++) {
				ArmorStand stand = EntityTypes.ARMOR_STAND.create(p.level(), EntitySpawnReason.COMMAND);
				stand.setPos(0.5 + (steps.length - 1) * 0.9 - i * 1.8, Y, 7);
				stand.setYRot(180 + turn);
				stand.setYBodyRot(180 + turn);
				stand.setShowArms(true);
				stand.setNoBasePlate(true);
				for (Item item : SET) {
					ItemStack s = at(item, steps[i]);
					for (int k = 0; k < scales; k++) {
						DragonArmor.apply(s, Work.SCALES, null);
					}
					if (elder) {
						for (DragonKind kind : DragonKind.values()) {
							DragonArmor.apply(s, Work.ELEMENT, kind);
						}
						DragonArmor.apply(s, Work.ELDER, null);
					}
					stand.setItemSlot(DragonGear.slot(s), s);
				}
				p.level().addFreshEntity(stand);
			}
			return 0;
		});
	}

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> mc.options.gamma().set(0.7));
		server.runCommand("setblock 0 " + Y + " 2 air");
		server.runCommand("gamemode creative @p");
		server.runCommand("tp @p 0.5 " + Y + " 2.6 0 8");
		context.runOnClient(mc -> mc.gui.hud.toggle());
		int[] ladder = {0, 10, 20, 30, 40, 50};
		stands(server, ladder, 0, false, 0);
		context.waitTicks(60);
		shot(context, "temper_ladder");
		stands(server, ladder, 0, false, 145);
		context.waitTicks(20);
		shot(context, "temper_ladder_back");
		stands(server, new int[]{60, 70, 80, 90, 100, 150}, 0, false, 20);
		context.waitTicks(20);
		shot(context, "temper_far");
		stands(server, ladder, 3, false, 20);
		context.waitTicks(20);
		shot(context, "temper_scales");
		stands(server, ladder, 3, true, 20);
		context.waitTicks(20);
		shot(context, "temper_elder");
		server.runCommand("kill @e[type=armor_stand]");
		context.runOnClient(mc -> mc.gui.hud.toggle());
		server.runCommand("setblock 0 " + Y + " 2 livingseasons:dragon_forge");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		server.runCommand("gamemode survival @p");
		on(server, p -> {
			Skills.set(p, Dragoncraft.learned(SkillData.EMPTY));
			p.getInventory().clearContent();
			p.setExperienceLevels(60);
			for (Item item : SET) {
				ItemStack s = at(item, 19);
				p.setItemSlot(DragonGear.slot(s), s);
			}
			pay(p, 20, EquipmentSlot.CHEST);
			p.getInventory().setItem(20, new ItemStack(DragonArmor.BATTLE_SCRAP, 23));
			return 0;
		});
		context.waitTicks(10);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof DragonForgeScreen), "A click must open the forge");
		for (int[] at : new int[][]{{215, 160}, {5, 5}}) {
			double[] to = context.computeOnClient(mc -> {
				int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
				double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0)), gui = mc.getWindow().getGuiScale();
				return new double[]{((w - 400 * scale) / 2 + at[0] * scale) * gui, ((h - 228 * scale) / 2 + at[1] * scale) * gui};
			});
			context.getInput().setCursorPos(to[0], to[1]);
			context.waitTicks(3);
			if (at[0] > 100) {
				context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
				context.waitTicks(3);
				shot(context, "temper_forge_hint");
			}
		}
		shot(context, "temper_forge");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	private static void shot(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot(name);
	}

	// --- Help ---

	private static void ask(ClientGameTestContext context, int slot, int step) {
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new DragonPayloads.Graft(FORGE, Work.TEMPER, null, slot, step)));
		context.waitTicks(4);
	}

	private static int steps(TestServerContext server, int slot) {
		return on(server, p -> Tempering.steps(p.getInventory().getItem(slot)));
	}

	private static int have(TestServerContext server, Item item) {
		return on(server, p -> p.getInventory().countItem(item));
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
