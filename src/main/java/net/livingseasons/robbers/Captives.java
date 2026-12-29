package net.livingseasons.robbers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.guards.Guard;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.Paths;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.robbers.Camp.Origin;
import net.livingseasons.robbers.Camp.Stage;
import net.livingseasons.robbers.RobberPayloads.Answer;
import net.livingseasons.robbers.RobberPayloads.Page;
import net.livingseasons.story.Stories;
import net.livingseasons.together.Owed;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Those who sit in the cages of robbers: how they get out, and where they go then. */
final class Captives {
	/** The number of the camp that holds someone. */
	static final AttachmentType<Integer> HELD = AttachmentRegistry.<Integer>create(LivingSeasons.id("captive_of"), b -> b.persistent(Codec.INT));
	/** Someone who walks away. They are on the list of those who will arrive somewhere, so they must not stay here too. */
	private static final AttachmentType<Boolean> LEAVING = AttachmentRegistry.<Boolean>create(LivingSeasons.id("leaving"), b -> b.persistent(Codec.BOOL));

	/** How long someone is on the way, in ticks. */
	private static final int WAY = 1200, LONGEST_WALK = 600, OUT_OF_SIGHT = 26, REACH = 8;

	/**
	 * Someone who will arrive at a village once it is loaded.
	 *
	 * @param home the village of players that they join, or empty if they go back to their own
	 * @param owed players whom their village will thank, as nobody knew it by name before
	 */
	private record Arrival(String town, String home, int x, int z, Person person, VillagerData data, long due, List<UUID> owed) {
		static final Codec<Arrival> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("town").forGetter(Arrival::town),
			Codec.STRING.fieldOf("home").forGetter(Arrival::home),
			Codec.INT.fieldOf("x").forGetter(Arrival::x),
			Codec.INT.fieldOf("z").forGetter(Arrival::z),
			Person.CODEC.fieldOf("person").forGetter(Arrival::person),
			VillagerData.CODEC.fieldOf("data").forGetter(Arrival::data),
			Codec.LONG.fieldOf("due").forGetter(Arrival::due),
			UUIDUtil.CODEC.listOf().fieldOf("owed").forGetter(Arrival::owed)
		).apply(i, Arrival::new));
	}

	private static final AttachmentType<List<Arrival>> ARRIVALS = AttachmentRegistry.create(LivingSeasons.id("rescued"), b -> b.persistent(Arrival.CODEC.listOf()));

	private record Walk(Vec3 to, long until) {
	}

	private static final Map<Villager, Walk> WALKING = new HashMap<>();

	private Captives() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Page.TYPE, Page.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Answer.TYPE, Answer.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Answer.TYPE, (payload, context) -> answered(context.player(), payload));
		Owed.register("rescue", Captives::pay);
		Owed.register("rescue_thanks", (player, about, late) -> {
			Town town = Towns.get(player.level().getServer(), about.getStringOr("town", ""));
			if (town != null) {
				Villages.thank(player, town, VillagerConfig.INSTANCE.rescued, "rescue");
			}
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(entity instanceof Villager villager) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer p && (villager.hasAttached(HELD) || villager.hasAttached(LEAVING))) {
				if (hand == InteractionHand.MAIN_HAND && villager.hasAttached(HELD)) {
					clicked(p, villager);
				}
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
		// The game was closed while they walked off.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && villager.hasAttached(LEAVING) && !WALKING.containsKey(villager)) {
				villager.discard();
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> WALKING.clear());
	}

	/** Puts someone from the land around into the cage. */
	static @Nullable Villager capture(ServerLevel level, BlockPos cage, float yaw, int camp) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT);
		if (villager == null) {
			return null;
		}
		villager.snapTo(cage.getX() + 0.5, cage.getY(), cage.getZ() + 0.5, yaw, 0);
		villager.setYHeadRot(yaw);
		villager.setYBodyRot(yaw);
		villager.finalizeSpawn(level, level.getCurrentDifficultyAt(cage), EntitySpawnReason.EVENT, null);
		villager.setAge(0);
		villager.setPersistenceRequired();
		villager.setNoAi(true);
		villager.setPermanentlyInvulnerable(true);
		villager.setAttached(HELD, camp);
		People.lone(villager);
		return level.addFreshEntity(villager) ? villager : null;
	}

	private static void clicked(ServerPlayer player, Villager villager) {
		ServerLevel level = player.level();
		Camp camp = RobberCamps.get(level, villager.getAttachedOrElse(HELD, 0));
		Person person = People.of(villager);
		if (person == null) {
			return;
		}
		if (camp != null && camp.stage == Stage.HELD) {
			villager.playSound(SoundEvents.VILLAGER_NO, 1, villager.getVoicePitch());
			player.sendSystemMessage(Component.translatable("livingseasons.robbers.locked", person.name()).withStyle(ChatFormatting.RED), true);
			return;
		}
		if (camp != null && camp.stage == Stage.OPEN) {
			free(level, camp, villager, player);
		}
		ask(player, villager, camp);
	}

	private static void free(ServerLevel level, Camp camp, Villager villager, ServerPlayer player) {
		RobberCamps.move(level, camp, Stage.FREE);
		CampBuilder.open(level, camp);
		villager.setGlowingTag(false);
		level.playSound(null, villager.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1, 0.9f);
		villager.playSound(SoundEvents.VILLAGER_CELEBRATE, 1, villager.getVoicePitch());
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY(1), villager.getZ(), 16, 0.5, 0.5, 0.5, 0);
		if (RobberCamps.robbers(level, camp).stream().anyMatch(r -> r.isAlive())) {
			Deeds.event(player, "rescue_bold", "", 1);
		}
		camp.helpers.add(player.getUUID());
		RobberCamps.save(level);
		CompoundTag about = new CompoundTag();
		about.putInt("danger", camp.danger);
		about.putString("name", camp.name);
		about.putString("land", villager.getVillagerData().type().unwrapKey().map(k -> k.identifier().getPath()).orElse("plains"));
		about.putBoolean("together", camp.helpers.size() > 1);
		camp.helpers.forEach(id -> Owed.pay(level.getServer(), id, "rescue", about));
	}

	private static void pay(ServerPlayer player, CompoundTag about, boolean late) {
		int danger = about.getIntOr("danger", 0);
		List.of("emerald x " + (6 + danger), "rune x " + (1 + danger / 8)).forEach(line -> Stories.give(player, Stories.reward(player.level(), player, line)));
		player.giveExperiencePoints(40 + 15 * danger);
		Paths.add(player, Path.FIGHTER, 100);
		Deeds.event(player, "rescue", about.getStringOr("land", "plains"), 1);
		if (about.getBooleanOr("together", false)) {
			Deeds.event(player, "together", "rescue", 1);
		}
		Stories.news(player, "livingseasons.robbers.freed", "livingseasons.robbers.freed.text", about.getStringOr("name", ""), Sign.DONE);
	}

	// --- Where to? ---

	private static @Nullable Town origin(MinecraftServer server, Origin origin) {
		return Towns.get(server, id(origin));
	}

	private static String id(Origin origin) {
		return "minecraft:overworld/" + origin.chunkX() + "," + origin.chunkZ();
	}

	private static @Nullable Town home(ServerPlayer player) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		return lives == null ? null : Towns.get(player.level().getServer(), lives.town());
	}

	private static void ask(ServerPlayer player, Villager villager, @Nullable Camp camp) {
		Town from = camp == null ? null : origin(player.level().getServer(), camp.origin), home = home(player);
		if (ServerPlayNetworking.canSend(player, Page.TYPE)) {
			ServerPlayNetworking.send(player, new Page(villager.getId(), from == null ? "" : from.name(), home == null ? "" : home.name()));
		}
	}

	private static void answered(ServerPlayer player, Answer answer) {
		if (!player.isAlive() || player.isSpectator() || !(player.level().getEntity(answer.villager()) instanceof Villager villager) || villager.distanceTo(player) > REACH || !villager.hasAttached(HELD)) {
			return;
		}
		Camp camp = RobberCamps.get(player.level(), villager.getAttachedOrElse(HELD, 0));
		if (camp == null || camp.stage != Stage.FREE) {
			return;
		}
		Town home = answer.withUs() ? home(player) : null;
		if (answer.withUs() && home == null) {
			return;
		}
		send(player.level(), camp, villager, home);
		Person person = People.of(villager);
		Deeds.event(player, "rescue_to", home == null ? "home" : "us", 1);
		player.sendSystemMessage(Component.translatable("livingseasons.robbers." + (home == null ? "goes_home" : "comes_along"), person == null ? camp.name : person.name(), home == null ? "" : home.name()).withStyle(ChatFormatting.GOLD));
	}

	/** They go to the village of a player, or home if that is null. */
	static void send(ServerLevel level, Camp camp, Villager villager, @Nullable Town home) {
		MinecraftServer server = level.getServer();
		Person person = People.of(villager);
		if (person != null) {
			Town own = origin(server, camp.origin);
			List<UUID> owed = home == null && own == null ? List.copyOf(camp.helpers) : List.of();
			if (home == null && own != null) {
				camp.helpers.forEach(id -> thanks(server, id, own));
			}
			List<Arrival> all = new ArrayList<>(server.overworld().getAttachedOrElse(ARRIVALS, List.of()));
			all.add(new Arrival(id(camp.origin), home == null ? "" : home.id(), home == null ? camp.origin.x() : home.center().getX(), home == null ? camp.origin.z() : home.center().getZ(),
				person, villager.getVillagerData(), level.getGameTime() + WAY, owed));
			server.overworld().setAttached(ARRIVALS, List.copyOf(all));
		}
		RobberCamps.move(level, camp, Stage.LEFT);
		villager.removeAttached(HELD);
		villager.setAttached(LEAVING, true);
		villager.setNoAi(false);
		double dx = camp.origin.x() - villager.getX(), dz = camp.origin.z() - villager.getZ(), far = Math.max(1, Math.hypot(dx, dz));
		// First out of the cage and past the fire, then along the road.
		Vec3 to = Vec3.atBottomCenterOf(camp.center.relative(camp.road, 14)).add(dx / far * 22, 0, dz / far * 22);
		WALKING.put(villager, new Walk(to, level.getGameTime() + LONGEST_WALK));
	}

	private static void thanks(MinecraftServer server, UUID player, Town town) {
		CompoundTag about = new CompoundTag();
		about.putString("town", town.id());
		Owed.pay(server, player, "rescue_thanks", about);
	}

	/** Ten times a minute would do, but people who walk need a push more often than that. */
	static void tick(ServerLevel level) {
		if (level.getGameTime() % 10 == 0 && !WALKING.isEmpty()) {
			for (Map.Entry<Villager, Walk> e : List.copyOf(WALKING.entrySet())) {
				Villager villager = e.getKey();
				Walk walk = e.getValue();
				if (villager.isRemoved()) {
					WALKING.remove(villager);
				} else if (level.getGameTime() > walk.until || level.getNearestPlayer(villager, OUT_OF_SIGHT) == null) {
					if (level.getNearestPlayer(villager, OUT_OF_SIGHT) != null) {
						level.sendParticles(ParticleTypes.POOF, villager.getX(), villager.getY(0.5), villager.getZ(), 10, 0.3, 0.6, 0.3, 0.02);
					}
					WALKING.remove(villager);
					villager.discard();
				} else {
					villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(BlockPos.containing(walk.to.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(walk.to.x), Mth.floor(walk.to.z)), walk.to.z), 0.65f, 1));
				}
			}
		}
		if (level.getGameTime() % 100 == 0) {
			List<Arrival> all = level.getAttachedOrElse(ARRIVALS, List.of());
			List<Arrival> left = all.stream().filter(a -> !arrive(level, a)).toList();
			if (left.size() < all.size()) {
				level.setAttached(ARRIVALS, left);
			}
		}
	}

	private static boolean arrive(ServerLevel level, Arrival a) {
		BlockPos square = new BlockPos(a.x, 0, a.z);
		if (level.getGameTime() < a.due || !level.isPositionEntityTicking(square)) {
			return false;
		}
		square = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, square);
		Vec3 at = Guard.placeNear(level, square, 6);
		Villager villager = at == null ? null : EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT);
		if (villager == null) {
			return false;
		}
		villager.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360, 0);
		villager.setVillagerData(a.data);
		villager.setVillagerDataFinalized(true);
		villager.setPersistenceRequired();
		People.set(villager, a.person);
		level.addFreshEntityWithPassengers(villager);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y + 1, at.z, 12, 0.5, 0.6, 0.5, 0);
		if (!a.home.isEmpty()) {
			HomeVillages.welcome(level.getServer(), a.home, villager);
			for (ServerPlayer player : HomeVillages.residents(level.getServer(), a.home)) {
				player.sendSystemMessage(Component.translatable("livingseasons.robbers.arrived", a.person.fullName()).withStyle(ChatFormatting.GOLD));
			}
		} else {
			Town town = Towns.at(level, square);
			if (town != null) {
				a.owed.forEach(id -> thanks(level.getServer(), id, town));
			}
		}
		return true;
	}

	/** For tests: how many are on their way. */
	static int onTheWay(ServerLevel level) {
		return level.getAttachedOrElse(ARRIVALS, List.of()).size();
	}
}
