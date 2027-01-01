package net.livingseasons.dragon;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.test.SmokeTest;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static net.livingseasons.test.DragonTest.on;

/** The dragons from the wild: LS_ONLY=DrakeTest. LS_PART: stage films every movement, LS_SCENE picks scenes by name; life checks how they live and what they do for you. */
public class DrakeTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*"), SCENE = System.getenv().getOrDefault("LS_SCENE", ".*");
	private static final int Y = -60;
	private Drake subject;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("stage".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				TestServerContext server = sp.getServer();
				for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 4000", "weather clear", "season set summer 3",
					"gamemode spectator @a", "kill @e[type=!player]")) {
					server.runCommand(c);
				}
				context.runOnClient(mc -> {
					mc.options.renderDistance().set(6);
					mc.options.fov().set(30);
				});
				context.getInput().resizeWindow(640, 400);
				context.getInput().pressKey(InputConstants.KEY_F1);
				server.runCommand("tp @a 0 -50 8 180 0");
				context.waitTicks(40);
				stage(context, server);
			}
		}
		if (PART.equals("pictures")) {
			new DrakePictures(context).run();
		}
		if ("life".matches(PART)) {
			new DrakeLife(context).run();
		}
		if ("five".matches(PART)) {
			new FiveWays(context).run();
		}
		System.out.println("[DrakeTest] all passed");
	}

	private void stage(ClientGameTestContext context, TestServerContext server) {
		for (Species s : Species.values()) {
			film(context, server, s, "stand", 0, 50, 10, 2, 16, d -> { }, (d, t) -> { });
			film(context, server, s, "walk", 2.2, 90, 6, 6, 5, d -> { }, (d, t) -> { });
			film(context, server, s, "run", 7, 90, 6, 5, 3, d -> { }, (d, t) -> { });
			if (s.flies()) {
				film(context, server, s, "glide", 16, 55, 18, 4, 7, d -> d.setFlying(true), (d, t) -> { });
				film(context, server, s, "beat", 1.5, 40, -12, 6, 4, d -> d.setFlying(true), (d, t) -> { });
				film(context, server, s, "above", 6, 150, 50, 4, 5, d -> d.setFlying(true), (d, t) -> { });
				film(context, server, s, "folded", 0, 215, 30, 1, 8, d -> { }, (d, t) -> { });
				film(context, server, s, "near", 2, 130, 35, 6, 4, d -> d.setFlying(true), (d, t) -> { });
				film(context, server, s, "folded_side", 0, 90, 10, 1, 8, d -> { }, (d, t) -> { });
				film(context, server, s, "takeoff", 0, 120, 12, 6, 3, d -> { }, (d, t) -> d.setFlying(t > 14));
			}
			film(context, server, s, "sleep", 0, 60, 16, 1, 130, d -> d.setInSittingPose(true), (d, t) -> d.resting = 1600);
			film(context, server, s, "breath", 0, 75, 8, 3, 8, d -> { }, (d, t) -> {
				if (t == 10) {
					d.breathe();
				}
			});
			if (s == Species.CRAGBACK || s == Species.EMBERLASH) {
				// Rolled up, and the tail on its way round.
				film(context, server, s, "strike", 0, 70, 14, s == Species.CRAGBACK ? 50 : 10, s == Species.CRAGBACK ? 2 : 3, d -> { }, (d, t) -> {
					if (t == 22) {
						d.breathe();
					}
				});
			}
			if ((s.id + "_edge").matches(SCENE)) {
				// One side of it stands a block higher, and then its front.
				server.runCommand("fill -12 -60 1 12 -60 9 sandstone");
				film(context, server, s, "edge", 0, 50, 10, 1, 12, d -> { }, (d, t) -> { });
				film(context, server, s, "edge", 0, 90, 10, 1, 12, d -> { }, (d, t) -> { });
				server.runCommand("fill -12 -60 1 12 -60 9 air");
				server.runCommand("fill 1 -60 -9 12 -60 9 sandstone");
				film(context, server, s, "edge", 0, 80, 10, 1, 12, d -> { }, (d, t) -> { });
				server.runCommand("fill 1 -60 -9 12 -60 9 air");
			}
			film(context, server, s, "young", 1, 60, 8, 2, 8, d -> d.setGrowth(0.3f), (d, t) -> { });
			for (String coat : s.coats) {
				film(context, server, s, "coat_" + coat, 0, 50, 10, 1, 6, d -> d.setCoat(coat), (d, t) -> { });
			}
		}
	}

	/** Films one: it goes at this speed (blocks a second) to the east. The camera stands at an angle from its nose, and looks down at it by another. */
	private void film(ClientGameTestContext context, TestServerContext server, Species species, String what, double speed, double round, double down, int frames, int every, Consumer<Drake> set, BiConsumer<Drake, Integer> tick) {
		String name = species.id + "_" + what;
		if (!name.matches(SCENE)) {
			return;
		}
		int[] time = {0};
		on(server, p -> {
			Drake d = species.type().create(p.level(), EntitySpawnReason.COMMAND);
			d.setNoAi(true);
			d.setPersistenceRequired();
			d.scared = 100000;
			set.accept(d);
			boolean flies = d.isFlying();
			d.snapTo(0.5, Y + (flies ? 14 : 0), 0.5, -90, 0);
			d.yBodyRot = d.yHeadRot = -90;
			p.level().addFreshEntity(d);
			subject = d;
			return 0;
		});
		double far = (species.flies() && what.matches("glide|beat|above|takeoff") ? 27 : what.equals("folded") || what.equals("near") ? 8 : 14) * species.build().scale() * (what.equals("young") ? 0.5 : 1);
		Runnable next = () -> {
			on(server, p -> {
				Drake d = subject;
				time[0]++;
				d.setPos(d.getX() + speed / 20, d.getY(), d.getZ());
				d.setOnGround(!d.isFlying());
				tick.accept(d, time[0]);
				double a = round * Mth.DEG_TO_RAD, b = down * Mth.DEG_TO_RAD;
				double x = d.getX() - speed / 10 + Math.cos(a) * Math.cos(b) * far, z = d.getZ() + Math.sin(a) * Math.cos(b) * far, middle = d.getY() + species.build().middle() * d.size();
				p.connection.teleport(x, Math.max(Y + 0.3, middle + Math.sin(b) * far) - p.getEyeHeight(), z, (float) round + 90, (float) down);
				return 0;
			});
			context.waitTick();
		};
		for (int i = 0; i < 24; i++) {
			next.run();
		}
		for (int f = 0; f < frames; f++) {
			for (int i = 0; i < every; i++) {
				next.run();
			}
			context.takeScreenshot(TestScreenshotOptions.of(String.format("drake_%s_%02d", name, f)).withSize(640, 400));
		}
		on(server, p -> {
			subject.discard();
			return 0;
		});
	}
}
