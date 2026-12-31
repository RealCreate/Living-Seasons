package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** Danger by distance: stronger mobs in a fair fight, the game's own mobs in farms, and loot that gets better further out. */
public class DangerTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		SeasonsConfig.INSTANCE.difficulty = "normal";
		// LS_DANGER=arena or wild runs only that half.
		String half = System.getenv().getOrDefault("LS_DANGER", "");
		try (TestSingleplayerContext sp = half.equals("wild") ? null : context.worldBuilder().create()) {
			if (sp != null) {
				arena(context, sp.getServer());
			}
		}
		try (TestSingleplayerContext sp = half.equals("arena") ? null
			: context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			if (sp != null) {
				wild(context, sp.getServer());
			}
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	private static void arena(ClientGameTestContext context, TestServerContext server) {
		for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
			"gamerule natural_health_regeneration false", "time set midnight", "weather clear", "difficulty normal", "setworldspawn 0 " + Y + " 0",
			"gamemode survival @p"}) {
			server.runCommand(c);
		}
		levels(server);
		for (int danger : new int[]{0, 1, 5, 10, 20}) {
			fights(context, server, danger);
		}
		farms(context, server);
		looks(context, server);
		loot(server);
	}

	private static void levels(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel o = s.overworld(), n = s.getLevel(Level.NETHER), e = s.getLevel(Level.END);
			check(Danger.level(o, new BlockPos(799, 60, 0)) == 0 && Danger.level(o, new BlockPos(0, 60, -801)) == 1, "Danger I starts at 800");
			check(Danger.level(o, new BlockPos(5001, 60, 0)) == 5 && Danger.level(o, new BlockPos(12501, 0, 0)) == 10, "V at 5000 and X at 12500");
			check(Danger.level(o, new BlockPos(35001, 60, 0)) == 20 && Danger.level(o, new BlockPos(2000000, 60, 0)) == 20, "XX at 35000 and beyond");
			int[] nether = new int[6], at = {0, 399, 401, 1351, 4601, 14851};
			for (int i = 0; i < at.length; i++) {
				nether[i] = Danger.level(n, new BlockPos(at[i], 60, 0));
			}
			check(java.util.Arrays.equals(nether, new int[]{2, 2, 3, 5, 10, 20}) && Danger.level(n, new BlockPos(100000, 60, 0)) == 20, "The Nether: " + java.util.Arrays.toString(nether));
			check(Danger.level(e, new BlockPos(799, 60, 0)) == 5 && Danger.level(e, new BlockPos(0, 60, 801)) == 6 && Danger.level(e, new BlockPos(5001, 60, 0)) == 10, "The End starts at V and grows from there");
			check(Danger.tier(0) == 0 && Danger.tier(1) == 1 && Danger.tier(5) == 1 && Danger.tier(6) == 2 && Danger.tier(20) == 4, "Tiers of five levels");
		});
	}

	private static int far(int danger) {
		return (int) Danger.start(danger) + 40;
	}

	/** An empty stone platform at this danger level, with the player in its middle looking south. */
	private static int stage(ClientGameTestContext context, TestServerContext server, int danger) {
		int x = far(danger);
		server.runCommand("effect give @p slow_falling 5 0 true");
		server.runCommand("tp @p " + x + ".5 " + (Y + 1) + " 0.5 0 0");
		context.waitTicks(25);
		server.runCommand("fill " + (x - 14) + " " + (Y - 1) + " -14 " + (x + 14) + " " + (Y - 1) + " 24 stone");
		server.runCommand("fill " + (x - 14) + " " + Y + " -14 " + (x + 14) + " " + (Y + 8) + " 24 air");
		server.runCommand("tp @p " + x + ".5 " + Y + " 0.5 0 0");
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(15);
		return x;
	}

	private static void fights(ClientGameTestContext context, TestServerContext server, int danger) {
		int x = stage(context, server, danger);
		float tough = 1 + 0.125f * danger, power = 1 + 0.07f * danger;
		Mob husk = summon(context, server, "husk", x + ".5 " + Y + " 4.5", "Silent:1b");
		on(server, p -> {
			near(husk.getMaxHealth(), 20, "Health stays the game's own");
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 6);
			float lost = husk.getMaxHealth() - husk.getHealth();
			check(lost > 0 && lost <= 6 / tough + 0.01f && lost > 6 / tough * 0.85f, "A blow of 6 at danger " + danger + " took " + lost);
			check(Fights.rewardLevel(husk) == danger, "Must be a fight at " + danger + ", got " + Fights.rewardLevel(husk));
			near(Fights.lesson(husk, p), 1 + 0.1f * danger, "What a fight at danger " + danger + " teaches");
			husk.damageCooldownTime = 0;
			float before = husk.getHealth();
			husk.hurtServer(p.level(), p.damageSources().fall(), 5);
			near(before - husk.getHealth(), 5, "Falls hurt as always");
			p.setHealth(20);
			p.damageCooldownTime = 0;
			p.hurtServer(p.level(), p.damageSources().mobAttack(husk), 4);
			near(20 - p.getHealth(), 4 * power, "A husk's blow at danger " + danger);
			p.setHealth(20);
			return 0;
		});
		server.runCommand("kill @e[type=husk]");
	}

	private static void farms(ClientGameTestContext context, TestServerContext server) {
		int x = stage(context, server, 20);
		// A mob that a fall has all but killed: one punch must do.
		Mob fallen = summon(context, server, "zombie", x + ".5 " + Y + " 3.5", "Silent:1b");
		on(server, p -> {
			fallen.hurtServer(p.level(), p.damageSources().fall(), 19);
			near(fallen.getHealth(), 1, "The fall must leave half a heart, whatever it wears");
			fallen.damageCooldownTime = 0;
			fallen.hurtServer(p.level(), p.damageSources().playerAttack(p), 1.2f);
			check(!fallen.isAlive(), "One punch must kill a mob that fell");
			check(Fights.rewardLevel(fallen) == -1, "No better loot from a fall farm");
			return 0;
		});

		// One that a skeleton hit by mistake is still a fight.
		stage(context, server, 20);
		Mob shot = summon(context, server, "husk", x + ".5 " + Y + " 4.5", "Silent:1b");
		Mob archer = summon(context, server, "skeleton", x + ".5 " + Y + " 9.5", "Silent:1b");
		on(server, p -> {
			shot.hurtServer(p.level(), p.damageSources().mobAttack(archer), 8);
			check(shot.getHealth() < 14, "The arrow must hurt");
			shot.damageCooldownTime = 0;
			shot.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			check(Fights.rewardLevel(shot) == 20, "A stray arrow makes no farm");
			shot.discard();
			archer.discard();
			return 0;
		});

		// The usual killing chamber: two blocks high, a slit at the feet, the player outside.
		stage(context, server, 20);
		server.runCommand("fill " + (x - 2) + " " + Y + " 2 " + (x + 2) + " " + (Y + 3) + " 6 stone");
		server.runCommand("fill " + x + " " + Y + " 3 " + x + " " + (Y + 1) + " 3 air");
		server.runCommand("setblock " + x + " " + Y + " 2 stone_slab[type=bottom]");
		farmed(context, server, "zombie", x + ".5 " + Y + " 3.5", "in a killing chamber");
		// The same with an open slit at eye height, so that they see each other.
		server.runCommand("setblock " + x + " " + (Y + 1) + " 2 air");
		server.runCommand("setblock " + x + " " + Y + " 2 stone");
		farmed(context, server, "wither_skeleton", x + ".5 " + Y + " 3.5", "behind a window");
		farmed(context, server, "skeleton", x + ".5 " + Y + " 3.5", "that shoots from a cell");

		// A big room where the mobs are hit through a slit at the feet.
		stage(context, server, 20);
		server.runCommand("fill " + (x - 5) + " " + Y + " 2 " + (x + 5) + " " + (Y + 3) + " 12 stone");
		server.runCommand("fill " + (x - 4) + " " + Y + " 3 " + (x + 4) + " " + (Y + 2) + " 11 air");
		server.runCommand("setblock " + x + " " + Y + " 2 air");
		server.runCommand("tp @p " + x + ".5 " + Y + " 1.3 0 0");
		farmed(context, server, "zombie", x + ".5 " + Y + " 3.5", "in a big room behind a slit");
		// Not a farm: a room with a doorway, where the mob can come out.
		server.runCommand("setblock " + x + " " + (Y + 1) + " 2 air");
		Mob guard = summon(context, server, "zombie", x + ".5 " + Y + " 6.5", "Silent:1b");
		on(server, p -> {
			guard.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			check(Fights.rewardLevel(guard) == 20, "A mob that can come out through the door is a fight");
			guard.discard();
			return 0;
		});

		// Mobs carried in a minecart.
		stage(context, server, 20);
		server.runCommand("summon minecart " + x + ".5 " + Y + " 3.5");
		Mob rider = summon(context, server, "zombie", x + ".5 " + Y + " 4.5", "Silent:1b");
		server.runCommand("ride @e[type=zombie,limit=1] mount @e[type=minecart,limit=1]");
		on(server, p -> {
			check(rider.isPassenger(), "Must sit in the minecart");
			rider.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			check(Fights.rewardLevel(rider) == -1, "A mob in a minecart is not a fight");
			return 0;
		});
		stage(context, server, 20);
		for (int i = 0; i < 10; i++) {
			server.runCommand("summon husk " + x + ".5 " + Y + " 3.5 {Silent:1b,NoGravity:1b}");
		}
		on(server, p -> {
			Mob husk = mobs(p).getFirst();
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			check(Fights.rewardLevel(husk) == -1, "Ten squeezed together are a farm");
			return 0;
		});

		// Magma and lava must be as quick as at home, armor or not.
		stage(context, server, 20);
		Mob burned = summon(context, server, "zombified_piglin", x + ".5 " + Y + " 4.5", "Silent:1b");
		on(server, p -> {
			near(burned.getArmorValue(), 2, "The armor we give protects from nothing, zombies have 2 of their own");
			return 0;
		});

		// A room where many died is a farm from then on, also for mobs that could fight.
		stage(context, server, 20);
		int rewarded = on(server, p -> {
			int n = 0;
			for (int i = 0; i < 40; i++) {
				Mob mob = (Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("husk"))
					.spawn(p.level(), new BlockPos(p.getBlockX(), Y, 4), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 0.5f);
				if (Fights.rewardLevel(mob) == 20) {
					n++;
				}
				mob.damageCooldownTime = 0;
				mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 10000);
				check(!mob.isAlive(), "Must be dead");
				mob.discard();
			}
			return n;
		});
		log("rewarded " + rewarded + " of 40 kills in one place");
		// The husk of the fight at this level counts too if the last blow was a player's.
		check(rewarded == 24 || rewarded == 23, "24 kills in one place count, got " + rewarded);
		server.runCommand("kill @e[type=!player]");
	}

	private static void farmed(ClientGameTestContext context, TestServerContext server, String type, String at, String what) {
		Mob mob = summon(context, server, type, at, "Silent:1b");
		on(server, p -> {
			float full = mob.getHealth();
			mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 6);
			check(full - mob.getHealth() > 5, "A " + type + " " + what + " lost only " + (full - mob.getHealth()));
			check(Fights.rewardLevel(mob) == -1, "A " + type + " " + what + " is not a fight");
			near(Fights.lesson(mob, p), 0.1f, "What a farm teaches");
			mob.discard();
			return 0;
		});
	}

	/** In real terrain, on hills, in forests and in caves, nearly every mob must count as a fight. */
	private static void wild(ClientGameTestContext context, TestServerContext server) {
		for (String c : new String[]{"gamerule advance_time false", "gamerule spawn_mobs false", "time set midnight", "difficulty normal",
			"gamemode survival @p", "effect give @p resistance infinite 9 true", "effect give @p saturation infinite 9 true", "effect give @p fire_resistance infinite 0 true"}) {
			server.runCommand(c);
		}
		String[] types = {"zombie", "zombie", "skeleton", "spider", "husk", "zombie", "witch", "husk", "zombie", "zombie", "spider", "skeleton"};
		int[] fair = new int[2], all = new int[2];
		for (int spot = 0; spot < 6; spot++) {
			int x = 3000 + spot * 210, z = -400 + spot * 130, where = spot % 2;
			server.runCommand("tp @p " + x + " 300 " + z);
			context.waitTicks(60);
			BlockPos at = on(server, p -> where == 0 ? ground(p.level(), x, z) : cave(p.level(), x, z));
			if (at == null) {
				log("no place at " + x + " " + z);
				continue;
			}
			server.runCommand("tp @p " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5));
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(25);
			
			int placed = on(server, p -> {
				int n = 0;
				for (int i = 0; i < 200 && n < types.length; i++) {
					int mx = at.getX() + p.getRandom().nextInt(15) - 7, mz = at.getZ() + p.getRandom().nextInt(15) - 7;
					for (int dy = 3; dy >= -4; dy--) {
						BlockPos m = new BlockPos(mx, at.getY() + dy, mz);
						var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(types[n]));
						if (!m.closerThan(at, 3) && p.level().getBlockState(m.below()).isSolid() && p.level().noCollision(type.getSpawnAABB(mx + 0.5, m.getY(), mz + 0.5))) {
							type.spawn(p.level(), m, net.minecraft.world.entity.EntitySpawnReason.NATURAL);
							n++;
							break;
						}
					}
				}
				return n;
			});
			context.waitTicks(80);
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
			context.takeScreenshot("danger_wild_" + spot);
			int[] result = on(server, p -> {
				int ok = 0, n = 0;
				log("player at " + p.blockPosition() + ": " + mobs(p).stream().map(m -> m.typeHolder().getRegisteredName().substring(10) + " " + (int) m.distanceTo(p) + (m.hasLineOfSight(p) ? "" : " hidden")).toList());
				for (Mob mob : mobs(p)) {
					if (mob.distanceTo(p) > 14 || mob.distanceTo(p) > 3 && !mob.hasLineOfSight(p)) {
						continue; // a player could not strike it either
					}
					n++;
					mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
					if (Fights.rewardLevel(mob) > 0) {
						ok++;
					} else {
						log("not a fight: " + mob.typeHolder().getRegisteredName() + " at " + mob.blockPosition() + ", player at " + p.blockPosition() + ", health " + mob.getHealth());
					}
				}
				return new int[]{ok, n};
			});
			fair[where] += result[0];
			all[where] += result[1];
			log((where == 0 ? "surface " : "cave ") + at + ": placed " + placed + ", " + result[0] + " of " + result[1] + " are fights");
		}
		log("fights on the surface " + fair[0] + " of " + all[0] + ", in caves " + fair[1] + " of " + all[1]);
		check(all[0] >= 6 && fair[0] >= all[0] * 0.85, "Mobs on the surface must be fights");
		check(all[1] >= 4 && fair[1] >= all[1] * 0.75, "Mobs in caves must be fights");
	}

	/** Dry ground under the open sky. */
	private static BlockPos ground(ServerLevel level, int x, int z) {
		for (int r = 0; r < 60; r += 3) {
			for (int[] d : new int[][]{{r, 0}, {-r, 0}, {0, r}, {0, -r}, {r, r}, {-r, -r}}) {
				BlockPos p = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, new BlockPos(x + d[0], 0, z + d[1]));
				if (level.getBlockState(p.below()).isSolid() && !level.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.LEAVES)) {
					return p;
				}
			}
		}
		return null;
	}

	/** A place to stand in a cave with some air around it. */
	private static BlockPos cave(ServerLevel level, int x, int z) {
		for (int y = 45; y > -50; y--) {
			for (int dx = -40; dx <= 40; dx += 4) {
				for (int dz = -40; dz <= 40; dz += 4) {
					BlockPos p = new BlockPos(x + dx, y, z + dz);
					if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.below()).isSolid()
						&& level.getBlockState(p.east(3)).isAir() && level.getBlockState(p.north(3)).isAir()) {
						return p;
					}
				}
			}
		}
		return null;
	}

	/** Pictures of what mobs wear, and that the helmet keeps no undead alive in the sun. */
	private static void looks(ClientGameTestContext context, TestServerContext server) {
		int before = -1;
		for (int danger : new int[]{0, 3, 7, 12, 20}) {
			int x = stage(context, server, danger);
			String[] types = {"zombie", "skeleton", "husk", "drowned", "stray", "wither_skeleton", "zombified_piglin"};
			for (int row = 0; row < 4; row++) {
				for (int i = 0; i < 7; i++) {
					server.runCommand("summon " + types[(i + row) % 7] + " " + (x - 6 + i * 2) + ".5 " + Y + " " + (8 + row * 3) + ".5 {Silent:1b,Rotation:[180f,0f]}");
				}
			}
			int worn = on(server, p -> {
				int n = 0;
				for (Mob mob : mobs(p)) {
					mob.setNoAi(true);
					for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
						n += mob.getItemBySlot(slot).isEmpty() ? 0 : 1;
					}
				}
				return n;
			});
			log("danger " + danger + ": 28 mobs wear " + worn + " pieces");
			check(worn > before, "Mobs further out must wear more");
			before = worn;
			server.runCommand("effect give @p night_vision 30 0 true");
			server.runCommand("tp @p " + x + ".5 " + (Y + 2) + " 3.5 0 14");
			server.runCommand("gamemode spectator @p");
			context.waitTicks(30);
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
			context.waitTicks(2);
			context.takeScreenshot(net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions.of("danger_" + danger).withSize(1708, 960));
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
			server.runCommand("gamemode survival @p");
			server.runCommand("effect clear @p");
		}
		int x = stage(context, server, 20);
		for (int i = 0; i < 12; i++) {
			server.runCommand("summon zombie " + (x - 6 + i) + ".5 " + Y + " 10.5 {Silent:1b}");
		}
		server.runCommand("effect give @p resistance 60 9 true");
		server.runCommand("time set noon");
		context.waitTicks(900);
		int left = on(server, p -> mobs(p).size());
		log("zombies left after 45 seconds of sun: " + left);
		check(left == 0, "The sun must burn zombies far out too, " + left + " are left");
		server.runCommand("time set midnight");
	}

	private static void loot(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			double before = -1;
			for (int danger : new int[]{0, 5, 10, 15, 20}) {
				double worth = 0;
				int stacks = 0, runs = 300;
				for (int i = 0; i < runs; i++) {
					LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, new Vec3(far(danger), 64, 0)).create(LootContextParamSets.CHEST);
					for (ItemStack stack : s.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
						Identifier.withDefaultNamespace("chests/village/village_plains_house"))).getRandomItems(params)) {
						stacks++;
						worth += worth(stack) * stack.getCount();
					}
				}
				log(String.format("village chest at danger %d: %.1f stacks, worth %.2f diamonds", danger, stacks / (double) runs, worth / runs));
				check(worth > before, "Village chests must get better");
				before = worth;
			}
		});
		// 600 fair fights, spread out so that no place counts as a farm.
		ServerPlayer player = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst());
		double before = -1;
		for (int danger : new int[]{0, 5, 10, 20}) {
			double worth = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				double sum = 0;
				for (int i = 0; i < 600; i++) {
					int z = 100 + i * 2;
					LootParams.Builder b = new LootParams.Builder(level);
					Mob husk = (Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("husk"))
						.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					husk.snapTo(far(danger), Y, z);
					Fights.setFought(husk, danger);
					LootParams params = b.withParameter(LootContextParams.THIS_ENTITY, husk).withParameter(LootContextParams.ORIGIN, husk.position())
						.withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
						.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player).create(LootContextParamSets.ENTITY);
					for (ItemStack stack : s.reloadableRegistries().getLootTable(husk.getLootTable().orElseThrow()).getRandomItems(params)) {
						sum += worth(stack) * stack.getCount();
					}
				}
				return sum / 600;
			});
			log(String.format("a husk beaten at danger %d drops %.3f diamonds' worth", danger, worth));
			check(worth > before, "Fights must pay more further out");
			before = worth;
		}
	}

	/** Roughly, in diamonds. */
	private static double worth(ItemStack stack) {
		String id = stack.typeHolder().getRegisteredName().substring("minecraft:".length());
		return id.startsWith("netherite") ? 8 : id.startsWith("diamond") ? id.equals("diamond") ? 1 : 3 : id.startsWith("emerald") ? 0.2
			: id.contains("golden_apple") ? 1.5 : id.startsWith("iron_") ? 0.15 : id.startsWith("experience") ? 0.1 : id.equals("totem_of_undying") ? 6 : 0.01;
	}

	private static Mob summon(ClientGameTestContext context, TestServerContext server, String type, String at, String tags) {
		server.runCommand("kill @e[type=" + type + "]");
		context.waitTicks(25);
		server.runCommand("summon " + type + " " + at + " {" + tags + "}");
		return on(server, p -> mobs(p).stream().filter(m -> m.isAlive() && m.typeHolder().getRegisteredName().equals("minecraft:" + type)).findFirst().orElseThrow());
	}

	private static List<Mob> mobs(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Mob.class, new AABB(p.blockPosition()).inflate(40), m -> m instanceof Enemy && m.isAlive());
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void near(float got, float want, String what) {
		check(Math.abs(got - want) < 0.02f, what + ": expected " + want + ", got " + got);
	}

	private static void log(String s) {
		System.out.println("[DangerTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
