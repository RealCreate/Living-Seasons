package net.livingseasons.wild;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.test.Bot;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** Two players on a real server in the woods: who they see, what they hear, and what it costs. */
final class Shared {
	/** LS_SCENE=cold: by a cold sea instead of in the woods, river: at a river, warm: on the savanna, and sea: far out. */
	private static final boolean RIVER = WildTest.SCENES.equals("river"), SEA = WildTest.SCENES.equals("sea"), COLD = WildTest.SCENES.equals("cold"), WARM = WildTest.SCENES.equals("warm");
	private final ClientGameTestContext context;
	private final Map<String, Integer> heard = new ConcurrentHashMap<>();

	Shared(ClientGameTestContext context) {
		this.context = context;
	}

	void run() {
		Properties properties = new Properties();
		properties.setProperty("level-seed", "4242");
		properties.setProperty("online-mode", "false");
		try (TestDedicatedServerContext server = context.worldBuilder().setUseConsistentSettings(false).createServer(properties); TestDedicatedServerConnection connection = server.connect()) {
			for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_monsters false", "season set spring 3", "time set 500", "weather clear", "gamemode creative @a")) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(6);
				mc.getSoundManager().addListener((sound, set, range, relative) -> count(sound));
			});
			context.getInput().resizeWindow(320, 200);
			// Never waits for the land on the server's own thread: far away it can take a minute until all roads are planned.
			BlockPos at = server.computeOnServer(s -> {
				var me = s.getPlayerList().getPlayers().getFirst();
				BlockPos p = s.overworld().findClosestBiome3d(b -> SEA ? b.is(Biomes.DEEP_OCEAN) || b.is(Biomes.DEEP_LUKEWARM_OCEAN) : WARM ? b.is(Biomes.SAVANNA) : RIVER ? b.is(Biomes.RIVER) : COLD ? b.is(Biomes.SNOWY_BEACH) || b.is(Biomes.FROZEN_OCEAN) : b.is(Biomes.FOREST) || b.is(Biomes.FLOWER_FOREST), me.blockPosition(), 6000, 64, 64).getFirst();
				me.getAbilities().flying = true;
				me.onUpdateAbilities();
				me.teleportTo(s.overworld(), p.getX() + 0.5, 140, p.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
				return p;
			});
			for (int i = 0; i < 200 && !server.computeOnServer(s -> s.overworld().isPositionEntityTicking(at)); i++) {
				context.waitTicks(20);
			}
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				var me = s.getPlayerList().getPlayers().getFirst();
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
				me.teleportTo(level, at.getX() + 0.5, y + 3, at.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
				var other = Bot.join(s, "Other").player();
				other.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
				other.teleportTo(level, at.getX() + 4.5, y + 1, at.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
			});
			context.waitTicks(300);
			server.runOnServer(s -> {
				for (int i = 0; i < 60; i++) {
					s.getPlayerList().getPlayers().forEach(p -> {
						WildSpawns.someone(s.overworld(), p);
						WildSpawns.sea(s.overworld(), p);
					});
				}
			});
			heard.clear();
			context.waitTicks(600);
			Map<String, Integer> there = server.computeOnServer(s -> Land.count(s.overworld())), seen = new TreeMap<>();
			context.runOnClient(mc -> mc.level.entitiesForRendering().forEach(e -> {
				if (e instanceof WildAnimal a) {
					seen.merge(a.getType().toShortString(), 1, Integer::sum);
				}
			}));
			WildTest.log("two players, there are " + there + ", one sees " + seen);
			WildTest.check(there.values().stream().mapToInt(i -> i).sum() <= 40, "two players bring too many");
			WildTest.check(!seen.isEmpty(), "sees none");
			WildTest.log("a spring morning: " + heard);
			int spring = songs();
			server.runCommand("season set winter 3");
			server.runCommand("time set 6000");
			context.waitTicks(20);
			heard.clear();
			context.waitTicks(600);
			WildTest.log("a winter day: " + heard);
			WildTest.check(COLD || WARM || RIVER || SEA || spring >= 8 && spring > songs(), "songs: " + spring + " and " + songs());
			server.runCommand("time set 16000");
			context.waitTicks(20);
			heard.clear();
			context.waitTicks(600);
			WildTest.log("a winter night: " + heard);
			server.runOnServer(s -> SeasonsConfig.INSTANCE.wildAnimals = false);
			server.runOnServer(s -> {
				for (var e : List.copyOf(s.overworld().getEntitiesOfClass(WildAnimal.class, s.getPlayerList().getPlayers().getFirst().getBoundingBox().inflate(300)))) {
					e.discard();
				}
			});
			server.runCommand("season set spring 3");
			server.runCommand("time set 500");
			context.waitTicks(400);
			WildTest.check(server.computeOnServer(s -> Land.count(s.overworld())).isEmpty(), "switched off, and still " + server.computeOnServer(s -> Land.count(s.overworld())));
			// The land is settled by now, so that the two are measured in the same world.
			double without = time(server);
			server.runOnServer(s -> SeasonsConfig.INSTANCE.wildAnimals = true);
			server.runOnServer(s -> {
				for (int i = 0; i < 60; i++) {
					s.getPlayerList().getPlayers().forEach(p -> {
						WildSpawns.someone(s.overworld(), p);
						WildSpawns.sea(s.overworld(), p);
					});
				}
			});
			context.waitTicks(200);
			WildTest.log(String.format("a tick takes %.2f ms with %d of them and %.2f without", time(server), server.computeOnServer(s -> Land.count(s.overworld())).values().stream().mapToInt(i -> i).sum(), without));
			server.runOnServer(s -> SeasonsConfig.INSTANCE.wildAnimals = true);
		}
	}

	private double time(TestDedicatedServerContext server) {
		context.waitTicks(100);
		return server.computeOnServer(s -> s.getAverageTickTimeNanos() / 1e6);
	}

	private void count(SoundInstance sound) {
		if (sound.getIdentifier().getPath().startsWith("wild.")) {
			heard.merge(sound.getIdentifier().getPath(), 1, Integer::sum);
		}
	}

	private int songs() {
		return heard.entrySet().stream().filter(e -> e.getKey().endsWith("sing")).mapToInt(Map.Entry::getValue).sum();
	}
}
