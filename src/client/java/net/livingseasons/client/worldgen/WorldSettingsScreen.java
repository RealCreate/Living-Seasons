package net.livingseasons.client.worldgen;

import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Opens from the Customize button next to the Default world type. Every choice is one button that steps through a few
 * named values, with the details in its tooltip. It uses vanilla's look, like the world creation screen around it.
 */
public class WorldSettingsScreen extends Screen {
	private record Value(String name, double number) {
	}

	/** One button: what it is called, what it can be, and which setting it reads and writes. */
	private record Choice(String key, List<Value> values, Function<WorldSettings, Double> get, BiConsumer<WorldSettings, Double> set) {
		int index(WorldSettings settings) {
			double now = get.apply(settings);
			int best = 0;
			for (int i = 1; i < values.size(); i++) {
				if (Math.abs(values.get(i).number - now) < Math.abs(values.get(best).number - now)) {
					best = i;
				}
			}
			return best;
		}

		Component label(WorldSettings settings) {
			return CommonComponents.optionNameValue(text(key), text("value." + values.get(index(settings)).name));
		}

		void step(WorldSettings settings) {
			set.accept(settings, values.get((index(settings) + 1) % values.size()).number);
		}
	}

	private static final List<Choice> CHOICES = List.of(
			new Choice("height", List.of(new Value("height_vanilla", WorldSettings.VANILLA_TOP), new Value("height_tall", WorldSettings.DEFAULT_TOP),
					new Value("height_extreme", WorldSettings.EXTREME_TOP)), s -> (double) s.worldTop, (s, v) -> s.worldTop = v.intValue()),
			new Choice("mountains", values("low", 0.5, "normal", 1, "huge", 1.4), s -> s.mountainHeight, (s, v) -> s.mountainHeight = v),
			new Choice("slopes", values("gentle", 0.7, "normal", 1, "steep", 1.5), s -> s.mountainSteepness, (s, v) -> s.mountainSteepness = v),
			new Choice("rivers", values("narrow", 0.55, "normal", 1, "wide", 2), s -> s.riverWidth, (s, v) -> s.riverWidth = v),
			new Choice("continents", values("small", 0.55, "normal", 1, "huge", 2), s -> s.continentSize, (s, v) -> s.continentSize = v),
			new Choice("biomes", values("small", 0.55, "normal", 1, "large", 1.6, "huge", 2.5), s -> s.biomeSize, (s, v) -> s.biomeSize = v),
			new Choice("caves", values("small", 0.3, "normal", 1, "huge", 1.8), s -> s.caveSize, (s, v) -> s.caveSize = v),
			new Choice("trees", values("small", 0.75, "normal", 1, "large", 1.25), s -> s.treeSize, (s, v) -> s.treeSize = v),
			new Choice("giants", values("off", 0, "rare", 0.4, "normal", 1, "common", 1.5), s -> s.giantTrees, (s, v) -> s.giantTrees = v),
			new Choice("boulders", values("off", 0, "rare", 0.4, "normal", 1, "common", 2), s -> s.boulders, (s, v) -> s.boulders = v),
			new Choice("roads", values("off", 0, "on", 1), s -> s.villageRoads ? 1.0 : 0.0, (s, v) -> s.villageRoads = v > 0.5),
			new Choice("season", List.of(new Value("season_default", 0), new Value("season_3", 3), new Value("season_7", 7),
					new Value("season_14", 14), new Value("season_28", 28)), s -> (double) s.daysPerSeason, (s, v) -> s.daysPerSeason = v.intValue()));

	private static List<Value> values(Object... namesAndNumbers) {
		List<Value> out = new ArrayList<>();
		for (int i = 0; i < namesAndNumbers.length; i += 2) {
			out.add(new Value((String) namesAndNumbers[i], ((Number) namesAndNumbers[i + 1]).doubleValue()));
		}
		return out;
	}

	private static Component text(String key) {
		return Component.translatable("livingseasons.world." + key);
	}

	private final Screen parent;
	private final Consumer<WorldSettings> done;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
	private final List<Button> buttons = new ArrayList<>();
	private WorldSettings settings;

	public WorldSettingsScreen(Screen parent, WorldSettings settings, Consumer<WorldSettings> done) {
		super(text("title"));
		this.parent = parent;
		this.settings = settings.copy();
		this.done = done;
	}

	@Override
	protected void init() {
		buttons.clear();
		layout.addTitleHeader(title, font);
		GridLayout grid = new GridLayout().spacing(4);
		GridLayout.RowHelper rows = grid.createRowHelper(2);
		for (Choice choice : CHOICES) {
			Button button = Button.builder(choice.label(settings), b -> {
				choice.step(settings);
				b.setMessage(choice.label(settings));
			}).width(154).tooltip(Tooltip.create(text(choice.key + ".tip"))).build();
			buttons.add(button);
			rows.addChild(button);
		}
		layout.addToContents(grid);
		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> done.accept(settings)).width(100).build());
		footer.addChild(Button.builder(text("reset"), b -> {
			settings = WorldSettings.defaults();
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setMessage(CHOICES.get(i).label(settings));
			}
		}).width(100).build());
		footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).width(100).build());
		layout.visitWidgets(this::addRenderableWidget);
		repositionElements();
	}

	@Override
	protected void repositionElements() {
		layout.arrangeElements();
	}

	@Override
	public void onClose() {
		ClientCompat.setScreen(minecraft, parent);
	}
}
