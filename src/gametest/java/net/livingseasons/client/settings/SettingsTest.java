package net.livingseasons.client.settings;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.test.SmokeTest;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Every setting in the file is on the settings screen, has its texts, and is saved. With Mod Menu, its button opens the screen. */
public class SettingsTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		boolean modMenu = FabricLoader.getInstance().isModLoaded("modmenu");
		context.runOnClient(mc -> {
			Screen title = ClientCompat.screen(mc);
			ClientCompat.setScreen(mc, modMenu ? FromModMenu.open(title) : new SettingsScreen(title));
		});
		context.waitTicks(5);
		context.takeScreenshot("settings-1");
		List<String> wrong = new ArrayList<>();
		context.runOnClient(mc -> {
			SettingsScreen screen = (SettingsScreen) ClientCompat.screen(mc);
			for (Field field : SeasonsConfig.class.getFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				String key = "livingseasons.settings." + field.getName();
				if (!Language.getInstance().has(key) || !Language.getInstance().has(key + ".tip")) {
					wrong.add("no text for " + field.getName());
				}
				OptionInstance<?> option = screen.option(field.getName());
				if (option == null) {
					wrong.add("not on the screen: " + field.getName());
				}
			}
			SettingsTest.<Boolean>choose(screen, "avalanches", false);
			SettingsTest.<Integer>choose(screen, "dangerDistance", 6);
			SettingsTest.<Integer>choose(screen, "daysPerSeason", 12);
			SettingsTest.<String>choose(screen, "difficulty", "survival");
		});
		for (int page = 2; page <= 5; page++) {
			context.runOnClient(mc -> {
				for (GuiEventListener child : ClientCompat.screen(mc).children()) {
					if (child instanceof AbstractWidget list) {
						list.mouseScrolled(list.getX() + 5, list.getY() + 5, 0, -9);
					}
				}
			});
			context.waitTicks(3);
			context.takeScreenshot("settings-" + page);
		}
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.waitTicks(5);
		try {
			String file = Files.readString(FabricLoader.getInstance().getConfigDir().resolve("livingseasons.json"));
			for (String line : List.of("\"avalanches\": false", "\"dangerDistance\": 1.5", "\"daysPerSeason\": 12", "\"difficulty\": \"survival\"", "\"maxDriftLayers\": 24")) {
				if (!file.contains(line)) {
					wrong.add("not saved: " + line);
				}
			}
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
		if (!wrong.isEmpty()) {
			throw new AssertionError(String.join("; ", wrong));
		}
		System.out.println("[LivingSeasonsTest] settings: all there and saved, Mod Menu " + modMenu);
	}

	@SuppressWarnings("unchecked")
	private static <T> void choose(SettingsScreen screen, String field, T value) {
		OptionInstance<T> option = (OptionInstance<T>) screen.option(field);
		option.set(value);
		// A slider writes its own place when the screen closes, so it has to move too.
		screen.resetOption(option);
	}

	/** Only touched with Mod Menu. */
	private static final class FromModMenu {
		static Screen open(Screen parent) {
			return FabricLoader.getInstance().getEntrypointContainers("modmenu", com.terraformersmc.modmenu.api.ModMenuApi.class).stream()
				.filter(c -> c.getProvider().getMetadata().getId().equals("livingseasons")).findFirst().orElseThrow()
				.getEntrypoint().getModConfigScreenFactory().create(parent);
		}
	}
}
