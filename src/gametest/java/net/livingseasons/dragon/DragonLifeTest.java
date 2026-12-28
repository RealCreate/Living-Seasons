package net.livingseasons.dragon;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.test.DragonTest;
import net.livingseasons.test.SmokeTest;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static net.livingseasons.test.DragonTest.on;

/**
 * How dragons behave around their owner: resting, following, defending, turning, standing on slopes, and being clicked
 * from anywhere. LS_PART=acts (the default) checks it. LS_PART=looks only takes pictures, LS_SCENES picks from fold,
 * rest, slope, air, first, gesture and breath, and LS_WHO from dragon and elder. LS_PART=film takes the frames of a film
 * over real land, with the scenes home, sky and ride. LS_PART=deeds earns the advancements about all this.
 */
public class DragonLifeTest implements FabricClientGameTest {
	private static final int Y = 191;
	/** How near the camera goes. */
	private static final double CLOSE = 0.6;
	private static final String PART = System.getenv().getOrDefault("LS_PART", "acts");
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", "fold|rest|slope|air|first|gesture|breath");
	private static final String WHO = System.getenv().getOrDefault("LS_WHO", "dragon|elder");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if (PART.equals("film")) {
			film(context);
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamerule mob_griefing false",
				"time set 4000", "weather clear", "season set summer", "difficulty normal", "forceload add -64 -64 64 64", "gamemode creative @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(60);
			ground(context, server, z -> 0);
			server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
			context.waitTicks(40);
			if (PART.equals("looks")) {
				looks(context, server);
			} else if (PART.equals("deeds")) {
				deeds(context, server);
			} else {
				acts(context, server);
			}
		}
	}

	/** Even ground, or ground that rises with z. */
	private static void ground(ClientGameTestContext context, TestServerContext server, java.util.function.IntUnaryOperator high) {
		on(server, p -> {
			for (BlockPos b : BlockPos.betweenClosed(-40, Y - 8, -40, 40, Y + 12, 60)) {
				int top = Y - 1 + high.applyAsInt(b.getZ());
				p.level().setBlock(b, (b.getY() < top ? Blocks.STONE : b.getY() == top ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
			}
			return 0;
		});
		context.waitTicks(5);
	}

	// --- Pictures ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1066, 600);
		context.runOnClient(mc -> mc.options.renderDistance().set(6));
		ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
		for (String who : WHO.split("\\|")) {
			boolean elder = who.equals("elder");
			double far = elder ? 1 : 0.62;
			if (SCENES.contains("fold")) {
				place(context, server, elder, 0);
				view(context, who + "_fold_side", 90, 25 * far, 8 * far, -2 * far);
				view(context, who + "_fold_quarter", 42, 24 * far, 8 * far, 2 * far);
				view(context, who + "_fold_behind", 145, 28 * far, 12 * far, -2 * far);
				view(context, who + "_fold_above", 120, 9 * far, 30 * far, -2 * far);
			}
			if (SCENES.contains("rest")) {
				place(context, server, elder, 0);
				for (int[] r : new int[][]{{1, 1}, {200, 2}, {1600, 3}}) {
					on(server, p -> {
						dragon(p).setInSittingPose(true);
						dragon(p).resting = r[0];
						return 0;
					});
					context.waitTicks(r[1] == 3 ? 60 : 25);
					view(context, who + "_rest" + r[1] + "_side", 80, 24 * far, 6 * far, 0);
					view(context, who + "_rest" + r[1] + "_front", 28, 22 * far, 7 * far, 3 * far);
				}
			}
			if (SCENES.contains("slope")) {
				ground(context, server, z -> Math.floorDiv(z, elder ? 3 : 2));
				place(context, server, elder, 0);
				view(context, who + "_slope_up", 85, 24 * far, 4 * far, 0);
				on(server, p -> {
					DragonTest.still(dragon(p), 180);
					return 0;
				});
				context.waitTicks(15);
				view(context, who + "_slope_down", 60, 24 * far, 6 * far, 0);
				on(server, p -> {
					DragonTest.still(dragon(p), 90);
					return 0;
				});
				context.waitTicks(15);
				view(context, who + "_slope_across", 20, 24 * far, 6 * far, 0);
				ground(context, server, z -> 0);
			}
			if (SCENES.contains("air")) {
				place(context, server, elder, 14);
				double[][] from = {{90, 34, 3}, {40, 34, 3}, {150, 34, 10}, {60, 20, 32}};
				for (int i = 0; i < 8; i++) {
					double[] f = from[i % 4];
					view(context, who + "_air_" + i, f[0], f[1] * far, f[2] * far, 0, 3);
				}
			}
			if (SCENES.contains("first")) {
				DragonTest.look = null;
				place(context, server, elder, 0);
				on(server, p -> {
					p.setGameMode(GameType.CREATIVE);
					Dragon d = dragon(p);
					d.setNoAi(false);
					d.setNoGravity(false);
					p.forceSetRotation(0, false, 8, false);
					check(p.startRiding(d, true, true), "To sit on it");
					return 0;
				});
				context.waitTicks(30);
				context.takeScreenshot(who + "_first_ground");
				context.runOnClient(mc -> mc.player.setXRot(45));
				context.waitTicks(10);
				context.takeScreenshot(who + "_first_down");
				context.runOnClient(mc -> mc.player.setXRot(5));
				context.getInput().holdKeyFor(o -> o.keyJump, 40);
				context.getInput().holdKeyFor(o -> o.keyUp, 20);
				context.takeScreenshot(who + "_first_air");
				context.getInput().pressKey(InputConstants.KEY_R);
				context.waitTicks(20);
				context.takeScreenshot(who + "_first_breath_0");
				context.waitTicks(25);
				context.takeScreenshot(who + "_first_breath_1");
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				context.waitTicks(10);
				context.takeScreenshot(who + "_third");
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}
			if (SCENES.contains("gesture")) {
				place(context, server, elder, 0);
				DragonTest.look = new double[]{30, 22 * far, 6 * far, 0, 3 * far};
				for (int g = Gesture.TILT; g <= Gesture.GREET; g++) {
					int what = g;
					context.runOnClient(mc -> mc.level.getEntitiesOfClass(Dragon.class, mc.player.getBoundingBox().inflate(100)).forEach(d -> {
						d.begin(what);
						d.gestureSide = 1;
					}));
					context.waitTicks(Gesture.ticks(g) * 4 / 10);
					DragonTest.clear(context, who + "_gesture_" + g);
					context.waitTicks(Gesture.ticks(g) * 6 / 10 + 2);
				}
			}
			if (SCENES.contains("breath")) {
				for (int air : new int[]{0, 14}) {
					server.runCommand("time set " + (air > 0 ? 18000 : 4000)); // by night the light shows
					place(context, server, elder, air);
					DragonTest.look = new double[]{66, 40 * far, 9 * far, 0, 18 * far};
					context.waitTicks(10);
					on(server, p -> dragon(p).breathe());
					int at = 0;
					for (int t : elder ? new int[]{14, 22, 27, 33, 55, 85, 98} : new int[]{8, 20, 35}) {
						context.waitTicks(t - at - 1);
						at = t;
						DragonTest.clear(context, who + "_breath_" + (air > 0 ? "air_" : "") + t);
					}
				}
			}
			DragonTest.look = null;
		}
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
	}

	private static void place(ClientGameTestContext context, TestServerContext server, boolean elder, double high) {
		DragonTest.look = null;
		on(server, p -> {
			clean(p);
			p.setGameMode(GameType.SPECTATOR);
			p.teleportTo(0.5, Y + 8, -20);
			Dragon d = make(p, elder, elder ? 0 : 1.4f, 0.5, Y + high, 0.5);
			DragonTest.still(d, 0);
			d.setFlying(high > 0);
			return 0;
		});
		context.waitTicks(25);
	}

	private static void view(ClientGameTestContext context, String name, double turn, double far, double high, double ahead) {
		view(context, name, turn, far, high, ahead, 12);
	}

	private static void view(ClientGameTestContext context, String name, double turn, double far, double high, double ahead, int wait) {
		DragonTest.look = new double[]{turn, far * CLOSE, 2 + (high - 2) * CLOSE, 0, ahead};
		context.waitTicks(wait);
		DragonTest.clear(context, name);
	}

	/** One picture for every tick, 20 a second are true speed. */
	private static void film(ClientGameTestContext context) {
		String scenes = System.getenv().getOrDefault("LS_SCENES", "home|sky|ride");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamerule mob_griefing false",
				"weather clear", "season set summer", "difficulty normal", "gamemode spectator @p", "time set 2500"}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			BlockPos open = on(server, p -> {
				var found = p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.PLAINS) || b.is(net.minecraft.world.level.biome.Biomes.MEADOW), p.blockPosition(), 4000, 32, 64);
				BlockPos at = (found == null ? p.blockPosition() : found.getFirst()).offset(48, 0, 48);
				p.teleportTo(at.getX(), 160, at.getZ());
				return at;
			});
			context.waitTicks(200);
			// A smooth meadow, so that nothing stands in front of the camera.
			int y = on(server, p -> {
				int top = DragonTest.ground(p, open.getX(), open.getZ()) + 1;
				for (BlockPos b : BlockPos.betweenClosed(open.getX() - 34, top - 4, open.getZ() - 34, open.getX() + 34, top + 24, open.getZ() + 40)) {
					p.level().setBlock(b, (b.getY() < top ? b.getY() < top - 1 ? Blocks.DIRT : Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
				}
				p.teleportTo(open.getX(), top + 6, open.getZ() - 15);
				return top;
			});
			context.getInput().pressKey(o -> o.keyToggleGui);
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
			if (scenes.contains("home")) {
				on(server, p -> {
					Dragon d = make(p, false, 1.4f, open.getX() + 0.5, y, open.getZ() + 0.5);
					d.setKind(DragonKind.FROST);
					DragonTest.still(d, 0);
					return 0;
				});
				DragonTest.look = new double[]{35, 7, 2.6, 0.22, 1};
				context.waitTicks(30);
				gesture(context, Gesture.TILT, 50);
				gesture(context, Gesture.WAG, 40);
				gesture(context, Gesture.STRETCH, 72);
				rest(server, 1);
				DragonTest.roll(context, 30);
				gesture(context, Gesture.TILT, 46);
				rest(server, 200);
				gesture(context, Gesture.YAWN, 52);
				rest(server, 1600);
				DragonTest.roll(context, 70);
				on(server, p -> {
					clean(p);
					return 0;
				});
			}
			if (scenes.contains("sky")) {
				on(server, p -> {
					Dragon d = make(p, true, 0, open.getX() + 0.5, y, open.getZ() + 0.5);
					DragonTest.still(d, 0);
					return 0;
				});
				DragonTest.look = new double[]{60, 24, 6, 0.4, 2};
				context.waitTicks(30);
				DragonTest.roll(context, 60);
				on(server, p -> {
					Dragon d = dragon(p);
					d.setFlying(true);
					d.snapTo(d.getX(), y + 9, d.getZ(), 0, 0);
					return 0;
				});
				DragonTest.look = new double[]{40, 30, 6, 0.8, 0};
				context.waitTicks(20);
				DragonTest.roll(context, 110);
				on(server, p -> {
					clean(p);
					return 0;
				});
			}
			DragonTest.look = null;
			if (scenes.contains("ride")) {
				on(server, p -> {
					Dragon d = make(p, true, 0, open.getX() + 0.5, y, open.getZ() + 20.5);
					d.snapTo(d.getX(), d.getY(), d.getZ(), 180, 0);
					d.setYBodyRot(180);
					p.setGameMode(GameType.CREATIVE);
					p.forceSetRotation(180, false, 2, false);
					check(p.startRiding(d, true, true), "To sit on it");
					return 0;
				});
				context.waitTicks(30);
				DragonTest.rolling = true;
				context.getInput().holdKey(o -> o.keyUp);
				context.waitTicks(20);
				context.getInput().holdKeyFor(o -> o.keyJump, 65);
				DragonTest.steer = new float[]{0.8f, 0.05f};
				context.waitTicks(40);
				DragonTest.steer = new float[]{-0.2f, 0.2f};
				context.getInput().pressKey(InputConstants.KEY_R);
				context.waitTicks(95);
				DragonTest.rolling = false;
				DragonTest.steer = new float[]{0, 0};
				context.getInput().releaseKey(o -> o.keyUp);
			}
			context.getInput().pressKey(o -> o.keyToggleGui);
			context.runOnClient(mc -> mc.options.renderDistance().set(5));
		}
	}

	private static void rest(TestServerContext server, int ticks) {
		on(server, p -> {
			dragon(p).setInSittingPose(true);
			dragon(p).resting = ticks;
			return 0;
		});
	}

	private static void gesture(ClientGameTestContext context, int what, int ticks) {
		context.runOnClient(mc -> mc.level.getEntitiesOfClass(Dragon.class, mc.player.getBoundingBox().inflate(100)).forEach(d -> d.begin(what)));
		DragonTest.roll(context, ticks);
	}

	// --- What it does ---

	private static void acts(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1066, 600);
		on(server, p -> {
			SkillData data = SkillData.EMPTY;
			for (Skill s : Skill.values()) {
				data = data.withPassed(s, 4).withXp(s, Leveling.totalXpFor(80));
			}
			Skills.set(p, data);
			return 0;
		});
		List<String> wrong = new java.util.ArrayList<>();
		for (boolean elder : WHO.equals("elder") ? new boolean[]{true} : WHO.equals("dragon") ? new boolean[]{false} : new boolean[]{false, true}) {
			for (Act act : new Act[]{DragonLifeTest::follow, DragonLifeTest::stayAndDefend, DragonLifeTest::touch, DragonLifeTest::turn, DragonLifeTest::feet}) {
				try {
					act.play(context, server, elder);
				} catch (AssertionError e) {
					// The others don't depend on it, so one run shows everything that is wrong.
					log("FAILED: " + e.getMessage());
					wrong.add(e.getMessage());
					ground(context, server, z -> 0);
				}
			}
			log((elder ? "elder" : "dragon") + " done");
		}
		check(wrong.isEmpty(), String.join("; ", wrong));
	}

	/** Every advancement about dragons at rest and in a fight can be earned. */
	private static void deeds(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			clean(p);
			p.setGameMode(GameType.SURVIVAL);
			p.teleportTo(0.5, Y, 0.5);
			for (int i = 0; i < 3; i++) {
				make(p, false, 0.6f, -9 + 9 * i, Y, 10).order(p);
			}
			Dragon hurt = dragon(p);
			hurt.setHealth(10);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_BEEF, 8));
			hurt.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			check(tally(p, "dragon_healed") > 5, "Food must count as healing, not " + tally(p, "dragon_healed"));
			Mob husk = husk(p, 2.5, 3);
			husk.doHurtTarget(p.level(), p);
			return 0;
		});
		for (int i = 0; i < 40 && on(server, p -> tally(p, "dragon_guarded")) == 0; i++) {
			context.waitTicks(10);
		}
		check(on(server, p -> tally(p, "dragon_guarded")) == 1, "A dragon must get the one that hurt its owner");
		check(on(server, p -> tally(p, "dragon_asleep")) == 0, "Nobody sleeps yet");
		on(server, p -> {
			p.setGameMode(GameType.CREATIVE);
			return 0;
		});
		for (int i = 0; i < 25 && on(server, p -> tally(p, "dragon_asleep")) == 0; i++) {
			context.waitTicks(100);
		}
		log("asleep " + on(server, p -> tally(p, "dragon_asleep")) + ", resting " + on(server, p -> tally(p, "max/dragons_resting")));
		check(on(server, p -> tally(p, "dragon_asleep")) == 1, "A sleeping dragon must count");
		check(on(server, p -> tally(p, "max/dragons_resting")) == 3, "All three must count as lying");
		server.runCommand("time set 14000");
		server.runCommand("setblock 0 " + Y + " 1 minecraft:red_bed[part=head,facing=south]");
		server.runCommand("setblock 0 " + Y + " 0 minecraft:red_bed[part=foot,facing=south]");
		context.waitTicks(20);
		log("bed: " + on(server, p -> {
			BlockPos bed = new BlockPos(0, Y, 1);
			var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(bed), net.minecraft.core.Direction.UP, bed, false);
			p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
			return p.isSleeping();
		}));
		context.waitTicks(50);
		check(on(server, p -> tally(p, "slept_dragon")) == 1, "A night beside them must count");
		on(server, p -> {
			if (p.isSleeping()) {
				p.stopSleeping();
			}
			clean(p);
			p.setGameMode(GameType.CREATIVE);
			Dragon d = make(p, true, 3, 0.5, Y, -20);
			p.teleportTo(0.5, Y, -18);
			p.startRiding(d, true, true);
			husk(p, 0.5, 8);
			return 0;
		});
		context.waitTicks(20);
		for (int i = 0; i < 4 && on(server, p -> tally(p, "elder_breath")) == 0; i++) {
			on(server, p -> {
				if (!husks(p).isEmpty()) {
					p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, husks(p).getFirst().getBoundingBox().getCenter());
				}
				return dragon(p).breathe();
			});
			context.waitTicks(150);
		}
		check(on(server, p -> tally(p, "elder_breath")) == 1, "The breath of the elder dragon must count");
		for (String id : new String[]{"wings/nap", "wings/bedtime", "wings/pile", "wings/guarded"}) {
			check(on(server, p -> p.getAdvancements().getOrStartProgress(p.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("livingseasons", id))).isDone()), id + " must be earned");
		}
		log("deeds done");
	}

	private static int tally(ServerPlayer p, String stat) {
		return net.livingseasons.deeds.Deeds.count(p, stat);
	}

	private static Mob husk(ServerPlayer p, double x, double z) {
		Mob husk = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("husk")).create(p.level(), EntitySpawnReason.COMMAND);
		husk.snapTo(x, Y, z, 0, 0);
		husk.setPersistenceRequired();
		p.level().addFreshEntity(husk);
		return husk;
	}

	private interface Act {
		void play(ClientGameTestContext context, TestServerContext server, boolean elder);
	}

	private static void stayAndDefend(ClientGameTestContext context, TestServerContext server, boolean elder) {
		stay(context, server, elder);
		defend(context, server, elder);
	}

	/** It comes along, but keeps its distance, and lies down by itself when you stay. */
	private static void follow(ClientGameTestContext context, TestServerContext server, boolean elder) {
		on(server, p -> {
			clean(p);
			p.setGameMode(GameType.CREATIVE); // nobody follows a spectator
			p.teleportTo(0.5, Y, -30);
			make(p, elder, 1.4f, 0.5, Y, -20);
			return 0;
		});
		context.waitTicks(20);
		double size = on(server, p -> (double) dragon(p).size());
		on(server, p -> {
			p.teleportTo(0.5, Y, 25);
			return 0;
		});
		double least = 100;
		for (int i = 0; i < 40; i++) {
			context.waitTicks(10);
			least = Math.min(least, on(server, p -> (double) dragon(p).distanceTo(p)));
		}
		double end = on(server, p -> (double) dragon(p).distanceTo(p));
		log("size " + size + ": it came to " + end + ", nearest " + least);
		check(end < 9 + 9 * size, "It must come along, not stay " + end + " away");
		check(least > 2 + 2 * size, "It must not stand on its owner, but was only " + least + " away");
		for (int i = 0; i < 40 && on(server, p -> dragon(p).resting() == Dragon.UP); i++) {
			context.waitTicks(20);
		}
		check(on(server, p -> dragon(p).resting() != Dragon.UP), "It must settle down when its owner stays in one place");
	}

	/** Told to stay, it stays, whatever its owner does. */
	private static void stay(ClientGameTestContext context, TestServerContext server, boolean elder) {
		Vec3 at = on(server, p -> {
			clean(p);
			p.teleportTo(0.5, Y, -30);
			Dragon d = make(p, elder, 1.4f, 0.5, Y, -20);
			d.order(p);
			return d.position();
		});
		context.waitTicks(20);
		check(on(server, p -> dragon(p).resting() == Dragon.SITTING), "It must sit first");
		on(server, p -> {
			p.teleportTo(0.5, Y, 50);
			return 0;
		});
		context.waitTicks(220);
		on(server, p -> {
			Dragon d = dragon(p);
			check(d.resting() == Dragon.LYING, "Then it must lie, not " + d.resting());
			check(d.position().distanceTo(at) < 1.5, "And stay, not go from " + at + " to " + d.position());
			return 0;
		});
	}

	/** Lying down, it still jumps up when a mob hurts its owner, and goes back afterwards. */
	private static void defend(ClientGameTestContext context, TestServerContext server, boolean elder) {
		Vec3 at = on(server, p -> {
			p.setGameMode(GameType.SURVIVAL);
			p.setHealth(p.getMaxHealth());
			p.teleportTo(0.5, Y, 5);
			Dragon d = dragon(p);
			Mob husk = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("husk")).create(p.level(), EntitySpawnReason.COMMAND);
			husk.snapTo(3, Y, 7, 0, 0);
			husk.setPersistenceRequired();
			p.level().addFreshEntity(husk);
			husk.doHurtTarget(p.level(), p);
			check(p.getLastHurtByMob() == husk, "The husk must hurt its owner");
			return d.position();
		});
		boolean charged = false;
		int won = 0;
		for (int i = 0; i < 40 && won == 0; i++) {
			context.waitTicks(10);
			charged |= on(server, p -> dragon(p).getTarget() != null);
			won = on(server, p -> husks(p).isEmpty()) ? i + 1 : 0;
		}
		check(charged && won > 0, "It must go for the husk (" + charged + ") and win (" + won + ")");
		int back = 0;
		for (int i = 0; i < 40 && back == 0; i++) {
			context.waitTicks(10);
			back = on(server, p -> dragon(p).position().distanceTo(at) < 4 && dragon(p).resting() != Dragon.UP) ? i + 1 : 0;
		}
		log("won after " + won / 2f + " s, lay down again after " + back / 2f + " s");
		check(back > 0, "It must go back to its place, not to " + on(server, p -> dragon(p).position() + " " + dragon(p).resting()) + " from " + at);
		check(on(server, p -> dragon(p).isOrderedToSit()), "And still know that it has to stay");
	}

	private static List<net.minecraft.world.entity.monster.Monster> husks(ServerPlayer p) {
		return p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, p.getBoundingBox().inflate(60), Entity::isAlive);
	}

	/** A click on its neck, tail or flank gets you on, with the real key. */
	private static void touch(ClientGameTestContext context, TestServerContext server, boolean elder) {
		int got = 0;
		for (double turn : new double[]{0, 90, 180, 135}) {
			double size = on(server, p -> {
				clean(p);
				p.setGameMode(GameType.SURVIVAL);
				Dragon d = make(p, elder, 1.4f, 0.5, Y, 5);
				DragonTest.still(d, 0);
				return (double) d.size();
			});
			context.waitTicks(10);
			// Beside its head, its flank and its tail, looking slightly up at it.
			double far = turn == 0 ? 5.2 * size : turn == 90 ? 3.2 * size + 1 : 4.5 * size;
			Vec3 to = new Vec3(0.5, Y, 5), from = to.add(Vec3.directionFromRotation(0, (float) turn).scale(far));
			Vec3 way = to.add(0, 1.3 * size, 0).subtract(from.add(0, 1.62, 0));
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %d %.2f %.1f %.1f", from.x, Y, from.z, Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG, Mth.atan2(-way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG));
			context.waitTicks(10);
			context.takeScreenshot((elder ? "elder" : "dragon") + "_card_" + (int) turn);
			context.getInput().pressKey(o -> o.keyUse);
			context.waitTicks(8);
			boolean on = on(server, p -> p.getVehicle() == dragon(p));
			log("click from " + turn + " degrees, " + far + " blocks off: " + on);
			got += on ? 1 : 0;
			on(server, p -> {
				p.stopRiding();
				return 0;
			});
		}
		check(got == 4, "A click must get you on from every side, not only " + got + " of 4");
	}

	/** However fast its rider looks around, it turns no faster than it can. */
	private static void turn(ClientGameTestContext context, TestServerContext server, boolean elder) {
		on(server, p -> {
			clean(p);
			Dragon d = make(p, elder, 1.4f, 0.5, Y, 5);
			p.forceSetRotation(0, false, 0, false);
			check(p.startRiding(d, true, true), "To sit on it");
			return 0;
		});
		context.waitTicks(20);
		for (boolean air : new boolean[]{false, true}) {
			if (air) {
				context.getInput().holdKeyFor(o -> o.keyJump, 30);
			}
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(20);
			float[] yaw = {context.computeOnClient(mc -> mc.player.getVehicle().getYRot())};
			context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 170));
			float most = 0, jump = 0, last = 0;
			int ticks = 0;
			float left = 170;
			while (left > 12 && ticks < 200) {
				context.waitTicks(1);
				ticks++;
				float now = context.computeOnClient(mc -> mc.player.getVehicle().getYRot());
				float step = Mth.wrapDegrees(now - yaw[0]);
				yaw[0] = now;
				most = Math.max(most, Math.abs(step));
				jump = Math.max(jump, Math.abs(step - last));
				last = step;
				left = context.computeOnClient(mc -> Math.abs(Mth.wrapDegrees(mc.player.getYRot() - mc.player.getVehicle().getYRot())));
			}
			context.getInput().releaseKey(o -> o.keyUp);
			log((air ? "in the air" : "on foot") + ": turned around in " + ticks / 20f + " s, at most " + most + " degrees a tick, speeding up by " + jump);
			check(most < 8 && jump < 2.5, "It must turn smoothly");
			check(ticks < 110, "But it must get around");
		}
		on(server, p -> {
			p.stopRiding();
			return 0;
		});
	}

	/** On steps every foot is on its own height, and the body lies along the slope. */
	private static void feet(ClientGameTestContext context, TestServerContext server, boolean elder) {
		ground(context, server, z -> Math.floorDiv(z, elder ? 3 : 2));
		on(server, p -> {
			clean(p);
			p.setGameMode(GameType.SPECTATOR);
			p.teleportTo(20, Y + 5, 1);
			Dragon d = make(p, elder, 1.4f, 0.5, elder ? Y : Y + 1, elder ? 1 : 2);
			DragonTest.still(d, 0);
			return 0;
		});
		context.waitTicks(40);
		context.runOnClient(mc -> {
			Dragon d = mc.level.getEntitiesOfClass(Dragon.class, mc.player.getBoundingBox().inflate(60)).getFirst();
			log("slope " + d.slope + ", feet " + java.util.Arrays.toString(d.stand) + ", lowered by " + d.sink);
			check(d.slope > 0.12f && d.slope < 0.56f, "It must lean back on a slope, not " + d.slope);
			check(d.stand[2] > d.stand[0] + 3, "Its front feet must stand higher than the hind ones");
		});
		ground(context, server, z -> 0);
	}

	// --- Helpers ---

	private static Dragon make(ServerPlayer p, boolean elder, float growth, double x, double y, double z) {
		Dragon d = elder ? Elder.DRAGON.create(p.level(), EntitySpawnReason.COMMAND) : (Dragon) Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
		if (!elder) {
			d.setKind(DragonKind.EMBER);
			d.setGrowth(growth);
			d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		}
		d.tame(p);
		d.setHealth(d.getMaxHealth());
		d.snapTo(x, y, z, 0, 0);
		p.level().addFreshEntity(d);
		return d;
	}

	private static Dragon dragon(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(200), Entity::isAlive).getFirst();
	}

	private static void clean(ServerPlayer p) {
		p.stopRiding();
		p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(250), e -> e != p).forEach(Entity::discard);
		p.getInventory().clearContent();
	}

	private static void log(String s) {
		System.out.println("[DragonLife] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
