package net.livingseasons.work;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.Growth;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.people.Step;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.work.BuildPayloads.Aim;
import net.livingseasons.work.BuildPayloads.Aimed;
import net.livingseasons.work.BuildPayloads.PlansAsk;
import net.livingseasons.work.BuildPayloads.PlansPage;
import net.livingseasons.work.BuildPayloads.SiteAsk;
import net.livingseasons.work.BuildPayloads.SitePage;
import net.livingseasons.work.Works.Post;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.Blueprint.Model;
import net.livingseasons.worldgen.villages.Blueprint.Part;
import net.livingseasons.worldgen.villages.Blueprint.Spot;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Building in a home village: which designs a player may choose, where they may stand, what they take, and what happens when one is finished. */
public final class Builds {
	/** The styles of all villages that a player has been to. */
	private static final AttachmentType<List<String>> STYLES = AttachmentRegistry.<List<String>>create(LivingSeasons.id("village_styles"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());

	private static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("builders_book"));
	public static final Item BOOK = Registry.register(BuiltInRegistries.ITEM, KEY, new Book(new Item.Properties().setId(KEY).stacksTo(1).rarity(Rarity.UNCOMMON)));

	/** What a client does with the book in hand. Set there. */
	public static java.util.function.Consumer<Player> onUse = player -> {
	};

	private static final Set<Item> STONES = Set.of(Items.COBBLESTONE, Items.STONE, Items.COBBLED_DEEPSLATE, Items.DEEPSLATE, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.CALCITE, Items.BASALT,
		Items.BLACKSTONE, Items.SANDSTONE, Items.RED_SANDSTONE, Items.STONE_BRICKS, Items.BRICKS, Items.MUD_BRICKS, Items.TERRACOTTA, Items.MOSSY_COBBLESTONE, Items.SMOOTH_STONE);

	/** What builders do themselves when it is missing. */
	record Help(Stuff stuff, Job job) {
	}

	static final List<Help> HELP = List.of(new Help(Stuff.WOOD, Job.WOODCUTTER), new Help(Stuff.WOOL, Job.HERDER));

	private Builds() {
	}

	private static final class Book extends Item {
		Book(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (level.isClientSide()) {
				onUse.accept(player);
			}
			return InteractionResult.SUCCESS;
		}
	}

	static void init() {
		Plot.init();
		Walls.init();
		PayloadTypeRegistry.clientboundPlay().register(PlansPage.TYPE, PlansPage.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Aimed.TYPE, Aimed.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SitePage.TYPE, SitePage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PlansAsk.TYPE, PlansAsk.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Aim.TYPE, Aim.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SiteAsk.TYPE, SiteAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PlansAsk.TYPE, (payload, context) -> open(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(Aim.TYPE, (payload, context) -> aim(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(SiteAsk.TYPE, (payload, context) -> asked(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 60 == 43) {
				server.getPlayerList().getPlayers().forEach(Builds::learn);
			}
		});
	}

	// --- Materials ---

	/** How much something counts for, or 0. */
	static int worth(ItemStack stack, Stuff stuff) {
		return switch (stuff) {
			case WOOD -> stack.is(ItemTags.LOGS) ? 4 : stack.is(ItemTags.PLANKS) ? 1 : 0;
			case STONE -> STONES.contains(stack.getItem()) ? 1 : 0;
			// Sand is melted at the building site, if there is no glass.
			case GLASS -> stack.is(Items.GLASS) || stack.is(ItemTags.SAND) ? 1 : 0;
			case WOOL -> stack.is(ItemTags.WOOL) ? 1 : 0;
			case IRON -> stack.is(Items.IRON_INGOT) || stack.is(Items.COPPER_INGOT) ? 1 : 0;
		};
	}

	static int count(Store store, Stuff stuff) {
		return stuff == Stuff.WOOD ? store.count(s -> s.is(ItemTags.LOGS)) * 4 + store.count(s -> s.is(ItemTags.PLANKS)) : store.count(s -> worth(s, stuff) > 0);
	}

	/** Takes about so much from the storehouse. @return how much it was worth */
	static int take(Store store, Stuff stuff, int much) {
		int got = 0;
		while (got < much) {
			int left = much - got;
			ItemStack stack = stuff == Stuff.WOOD ? store.take(s -> s.is(ItemTags.LOGS), Math.min(64, (left + 3) / 4)) : stuff == Stuff.GLASS ? store.take(s -> s.is(Items.GLASS), Math.min(64, left)) : ItemStack.EMPTY;
			if (stack.isEmpty()) {
				stack = store.take(s -> worth(s, stuff) > 0, Math.min(64, left));
			}
			if (stack.isEmpty()) {
				break;
			}
			got += worth(stack, stuff) * stack.getCount();
		}
		return got;
	}

	/** What the building sites of a village wait for: more than has been brought and lies in the storehouse. */
	private static final Map<String, Missing> MISSING = new HashMap<>();

	private record Missing(long when, int[] much) {
	}

	static void clear() {
		MISSING.clear();
		Walls.clear();
	}

	private static int[] missing(ServerLevel level, String town) {
		Missing known = MISSING.get(town);
		if (known != null && Math.abs(level.getGameTime() - known.when) < 60) {
			return known.much;
		}
		int[] much = new int[Stuff.values().length];
		List<Plot> plots = Plot.of(level.getServer(), town);
		Rampart wall = Rampart.of(level.getServer(), town);
		if (!plots.isEmpty() || wall != null && wall.ring != null) {
			Store store = Store.of(level.getServer(), level, town);
			for (Stuff stuff : Stuff.values()) {
				much[stuff.ordinal()] = Math.max(0, plots.stream().mapToInt(p -> p.lacks(stuff)).sum() + (wall == null ? 0 : Walls.lacks(wall, stuff)) - (store == null ? 0 : count(store, stuff)));
			}
		}
		MISSING.put(town, new Missing(level.getGameTime(), much));
		return much;
	}

	/** Whether the builders wait for something like this. */
	static boolean isMissing(ServerLevel level, String town, Item item) {
		int[] much = missing(level, town);
		for (Stuff stuff : Stuff.values()) {
			if (much[stuff.ordinal()] > 0 && worth(new ItemStack(item), stuff) > 0) {
				return true;
			}
		}
		return false;
	}

	static boolean isMissing(ServerLevel level, String town, Stuff stuff) {
		return missing(level, town)[stuff.ordinal()] > 0;
	}

	/** What the builders wait for, in words, or null if there is enough. */
	static @Nullable Component waits(ServerLevel level, String town) {
		int[] much = missing(level, town);
		List<Component> out = new ArrayList<>();
		for (Stuff stuff : Stuff.values()) {
			int n = stuff == Stuff.WOOD ? (much[stuff.ordinal()] + 3) / 4 : much[stuff.ordinal()];
			if (n > 0) {
				out.add(Component.translatable(stuff.key() + ".count", n));
			}
		}
		return out.isEmpty() ? null : ComponentUtils.formatList(out, Component.literal(", "));
	}

	/** Places where builders work, as if each had a post. */
	static List<Post> posts(ServerLevel level, String town) {
		List<Post> posts = new ArrayList<>(Plot.of(level.getServer(), town).stream().map(p -> new Post(p.chest(), Job.BUILDER, 16, true)).toList());
		BlockPos wall = Walls.site(level, town);
		if (wall != null) {
			posts.add(new Post(wall, Job.BUILDER, 16, true));
		}
		return posts;
	}

	// --- Choosing ---

	/** Players remember how the houses look in every village they come to. */
	private static void learn(ServerPlayer player) {
		Town town = player.isAlive() ? Towns.at(player.level(), player.blockPosition()) : null;
		if (town == null) {
			return;
		}
		String style = Towns.style(player.level(), town);
		if (style == null) {
			return;
		}
		String plain = Blueprint.plain(style);
		List<String> known = player.getAttachedOrElse(STYLES, List.of());
		if (!known.contains(plain)) {
			List<String> all = new ArrayList<>(known);
			all.add(plain);
			player.setAttached(STYLES, List.copyOf(all));
			Deeds.max(player, "max/styles", all.size());
		}
	}

	/** That of the best builder in a village, or -1. */
	static int rank(ServerLevel level, String town) {
		return Work.workers(level, town).stream().map(v -> v.getAttachedOrThrow(Work.WORKER)).filter(w -> w.job() == Job.BUILDER).mapToInt(w -> w.rank(Job.BUILDER).ordinal()).max().orElse(-1);
	}

	private static void tell(ServerPlayer player, String why) {
		player.sendSystemMessage(Component.translatable("livingseasons.build.refuse." + why).withStyle(ChatFormatting.RED), true);
	}

	static void open(ServerPlayer player) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		Town town = lives == null || !player.isAlive() ? null : Towns.get(player.level().getServer(), lives.town());
		if (town == null || town.dimension() != player.level().dimension()) {
			tell(player, "no_home");
			return;
		}
		if (!player.getInventory().contains(s -> s.is(BOOK))) {
			Work.give(player, new ItemStack(BOOK));
		}
		Work.send(player, new PlansPage(town.name(), Step.of(player.level(), town), rank(player.level(), town.id()), Blueprint.style(player.level(), town), player.getAttachedOrElse(STYLES, List.of()),
			VillagerConfig.INSTANCE.buildingCost, player.isCreative()));
	}

	private static @Nullable String refuse(ServerPlayer player, @Nullable Town town, Spot spot) {
		ServerLevel level = player.level();
		if (town == null || town.dimension() != level.dimension()) {
			return "no_home";
		}
		MinecraftServer server = level.getServer();
		Growth growth = Growth.of(server, town.id());
		Model model = spot.print().model();
		if (growth == null) {
			return "no_home";
		}
		if (!player.isCreative()) {
			String own = Blueprint.plain(Blueprint.style(level, town)), style = Blueprint.plain(spot.print().style());
			int rank = rank(level, town.id());
			if (rank < 0) {
				return "no_builder";
			}
			if (rank < model.rank) {
				return "rank";
			}
			if (growth.step().compareTo(model.from) < 0) {
				return "step";
			}
			if (!style.equals(own) && !player.getAttachedOrElse(STYLES, List.of()).contains(style)) {
				return "style";
			}
		}
		List<Plot> plots = Plot.of(server, town.id());
		if (plots.size() >= VillagerConfig.INSTANCE.mostSites) {
			return "sites";
		}
		if (model.isHome() && Towns.homes(level, town) + plots.stream().filter(p -> p.spot().print().model().isHome()).count() >= VillagerConfig.INSTANCE.mostHomes) {
			return "homes";
		}
		BoundingBox box = spot.box(), border = growth.border();
		if (box.minX() < border.minX() || box.maxX() > border.maxX() || box.minZ() < border.minZ() || box.maxZ() > border.maxZ()) {
			return "outside";
		}
		if (growth.built().stream().anyMatch(b -> b.box().intersects(box)) || plots.stream().anyMatch(p -> p.box().inflatedBy(1).intersects(box)) || Towns.buildings(level, town).stream().anyMatch(b -> b.intersects(box))) {
			return "in_the_way";
		}
		if (model == Model.MINE) {
			Mine mine = new Mine(spot.shaft(), spot.rotation(), List.of());
			String why = Works.of(server, town.id()).mines().stream().anyMatch(mine::isNear) ? "other_mine" : mine.refuse(level);
			if (why != null) {
				return why;
			}
		}
		return Blueprint.refuse(level, spot, VillagerConfig.INSTANCE.buildingUneven);
	}

	private static void aim(ServerPlayer player, Aim aim) {
		if (!player.isAlive() || player.isSpectator() || !aim.print().isValid() || !aim.at().closerThan(player.blockPosition(), 80) || !player.level().isLoaded(aim.at()) || aim.ahead().getAxis().isVertical()) {
			return;
		}
		ServerLevel level = player.level();
		HomeVillages.Residence lives = HomeVillages.of(player);
		Town town = lives == null ? null : Towns.get(level.getServer(), lives.town());
		Spot spot = aim.print().spot(level, aim.at(), aim.ahead());
		String why = refuse(player, town, spot);
		boolean begun = aim.build() && why == null && player.isHolding(BOOK);
		if (begun) {
			begin(player, town, spot);
		}
		Work.send(player, new Aimed(spot, why == null ? "" : why, begun));
	}

	private static void begin(ServerPlayer player, Town town, Spot spot) {
		ServerLevel level = player.level();
		// Beside the way to the door.
		Direction out = spot.out(), side = out.getClockWise();
		BlockPos chest = null;
		for (int[] at : new int[][] {{2, 2}, {2, -2}, {2, 1}, {2, -1}, {1, 2}, {1, -2}, {3, 0}, {2, 0}, {1, 0}, {0, 0}}) {
			BlockPos p = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spot.front().relative(out, at[0]).relative(side, at[1]));
			if (level.getBlockState(p).canBeReplaced() && level.getFluidState(p).isEmpty() && !spot.box().isInside(p) && Math.abs(p.getY() - spot.origin().getY()) <= 5 && Plot.at(level.getServer(), p) == null) {
				chest = p;
				break;
			}
		}
		if (chest == null) {
			tell(player, "in_the_way");
			return;
		}
		level.setBlock(chest, Work.CHEST.defaultBlockState().setValue(BuildersChestBlock.FACING, out), Block.UPDATE_ALL);
		Plot.begin(town.id(), chest, spot).save(level.getServer());
		MISSING.remove(town.id());
		level.playSound(null, chest, SoundEvents.VILLAGER_WORK_MASON, SoundSource.BLOCKS, 2, 0.8f);
		player.sendSystemMessage(Component.translatable("livingseasons.build.begun", Component.translatable(spot.print().model().key())).withStyle(ChatFormatting.GOLD));
		Deeds.event(player, "build", "begin", 1);
		if (!Blueprint.plain(spot.print().style()).equals(Blueprint.plain(Blueprint.style(level, town)))) {
			Deeds.event(player, "build", "other_style", 1);
		}
		if (!spot.print().wood().isEmpty() && !spot.print().color().isEmpty()) {
			Deeds.event(player, "build", "own_colors", 1);
		}
	}

	// --- The site ---

	/** Four corners of scaffolding that grow with the walls. */
	static void scaffold(ServerLevel level, Plot plot, int height) {
		if (plot.box().getYSpan() < 5) {
			return;
		}
		for (BlockPos corner : corners(plot)) {
			int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, corner.getX(), corner.getZ());
			if (ground > height || Math.abs(ground - plot.box().minY()) > plot.box().getYSpan() + 5) {
				continue;
			}
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(corner.getX(), ground, corner.getZ());
			BlockState under = level.getBlockState(p.below());
			if (!under.is(Blocks.SCAFFOLDING) && !under.isFaceSturdy(level, p.below(), Direction.UP)) {
				continue;
			}
			while (level.getBlockState(p).is(Blocks.SCAFFOLDING)) {
				p.move(Direction.UP);
			}
			for (; p.getY() <= height && level.getBlockState(p).canBeReplaced() && level.getFluidState(p).isEmpty(); p.move(Direction.UP)) {
				level.setBlock(p, Blocks.SCAFFOLDING.defaultBlockState().setValue(ScaffoldingBlock.DISTANCE, 0), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	private static List<BlockPos> corners(Plot plot) {
		BoundingBox b = plot.box();
		return List.of(new BlockPos(b.minX() - 1, b.minY(), b.minZ() - 1), new BlockPos(b.maxX() + 1, b.minY(), b.minZ() - 1), new BlockPos(b.minX() - 1, b.minY(), b.maxZ() + 1), new BlockPos(b.maxX() + 1, b.minY(), b.maxZ() + 1));
	}

	private static void clean(ServerLevel level, Plot plot) {
		for (BlockPos corner : corners(plot)) {
			for (int y = plot.box().maxY() + 6; y >= plot.box().minY() - 8; y--) {
				if (level.getBlockState(corner.atY(y)).is(Blocks.SCAFFOLDING)) {
					level.setBlock(corner.atY(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
		plot.delete(level.getServer());
		if (level.getBlockState(plot.chest()).is(Work.CHEST)) {
			level.setBlock(plot.chest(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
		MISSING.remove(plot.town());
	}

	/** Whether a block belongs to something that is being built. */
	static boolean isSite(MinecraftServer server, String town, BlockPos pos) {
		return Plot.of(server, town).stream().anyMatch(p -> p.box().isInside(pos));
	}

	static void use(ServerPlayer player, BlockPos chest) {
		Plot plot = Plot.at(player.level().getServer(), chest);
		if (plot == null) {
			player.level().setBlock(chest, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			return;
		}
		HomeVillages.Residence lives = HomeVillages.of(player);
		if (lives == null || !lives.town().equals(plot.town())) {
			tell(player, "not_yours");
			return;
		}
		openSite(player, plot);
	}

	private static void openSite(ServerPlayer player, Plot plot) {
		ServerLevel level = player.level();
		Store store = Store.of(level.getServer(), level, plot.town());
		List<SitePage.Need> needs = new ArrayList<>();
		for (Stuff stuff : Stuff.values()) {
			if (plot.needs(stuff) > 0) {
				needs.add(new SitePage.Need(stuff.ordinal(), plot.given().get(stuff.ordinal()), plot.needs(stuff), store == null ? 0 : count(store, stuff)));
			}
		}
		Work.send(player, new SitePage(plot.chest(), plot.spot().print(), plot.done(), needs, Work.workers(level, plot.town()).stream().filter(v -> v.getAttachedOrThrow(Work.WORKER).job() == Job.BUILDER)
			.map(v -> People.of(v).fullName()).limit(20).toList()));
	}

	private static void asked(ServerPlayer player, SiteAsk ask) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		Plot plot = Plot.at(player.level().getServer(), ask.chest());
		if (plot == null || lives == null || !lives.town().equals(plot.town()) || !player.isAlive() || player.isSpectator() || !ask.chest().closerThan(player.blockPosition(), 12) || !player.level().isLoaded(ask.chest())) {
			return;
		}
		switch (ask.wish()) {
			case GIVE -> plot = give(player, plot);
			case STOP -> {
				stop(player, plot);
				return;
			}
			default -> {
			}
		}
		openSite(player, plot);
	}

	/** Gives what someone carries to the building sites of a village. Returns what none of them needs. */
	static List<ItemStack> useUp(ServerLevel level, String town, List<ItemStack> bag) {
		List<ItemStack> left = new ArrayList<>(bag.stream().map(ItemStack::copy).toList());
		for (Plot plot : Plot.of(level.getServer(), town)) {
			boolean any = false;
			for (Stuff stuff : Stuff.values()) {
				for (ItemStack stack : left) {
					int worth = plot.lacks(stuff) > 0 ? worth(stack, stuff) : 0;
					if (worth > 0) {
						int n = Math.min(stack.getCount(), (plot.lacks(stuff) + worth - 1) / worth);
						stack.shrink(n);
						plot = plot.give(stuff, n * worth);
						any = true;
					}
				}
			}
			if (any) {
				plot.save(level.getServer());
				MISSING.remove(town);
			}
		}
		left.removeIf(ItemStack::isEmpty);
		return Walls.useUp(level, town, left);
	}

	/** Everything a player carries that the building still needs. What they hold in their hands and in the hotbar stays theirs until last. */
	private static Plot give(ServerPlayer player, Plot plot) {
		Inventory bag = player.getInventory();
		int all = 0;
		for (Stuff stuff : Stuff.values()) {
			for (int i = Inventory.INVENTORY_SIZE - 1; i >= 0 && plot.lacks(stuff) > 0; i--) {
				ItemStack stack = bag.getItem(i);
				int worth = worth(stack, stuff);
				if (worth > 0) {
					int n = Math.min(stack.getCount(), (plot.lacks(stuff) + worth - 1) / worth);
					stack.shrink(n);
					all += n;
					plot = plot.give(stuff, n * worth);
				}
			}
		}
		if (all > 0) {
			bag.setChanged();
			plot.save(player.level().getServer());
			MISSING.remove(plot.town());
			player.level().playSound(null, plot.chest(), SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.6f, 1);
			Deeds.event(player, "build", "help", all);
		}
		return plot;
	}

	/** Nobody wants it any more. Everything is taken down, and all material goes back. */
	private static void stop(ServerPlayer player, Plot plot) {
		ServerLevel level = player.level();
		plot.spot().remove(level, plot.parts());
		clean(level, plot);
		Store store = Store.of(level.getServer(), level, plot.town());
		for (Stuff stuff : Stuff.values()) {
			int much = plot.given().get(stuff.ordinal()) / (stuff == Stuff.WOOD ? 4 : 1);
			while (much > 0) {
				ItemStack stack = new ItemStack(stuff.icon, Math.min(64, much));
				much -= stack.getCount();
				if (store != null) {
					store.put(stack);
				}
				Work.give(player, stack);
			}
		}
		player.sendSystemMessage(Component.translatable("livingseasons.build.stopped").withStyle(ChatFormatting.GOLD));
	}

	// --- Finished ---

	static void complete(ServerLevel level, Plot plot, Hand hand) {
		MinecraftServer server = level.getServer();
		Spot spot = plot.spot();
		Model model = spot.print().model();
		spot.complete(level);
		clean(level, plot);
		Growth growth = Growth.of(server, plot.town());
		if (growth != null) {
			growth.with(server, spot);
		}
		// A storehouse has its desk, and a mine and a smithy have their posts.
		for (Part part : spot.print().drawing().parts()) {
			if (part.state().is(Work.DESK)) {
				Works works = Works.of(server, plot.town());
				if (works.desk().isEmpty()) {
					works.at(spot.turned(part.pos())).save(server);
				}
			} else if (part.state().is(Work.POST)) {
				Job job = part.state().getValue(WorkPostBlock.JOB);
				Works works = Works.of(server, plot.town());
				if (model == Model.MINE) {
					works = works.with(new Mine(spot.shaft(), spot.rotation(), List.of()));
				}
				works.with(new Post(spot.turned(part.pos()), job, job.widest, true)).save(server);
			}
		}
		List<ServerPlayer> players = HomeVillages.residents(server, plot.town());
		Component what = Component.translatable(model.key());
		String family = model.isHome() ? arrive(level, plot) : null;
		BlockPos front = spot.front();
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, front.getX() + 0.5, front.getY() + 2, front.getZ() + 0.5, 30, 3, 2, 3, 0);
		level.playSound(null, front, SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.8f, 0.8f);
		Town town = Towns.get(server, plot.town());
		int homes = town == null ? 0 : Towns.homes(level, town);
		for (ServerPlayer player : players) {
			player.sendSystemMessage(family == null ? Component.translatable("livingseasons.build.done", what, People.of(hand.self).fullName()).withStyle(ChatFormatting.GOLD)
				: Component.translatable("livingseasons.build.family", what, family).withStyle(ChatFormatting.GOLD));
			Deeds.event(player, "built", model.getSerializedName(), 1);
			Deeds.event(player, "build", "done", 1);
			if (family != null) {
				Deeds.event(player, "build", "home", 1);
				Deeds.max(player, "max/homes", homes);
			}
		}
		for (Villager v : HomeVillages.people(server, plot.town())) {
			People.cheer(v, family == null ? 3 : 2);
		}
	}

	/** A couple moves in, now and then with a child. @return their name */
	private static @Nullable String arrive(ServerLevel level, Plot plot) {
		String ours = net.livingseasons.people.Families.moveIn(level, plot.town());
		if (ours != null) {
			return ours;
		}
		List<Villager> family = new ArrayList<>();
		int children = level.getRandom().nextInt(4) == 0 ? 1 : 0;
		BlockPos front = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, plot.spot().front());
		for (int i = 0; i < 2 + children; i++) {
			if (EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT) instanceof Villager one) {
				one.snapTo(front.getX() + 0.5 + (i - 0.5) * 0.4, front.getY(), front.getZ() + 0.5, plot.spot().out().toYRot(), 0);
				one.setPersistenceRequired();
				one.finalizeSpawn(level, level.getCurrentDifficultyAt(front), EntitySpawnReason.EVENT, null);
				family.add(one);
			}
		}
		if (family.size() != 2 + children) {
			return null;
		}
		People.settle(family, children, Blueprint.folk(plot.spot().print().style()), level.getRandom());
		for (Villager one : family) {
			Person person = People.of(one);
			People.set(one, person.livesIn(plot.town()).feels(80));
			level.addFreshEntityWithPassengers(one);
		}
		return People.of(family.getFirst()).family();
	}

	/** What a village has by its desk and its mines, whoever made them. */
	static Set<Model> has(MinecraftServer server, String town) {
		Works works = Works.of(server, town);
		Set<Model> has = EnumSet.noneOf(Model.class);
		if (works.desk().isPresent()) {
			has.add(Model.STOREHOUSE);
		}
		if (!works.mines().isEmpty()) {
			has.add(Model.MINE);
		}
		if (works.posts().stream().anyMatch(p -> p.job() == Job.SMITH)) {
			has.add(Model.SMITHY);
		}
		if (works.posts().stream().anyMatch(p -> p.job() == Job.DRAGON_KEEPER)) {
			has.add(Model.ROOST);
		}
		return has;
	}
}
