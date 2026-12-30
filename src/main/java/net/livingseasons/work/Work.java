package net.livingseasons.work;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.people.Step;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.work.WorkPayloads.BoardAsk;
import net.livingseasons.work.WorkPayloads.BoardPage;
import net.livingseasons.work.WorkPayloads.PostAsk;
import net.livingseasons.work.WorkPayloads.PostPage;
import net.livingseasons.work.WorkPayloads.StoreAsk;
import net.livingseasons.work.WorkPayloads.StorePage;
import net.livingseasons.work.WorkPayloads.WorkerAsk;
import net.livingseasons.work.WorkPayloads.WorkerPage;
import net.livingseasons.work.Works.Post;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Work in a home village. Its people can be hired once and then farm, fell trees, fish, gather, keep animals or run the storehouse,
 * in places that a player marks with a post. Everything they bring goes to the storehouse, and they eat from it. Only people on the
 * list of a home village can be hired; all other villagers stay the game's own.
 */
public final class Work {
	public static final AttachmentType<Worker> WORKER = AttachmentRegistry.<Worker>create(LivingSeasons.id("worker"), b -> b
		.persistent(Worker.CODEC).syncWith(Worker.STREAM_CODEC, AttachmentSyncPredicate.all()));
	static final AttachmentType<ItemStack> TOOL = AttachmentRegistry.<ItemStack>create(LivingSeasons.id("worker_tool"), b -> b.persistent(ItemStack.OPTIONAL_CODEC));
	public static final AttachmentType<List<ItemStack>> BAG = AttachmentRegistry.<List<ItemStack>>create(LivingSeasons.id("worker_bag"), b -> b.persistent(ItemStack.CODEC.listOf()));

	public static final Block DESK = block("storekeeper_desk", StoreDeskBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f).sound(BlockSoundSets.WOOD).noOcclusion().ignitedByLava());
	public static final Block POST = block("work_post", WorkPostBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f).sound(BlockSoundSets.WOOD).noOcclusion().ignitedByLava()
		.pushReaction(PushReaction.IMMOVEABLE));
	/** Only stands where something is being built, so there is no such item. */
	public static final Block CHEST = only("builders_chest", BuildersChestBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(-1, 3600000).sound(BlockSoundSets.WOOD).noOcclusion().noLootTable()
		.pushReaction(PushReaction.IMMOVEABLE));

	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final double REACH = 8;
	/** How far from the desk a player can still use it, without a storekeeper. */
	private static final double NEAR_DESK = 12;
	private static final Map<Villager, Hand> HANDS = new HashMap<>();
	/** Who waits for a player that looks at their page, and until when. */
	private static final Map<Villager, Long> HELD = new HashMap<>();
	/** Whose borders are drawn, and until when. */
	private static final Map<ServerPlayer, Border> BORDERS = new HashMap<>();

	private record Border(Post post, long until) {
	}

	private Work() {
	}

	private static Block only(String name, Function<BlockBehaviour.Properties, Block> made, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, made.apply(properties.setId(key)));
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> made, BlockBehaviour.Properties properties) {
		Block block = only(name, made, properties);
		ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
		return block;
	}

	public static void init() {
		Works.init();
		Errands.init();
		TradeChores.init();
		Roost.init();
		Plans.init();
		Builds.init();
		Registry.register(BuiltInRegistries.ACTIVITY, LivingSeasons.id("labor"), Hand.LABOR);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(POST);
			output.accept(DESK);
			output.accept(Plans.STOREHOUSE);
			output.accept(Plans.MINE);
			output.accept(Plans.SMITHY);
			output.accept(Builds.BOOK);
		});
		PayloadTypeRegistry.clientboundPlay().register(StorePage.TYPE, StorePage.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BoardPage.TYPE, BoardPage.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(WorkerPage.TYPE, WorkerPage.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PostPage.TYPE, PostPage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(StoreAsk.TYPE, StoreAsk.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BoardAsk.TYPE, BoardAsk.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(WorkerAsk.TYPE, WorkerAsk.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PostAsk.TYPE, PostAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(StoreAsk.TYPE, (payload, context) -> askedStore(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(BoardAsk.TYPE, (payload, context) -> askedBoard(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(WorkerAsk.TYPE, (payload, context) -> askedWorker(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(PostAsk.TYPE, (payload, context) -> askedPost(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 10 == 3) {
				borders();
			}
			if (server.getTickCount() % 200 == 77) {
				HANDS.keySet().removeIf(Villager::isRemoved);
				HELD.keySet().removeIf(v -> v.isRemoved() || !isHeld(v));
				HomeVillages.all(server).forEach(town -> news(server, town));
			}
		});
		// A mine is dangerous enough to look at. Nobody comes to harm by a push on the stair, or by rock that is put where they stand.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof Villager villager) || !villager.hasAttached(WORKER) || !(villager.level() instanceof ServerLevel level) || !(source.is(DamageTypes.FALL) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING))
				|| !HomeVillages.isCitizen(villager)) {
				return true;
			}
			return Works.of(level.getServer(), People.of(villager).home()).mines().stream().noneMatch(mine -> mine.isInside(villager.position()));
		});
		// An arrow of a defender that goes astray harms nobody they fight for.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(source.getEntity() instanceof Villager) || !net.livingseasons.band.Ally.isFriend(entity));
		net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof Villager villager && villager.hasAttached(WORKER)) {
				Watch.slew(villager, killed);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			// Only where the settings let people of a home village die.
			if (entity instanceof Villager villager && villager.hasAttached(WORKER) && villager.level() instanceof ServerLevel level) {
				gear(villager).forEach(stack -> villager.spawnAtLocation(level, stack));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Site.clear();
			Store.clear();
			Builds.clear();
			Errands.clear();
			TradeChores.clear();
			HANDS.clear();
			HELD.clear();
			BORDERS.clear();
		});
	}

	// --- Every tick ---

	public static void tick(Villager villager) {
		if (villager.hasAttached(Errands.AWAY)) {
			Errands.tick(villager);
			return;
		}
		if (!HELD.isEmpty() && !villager.hasAttached(WORKER) && isHeld(villager)) {
			stand(villager);
		}
		if (!villager.hasAttached(WORKER) || !(villager.level() instanceof ServerLevel level) || !VillagerConfig.INSTANCE.workers) {
			return;
		}
		Hand hand = HANDS.get(villager);
		if (hand == null || hand.level != level) {
			hand = new Hand(villager, level);
			HANDS.put(villager, hand);
		}
		hand.tick();
	}

	static @Nullable Hand hand(Villager villager) {
		return HANDS.get(villager);
	}

	/** Whether someone defends a village right now: they fight instead of running away, and enemies fight them. */
	public static boolean isOnWatch(net.minecraft.world.entity.Entity who) {
		return who instanceof Villager villager && villager.hasAttached(WORKER) && villager.getAttachedOrThrow(WORKER).job() == Job.DEFENDER && villager.getBrain().isActive(Hand.LABOR);
	}

	/** How someone holds their arms: 0 folded, 1 with a sword in the hand, 2 with a bow, 3 with a drawn bow. */
	public static int arms(Villager villager) {
		Worker worker = villager.getAttached(WORKER);
		ItemStack held = villager.getMainHandItem();
		return worker == null || worker.job() != Job.DEFENDER || !Watch.isWeapon(held) ? 0 : !Watch.isBow(held) ? 1 : villager.isAggressive() ? 3 : 2;
	}

	/** A player has told a dragon to stay where it is. */
	public static void stays(ServerPlayer player, net.livingseasons.dragon.Dragon dragon) {
		Roost.stays(player, dragon);
	}

	static java.util.stream.Stream<Hand> hands() {
		return HANDS.values().stream();
	}

	/** Whether a block belongs to something that builders of a village are putting up. */
	public static boolean isBuilding(MinecraftServer server, String town, BlockPos pos) {
		return Builds.isSite(server, town, pos);
	}

	/** Where builders are at work. */
	public static List<BoundingBox> sites(MinecraftServer server, String town) {
		return Plot.of(server, town).stream().map(Plot::box).toList();
	}

	/** The buildings that a village has because of its desk, its mines and its smithy. */
	public static java.util.Set<net.livingseasons.worldgen.villages.Blueprint.Model> has(MinecraftServer server, String town) {
		return Builds.has(server, town);
	}

	static List<Villager> workers(ServerLevel level, String town) {
		return HomeVillages.people(level.getServer(), town).stream().filter(v -> v.hasAttached(WORKER)).toList();
	}

	/** Where a village works, so that these places stay awake with it. */
	public static List<BoundingBox> places(String town, MinecraftServer server) {
		Works works = Works.of(server, town);
		List<BoundingBox> out = new ArrayList<>();
		works.desk().ifPresent(desk -> out.add(new BoundingBox(desk).inflatedBy(Store.REACH)));
		works.posts().forEach(post -> out.add(new BoundingBox(post.pos()).inflatedBy(post.radius())));
		Plot.of(server, town).forEach(plot -> out.add(plot.box().inflatedBy(3)));
		return out;
	}

	/** Once a day the players hear what is missing. */
	private static void news(MinecraftServer server, String town) {
		List<ServerPlayer> players = HomeVillages.residents(server, town);
		Town at = Towns.get(server, town);
		ServerLevel level = at == null ? null : server.getLevel(at.dimension());
		long today = Villages.today(server);
		Works works = Works.of(server, town);
		if (players.isEmpty() || level == null || works.told() == today || level.getOverworldClockTime() % 24000 < 1500) {
			return;
		}
		Store store = Store.of(level, works);
		List<Villager> workers = workers(level, town);
		if (store == null || workers.isEmpty()) {
			return;
		}
		works.tell(today).save(server);
		int days = store.meals() / workers.size();
		players.forEach(p -> Deeds.max(p, "max/stock", store.all()));
		if (VillagerConfig.INSTANCE.workersEat && days < 2) {
			tell(players, Component.translatable("livingseasons.work.low_food", at.name()));
		}
		Component waits = workers.stream().anyMatch(v -> v.getAttachedOrThrow(WORKER).job() == Job.BUILDER) ? Builds.waits(level, town) : null;
		if (waits != null) {
			tell(players, Component.translatable("livingseasons.work.builders_wait", waits));
		}
		if (store.free() < 6) {
			tell(players, Component.translatable("livingseasons.work.nearly_full", at.name()));
		}
		List<Component> missing = works.orders().entrySet().stream().filter(o -> store.count(o.getKey()) < o.getValue() / 2).limit(4).map(o -> o.getKey().getName(new ItemStack(o.getKey()))).toList();
		if (!missing.isEmpty() && workers.stream().anyMatch(v -> v.getAttachedOrThrow(WORKER).job() == Job.STOREKEEPER)) {
			tell(players, Component.translatable("livingseasons.work.missing", net.minecraft.network.chat.ComponentUtils.formatList(missing, Component.literal(", "))));
		}
	}

	private static void tell(List<ServerPlayer> players, Component what) {
		players.forEach(p -> p.sendSystemMessage(what.copy().withStyle(ChatFormatting.GOLD)));
	}

	static void smith(Hand hand, String what) {
		HomeVillages.residents(hand.level.getServer(), hand.town()).forEach(p -> Deeds.event(p, "work", what, 1));
	}

	static void brought(Hand hand, int count) {
		if (count > 0) {
			HomeVillages.residents(hand.level.getServer(), hand.town()).forEach(p -> Deeds.event(p, "goods", hand.me().job().getSerializedName(), count));
		}
	}

	/** Something is about to be put away. Tells the players if an order is complete with it. */
	static void watchOrders(Hand hand, Store store, Runnable put) {
		Works works = hand.works();
		Map<Item, Integer> before = new HashMap<>();
		works.orders().forEach((item, want) -> before.put(item, store.count(item)));
		put.run();
		works.orders().forEach((item, want) -> {
			if (before.get(item) < want && store.count(item) >= want) {
				HomeVillages.residents(hand.level.getServer(), hand.town()).forEach(p -> Deeds.event(p, "work", "order", 1));
			}
		});
	}

	// --- Hiring ---

	/** Whether a player lives in the village that someone belongs to. */
	private static boolean isOwn(ServerPlayer player, Villager villager) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		Person person = People.of(villager);
		return lives != null && person != null && person.home().equals(lives.town());
	}

	private static Step step(ServerPlayer player) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		Town town = lives == null ? null : Towns.get(player.level().getServer(), lives.town());
		return town == null ? Step.CAMP : Step.of(player.level(), town);
	}

	private static List<Integer> open(ServerPlayer player) {
		Step step = step(player);
		return Arrays.stream(Job.values()).filter(j -> player.isCreative() || step.compareTo(j.from) >= 0).map(Job::ordinal).toList();
	}

	private static List<ItemStack> gear(Villager villager) {
		List<ItemStack> all = new ArrayList<>(villager.getAttachedOrElse(BAG, List.of()));
		all.add(villager.getAttachedOrElse(TOOL, ItemStack.EMPTY));
		return all.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
	}

	/** They stop working, and the player gets back what they carry. What they have learned is not lost: it stays with them. */
	public static void dismiss(ServerPlayer player, Villager villager) {
		if (!villager.hasAttached(WORKER)) {
			return;
		}
		Hand hand = HANDS.remove(villager);
		if (hand != null) {
			hand.stop("rest");
		}
		List<ItemStack> back = new ArrayList<>(gear(villager));
		for (EquipmentSlot slot : WORN) {
			back.add(villager.getItemBySlot(slot).copy());
			villager.setItemSlot(slot, ItemStack.EMPTY);
		}
		back.forEach(stack -> give(player, stack));
		villager.setAttached(LEARNED, villager.getAttachedOrThrow(WORKER));
		villager.removeAttached(WORKER);
		villager.removeAttached(TOOL);
		villager.removeAttached(BAG);
	}

	/** What a villager works as, or null. */
	public static @Nullable Job job(Villager villager) {
		Worker me = villager.getAttached(WORKER);
		return me == null ? null : me.job();
	}

	/** Whether someone does something for the village right now, and should not be called away. */
	public static boolean isWorking(Villager villager) {
		return villager.hasAttached(WORKER) && villager.getBrain().isActive(Hand.LABOR);
	}

	/** Someone knows something of a job before they have ever had one. */
	public static void teach(Villager villager, Job best, Map<Job, Integer> xp) {
		if (!villager.hasAttached(WORKER) && !villager.hasAttached(LEARNED)) {
			villager.setAttached(LEARNED, new Worker(best, Map.copyOf(xp), false, -1));
		}
	}

	/** What it costs to hire someone. Those who grew up here ask for nothing. */
	private static int price(Villager villager) {
		return net.livingseasons.people.Families.isRaised(villager) ? 0 : VillagerConfig.INSTANCE.workerPrice;
	}

	/** What someone learned who doesn't work any more. */
	private static final AttachmentType<Worker> LEARNED = AttachmentRegistry.<Worker>create(LivingSeasons.id("worker_learned"), b -> b.persistent(Worker.CODEC));

	static void give(ServerPlayer player, ItemStack stack) {
		if (!stack.isEmpty() && !player.getInventory().add(stack)) {
			player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
		}
	}

	/** They stay where they are for a moment, because a player looks at their page. */
	public static void hold(Villager villager) {
		HELD.put(villager, villager.level().getGameTime() + 60);
	}

	/** Whether a player looks at their page. Nobody waits for that when there is danger. */
	static boolean isHeld(Villager villager) {
		return HELD.getOrDefault(villager, 0L) > villager.level().getGameTime() && !villager.getBrain().isActive(Activity.PANIC);
	}

	static void stand(Villager villager) {
		villager.getNavigation().stop();
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
	}

	private static void askedWorker(ServerPlayer player, WorkerAsk ask) {
		if (!player.isAlive() || player.isSpectator() || !(player.level().getEntity(ask.villager()) instanceof Villager villager) || !villager.isAlive() || villager.isBaby() || villager.distanceTo(player) > REACH
			|| !isOwn(player, villager) || !VillagerConfig.INSTANCE.workers) {
			return;
		}
		Inventory bag = player.getInventory();
		switch (ask.wish()) {
			case HIRE -> hire(player, villager, ask.number());
			case DISMISS -> dismiss(player, villager);
			case GIVE -> {
				if (ask.number() >= 0 && ask.number() < Inventory.INVENTORY_SIZE && villager.hasAttached(WORKER)) {
					equip(player, villager, bag, ask.number());
				}
			}
			case TAKE -> {
				if (ask.number() == 0) {
					give(player, villager.getAttachedOrElse(TOOL, ItemStack.EMPTY).copy());
					villager.removeAttached(TOOL);
				} else if (ask.number() > 0 && ask.number() <= WORN.length) {
					EquipmentSlot slot = WORN[ask.number() - 1];
					give(player, villager.getItemBySlot(slot).copy());
					villager.setItemSlot(slot, ItemStack.EMPTY);
				}
			}
			default -> {
			}
		}
		openWorker(player, villager);
	}

	private static String refuse(ServerPlayer player, Villager villager) {
		Person person = People.of(villager);
		if (villager.hasAttached(WORKER)) {
			return "";
		}
		return workers(player.level(), person.home()).size() >= VillagerConfig.INSTANCE.mostWorkers ? "enough" : Person.feeling(person.mood()) == 0 ? "sad"
			: !player.isCreative() && player.getInventory().countItem(Items.EMERALD) < price(villager) ? "emeralds" : "";
	}

	private static void hire(ServerPlayer player, Villager villager, int number) {
		if (number < 0 || number >= Job.values().length || !open(player).contains(number) || !refuse(player, villager).isEmpty()) {
			return;
		}
		Job job = Job.values()[number];
		Worker now = villager.getAttached(WORKER);
		if (now != null) {
			if (now.job() != job) {
				Hand hand = HANDS.remove(villager);
				if (hand != null) {
					hand.stop("rest");
				}
				villager.setAttached(WORKER, now.does(job));
			}
		} else {
			if (!player.isCreative() && price(villager) > 0) {
				player.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), false, price(villager), player.inventoryMenu.getCraftSlots());
			}
			Worker before = villager.getAttached(LEARNED);
			villager.setAttached(WORKER, before != null ? before.does(job) : new Worker(job, Map.of(), false, Villages.today(player.level().getServer())));
			villager.removeAttached(LEARNED);
			villager.playSound(SoundEvents.VILLAGER_YES, 1, villager.getVoicePitch());
			player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY(1), villager.getZ(), 12, 0.4, 0.5, 0.4, 0);
			Deeds.event(player, "work", "hire", 1);
			Deeds.max(player, "max/workers", workers(player.level(), People.of(villager).home()).size());
		}
		Deeds.event(player, "hired", job.getSerializedName(), 1);
		if (job == Job.DEFENDER) {
			Deeds.max(player, "max/defenders", (int) workers(player.level(), People.of(villager).home()).stream().filter(v -> v.getAttachedOrThrow(WORKER).job() == Job.DEFENDER).count());
		}
		// The first one of a kind brings the sign for the place where they will work.
		Works works = Works.of(player.level().getServer(), People.of(villager).home());
		if (job == Job.BUILDER) {
			if (player.getInventory().countItem(Builds.BOOK) == 0) {
				give(player, new ItemStack(Builds.BOOK));
				player.sendSystemMessage(Component.translatable("livingseasons.build.gift", People.of(villager).name()).withStyle(ChatFormatting.GOLD));
			}
		} else if (job == Job.DEFENDER) {
			// They bring a bow of their own.
			if (villager.getAttachedOrElse(TOOL, ItemStack.EMPTY).isEmpty() || !job.isTool(villager.getAttachedOrThrow(TOOL))) {
				give(player, villager.getAttachedOrElse(TOOL, ItemStack.EMPTY).copy());
				villager.setAttached(TOOL, new ItemStack(Items.BOW));
			}
		} else if (job != Job.STOREKEEPER && works.posts().stream().noneMatch(p -> p.job() == job) && player.getInventory().countItem(POST.asItem()) == 0) {
			give(player, new ItemStack(POST));
			player.sendSystemMessage(Component.translatable("livingseasons.work.post_gift", People.of(villager).name()).withStyle(ChatFormatting.GOLD));
		}
	}

	private static void equip(ServerPlayer player, Villager villager, Inventory bag, int place) {
		ItemStack stack = bag.getItem(place);
		Job job = villager.getAttachedOrThrow(WORKER).job();
		if (job.isTool(stack)) {
			ItemStack old = villager.getAttachedOrElse(TOOL, ItemStack.EMPTY).copy();
			villager.setAttached(TOOL, stack.split(1));
			if (villager.getAttachedOrThrow(TOOL).is(net.minecraft.world.item.Items.DIAMOND_AXE) || villager.getAttachedOrThrow(TOOL).is(Items.DIAMOND_HOE)) {
				Deeds.event(player, "work", "diamond", 1);
			}
			Deeds.event(player, "work", "tool", 1);
			bag.setChanged();
			give(player, old);
		} else {
			EquipmentSlot slot = villager.getEquipmentSlotForItem(stack);
			if (stack.isEmpty() || !Arrays.asList(WORN).contains(slot)) {
				return;
			}
			ItemStack old = villager.getItemBySlot(slot).copy();
			villager.setItemSlot(slot, stack.split(1));
			villager.setGuaranteedDrop(slot);
			bag.setChanged();
			give(player, old);
			if (Arrays.stream(WORN).noneMatch(s -> villager.getItemBySlot(s).isEmpty())) {
				Deeds.event(player, "work", "armor", 1);
			}
		}
		People.cheer(villager, 1);
		villager.playSound(SoundEvents.ARMOR_EQUIP_GENERIC.value(), 1, 1);
	}

	private static void openWorker(ServerPlayer player, Villager villager) {
		hold(villager);
		Worker worker = villager.getAttached(WORKER), known = worker != null ? worker : villager.getAttached(LEARNED);
		List<ItemStack> gear = new ArrayList<>();
		gear.add(villager.getAttachedOrElse(TOOL, ItemStack.EMPTY));
		for (EquipmentSlot slot : WORN) {
			gear.add(villager.getItemBySlot(slot));
		}
		send(player, new WorkerPage(villager.getId(), worker != null, known == null ? Job.FARMER : known.job(), worker != null && worker.hungry(), price(villager), open(player), gear,
			Arrays.stream(Job.values()).map(j -> known == null ? 0 : known.xp(j)).toList(), doing(villager), refuse(player, villager)));
	}

	static void send(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload page) {
		if (ServerPlayNetworking.canSend(player, page.type())) {
			ServerPlayNetworking.send(player, page);
		}
	}

	// --- The storehouse ---

	private static void refuse(ServerPlayer player, String why) {
		player.sendSystemMessage(Component.translatable("livingseasons.work." + why).withStyle(ChatFormatting.RED), true);
	}

	/** Whether something here can belong to the village where a player lives. */
	static boolean isInReach(ServerPlayer player, BlockPos pos) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		MinecraftServer server = player.level().getServer();
		Town town = lives == null ? null : Towns.get(server, lives.town());
		BoundingBox land = town == null ? null : HomeVillages.land(server, town.id());
		int far = HomeVillages.FIELDS - 32;
		return land != null && town.dimension() == player.level().dimension() && pos.getX() >= land.minX() - far && pos.getX() <= land.maxX() + far && pos.getZ() >= land.minZ() - far && pos.getZ() <= land.maxZ() + far;
	}

	static void placedDesk(ServerPlayer player, BlockPos pos, boolean tell) {
		if (!isInReach(player, pos)) {
			refuse(player, "not_home");
			return;
		}
		MinecraftServer server = player.level().getServer();
		Works.of(server, HomeVillages.of(player).town()).at(pos.immutable()).save(server);
		Deeds.event(player, "work", "desk", 1);
		if (tell) {
			player.sendSystemMessage(Component.translatable("livingseasons.work.desk").withStyle(ChatFormatting.GOLD));
		}
	}

	static void useDesk(ServerPlayer player, BlockPos pos) {
		if (!isInReach(player, pos)) {
			refuse(player, HomeVillages.of(player) == null ? "no_home" : "not_home");
			return;
		}
		Works works = Works.of(player.level().getServer(), HomeVillages.of(player).town());
		if (!works.desk().map(pos::equals).orElse(false)) {
			placedDesk(player, pos, false);
		}
		openStore(player);
	}

	/** The storehouse of a player's home, as far as they can use it from where they are, or null. Tells them why not. */
	private static @Nullable Store reachable(ServerPlayer player) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		if (lives == null || !player.isAlive() || player.isSpectator()) {
			return null;
		}
		Town town = Towns.get(player.level().getServer(), lives.town());
		Store store = town == null || town.dimension() != player.level().dimension() ? null : Store.of(player.level(), Works.of(player.level().getServer(), lives.town()));
		if (store == null) {
			refuse(player, "no_store");
			return null;
		}
		if (store.desk.closerThan(player.blockPosition(), NEAR_DESK) || isInReach(player, player.blockPosition()) && workers(player.level(), lives.town()).stream().anyMatch(v -> v.getAttachedOrThrow(WORKER).job() == Job.STOREKEEPER)) {
			return store;
		}
		refuse(player, "too_far");
		return null;
	}

	private static void openStore(ServerPlayer player) {
		Store store = reachable(player);
		if (store == null) {
			return;
		}
		store.refresh();
		String town = HomeVillages.of(player).town();
		int eaters = workers(player.level(), town).size();
		List<WorkPayloads.Stock> all = store.stock().stream().limit(2000).map(s -> new WorkPayloads.Stock(s.one(), s.count())).toList();
		Deeds.max(player, "max/stock", store.all());
		send(player, new StorePage(HomeVillages.of(player).name(), all, store.free(), store.slots(), eaters == 0 || !VillagerConfig.INSTANCE.workersEat ? -1 : store.meals() / eaters));
	}

	private static void askedStore(ServerPlayer player, StoreAsk ask) {
		if (ask.wish() == StoreAsk.Wish.OPEN) {
			openStore(player);
			return;
		}
		Store store = reachable(player);
		if (store == null) {
			return;
		}
		Inventory bag = player.getInventory();
		switch (ask.wish()) {
			case TAKE -> {
				// Never more than there is room for.
				int most = Math.clamp(ask.count(), 1, 64 * 36);
				while (most > 0) {
					ItemStack got = store.take(s -> ItemStack.isSameItemSameComponents(s, ask.what()), Math.min(most, ask.what().getMaxStackSize()));
					if (got.isEmpty()) {
						break;
					}
					most -= got.getCount();
					if (!bag.add(got) || !got.isEmpty()) {
						store.put(got);
						give(player, got);
						break;
					}
				}
				Deeds.event(player, "store", "take", 1);
			}
			case PUT -> {
				if (ask.count() >= 0 && ask.count() < Inventory.INVENTORY_SIZE) {
					store.put(bag.getItem(ask.count()));
					bag.setChanged();
				}
			}
			case PUT_ALL -> {
				for (int i = Inventory.getSelectionSize(); i < Inventory.INVENTORY_SIZE; i++) {
					ItemStack stack = bag.getItem(i);
					if (!stack.isEmpty() && store.count(stack.getItem()) > 0) {
						store.put(stack);
					}
				}
				bag.setChanged();
			}
			default -> {
			}
		}
		openStore(player);
	}

	// --- The board ---

	private static void askedBoard(ServerPlayer player, BoardAsk ask) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		MinecraftServer server = player.level().getServer();
		if (lives == null) {
			refuse(player, "no_home");
			return;
		}
		Works works = Works.of(server, lives.town());
		if (ask.want() >= 0 && Goods.bringer(ask.item()) != null && (works.orders().size() < 40 || ask.want() == 0 || works.orders().containsKey(ask.item()))) {
			works = works.order(ask.item(), Math.min(ask.want(), 4096)).save(server);
			if (ask.want() > 0) {
				Deeds.event(player, "work", "ordered", 1);
			}
		}
		Town town = Towns.get(server, lives.town());
		ServerLevel level = town == null ? null : server.getLevel(town.dimension());
		if (level == null) {
			return;
		}
		Store store = Store.of(level, works);
		List<BoardPage.Order> orders = new ArrayList<>();
		for (Job job : Job.values()) {
			for (Item item : Goods.of(job)) {
				orders.add(new BoardPage.Order(item, store == null ? 0 : store.count(item), works.orders().getOrDefault(item, 0), job));
			}
		}
		List<Villager> workers = workers(level, lives.town());
		int meals = store == null || workers.isEmpty() ? -1 : store.meals() / workers.size();
		send(player, new BoardPage(lives.name(), store != null, meals, orders, workers.stream().sorted(java.util.Comparator.comparing(v -> v.getAttachedOrThrow(WORKER).job())).limit(200).map(v -> {
			Person p = People.of(v);
			Worker w = v.getAttachedOrThrow(WORKER);
			return new BoardPage.Someone(v.getId(), p.fullName(), p.woman(), p.look(), w.job(), w.rank(w.job()), doing(v));
		}).toList()));
	}

	// --- Posts ---

	static void placedPost(ServerPlayer player, BlockPos pos) {
		if (!isInReach(player, pos)) {
			refuse(player, HomeVillages.of(player) == null ? "no_home" : "not_home");
			return;
		}
		MinecraftServer server = player.level().getServer();
		Works works = Works.of(server, HomeVillages.of(player).town());
		// For whoever has no place to work yet.
		Job job = works.mine(pos) != null ? Job.MINER : workers(player.level(), works.town()).stream().map(v -> v.getAttachedOrThrow(WORKER).job()).filter(j -> j != Job.STOREKEEPER && j != Job.MINER && j != Job.BUILDER && works.posts().stream().noneMatch(p -> p.job() == j))
			.findFirst().orElse(Job.FARMER);
		change(player, works, new Post(pos.immutable(), job, 8, job != Job.FARMER));
		Deeds.event(player, "work", "post", 1);
		openPost(player, pos);
	}

	/** A mine or a smithy stands: its post is there already. */
	static void built(ServerPlayer player, BlockPos post, Job job, @Nullable Mine mine) {
		Works works = Works.of(player.level().getServer(), HomeVillages.of(player).town());
		change(player, mine == null ? works : works.with(mine), new Post(post.immutable(), job, job.widest, true));
	}

	private static void change(ServerPlayer player, Works works, Post post) {
		works.with(post).save(player.level().getServer());
		var state = player.level().getBlockState(post.pos());
		if (state.is(POST) && state.getValue(WorkPostBlock.JOB) != post.job()) {
			player.level().setBlock(post.pos(), state.setValue(WorkPostBlock.JOB, post.job()), Block.UPDATE_CLIENTS);
		}
		BORDERS.put(player, new Border(post, player.level().getGameTime() + 200));
	}

	static void openPost(ServerPlayer player, BlockPos pos) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		if (!isInReach(player, pos)) {
			refuse(player, lives == null ? "no_home" : "not_home");
			return;
		}
		Works works = Works.of(player.level().getServer(), lives.town());
		Post post = works.post(pos);
		if (post == null) {
			placedPost(player, pos);
			return;
		}
		BORDERS.put(player, new Border(post, player.level().getGameTime() + 200));
		Mine mine = works.mine(pos);
		int[] dug = mine == null ? new int[] {-1, 0, 0} : new int[] {mine.depth(), mine.finished(), mine.levels(player.level())};
		send(player, new PostPage(pos, post.job(), post.radius(), post.grow(), dug[0], dug[1], dug[2], workers(player.level(), lives.town()).stream().filter(v -> v.getAttachedOrThrow(WORKER).job() == post.job())
			.map(v -> People.of(v).fullName()).limit(30).toList()));
	}

	private static void askedPost(ServerPlayer player, PostAsk ask) {
		if (!player.isAlive() || player.isSpectator() || !ask.pos().closerThan(player.blockPosition(), 12) || !isInReach(player, ask.pos()) || !player.level().getBlockState(ask.pos()).is(POST) || ask.job() == Job.STOREKEEPER || ask.job() == Job.BUILDER) {
			return;
		}
		Works works = Works.of(player.level().getServer(), HomeVillages.of(player).town());
		// A mine is only for miners, and there is nothing for them anywhere else.
		if (works.mine(ask.pos()) != null != (ask.job() == Job.MINER)) {
			return;
		}
		change(player, works, new Post(ask.pos(), ask.job(), Math.clamp(ask.radius(), 4, ask.job().widest), ask.grow()));
		openPost(player, ask.pos());
	}

	static void removedPost(ServerLevel level, BlockPos pos) {
		if (level.getBlockState(pos).is(POST)) {
			return;
		}
		for (String town : HomeVillages.all(level.getServer())) {
			Works works = Works.of(level.getServer(), town);
			if (works.post(pos) != null) {
				works.without(pos).save(level.getServer());
			}
		}
	}

	/** Sparks along the edge of a place, for the player who has just looked at its post. */
	private static void borders() {
		BORDERS.entrySet().removeIf(e -> e.getKey().isRemoved() || e.getValue().until() < e.getKey().level().getGameTime());
		BORDERS.forEach((player, border) -> {
			Post post = border.post();
			ServerLevel level = player.level();
			int r = post.radius();
			for (int i = -r; i <= r + 1; i += 2) {
				for (int[] at : new int[][] {{i, -r}, {i, r + 1}, {-r, i}, {r + 1, i}}) {
					int x = post.pos().getX() + at[0], z = post.pos().getZ() + at[1];
					if (level.isLoaded(new BlockPos(x, post.pos().getY(), z))) {
						double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 0.4;
						level.sendParticles(player, ParticleTypes.END_ROD, true, true, x, y, z, 1, 0, 0.15, 0, 0);
					}
				}
			}
		});
	}

	/** What someone does right now. */
	public static Component doing(Villager villager) {
		Component away = Errands.doing(villager);
		Hand hand = HANDS.get(villager);
		return away != null ? away : hand == null ? Component.translatable("livingseasons.doing.rest") : hand.doing;
	}
}
