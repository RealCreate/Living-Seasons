package net.livingseasons.dragon;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** The pictures for the guide: every kind in its own land. LS_SCENE picks kinds, LS_FILM=1 also films them on the move. */
final class DrakePictures {
	private static final String SCENE = System.getenv().getOrDefault("LS_SCENE", ".*");
	private static final boolean FILM = System.getenv().containsKey("LS_FILM");
	private final ClientGameTestContext context;
	private TestServerContext server;
	private Drake drake;
	private Vec3 from, way;

	DrakePictures(ClientGameTestContext context) {
		this.context = context;
	}

	private <T> T on(Function<ServerPlayer, T> what) {
		return server.computeOnServer(s -> what.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	void run() {
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			server = sp.getServer();
			for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 2500", "weather clear", "gamemode spectator @a", "season set summer 3")) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(10);
				mc.options.fov().set(45);
			});
			context.getInput().resizeWindow(640, 400);
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
			for (Species species : Species.values()) {
				if (species.id.matches(SCENE)) {
					shoot(species);
				}
			}
		}
	}

	private void shoot(Species species) {
		String wanted = switch (species) {
			case GALEWING -> "windswept_hills|meadow";
			case RIMEFEATHER -> "snowy_plains|snowy_taiga";
			case ASHMANE -> "badlands";
			case DUNESTRIDER -> "desert";
			case MOSSBACK -> "flower_forest|birch_forest|forest";
			case DUSKVEIL -> "plains|meadow";
			case QUILLCREST -> "savanna|savanna_plateau|sunflower_plains";
			case EMBERLASH -> "badlands|eroded_badlands";
			case CRAGBACK -> "windswept_gravelly_hills|windswept_hills|stony_shore";
			case TWINREED -> "swamp|river|beach";
		};
		// LS_LAND films them somewhere else.
		String land = System.getenv().getOrDefault("LS_LAND", wanted);
		server.runCommand("time set " + (species == Species.DUSKVEIL ? 12600 : 2500));
		for (int go = 0; go < 6; go++) {
			BlockPos start = new BlockPos(go % 3 * 2500 - 2500, 80, go / 3 * 3000);
			var found = on(p -> p.level().findClosestBiome3d(b -> b.unwrapKey().filter(k -> k.identifier().getPath().matches(land)).isPresent(), start, 2400, 64, 400));
			if (found == null) {
				continue;
			}
			BlockPos at = found.getFirst();
			on(p -> {
				p.teleportTo(p.level(), at.getX() + 0.5, 150, at.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
				return 0;
			});
			for (int i = 0; i < 100 && !on(p -> p.level().isPositionEntityTicking(at)); i++) {
				context.waitTicks(20);
			}
			context.waitTicks(200);
			double bad = on(p -> flattest(p.level(), at));
			System.out.println("[DrakeTest] " + species.id + " at " + at + ", uneven " + bad);
			if (bad < 500) {
				break;
			}
		}
		on(p -> {
			drake = species.type().create(p.level(), EntitySpawnReason.COMMAND);
			drake.setNoAi(true);
			drake.setPersistenceRequired();
			drake.scared = 100000;
			float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
			drake.snapTo(from.x, from.y, from.z, yaw, 0);
			drake.yBodyRot = drake.yHeadRot = yaw;
			p.level().addFreshEntity(drake);
			return 0;
		});
		if (species == Species.MOSSBACK) {
			for (String season : List.of("spring", "summer", "fall", "winter")) {
				server.runCommand("season set " + season + " 3");
				look(40, 20, 9, 0);
				context.waitTicks(80);
				take(species.id + "_" + season, 1000, 800);
			}
			server.runCommand("season set summer 3");
		} else {
			for (int i = 0; i < 4; i++) {
				look(new int[]{40, -40, 70, -65}[i], 8, 11, 0);
				context.waitTicks(40);
				take(species.id + "_" + i, 1280, 800);
			}
		}
		if (species.flies()) {
			on(p -> {
				drake.setFlying(true);
				return 0;
			});
			for (int i = 0; i < 20; i++) {
				move(0.25, 13);
				look(45, 14, 19, 13);
				context.waitTick();
			}
			for (int i = 0; i < 4; i++) {
				for (int j = 0; j < 4; j++) {
					move(0.25, 13);
					look(i < 2 ? 45 : -50, i % 2 * 20 - 4, 19, 13);
					context.waitTick();
				}
				take(species.id + "_air_" + i, 1280, 800);
			}
		}
		if (FILM) {
			film(species);
		}
		on(p -> {
			drake.discard();
			return 0;
		});
	}

	private void film(Species species) {
		boolean flies = species.flies();
		on(p -> {
			drake.setPos(from);
			drake.setFlying(flies);
			return 0;
		});
		double speed = flies ? 0.5 : species == Species.DUNESTRIDER ? 0.42 : species == Species.CRAGBACK ? 0.2 : 0.1;
		boolean rolls = species == Species.CRAGBACK;
		for (int i = 0; i < 20 + (rolls ? 84 : 44); i++) {
			if (rolls) {
				// It walks, stops and curls up, rolls on, stops, uncurls and walks on.
				if (i == 34) {
					on(p -> drake.breathe());
				}
				speed = on(p -> ((Cragback) drake).isRolling() ? drake instanceof Cragback c && c.curl >= 1 ? 0.5 : 0 : ((Cragback) drake).curl > 0 ? 0 : 0.2);
			}
			move(speed, flies ? 15 : 0);
			look(flies ? 30 + i : 75 - i * (rolls ? 0.2 : 0.4), 10, flies ? 18 : rolls ? 10 : 13, 1);
			context.waitTick();
			if (i >= 20) {
				take("film_" + species.id + "_%03d".formatted(i - 20), 960, 600);
			}
		}
	}

	private void take(String name, int wide, int high) {
		context.takeScreenshot(TestScreenshotOptions.of("drake_pic_" + name).withSize(wide, high));
	}

	private static double ground(ServerLevel level, double x, double z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
	}

	/** The evenest stretch of open land near here. */
	private double flattest(ServerLevel level, BlockPos at) {
		double best = Double.MAX_VALUE;
		for (int n = 0; n < 600; n++) {
			double x = at.getX() + level.getRandom().nextInt(90) - 45, z = at.getZ() + level.getRandom().nextInt(90) - 45, a = level.getRandom().nextDouble() * Math.PI * 2;
			double bad = 0, last = ground(level, x, z);
			if (net.livingseasons.villagers.Towns.at(level, BlockPos.containing(x, last, z)) != null || !level.noCollision(net.minecraft.world.phys.AABB.ofSize(new Vec3(x, last + 3.6, z), 6, 5, 6))) {
				continue;
			}
			for (int i = -8; i < 34; i++) {
				for (int side = -12; side <= 12; side += 6) {
					double px = x + Math.cos(a) * i - Math.sin(a) * side, pz = z + Math.sin(a) * i + Math.cos(a) * side, y = ground(level, px, pz);
					boolean tree = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(px), Mth.floor(pz)) > y + 1;
					boolean wet = !level.getFluidState(BlockPos.containing(px, y - 1, pz)).isEmpty();
					bad += (side == 0 ? 6 : 1) * (Math.abs(y - last) + (tree ? 3 : 0) + (wet ? 4 : 0));
				}
				last = ground(level, x + Math.cos(a) * i, z + Math.sin(a) * i);
			}
			if (bad < best) {
				best = bad;
				from = new Vec3(x, ground(level, x, z), z);
				way = new Vec3(Math.cos(a), 0, Math.sin(a));
			}
		}
		return best;
	}

	private void move(double speed, double high) {
		on(p -> {
			double x = drake.getX() + way.x * speed, z = drake.getZ() + way.z * speed;
			double want = high > 0 ? from.y + high : ground(p.level(), x + way.x, z + way.z);
			drake.setPos(x, high > 0 ? want : Mth.approach((float) drake.getY(), (float) want, 0.35f), z);
			drake.setOnGround(high == 0);
			return 0;
		});
	}

	/** Puts the camera at this angle from its nose, or at the next one from which it can be seen. */
	private void look(double round, double down, double far, double lead) {
		on(p -> {
			double size = drake.species().build().scale(), facing = Mth.atan2(way.z, way.x);
			Vec3 middle = drake.position().add(0, drake.species().build().middle() * drake.size(), 0);
			for (int i = 0; i < 12; i++) {
				double a = facing + (round + (i + 1) / 2 * (i % 2 == 0 ? 12 : -12)) * Mth.DEG_TO_RAD, b = (down + i) * Mth.DEG_TO_RAD;
				Vec3 eye = middle.add(Math.cos(a) * Math.cos(b) * far * size, Math.sin(b) * far * size, Math.sin(a) * Math.cos(b) * far * size);
				boolean free = p.level().clip(new ClipContext(eye, middle, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS && eye.y > ground(p.level(), eye.x, eye.z) + 0.4;
				if (free || i == 11) {
					p.connection.teleport(eye.x, eye.y - p.getEyeHeight(), eye.z, (float) (a * Mth.RAD_TO_DEG) + 90, (float) (b * Mth.RAD_TO_DEG));
					return 0;
				}
			}
			return 0;
		});
	}
}
