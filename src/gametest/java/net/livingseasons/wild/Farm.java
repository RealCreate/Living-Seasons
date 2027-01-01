package net.livingseasons.wild;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.client.wild.FarmLooks;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Minecraft's own animals in our looks: how they move, and that the setting and resource packs bring back the old ones. */
final class Farm {
	private static final int Y = -60;
	private final ClientGameTestContext context;
	private final TestServerContext server;

	Farm(ClientGameTestContext context, TestServerContext server) {
		this.context = context;
		this.server = server;
	}

	void run() {
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(5);
			mc.options.fov().set(30);
		});
		context.getInput().resizeWindow(640, 400);
		context.getInput().pressKey(InputConstants.KEY_F1);
		cmd("kill @e[type=!player]");
		stage();
		if ("rules".matches(WildTest.SCENES)) {
			rules();
		}
		if ("speed".matches(WildTest.SCENES)) {
			speed();
		}
	}

	private void cmd(String... all) {
		for (String c : all) {
			server.runCommand(c);
		}
	}

	private void stage() {
		film("hen_stand", "chicken", 0, 2.6, 0.45, 8, 14);
		film("hen_walk", "chicken", 1.4, 2.6, 0.45, 8, 2);
		film("hen_quick", "chicken", 2.7, 2.6, 0.45, 8, 1);
		film("hen_run", "chicken", 5.4, 2.8, 0.45, 8, 1);
		film("hen_warm", "chicken{variant:\"minecraft:warm\"}", 1, 2.6, 0.45, 4, 3);
		film("hen_cold", "chicken{variant:\"minecraft:cold\"}", 1, 2.6, 0.45, 4, 3);
		film("cow_stand", "cow", 0, 6, 0.8, 8, 20);
		film("cow_walk", "cow", 1.7, 6, 0.8, 8, 3);
		film("cow_run", "cow", 6.5, 6.5, 0.8, 8, 2);
		film("cow_warm", "cow{variant:\"minecraft:warm\"}", 1, 6, 0.8, 4, 5);
		film("cow_cold", "cow{variant:\"minecraft:cold\"}", 1, 6, 0.8, 4, 5);
		film("calf", "cow{Age:-9000}", 3.5, 4, 0.5, 8, 2);
		film("mooshroom", "mooshroom", 1, 6, 0.8, 4, 5);
		film("mooshroom_calf", "mooshroom{Type:\"brown\",Age:-9000}", 1, 4, 0.5, 4, 5);
		if ("hen_sit".matches(WildTest.SCENES)) {
			cmd("time set 18000", "effect give @a night_vision infinite 0 true", "tp @a 0.5 -60.6 3.2 180 8", "summon chicken 0.5 -60 0.5 {NoAI:1b,Rotation:[-60f,0f],Tags:[\"farm\"]}", "summon chicken -0.6 -60 0.3 {NoAI:1b,variant:\"minecraft:cold\",Rotation:[-60f,0f],Tags:[\"farm\"]}");
			shots("hen_sit", 8, 20);
			WildTest.log(context.computeOnClient(mc -> FarmLooks.about(mc.level.entitiesForRendering())));
			cmd("time set 5000", "effect clear @a");
			clear();
		}
		if ("hen_fall".matches(WildTest.SCENES)) { // with a mind of its own
			cmd("tp @a 0.5 -58.5 9 180 5");
			cmd("fill -2 -60 -1 2 -57 2 barrier hollow", "fill -2 -57 -1 2 -57 2 air", "summon chicken 0.5 -56 0.5 {Rotation:[-90f,0f],Tags:[\"farm\"]}");
			shots("hen_fall", 12, 3);
			cmd("time set 18000");
			context.waitTicks(90);
			cmd("effect give @a night_vision infinite 0 true");
			shots("hen_night", 4, 20);
			String about = context.computeOnClient(mc -> FarmLooks.about(mc.level.entitiesForRendering()));
			WildTest.check(about.contains("sits 1.0"), "a hen sits down at night: " + about);
			WildTest.log("a hen sits down at night");
			cmd("time set 5000", "fill -2 -60 -1 2 -57 2 air", "effect clear @a");
			clear();
		}
	}

	/** Without the smoke and the drops. */
	private void clear() {
		WildTest.on(server, p -> {
			List<Entity> all = new ArrayList<>();
			p.level().getAllEntities().forEach(all::add);
			all.stream().filter(e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
			return 0;
		});
		context.waitTicks(3);
	}

	private void shots(String name, int frames, int every) {
		for (int f = 0; f < frames; f++) {
			context.waitTicks(every);
			context.takeScreenshot(TestScreenshotOptions.of(String.format("wild_%s_%02d", name, f)).withSize(640, 400));
		}
	}

	private void film(String name, String what, double speed, double far, double up, int frames, int every) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		String[] kind = what.replace("}", "").split("\\{");
		cmd("summon " + kind[0] + " 0.5 " + Y + " 0.5 {NoAI:1b,Tags:[\"farm\"],Rotation:[-90f,0f]" + (kind.length > 1 ? "," + kind[1] : "") + "}");
		for (int f = -1; f < frames; f++) {
			for (int i = 0; i < (f < 0 ? 14 : every); i++) {
				WildTest.on(server, p -> {
					for (Entity a : p.level().getAllEntities()) {
						if (a instanceof AgeableMob m && a.entityTags().contains("farm")) {
							a.setPos(a.getX() + speed / 20, a.getY(), a.getZ());
							a.setOnGround(true);
							m.yBodyRot = m.yHeadRot = -90;
							p.connection.teleport(a.getX() - speed / 10, a.getY() + up - p.getEyeHeight() + 0.15, a.getZ() + far, 180, 3);
						}
					}
					return 0;
				});
				context.waitTick();
			}
			if (f >= 0) {
				context.takeScreenshot(TestScreenshotOptions.of(String.format("wild_%s_%02d", name, f)).withSize(640, 400));
			}
		}
		clear();
	}

	// --- Who keeps the old look ---

	private void rules() {
		cmd("tp @a 0.5 -58 8 180 10");
		int x = -5;
		for (String s : List.of("chicken", "chicken{variant:\"minecraft:cold\"}", "chicken{Age:-9000}", "cow", "cow{Age:-9000}", "mooshroom", "sheep")) {
			String[] kind = s.replace("}", "").split("\\{");
			cmd("summon " + kind[0] + " " + x + " -60 0 {NoAI:1b,Tags:[\"farm\"]" + (kind.length > 1 ? "," + kind[1] : "") + "}");
			x += 2;
		}
		context.waitTicks(20);
		// Hen, hen of cold lands, chick, cow, calf, mooshroom, sheep.
		ours("as it comes", true, true, false, true, true, true, false);
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.newAnimalLooks = false);
		ours("switched off", false, false, false, false, false, false, false);
		context.waitTicks(5);
		context.takeScreenshot("wild_farm_off");
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.newAnimalLooks = true);
		context.waitTicks(5);
		context.takeScreenshot("wild_farm_on");
		pack(true, "assets/minecraft/textures/entity/chicken/chicken_temperate.png", "assets/minecraft/textures/entity/cow/mooshroom_red.png");
		ours("with a pack for hens and mooshrooms", false, true, false, true, true, false, false);
		context.waitTicks(5);
		context.takeScreenshot("wild_farm_pack");
		pack(true, "assets/minecraft/optifine/cem/cow.jem");
		ours("with a pack for the shape of cows", true, true, false, false, false, false, false);
		pack(false);
		ours("without the pack again", true, true, false, true, true, true, false);
		clear();
	}

	private void ours(String when, boolean... wanted) {
		String found = context.computeOnClient(mc -> {
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < wanted.length; i++) {
				double x = -5 + i * 2;
				Entity a = null;
				for (Entity e : mc.level.entitiesForRendering()) {
					a = e instanceof AgeableMob && Math.abs(e.getX() - x) < 0.8 ? e : a;
				}
				boolean own = mc.getEntityRenderDispatcher().getRenderer(a) == FarmLooks.renderer(a);
				if (own != wanted[i]) {
					b.append(' ').append(i);
				}
			}
			return b.toString();
		});
		WildTest.check(found.isEmpty(), when + ": wrong look for" + found);
		WildTest.log(when + ": right");
	}

	/** Turns on a resource pack with these files in it. */
	private void pack(boolean on, String... files) {
		CompletableFuture<?>[] done = {null};
		context.runOnClient(mc -> {
			Path folder = mc.gameDirectory.toPath().resolve("resourcepacks/farm" + files.length);
			try {
				if (on) {
					Files.createDirectories(folder);
					Files.writeString(folder.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"farm\",\"pack_format\":80,\"min_format\":1,\"max_format\":9999}}");
					for (String f : files) {
						Files.createDirectories(folder.resolve(f).getParent());
						if (f.endsWith(".png")) {
							try (InputStream in = mc.getResourceManager().getResource(net.minecraft.resources.Identifier.withDefaultNamespace("textures/entity/pig/pig_temperate.png")).orElseThrow().open()) {
								Files.write(folder.resolve(f), in.readAllBytes());
							}
						} else {
							Files.writeString(folder.resolve(f), "{}");
						}
					}
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			PackRepository packs = mc.getResourcePackRepository();
			packs.reload();
			List<String> chosen = new ArrayList<>(packs.getSelectedIds());
			chosen.removeIf(id -> id.startsWith("file/farm"));
			if (on) {
				WildTest.check(packs.getAvailableIds().contains("file/farm" + files.length), "the pack is there: " + packs.getAvailableIds());
				chosen.add("file/farm" + files.length);
			}
			packs.setSelected(chosen);
			done[0] = mc.reloadResourcePacks();
		});
		context.waitFor(mc -> done[0].isDone() && mc.gui.overlay() == null, 2400);
		context.waitTicks(10);
	}

	// --- How long a full farm takes to draw ---

	private void speed() {
		cmd("tp @a 0.5 -56 9 180 30");
		for (int i = 0; i < 100; i++) {
			cmd("summon " + (i % 4 == 0 ? "cow" : "chicken") + " " + (i % 10 - 4.5) * 0.9 + " -60 " + (i / 10 - 6) * 0.9 + " {NoAI:1b,Tags:[\"farm\"]}");
		}
		context.waitTicks(40);
		cmd("tick rate 1000");
		for (int round = 0; round < 3; round++) {
			for (boolean own : new boolean[]{true, false}) {
				context.runOnClient(mc -> SeasonsConfig.INSTANCE.newAnimalLooks = own);
				context.waitTicks(10);
				long from = System.nanoTime();
				context.waitTicks(200);
				WildTest.log((own ? "ours" : "old ones") + ": 200 pictures in " + (System.nanoTime() - from) / 1000000 + " ms");
			}
		}
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.newAnimalLooks = true);
		cmd("tick rate 20");
		context.takeScreenshot("wild_farm_full");
		clear();
	}
}
