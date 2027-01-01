package net.livingseasons.client.settings;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.serialization.Codec;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Everything in config/livingseasons.json, in the look of Minecraft's own options. Opens from Mod Menu. Each option is named
 * after its field in {@link SeasonsConfig}: the texts are livingseasons.settings.FIELD and .FIELD.tip. SettingsTest fails when
 * a field is missing here. What the world does is up to the server, so those are grey while playing on one.
 */
public class SettingsScreen extends OptionsSubScreen {
	private static final SeasonsConfig DEFAULTS = new SeasonsConfig();

	private final Map<String, OptionInstance<?>> all = new HashMap<>();
	private final List<OptionInstance<?>> ofTheWorld = new ArrayList<>();
	private boolean worldPart;

	public SettingsScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, text("title"));
	}

	private static Component text(String key) {
		return Component.translatable("livingseasons.settings." + key);
	}

	/** On somebody else's server. */
	private static boolean guest() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level != null && !mc.hasSingleplayerServer();
	}

	@Override
	protected void addOptions() {
		ofTheWorld.clear();
		worldPart = false;
		list.addHeader(text("look"));
		add(flag("seasonalColors"), flag("bareTreesInWinter"),
			number("leafParticleMultiplier", 0, 20, 1, SettingsScreen::times), flag("blizzardFog"),
			flag("seasonDial"), flag("seasonDialPinned"),
			choice("seasonDialSize", "small", "medium", "large"), flag("compassRing"), flag("runestonesOnMaps"), flag("distantSeasons"),
			flag("placeTitles"), flag("ownMusic"), flag("birdsong"), flag("newAnimalLooks"), flag("storyVoice"), flag("storySubtitles"), flag("bossBars"), flag("leaderboardPinned"),
			flag("tradingStyle"), flag("advancementStyle"));
		worldPart = true;
		list.addHeader(text(guest() ? "seasons.server" : "seasons"));
		add(slider("daysPerSeason", 1, 60, SeasonsConfig.INSTANCE.ownDaysPerSeason(), DEFAULTS.daysPerSeason, SettingsScreen::plain,
				days -> SeasonsConfig.INSTANCE.ownDaysPerSeason(days)),
			choice("difficulty", "cozy", "normal", "survival"),
			flag("fallingLeafPiles"), flag("windDrifts"),
			number("maxSnowLayers", 1, 8, 1, SettingsScreen::plain), number("maxDriftLayers", 8, 24, 1, SettingsScreen::plain),
			flag("roofCollapse"), flag("steepRoofShedding"),
			flag("avalanches"), flag("blizzards"),
			flag("thinIce"), flag("meltwaterAndFloods"),
			flag("winterStopsGrowth"), flag("seasonalCrops"),
			flag("wildAnimals"), flag("seasonalAnimals"), flag("seasonalMobs"),
			flag("biomeEvents"), flag("terrainEffects"),
			flag("pondsDryInSummer"), flag("wildfires"),
			number("dryLightningChancePerHour", 0, 50, 0.01, SettingsScreen::percent), flag("burnedGroundRegrows"));
		list.addHeader(text("danger"));
		add(flag("dangerByDistance"), flag("dangerMessages"), flag("worldGrowsStronger"),
			number("dangerDistance", 1, 16, 0.25, SettingsScreen::times), number("dangerStrength", 0, 12, 0.25, SettingsScreen::times));
		list.addHeader(text("travel"));
		add(number("runestoneCost", 0, 12, 0.25, SettingsScreen::times), number("bookTravelLevel", 0, 101, 1, SettingsScreen::level),
			number("waypointTravelLevel", 0, 101, 1, SettingsScreen::level), number("dragonHatchMinutes", 1, 120, 1, SettingsScreen::minutes),
			number("dragonGrowMinutes", 1, 120, 5, SettingsScreen::minutes));
		list.addHeader(text("speed"));
		add(number("surfaceUpdatesPerTick", 0, 8, 1, SettingsScreen::plain), number("catchUpChunksPerTick", 0, 16, 1, SettingsScreen::plain),
			number("avalancheStepsPerTick", 0, 32, 8, SettingsScreen::plain));
		if (guest()) {
			for (OptionInstance<?> option : ofTheWorld) {
				AbstractWidget widget = list.findOption(option);
				if (widget != null) {
					widget.active = false;
				}
			}
		}
	}

	private void add(OptionInstance<?>... options) {
		list.addSmall(options);
		if (worldPart) {
			ofTheWorld.addAll(List.of(options));
		}
	}

	/** For the test: the option for this field, or null. */
	public @Nullable OptionInstance<?> option(String field) {
		return all.get(field);
	}

	private <T> OptionInstance<T> named(String field, OptionInstance<T> option) {
		all.put(field, option);
		return option;
	}

	@Override
	protected void addFooter() {
		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(text("folder"), b -> Blaze3D.openPath(FabricLoader.getInstance().getConfigDir()))
			.width(150).tooltip(Tooltip.create(text("folder.tip"))).build());
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(150).build());
	}

	@Override
	public void removed() {
		super.removed();
		SeasonsConfig.INSTANCE.save();
	}

	// --- Options from fields ---

	private static Object read(SeasonsConfig config, String field) {
		try {
			return SeasonsConfig.class.getField(field).get(config);
		} catch (ReflectiveOperationException e) {
			throw new IllegalArgumentException("No setting " + field, e);
		}
	}

	private static void write(String field, Object value) {
		try {
			SeasonsConfig.class.getField(field).set(SeasonsConfig.INSTANCE, value);
		} catch (ReflectiveOperationException e) {
			throw new IllegalArgumentException("No setting " + field, e);
		}
	}

	private static <T> OptionInstance.TooltipSupplier<T> tip(String field, Component normally) {
		return OptionInstance.cachedConstantTooltip(Component.empty().append(text(field + ".tip")).append("\n")
			.append(Component.translatable("livingseasons.settings.normally", normally).withStyle(ChatFormatting.GRAY)));
	}

	private OptionInstance<Boolean> flag(String field) {
		Component normally = (Boolean) read(DEFAULTS, field) ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
		return named(field, OptionInstance.createBoolean("livingseasons.settings." + field, tip(field, normally), (Boolean) read(SeasonsConfig.INSTANCE, field), on -> write(field, on)));
	}

	private OptionInstance<String> choice(String field, String... values) {
		return named(field, new OptionInstance<>("livingseasons.settings." + field, tip(field, text(field + "." + read(DEFAULTS, field))),
			(caption, value) -> text(field + "." + value), new OptionInstance.Enum<>(List.of(values), Codec.STRING),
			(String) read(SeasonsConfig.INSTANCE, field), value -> write(field, value)));
	}

	/** A slider for a whole or broken number: its places times {@code step}. A value from the file between two places stays until it is moved. */
	private OptionInstance<Integer> number(String field, int from, int to, double step, Shown show) {
		boolean whole = read(DEFAULTS, field) instanceof Integer;
		return slider(field, from, to, place(field, SeasonsConfig.INSTANCE, step), place(field, DEFAULTS, step), i -> show.text(i * step), i -> {
			if (whole) {
				write(field, (int) Math.round(i * step));
			} else {
				write(field, (float) (i * step));
			}
		});
	}

	private static int place(String field, SeasonsConfig config, double step) {
		return (int) Math.round(((Number) read(config, field)).doubleValue() / step);
	}

	private OptionInstance<Integer> slider(String field, int from, int to, int now, int normal, IntFunction<Component> show, IntConsumer set) {
		return named(field, new OptionInstance<>("livingseasons.settings." + field, tip(field, show.apply(normal)),
			(caption, i) -> CommonComponents.optionNameValue(caption, show.apply(i)), new OptionInstance.IntRange(from, to),
			Math.clamp(now, from, to), set::accept));
	}

	@FunctionalInterface
	private interface Shown {
		Component text(double value);
	}

	private static Component plain(double v) {
		return Component.literal(String.valueOf(Math.round(v)));
	}

	private static Component times(double v) {
		return Component.literal("×" + (v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v)));
	}

	private static Component percent(double v) {
		return Component.literal(Math.round(v * 100) + "%");
	}

	private static Component minutes(double v) {
		return Component.translatable("livingseasons.settings.minutes", Math.round(v));
	}

	private static Component level(double v) {
		return v <= 0 ? text("everyone") : v > 100 ? text("nobody") : plain(v);
	}
}
