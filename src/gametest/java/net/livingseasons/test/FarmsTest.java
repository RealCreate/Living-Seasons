package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.world.WaterSim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Classic farms where danger is highest: iron golems, gold from a portal, and mobs that spawn in the dark and fall. */
public class FarmsTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule spawn_mobs false", "gamerule spawn_monsters true", "time set midnight",
				"weather clear", "difficulty normal", "setworldspawn 0 " + Y + " 0", "gamemode survival @p", "effect give @p resistance infinite 9 true",
				"effect give @p saturation infinite 9 true",
				// Skeletons in the grinder shoot at the player, who must not be pushed away from it.
				"attribute @p knockback_resistance base set 1"}) {
				server.runCommand(c);
			}
			// LS_WINS=16 runs it all for someone who has beaten the elder dragon that often: nothing may change.
			on(server, p -> {
				net.livingseasons.dragon.StrongerWorldTest.setWins(p, Integer.parseInt(System.getenv().getOrDefault("LS_WINS", "0")));
				return 0;
			});
			int far = (int) Danger.start(20) + 200;
			// LS_FARM=iron runs only the iron farm, eight times; grinder skips the iron and gold farms.
			if ("iron".equals(System.getenv("LS_FARM"))) {
				for (int i = 0; i < 8; i++) {
					iron(context, server, i % 2 == 0 ? i * 30 : far + i * 60, i % 4 > 1 ? "snow[layers=4]" : null);
				}
				return;
			}
			boolean all = !"grinder".equals(System.getenv("LS_FARM"));
			if (all) {
				int homeIron = iron(context, server, 0, null), farIron = iron(context, server, far, null);
				log("iron farm: a golem after " + homeIron + " ticks at home and " + farIron + " at XX");
				iron(context, server, 60, "snow[layers=4]");
				iron(context, server, 120, "livingseasons:leaf_pile");
				water(context, server, 180);
				int homeMagma = gold(context, server, 0), farMagma = gold(context, server, far + 200);
				log("magma: zombies die after " + homeMagma + " ticks at home and " + farMagma + " at XX");
				check(Math.abs(homeMagma - farMagma) <= 40, "Magma must be as quick far out");
			}
			int home = grinder(context, server, 0), out = grinder(context, server, far + 400);
			log("grinder: " + home + " mobs at home and " + out + " at XX in the same time");
			check(home >= 10 && out >= home * 0.6, "Mobs must spawn as often far out");
		}
	}

	private static void go(ClientGameTestContext context, TestServerContext server, int x) {
		server.runCommand("effect give @p slow_falling 6 0 true");
		server.runCommand("tp @p " + x + ".5 " + (Y + 1) + " 0.5 0 0");
		server.runCommand("forceload add " + (x - 16) + " -16 " + (x + 16) + " 28");
		TestCompat.waitFor(context, server, s -> {
			for (int dx = -16; dx <= 16; dx += 8) {
				for (int dz = -16; dz <= 28; dz += 8) {
					if (!s.overworld().hasChunkAt(new BlockPos(x + dx, Y, dz))) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 60);
		server.runCommand("fill " + (x - 12) + " " + (Y - 1) + " -12 " + (x + 12) + " " + (Y - 1) + " 24 stone");
		server.runCommand("tp @p " + x + ".5 " + Y + " 0.5 0 0");
		check(on(server, p -> p.level().getBlockState(new BlockPos(x, Y - 1, 0)).is(net.minecraft.world.level.block.Blocks.STONE)), "The platform at " + x + " is missing");
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(20);
	}

	/** Farm water runs or lies on something built, and stays open in the cold that freezes a pond. */
	private static void water(ClientGameTestContext context, TestServerContext server, int x) {
		go(context, server, x);
		server.runCommand("fillbiome " + (x - 8) + " " + (Y - 4) + " 0 " + (x + 8) + " " + (Y + 4) + " 16 snowy_plains");
		server.runCommand("fill " + (x - 8) + " " + (Y - 1) + " 4 " + (x + 8) + " " + (Y - 1) + " 12 dirt");
		server.runCommand("setblock " + (x - 5) + " " + (Y - 2) + " 8 dirt");
		server.runCommand("setblock " + (x - 5) + " " + (Y - 1) + " 8 water");
		server.runCommand("setblock " + x + " " + (Y - 2) + " 8 cobblestone");
		server.runCommand("setblock " + x + " " + (Y - 1) + " 8 water");
		server.runCommand("setblock " + (x + 5) + " " + Y + " 8 water");
		context.waitTicks(40);
		on(server, p -> {
			BlockPos pond = new BlockPos(x - 5, Y - 1, 8), built = new BlockPos(x, Y - 1, 8), stream = new BlockPos(x + 5, Y, 8);
			for (BlockPos at : List.of(pond, built, stream)) {
				check(p.level().getFluidState(at).isSource(), "No water at " + at);
				WaterSim.freeze(p.level(), at);
			}
			check(!p.level().getFluidState(pond).isSource(), "A pond must freeze in snowy plains");
			check(p.level().getFluidState(built).isSource(), "Water on cobblestone must stay open");
			check(p.level().getFluidState(stream).isSource(), "The source of a stream must stay open");
			return 0;
		});
		log("water: a pond freezes, farm water stays open");
	}

	/** Three villagers who slept, and a zombie that scares them. The ground may be covered with something the season brings. */
	private static int iron(ClientGameTestContext context, TestServerContext server, int x, String cover) {
		go(context, server, x);
		if (cover == null) {
			server.runCommand("fill " + (x - 12) + " " + Y + " -12 " + (x + 12) + " " + (Y + 3) + " 24 air");
		} else {
			server.runCommand("fill " + (x - 12) + " " + Y + " -12 " + (x + 12) + " " + Y + " 24 " + cover);
			check(on(server, p -> !p.level().getBlockState(new BlockPos(x + 5, Y, 5)).isAir()), "The ground must be covered with " + cover);
		}
		server.runCommand("fill " + (x - 2) + " " + Y + " 8 " + (x + 2) + " " + (Y + 2) + " 15 glass");
		server.runCommand("fill " + (x - 1) + " " + Y + " 9 " + (x + 1) + " " + (Y + 1) + " 9 air");
		// They see each other through the upper half, but the zombie cannot get out.
		server.runCommand("fill " + x + " " + (Y + 1) + " 10 " + x + " " + (Y + 1) + " 12 air");
		server.runCommand("fill " + x + " " + Y + " 13 " + x + " " + (Y + 1) + " 13 air");
		for (int i = -1; i <= 1; i++) {
			server.runCommand("summon villager " + (x + i + 0.5) + " " + Y + " 9.5 {Silent:1b}");
		}
		server.runCommand("summon zombie " + x + ".5 " + Y + " 13.5 {Silent:1b,PersistenceRequired:1b}");
		on(server, p -> {
			for (LivingEntity v : living(p, "villager")) {
				v.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.LAST_SLEPT, p.level().getGameTime());
			}
			return 0;
		});
		context.waitTicks(100);
		int ticks = 100;
		while (ticks < 1800 && on(server, p -> living(p, "iron_golem").isEmpty())) {
			context.waitTicks(20);
			ticks += 20;
		}
		log("iron farm at " + x + " with " + cover + ": " + ticks + " ticks, " + on(server, p -> {
			StringBuilder all = new StringBuilder();
			for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(new BlockPos(x, Y, 8)).inflate(24), e -> !(e instanceof ServerPlayer))) {
				all.append(name(e)).append(e.isBaby() ? " (baby)" : "").append(" at ").append(e.blockPosition().toShortString());
				if (name(e).equals("villager")) {
					all.append(" scared ").append(e.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.NEAREST_HOSTILE));
				}
				all.append("; ");
			}
			return all;
		}));
		check(ticks < 1800, "No iron golem came at " + x);
		on(server, p -> {
			LivingEntity golem = living(p, "iron_golem").getFirst();
			golem.hurtServer(p.level(), p.damageSources().lava(), 99);
			golem.damageCooldownTime = 0;
			golem.hurtServer(p.level(), p.damageSources().lava(), 99);
			check(!golem.isAlive(), "Lava must kill the golem");
			return 0;
		});
		context.waitTicks(2);
		int ingots = on(server, p -> drops(p).getOrDefault("iron_ingot", 0));
		check(ingots >= 3 && ingots <= 5, "A golem gives 3 to 5 iron, got " + ingots);
		return ticks;
	}

	/** A Nether portal that lets piglins through, which then fall. Afterwards, how long zombies last on magma. */
	private static int gold(ClientGameTestContext context, TestServerContext server, int x) {
		go(context, server, x);
		server.runCommand("fill " + (x - 8) + " " + Y + " 14 " + (x + 8) + " " + (Y + 14) + " 14 obsidian");
		server.runCommand("fill " + (x - 7) + " " + (Y + 1) + " 14 " + (x + 7) + " " + (Y + 13) + " 14 nether_portal[axis=x]");
		server.runCommand("gamerule spawn_mobs true");
		server.runCommand("gamerule random_tick_speed 400");
		int waited = 0;
		while (waited < 1200 && on(server, p -> living(p, "zombified_piglin").size()) < 6) {
			context.waitTicks(10);
			waited += 10;
		}
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("gamerule random_tick_speed 3");
		int came = on(server, p -> living(p, "zombified_piglin").size());
		check(came >= 6, "The portal must let piglins through at " + x + ", got " + came);
		server.runCommand("fill " + (x - 8) + " " + Y + " 14 " + (x + 8) + " " + (Y + 14) + " 14 air");
		server.runCommand("kill @e[type=!player,type=!zombified_piglin]");
		server.runCommand("fill " + (x - 3) + " " + Y + " 5 " + (x + 3) + " " + (Y + 3) + " 11 glass");
		server.runCommand("fill " + (x - 2) + " " + Y + " 6 " + (x + 2) + " " + (Y + 2) + " 10 air");
		server.runCommand("fill " + (x - 2) + " " + (Y - 1) + " 6 " + (x + 2) + " " + (Y - 1) + " 10 magma_block");
		// Piglins do not mind magma, so gold farms let them fall. Nobody has to strike them for a nugget.
		server.runCommand("tp @e[type=zombified_piglin] " + x + ".5 " + (Y + 45) + " 8.5");
		context.waitTicks(80);
		Map<String, Integer> gold = on(server, FarmsTest::drops);
		log("gold farm at " + x + ": " + came + " piglins, " + gold);
		check(on(server, p -> living(p, "zombified_piglin").isEmpty()), "The fall must kill all piglins");
		check(gold.containsKey("rotten_flesh") || gold.containsKey("gold_nugget"), "Piglins must drop their things");

		for (int i = 0; i < 6; i++) {
			server.runCommand("summon zombie " + x + ".5 " + Y + " 8.5 {Silent:1b}");
		}
		int ticks = 0;
		while (ticks < 1200 && on(server, p -> living(p, "zombie").size()) > 0) {
			context.waitTicks(10);
			ticks += 10;
		}
		check(ticks < 1200, "Magma must kill zombies");
		return ticks;
	}

	/** Dark floors high above the player. What spawns there falls 23 blocks into a chamber, where one light blow ends it. */
	private static int grinder(ClientGameTestContext context, TestServerContext server, int x) {
		go(context, server, x);
		int top = Y + 40;
		for (int floor = 0; floor < 10; floor++) {
			server.runCommand("fill " + (x - 12) + " " + (top + floor * 4) + " -12 " + (x + 12) + " " + (top + floor * 4 + 4) + " 12 stone hollow");
		}
		server.runCommand("fill " + (x - 1) + " " + Y + " 2 " + (x + 1) + " " + (Y + 26) + " 4 stone");
		server.runCommand("fill " + x + " " + Y + " 3 " + x + " " + (Y + 26) + " 3 air");
		server.runCommand("setblock " + x + " " + Y + " 2 air");
		server.runCommand("gamerule spawn_mobs true");
		// The game only looks at whether monsters may spawn when this one changes.
		server.runCommand("gamerule spawn_monsters false");
		server.runCommand("gamerule spawn_monsters true");
		int seen = 0;
		for (int round = 0; round < 4; round++) {
			server.runCommand("tick sprint 600");
			TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 120);
			seen += on(server, p -> {
				int n = 0;
				for (Entity e : p.level().getEntitiesOfClass(Mob.class, new AABB(x - 13, top, -13, x + 14, top + 41, 13), m -> m instanceof Enemy)) {
					if (List.of("zombie", "skeleton", "zombie_villager", "husk", "stray", "bogged", "creeper").contains(name(e)) && !((Mob) e).isBaby()) {
						e.teleportTo(x + 0.5, Y + 22.5, 3.5);
						n++;
					} else {
						e.discard();
					}
				}
				return n;
			});
			context.waitTicks(45);
			String stands = on(server, p -> p.blockPosition().closerThan(new BlockPos(x, Y, 0), 3) ? "" : p.blockPosition() + ", below the spot is "
				+ p.level().getBlockState(new BlockPos(x, Y - 1, 0)) + ", last hurt by " + p.getLastDamageSource());
			check(stands.isEmpty(), "The player left the grinder: " + stands);
			on(server, p -> {
				for (Mob mob : p.level().getEntitiesOfClass(Mob.class, new AABB(x, Y, 3, x + 1, Y + 3, 4), m -> m instanceof Enemy && m.isAlive())) {
					check(mob.getHealth() <= 5, "The fall must leave a " + name(mob) + " nearly dead, not at " + mob.getHealth());
					mob.damageCooldownTime = 0;
					mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 7);
					check(!mob.isAlive(), "One blow with a sword must kill a " + name(mob));
					check(Fights.rewardLevel(mob) == -1, "No fight in a grinder");
				}
				return 0;
			});
		}
		server.runCommand("gamerule spawn_mobs false");
		Map<String, Integer> drops = on(server, FarmsTest::drops);
		log("grinder at " + x + ": " + seen + " mobs, " + drops);
		check(!drops.isEmpty(), "The grinder must give drops");
		check(drops.keySet().stream().noneMatch(d -> d.contains("diamond") || d.contains("netherite") || d.contains("emerald") || d.contains("golden_apple") || d.contains("rune")),
			"No treasure from a grinder");
		return seen;
	}

	private static Map<String, Integer> drops(ServerPlayer p) {
		Map<String, Integer> out = new TreeMap<>();
		for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(30))) {
			out.merge(e.getItem().typeHolder().getRegisteredName().replace("minecraft:", ""), e.getItem().getCount(), Integer::sum);
		}
		return out;
	}

	private static List<LivingEntity> living(ServerPlayer p, String type) {
		return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(new BlockPos(p.getBlockX(), Y, 8)).inflate(24), e -> e.isAlive() && name(e).equals(type));
	}

	private static String name(Entity e) {
		return e.typeHolder().getRegisteredName().replace("minecraft:", "");
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[FarmsTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
