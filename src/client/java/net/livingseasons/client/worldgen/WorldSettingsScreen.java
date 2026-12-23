package net.livingseasons.client.worldgen;

import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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
import java.util.stream.Stream;

/**
 * Opens from the Customize button next to the Default world type. The build limit is a slider with a box to type it in.
 * Another slider sets how common rare buildings are. Every other choice is one button that steps through a few named values. Details are in the tooltips. It uses vanilla's look, like the world creation screen around it.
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

	private static final boolean PLENTY = FabricLoader.getInstance().isModLoaded("biomesoplenty");
	private static final List<Choice> CHOICES = Stream.of(
			new Choice("mountains", values("low", 0.5, "normal", 1, "huge", 1.4), s -> s.mountainHeight, (s, v) -> s.mountainHeight = v),
			new Choice("slopes", values("gentle", 0.7, "normal", 1, "steep", 1.5), s -> s.mountainSteepness, (s, v) -> s.mountainSteepness = v),
			new Choice("rivers", values("narrow", 0.55, "normal", 1, "wide", 2), s -> s.riverWidth, (s, v) -> s.riverWidth = v),
			new Choice("continents", values("small", 0.55, "normal", 1, "huge", 2), s -> s.continentSize, (s, v) -> s.continentSize = v),
			new Choice("biomes", values("small", 0.55, "normal", 1, "large", 1.6, "huge", 2.5), s -> s.biomeSize, (s, v) -> s.biomeSize = v),
			new Choice("caves", values("small", 0.3, "normal", 1, "huge", 1.8), s -> s.caveSize, (s, v) -> s.caveSize = v),
			new Choice("trees", values("small", 0.75, "normal", 1, "large", 1.25), s -> s.treeSize, (s, v) -> s.treeSize = v),
			new Choice("giants", values("off", 0, "rare", 0.4, "normal", 1, "common", 1.5), s -> s.giantTrees, (s, v) -> s.giantTrees = v),
			new Choice("boulders", values("off", 0, "rare", 0.4, "normal", 1, "common", 2), s -> s.boulders, (s, v) -> s.boulders = v),
			new Choice("volcanoes", values("off", 0, "rare", 0.4, "normal", 1, "common", 1.3), s -> s.volcanoes, (s, v) -> s.volcanoes = v),
			new Choice("roads", values("off", 0, "on", 1), s -> s.villageRoads ? 1.0 : 0.0, (s, v) -> s.villageRoads = v > 0.5),
			new Choice("villages", values("villages_game", 0, "villages_ours", 1), s -> (double) s.villages, (s, v) -> s.villages = v.intValue()),
			new Choice("nether", values("nether_game", 0, "nether_ours", 1), s -> (double) s.nether, (s, v) -> s.nether = v.intValue()),
			new Choice("end", values("end_game", 0, "end_ours", 1), s -> (double) s.end, (s, v) -> s.end = v.intValue()),
			new Choice("structures", values("off", 0, "on", 1), s -> s.yungsStructures.isEmpty() ? 0.0 : 1.0, (s, v) -> s.setYungsStructures(v > 0.5)),
			new Choice("plenty", values("off", 0, "plenty_biomes", 1, "plenty_blocks", 2), s -> (double) s.biomesOPlenty, (s, v) -> s.biomesOPlenty = v.intValue()),
			new Choice("season", List.of(new Value("season_default", 0), new Value("season_3", 3), new Value("season_7", 7),
					new Value("season_14", 14), new Value("season_28", 28)), s -> (double) s.daysPerSeason, (s, v) -> s.daysPerSeason = v.intValue()))
			.filter(choice -> PLENTY || !choice.key.equals("plenty")).toList();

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
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 26, 30);
	private final List<Button> buttons = new ArrayList<>();
	private WorldSettings settings;
	private HeightSlider heightSlider;
	private HeightBox heightBox;
	private BuildingsSlider buildingsSlider;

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
		GridLayout grid = new GridLayout().columnSpacing(4).rowSpacing(2);
		GridLayout.RowHelper rows = grid.createRowHelper(2);
		heightSlider = new HeightSlider();
		heightBox = new HeightBox();
		LinearLayout height = LinearLayout.horizontal().spacing(4);
		height.addChild(heightSlider);
		height.addChild(heightBox);
		rows.addChild(height);
		buildingsSlider = new BuildingsSlider();
		for (Choice choice : CHOICES) {
			Button button = Button.builder(choice.label(settings), b -> {
				choice.step(settings);
				b.setMessage(choice.label(settings));
			}).width(154).tooltip(Tooltip.create(text(choice.key + ".tip"))).build();
			buttons.add(button);
			rows.addChild(button);
			if (choice.key.equals("structures")) {
				rows.addChild(buildingsSlider);
			}
		}
		layout.addToContents(grid);
		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> done.accept(settings)).width(100).build());
		footer.addChild(Button.builder(text("reset"), b -> {
			settings = WorldSettings.defaults();
			heightSlider.show();
			heightBox.show();
			buildingsSlider.show();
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

	/** Drags the build limit in the steps the game allows, up to where mountains stop growing with it. */
	private class HeightSlider extends AbstractSliderButton {
		private static final int STEPS = (WorldSettings.TALLEST_TERRAIN_TOP - WorldSettings.VANILLA_TOP) / WorldSettings.TOP_STEP;

		HeightSlider() {
			super(0, 0, 106, 20, CommonComponents.EMPTY, 0);
			setTooltip(Tooltip.create(text("height.tip")));
			show();
		}

		void show() {
			value = Math.min(1, (double) (settings.worldTop - WorldSettings.VANILLA_TOP) / WorldSettings.TOP_STEP / STEPS);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(CommonComponents.optionNameValue(text("height"), Component.literal(Integer.toString(settings.worldTop))));
		}

		@Override
		protected void applyValue() {
			settings.worldTop = WorldSettings.VANILLA_TOP + (int) Math.round(value * STEPS) * WorldSettings.TOP_STEP;
			heightBox.show();
		}
	}

	/** From half as many rare buildings as the plain game has to four times as many, with a place for just as many. */
	private class BuildingsSlider extends AbstractSliderButton {
		private static final double[] STEPS = {WorldSettings.FEWEST_BUILDINGS, 1, 1.5, WorldSettings.RARE_BUILDINGS, 3, WorldSettings.MOST_BUILDINGS};

		BuildingsSlider() {
			super(0, 0, 154, 20, CommonComponents.EMPTY, 0);
			setTooltip(Tooltip.create(text("buildings.tip")));
			show();
		}

		void show() {
			int best = 0;
			for (int i = 1; i < STEPS.length; i++) {
				if (Math.abs(STEPS[i] - settings.rareBuildings) < Math.abs(STEPS[best] - settings.rareBuildings)) {
					best = i;
				}
			}
			value = (double) best / (STEPS.length - 1);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			double now = settings.rareBuildings;
			setMessage(CommonComponents.optionNameValue(text("buildings"), now == 1 ? text("value.minecraft")
					: Component.literal((now == Math.rint(now) ? Integer.toString((int) now) : Double.toString(now)) + "x")));
		}

		@Override
		protected void applyValue() {
			settings.rareBuildings = STEPS[(int) Math.round(value * (STEPS.length - 1))];
		}
	}

	/** Takes any height. The slider next to it shows the allowed one that will be used, and so does the box when left. */
	private class HeightBox extends EditBox {
		private static final int NORMAL = 0xFFE0E0E0, OUT_OF_RANGE = 0xFFFF5555;

		HeightBox() {
			super(WorldSettingsScreen.this.font, 0, 0, 44, 20, text("height"));
			setMaxLength(4);
			setTooltip(Tooltip.create(text("height.type.tip")));
			show();
			setResponder(this::typed);
		}

		void show() {
			setValue(Integer.toString(settings.worldTop));
		}

		private void typed(String typed) {
			int top;
			try {
				top = Integer.parseInt(typed.trim());
			} catch (NumberFormatException e) {
				setTextColor(OUT_OF_RANGE);
				return;
			}
			setTextColor(top < WorldSettings.VANILLA_TOP || top > WorldSettings.MAX_TOP ? OUT_OF_RANGE : NORMAL);
			int allowed = WorldSettings.nearestTop(top);
			if (allowed != settings.worldTop) {
				settings.worldTop = allowed;
				heightSlider.show();
			}
		}

		@Override
		public void setFocused(boolean focused) {
			boolean left = isFocused() && !focused;
			super.setFocused(focused);
			if (left) {
				show();
			}
		}
	}
}
