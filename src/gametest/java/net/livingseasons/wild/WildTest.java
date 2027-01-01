package net.livingseasons.wild;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.test.SmokeTest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** The wild animals. LS_PART: stage films every movement, frame by frame; life looks at how each one lives; land at where they come from in a real world; shared at two players on a server; look takes pictures. */
public class WildTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	/** On a flat world the first free block. */
	private static final int Y = -60;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("stage".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				TestServerContext server = sp.getServer();
				for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 5000", "weather clear", "season set summer 3",
					"gamemode spectator @a", "kill @e[type=!player]")) {
					server.runCommand(c);
				}
				context.runOnClient(mc -> {
					mc.options.renderDistance().set(5);
					mc.options.fov().set(30);
				});
				context.getInput().resizeWindow(640, 400);
				context.getInput().pressKey(InputConstants.KEY_F1);
				stage(context, server);
			}
		}
		if ("farm".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				ready(context, sp.getServer());
				sp.getServer().runCommand("gamerule spawn_mobs false");
				new Farm(context, sp.getServer()).run();
			}
		}
		if ("life".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				ready(context, sp.getServer());
				new Life(context, sp.getServer()).run();
			}
		}
		if ("land".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
				ready(context, sp.getServer());
				new Land(context, sp.getServer()).run();
			}
		}
		if ("shared".matches(PART)) {
			new Shared(context).run();
		}
		if ("look".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
				ready(context, sp.getServer());
				new Look(context, sp.getServer()).run();
			}
		}
		log("all passed");
	}

	private static void ready(ClientGameTestContext context, TestServerContext server) {
		for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule send_command_feedback false", "difficulty normal", "time set 5000", "weather clear", "season set summer 3", "gamemode spectator @a")) {
			server.runCommand(c);
		}
		context.runOnClient(mc -> mc.options.renderDistance().set(6));
		context.getInput().resizeWindow(320, 200);
	}

	static final String SCENES = System.getenv().getOrDefault("LS_SCENE", ".*");

	/** Films one animal: it goes at this speed (blocks a second) to the east, or does what it is told. */
	private <T extends WildAnimal> void film(ClientGameTestContext context, TestServerContext server, String name, EntityType<T> type, double speed, double far, double up, int frames, int every, Consumer<T> set, BiConsumer<T, Integer> tick) {
		if (!name.matches(SCENES)) {
			return;
		}
		int[] time = {0};
		on(server, p -> {
			T a = type.create(p.level(), EntitySpawnReason.COMMAND);
			a.setNoAi(true);
			a.snapTo(0.5, Y, 0.5, -90, 0);
			a.yBodyRot = a.yHeadRot = -90;
			a.setPersistenceRequired();
			set.accept(a);
			p.level().addFreshEntity(a);
			subject = a;
			return 0;
		});
		Consumer<ServerPlayer> next = p -> {
			time[0]++;
			@SuppressWarnings("unchecked") T a = (T) subject;
			if (speed != 0) {
				a.setPos(a.getX() + speed / 20, a.getY(), a.getZ());
			}
			a.setOnGround(!a.isFlying());
			tick.accept(a, time[0]);
			p.connection.teleport(a.getX() - speed / 10, a.getY() + up - p.getEyeHeight() + 0.15, a.getZ() + far, 180, 3);
		};
		for (int i = 0; i < 12; i++) {
			on(server, p -> {
				next.accept(p);
				return 0;
			});
			context.waitTick();
		}
		for (int f = 0; f < frames; f++) {
			for (int i = 0; i < every; i++) {
				on(server, p -> {
					next.accept(p);
					return 0;
				});
				context.waitTick();
			}
			context.takeScreenshot(TestScreenshotOptions.of(String.format("wild_%s_%02d", name, f)).withSize(640, 400));
		}
		on(server, p -> {
			subject.discard();
			return 0;
		});
	}

	private WildAnimal subject;

	private void stage(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 0 -58 8 180 0");
		context.waitTicks(40);
		film(context, server, "deer_walk", WildAnimals.DEER, 1.35, 7, 1.2, 6, 4, a -> { }, (a, t) -> { });
		film(context, server, "deer_run", WildAnimals.DEER, 8, 8, 1.2, 6, 2, a -> a.setKind(1), (a, t) -> { });
		film(context, server, "deer_graze", WildAnimals.DEER, 0, 7, 1.2, 3, 12, a -> a.act(Deer.GRAZE, 0), (a, t) -> { });
		film(context, server, "deer_roar", WildAnimals.DEER, 0, 7, 1.2, 4, 12, a -> a.act(Deer.ROAR, 80), (a, t) -> { });
		film(context, server, "fawn", WildAnimals.DEER, 1, 5, 0.8, 3, 5, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "bear_walk", WildAnimals.BEAR, 1.15, 6.5, 0.9, 6, 4, a -> { }, (a, t) -> { });
		film(context, server, "bear_run", WildAnimals.BEAR, 5.6, 7.5, 1, 6, 2, a -> { }, (a, t) -> { });
		film(context, server, "bear_rise", WildAnimals.BEAR, 0, 7.5, 1.3, 5, 16, a -> a.act(Bear.RISE, 100), (a, t) -> { });
		film(context, server, "bear_threat", WildAnimals.BEAR, 0, 6.5, 1, 3, 8, a -> a.act(Bear.THREAT, 0), (a, t) -> {
			if (t == 22) {
				a.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
			}
		});
		film(context, server, "bear_sleep", WildAnimals.BEAR, 0, 6.5, 0.8, 2, 20, a -> a.act(Bear.SLEEP, 0), (a, t) -> { });
		film(context, server, "squirrel_run", WildAnimals.SQUIRREL, 3.6, 3.2, 0.35, 6, 1, a -> { }, (a, t) -> { });
		film(context, server, "squirrel_eat", WildAnimals.SQUIRREL, 0, 2.6, 0.35, 2, 8, a -> a.act(Squirrel.EAT, 0), (a, t) -> { });
		film(context, server, "squirrel_dig", WildAnimals.SQUIRREL, 0, 2.6, 0.35, 2, 3, a -> a.act(Squirrel.DIG, 0), (a, t) -> { });
		film(context, server, "hedgehog_walk", WildAnimals.HEDGEHOG, 0.55, 2.4, 0.25, 3, 3, a -> { }, (a, t) -> { });
		film(context, server, "hedgehog_curl", WildAnimals.HEDGEHOG, 0, 2.4, 0.25, 5, 3, a -> { }, (a, t) -> {
			if (t == 12) {
				a.act(Hedgehog.CURL, 0);
			}
		});
		for (Songbird.Kind kind : Songbird.Kind.values()) {
			film(context, server, kind.id, WildAnimals.SONGBIRD, 0, 1.8, 0.2, 2, 9, a -> a.setKind(kind.ordinal()), (a, t) -> { });
		}
		film(context, server, "robin_sing", WildAnimals.SONGBIRD, 0, 1.8, 0.2, 2, 4, a -> a.act(Songbird.SING, 0), (a, t) -> { });
		film(context, server, "bird_fly", WildAnimals.SONGBIRD, 6, 2.6, 0.3, 5, 1, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "swallow_fly", WildAnimals.SONGBIRD, 9, 2.6, 0.3, 4, 2, a -> {
			a.setKind(3);
			a.setFlying(true);
		}, (a, t) -> { });
		film(context, server, "goose_walk", WildAnimals.WILD_GOOSE, 0.75, 4, 0.6, 4, 3, a -> { }, (a, t) -> { });
		film(context, server, "goose_graze", WildAnimals.WILD_GOOSE, 0, 4, 0.6, 2, 9, a -> a.act(WildGoose.GRAZE, 0), (a, t) -> { });
		film(context, server, "goose_fly", WildAnimals.WILD_GOOSE, 8.4, 5, 0.6, 5, 1, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "owl_sit", WildAnimals.BARN_OWL, 0, 2.8, 0.35, 3, 12, a -> { }, (a, t) -> { });
		film(context, server, "owl_fly", WildAnimals.BARN_OWL, 6, 4, 0.5, 5, 1, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "stork_walk", WildAnimals.STORK, 0.8, 5, 0.9, 5, 5, a -> { }, (a, t) -> { });
		film(context, server, "stork_clatter", WildAnimals.STORK, 0, 5, 0.9, 3, 5, a -> a.act(Stork.CLATTER, 0), (a, t) -> { });
		film(context, server, "stork_peck", WildAnimals.STORK, 0, 5, 0.9, 2, 6, a -> a.act(Stork.PECK, 0), (a, t) -> { });
		film(context, server, "moose_walk", WildAnimals.MOOSE, 1.25, 9, 1.5, 6, 4, a -> { }, (a, t) -> { });
		film(context, server, "moose_trot", WildAnimals.MOOSE, 6.6, 10, 1.5, 5, 2, a -> { }, (a, t) -> { });
		film(context, server, "moose_graze", WildAnimals.MOOSE, 0, 9, 1.5, 2, 12, a -> a.act(Moose.GRAZE, 0), (a, t) -> { });
		film(context, server, "moose_call", WildAnimals.MOOSE, 0, 9, 1.5, 3, 14, a -> a.act(Moose.CALL, 80), (a, t) -> { });
		film(context, server, "moose_threat", WildAnimals.MOOSE, 0, 9, 1.5, 3, 6, a -> a.act(Moose.THREAT, 0), (a, t) -> { });
		film(context, server, "moose_calf", WildAnimals.MOOSE, 0.9, 6, 0.8, 2, 5, a -> a.setAge(-9000), (a, t) -> { });
		for (int i = 0; i < 4; i++) {
			int coat = i;
			film(context, server, "penguin_" + Penguin.COATS.get(i), WildAnimals.PENGUIN, 0.5, 4.5, 0.6, 3, 3, a -> a.setCoat(coat), (a, t) -> { });
		}
		film(context, server, "penguin_chick", WildAnimals.PENGUIN, 0.3, 3, 0.4, 2, 5, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "penguin_call", WildAnimals.PENGUIN, 0, 4.5, 0.7, 2, 6, a -> a.act(Penguin.CALL, 0), (a, t) -> { });
		film(context, server, "penguin_slide", WildAnimals.PENGUIN, 2, 4.5, 0.4, 5, 3, a -> { }, (a, t) -> {
			if (t == 14) {
				a.act(Penguin.SLIDE, 0);
			}
		});
		film(context, server, "seal_crawl", WildAnimals.SEAL, 0.9, 5, 0.5, 4, 3, a -> { }, (a, t) -> { });
		film(context, server, "seal_bow", WildAnimals.SEAL, 0, 5, 0.5, 2, 10, a -> a.act(Seal.BOW, 0), (a, t) -> { });
		film(context, server, "seal_pup", WildAnimals.SEAL, 0, 3, 0.3, 2, 10, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "puffin_walk", WildAnimals.PUFFIN, 0.5, 2.6, 0.3, 3, 2, a -> a.setKind(Puffin.FISH), (a, t) -> { });
		film(context, server, "puffin_fly", WildAnimals.PUFFIN, 8, 3.2, 0.3, 4, 1, a -> {
			a.setKind(Puffin.FISH);
			a.setFlying(true);
		}, (a, t) -> { });
		film(context, server, "hare_run", WildAnimals.ARCTIC_HARE, 7, 3.4, 0.4, 6, 1, a -> { }, (a, t) -> { });
		film(context, server, "hare_up", WildAnimals.ARCTIC_HARE, 0, 3, 0.4, 2, 9, a -> a.act(ArcticHare.UP, 0), (a, t) -> { });
		film(context, server, "snowy_sit", WildAnimals.SNOWY_OWL, 0, 3.4, 0.4, 3, 9, a -> a.setCoat(1), (a, t) -> { });
		film(context, server, "snowy_hoot", WildAnimals.SNOWY_OWL, 0, 3.4, 0.4, 2, 6, a -> a.act(SnowyOwl.HOOT, 0), (a, t) -> { });
		film(context, server, "snowy_fly", WildAnimals.SNOWY_OWL, 6, 4.5, 0.5, 5, 2, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "croc_walk", WildAnimals.CROCODILE, 0.8, 8, 0.7, 4, 6, a -> { }, (a, t) -> { });
		film(context, server, "croc_gape", WildAnimals.CROCODILE, 0, 8, 0.7, 1, 12, a -> a.act(Crocodile.GAPE, 0), (a, t) -> { });
		film(context, server, "croc_snap", WildAnimals.CROCODILE, 0, 8, 0.7, 5, 3, a -> { }, (a, t) -> {
			if (t == 12) {
				a.act(Crocodile.SNAP, 0);
			}
		});
		film(context, server, "croc_young", WildAnimals.CROCODILE, 0.4, 4, 0.3, 1, 6, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "otter_run", WildAnimals.OTTER, 3.4, 4, 0.4, 5, 2, a -> { }, (a, t) -> { });
		film(context, server, "otter_stand", WildAnimals.OTTER, 0, 4, 0.5, 1, 12, a -> a.act(Otter.STAND, 0), (a, t) -> { });
		film(context, server, "otter_float", WildAnimals.OTTER, 0, 4, 0.4, 2, 12, a -> {
			a.setKind(Otter.FISH);
			a.act(Otter.FLOAT, 0);
		}, (a, t) -> { });
		film(context, server, "beaver_walk", WildAnimals.BEAVER, 0.7, 4, 0.4, 3, 4, a -> a.setKind(Beaver.STICK), (a, t) -> { });
		film(context, server, "beaver_gnaw", WildAnimals.BEAVER, 0, 4, 0.5, 2, 9, a -> a.act(Beaver.GNAW, 0), (a, t) -> { });
		for (int i = 0; i < 6; i++) {
			int n = i;
			film(context, server, "duck_" + Duck.COATS.get(i / 2) + i % 2, WildAnimals.DUCK, 0.5, 2.8, 0.35, 1, 4, a -> {
				a.setCoat(n / 2);
				a.setKind(n % 2);
			}, (a, t) -> { });
		}
		film(context, server, "duckling", WildAnimals.DUCK, 0.3, 1.8, 0.2, 1, 4, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "duck_fly", WildAnimals.DUCK, 9, 3.6, 0.4, 3, 1, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "swan_walk", WildAnimals.SWAN, 0.6, 5, 0.7, 2, 6, a -> { }, (a, t) -> { });
		film(context, server, "swan_proud", WildAnimals.SWAN, 0, 5, 0.7, 1, 12, a -> a.act(Swan.PROUD, 0), (a, t) -> { });
		film(context, server, "swan_fly", WildAnimals.SWAN, 8, 7, 0.7, 3, 2, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "heron_walk", WildAnimals.HERON, 0.55, 6, 1, 3, 7, a -> { }, (a, t) -> { });
		film(context, server, "heron_strike", WildAnimals.HERON, 0, 6, 1, 6, 6, a -> { }, (a, t) -> {
			if (t == 6) {
				a.act(Heron.STRIKE, 0);
			}
		});
		film(context, server, "heron_fly", WildAnimals.HERON, 6.5, 7, 1, 3, 3, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "king_sit", WildAnimals.KINGFISHER, 0, 1.8, 0.2, 1, 9, a -> a.setKind(Kingfisher.FISH), (a, t) -> { });
		film(context, server, "king_fly", WildAnimals.KINGFISHER, 8, 2.6, 0.3, 2, 1, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "sea_humpback", WildAnimals.HUMPBACK_WHALE, 2.5, 26, 1.3, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_blue", WildAnimals.BLUE_WHALE, 2.5, 32, 1.3, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_sperm", WildAnimals.SPERM_WHALE, 2.5, 27, 1.3, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_orca", WildAnimals.ORCA, 3.5, 14, 0.9, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_great", WildAnimals.GREAT_WHITE_SHARK, 3, 12, 0.9, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_hammer", WildAnimals.HAMMERHEAD_SHARK, 3, 9, 0.7, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_reef", WildAnimals.REEF_SHARK, 3, 6, 0.4, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_whale_shark", WildAnimals.WHALE_SHARK, 2, 20, 1.3, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_manta", WildAnimals.MANTA_RAY, 2.5, 14, 0.6, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_eagle", WildAnimals.EAGLE_RAY, 3, 8, 0.5, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_stingray", WildAnimals.STINGRAY, 1.5, 5, 0.4, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_moon", WildAnimals.MOON_JELLYFISH, 0, 2.5, 0.3, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_lion", WildAnimals.LIONS_MANE_JELLYFISH, 0, 9, 0.3, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_night", WildAnimals.NIGHT_LIGHT_JELLYFISH, 0, 3, 0.2, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_seahorse", WildAnimals.SEAHORSE, 0, 2.5, 0.4, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "sea_bite", WildAnimals.GREAT_WHITE_SHARK, 3, 9, 0.9, 1, 9, a -> a.act(Shark.BITE, 0), (a, t) -> { });
		film(context, server, "sea_fluke", WildAnimals.HUMPBACK_WHALE, 2, 26, 1.3, 1, 30, a -> a.act(Whale.FLUKE, 0), (a, t) -> { });
		film(context, server, "sea_spy", WildAnimals.ORCA, 0, 14, 1, 1, 30, a -> a.act(Whale.SPY, 0), (a, t) -> { });
		film(context, server, "sea_loop", WildAnimals.MANTA_RAY, 2, 14, 0.6, 4, 14, a -> a.act(Ray.LOOP, 0), (a, t) -> { });
		film(context, server, "sea_hide", WildAnimals.STINGRAY, 0, 5, 0.4, 1, 20, a -> a.act(Ray.HIDE, 0), (a, t) -> { });
		film(context, server, "stork_fly", WildAnimals.STORK, 7, 6, 0.9, 5, 2, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "warm_elephant_walk", WildAnimals.ELEPHANT, 1.3, 16, 2, 3, 9, a -> { }, (a, t) -> { });
		film(context, server, "warm_elephant_run", WildAnimals.ELEPHANT, 5, 16, 2, 2, 4, a -> { }, (a, t) -> { });
		film(context, server, "warm_elephant_eat", WildAnimals.ELEPHANT, 0, 16, 2, 3, 14, a -> a.act(Elephant.EAT, 0), (a, t) -> { });
		film(context, server, "warm_elephant_spray", WildAnimals.ELEPHANT, 0, 16, 2, 3, 20, a -> a.setKind(1), (a, t) -> {
			if (t == 4) {
				a.act(Elephant.SPRAY, 0);
			}
		});
		film(context, server, "warm_elephant_threat", WildAnimals.ELEPHANT, 0, 16, 2, 1, 10, a -> a.act(Elephant.THREAT, 0), (a, t) -> { });
		film(context, server, "warm_elephant_calf", WildAnimals.ELEPHANT, 0.8, 7, 0.8, 1, 9, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "warm_giraffe_walk", WildAnimals.GIRAFFE, 1.5, 20, 2.8, 3, 8, a -> { }, (a, t) -> { });
		film(context, server, "warm_giraffe_run", WildAnimals.GIRAFFE, 8, 20, 2.8, 3, 4, a -> { }, (a, t) -> { });
		film(context, server, "warm_giraffe_drink", WildAnimals.GIRAFFE, 0, 20, 2.8, 2, 24, a -> a.act(Giraffe.DRINK, 0), (a, t) -> { });
		film(context, server, "warm_giraffe_browse", WildAnimals.GIRAFFE, 0, 20, 2.8, 1, 24, a -> a.act(Giraffe.BROWSE, 0), (a, t) -> { });
		film(context, server, "warm_giraffe_spar", WildAnimals.GIRAFFE, 0, 20, 2.8, 4, 11, a -> a.act(Giraffe.SPAR_LEFT, 0), (a, t) -> { });
		film(context, server, "warm_giraffe_calf", WildAnimals.GIRAFFE, 1, 10, 1.4, 1, 8, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "warm_zebra_walk", WildAnimals.ZEBRA, 1.35, 9, 1.2, 3, 5, a -> { }, (a, t) -> { });
		film(context, server, "warm_zebra_run", WildAnimals.ZEBRA, 8.5, 9, 1.2, 4, 2, a -> { }, (a, t) -> { });
		film(context, server, "warm_zebra_graze", WildAnimals.ZEBRA, 0, 9, 1.2, 1, 24, a -> a.act(Zebra.GRAZE, 0), (a, t) -> { });
		film(context, server, "warm_zebra_kick", WildAnimals.ZEBRA, 0, 9, 1.2, 4, 4, a -> { }, (a, t) -> {
			if (t == 12) {
				a.act(Zebra.KICK, 0);
			}
		});
		film(context, server, "warm_zebra_foal", WildAnimals.ZEBRA, 1, 6, 0.8, 1, 5, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "warm_lion_walk", WildAnimals.LION, 1.1, 9, 0.9, 3, 6, a -> { }, (a, t) -> { });
		film(context, server, "warm_lion_run", WildAnimals.LION, 9, 9, 0.9, 4, 2, a -> a.setKind(1), (a, t) -> { });
		film(context, server, "warm_lion_roar", WildAnimals.LION, 0, 9, 0.9, 1, 20, a -> a.act(Lion.ROAR, 0), (a, t) -> { });
		film(context, server, "warm_lion_lie", WildAnimals.LION, 0, 9, 0.9, 1, 30, a -> a.act(Lion.LIE, 0), (a, t) -> { });
		film(context, server, "warm_lion_sleep", WildAnimals.LION, 0, 9, 0.9, 1, 50, a -> a.act(Lion.SLEEP, 0), (a, t) -> { });
		film(context, server, "warm_lion_stalk", WildAnimals.LION, 0.7, 9, 0.9, 2, 9, a -> {
			a.setKind(1);
			a.act(Lion.STALK, 0);
		}, (a, t) -> { });
		film(context, server, "warm_lion_pounce", WildAnimals.LION, 0, 9, 0.9, 4, 4, a -> a.setKind(1), (a, t) -> {
			if (t == 12) {
				a.act(Lion.POUNCE, 0);
			}
		});
		film(context, server, "warm_lion_cub", WildAnimals.LION, 0.6, 5, 0.5, 1, 6, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "warm_rhino_walk", WildAnimals.RHINO, 1.1, 11, 1.1, 3, 7, a -> { }, (a, t) -> { });
		film(context, server, "warm_rhino_run", WildAnimals.RHINO, 7, 11, 1.1, 3, 3, a -> { }, (a, t) -> { });
		film(context, server, "warm_rhino_paw", WildAnimals.RHINO, 0, 11, 1.1, 3, 7, a -> a.act(Rhino.PAW, 0), (a, t) -> { });
		film(context, server, "warm_rhino_graze", WildAnimals.RHINO, 0, 11, 1.1, 1, 24, a -> a.act(Rhino.GRAZE, 0), (a, t) -> { });
		film(context, server, "warm_rhino_calf", WildAnimals.RHINO, 0.7, 6, 0.6, 1, 6, a -> a.setAge(-9000), (a, t) -> { });
		film(context, server, "warm_flamingo_walk", WildAnimals.FLAMINGO, 0.8, 7, 1, 2, 6, a -> { }, (a, t) -> { });
		film(context, server, "warm_flamingo_feed", WildAnimals.FLAMINGO, 0, 7, 1, 1, 24, a -> a.act(Flamingo.FEED, 0), (a, t) -> { });
		film(context, server, "warm_flamingo_one", WildAnimals.FLAMINGO, 0, 7, 1, 1, 24, a -> a.act(Flamingo.ONE, 0), (a, t) -> { });
		film(context, server, "warm_flamingo_high", WildAnimals.FLAMINGO, 0.8, 7, 1, 2, 10, a -> a.act(Flamingo.HIGH, 0), (a, t) -> { });
		film(context, server, "warm_flamingo_salute", WildAnimals.FLAMINGO, 0, 7, 1, 1, 18, a -> a.act(Flamingo.SALUTE, 0), (a, t) -> { });
		film(context, server, "warm_flamingo_fly", WildAnimals.FLAMINGO, 8, 8, 1, 4, 2, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "warm_toucan_sit", WildAnimals.TOUCAN, 0, 2.6, 0.3, 1, 10, a -> { }, (a, t) -> { });
		film(context, server, "warm_toucan_toss", WildAnimals.TOUCAN, 0, 2.6, 0.3, 3, 5, a -> { }, (a, t) -> {
			if (t == 12) {
				a.act(Toucan.TOSS, 0);
			}
		});
		film(context, server, "warm_toucan_call", WildAnimals.TOUCAN, 0, 2.6, 0.3, 1, 10, a -> a.act(Toucan.CALL, 0), (a, t) -> { });
		film(context, server, "warm_toucan_fly", WildAnimals.TOUCAN, 7, 3.5, 0.4, 5, 4, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "warm_peacock_walk", WildAnimals.PEACOCK, 0.9, 6, 0.8, 2, 5, a -> { }, (a, t) -> { });
		film(context, server, "warm_peacock_run", WildAnimals.PEACOCK, 3.9, 6, 0.8, 2, 3, a -> { }, (a, t) -> { });
		film(context, server, "warm_peacock_fan", WildAnimals.PEACOCK, 0, 7, 1, 4, 10, a -> a.act(Peafowl.FAN, 0), (a, t) -> { });
		film(context, server, "warm_peacock_call", WildAnimals.PEACOCK, 0, 6, 0.8, 1, 16, a -> a.act(Peafowl.CALL, 0), (a, t) -> { });
		film(context, server, "warm_peacock_peck", WildAnimals.PEACOCK, 0, 6, 0.8, 1, 16, a -> {
			a.setKind(1);
			a.act(Peafowl.PECK, 0);
		}, (a, t) -> { });
		film(context, server, "warm_peacock_fly", WildAnimals.PEACOCK, 7.5, 7, 0.8, 3, 2, a -> a.setFlying(true), (a, t) -> { });
		film(context, server, "woods_eagle_sit", WildAnimals.EAGLE, 0, 4.5, 0.5, 1, 10, a -> { }, (a, t) -> { });
		film(context, server, "woods_eagle_call", WildAnimals.EAGLE, 0, 4.5, 0.5, 1, 12, a -> { a.act(Eagle.CALL, 0); }, (a, t) -> { });
		film(context, server, "woods_eagle_spread", WildAnimals.EAGLE, 0, 6, 0.5, 1, 20, a -> { a.setCoat(1); a.act(Eagle.SPREAD, 0); }, (a, t) -> { });
		film(context, server, "woods_eagle_eat", WildAnimals.EAGLE, 0, 4.5, 0.5, 1, 16, a -> { a.setKind(1); a.act(Eagle.EAT, 0); }, (a, t) -> { });
		film(context, server, "woods_eagle_fly", WildAnimals.EAGLE, 7, 7, 0.6, 3, 3, a -> { a.setFlying(true); }, (a, t) -> { });
		film(context, server, "woods_eagle_dive", WildAnimals.EAGLE, 10, 7, 0.6, 1, 5, a -> { a.setFlying(true); a.act(Eagle.DIVE, 0); }, (a, t) -> { });
		film(context, server, "woods_eagle_grab", WildAnimals.EAGLE, 10, 7, 0.6, 1, 5, a -> { a.setFlying(true); a.setKind(1); a.act(Eagle.GRAB, 0); }, (a, t) -> { });
		film(context, server, "woods_pecker_sit", WildAnimals.WOODPECKER, 0, 2.2, 0.2, 1, 10, a -> { }, (a, t) -> { });
		film(context, server, "woods_pecker_peck", WildAnimals.WOODPECKER, 0, 2.2, 0.2, 2, 4, a -> { a.act(Woodpecker.PECK, 0); }, (a, t) -> { });
		film(context, server, "woods_pecker_fly", WildAnimals.WOODPECKER, 6, 3, 0.2, 4, 3, a -> { a.setFlying(true); }, (a, t) -> { });
		film(context, server, "woods_badger_walk", WildAnimals.BADGER, 0.9, 4.5, 0.4, 2, 6, a -> { }, (a, t) -> { });
		film(context, server, "woods_badger_run", WildAnimals.BADGER, 4, 4.5, 0.4, 2, 2, a -> { }, (a, t) -> { });
		film(context, server, "woods_badger_dig", WildAnimals.BADGER, 0, 4.5, 0.4, 6, 4, a -> { a.act(Badger.DIG, 0); }, (a, t) -> {
			if (t % 3 == 0) {
				a.scatter((net.minecraft.server.level.ServerLevel) a.level());
			}
		});
		film(context, server, "woods_badger_sleep", WildAnimals.BADGER, 0, 4.5, 0.4, 1, 30, a -> { a.act(Badger.SLEEP, 0); }, (a, t) -> { });
		film(context, server, "woods_badger_growl", WildAnimals.BADGER, 0, 4.5, 0.4, 1, 20, a -> { a.act(Badger.GROWL, 0); }, (a, t) -> { });
		film(context, server, "woods_badger_cub", WildAnimals.BADGER, 0.5, 3, 0.3, 1, 6, a -> { a.setAge(-9000); }, (a, t) -> { });
		film(context, server, "woods_raccoon_walk", WildAnimals.RACCOON, 1, 4.5, 0.4, 2, 6, a -> { }, (a, t) -> { });
		film(context, server, "woods_raccoon_run", WildAnimals.RACCOON, 5, 4.5, 0.4, 2, 2, a -> { }, (a, t) -> { });
		film(context, server, "woods_raccoon_wash", WildAnimals.RACCOON, 0, 4.5, 0.4, 1, 20, a -> { a.act(Raccoon.WASH, 0); }, (a, t) -> { });
		film(context, server, "woods_raccoon_eat", WildAnimals.RACCOON, 0, 4.5, 0.4, 1, 20, a -> { a.act(Raccoon.EAT, 0); }, (a, t) -> { });
		film(context, server, "woods_raccoon_up", WildAnimals.RACCOON, 0, 4.5, 0.4, 1, 20, a -> { a.act(Raccoon.UP, 0); }, (a, t) -> { });
		film(context, server, "woods_lynx_walk", WildAnimals.LYNX, 1.1, 6, 0.6, 2, 6, a -> { }, (a, t) -> { });
		film(context, server, "woods_lynx_run", WildAnimals.LYNX, 8.5, 6.5, 0.6, 3, 2, a -> { }, (a, t) -> { });
		film(context, server, "woods_lynx_sit", WildAnimals.LYNX, 0, 6, 0.6, 1, 25, a -> { a.act(Lynx.SIT, 0); }, (a, t) -> { });
		film(context, server, "woods_lynx_wash", WildAnimals.LYNX, 0, 6, 0.6, 1, 25, a -> { a.act(Lynx.WASH, 0); }, (a, t) -> { });
		film(context, server, "woods_lynx_yawn", WildAnimals.LYNX, 0, 6, 0.6, 2, 8, a -> { }, (a, t) -> { if (t == 12) { a.act(Lynx.YAWN, 0); } });
		film(context, server, "woods_lynx_stalk", WildAnimals.LYNX, 0.7, 6, 0.6, 1, 15, a -> { a.act(Lynx.STALK, 0); }, (a, t) -> { });
		film(context, server, "woods_lynx_pounce", WildAnimals.LYNX, 0, 6, 0.6, 3, 5, a -> { }, (a, t) -> { if (t == 12) { a.act(Lynx.POUNCE, 0); } });
		film(context, server, "woods_lynx_kitten", WildAnimals.LYNX, 0.5, 3.5, 0.4, 1, 6, a -> { a.setAge(-9000); }, (a, t) -> { });
		film(context, server, "woods_boar_walk", WildAnimals.BOAR, 1.1, 6.5, 0.6, 2, 6, a -> { }, (a, t) -> { });
		film(context, server, "woods_boar_run", WildAnimals.BOAR, 7, 7, 0.6, 2, 2, a -> { }, (a, t) -> { });
		film(context, server, "woods_boar_root", WildAnimals.BOAR, 0, 6.5, 0.6, 2, 10, a -> { a.act(Boar.ROOT, 0); }, (a, t) -> { });
		film(context, server, "woods_boar_threat", WildAnimals.BOAR, 0, 6.5, 0.6, 1, 14, a -> { a.act(Boar.THREAT, 0); }, (a, t) -> { });
		film(context, server, "woods_boar_wallow", WildAnimals.BOAR, 0, 6.5, 0.6, 2, 16, a -> { a.act(Boar.WALLOW, 0); }, (a, t) -> { });
		film(context, server, "woods_boar_sow", WildAnimals.BOAR, 1, 6.5, 0.6, 1, 6, a -> { a.setKind(1); }, (a, t) -> { });
		film(context, server, "woods_boar_let", WildAnimals.BOAR, 0.5, 3.5, 0.4, 1, 6, a -> { a.setAge(-9000); }, (a, t) -> { });
	}

	static <R> R on(TestServerContext server, Function<ServerPlayer, R> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}

	static void log(String s) {
		System.out.println("[Wild] " + s);
	}
}
