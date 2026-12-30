package net.livingseasons.worldgen.villages;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.livingseasons.people.Step;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.livingseasons.worldgen.villages.Buildings.Design;
import net.livingseasons.worldgen.villages.Buildings.Kind;
import net.livingseasons.worldgen.villages.Homes.Trade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A building that a builder can put up, as chosen in the builder's book. It is drawn by the same hand as the villages themselves.
 *
 * @param trade   what someone does for a living there, or "none"
 * @param style   the style of the houses, from {@link #styles()}
 * @param wood    a wood instead of that of the style, or empty
 * @param color   a color instead of that of the style, or empty
 * @param variant which of the designs
 */
public record Blueprint(Model model, String trade, String style, String wood, String color, int variant) {
	/** How many designs there are of everything, for each style. */
	public static final int VARIANTS = 24;
	public static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped");
	/** Trades that a home can have a room for. */
	public static final List<String> TRADES = Arrays.stream(Trade.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).toList();

	/** What there is in the book. */
	public enum Model implements StringRepresentable {
		SMALL_HOME(Kind.SMALL, Group.HOME, 0, Step.CAMP, Items.OAK_DOOR), HOME(Kind.HOME, Group.HOME, 1, Step.HAMLET, Items.SPRUCE_DOOR), LARGE_HOME(Kind.LARGE, Group.HOME, 2, Step.VILLAGE, Items.DARK_OAK_DOOR),
		STOREHOUSE(Kind.STORE, Group.WORK, 0, Step.CAMP, Items.CHEST), FIELD(Kind.FIELD, Group.WORK, 0, Step.CAMP, Items.WHEAT), PEN(Kind.PEN, Group.WORK, 0, Step.CAMP, Items.OAK_FENCE),
		BARN(Kind.BARN, Group.WORK, 1, Step.HAMLET, Items.HAY_BLOCK), MINE(Kind.MINE, Group.WORK, 1, Step.VILLAGE, Items.IRON_PICKAXE), SMITHY(Kind.SMITHY, Group.WORK, 1, Step.VILLAGE, Items.ANVIL),
		WELL(Kind.WELL, Group.PLACE, 0, Step.CAMP, Items.WATER_BUCKET), LAMP(Kind.LAMP, Group.PLACE, 0, Step.CAMP, Items.LANTERN), STALL(Kind.STALL, Group.PLACE, 0, Step.HAMLET, Items.EMERALD),
		TOWER(Kind.TOWER, Group.PLACE, 1, Step.HAMLET, Items.SPYGLASS), LANDMARK(Kind.TOUCH, Group.PLACE, 1, Step.VILLAGE, Items.CAMPFIRE), CHAPEL(Kind.CHAPEL, Group.PLACE, 2, Step.VILLAGE, Items.BELL),
		HALL(Kind.HALL, Group.PLACE, 2, Step.TOWN, Items.GOLDEN_HELMET), SCHOOL(Kind.SCHOOL, Group.WORK, 1, Step.HAMLET, Items.BOOK),
		ROOST(Kind.ROOST, Group.WORK, 1, Step.TOWN, Items.BRUSH);

		public static final Codec<Model> CODEC = StringRepresentable.fromEnum(Model::values);
		final Kind kind;
		public final Group group;
		/** How good a builder has to be, from 0 for an apprentice to 3 for a master. */
		public final int rank;
		/** How large a village has to be for it. */
		public final Step from;
		public final Item icon;

		Model(Kind kind, Group group, int rank, Step from, Item icon) {
			this.kind = kind;
			this.group = group;
			this.rank = rank;
			this.from = from;
			this.icon = icon;
		}

		public boolean isHome() {
			return group == Group.HOME;
		}

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}

		public String key() {
			return "livingseasons.build." + getSerializedName();
		}

		static @Nullable Model of(Kind kind) {
			return Arrays.stream(values()).filter(m -> m.kind == kind).findFirst().orElse(null);
		}
	}

	public enum Group {
		HOME, WORK, PLACE
	}

	/** What a building is made of, as builders count it. Earth, plants, snow and water come from the place itself. */
	public enum Stuff {
		/** Counted in planks, four to a log. */
		WOOD(Items.OAK_LOG), STONE(Items.COBBLESTONE), GLASS(Items.GLASS), WOOL(net.minecraft.world.level.block.Blocks.WOOL.white().asItem()), IRON(Items.IRON_INGOT);

		public final Item icon;

		Stuff(Item icon) {
			this.icon = icon;
		}

		public String key() {
			return "livingseasons.stuff." + name().toLowerCase(Locale.ROOT);
		}
	}

	/** A block in its place, as drawn. */
	public record Part(BlockPos pos, BlockState state) {
	}

	/**
	 * Everything that is to be known of a building before it stands.
	 *
	 * @param parts in the order in which they are put up
	 * @param feet  columns that stand on the ground
	 * @param piles columns that a post goes down in
	 * @param costs for each part what it and all before it take
	 * @param front where someone stands before its door
	 */
	public record Drawing(List<Part> parts, List<BlockPos> feet, Map<BlockPos, BlockState> piles, float[][] costs, int[] bounds, BlockPos front, HousePlan plan) {
		/** How much of something is needed for the first so many parts. */
		public int cost(Stuff stuff, int parts, float times) {
			return parts <= 0 ? 0 : (int) Math.ceil(costs[Math.min(parts, costs.length) - 1][stuff.ordinal()] * times - 0.001f);
		}

		public int cost(Stuff stuff, float times) {
			return cost(stuff, costs.length, times);
		}
	}

	public static final Codec<Blueprint> CODEC = RecordCodecBuilder.create(i -> i.group(
		Model.CODEC.fieldOf("model").forGetter(Blueprint::model),
		Codec.STRING.optionalFieldOf("trade", "none").forGetter(Blueprint::trade),
		Codec.STRING.fieldOf("style").forGetter(Blueprint::style),
		Codec.STRING.optionalFieldOf("wood", "").forGetter(Blueprint::wood),
		Codec.STRING.optionalFieldOf("color", "").forGetter(Blueprint::color),
		Codec.INT.optionalFieldOf("variant", 0).forGetter(Blueprint::variant)
	).apply(i, Blueprint::new));
	public static final StreamCodec<ByteBuf, Blueprint> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT.map(n -> Model.values()[Math.floorMod(n, Model.values().length)], Model::ordinal), Blueprint::model,
		ByteBufCodecs.stringUtf8(40), Blueprint::trade, ByteBufCodecs.stringUtf8(40), Blueprint::style, ByteBufCodecs.stringUtf8(40), Blueprint::wood, ByteBufCodecs.stringUtf8(40), Blueprint::color,
		ByteBufCodecs.VAR_INT, Blueprint::variant, Blueprint::new);

	private static final Map<Blueprint, Drawing> DRAWN = new LinkedHashMap<>(32, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Blueprint, Drawing> eldest) {
			return size() > 48;
		}
	};

	/** Whether it is something that the book has, however it came here. */
	public boolean isValid() {
		return styles().contains(VillageStyles.plain(style)) && style.length() <= VillageStyles.plain(style).length() + 1 && TRADES.contains(trade) && (model.isHome() || trade.equals("none"))
			&& (wood.isEmpty() || WOODS.contains(wood)) && (color.isEmpty() || DyeColor.byName(color, null) != null) && variant >= 0 && variant < VARIANTS;
	}

	/** Names of all styles. */
	public static List<String> styles() {
		return VillageStyles.names();
	}

	public static String plain(String style) {
		return VillageStyles.plain(style);
	}

	private Design design() {
		Trade own = model == Model.HALL ? Trade.MAPS : model == Model.CHAPEL ? Trade.CLERIC : model == Model.SCHOOL ? Trade.LIBRARIAN : Trade.valueOf(trade.toUpperCase(Locale.ROOT));
		return new Design(model.kind, own, VillageStyles.chosen(style, wood, color), variant * 7919L + 17);
	}

	/** Buildings begin one step above the ground, and what belongs to the ground in it. */
	private int raised() {
		return model == Model.MINE || model == Model.SMITHY || model == Model.ROOST ? 1 : VillageLayout.raised(model.kind);
	}

	public Drawing drawing() {
		synchronized (DRAWN) {
			return DRAWN.computeIfAbsent(this, Blueprint::draw);
		}
	}

	private Drawing draw() {
		HousePlan plan = Buildings.get(design());
		List<Part> parts = new ArrayList<>();
		plan.blocks().forEach((pos, state) -> parts.add(new Part(pos, state)));
		if (model == Model.STALL) {
			// The stalls that a village has from the start are only to look at. One that builders put up is a place to work.
			parts.add(new Part(new BlockPos(3, 1, 2), net.livingseasons.work.Work.POST.defaultBlockState().setValue(net.livingseasons.work.WorkPostBlock.FACING, Direction.NORTH).setValue(net.livingseasons.work.WorkPostBlock.JOB, net.livingseasons.work.Job.TRADER)));
		}
		// From the ground up. What hangs or stands on something comes once the walls are there, and water last.
		parts.sort(Comparator.comparingInt((Part p) -> !p.state.getFluidState().isEmpty() ? 2 : p.state.isAir() || p.state.isSolidRender() || p.state.is(BlockTags.STAIRS) || p.state.is(BlockTags.SLABS) || p.state.is(BlockTags.WALLS) ? 0 : 1)
			.thenComparingInt(p -> Math.floorDiv(p.pos.getY(), 3)).thenComparingInt(p -> side(p.pos, plan.bounds())).thenComparingInt(p -> p.pos.getY()).thenComparingInt(p -> p.pos.getZ())
			.thenComparingInt(p -> (p.pos.getZ() & 1) == 0 ? p.pos.getX() : -p.pos.getX()));
		float[][] costs = new float[parts.size()][];
		float[] sum = new float[Stuff.values().length];
		for (int i = 0; i < costs.length; i++) {
			Price price = PRICES.computeIfAbsent(parts.get(i).state.getBlock(), Blueprint::price);
			if (price.stuff != null) {
				sum[price.stuff.ordinal()] += price.much;
			}
			costs[i] = sum.clone();
		}
		int[] b = plan.bounds();
		List<BlockPos> feet = plan.feet.stream().sorted(Comparator.comparingInt((BlockPos p) -> p.getZ()).thenComparingInt(BlockPos::getX)).toList();
		return new Drawing(List.copyOf(parts), feet, Map.copyOf(plan.piles), costs, b, new BlockPos((b[0] + b[3]) / 2, 0, b[2] - 1), plan);
	}

	/** Builders go around the house once for every three blocks of height: which eighth of the way something is on. */
	private static int side(BlockPos pos, int[] b) {
		double turn = Math.atan2(pos.getZ() - (b[2] + b[5]) / 2.0, pos.getX() - (b[0] + b[3]) / 2.0) / Math.PI;
		return Math.clamp((int) Math.floor((turn + 1) * 4), 0, 7);
	}

	// ---------------------------------------------------------------- what it takes

	/** What a block takes, or null if it costs nothing. */
	public record Price(@Nullable Stuff stuff, float much) {
	}

	private static final Map<Block, Price> PRICES = new java.util.concurrent.ConcurrentHashMap<>();

	public static Price priceOf(Block block) {
		return PRICES.computeIfAbsent(block, Blueprint::price);
	}

	private static Price price(Block block) {
		BlockState state = block.defaultBlockState();
		String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
		float part = state.is(BlockTags.SLABS) || state.is(BlockTags.WALLS) || state.is(BlockTags.BUTTONS) || state.is(BlockTags.PRESSURE_PLATES) ? 0.5f : 1;
		if (state.isAir() || !state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWER_POTS)) {
			return new Price(null, 0);
		}
		if (name.contains("glass")) {
			return new Price(Stuff.GLASS, name.endsWith("pane") ? 0.4f : 1);
		}
		if (state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS) || state.is(BlockTags.BEDS) || state.is(BlockTags.BANNERS)) {
			return new Price(Stuff.WOOL, state.is(BlockTags.WOOL_CARPETS) ? 0.5f : state.is(BlockTags.BEDS) ? 1.5f : 1);
		}
		if (name.contains("lantern") || name.contains("chain") || name.contains("iron") || name.contains("anvil") || name.contains("cauldron") || name.contains("bell") || name.equals("blast_furnace") || name.equals("hopper")
			|| name.equals("stonecutter") || name.equals("grindstone") || name.equals("brewing_stand")) {
			return new Price(Stuff.IRON, name.contains("lantern") || name.contains("chain") || name.contains("bars") ? 0.25f : 3);
		}
		if (state.is(BlockTags.LOGS) || name.contains("chest") || name.contains("barrel") || name.contains("bookshelf")) {
			return new Price(Stuff.WOOD, 4);
		}
		if (state.is(BlockTags.MINEABLE_WITH_AXE) && !state.is(BlockTags.CROPS) && !state.canBeReplaced()) {
			return new Price(Stuff.WOOD, part * (state.is(BlockTags.PLANKS) || state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS) ? 1 : 1.5f));
		}
		return state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !name.contains("ice") ? new Price(Stuff.STONE, part) : new Price(null, 0);
	}

	// ---------------------------------------------------------------- where it stands

	/** A building in its place. */
	public record Spot(Blueprint print, BlockPos origin, Rotation rotation) {
		public static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
			Blueprint.CODEC.fieldOf("print").forGetter(Spot::print),
			BlockPos.CODEC.fieldOf("origin").forGetter(Spot::origin),
			Rotation.CODEC.fieldOf("rotation").forGetter(Spot::rotation)
		).apply(i, Spot::new));

		public BlockPos turned(BlockPos pos) {
			return origin.offset(HousePlan.turn(pos, rotation, false));
		}

		public BlockState turned(BlockState state) {
			return state.rotate(rotation);
		}

		/** Where someone stands before its door. */
		public BlockPos front() {
			return turned(print.drawing().front);
		}

		/** Away from the door, out of the house. */
		public Direction out() {
			return rotation.rotate(Direction.NORTH);
		}

		public BoundingBox box() {
			int[] b = print.drawing().bounds;
			return BoundingBox.fromCorners(turned(new BlockPos(b[0], b[1], b[2])), turned(new BlockPos(b[3], b[4], b[5])));
		}

		/** The ground in the middle of the shaft, for a mine. */
		public BlockPos shaft() {
			return turned(new BlockPos(5, -1, 5));
		}

		/** Clears a column over the ground and fills the hole under it. */
		public void ground(ServerLevel level, BlockPos foot) {
			Drawing drawing = print.drawing();
			BlockPos at = turned(foot);
			BlockPos.MutableBlockPos p = at.mutable();
			for (int y = 0; y <= drawing.bounds[4] + 1; y++, p.move(Direction.UP)) {
				if (!level.getBlockState(p).isAir() && isLand(level, p)) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
			int drawn = 0;
			while (!drawing.plan.open(foot.getX(), foot.getY() - drawn - 1, foot.getZ())) {
				drawn++;
			}
			BlockState base = print.raised() == 1 ? VillageStyles.get(VillageStyles.chosen(print.style, print.wood, print.color)).foot().at(drawing.plan.patch(foot.getX(), -1, foot.getZ(), 1)) : Blocks.DIRT.defaultBlockState();
			p.set(at).move(Direction.DOWN, 1 + drawn);
			while (p.getY() > origin.getY() - 12 && !level.getBlockState(p).isFaceSturdy(level, p, Direction.UP)) {
				level.setBlock(p, base, Block.UPDATE_ALL);
				p.move(Direction.DOWN);
			}
		}

		/** The posts that carry it, down to the ground. */
		public void posts(ServerLevel level) {
			print.drawing().piles.forEach((pile, state) -> {
				BlockPos.MutableBlockPos p = turned(pile).mutable();
				for (int i = 0; i < 16; i++) {
					p.move(Direction.DOWN);
					if (level.getBlockState(p).isSolidRender()) {
						break;
					}
					level.setBlock(p, turned(state), Block.UPDATE_ALL);
				}
			});
		}

		/** Puts up one block. */
		public void put(ServerLevel level, Part part) {
			BlockPos at = turned(part.pos);
			BlockState state = turned(part.state), there = level.getBlockState(at);
			if (there == state || state.isAir() && (there.isAir() || !isLand(level, at))) {
				return;
			}
			level.setBlock(at, state, state.isAir() || state.isSolidRender() || !state.getFluidState().isEmpty() ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}

		/** Everything that is still missing or was broken since, and then all of it settles. */
		public void complete(ServerLevel level) {
			Drawing drawing = print.drawing();
			posts(level);
			for (Part part : drawing.parts) {
				if (!part.state.isAir()) {
					BlockState there = level.getBlockState(turned(part.pos));
					// Doors may have been opened and lamps lit by now.
					if (there.getBlock() != part.state.getBlock()) {
						put(level, part);
					}
				}
			}
			for (Part part : drawing.parts) {
				BlockPos at = turned(part.pos);
				if (!part.state.isAir() && !part.state.isSolidRender() && part.state.getFluidState().isEmpty()) {
					level.setBlock(at, Block.updateFromNeighbourShapes(level.getBlockState(at), level, at), Block.UPDATE_CLIENTS);
				}
			}
		}

		/** Takes everything down again that was put up so far. */
		public void remove(ServerLevel level, int parts) {
			List<Part> all = print.drawing().parts;
			for (int i = Math.min(parts, all.size()) - 1; i >= 0; i--) {
				BlockPos at = turned(all.get(i).pos);
				if (!all.get(i).state.isAir() && level.getBlockState(at).getBlock() == all.get(i).state.getBlock()) {
					level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
			for (BlockPos foot : print.drawing().feet) {
				BlockPos below = turned(foot).below();
				if (print.raised() == 0 && level.getBlockState(below).isAir()) {
					level.setBlock(below, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
		}
	}

	/** Where this building goes for someone who points at a place and looks this way. Its door looks at them. */
	public Spot spot(ServerLevel level, BlockPos front, Direction ahead) {
		Rotation rotation = VillageBuilder.rotation(ahead);
		BlockPos door = HousePlan.turn(drawing().front, rotation, false);
		return new Spot(this, new BlockPos(front.getX() - door.getX(), VillageBuilder.ground(level, front.getX(), front.getZ()) + raised(), front.getZ() - door.getZ()), rotation);
	}

	/** What the land has by itself, and what may go for a building. */
	public static boolean isLand(ServerLevel level, BlockPos at) {
		BlockState there = level.getBlockState(at);
		return level.getBlockEntity(at) == null && (there.isAir() || there.canBeReplaced() || there.is(BlockTags.LEAVES) || there.is(BlockTags.LOGS) || there.is(BlockTags.DIRT) || there.is(BlockTags.GRASS_BLOCKS)
			|| there.is(BlockTags.FLOWERS) || WorldgenBlocks.isNatural(there) || there.is(Blocks.DIRT_PATH) || there.is(Blocks.SCAFFOLDING));
	}

	/** @return why it can't stand there, or null if it can */
	public static @Nullable String refuse(ServerLevel level, Spot spot, int uneven) {
		Drawing drawing = spot.print.drawing();
		Set<BlockPos> logs = new java.util.HashSet<>();
		for (Part part : drawing.parts) {
			BlockPos at = spot.turned(part.pos);
			if (!level.isLoaded(at)) {
				return "far";
			}
			if (!isLand(level, at)) {
				return "in_the_way";
			}
			if (level.getBlockState(at).is(BlockTags.LOGS)) {
				logs.add(at);
			}
		}
		// Trees may go. Logs that someone has built with may not.
		Set<BlockPos> trees = new java.util.HashSet<>();
		int built = 0;
		for (BlockPos at : logs) {
			if (trees.contains(at)) {
				continue;
			}
			long[] tree = Towns.inHouse(level, at) ? new long[0] : TreeFelling.find(level, at, 600).logs();
			for (long log : tree) {
				trees.add(BlockPos.of(log));
			}
			if (tree.length == 0 && ++built > 3) {
				return "in_the_way";
			}
		}
		int floor = spot.origin.getY() - spot.print.raised();
		List<BlockPos> stands = new ArrayList<>(drawing.feet);
		stands.addAll(drawing.piles.keySet());
		for (BlockPos foot : stands) {
			BlockPos at = spot.turned(foot);
			if (!level.isLoaded(at)) {
				return "far";
			}
			int ground = VillageBuilder.ground(level, at.getX(), at.getZ());
			if (!level.getFluidState(new BlockPos(at.getX(), ground, at.getZ())).isEmpty()) {
				return "water";
			}
			if (Math.abs(ground - floor) > uneven) {
				return "uneven";
			}
		}
		return null;
	}

	/** The style that a village builds in: that of its houses, or of the land around it. */
	public static String style(ServerLevel level, Town town) {
		String style = Towns.style(level, town);
		return style != null ? style : VillageStyles.nameFor(level.getBiome(town.center()));
	}

	/** The people who live in houses like these. */
	public static net.livingseasons.people.Folk folk(String style) {
		return VillagePieces.folk(style);
	}

	/** An empty table of what is needed. */
	public static Map<Stuff, Integer> nothing() {
		return new EnumMap<>(Stuff.class);
	}
}
