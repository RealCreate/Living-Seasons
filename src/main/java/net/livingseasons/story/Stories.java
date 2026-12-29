package net.livingseasons.story;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.BandPayloads;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Role;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneDrops;
import net.livingseasons.challenges.Challenges;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Danger;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Trial;
import net.livingseasons.story.StoryBook.Chapter;
import net.livingseasons.story.StoryBook.Kind;
import net.livingseasons.story.StoryBook.Step;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.livingseasons.warband.Warbands;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Stop;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Leads every player through the {@link StoryBook}. */
public final class Stories {
	public static final AttachmentType<Story> STORY = AttachmentRegistry.<Story>create(LivingSeasons.id("story"), b -> b
		.persistent(Story.CODEC).copyOnDeath().initializer(() -> Story.BEGIN).syncWith(Story.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	/** How far along the roads people have heard of someone, and how far from there a player may go before they ask again. */
	private static final int HEARSAY = 700;
	private static final int TOO_FAR = 3000;

	/** What does not have to outlive the server. */
	private static final class Search {
		/** The one to find, once they stand in the village. */
		@Nullable Ally waiting;
		@Nullable CompletableFuture<List<Trip>> asked;
		boolean askedHere;
		int nothingThere;
		int greeted;
	}

	private static final Map<UUID, Search> SEARCHES = new HashMap<>();

	private Stories() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % 20 == 7 && !player.isSpectator() && player.isAlive() && BandConfig.INSTANCE.story) {
					look(player);
				}
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Search search = SEARCHES.remove(handler.player.getUUID());
			if (search != null && search.waiting != null) {
				search.waiting.discard();
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SEARCHES.clear());
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("story").requires(Compat.operators())
			.then(Commands.literal("chapter").then(Commands.argument("player", EntityArgument.player()).then(Commands.argument("number", Compat.integer(1, StoryBook.CHAPTERS.size() + 1)).executes(c -> {
				ServerPlayer player = EntityArgument.getPlayer(c, "player");
				set(player, new Story(Compat.getInteger(c, "number") - 1, 0, 0, "", java.util.Optional.empty()));
				tellStep(player);
				return 1;
			}))))
			.then(Commands.literal("next").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				advance(EntityArgument.getPlayer(c, "player"));
				return 1;
			})))));
	}

	public static Story of(Player player) {
		return player.getAttachedOrElse(STORY, Story.BEGIN);
	}

	public static int chaptersDone(Player player) {
		return of(player).chapter();
	}

	private static void set(ServerPlayer player, Story story) {
		player.setAttached(STORY, story);
	}

	private static @Nullable Step step(ServerPlayer player, Kind kind) {
		Step step = BandConfig.INSTANCE.story ? of(player).what() : null;
		return step != null && step.kind() == kind ? step : null;
	}

	static Component text(Story story) {
		Chapter chapter = story.now();
		return chapter == null ? Component.translatable("livingseasons.story.over") : Component.translatable("livingseasons.story." + chapter.id() + "." + (story.step() + 1));
	}

	public static void news(ServerPlayer player, String title, String text, String name, Sign sign) {
		if (ServerPlayNetworking.canSend(player, BandPayloads.News.TYPE)) {
			ServerPlayNetworking.send(player, new BandPayloads.News(title, text, name, sign));
		}
	}

	private static void tellStep(ServerPlayer player) {
		Story story = of(player);
		Chapter chapter = story.now();
		if (chapter != null) {
			news(player, "livingseasons.story." + chapter.id(), "livingseasons.story." + chapter.id() + "." + (story.step() + 1), "", Sign.STORY);
		}
	}

	// --- Every second ---

	private static void look(ServerPlayer player) {
		Story story = of(player);
		Step step = story.what();
		Search search = SEARCHES.computeIfAbsent(player.getUUID(), u -> new Search());
		if (step == null) {
			return;
		}
		if (search.greeted < 8 && ++search.greeted == 8) {
			tellStep(player); // a reminder for everyone who comes into the game
		}
		ServerLevel level = player.level();
		switch (step.kind()) {
			case VILLAGE -> {
				if (Towns.at(level, player.blockPosition()) != null) {
					count(player, 1);
				}
			}
			case FIND -> find(player, story, step, search);
			case RECRUIT -> {
				int have = (int) Math.min(step.amount(), Bands.of(player).soldiers());
				if (have >= step.amount()) {
					advance(player);
				} else if (have != story.progress()) {
					set(player, story.at(have));
				}
			}
			case NETHER -> {
				if (level.dimension() == Level.NETHER) {
					count(player, 1);
				}
			}
			case END -> {
				if (level.dimension() == Level.END) {
					count(player, 1);
				}
			}
			case DRAGON -> {
				// Also for those who had beaten it before they came this far.
				if (player.getStats().getValue(Stats.ENTITY_KILLED.get(EntityTypes.ENDER_DRAGON)) > 0) {
					count(player, 1);
				}
			}
			case ARMY -> Warbands.forStory(player, step.danger());
			default -> {
			}
		}
	}

	private static void find(ServerPlayer player, Story story, Step step, Search search) {
		ServerLevel level = player.level();
		Role who = story.now().who();
		if (who == null || level.dimension() != Level.OVERWORLD) {
			return;
		}
		if (Bands.of(player).companion(who) != null) {
			advance(player);
			return;
		}
		if (search.waiting != null && !search.waiting.isRemoved()) {
			return;
		}
		search.waiting = null;
		Town town = Towns.at(level, player.blockPosition());
		if (town == null || !anyVillage(story)) {
			whereabouts(player, story, step, search);
			story = of(player);
		}
		if (town == null || !isThere(story, step, level, town)) {
			// A village that people spoke of, but that is not where it should be.
			Story.Target target = story.target().orElse(null);
			if (target != null && town == null && level.isLoaded(target.pos()) && Math.hypot(target.pos().getX() - player.getX(), target.pos().getZ() - player.getZ()) < 24 && ++search.nothingThere > 5) {
				set(player, story.towards(null));
				search.askedHere = true;
			}
			return;
		}
		search.nothingThere = 0;
		BlockPos at = square(level, player, town);
		if (at == null) {
			return;
		}
		Ally ally = Bands.place(player, who, at);
		if (ally != null) {
			ally.setGlowingTag(true);
			search.waiting = ally;
			news(player, "livingseasons.story.here", "livingseasons.band." + who.getSerializedName(), town.name(), Sign.FRIEND);
		}
	}

	/** The very first companion waits in whatever village a player comes to. */
	private static boolean anyVillage(Story story) {
		return story.chapter() == 0;
	}

	private static boolean isThere(Story story, Step step, ServerLevel level, Town town) {
		if (anyVillage(story)) {
			return true;
		}
		if (story.target().isPresent()) {
			return story.target().get().id().equals(town.id());
		}
		return !town.id().equals(story.town()) && Danger.level(level, town.center()) >= danger(step);
	}

	/** Without danger by distance, every village will do. */
	private static int danger(Step step) {
		return Danger.on() ? step.danger() : 0;
	}

	/** Listens to what people along the roads say about where someone is. Without roads any other village will do. */
	private static void whereabouts(ServerPlayer player, Story story, Step step, Search search) {
		ServerLevel level = player.level();
		if (story.target().isPresent()) {
			BlockPos pos = story.target().get().pos();
			if (Math.hypot(pos.getX() - player.getX(), pos.getZ() - player.getZ()) > TOO_FAR) {
				set(player, story.towards(null));
			}
			return;
		}
		if (search.asked == null) {
			if (!search.askedHere || player.getRandom().nextInt(30) == 0) {
				search.askedHere = true;
				search.asked = RoadTrips.passing(level, player.getX(), player.getZ(), HEARSAY);
			}
			return;
		}
		if (!search.asked.isDone()) {
			return;
		}
		List<Trip> trips = search.asked.isCompletedExceptionally() ? List.of() : search.asked.join();
		search.asked = null;
		String prefix = level.dimension().identifier() + "/";
		trips.stream().flatMap(t -> Stream.of(t.from(), t.to()))
			.filter(s -> !(prefix + s.chunkX() + "," + s.chunkZ()).equals(story.town()) && Danger.level(level, s.x(), s.z()) >= danger(step))
			.filter(s -> Math.hypot(s.x() - player.getX(), s.z() - player.getZ()) > 120)
			// Rather one that they have never been to.
			.min(Comparator.<Stop>comparingDouble(s -> Math.hypot(s.x() - player.getX(), s.z() - player.getZ()) + (Villages.renown(player).get(prefix + s.chunkX() + "," + s.chunkZ()) != null ? 5000 : 0)))
			.ifPresent(s -> set(player, story.towards(new Story.Target(prefix + s.chunkX() + "," + s.chunkZ(), new BlockPos(s.x(), 64, s.z())))));
	}

	/** What people in a village know about whom, or what, this player is looking for. */
	public static Component hearsay(ServerPlayer player) {
		Story story = of(player);
		Chapter chapter = story.now();
		Step step = story.what();
		if (!BandConfig.INSTANCE.story || chapter == null || step == null) {
			return Component.translatable("livingseasons.talk.news.none");
		}
		if (step.kind() != Kind.FIND || chapter.who() == null) {
			return Component.translatable("livingseasons.talk.news.task", text(story));
		}
		Component who = chapter.who().title();
		Search search = SEARCHES.get(player.getUUID());
		if (search != null && search.waiting != null && !search.waiting.isRemoved()) {
			Ally ally = search.waiting;
			return Component.translatable("livingseasons.talk.news.here", who, Math.max(1, Math.round(ally.distanceTo(player))), way(player, ally.getX(), ally.getZ()));
		}
		if (story.target().isPresent()) {
			BlockPos at = story.target().get().pos();
			Town town = Towns.get(player.level().getServer(), story.target().get().id());
			long far = Math.max(10, Math.round(Math.hypot(at.getX() - player.getX(), at.getZ() - player.getZ()) / 10) * 10);
			return town == null ? Component.translatable("livingseasons.talk.news.there", who, far, way(player, at.getX(), at.getZ()))
				: Component.translatable("livingseasons.talk.news.town", who, town.name(), far, way(player, at.getX(), at.getZ()));
		}
		return Component.translatable(step.danger() > 0 ? "livingseasons.talk.news.far" : "livingseasons.talk.news.next", who);
	}

	private static Component way(ServerPlayer player, double x, double z) {
		String[] ways = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
		double turn = Math.toDegrees(Math.atan2(x - player.getX(), player.getZ() - z));
		return Component.translatable("livingseasons.way." + ways[Math.floorMod(Math.round((float) turn / 45), 8)]);
	}

	/** Beside someone who is out in the open, or on the square. */
	private static @Nullable BlockPos square(ServerLevel level, ServerPlayer player, Town town) {
		BlockPos center = town.center();
		Villager near = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(48, 24, 48), v -> level.canSeeSky(v.blockPosition()) && Towns.at(level, v.blockPosition()) != null).stream()
			.min(Comparator.comparingDouble(v -> v.distanceToSqr(center.getX(), v.getY(), center.getZ()))).orElse(null);
		if (near != null) {
			return near.blockPosition();
		}
		if (level.isLoaded(center) && level.isPositionEntityTicking(center) && center.closerToCenterThan(player.position().multiply(1, 0, 1).add(0, center.getY(), 0), 64)) {
			for (int i = 0; i < 12; i++) {
				BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.offset(player.getRandom().nextInt(25) - 12, 0, player.getRandom().nextInt(25) - 12));
				if (Math.abs(at.getY() - player.getY()) < 5) {
					return at;
				}
			}
			return player.blockPosition();
		}
		return null;
	}

	// --- What happens ---

	private static void count(ServerPlayer player, int more) {
		Story story = of(player);
		Step step = story.what();
		if (step == null) {
			return;
		}
		int now = Math.min(step.amount(), story.progress() + more);
		if (now >= step.amount()) {
			advance(player);
		} else {
			set(player, story.at(now));
		}
	}

	private static void advance(ServerPlayer player) {
		Story before = of(player);
		Chapter chapter = before.now();
		if (chapter == null) {
			return;
		}
		Search search = SEARCHES.computeIfAbsent(player.getUUID(), u -> new Search());
		if (search.waiting != null && search.waiting.isWaiting()) {
			search.waiting.discard();
		}
		search.waiting = null;
		search.asked = null;
		search.askedHere = false;
		search.nothingThere = 0;
		Town town = player.level().dimension() == Level.OVERWORLD ? Towns.at(player.level(), player.blockPosition()) : null;
		Story after = before.next(town == null ? before.town() : town.id());
		set(player, after);
		if (after.chapter() != before.chapter()) {
			reward(player, chapter);
			Deeds.event(player, "story", chapter.id(), 1);
			news(player, "livingseasons.story.done", "livingseasons.story." + chapter.id(), "", Sign.DONE);
			player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1);
			Bands.teach(player, m -> 20);
			Lore.say(player, chapter);
		} else {
			player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
		}
		tellStep(player);
	}

	private static void reward(ServerPlayer player, Chapter chapter) {
		for (String line : chapter.rewards()) {
			give(player, reward(player.level(), player, line));
		}
	}

	public static void give(ServerPlayer player, List<ItemStack> stacks) {
		stacks.stream().filter(s -> !s.isEmpty()).forEach(s -> player.getInventory().placeItemBackInInventory(s, Prediction.SERVER_ONLY));
	}

	/** "emerald x 8", "rune x 2" or "greater x 2" as things to hand over. */
	public static List<ItemStack> reward(ServerLevel level, ServerPlayer player, String line) {
		String[] parts = line.split(" x ");
		int n = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
		boolean greater = parts[0].equals("greater");
		if (greater || parts[0].equals("rune")) {
			if (!RuneConfig.INSTANCE.runes) {
				return List.of(new ItemStack(Items.EXPERIENCE_BOTTLE, n * (greater ? 16 : 6)));
			}
			return Stream.generate(() -> {
				Holder<Enchantment> rune = RuneDrops.random(level, false, player.getRandom());
				return rune == null ? ItemStack.EMPTY : Carving.stack(rune, greater, 1);
			}).limit(n).toList();
		}
		return List.of(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(parts[0])), n));
	}

	/** The player has found someone. */
	public static void met(ServerPlayer player, Ally ally) {
		Step step = step(player, Kind.FIND);
		Role who = of(player).now() == null ? null : of(player).now().who();
		if (step == null || who != ally.role()) {
			ally.discard();
			return;
		}
		Search search = SEARCHES.get(player.getUUID());
		if (search != null) {
			search.waiting = null;
		}
		ally.setGlowingTag(false);
		Bands.join(player, who, ally);
		ally.playSound(SoundEvents.VILLAGER_YES, 1, 1);
		player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, ally.getX(), ally.getY(1), ally.getZ(), 16, 0.4, 0.5, 0.4, 0);
		player.sendSystemMessage(Component.literal("<").append(who.title()).append("> ").append(Component.translatable("livingseasons.band." + who.getSerializedName() + ".hello")));
		news(player, "livingseasons.band." + who.getSerializedName(), "livingseasons.band.joined", "", Sign.FRIEND);
		Deeds.event(player, "companion", who.getSerializedName(), 1);
		if (who == Role.ROWAN) {
			give(player, List.of(new ItemStack(Bands.WAR_HORN)));
		}
		advance(player);
	}

	/** A player speaks to a companion who may be waiting for something. */
	public static boolean gave(ServerPlayer player, Ally ally) {
		Step step = step(player, Kind.BRING);
		if (step == null || of(player).now().who() != ally.role()) {
			return false;
		}
		Inventory inventory = player.getInventory();
		int have = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			have += isPlain(inventory.getItem(i), step) ? inventory.getItem(i).getCount() : 0;
		}
		if (have == 0) {
			return false;
		}
		int left = Math.min(have, step.amount() - of(player).progress());
		int handed = left;
		for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
			ItemStack s = inventory.getItem(i);
			if (isPlain(s, step)) {
				int n = Math.min(left, s.getCount());
				s.shrink(n);
				left -= n;
			}
		}
		inventory.setChanged();
		player.inventoryMenu.broadcastChanges();
		ally.playSound(SoundEvents.VILLAGER_YES, 1, 1);
		int now = of(player).progress() + handed;
		if (now < step.amount()) {
			Bands.say(player, Component.translatable("livingseasons.story.more", now, step.amount()), true);
		}
		count(player, handed);
		return true;
	}

	/** Nobody loses a renamed or otherwise special thing. */
	private static boolean isPlain(ItemStack stack, Step step) {
		return stack.is(step.item()) && stack.getComponentsPatch().isEmpty();
	}

	/** A player finished a quest of a villager. */
	public static void helped(ServerPlayer player) {
		if (step(player, Kind.HELP) != null) {
			count(player, 1);
		}
	}

	public static void recruited(ServerPlayer player) {
		if (step(player, Kind.RECRUIT) != null) {
			look(player);
		}
	}

	/** Something that skills count too. */
	public static void happened(ServerPlayer player, Trial.Kind kind, String key, int amount) {
		Step step = step(player, Kind.DO);
		if (step != null && step.event() == kind && (step.keys().isEmpty() || step.keys().contains(key)) && !player.isCreative()) {
			count(player, amount);
		}
	}

	/** A monster was beaten in a real fight, by the player or by those who are with them. */
	public static void slew(ServerPlayer player, Entity monster) {
		Challenges.slew(player, monster);
		Step step = step(player, Kind.SLAY);
		if (step != null && !player.isCreative() && (step.keys().isEmpty() || step.keys().contains(BuiltInRegistries.ENTITY_TYPE.getKey(monster.getType()).getPath()))
			&& Danger.level(player.level(), monster.blockPosition()) >= danger(step)) {
			count(player, 1);
		}
	}

	/** A player was part of the fight that the Ender Dragon lost. */
	public static void slewDragon(ServerPlayer player) {
		if (step(player, Kind.DRAGON) != null) {
			count(player, 1);
		}
	}

	/** An army was beaten, no matter whose it was: friends who are at the same place in the story get on together. */
	public static void won(ServerPlayer player, boolean warlord) {
		Step step = step(player, Kind.ARMY);
		if (step != null && (warlord || step.danger() == 0)) {
			count(player, 1);
		}
	}
}
