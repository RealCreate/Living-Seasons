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
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Runestones: touch one to wake it, then travel between all that you have woken. Travel costs levels, more for longer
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

	private static final int BLOCKS_PER_LEVEL = 600;
	private static final int DEAREST = 15;
	private static final int OTHER_DIMENSION = 8;
	private static final int CAST_TICKS = 45;
	private static final int REACH = 8;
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
				Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).stacksTo(16).useBlockDescriptionPrefix()));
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

	private Runestones() {
	}

	private static ParticleType<ColorParticleOption> particle(String id) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id(id), FabricParticleTypes.complex(ColorParticleOption::codec, ColorParticleOption::streamCodec));
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(RunePayloads.OpenMap.TYPE, RunePayloads.OpenMap.CODEC);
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
			Deeds.add(player, "runestones_woken", 1);
		}
	}

	private static void open(ServerPlayer player, UUID from) {
		StoneBook.Stone at = book(player.level().getServer()).get(from);
		List<RunePayloads.Entry> entries = new ArrayList<>();
		for (StoneBook.Stone stone : known(player)) {
			entries.add(new RunePayloads.Entry(stone.id(), stone.name(), stone.dimension(), stone.pos(), stone.kind(), stone.rock(),
				cost(player, at == null ? null : at.kind(), stone), mayName(player, stone)));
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
	 * What a trip costs in levels, or -1 if the stone cannot reach that far.
	 *
	 * @param from the kind of stone the player stands at, or null for a tablet
	 */
	public static int cost(ServerPlayer player, @Nullable RuneKind from, StoneBook.Stone to) {
		boolean near = to.dimension() == player.level().dimension();
		double distance = Math.sqrt(player.blockPosition().distToLowCornerSqr(to.pos().getX(), player.getBlockY(), to.pos().getZ()));
		if (from != null && from.range != Integer.MAX_VALUE && (!near || distance > from.range)) {
			return -1;
		}
		float factor = SeasonsConfig.INSTANCE.runestoneCost * (from == null ? RuneKind.TABLET_PRICE : from.price);
		if (player.isCreative() || factor <= 0) {
			return 0;
		}
		double levels = near ? Math.min(DEAREST, distance / BLOCKS_PER_LEVEL) : OTHER_DIMENSION;
		float skilled = 1f - Math.min(0.6f, 0.5f * Skills.data(player).power(Skill.EXPLORATION));
		return Math.max(1, (int) Math.ceil(levels * factor * skilled));
	}

	/** Whether the player stands at this stone, or holds a tablet. */
	private static boolean isAt(ServerPlayer player, UUID from) {
		if (from.equals(RunePayloads.TABLET)) {
			return tablet(player) != null;
		}
		StoneBook.Stone stone = book(player.level().getServer()).get(from);
		return stone != null && stone.dimension() == player.level().dimension() && player.position().closerThan(Vec3.atCenterOf(stone.pos()), REACH)
			&& woken(player).contains(from);
	}

	private static @Nullable ItemStack tablet(ServerPlayer player) {
		return player.getMainHandItem().is(TABLET) ? player.getMainHandItem() : player.getOffhandItem().is(TABLET) ? player.getOffhandItem() : null;
	}

	private static void depart(ServerPlayer player, UUID from, UUID to) {
		if (JOURNEYS.containsKey(player.getUUID()) || player.isSpectator() || !player.isAlive() || from.equals(to) || !isAt(player, from) || !woken(player).contains(to)) {
			return;
		}
		StoneBook book = book(player.level().getServer());
		StoneBook.Stone target = book.get(to);
		if (target == null) {
			player.sendSystemMessage(Component.translatable("livingseasons.runes.gone"), true);
			return;
		}
		ItemStack tablet = from.equals(RunePayloads.TABLET) ? tablet(player) : null;
		if (tablet != null && player.getCooldowns().isOnCooldown(tablet)) {
			player.sendSystemMessage(Component.translatable("livingseasons.runes.resting"), true);
			return;
		}
		int cost = cost(player, tablet != null ? null : book.get(from).kind(), target);
		if (cost < 0 || cost > player.experienceLevel && cost > 0) {
			player.sendSystemMessage(Component.translatable(cost < 0 ? "livingseasons.runes.far" : "livingseasons.runes.poor"), true);
			return;
		}
		ServerLevel level = player.level();
		JOURNEYS.put(player.getUUID(), new Journey(from, to, level, player.position(), level.getServer().getTickCount() + CAST_TICKS));
		show(level, new RunePayloads.Effect(RunePayloads.Show.DEPART, player.position(), player.getId(), 0));
		level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.7f, 1.2f);
	}

	private static void tick(MinecraftServer server) {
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
		StoneBook.Stone target = book.get(journey.to);
		StoneBook.Stone from = book.get(journey.from);
		boolean byTablet = journey.from.equals(RunePayloads.TABLET);
		ServerLevel level = target == null ? null : server.getLevel(target.dimension());
		// Asking for the block entity loads the chunk.
		if (level == null || !(level.getBlockEntity(target.pos()) instanceof RunestoneBlockEntity stone) || !target.id().equals(stone.stone())) {
			if (target != null) {
				forget(server, target.id());
			}
			fail(player, "livingseasons.runes.gone");
			return;
		}
		if (!byTablet && from == null || byTablet && tablet(player) == null) {
			fail(player, "livingseasons.runes.moved");
			return;
		}
		int cost = cost(player, byTablet ? null : from.kind(), target);
		if (cost < 0 || cost > 0 && cost > player.experienceLevel) {
			fail(player, "livingseasons.runes.poor");
			return;
		}
		Vec3 spot = landing(level, target.pos(), player, List.of());
		if (spot == null) {
			fail(player, "livingseasons.runes.blocked");
			return;
		}
		if (cost > 0) {
			player.giveExperienceLevels(-cost);
		}
		if (byTablet && !player.isCreative()) {
			player.getCooldowns().addCooldown(tablet(player), RuneTabletItem.REST_TICKS);
		}
		ServerLevel old = player.level();
		double distance = old == level ? player.position().distanceTo(spot) : 0;
		Vec3 left = player.position();
		show(old, new RunePayloads.Effect(RunePayloads.Show.ARRIVE, left, player.getId(), RunePayloads.Effect.VANISHED));
		old.playSound(null, player.blockPosition(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.7f, 0.8f);
		List<Entity> company = company(player);
		Entity mount = player.getVehicle();
		Vec3 stoneMiddle = Vec3.atBottomCenterOf(target.pos());
		float yaw = (float) Math.toDegrees(Math.atan2(stoneMiddle.z - spot.z, stoneMiddle.x - spot.x)) - 90f;
		(mount != null ? mount : player).teleport(new TeleportTransition(level, spot, Vec3.ZERO, yaw, 0f, TeleportTransition.PLACE_PORTAL_TICKET));
		List<Vec3> taken = new ArrayList<>(List.of(spot));
		for (Entity animal : company) {
			// Beside the player if there is room, or else in the same place.
			Vec3 beside = landing(level, target.pos(), player, taken);
			taken.add(beside == null ? spot : beside);
			Entity there = animal.teleport(new TeleportTransition(level, taken.getLast(), Vec3.ZERO, animal.getYRot(), animal.getXRot(), TeleportTransition.DO_NOTHING));
			if (there instanceof Leashable leashed) {
				leashed.setLeashedTo(player, true);
			}
		}
		player.resetFallDistance();
		show(level, new RunePayloads.Effect(RunePayloads.Show.ARRIVE, spot, player.getId(), 0));
		level.playSound(null, target.pos(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.1f);
		level.playSound(null, target.pos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2f, 0.9f);
		player.sendSystemMessage(Component.literal(target.name()).withStyle(ChatFormatting.GOLD), true);
		Deeds.add(player, "runestone_trips", 1);
		Deeds.add(player, "runestone_blocks", (int) distance);
	}

	private static void fail(ServerPlayer player, String why) {
		player.sendSystemMessage(Component.translatable(why), true);
		show(player.level(), new RunePayloads.Effect(RunePayloads.Show.STOP, player.position(), player.getId(), 0));
	}

	/** Animals on a lead come along. */
	private static List<Entity> company(ServerPlayer player) {
		List<Entity> out = new ArrayList<>();
		for (Leashable animal : Leashable.leashableLeashedTo(player)) {
			if (animal instanceof Entity entity && entity != player.getVehicle()) {
				animal.removeLeash();
				out.add(entity);
			}
		}
		return out;
	}

	/**
	 * A safe place to stand next to a stone, the closest first, or null if it is walled in.
	 *
	 * @param taken places to stay away from, because someone stands there already
	 */
	private static @Nullable Vec3 landing(ServerLevel level, BlockPos stone, ServerPlayer player, List<Vec3> taken) {
		List<BlockPos> spots = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(stone.offset(-3, -2, -3), stone.offset(3, 2, 3))) {
			if (pos.getX() != stone.getX() || pos.getZ() != stone.getZ()) {
				spots.add(pos.immutable());
			}
		}
		// Two steps away is best: close, with the whole stone in view.
		spots.sort(java.util.Comparator.comparingDouble(pos -> Math.abs(Math.sqrt(pos.distToLowCornerSqr(stone.getX(), pos.getY(), stone.getZ())) - 2)
			+ 1.5 * Math.abs(pos.getY() - stone.getY())));
		for (BlockPos pos : spots) {
			double floor = level.getBlockFloorHeight(pos);
			if (!DismountHelper.isBlockFloorValid(floor) || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty()) {
				continue;
			}
			Vec3 at = Vec3.upFromBottomCenterOf(pos, floor);
			if (taken.stream().noneMatch(other -> other.closerThan(at, 1.6)) && DismountHelper.canDismountTo(level, at, player, Pose.STANDING)) {
				return at;
			}
		}
		return null;
	}

	private static void show(ServerLevel level, RunePayloads.Effect effect) {
		for (ServerPlayer player : PlayerLookup.around(level, effect.at(), 48)) {
			ServerPlayNetworking.send(player, effect);
		}
	}
}
