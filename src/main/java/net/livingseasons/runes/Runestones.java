package net.livingseasons.runes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.livingseasons.LivingSeasons;
import net.livingseasons.book.Explored;
import net.livingseasons.book.OpenBooks;
import net.livingseasons.book.Waypoints;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.paths.PathGoals;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.PathQuests;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Runestones: touch one to wake it, then travel between all that you have woken. Only a
 * Great Runestone leads to other dimensions. Travel costs levels, more for longer
 * trips and less with the Exploration skill.
 */
public final class Runestones {
	private static final AttachmentType<StoneBook> BOOK = AttachmentRegistry.create(LivingSeasons.id("runestones"),
		b -> b.persistent(StoneBook.CODEC).initializer(StoneBook::new));
	/** The stones a player has woken. The client needs it to light up their runes. */
	public static final AttachmentType<Set<UUID>> WOKEN = AttachmentRegistry.create(LivingSeasons.id("woken_runestones"),
		b -> b.persistent(UUIDUtil.CODEC_SET).copyOnDeath().syncWith(UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.collection(HashSet::new)), AttachmentSyncPredicate.targetOnly()));

	public static final Map<RuneKind, Map<RuneRock, RunestoneBlock>> BLOCKS = new EnumMap<>(RuneKind.class);
	public static final BlockEntityType<RunestoneBlockEntity> BLOCK_ENTITY;
	public static final Item TABLET;
	/** A rune that rises and fades, and a spark of light. */
	public static final ParticleType<ColorParticleOption> RUNE = particle("rune");
	public static final ParticleType<ColorParticleOption> MOTE = particle("rune_mote");

	/** Instead of a price: out of reach for the stone. */
	public static final int TOO_FAR = -1;
	/** Instead of a price: in another dimension, where only a Great Runestone leads. */
	public static final int OTHER_WORLD = -2;

	private static final int BLOCKS_PER_LEVEL = 600;
	private static final int DEAREST = 15;
	private static final int OTHER_DIMENSION = 8;
	private static final int CAST_TICKS = 45;
	private static final int REACH = 8;
	/** Mounts that may arrive in the air above a stone when there is no room on the ground. */
	private static final TagKey<EntityType<?>> FLIERS = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("arrives_in_the_air"));
	public static final int NAME_LENGTH = 24;

	static {
		List<Block> all = new ArrayList<>();
		for (RuneKind kind : RuneKind.values()) {
			Map<RuneRock, RunestoneBlock> row = new EnumMap<>(RuneRock.class);
			for (RuneRock rock : RuneRock.values()) {
				ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(rock.name(kind)));
				RunestoneBlock block = Registry.register(BuiltInRegistries.BLOCK, key, new RunestoneBlock(kind, rock, BlockBehaviour.Properties.of()
					.setId(key)
					.mapColor(rock.color)
					.sound(rock.sound)
					.strength(5f, 1200f)
					.requiresCorrectToolForDrops()
					.lightLevel(state -> 5)
					.noOcclusion()
					.pushReaction(PushReaction.IMMOVEABLE)));
				ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, LivingSeasons.id(rock.name(kind)));
				Registry.register(BuiltInRegistries.ITEM, itemKey, new RunestoneItem(block, new Item.Properties().setId(itemKey).stacksTo(16).useBlockDescriptionPrefix()));
				row.put(rock, block);
				all.add(block);
			}
			BLOCKS.put(kind, row);
		}
		BLOCK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("runestone"),
			FabricBlockEntityTypeBuilder.create(RunestoneBlockEntity::new, all.toArray(Block[]::new)).build());
		ResourceKey<Item> tablet = ResourceKey.create(Registries.ITEM, LivingSeasons.id("rune_tablet"));
		TABLET = Registry.register(BuiltInRegistries.ITEM, tablet, new RuneTabletItem(new Item.Properties().setId(tablet).stacksTo(1)));
	}

	/** Someone who is about to leave. Moving away or getting hurt stops it. */
	private record Journey(UUID from, UUID to, ServerLevel level, Vec3 start, long leaveAt) {
	}

	private static final Map<UUID, Journey> JOURNEYS = new HashMap<>();
	/** The stones that each connected player was last told about. */
	private static final Map<Object, List<StoneBook.Stone>> TOLD = new WeakHashMap<>();

	private Runestones() {
	}

	private static ParticleType<ColorParticleOption> particle(String id) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id(id), FabricParticleTypes.complex(ColorParticleOption::codec, ColorParticleOption::streamCodec));
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(RunePayloads.OpenMap.TYPE, RunePayloads.OpenMap.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RunePayloads.Known.TYPE, RunePayloads.Known.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RunePayloads.Land.TYPE, RunePayloads.Land.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RunePayloads.Effect.TYPE, RunePayloads.Effect.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RunePayloads.Travel.TYPE, RunePayloads.Travel.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RunePayloads.Rename.TYPE, RunePayloads.Rename.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RunePayloads.AskLand.TYPE, RunePayloads.AskLand.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RunePayloads.Travel.TYPE, (payload, context) -> depart(context.player(), payload.from(), payload.to()));
		ServerPlayNetworking.registerGlobalReceiver(RunePayloads.Rename.TYPE, (payload, context) -> rename(context.player(), payload.stone(), payload.name()));
		ServerPlayNetworking.registerGlobalReceiver(RunePayloads.AskLand.TYPE, (payload, context) -> LandSketch.ask(context.player(), payload));

		ServerTickEvents.END_SERVER_TICK.register(Runestones::tick);
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && taken > 0) {
				stop(player, "livingseasons.runes.hurt");
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			JOURNEYS.clear();
			TOLD.clear();
			LandSketch.clear();
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			BLOCKS.values().forEach(row -> row.values().forEach(output::accept));
			output.accept(TABLET);
		});
	}

	// --- The book of stones ---

	public static StoneBook book(MinecraftServer server) {
		return server.overworld().getAttachedOrCreate(BOOK);
	}

	static void write(MinecraftServer server, StoneBook.Stone stone) {
		StoneBook book = book(server);
		book.put(stone);
		server.overworld().setAttached(BOOK, book); // marks it for saving
	}

	static void forget(MinecraftServer server, UUID stone) {
		StoneBook book = book(server);
		book.remove(stone);
		server.overworld().setAttached(BOOK, book);
	}

	public static Set<UUID> woken(net.minecraft.world.entity.player.Player player) {
		return player.getAttachedOrElse(WOKEN, Set.of());
	}

	/** The stones a player has woken and that still stand. */
	static List<StoneBook.Stone> known(ServerPlayer player) {
		StoneBook book = book(player.level().getServer());
		List<StoneBook.Stone> out = new ArrayList<>();
		for (UUID id : woken(player)) {
			StoneBook.Stone stone = book.get(id);
			if (stone != null) {
				out.add(stone);
			}
		}
		return out;
	}

	/** Keeps the maps of other mods up to date: a new stone, another name, a stone that is gone. */
	private static void tellKnown(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			List<StoneBook.Stone> known = known(player);
			if (!known.equals(TOLD.getOrDefault(player.connection, List.of())) && ServerPlayNetworking.canSend(player, RunePayloads.Known.TYPE)) {
				TOLD.put(player.connection, known);
				ServerPlayNetworking.send(player, new RunePayloads.Known(known.stream()
					.map(stone -> new RunePayloads.Entry(stone.id(), stone.name(), stone.dimension(), stone.pos(), stone.kind(), stone.rock(), 0, false)).toList()));
			}
		}
	}

	// --- Touching a stone ---

	static void touch(ServerPlayer player, RunestoneBlockEntity stone) {
		UUID id = stone.stone();
		if (id == null || player.isSpectator()) {
			return;
		}
		if (woken(player).contains(id)) {
			open(player, id);
		} else {
			wake(player, stone, id);
		}
	}

	private static void wake(ServerPlayer player, RunestoneBlockEntity stone, UUID id) {
		StoneBook.Stone entry = book(player.level().getServer()).get(id);
		if (entry == null) {
			return;
		}
		Set<UUID> woken = new HashSet<>();
		for (StoneBook.Stone known : known(player)) {
			woken.add(known.id());
		}
		woken.add(id);
		player.setAttached(WOKEN, woken);
		ServerLevel level = player.level();
		BlockPos pos = stone.getBlockPos();
		show(level, new RunePayloads.Effect(RunePayloads.Show.WAKE, Vec3.atBottomCenterOf(pos), 0, stone.kind().height));
		level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.8f, 1.3f);
		level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.4f, 0.8f);
		player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 45, 20));
		player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("livingseasons.runes.woken").withStyle(ChatFormatting.GRAY)));
		player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(entry.name()).withStyle(ChatFormatting.GOLD)));
		boolean own = entry.owner().filter(player.getUUID()::equals).isPresent();
		if (!own) {
			// Building stones at home is no exploring.
			Skills.addXp(player, Skill.EXPLORATION, stone.kind() == RuneKind.GREAT ? 80 : 50);
		}
		Deeds.add(player, "runestones_woken", 1);
	}

	private static void open(ServerPlayer player, UUID from) {
		StoneBook.Stone at = book(player.level().getServer()).get(from);
		List<RunePayloads.Entry> entries = new ArrayList<>();
		for (StoneBook.Stone stone : known(player)) {
			entries.add(new RunePayloads.Entry(stone.id(), stone.name(), stone.dimension(), stone.pos(), stone.kind(), stone.rock(),
				at == null ? priceAnywhere(player, from, stone) : cost(player, at.kind(), stone), mayName(player, stone)));
		}
		ServerPlayNetworking.send(player, new RunePayloads.OpenMap(from, entries));
	}

	static void openTablet(ServerPlayer player) {
		if (known(player).isEmpty()) {
			player.sendSystemMessage(Component.translatable("livingseasons.runes.none"), true);
			return;
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN.value(), SoundSource.PLAYERS, 0.8f, 0.8f);
		open(player, RunePayloads.TABLET);
	}

	/** The map of the Waymaker's Key. */
	public static void openKey(ServerPlayer player) {
		if (known(player).isEmpty()) {
			player.sendSystemMessage(Component.translatable("livingseasons.runes.none"), true);
			return;
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN.value(), SoundSource.PLAYERS, 0.8f, 1.1f);
		open(player, RunePayloads.KEY);
	}

	/** Sends the stones to the book behind the B key, also when there are none. */
	public static void openBook(ServerPlayer player) {
		open(player, RunePayloads.BOOK);
	}

	private static boolean mayName(ServerPlayer player, StoneBook.Stone stone) {
		return player.isCreative() || stone.owner().filter(player.getUUID()::equals).isPresent();
	}

	private static void rename(ServerPlayer player, UUID id, String wanted) {
		StoneBook.Stone stone = book(player.level().getServer()).get(id);
		String name = wanted.replaceAll("[\\p{Cntrl}\u00a7]", "").strip();
		if (stone == null || name.isEmpty() || name.length() > NAME_LENGTH || !mayName(player, stone) || !isAt(player, id)) {
			return;
		}
		write(player.level().getServer(), stone.named(name));
		open(player, id);
	}

	// --- Travel ---

	/**
	 * What a trip costs in levels, or {@link #TOO_FAR} or {@link #OTHER_WORLD} if the stone does not lead there.
	 *
	 * @param from the kind of stone the player stands at, or null for a tablet
	 */
	public static int cost(ServerPlayer player, @Nullable RuneKind from, StoneBook.Stone to) {
		boolean near = to.dimension() == player.level().dimension();
		double distance = Math.sqrt(player.blockPosition().distToLowCornerSqr(to.pos().getX(), player.getBlockY(), to.pos().getZ()));
		if (!near && (from == null || !from.crosses)) {
			return OTHER_WORLD;
		}
		if (from != null && near && distance > from.range) {
			return TOO_FAR;
		}
		return price(player, to, from == null ? RuneKind.TABLET_PRICE : from.price);
	}

	/** What a trip without a stone costs, with a tablet or the book. They do not leave the dimension. */
	private static int priceAnywhere(ServerPlayer player, UUID from, StoneBook.Stone to) {
		if (from.equals(RunePayloads.KEY)) {
			return 0;
		}
		if (to.dimension() != player.level().dimension()) {
			return OTHER_WORLD;
		}
		return price(player, to, isWaypoint(player, from, to.id()) ? RuneKind.WAYPOINT_PRICE : from.equals(RunePayloads.BOOK) ? RuneKind.BOOK_PRICE : RuneKind.TABLET_PRICE);
	}

	private static int price(ServerPlayer player, StoneBook.Stone to, float times) {
		return price(player, to.dimension(), to.pos(), SeasonsConfig.INSTANCE.runestoneCost * times);
	}

	/** What a trip costs in levels. The book asks it on the client for places without a stone. */
	public static int price(Player player, ResourceKey<Level> dimension, BlockPos to, float factor) {
		boolean near = dimension == player.level().dimension();
		double distance = Math.sqrt(player.blockPosition().distToLowCornerSqr(to.getX(), player.getBlockY(), to.getZ()));
		if (player.isCreative() || factor <= 0) {
			return 0;
		}
		double levels = near ? Math.min(DEAREST, distance / BLOCKS_PER_LEVEL) : OTHER_DIMENSION;
		float skilled = 1f - Math.min(0.6f, 0.5f * Skills.data(player).power(Skill.EXPLORATION));
		if (Paths.has(player, PathPerk.STONE_FRIEND)) {
			skilled *= 0.6f;
		}
		return Math.max(1, (int) Math.ceil(levels * factor * skilled));
	}

	/** Whether the player stands at this stone, holds a tablet, or may travel with the book. */
	private static boolean isAt(ServerPlayer player, UUID from) {
		if (from.equals(RunePayloads.TABLET)) {
			return tablet(player) != null;
		}
		if (from.equals(RunePayloads.KEY)) {
			return player.isHolding(net.livingseasons.halls.HallItems.KEY);
		}
		if (from.equals(RunePayloads.BOOK)) {
			return OpenBooks.mayTravel(player);
		}
		StoneBook.Stone stone = book(player.level().getServer()).get(from);
		return stone != null && stone.dimension() == player.level().dimension() && player.position().closerThan(Vec3.atCenterOf(stone.pos()), REACH)
			&& woken(player).contains(from);
	}

	/** Travel that starts at no stone. */
	private static boolean isAnywhere(UUID from) {
		return from.equals(RunePayloads.TABLET) || from.equals(RunePayloads.BOOK) || from.equals(RunePayloads.KEY);
	}

	/** Whether a trip leads to a place that the player marked in the book. */
	private static boolean isWaypoint(ServerPlayer player, UUID from, UUID to) {
		return from.equals(RunePayloads.BOOK) && !woken(player).contains(to) && Waypoints.of(player).get(to) != null;
	}

	/** Where a trip leads: a stone, or a marked place that the player has seen, which then counts as one. */
	private static StoneBook.@Nullable Stone target(ServerPlayer player, UUID from, UUID to) {
		if (!isWaypoint(player, from, to)) {
			return book(player.level().getServer()).get(to);
		}
		Waypoints.Waypoint point = Waypoints.of(player).get(to);
		return new StoneBook.Stone(to, point.name(), point.dimension(), point.pos(), RuneKind.RUNESTONE, RuneRock.STONE, Optional.empty());
	}

	/** A safe place near a marked one, also when nobody knows its height. */
	private static @Nullable Vec3 landingNear(ServerLevel level, BlockPos pos, Entity traveller, AABB body) {
		if (pos.getY() != Waypoints.UNKNOWN_HEIGHT) {
			Vec3 spot = landing(level, pos, traveller, body, List.of());
			if (spot != null) {
				return spot;
			}
		}
		if (level.dimensionType().hasCeiling()) {
			for (int y = 34; y < 118; y += 4) {
				Vec3 spot = landing(level, pos.atY(y), traveller, body, List.of());
				if (spot != null) {
					return spot;
				}
			}
			return null;
		}
		level.getChunk(pos);
		return landing(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos), traveller, body, List.of());
	}

	private static @Nullable ItemStack tablet(ServerPlayer player) {
		return player.getMainHandItem().is(TABLET) ? player.getMainHandItem() : player.getOffhandItem().is(TABLET) ? player.getOffhandItem() : null;
	}

	private static void depart(ServerPlayer player, UUID from, UUID to) {
		if (JOURNEYS.containsKey(player.getUUID()) || player.isSpectator() || !player.isAlive() || from.equals(to) || !isAt(player, from) || !woken(player).contains(to) && !isWaypoint(player, from, to)) {
			return;
		}
		StoneBook book = book(player.level().getServer());
		StoneBook.Stone target = target(player, from, to);
		if (target == null) {
			player.sendSystemMessage(Component.translatable("livingseasons.runes.gone"), true);
			return;
		}
		if (isWaypoint(player, from, to)) {
			if (!OpenBooks.mayTravelAnywhere(player)) {
				return;
			}
			if (!player.isCreative() && !Explored.has(player, target.dimension(), target.pos().getX(), target.pos().getZ())) {
				player.sendSystemMessage(Component.translatable("livingseasons.waypoint.unseen"), true);
				return;
			}
		}
		boolean anywhere = isAnywhere(from);
		// The book rests together with the tablet, or one would do while the other rests.
		if (anywhere && player.getCooldowns().isOnCooldown(new ItemStack(from.equals(RunePayloads.KEY) ? net.livingseasons.halls.HallItems.KEY : TABLET))) {
			player.sendSystemMessage(Component.translatable(from.equals(RunePayloads.BOOK) ? "livingseasons.runes.book_resting" : "livingseasons.runes.resting"), true);
			return;
		}
		int cost = anywhere ? priceAnywhere(player, from, target) : cost(player, book.get(from).kind(), target);
		if (cost < 0 || cost > player.experienceLevel && cost > 0) {
			player.sendSystemMessage(Component.translatable(cost == OTHER_WORLD ? "livingseasons.runes.other_world" : cost < 0 ? "livingseasons.runes.far" : "livingseasons.runes.poor"), true);
			return;
		}
		ServerLevel level = player.level();
		JOURNEYS.put(player.getUUID(), new Journey(from, to, level, player.position(), level.getServer().getTickCount() + CAST_TICKS));
		show(level, new RunePayloads.Effect(RunePayloads.Show.DEPART, player.position(), player.getId(), 0));
		level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.7f, 1.2f);
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 == 0) {
			tellKnown(server);
		}
		if (JOURNEYS.isEmpty()) {
			return;
		}
		for (Map.Entry<UUID, Journey> entry : List.copyOf(JOURNEYS.entrySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			Journey journey = entry.getValue();
			if (player == null) {
				JOURNEYS.remove(entry.getKey());
			} else if (!player.isAlive() || player.level() != journey.level || player.position().distanceToSqr(journey.start) > 2.25) {
				stop(player, "livingseasons.runes.moved");
			} else if (server.getTickCount() >= journey.leaveAt) {
				JOURNEYS.remove(entry.getKey());
				arrive(player, journey);
			}
		}
	}

	private static void stop(ServerPlayer player, String why) {
		if (JOURNEYS.remove(player.getUUID()) != null) {
			player.sendSystemMessage(Component.translatable(why), true);
			show(player.level(), new RunePayloads.Effect(RunePayloads.Show.STOP, player.position(), player.getId(), 0));
		}
	}

	private static void arrive(ServerPlayer player, Journey journey) {
		MinecraftServer server = player.level().getServer();
		StoneBook book = book(server);
		boolean waypoint = isWaypoint(player, journey.from, journey.to);
		StoneBook.Stone target = target(player, journey.from, journey.to);
		StoneBook.Stone from = book.get(journey.from);
		boolean anywhere = isAnywhere(journey.from);
		ServerLevel level = target == null ? null : server.getLevel(target.dimension());
		// Asking for the block entity loads the chunk.
		if (level == null || !waypoint && !(level.getBlockEntity(target.pos()) instanceof RunestoneBlockEntity stone && target.id().equals(stone.stone()))) {
			if (target != null && !waypoint) {
				forget(server, target.id());
			}
			fail(player, "livingseasons.runes.gone");
			return;
		}
		if (anywhere ? !isAt(player, journey.from) || waypoint && !OpenBooks.mayTravelAnywhere(player) : from == null) {
			fail(player, "livingseasons.runes.moved");
			return;
		}
		int cost = anywhere ? priceAnywhere(player, journey.from, target) : cost(player, from.kind(), target);
		if (cost < 0 || cost > 0 && cost > player.experienceLevel) {
			fail(player, "livingseasons.runes.poor");
			return;
		}
		Entity rides = player.getRootVehicle();
		AABB body = body(rides);
		Vec3 spot = waypoint ? landingNear(level, target.pos(), rides, body) : landing(level, target.pos(), rides, body, List.of());
		if (spot == null) {
			fail(player, rides == player ? "livingseasons.runes.blocked" : "livingseasons.runes.blocked_mount");
			return;
		}
		if (journey.from.equals(RunePayloads.KEY)) {
			// Nobody travels yet: a door opens, for everyone who wants to come.
			Vec3 stone = Vec3.atBottomCenterOf(target.pos());
			float look = (float) Math.toDegrees(Math.atan2(stone.z - spot.z, stone.x - spot.x)) - 90f;
			show(player.level(), new RunePayloads.Effect(RunePayloads.Show.STOP, player.position(), player.getId(), 0));
			net.livingseasons.halls.WayDoor.open(player, level, spot, look, target.name());
			return;
		}
		if (cost > 0) {
			player.giveExperienceLevels(-cost);
		}
		if (anywhere && !player.isCreative()) {
			player.getCooldowns().addCooldown(new ItemStack(TABLET), RuneTabletItem.REST_TICKS);
		}
		ServerLevel old = player.level();
		double distance = old == level ? player.position().distanceTo(spot) : 0;
		Vec3 left = player.position();
		show(old, new RunePayloads.Effect(RunePayloads.Show.ARRIVE, left, player.getId(), RunePayloads.Effect.VANISHED));
		old.playSound(null, player.blockPosition(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.7f, 0.8f);
		List<Entity> company = company(player);
		BlockPos goal = waypoint ? BlockPos.containing(spot) : target.pos();
		Vec3 stoneMiddle = Vec3.atBottomCenterOf(target.pos());
		float yaw = waypoint ? player.getYRot() : (float) Math.toDegrees(Math.atan2(stoneMiddle.z - spot.z, stoneMiddle.x - spot.x)) - 90f;
		rides.teleport(new TeleportTransition(level, spot, Vec3.ZERO, yaw, 0f, TeleportTransition.PLACE_PORTAL_TICKET));
		List<AABB> taken = new ArrayList<>(List.of(body.move(spot)));
		for (Entity animal : company) {
			// Beside the player if there is room, or else in the same place.
			AABB size = body(animal);
			Vec3 beside = landing(level, goal, animal, size, taken);
			Vec3 place = beside == null ? spot : beside;
			taken.add(size.move(place));
			Entity there = animal.teleport(new TeleportTransition(level, place, Vec3.ZERO, animal.getYRot(), animal.getXRot(), TeleportTransition.DO_NOTHING));
			if (there instanceof Leashable leashed) {
				leashed.setLeashedTo(player, true);
			}
		}
		player.resetFallDistance();
		show(level, new RunePayloads.Effect(RunePayloads.Show.ARRIVE, spot, player.getId(), 0));
		level.playSound(null, goal, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.1f);
		level.playSound(null, goal, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2f, 0.9f);
		player.sendSystemMessage(Component.literal(target.name()).withStyle(ChatFormatting.GOLD), true);
		if (!waypoint) {
			Deeds.add(player, "runestone_trips", 1);
			PathQuests.happened(player, PathGoals.Event.STONE_TRIP, "", 1);
			Deeds.add(player, "runestone_blocks", (int) distance);
			if (old != level) {
				Deeds.add(player, "runestone_crossings", 1);
				Deeds.add(player, "runestone_to/" + level.dimension().identifier().getPath(), 1);
			}
		}
	}

	private static void fail(ServerPlayer player, String why) {
		player.sendSystemMessage(Component.translatable(why), true);
		show(player.level(), new RunePayloads.Effect(RunePayloads.Show.STOP, player.position(), player.getId(), 0));
	}

	/** Animals on a lead come along. */
	private static List<Entity> company(ServerPlayer player) {
		List<Entity> out = new ArrayList<>();
		for (Leashable animal : Leashable.leashableLeashedTo(player)) {
			if (animal instanceof Entity entity && entity != player.getRootVehicle()) {
				animal.removeLeash();
				out.add(entity);
			}
		}
		return out;
	}

	/** The room that someone needs with everybody who rides on them, around their own position. It is as deep as it is wide, so they can turn. */
	private static AABB body(Entity traveller) {
		if (traveller instanceof ServerPlayer player) {
			return player.getLocalBoundsForPose(Pose.STANDING);
		}
		Vec3 at = traveller.position();
		double half = 0;
		double tall = 0;
		for (Entity part : traveller.getSelfAndPassengers().toList()) {
			AABB box = part.getBoundingBox().move(at.reverse());
			half = Math.max(half, Math.max(Math.max(-box.minX, box.maxX), Math.max(-box.minZ, box.maxZ)));
			tall = Math.max(tall, box.maxY);
		}
		return new AABB(-half, 0, -half, half, tall, half);
	}

	/**
	 * A safe place next to a stone, the closest first, or null if there is none. Someone big may land further away, and
	 * someone who flies above the stone.
	 *
	 * @param body  the room they need, see {@link #body}
	 * @param taken places to stay out of, because someone stands there already
	 */
	private static @Nullable Vec3 landing(ServerLevel level, BlockPos stone, Entity traveller, AABB body, List<AABB> taken) {
		double half = body.getXsize() / 2;
		boolean big = half > 0.8;
		int reach = big ? (int) Math.ceil(half) + 10 : 3;
		int climb = big ? 3 : 2;
		// Two steps away is best: close, with the whole stone in view.
		double best = Math.max(2, half + 1.5);
		List<BlockPos> spots = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(stone.offset(-reach, -climb, -reach), stone.offset(reach, climb, reach))) {
			if (pos.getX() != stone.getX() || pos.getZ() != stone.getZ()) {
				spots.add(pos.immutable());
			}
		}
		spots.sort(java.util.Comparator.comparingDouble(pos -> Math.abs(Math.sqrt(pos.distToLowCornerSqr(stone.getX(), pos.getY(), stone.getZ())) - best)
			+ 1.5 * Math.abs(pos.getY() - stone.getY())));
		for (BlockPos pos : spots) {
			// Loads the chunk, so that its blocks count.
			level.getChunk(pos);
			double floor = level.getBlockFloorHeight(pos);
			if (!DismountHelper.isBlockFloorValid(floor)) {
				continue;
			}
			Vec3 at = Vec3.upFromBottomCenterOf(pos, floor);
			// A wide body rests on the highest ground below it.
			for (int lift = 0; lift <= (big ? 2 : 0); lift++) {
				if (isFree(level, traveller, body.move(at.add(0, lift, 0)), taken)) {
					return at.add(0, lift, 0);
				}
			}
		}
		if (flies(traveller)) {
			for (int up = 3; up <= 48; up++) {
				Vec3 at = Vec3.atBottomCenterOf(stone.above(up));
				if (isFree(level, traveller, body.move(at), taken)) {
					return at;
				}
			}
		}
		return null;
	}

	/** Room for an animal with nobody on it next to someone, or null. Big ones keep a few steps away: their wings reach further than their body. */
	public static @Nullable Vec3 roomNear(ServerLevel level, BlockPos pos, Entity animal) {
		return landing(level, pos, animal, body(animal), animal.getBbWidth() > 1.6f ? List.of(new AABB(pos).inflate(3)) : List.of());
	}

	private static boolean isFree(ServerLevel level, Entity traveller, AABB room, List<AABB> taken) {
		if (!level.getWorldBorder().isWithinBounds(room) || room.maxY > level.getMaxY() || taken.stream().anyMatch(other -> other.inflate(0.3).intersects(room))) {
			return false;
		}
		// A chunk that is not loaded would look like air.
		for (int x = SectionPos.blockToSectionCoord(room.minX); x <= SectionPos.blockToSectionCoord(room.maxX); x++) {
			for (int z = SectionPos.blockToSectionCoord(room.minZ); z <= SectionPos.blockToSectionCoord(room.maxZ); z++) {
				level.getChunk(x, z);
			}
		}
		for (VoxelShape shape : level.getBlockCollisions(traveller, room)) {
			if (!shape.isEmpty()) {
				return false;
			}
		}
		return !level.containsAnyLiquid(room);
	}

	/** Whether someone can arrive in the air: an animal that flies, or any mount that hovers right now. */
	private static boolean flies(Entity traveller) {
		if (traveller instanceof ServerPlayer) {
			return false;
		}
		return traveller.is(FLIERS) || traveller.isNoGravity()
			|| !traveller.onGround() && !traveller.isInWater() && traveller.level().noCollision(traveller, traveller.getBoundingBox().expandTowards(0, -2, 0));
	}

	private static void show(ServerLevel level, RunePayloads.Effect effect) {
		for (ServerPlayer player : PlayerLookup.around(level, effect.at(), 48)) {
			ServerPlayNetworking.send(player, effect);
		}
	}
}
