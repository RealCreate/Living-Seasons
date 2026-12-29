package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.WorldSettings;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.livingseasons.worldgen.villages.HouseStyle.Mix;
import net.livingseasons.worldgen.villages.HouseStyle.Pitch;
import net.livingseasons.worldgen.villages.HouseStyle.Rock;
import net.livingseasons.worldgen.villages.HouseStyle.Tiles;
import net.livingseasons.worldgen.villages.HouseStyle.Touch;
import net.livingseasons.worldgen.villages.HouseStyle.Wood;
import net.minecraft.core.Holder;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Which biome builds how: one line for each kind of land, by the names of biomes, Minecraft's, ours and those of Biomes O' Plenty. */
final class VillageStyles {
	private record Row(String name, Pattern biomes, Form form, String wood, String trim, String rock, String lowers, String uppers, String roofs, DyeColor color, DyeColor color2,
			String pots, Touch touch) {
	}

	private static Row row(String name, String biomes, Form form, String wood, String trim, String rock, String lowers, String uppers, String roofs, DyeColor color, DyeColor color2,
			String pots, Touch touch) {
		return new Row(name, Pattern.compile("^(" + biomes + ")$"), form, wood, trim, rock, lowers, uppers, roofs, color, color2, pots, touch);
	}

	private static final String COLD = "potted_fern potted_spruce_sapling potted_blue_orchid", MILD = "potted_poppy potted_oxeye_daisy potted_cornflower potted_fern",
		WARM = "potted_allium potted_azalea_bush potted_pink_tulip", DRY = "potted_cactus potted_dead_bush potted_acacia_sapling",
		WET = "potted_fern potted_blue_orchid potted_bamboo", EAST = "potted_bamboo potted_azalea_bush potted_cherry_sapling", ODD = "potted_brown_mushroom potted_red_mushroom potted_fern";

	/** The first line that fits counts. A slash means: the first of these woods that is installed. */
	private static final List<Row> ROWS = List.of(
		// ---- the magical ones
		row("moonglow", "moonglow_grove|mystic_grove|auroral_garden", Form.TIMBER, "magic/warped", "dark_oak", "dark", "tuff|moon", "plaster|moon", "dark_prismarine|warped waxed_oxidized_cut_copper",
			DyeColor.LIGHT_BLUE, DyeColor.PURPLE, "potted_blue_orchid potted_warped_fungus potted_warped_roots", Touch.CRYSTAL_GARDEN),
		row("amethyst", "amethyst_vale", Form.STONE, "jacaranda/cherry", "dark_oak", "pale", "lightstone|chalk", "plaster|violet", "purpur|purpur purple_concrete",
			DyeColor.PURPLE, DyeColor.WHITE, "potted_allium potted_blue_orchid", Touch.CRYSTAL_GARDEN),
		row("cloudwood", "cloudwood", Form.TIMBER, "pale_oak", "birch", "chalk", "chalk|white", "white|wood", "light_blue_concrete waxed_oxidized_cut_copper|pale_oak",
			DyeColor.LIGHT_BLUE, DyeColor.WHITE, "potted_azure_bluet potted_lily_of_the_valley", Touch.CRYSTAL_GARDEN),
		row("ominous", "ominous_woods|pale_garden", Form.STONE, "umbran/pale_oak", "umbran/dark_oak", "dark", "tuff|greystone", "tuff|trim", "deepslate_tile deepslate_brick|dark_oak",
			DyeColor.GRAY, DyeColor.PURPLE, "potted_closed_eyeblossom potted_pale_oak_sapling", Touch.STANDING_STONES),
		row("origin", "(wintry_)?origin_valley", Form.TIMBER, "origin_oak/oak", "origin_oak/oak", "grey", "cobble|brick", "wood|white", "cobblestone|brick",
			DyeColor.RED, DyeColor.YELLOW, "potted_poppy potted_dandelion", Touch.ORCHARD),
		row("mushroom", "mushroom_woods|mushroom_fields|fungal_jungle", Form.ROUND, "mangrove", "dark_oak", "mossy", "plaster|cobble", "plaster", "red_nether_brick crimson|dark_oak spruce",
			DyeColor.RED, DyeColor.WHITE, ODD, Touch.MUSHROOM_BED),

		// ---- the east
		row("sakura", "cherry_grove|sakura_valley|blossom_heights|snowblossom_grove", Form.JAPAN, "dark_oak", "dark_oak", "cut", "white|trim", "white", "deepslate_tile|deepslate_tile deepslate_brick",
			DyeColor.RED, DyeColor.WHITE, EAST, Touch.TORII),
		row("hinoki", "cloud_forest|jade_cliffs", Form.JAPAN, "fir/spruce", "spruce", "mossy", "wood|white", "white|wood", "straw|spruce dark_oak",
			DyeColor.GREEN, DyeColor.WHITE, EAST, Touch.HOT_SPRING),
		row("bamboo", "bamboo_.*|karst_jungle|overgrown_greens", Form.CHINA, "mangrove", "mangrove", "cut", "white|white|lightstone", "white|wood", "deepslate_tile|dark_prismarine|deepslate_tile tuff_brick",
			DyeColor.RED, DyeColor.YELLOW, EAST, Touch.MOON_GATE),

		// ---- frozen
		row("ice", "ice_spikes|frozen_spires|glacier|frozen_peaks|jagged_peaks", Form.ICE, "spruce", "spruce", "ice", "snow|ice", "snow", "snow_brick",
			DyeColor.LIGHT_BLUE, DyeColor.WHITE, COLD, Touch.ICE_CARVING),
		row("tundra", "snowy_plains|snowy_beach|red_tundra|tundra|cold_desert|muskeg", Form.TURF, "spruce", "spruce", "dark", "turf|logs", "wood|logs", "turf",
			DyeColor.LIGHT_BLUE, DyeColor.RED, COLD, Touch.HOT_SPRING),
		row("chalet", "snowy_slopes|grove|meadow|alpine_meadow|highland|stony_peaks", Form.CHALET, "spruce", "spruce", "grey", "plaster|greystone|cobble", "wood|logs", "spruce dark_oak|deepslate_tile",
			DyeColor.RED, DyeColor.WHITE, "potted_red_tulip potted_poppy potted_oxeye_daisy", Touch.BEEHIVES),

		// ---- northern forests
		row("redwood", "redwood_forest|old_growth_pine_taiga", Form.LOG, "redwood/mangrove", "spruce", "mossy", "logs|wood", "wood|logs", "redwood/mangrove dark_oak|mossy_cobblestone cobblestone",
			DyeColor.GREEN, DyeColor.ORANGE, COLD, Touch.SAWMILL),
		row("birchlog", "birch_taiga|larch_forest", Form.LOG, "birch", "spruce", "grey", "bark|logs", "wood|logs", "spruce|cobbled_deepslate tuff_brick",
			DyeColor.ORANGE, DyeColor.WHITE, COLD, Touch.SAWMILL),
		row("izba", ".*taiga|frost_fir_forest|.*coniferous_forest|.*fir_clearing|crag", Form.LOG, "fir/spruce", "dark_oak", "dark", "logs|bark", "logs|wood", "spruce dark_oak|deepslate_tile deepslate_brick",
			DyeColor.LIGHT_BLUE, DyeColor.WHITE, COLD, Touch.GREENHOUSE),

		// ---- windy stone country
		row("granite", "granite_shield|windswept_gravelly_hills|rocky_shrubland", Form.STONE, "pine/spruce", "dark_oak", "granite", "granite|granite|brick", "granite|plaster", "deepslate_tile|dark_oak spruce",
			DyeColor.ORANGE, DyeColor.WHITE, COLD, Touch.QUARRY),
		row("moor", "heather_moor|windswept_hills|windswept_forest|moor|stony_shore|gravel_beach", Form.STONE, "spruce", "spruce", "dark", "greystone|cobble|lightstone", "lightstone|plaster|wood",
			"deepslate_tile deepslate_brick|deepslate_tile", DyeColor.LIGHT_BLUE, DyeColor.PURPLE, COLD, Touch.STANDING_STONES),
		row("volcanic", "volcan.*|wasteland.*|dead_forest|old_growth_dead_forest|spider_nest", Form.STONE, "dead/acacia", "hellbark/dark_oak", "black", "black|black|brimstone", "black|sulfur",
			"polished_blackstone_brick blackstone|cinnabar_brick cinnabar", DyeColor.ORANGE, DyeColor.BLACK, DRY, Touch.LAVA_FORGE),

		// ---- mild
		row("maple", "maple_woods|snowy_maple_woods|seasonal_forest|dappled_forest", Form.TIMBER, "maple/cherry", "dark_oak", "granite", "brick|granite", "plaster|ochre", "brick granite|dark_oak",
			DyeColor.ORANGE, DyeColor.RED, MILD, Touch.ORCHARD),
		row("darkwood", "dark_forest|elder_grove|old_growth_woodland|woodland", Form.TIMBER, "dark_oak", "dark_oak", "mossy", "mossystone|greystone", "plaster|ochre|trim", "mossy_cobblestone cobblestone|dark_oak spruce",
			DyeColor.GREEN, DyeColor.BROWN, ODD, Touch.STANDING_STONES),
		row("birch", "birch_forest|old_growth_birch_forest|bluebell_wood|aspen_glade", Form.TIMBER, "birch", "poplar", "chalk", "chalk|brick", "plaster|ochre|wood", "deepslate_tile|poplar spruce",
			DyeColor.BLUE, DyeColor.YELLOW, "potted_cornflower potted_dandelion potted_azure_bluet", Touch.BEEHIVES),
		row("chalk", "chalk_downs|poppy_meadows|pasture|field|forested_field|pumpkin_patch|orchard", Form.TIMBER, "oak", "oak", "pale", "chalk|cobble|brick", "plaster|rose|chalk", "straw|straw|brick granite",
			DyeColor.RED, DyeColor.WHITE, MILD, Touch.WINDMILL),
		row("flowers", "flower_forest|sunflower_plains", Form.TIMBER, "oak", "dark_oak", "grey", "brick|plaster", "ochre|rose|plaster", "brick granite|straw",
			DyeColor.YELLOW, DyeColor.PINK, MILD, Touch.BEEHIVES),

		// ---- warm and dry
		row("lavender", "lavender_fields?", Form.PLASTER, "oak", "oak", "pale", "sand|plaster", "plaster|rose", "brick granite|granite",
			DyeColor.PURPLE, DyeColor.WHITE, "potted_allium potted_blue_orchid potted_lily_of_the_valley", Touch.BEEHIVES),
		row("coast", "olive_grove|cypress_hills|stone_pine_hills|mediterranean_forest|scrubland|shrubland|beach|dune_beach", Form.PLASTER, "oak", "warped", "pale", "white|chalk|plaster", "plaster|white|ochre", "brick granite|brick",
			DyeColor.CYAN, DyeColor.WHITE, WARM, Touch.VINEYARD),
		row("steppe", "golden_steppe|prairie|dryland", Form.ROUND, "acacia", "acacia", "mud", "felt", "felt", "white_wool light_gray_wool|white_concrete white_wool",
			DyeColor.ORANGE, DyeColor.BLUE, DRY, Touch.BONFIRE),
		row("savanna", ".*savanna.*|dragon_blood_hills", Form.ROUND, "acacia", "dark_oak", "mud", "clay|mud|rust", "clay", "straw|straw",
			DyeColor.ORANGE, DyeColor.YELLOW, DRY, Touch.BONFIRE),
		row("canyon", ".*badlands|red_canyons", Form.PUEBLO, "acacia", "spruce", "mud", "rust|clay|mudbrick", "clay|rust", "mud_brick",
			DyeColor.ORANGE, DyeColor.WHITE, DRY, Touch.KILN),
		row("desert", "desert|painted_dunes|salt_flats|lush_desert", Form.COURTYARD, "palm/jungle", "palm/warped", "mud", "mud|sand|mudbrick", "mud|sand", "mud_brick",
			DyeColor.ORANGE, DyeColor.CYAN, DRY, Touch.BAZAAR),

		// ---- wet and hot
		row("marsh", ".*swamp|.*marsh|.*bog|bayou|wetland|floodplain|river", Form.STILT, "willow/mangrove", "mangrove/dark_oak", "mossy", "wood|trim", "wood|trim", "spruce dark_oak|straw",
			DyeColor.GREEN, DyeColor.BROWN, WET, Touch.FISH_RACKS),
		row("beach", "palm_beach|palm_grove|tropics|subtropics|hot_springs", Form.STILT, "palm/birch", "palm/oak", "chalk", "wood|mat", "wood|mat", "straw|straw",
			DyeColor.CYAN, DyeColor.WHITE, WARM, Touch.FISH_RACKS),
		row("jungle", ".*jungle|.*rainforest", Form.STILT, "mahogany/jungle", "mahogany/jungle", "mossy", "mat|wood", "mat|wood", "straw|jungle",
			DyeColor.LIME, DyeColor.ORANGE, WET, Touch.LOOKOUT),

		row("plains", ".*", Form.TIMBER, "oak", "dark_oak", "grey", "brick|greystone|cobble", "plaster|plaster|ochre", "brick granite|deepslate_tile deepslate_brick|straw",
			DyeColor.RED, DyeColor.YELLOW, MILD, Touch.WINDMILL));

	private static final Map<String, HouseStyle> MADE = new ConcurrentHashMap<>();
	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("biomesoplenty");

	private VillageStyles() {
	}

	/** Whether houses may use the blocks of Biomes O' Plenty. */
	static boolean plenty() {
		return INSTALLED && WorldSettings.active().biomesOPlenty != WorldSettings.PLENTY_OFF;
	}

	/** At the end of a style's name: its houses use the woods of Biomes O' Plenty before those that are always there. */
	private static final String GUEST = "+";
	/** How many houses are built from those woods in biomes of other origin: a touch, or many where nothing but its blocks was asked for. */
	private static final double GUESTS = 0.4, GUESTS_INSTEAD = 0.5;

	/** The style for one house of a village. */
	static String guest(String style, double dice) {
		return !plenty() || style.contains(GUEST) || dice >= (WorldSettings.active().biomesOPlenty == WorldSettings.PLENTY_BLOCKS ? GUESTS_INSTEAD : GUESTS) ? style : style + GUEST;
	}

	/** Names of all styles, for the pictures in tests. */
	static List<String> names() {
		return ROWS.stream().map(Row::name).toList();
	}

	/** The name of the style that a biome builds in, which is what a village remembers. */
	static String nameFor(Holder<Biome> biome) {
		boolean theirs = plenty() && biome.unwrapKey().filter(key -> key.identifier().getNamespace().equals("biomesoplenty")).isPresent();
		return styleOf(biome) + (theirs ? GUEST : "");
	}

	private static String styleOf(Holder<Biome> biome) {
		String path = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		Row row = ROWS.stream().filter(r -> r.biomes.matcher(path).matches()).findFirst().orElseThrow();
		if (!row.name.equals("plains") || path.equals("plains") || path.contains("forest")) {
			return row.name;
		}
		// A biome that nobody told us about.
		float temperature = biome.value().getBaseTemperature();
		return temperature < 0.1f ? "tundra" : temperature < 0.35f ? "izba" : temperature < 0.95f ? "plains" : biome.value().hasPrecipitation() ? "savanna" : "desert";
	}

	/** Behind a style's name: the wood and the color that someone chose instead of its own. */
	private static final String WOOD = "@", COLOR = "#";

	/** @param wood and color may be empty for what the style has itself */
	static String chosen(String style, String wood, String color) {
		return style + (wood.isEmpty() ? "" : WOOD + wood) + (color.isEmpty() ? "" : COLOR + color);
	}

	private static String after(String name, String mark) {
		int from = name.indexOf(mark);
		return from < 0 ? "" : name.substring(from + 1).split("[@#]")[0];
	}

	/** The name without anything that was chosen. */
	static String plain(String name) {
		return name.split("[+@#]")[0];
	}

	static HouseStyle get(String name) {
		boolean guest = plenty() && name.contains(GUEST);
		String plain = plain(name), wood = after(name, WOOD), color = after(name, COLOR);
		return MADE.computeIfAbsent(chosen(plain, wood, color) + guest, key -> {
			Row row = ROWS.stream().filter(r -> r.name.equals(plain)).findFirst().orElse(ROWS.getLast());
			return make(new Row(row.name, row.biomes, row.form, wood.isEmpty() || !HouseStyle.exists(wood + "_planks") ? row.wood : wood, row.trim, row.rock, row.lowers, row.uppers, row.roofs,
				DyeColor.byName(color, row.color), row.color2, row.pots, row.touch), guest);
		});
	}

	/** Without guests, the last of the woods between slashes, which the game always has. */
	private static String wood(String names, boolean guest) {
		return guest ? names : names.substring(names.lastIndexOf('/') + 1);
	}

	private static HouseStyle make(Row row, boolean guest) {
		Wood wood = Wood.of(wood(row.wood, guest)), trim = Wood.of(wood(row.trim, guest));
		Rock rock = HouseStyle.ROCKS.get(row.rock);
		List<Mix> lowers = walls(row.lowers, wood, trim), uppers = walls(row.uppers, wood, trim);
		List<Tiles> roofs = Arrays.stream(row.roofs.split("\\|")).map(r -> Tiles.of(firstThatExists(r.replace("straw", row.form == Form.TIMBER ? "birch oak" : "bamboo oak birch"), guest), trim, row.form.flat())).toList();
		Pitch pitch = switch (row.form) {
			case TURF -> Pitch.TURF;
			case STONE, TIMBER, LOG -> Pitch.STEEP;
			case PLASTER -> Pitch.SHALLOW;
			case JAPAN, CHINA -> Pitch.SWEPT;
			default -> Pitch.NORMAL;
		};
		Mix paving = Mix.of(switch (row.form) {
			case COURTYARD, PUEBLO -> "mud_bricks 40 packed_mud 40 coarse_dirt 20";
			case ROUND, STILT -> "dirt_path 80 coarse_dirt 20";
			case JAPAN -> "gravel 55 stone_bricks 25 andesite 20";
			case CHINA -> "stone_bricks 50 andesite 30 polished_andesite 20";
			case PLASTER -> "andesite 25 polished_diorite 20 gravel 30 dirt_path 25";
			case ICE, TURF -> "gravel 60 coarse_dirt 25 cobblestone 15";
			case STONE, CHALET -> "gravel 35 cobblestone 25 stone_bricks 15 dirt_path 25";
			default -> "gravel 25 stone_bricks 15 dirt_path 60";
		});
		Block post = row.form == Form.PLASTER ? HouseStyle.block("polished_diorite") : row.form.flat() ? HouseStyle.block("mud_bricks")
			: row.form == Form.TIMBER ? trim.log() : trim.stripped();
		return new HouseStyle(row.name, row.form, pitch, row.form == Form.CHALET || row.form.eastern() || row.form == Form.STILT ? 2 : 1, rock.foot(), lowers.getFirst(), uppers.getFirst(),
			post, row.form == Form.TIMBER || row.form == Form.PLASTER ? trim.stripped() : trim.log(), roofs.getFirst(), wood, trim, rock.chimney(), HouseStyle.block(rock.cut() + "_wall"),
			HouseStyle.block(rock.cut() + "_stairs"), HouseStyle.block(rock.cut() + "_slab"), HouseStyle.block("glass_pane"), row.color, row.color2,
			Arrays.stream(row.pots.split(" ")).map(HouseStyle::block).toArray(Block[]::new), row.form == Form.TIMBER || row.form.eastern(), paving, row.touch, lowers, uppers, roofs);
	}

	private static List<Mix> walls(String names, Wood wood, Wood trim) {
		return Arrays.stream(names.split("\\|")).map(name -> HouseStyle.wall(name, wood, trim)).toList();
	}

	/** Every kind in a list of roof tiles may name a wood of another mod before one that is always there. */
	private static String firstThatExists(String kinds, boolean guest) {
		StringBuilder found = new StringBuilder();
		for (String kind : kinds.split(" ")) {
			found.append(Arrays.stream(wood(kind, guest).split("/")).filter(k -> k.equals("turf") || HouseStyle.exists(k + "_stairs")).findFirst().orElseThrow()).append(' ');
		}
		return found.toString();
	}
}
