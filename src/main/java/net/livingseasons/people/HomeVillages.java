package net.livingseasons.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.PeoplePayloads.HomeAsk;
import net.livingseasons.people.PeoplePayloads.HomePage;
import net.livingseasons.people.PeoplePayloads.HomePage.Dweller;
import net.livingseasons.people.PeoplePayloads.HomePage.May;
import net.livingseasons.villagers.Quests;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The village where a player lives. One for each player, and friends may share it. It keeps running while one of them plays,
 * wherever they are. Its people are on a list, and only they never die for good: beaten down, they rest in bed for a day. Every other
 * villager keeps the rules of the game.
 */
public final class HomeVillages {
	/** The village a player lives in, by its id and name. */
	public record Residence(String town, String name) {
		static final Codec<Residence> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("town").forGetter(Residence::town),
			Codec.STRING.fieldOf("name").forGetter(Residence::name)
		).apply(i, Residence::new));
	}

	/** One of the players who live somewhere. */
	private record Resident(UUID id, String name) {
		static final Codec<Resident> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Resident::id),
			Codec.STRING.fieldOf("name").forGetter(Resident::name)
		).apply(i, Resident::new));
	}

	/**
	 * @param land  where its houses stand
	 * @param since when the first player moved in, in game time
	 */
	private record Home(String town, List<Resident> residents, BoundingBox land, long since) {
		static final Codec<Home> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("town").forGetter(Home::town),
			Resident.CODEC.listOf().fieldOf("residents").forGetter(Home::residents),
			BoundingBox.CODEC.fieldOf("land").forGetter(Home::land),
			Codec.LONG.fieldOf("since").forGetter(Home::since)
		).apply(i, Home::new));
	}

	/** On whose list nobody puts them again. */
	static final String NOWHERE = "-";

	public static final AttachmentType<Residence> RESIDENCE = AttachmentRegistry.<Residence>create(LivingSeasons.id("residence"), b -> b.persistent(Residence.CODEC).copyOnDeath());
	private static final AttachmentType<Map<String, Home>> HOMES = AttachmentRegistry.create(LivingSeasons.id("home_villages"), b -> b.persistent(
		Home.CODEC.listOf().xmap(list -> {
			Map<String, Home> out = new LinkedHashMap<>();
			list.forEach(h -> out.put(h.town(), h));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	/** Loads chunks and lets everything in them live. Ends by itself soon after the last resident has left the game. */
	private static final TicketType TICKET = new TicketType(200, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
	private static final int DAY = 24000;
	/** After someone has moved in, all who live there join the list as they come into view. */
	private static final int WELCOME = 2400;
	private static final int AROUND = 10;
	/** How far from its houses its people still belong to it, on a stroll or in the fields. */
	private static final int STROLL = 32;
	/** The same for those who work, as fields and woods lie further out. */
	public static final int FIELDS = 96;
	private static final double SEEN = 128;
	/** Out of sight they think every so many ticks. Tests change it. */
	static int pace = 4;

	private HomeVillages() {
	}

	static void init() {
		Registry.register(BuiltInRegistries.TICKET_TYPE, LivingSeasons.id("home_village"), TICKET);
		PayloadTypeRegistry.clientboundPlay().register(HomePage.TYPE, HomePage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(HomeAsk.TYPE, HomeAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(HomeAsk.TYPE, (payload, context) -> asked(context.player(), payload.wish()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 40 == 11) {
				run(server);
			}
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !(entity instanceof Villager villager) || !fall(villager, source));
	}

	/** The border of a village has moved. */
	static void moved(MinecraftServer server, Growth growth) {
		Home home = homes(server).get(growth.town());
		if (home != null && !home.land().equals(growth.border())) {
			put(server, home.town(), new Home(home.town(), home.residents(), growth.border(), home.since()));
		}
	}

	private static Map<String, Home> homes(MinecraftServer server) {
		return server.overworld().getAttachedOrCreate(HOMES);
	}

	private static void put(MinecraftServer server, String town, @Nullable Home home) {
		Map<String, Home> homes = homes(server);
		if (home == null) {
			homes.remove(town);
		} else {
			homes.put(town, home);
		}
		server.overworld().setAttached(HOMES, homes); // marks it for saving
	}

	public static @Nullable Residence of(Player player) {
		return player.getAttached(RESIDENCE);
	}

	// --- Running ---

	/** Whoever moved in before villages could grow has a border from now on. */
	private static void grow(MinecraftServer server, ServerPlayer player) {
		Residence lives = of(player);
		Town town = lives == null || Growth.of(server, lives.town()) != null ? null : Towns.get(server, lives.town());
		ServerLevel level = town == null ? null : server.getLevel(town.dimension());
		BoundingBox land = level == null ? null : Towns.land(level, town);
		if (land != null) {
			Growth.begin(level, town, land);
		}
	}

	/** Keeps the villages of those who play awake. */
	private static void run(MinecraftServer server) {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		server.getPlayerList().getPlayers().forEach(player -> grow(server, player));
		if (!cfg.homeRuns) {
			return;
		}
		Set<String> running = new HashSet<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Residence lives = of(player);
			Town own = lives == null ? null : Towns.get(server, lives.town());
			// For every minute that a village has gone on without its player.
			if (own != null && server.getTickCount() % 1200 < 40 && (player.level().dimension() != own.dimension() || Math.hypot(player.getX() - own.center().getX(), player.getZ() - own.center().getZ()) > 500)) {
				Deeds.event(player, "home", "away", 1);
			}
			Home home = lives == null || running.size() >= cfg.mostHomesRunning && !running.contains(lives.town()) ? null : homes(server).get(lives.town());
			Town town = home == null ? null : Towns.get(server, home.town());
			ServerLevel level = town == null || !running.add(home.town()) ? null : server.getLevel(town.dimension());
			if (level == null) {
				continue;
			}
			Growth growth = server.getTickCount() % 6000 < 40 ? Growth.of(server, home.town()) : null;
			if (growth != null) {
				growth.look(level);
			}
			chunks(server, town, home.land()).forEach(chunk -> level.getChunkSource().addTicketWithRadius(TICKET, chunk, 2));
		}
	}

	/**
	 * Where nobody sees them, the people of a home village decide what to do only every few ticks. It is by far the most of what
	 * such a village asks of a computer, and they still walk, work and sleep as they do. Whoever is afraid thinks at full speed, and
	 * so do all other villagers.
	 */
	public static boolean isDreaming(ServerLevel level, Villager villager) {
		if ((level.getGameTime() + villager.getId()) % pace == 0) {
			return false;
		}
		Person person = People.of(villager);
		return person != null && !person.home().isEmpty() && !person.home().equals(NOWHERE) && !villager.getBrain().hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE)
			&& !villager.getBrain().hasMemoryValue(MemoryModuleType.HURT_BY) && !level.hasNearbyAlivePlayer(villager.getX(), villager.getY(), villager.getZ(), SEEN);
	}

	private static java.util.Collection<ChunkPos> chunks(MinecraftServer server, Town town, BoundingBox land) {
		int reach = VillagerConfig.INSTANCE.homeReach, cx = town.center().getX() >> 4, cz = town.center().getZ() >> 4;
		Set<ChunkPos> out = new java.util.LinkedHashSet<>();
		for (int x = Math.max(cx - reach, land.minX() - AROUND >> 4); x <= Math.min(cx + reach, land.maxX() + AROUND >> 4); x++) {
			for (int z = Math.max(cz - reach, land.minZ() - AROUND >> 4); z <= Math.min(cz + reach, land.maxZ() + AROUND >> 4); z++) {
				out.add(new ChunkPos(x, z));
			}
		}
		// Where its workers are, as far as a village may reach.
		for (BoundingBox place : net.livingseasons.work.Work.places(town.id(), server)) {
			for (int x = Math.max(cx - reach, place.minX() >> 4); x <= Math.min(cx + reach, place.maxX() >> 4); x++) {
				for (int z = Math.max(cz - reach, place.minZ() >> 4); z <= Math.min(cz + reach, place.maxZ() >> 4); z++) {
					out.add(new ChunkPos(x, z));
				}
			}
		}
		return List.copyOf(out);
	}

	/** Those who live in a village and are playing now. */
	public static List<ServerPlayer> residents(MinecraftServer server, String town) {
		Home home = homes(server).get(town);
		return home == null ? List.of() : home.residents().stream().map(r -> server.getPlayerList().getPlayer(r.id())).filter(java.util.Objects::nonNull).toList();
	}

	/** Whether a player lives in a village, also while they are not in the game. */
	public static boolean livesIn(MinecraftServer server, String town, UUID player) {
		Home home = homes(server).get(town);
		return home != null && home.residents().stream().anyMatch(r -> r.id().equals(player));
	}

	/** The land of a home village, or null if nobody lives there. */
	public static @Nullable BoundingBox land(MinecraftServer server, String town) {
		Home home = homes(server).get(town);
		return home == null ? null : home.land();
	}

	/** All villages that players live in. */
	public static List<String> all(MinecraftServer server) {
		return List.copyOf(homes(server).keySet());
	}

	/** Everyone on the list of a village who is in the world now. */
	public static List<Villager> people(MinecraftServer server, String town) {
		Home home = homes(server).get(town);
		Town at = home == null ? null : Towns.get(server, town);
		ServerLevel level = at == null ? null : server.getLevel(at.dimension());
		return level == null ? List.of() : level.getEntitiesOfClass(Villager.class, around(level, home.land(), FIELDS), v -> v.isAlive() && People.of(v) != null && People.of(v).home().equals(town));
	}

	/** The land of a village and what lies around it, down to the bottom of its mine. */
	private static AABB around(ServerLevel level, BoundingBox land, int far) {
		AABB box = AABB.of(land).inflate(far, 40, far);
		return box.setMinY(Math.min(box.minY, level.getMinY()));
	}

	// --- Those on the list ---

	/** Whether someone is on the list of a village that players live in, and in that village now. */
	public static boolean isCitizen(Villager villager) {
		Person person = People.of(villager);
		if (person == null || person.home().isEmpty() || person.home().equals(NOWHERE) || !(villager.level() instanceof ServerLevel level)) {
			return false;
		}
		Home home = homes(level.getServer()).get(person.home());
		Town town = home == null ? null : Towns.get(level.getServer(), person.home());
		BlockPos at = villager.blockPosition();
		int far = villager.hasAttached(net.livingseasons.work.Work.WORKER) ? FIELDS : STROLL;
		return town != null && town.dimension() == level.dimension() && at.getX() >= home.land().minX() - far && at.getX() <= home.land().maxX() + far
			&& at.getZ() >= home.land().minZ() - far && at.getZ() <= home.land().maxZ() + far;
	}

	/** Those who live in a village when a player moves in become its people. Whoever comes later has to be asked. */
	static void meet(ServerLevel level, Villager villager, Person person) {
		Map<String, Home> homes = homes(level.getServer());
		if (homes.isEmpty()) {
			return;
		}
		Town town = Towns.at(level, villager.blockPosition());
		Home home = town == null ? null : homes.get(town.id());
		if (home != null && !person.home().equals(home.town()) && level.getGameTime() - home.since() < WELCOME) {
			People.set(villager, person.livesIn(home.town()));
		}
	}

	private static List<Villager> people(ServerLevel level, Home home) {
		return level.getEntitiesOfClass(Villager.class, around(level, home.land(), FIELDS), v -> v.isAlive() && People.of(v) != null && People.of(v).home().equals(home.town()));
	}

	/** Someone who was invited has arrived, and belongs to the village from now on. Nothing happens if no player lives there any more. */
	public static void welcome(MinecraftServer server, String town, Villager villager) {
		Person person = People.of(villager);
		if (person != null && homes(server).containsKey(town)) {
			People.set(villager, person.livesIn(town).feels(85));
		}
	}

	/** A player who lives here asks someone to belong to the village, or lets them go. */
	static void list(ServerPlayer player, Villager villager, boolean on) {
		Person person = People.of(villager);
		Residence lives = of(player);
		Town town = Towns.at(player.level(), villager.blockPosition());
		if (person != null && lives != null && town != null && town.id().equals(lives.town())) {
			if (!on) {
				net.livingseasons.work.Work.dismiss(player, villager);
				Mayors.leave(villager);
			}
			People.set(villager, person.livesIn(on ? lives.town() : NOWHERE));
			if (!on && villager.hasAttached(People.RESTS)) {
				getUp(villager);
			}
		}
	}

	/**
	 * Someone would die now.
	 *
	 * @return true if they are brought to bed instead
	 */
	private static boolean fall(Villager villager, DamageSource source) {
		if (!VillagerConfig.INSTANCE.homeSafe || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(villager.level() instanceof ServerLevel level) || !isCitizen(villager)) {
			return false;
		}
		Person person = People.of(villager);
		Home home = homes(level.getServer()).get(person.home());
		Town town = Towns.get(level.getServer(), home.town());
		villager.setHealth(villager.getMaxHealth() / 2);
		villager.clearFire();
		villager.stopRiding();
		villager.getNavigation().stop();
		villager.setTradingPlayer(null);
		BlockPos bed = villager.getBrain().getMemory(MemoryModuleType.HOME).filter(p -> p.dimension() == level.dimension()).map(GlobalPos::pos).filter(p -> isFree(level, p)).orElse(null);
		if (bed != null) {
			villager.startSleeping(bed);
		} else {
			BlockPos square = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center());
			villager.teleportTo(square.getX() + 0.5, square.getY(), square.getZ() + 0.5);
		}
		// Nothing goes after them, and nothing can harm them while they lie there.
		villager.setNoAi(true);
		villager.setPermanentlyInvulnerable(true);
		villager.setAttached(People.RESTS, level.getGameTime() + DAY);
		for (Villager other : people(level, home)) {
			People.cheer(other, other == villager ? -25 : other.getUUID().equals(person.partner().orElse(null)) ? -15 : -4);
		}
		for (Resident r : home.residents()) {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(r.id());
			if (player != null) {
				player.sendSystemMessage(Component.translatable("livingseasons.home.fell", person.fullName()).withStyle(ChatFormatting.GOLD));
			}
		}
		if (source.getEntity() instanceof ServerPlayer player) {
			Villages.thank(player, town, VillagerConfig.INSTANCE.villagerKilled, "murder");
		}
		return true;
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return false;
		}
		BlockState bed = level.getBlockState(pos);
		return bed.is(BlockTags.BEDS) && !bed.getValue(BedBlock.OCCUPIED);
	}

	static void getUp(Villager villager) {
		villager.removeAttached(People.RESTS);
		villager.setNoAi(false);
		villager.setPermanentlyInvulnerable(false);
		if (villager.isSleeping()) {
			villager.stopSleeping();
		}
		villager.setHealth(villager.getMaxHealth());
	}

	// --- Moving ---

	private static Standing needed(Step step) {
		return step.compareTo(Step.TOWN) >= 0 ? Standing.HERO : Standing.FRIEND;
	}

	private static May may(ServerPlayer player, Town town, Step step) {
		Residence lives = of(player);
		if (lives != null && lives.town().equals(town.id())) {
			return May.LIVES_HERE;
		}
		if (player.isCreative() || !VillagerConfig.INSTANCE.reputation || Villages.standing(player, town).atLeast(needed(step))) {
			return lives == null ? May.MOVE_IN : May.MOVE_HERE;
		}
		return needed(step) == Standing.HERO ? May.NEEDS_HERO : May.NEEDS_FRIEND;
	}

	/** @return whether they live there now */
	static boolean moveIn(ServerPlayer player, Town town) {
		ServerLevel level = player.level();
		BoundingBox land = Towns.land(level, town);
		if (land == null || town.dimension() != level.dimension()) {
			return false;
		}
		moveOut(player, false);
		MinecraftServer server = level.getServer();
		Home home = homes(server).get(town.id());
		List<Resident> residents = new ArrayList<>(home == null ? List.of() : home.residents());
		residents.add(new Resident(player.getUUID(), player.getGameProfile().name()));
		Growth growth = Growth.begin(level, town, land);
		land = growth.border();
		put(server, town.id(), new Home(town.id(), List.copyOf(residents), land, home == null ? level.getGameTime() : home.since()));
		player.setAttached(RESIDENCE, new Residence(town.id(), town.name()));
		for (Villager v : level.getEntitiesOfClass(Villager.class, AABB.of(land).inflate(AROUND, 24, AROUND), v -> People.of(v) != null)) {
			Person person = People.of(v);
			People.set(v, person.livesIn(town.id()).feels(person.mood() + 8));
		}
		level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1, 1);
		player.sendSystemMessage(Component.translatable("livingseasons.home.moved_in", town.name()).withStyle(ChatFormatting.GOLD));
		Deeds.event(player, "home", town.isFounded() ? "camp" : "village", 1);
		Deeds.event(player, "home_size", Step.of(level, town).name().toLowerCase(java.util.Locale.ROOT), 1);
		if (residents.size() > 1) {
			Deeds.event(player, "home", "shared", 1);
		}
		run(server);
		return true;
	}

	private static void moveOut(ServerPlayer player, boolean tell) {
		Residence lives = of(player);
		if (lives == null) {
			return;
		}
		player.removeAttached(RESIDENCE);
		MinecraftServer server = player.level().getServer();
		Home home = homes(server).get(lives.town());
		if (home != null) {
			List<Resident> left = home.residents().stream().filter(r -> !r.id().equals(player.getUUID())).toList();
			put(server, lives.town(), left.isEmpty() ? null : new Home(home.town(), left, home.land(), home.since()));
			Town town = Towns.get(server, home.town());
			ServerLevel level = town == null ? null : server.getLevel(town.dimension());
			if (left.isEmpty() && level != null) {
				// They go on as villagers of the game. Those out of sight do the same, as their village is nobody's home now.
				for (Villager v : people(level, home)) {
					People.set(v, People.of(v).livesIn(""));
					if (v.hasAttached(People.RESTS)) {
						getUp(v);
					}
				}
			}
		}
		if (tell) {
			player.sendSystemMessage(Component.translatable("livingseasons.home.moved_out", lives.name()).withStyle(ChatFormatting.GOLD));
		}
	}

	private static net.minecraft.core.Direction toward(ServerPlayer player, Villager villager) {
		return net.minecraft.core.Direction.getApproximateNearest(villager.getX() - player.getX(), 0, villager.getZ() - player.getZ());
	}

	/** A player asks a mayor whether they may live there. @return the last part of the key of the answer */
	public static String request(ServerPlayer player, Town town) {
		May may = may(player, town, Step.of(player.level(), town));
		return switch (may) {
			case MOVE_IN, MOVE_HERE -> moveIn(player, town) ? "yes" : "not_now";
			case LIVES_HERE -> "already";
			case NEEDS_HERO -> "needs_hero";
			default -> "needs_friend";
		};
	}

	// --- The page ---

	private static void asked(ServerPlayer player, HomeAsk.Wish wish) {
		if (!player.isAlive()) {
			return;
		}
		Town here = Towns.at(player.level(), player.blockPosition());
		// Where there is a mayor, one asks them.
		if (wish == HomeAsk.Wish.MOVE_IN && here != null && !player.isSpectator() && Mayors.name(player.level().getServer(), here).isEmpty()) {
			May may = may(player, here, Step.of(player.level(), here));
			if (may == May.MOVE_IN || may == May.MOVE_HERE) {
				moveIn(player, here);
			}
		} else if (wish == HomeAsk.Wish.FIND_MAYOR && here != null) {
			Villager mayor = Mayors.of(player.level(), here);
			if (mayor != null) {
				mayor.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 400, 0, false, false));
				player.sendSystemMessage(Component.translatable("livingseasons.home.mayor_there", People.of(mayor).fullName(), (int) mayor.distanceTo(player),
					Component.translatable("livingseasons.direction." + toward(player, mayor).getSerializedName())), true);
			} else {
				player.sendSystemMessage(Component.translatable("livingseasons.home.mayor_away"), true);
			}
			return;
		} else if (wish == HomeAsk.Wish.MOVE_OUT) {
			moveOut(player, true);
		}
		open(player);
	}

	/** Shows the village around a player, or their home if they are out in the wild. */
	static void open(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		Residence lives = of(player);
		Town town = Towns.at(player.level(), player.blockPosition());
		if (town == null && lives != null) {
			town = Towns.get(server, lives.town());
		}
		ServerLevel level = town == null ? null : server.getLevel(town.dimension());
		HomePage page;
		if (level == null) {
			page = new HomePage("", Step.CAMP, 0, May.NOT_HERE, lives == null ? "" : lives.name(), "", List.of(), List.of());
		} else {
			Home home = homes(server).get(town.id());
			BoundingBox land = home != null ? home.land() : Towns.land(level, town);
			Town at = town;
			List<Dweller> people = land == null ? List.of() : level.getEntitiesOfClass(Villager.class, around(level, land, AROUND), v -> v.isAlive() && People.of(v) != null).stream()
				.sorted(Comparator.<Villager, String>comparing(v -> People.of(v).family()).thenComparing(Villager::isBaby).thenComparing(v -> People.of(v).name()))
				.map(v -> {
					Person p = People.of(v);
					return new Dweller(p.woman(), v.isBaby(), p.name(), p.family(), Quests.job(v), p.mood(), p.look(), p.home().equals(at.id()), v.hasAttached(People.RESTS));
				}).limit(300).toList();
			List<Dweller> ours = people.stream().filter(Dweller::listed).toList();
			if (home != null && lives != null && lives.town().equals(town.id()) && ours.size() >= 4 && ours.stream().mapToInt(Dweller::mood).average().orElse(0) >= 80) {
				Deeds.event(player, "home", "happy", 1);
			}
			page = new HomePage(town.name(), Step.of(level, town), Towns.homes(level, town), may(player, town, Step.of(level, town)), lives == null ? "" : lives.name(), Mayors.name(server, town),
				home == null ? List.of() : home.residents().stream().map(Resident::name).toList(), people);
		}
		if (ServerPlayNetworking.canSend(player, HomePage.TYPE)) {
			ServerPlayNetworking.send(player, page);
		}
	}
}
