package net.livingseasons.dragon;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.DragonMarks;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;

/** The world after the elder dragon: danger up to C for whoever won, mobs with the mark of a dragon, and what they leave. */
public class StrongerWorldTest implements FabricClientGameTest {
	private static final int Y = 150;

	/** As if this player had beaten the elder dragon so many times. */
	public static void setWins(ServerPlayer player, int wins) {
		var server = player.level().getServer();
		ElderStory.State state = ElderStory.state(server);
		if (wins > 0) {
			ElderStory.remember(server, state.friend(player.getUUID()).mount(player.getUUID(), new ElderStory.Mount(Optional.empty(), 0, wins, 0)));
		} else if (state.friends().contains(player.getUUID())) {
			ElderStory.remember(server, new ElderStory.State(state.dragon(), state.friends().stream().filter(id -> !id.equals(player.getUUID())).toList(), state.backAt(), state.lair(), state.mounts()));
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		SeasonsConfig.INSTANCE.difficulty = "normal";
		// LS_PART=look takes only the pictures, rules leaves them out.
		String part = System.getenv().getOrDefault("LS_PART", "");
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"gamerule natural_health_regeneration false", "time set midnight", "weather clear", "difficulty normal", "setworldspawn 0 " + Y + " 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			if (!part.equals("look")) {
				levels(server);
				friends(context, server);
				marks(context, server);
				loot(server);
				breath(context, server);
				farm(context, server);
			}
			if (!part.equals("rules")) {
				look(context, server);
			}
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
		log("passed");
	}

	private static void levels(TestServerContext server) {
		on(server, p -> {
			int[][] want = {{0, 0, 7, 20}, {1, 0, 12, 25}, {3, 0, 22, 35}, {16, 0, 87, 100}, {40, 0, 100, 100}};
			for (int[] w : want) {
				setWins(p, w[0]);
				check(Danger.feltBy(p, 0) == w[1] && Danger.feltBy(p, 7) == w[2] && Danger.feltBy(p, 20) == w[3], w[0] + " wins: " + Danger.feltBy(p, 7) + " and " + Danger.feltBy(p, 20));
			}
			SeasonsConfig.INSTANCE.worldGrowsStronger = false;
			check(Danger.feltBy(p, 20) == 20, "It can be switched off");
			SeasonsConfig.INSTANCE.worldGrowsStronger = true;
			check(Danger.roman(100).equals("C") && Danger.roman(94).equals("XCIV") && Danger.roman(49).equals("XLIX"), "Roman numbers");
			check(Danger.tier(20) == 4 && Danger.tier(21) == 5 && Danger.tier(40) == 5 && Danger.tier(41) == 6 && Danger.tier(100) == 8, "Tiers");
			setWins(p, 0);
			return 0;
		});
	}

	private static int stage(ClientGameTestContext context, TestServerContext server, int danger) {
		int x = danger == 0 ? 40 : (int) Danger.start(danger) + 40;
		server.runCommand("effect give @a slow_falling 5 0 true");
		server.runCommand("tp @p " + x + ".5 " + (Y + 1) + " 0.5 0 0");
		context.waitTicks(25);
		server.runCommand("fill " + (x - 14) + " " + (Y - 1) + " -14 " + (x + 14) + " " + (Y - 1) + " 24 stone");
		server.runCommand("fill " + (x - 14) + " " + Y + " -14 " + (x + 14) + " " + (Y + 8) + " 24 air");
		server.runCommand("tp @p " + x + ".5 " + Y + " 0.5 0 0");
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(15);
		return x;
	}

	/** One who won and one who did not fight the same husk. */
	private static void friends(ClientGameTestContext context, TestServerContext server) {
		int x = stage(context, server, 20);
		Bot[] bots = server.computeOnServer(s -> new Bot[]{Bot.join(s, "Anna"), Bot.join(s, "Ben")});
		server.runCommand("gamemode survival @a");
		server.runCommand("tp @a[name=!Player] " + x + ".5 " + Y + " 0.5 0 0");
		on(server, p -> {
			for (Bot b : bots) {
				b.player().teleportTo(x + 0.5, Y, 0.5);
			}
			return 0;
		});
		context.waitTicks(70); // nobody can be hurt right after they came
		on(server, p -> {
			ServerPlayer anna = bots[0].player(), ben = bots[1].player();
			setWins(anna, 16);
			Mob husk = spawn(p.level(), "husk", x, 4);
			husk.setNoAi(false);
			float ben1 = hit(husk, ben), anna1 = hit(husk, anna);
			check(husk.getAttached(DragonMarks.MARK) == null, "Not marked");
			near(ben1 / anna1, 8.5f / 3.5f, "Annas blows count for less");
			near(Fights.rewardLevel(husk, ben), 20, "Ben's reward");
			near(Fights.rewardLevel(husk, anna), 100, "Anna's reward");
			near(hurt(husk, ben), 3 * 2.4f, "What it does to Ben");
			near(hurt(husk, anna), 3 * 4.08f, "What it does to Anna");
			check(Fights.lesson(husk, anna) > Fights.lesson(husk, ben), "Anna learns more");
			DragonMarks.give(husk, DragonKind.FROST);
			near(ben1 / hit(husk, ben), 1.5f, "A marked one is tougher");
			husk.discard();
			return 0;
		});
		// Whoever comes back has kept it.
		on(server, p -> {
			bots[0].leave();
			bots[0].join(p.level().getServer());
			check(Elder.wins(bots[0].player()) == 16 && Danger.feltBy(bots[0].player(), 20) == 100, "Anna keeps it");
			for (Bot b : bots) {
				b.leave();
			}
			return 0;
		});
		log("friends: passed");
	}

	private static float hit(Mob mob, ServerPlayer by) {
		mob.setHealth(mob.getMaxHealth());
		mob.damageCooldownTime = 0;
		mob.hurtServer(by.level(), by.damageSources().playerAttack(by), 6);
		return mob.getMaxHealth() - mob.getHealth();
	}

	private static float hurt(Mob mob, ServerPlayer who) {
		who.setHealth(20);
		who.damageCooldownTime = 0;
		who.hurtServer(who.level(), who.damageSources().mobAttack(mob), 3);
		float lost = 20 - who.getHealth();
		who.setHealth(20);
		return lost;
	}

	private static void marks(ClientGameTestContext context, TestServerContext server) {
		int[][] cases = {{20, 0}, {0, 16}, {5, 1}, {20, 16}};
		int[] marked = new int[4];
		for (int i = 0; i < 4; i++) {
			int[] c = cases[i];
			int x = stage(context, server, c[0]);
			marked[i] = on(server, p -> {
				setWins(p, c[1]);
				int n = 0;
				for (int k = 0; k < 600; k++) {
					Mob mob = spawn(p.level(), k % 2 == 0 ? "zombie" : "spider", x, 8);
					n += mob.hasAttached(DragonMarks.MARK) ? 1 : 0;
					mob.discard();
				}
				return n;
			});
			log("danger " + c[0] + " with " + c[1] + " wins: " + marked[i] + " of 600 marked");
		}
		check(marked[0] == 0 && marked[1] == 0, "None without a win, none at home");
		check(marked[2] > 15 && marked[2] < 65, "About 36 after one win");
		check(marked[3] > 85 && marked[3] < 160, "About 120 after 16 wins");
	}

	private static void loot(TestServerContext server) {
		on(server, p -> {
			ServerLevel level = p.level();
			double before = -1;
			for (int wins : new int[]{0, 1, 4, 8, 12, 16}) {
				setWins(p, wins);
				double chest = 0, fight = 0, hoard = 0;
				Map<String, Integer> found = new TreeMap<>();
				for (int i = 0; i < 400; i++) {
					var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/simple_dungeon")));
					for (ItemStack s : table.getRandomItems(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, new Vec3(Danger.start(20) + 40, 64, 0))
						.withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.CHEST))) {
						chest += worth(s);
					}
					for (boolean mark : new boolean[]{false, true}) {
						Mob husk = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("husk")).create(level, EntitySpawnReason.COMMAND);
						husk.snapTo(Danger.start(20) + 40, Y, 1000 + wins * 4000 + i * 4 + (mark ? 2 : 0) * 1000);
						Fights.setFought(husk, 20);
						if (mark) {
							DragonMarks.give(husk, DragonKind.EMBER);
						}
						for (ItemStack s : level.getServer().reloadableRegistries().getLootTable(husk.getLootTable().orElseThrow()).getRandomItems(new LootParams.Builder(level)
							.withParameter(LootContextParams.THIS_ENTITY, husk).withParameter(LootContextParams.ORIGIN, husk.position())
							.withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(p)).withParameter(LootContextParams.ATTACKING_ENTITY, p)
							.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, p).create(LootContextParamSets.ENTITY))) {
							if (mark) {
								hoard += worth(s);
								found.merge(s.typeHolder().getRegisteredName().replaceAll(".*:(netherite|diamond)_.*", "$1 gear"), s.getCount(), Integer::sum);
							} else {
								fight += worth(s);
							}
						}
					}
				}
				log(String.format("%d wins at XX: a chest %.1f, a husk %.2f, a marked one %.2f diamonds", wins, chest / 400, fight / 400, hoard / 400));
				check(hoard > fight && fight > before, "Loot must get better with every step");
				before = fight;
				if (wins == 1 || wins == 16) {
					log("400 marked ones left " + found);
				}
			}
			check(Deeds.count(p, "marked") > 0 && Deeds.count(p, "marked/ember") > 0, "Marked ones are counted");
			setWins(p, 0);
			return 0;
		});
	}

	private static double worth(ItemStack stack) {
		String id = stack.typeHolder().getRegisteredName();
		id = id.substring(id.indexOf(':') + 1);
		return stack.getCount() * (id.equals("netherite_ingot") ? 20 : id.startsWith("netherite") ? 8 : id.equals("diamond_block") ? 9 : id.startsWith("diamond") ? id.equals("diamond") ? 1 : 3
			: id.contains("golden_apple") ? 1.5 : id.startsWith("experience") ? 0.1 : id.equals("totem_of_undying") ? 6 : id.endsWith("scale") ? 6 : 0.01);
	}

	/** A marked zombie draws breath, breathes, and hurts whoever stays. */
	private static void breath(ClientGameTestContext context, TestServerContext server) {
		for (DragonKind kind : DragonKind.values()) {
			int x = stage(context, server, 5);
			server.runCommand("attribute @p max_health base set 1000");
			on(server, p -> {
				p.removeAllEffects();
				p.clearFire();
				p.setHealth(1000);
				Mob zombie = spawn(p.level(), "zombie", x, 5);
				zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
				DragonMarks.give(zombie, kind);
				zombie.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
				zombie.setTarget(p);
				return 0;
			});
			boolean touched = false;
			for (int i = 0; i < 30 && !touched; i++) {
				context.waitTicks(5);
				touched = on(server, p -> p.getHealth() < 1000 && (kind == DragonKind.TIDE || p.isOnFire() || p.getTicksFrozen() > 0 || !p.getActiveEffects().isEmpty()));
			}
			check(touched, "The breath of " + kind + " must reach the player");
		}
		server.runCommand("attribute @p max_health base reset");
		server.runCommand("effect clear @p");
		log("breath: passed");
	}

	/** In the cell of a farm a marked one is like any other: one blow takes as much, it does not breathe, and leaves no hoard. */
	private static void farm(ClientGameTestContext context, TestServerContext server) {
		int x = stage(context, server, 20);
		server.runCommand("fill " + (x - 2) + " " + Y + " 2 " + (x + 2) + " " + (Y + 3) + " 6 stone");
		server.runCommand("fill " + x + " " + Y + " 3 " + x + " " + (Y + 1) + " 3 air");
		server.runCommand("setblock " + x + " " + Y + " 2 stone_slab[type=bottom]");
		Mob zombie = on(server, p -> {
			setWins(p, 16);
			p.setHealth(20);
			Mob mob = spawn(p.level(), "zombie", x, 3);
			DragonMarks.give(mob, DragonKind.SOUL);
			check(hit(mob, p) > 5, "A blow must take as much as at home");
			check(Fights.rewardLevel(mob, p) == -1, "No reward in a farm, not even for a winner");
			mob.setTarget(p);
			return mob;
		});
		context.waitTicks(200);
		on(server, p -> {
			check(!p.hasEffect(net.minecraft.world.effect.MobEffects.WITHER), "It must not breathe out of its cell");
			zombie.discard();
			setWins(p, 0);
			return 0;
		});
		log("farm: passed");
	}

	private static void look(ClientGameTestContext context, TestServerContext server) {
		int x = stage(context, server, 5);
		on(server, p -> {
			setWins(p, 3);
			String[] front = {"zombie", "husk", "skeleton", "zombie", "wither_skeleton", "drowned", "stray"}, back = {"spider", "enderman", "piglin_brute", "spider", "zombified_piglin", "enderman", "bogged"};
			for (int i = 0; i < 7; i++) {
				pose(p.level(), front[i], x - 6 + i * 2, 8, DragonKind.of(i));
				pose(p.level(), back[i], x - 7.5 + i * 2.5, 12, DragonKind.of(6 - i));
			}
			return 0;
		});
		picture(context, server, "marks_night", x + 0.5, Y + 1.4, 1.5, 6);
		server.runCommand("time set noon");
		picture(context, server, "marks_day", x + 0.5, Y + 1.4, 1.5, 6);
		server.runCommand("time set midnight");
		picture(context, server, "marks_close", x - 3.2, Y + 0.6, 4.8, 4);
		server.runCommand("kill @e[type=!player]");
	}

	private static void pose(ServerLevel level, String type, double x, double z, DragonKind kind) {
		Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(level, EntitySpawnReason.COMMAND);
		mob.snapTo(x + 0.5, Y, z + 0.5, 180, 0);
		mob.setYHeadRot(180);
		mob.setYBodyRot(180);
		mob.setNoAi(true);
		mob.setSilent(true);
		level.addFreshEntity(mob);
		DragonMarks.give(mob, kind);
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, int pitch) {
		server.runCommand("gamemode spectator @p");
		server.runCommand("effect give @p night_vision 30 0 true");
		server.runCommand("tp @p " + x + " " + y + " " + z + " 0 " + pitch);
		context.waitTicks(40);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		context.waitTicks(2);
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1708, 960));
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
	}

	private static Mob spawn(ServerLevel level, String type, int x, int z) {
		Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(level, EntitySpawnReason.COMMAND);
		mob.snapTo(x + 0.5, Y, z + 0.5, 180, 0);
		mob.setSilent(true);
		level.addFreshEntity(mob);
		return mob;
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void near(float got, float want, String what) {
		check(Math.abs(got - want) < Math.max(0.03f, want * 0.04f), what + ": expected " + want + ", got " + got);
	}

	private static void log(String s) {
		System.out.println("[StrongerWorldTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
