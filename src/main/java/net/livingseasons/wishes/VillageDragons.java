package net.livingseasons.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Ally;
import net.livingseasons.carts.Cargo;
import net.livingseasons.compat.Compat;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.DragonTrust;
import net.livingseasons.guards.Guard;
import net.livingseasons.mixin.MobGoalsAccessor;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.Paths;
import net.livingseasons.story.Stories;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.livingseasons.wishes.Bond.Stage;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Some villages wish for a dragon, now and then for a certain one. A friend of the village finds it, wins it over with food and
 * patience, and leads it there. From then on it watches over the village. Kindness makes you well liked there. Hurting the dragon
 * costs some of that, and never anything else.
 */
public final class VillageDragons {
	public static final AttachmentType<Wish> WISH = AttachmentRegistry.<Wish>create(LivingSeasons.id("dragon_wish"), b -> b
		.persistent(Wish.CODEC).copyOnDeath().syncWith(Wish.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));
	private static final AttachmentType<Bond> BOND = AttachmentRegistry.<Bond>create(LivingSeasons.id("dragon_bond"), b -> b.persistent(Bond.CODEC));
	/** When a player may hear the wish of another village, or of the same one again. */
	private static final AttachmentType<Long> LATER = AttachmentRegistry.<Long>create(LivingSeasons.id("next_dragon_wish"), b -> b.persistent(Codec.LONG).copyOnDeath());

	/** @param back when it returns after it was beaten, or 0 */
	private record Keeper(String town, String breed, UUID friend, UUID dragon, long back) {
		static final Codec<Keeper> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("town").forGetter(Keeper::town),
			Codec.STRING.fieldOf("breed").forGetter(Keeper::breed),
			UUIDUtil.CODEC.fieldOf("friend").forGetter(Keeper::friend),
			UUIDUtil.CODEC.fieldOf("dragon").forGetter(Keeper::dragon),
			Codec.LONG.optionalFieldOf("back", 0L).forGetter(Keeper::back)
		).apply(i, Keeper::new));
	}

	private static final AttachmentType<List<Keeper>> KEEPERS = AttachmentRegistry.create(LivingSeasons.id("dragon_keepers"), b -> b.persistent(Keeper.CODEC.listOf()).initializer(List::of));

	/** How far around the middle of its village a dragon watches, and flies. */
	static final int WATCHES = 64;
	static final int ROUNDS = 30;
	/** One village in so many wishes for a dragon, and one wish in so many is for a certain breed. */
	private static final int WISHING = 3;
	private static final int CERTAIN = 2;
	public static final List<String> REWARDS = List.of("emerald x 24", "diamond x 3", "rune x 2");
	private static final int CHEWS = 160;
	private static final int RECOVERS = 48000;

	private static final Map<String, Breed> BREEDS = new LinkedHashMap<>();
	/** Finds the dragon that a clicked part belongs to. */
	private static final List<UnaryOperator<Entity>> BODIES = new ArrayList<>();
	/** The next meal, and the next time that a blow counts, by dragon. */
	private static final Map<UUID, Long> CHEWING = new HashMap<>();
	private static final Map<UUID, Long> HURT = new HashMap<>();
	private static final Map<UUID, Integer> MISSING = new HashMap<>();

	/** Client to server: the player does not want to look for the dragon any more. */
	public record GiveUp() implements CustomPacketPayload {
		public static final Type<GiveUp> TYPE = new Type<>(LivingSeasons.id("dragon_give_up"));
		public static final StreamCodec<RegistryFriendlyByteBuf, GiveUp> CODEC = StreamCodec.unit(new GiveUp());

		@Override
		public Type<GiveUp> type() {
			return TYPE;
		}
	}

	private VillageDragons() {
	}

	/** Lets villages wish for one more breed. Call this while the game starts. */
	public static void add(Breed breed) {
		BREEDS.put(breed.id(), breed);
	}

	/** For dragons of several parts, which are clicked one by one: gives the dragon for a part, and anything else as it is. */
	public static void addBody(UnaryOperator<Entity> body) {
		BODIES.add(body);
	}

	public static @Nullable Breed breed(String id) {
		return BREEDS.get(id);
	}

	public static @Nullable Wish wish(Player player) {
		return player.getAttached(WISH);
	}

	public static @Nullable Bond bond(Entity dragon) {
		return dragon.getAttached(BOND);
	}

	/** Whether this dragon is part of a village's wish. Such a one never harms a player. */
	public static boolean isBonded(Entity dragon) {
		return dragon.hasAttached(BOND);
	}

	static int trust(Player player) {
		Wish wish = wish(player);
		return wish == null ? 0 : wish.trust();
	}

	static void say(ServerPlayer player, String key, boolean good, Object... with) {
		Bands.say(player, Component.translatable("livingseasons.wish." + key, with), good);
	}

	public static void init() {
		for (DragonKind kind : DragonKind.values()) {
			add(new OwnBreed(kind));
		}
		PayloadTypeRegistry.serverboundPlay().register(GiveUp.TYPE, GiveUp.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(GiveUp.TYPE, (payload, context) -> giveUp(context.player()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % 20 == 13 && player.isAlive() && !player.isSpectator()) {
					look(player);
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			CHEWING.clear();
			HURT.clear();
			MISSING.clear();
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			Bond bond = bond(entity);
			if (bond == null || !(entity instanceof TamableAnimal dragon)) {
				return;
			}
			if (bond.stage() == Stage.KEEPER) {
				// Another one took its place while nobody knew where it was.
				Keeper keeper = keeper(level.getServer(), bond.town());
				if (keeper == null || !keeper.dragon().equals(dragon.getUUID())) {
					level.getServer().execute(dragon::discard);
					return;
				}
			}
			teach(dragon);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			Entity by = source.getEntity();
			if (by != null && isBonded(by) && (entity instanceof Player || entity instanceof net.minecraft.world.entity.npc.villager.AbstractVillager || Ally.isFriend(entity) && !(entity instanceof Mob m && m.getTarget() == by))) {
				return false;
			}
			if (isBonded(entity) && by instanceof ServerPlayer player && !player.isCreative()) {
				hurt(player, entity);
			}
			return true;
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (!isBonded(entity) || !(entity instanceof TamableAnimal dragon)) {
				return true;
			}
			flee(dragon);
			return false;
		});
		UseEntityCallback.EVENT.register((player, level, hand, clicked, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer server) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			Entity entity = clicked;
			for (UnaryOperator<Entity> body : BODIES) {
				entity = body.apply(entity);
			}
			if (!(entity instanceof TamableAnimal dragon) || !isBonded(entity)) {
				return InteractionResult.PASS;
			}
			return clicked(server, dragon, hand);
		});
		// One that was won over lets its friend load it onto a cart. The shy ones and the keepers of villages do not come along.
		Cargo.WILLING.register((player, mob) -> isBonded(mob) ? TriState.from(DragonTrust.trusts(mob, player)) : TriState.DEFAULT);
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			var ask = Commands.literal("ask").executes(c -> ask(c.getSource().getPlayerOrException(), ""));
			BREEDS.keySet().forEach(id -> ask.then(Commands.literal(id).executes(c -> ask(c.getSource().getPlayerOrException(), id))));
			dispatcher.register(Commands.literal("dragonwish").requires(Compat.operators())
				.then(ask)
				.then(Commands.literal("heal").executes(c -> heal(c.getSource().getPlayerOrException())))
				.then(Commands.literal("stop").executes(c -> {
					giveUp(c.getSource().getPlayerOrException());
					return 1;
				})));
		});
	}

	private static void teach(TamableAnimal dragon) {
		var goals = (MobGoalsAccessor) dragon;
		if (goals.livingseasons$goals().getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof BondGoals.Shy)) {
			goals.livingseasons$goals().addGoal(-1, new BondGoals.Shy(dragon));
			goals.livingseasons$goals().addGoal(-1, new BondGoals.Free(dragon));
			if (!(dragon instanceof Dragon)) {
				// Those of others may hunt animals or players, or go for whatever hurt them.
				goals.livingseasons$targets().removeAllGoals(g -> true);
				goals.livingseasons$goals().addGoal(-1, new BondGoals.Rounds(dragon));
			}
			goals.livingseasons$targets().addGoal(0, new BondGoals.Watch(dragon));
		}
	}

	// --- Wishing ---

	private static List<Keeper> keepers(MinecraftServer server) {
		return server.overworld().getAttachedOrElse(KEEPERS, List.of());
	}

	private static @Nullable Keeper keeper(MinecraftServer server, String town) {
		for (Keeper k : keepers(server)) {
			if (k.town().equals(town)) {
				return k;
			}
		}
		return null;
	}

	private static void keep(MinecraftServer server, Keeper keeper) {
		List<Keeper> all = new ArrayList<>(keepers(server));
		all.removeIf(k -> k.town().equals(keeper.town()));
		all.add(keeper);
		server.overworld().setAttached(KEEPERS, List.copyOf(all));
	}

	/** Always the same for a village: whether it would like to have a dragon. */
	private static RandomSource mood(ServerLevel level, Town town) {
		return RandomSource.create(level.getSeed() ^ town.id().hashCode() * 0x9E3779B97F4A7C15L);
	}

	private static int ask(ServerPlayer player, String breed) {
		Town town = Towns.at(player.level(), player.blockPosition());
		return town != null && (breed.isEmpty() || BREEDS.containsKey(breed)) && begin(player, town, breed) ? 1 : 0;
	}

	/** The dragon of the village around the player comes back at once. */
	private static int heal(ServerPlayer player) {
		Town town = Towns.at(player.level(), player.blockPosition());
		Keeper k = town == null ? null : keeper(player.level().getServer(), town.id());
		if (k == null) {
			return 0;
		}
		keep(player.level().getServer(), new Keeper(k.town(), k.breed(), k.friend(), k.dragon(), 0));
		return 1;
	}

	private static boolean begin(ServerPlayer player, Town town, String breed) {
		ServerLevel level = player.level();
		RandomSource mood = mood(level, town);
		mood.nextInt();
		boolean certain = !breed.isEmpty() || mood.nextInt(CERTAIN) == 0;
		List<String> all = List.copyOf(BREEDS.keySet());
		String which = !breed.isEmpty() ? breed : all.get((certain ? mood : player.getRandom()).nextInt(all.size()));
		BlockPos nest = nest(level, town, player.getRandom());
		if (nest == null) {
			return false;
		}
		player.setAttached(WISH, new Wish(town.id(), town.name(), town.center(), which, certain, nest, 0, Optional.empty()));
		Stories.news(player, "livingseasons.wish", certain ? "livingseasons.wish.certain" : "livingseasons.wish.any", town.name(), Sign.STORY);
		player.sendSystemMessage(Component.translatable("livingseasons.wish.hint", town.name(), Component.keybind("key.livingseasons.band")).withStyle(ChatFormatting.GOLD));
		player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 0.9f);
		return true;
	}

	/** Dry, open and rather high land some way out of the village. Asks the generator, because nobody has been there yet. */
	private static @Nullable BlockPos nest(ServerLevel level, Town town, RandomSource random) {
		var generator = level.getChunkSource().getGenerator();
		BlockPos best = null;
		int most = Integer.MIN_VALUE;
		for (int i = 0; i < 14; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double far = 200 + random.nextInt(180);
			int x = (int) (town.center().getX() + Math.cos(angle) * far);
			int z = (int) (town.center().getZ() + Math.sin(angle) * far);
			int floor = generator.getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
			int top = generator.getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
			if (top <= level.getSeaLevel() || top - floor > 1) {
				continue;
			}
			var biome = level.getUncachedBiome(x, top, z);
			boolean trees = biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE);
			int score = top - (trees ? 200 : 0);
			if (score <= most) {
				continue;
			}
			most = score;
			best = new BlockPos(x, top, z);
		}
		return best;
	}

	private static void giveUp(ServerPlayer player) {
		Wish wish = wish(player);
		if (wish == null) {
			return;
		}
		wish.dragon().map(id -> player.level().getEntity(id)).ifPresent(d -> {
			poof(d);
			d.discard();
		});
		end(player, 2);
	}

	private static void end(ServerPlayer player, int days) {
		player.removeAttached(WISH);
		player.setAttached(LATER, player.level().getGameTime() + days * 24000L);
	}

	// --- Every second ---

	private static void look(ServerPlayer player) {
		ServerLevel level = player.level();
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		Town town = Towns.at(level, player.blockPosition());
		if (town != null) {
			attend(player, level, town);
		}
		Wish wish = wish(player);
		if (wish == null) {
			if (town != null && BandConfig.INSTANCE.villageDragons && player.gameMode.isSurvival() && player.getAttachedOrElse(LATER, 0L) <= level.getGameTime() && keeper(level.getServer(), town.id()) == null
				&& mood(level, town).nextInt(WISHING) == 0 && Villages.standing(player, town).atLeast(Standing.FRIEND)) {
				begin(player, town, "");
			}
			return;
		}
		if (keeper(level.getServer(), wish.town()) != null) {
			player.sendSystemMessage(Component.translatable("livingseasons.wish.too_late", wish.townName()).withStyle(ChatFormatting.GRAY));
			giveUp(player); // someone else was faster
			return;
		}
		Breed breed = breed(wish.breed());
		if (breed == null) {
			giveUp(player); // its mod is gone
			return;
		}
		TamableAnimal dragon = wish.dragon().isPresent() && level.getEntity(wish.dragon().get()) instanceof TamableAnimal d && !d.isRemoved() ? d : null;
		if (dragon == null) {
			missing(player, level, wish, breed);
			return;
		}
		MISSING.remove(player.getUUID());
		if (dragon.getTarget() instanceof Player) {
			dragon.setTarget(null);
		}
		if (!wish.isLed()) {
			return;
		}
		if (wish.where().distSqr(dragon.blockPosition()) > 64) {
			player.setAttached(WISH, wish = wish.at(dragon.blockPosition()));
		}
		if (dragon.distanceToSqr(player) > 48 * 48 && !breed.isSitting(dragon) && !dragon.isLeashed() && !dragon.isPassenger() && player.onGround()) {
			toFriend(dragon, player);
		}
		Town there = Towns.at(level, dragon.blockPosition());
		if (there != null && there.id().equals(wish.town()) && player.distanceToSqr(dragon) < 48 * 48) {
			arrive(player, level, there, dragon, breed);
		}
	}

	/** Puts a dragon that cannot get there beside its friend. */
	static void toFriend(TamableAnimal dragon, ServerPlayer friend) {
		Vec3 beside = spot(friend.level(), friend.blockPosition());
		if (beside != null) {
			dragon.teleportTo(beside.x, beside.y, beside.z);
			dragon.getNavigation().stop();
		}
	}

	/** Puts the keeper of a village on its square. */
	static void toSquare(TamableAnimal dragon) {
		ServerLevel level = (ServerLevel) dragon.level();
		BlockPos home = bond(dragon).home();
		Vec3 at = level.isLoaded(home) ? spot(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home)) : null;
		if (at != null) {
			dragon.teleportTo(at.x, at.y, at.z);
			dragon.getNavigation().stop();
		}
	}

	/** Near its nest, or where it was seen last, the dragon should be there. */
	private static void missing(ServerPlayer player, ServerLevel level, Wish wish, Breed breed) {
		BlockPos where = wish.where();
		if (Math.hypot(where.getX() - player.getX(), where.getZ() - player.getZ()) > 60 || !level.isLoaded(where) || !level.isPositionEntityTicking(where)) {
			MISSING.remove(player.getUUID());
			return;
		}
		if (MISSING.merge(player.getUUID(), 1, Integer::sum) < 3) {
			return;
		}
		MISSING.remove(player.getUUID());
		BlockPos ground = wish.isLed() ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, where) : open(level, where);
		Vec3 at = ground != null && level.getFluidState(ground.below()).isEmpty() ? spot(level, ground) : null;
		if (at == null) {
			// Nobody could lie down here. It has moved on a little.
			player.setAttached(WISH, wish.at(where.offset(player.getRandom().nextInt(61) - 30, 0, player.getRandom().nextInt(61) - 30)));
			return;
		}
		TamableAnimal dragon = put(level, breed, at, new Bond(wish.isLed() ? Stage.LED : Stage.SHY, player.getUUID(), wish.town(), wish.breed(), BlockPos.containing(at)));
		if (dragon == null) {
			return;
		}
		boolean known = wish.isFound();
		player.setAttached(WISH, wish.at(BlockPos.containing(at)).with(Optional.of(dragon.getUUID())));
		if (wish.isLed()) {
			breed.follow(dragon, player);
		} else {
			breed.settle(dragon, BlockPos.containing(at), 14);
			if (!known) {
				Stories.news(player, "livingseasons.wish.found", "livingseasons.wish.found.text", "", Sign.FRIEND);
			}
		}
	}

	private static @Nullable Vec3 spot(ServerLevel level, BlockPos ground) {
		Vec3 at = Guard.placeNear(level, ground, 1);
		return at != null ? at : Guard.placeNear(level, ground, 8);
	}

	/** The most open and even spot around a place, or null if there is no land. */
	private static @Nullable BlockPos open(ServerLevel level, BlockPos around) {
		BlockPos best = null;
		int least = Integer.MAX_VALUE;
		for (int dx = -40; dx <= 40; dx += 8) {
			for (int dz = -40; dz <= 40; dz += 8) {
				BlockPos at = around.offset(dx, 0, dz);
				if (!level.isLoaded(at)) {
					continue;
				}
				at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, at);
				if (!level.getFluidState(at.below()).isEmpty()) {
					continue;
				}
				int rough = (Math.abs(dx) + Math.abs(dz)) / 8;
				for (int x = -9; x <= 9; x += 3) {
					for (int z = -9; z <= 9; z += 3) {
						int off = Math.abs(level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX() + x, at.getZ() + z) - at.getY());
						rough += off > 2 ? off + 4 : off;
					}
				}
				if (rough < least) {
					least = rough;
					best = at;
				}
			}
		}
		return best;
	}

	private static @Nullable TamableAnimal put(ServerLevel level, Breed breed, Vec3 at, Bond bond) {
		TamableAnimal dragon = breed.make(level);
		if (dragon == null) {
			return null;
		}
		dragon.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360, 0);
		dragon.setPersistenceRequired();
		dragon.setAttached(BOND, bond);
		return level.addFreshEntity(dragon) ? dragon : null;
	}

	/** Brings the keeper of a village back that has recovered, or that got lost. */
	private static void attend(ServerPlayer player, ServerLevel level, Town town) {
		Keeper keeper = keeper(level.getServer(), town.id());
		Breed breed = keeper == null ? null : breed(keeper.breed());
		if (breed == null || keeper.back() > level.getGameTime() || level.getEntity(keeper.dragon()) != null || !level.isLoaded(town.center()) || !level.isPositionEntityTicking(town.center())
			|| level.getServer().getTickCount() % 200 >= 20 || !town.center().closerToCenterThan(new Vec3(player.getX(), town.center().getY(), player.getZ()), 40)) {
			return;
		}
		Vec3 at = Guard.placeNear(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center()), 10);
		if (at == null) {
			return;
		}
		TamableAnimal dragon = breed.make(level);
		if (dragon == null) {
			return;
		}
		// First written down, because only the one in the book may stay.
		keep(level.getServer(), new Keeper(town.id(), keeper.breed(), keeper.friend(), dragon.getUUID(), 0));
		dragon.snapTo(at.x, at.y, at.z, 0, 0);
		dragon.setPersistenceRequired();
		dragon.setAttached(BOND, new Bond(Stage.KEEPER, keeper.friend(), town.id(), keeper.breed(), town.center()));
		if (level.addFreshEntity(dragon)) {
			breed.settle(dragon, home(level, town), ROUNDS);
		}
	}

	/** The middle of a village, at the height of its square. */
	private static BlockPos home(ServerLevel level, Town town) {
		return level.isLoaded(town.center()) ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center()) : town.center();
	}

	private static void arrive(ServerPlayer player, ServerLevel level, Town town, TamableAnimal dragon, Breed breed) {
		keep(level.getServer(), new Keeper(town.id(), breed.id(), player.getUUID(), dragon.getUUID(), 0));
		end(player, 3);
		BlockPos home = home(level, town);
		Cargo.setDown(dragon);
		dragon.setAttached(BOND, new Bond(Stage.KEEPER, player.getUUID(), town.id(), breed.id(), home));
		dragon.setOwnerReference(null);
		dragon.setTame(false, false);
		breed.sit(dragon, false);
		dragon.dropLeash();
		breed.settle(dragon, home, ROUNDS);
		level.sendParticles(ParticleTypes.HEART, dragon.getX(), dragon.getY(1.1), dragon.getZ(), 14, 1, 0.5, 1, 0);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, dragon.getX(), dragon.getY(0.6), dragon.getZ(), 30, 2, 1, 2, 0);
		for (var villager : level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, dragon.getBoundingBox().inflate(24))) {
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY(1), villager.getZ(), 6, 0.3, 0.3, 0.3, 0);
		}
		level.playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1.1f);
		Villages.thank(player, town, 250, "dragon");
		Stories.news(player, "livingseasons.wish.home", "livingseasons.wish.home.text", town.name(), Sign.DONE);
		for (String line : REWARDS) {
			Stories.give(player, Stories.reward(level, player, line));
		}
		player.giveExperiencePoints(200);
		Paths.add(player, Path.RIDER, 250);
		Deeds.event(player, "village_dragon", breed.id(), 1);
	}

	// --- Between a player and a dragon ---

	private static InteractionResult clicked(ServerPlayer player, TamableAnimal dragon, InteractionHand hand) {
		Bond bond = bond(dragon);
		Breed breed = bond == null ? null : breed(bond.breed());
		ItemStack stack = player.getItemInHand(hand);
		if (breed == null || stack.is(Items.NAME_TAG) || bond.stage() == Stage.LED && stack.is(Items.LEAD)) {
			return InteractionResult.PASS;
		}
		boolean food = breed.eats(dragon, stack);
		if (!food) {
			if (hand == InteractionHand.OFF_HAND) {
				return InteractionResult.FAIL;
			}
			// Someone may hold out the food in the other hand.
			if (breed.eats(dragon, player.getOffhandItem())) {
				return InteractionResult.PASS;
			}
			if (bond.stage() == Stage.LED) {
				if (dragon.isOwnedBy(player)) {
					breed.sit(dragon, !breed.isSitting(dragon));
					say(player, breed.isSitting(dragon) ? "waits_here" : "comes", true);
				}
			} else {
				say(player, bond.stage() == Stage.SHY ? "hungry" : "watches", true, breed.title());
			}
			return InteractionResult.SUCCESS_SERVER;
		}
		long now = player.level().getGameTime();
		if (CHEWING.getOrDefault(dragon.getUUID(), 0L) > now) {
			say(player, "chews", false);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (bond.stage() == Stage.SHY && !bond.friend().equals(player.getUUID())) {
			say(player, "other", false);
			return InteractionResult.SUCCESS_SERVER;
		}
		boolean loved = breed.loves(dragon, stack);
		stack.consume(1, player);
		CHEWING.put(dragon.getUUID(), now + CHEWS);
		dragon.heal(8);
		dragon.playSound(SoundEvents.GENERIC_EAT.value(), 1, 1.1f);
		player.level().sendParticles(ParticleTypes.HEART, dragon.getX(), dragon.getY(1.1), dragon.getZ(), loved ? 6 : 3, 0.5, 0.3, 0.5, 0);
		if (bond.stage() == Stage.SHY) {
			fed(player, dragon, breed, loved);
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	private static void fed(ServerPlayer player, TamableAnimal dragon, Breed breed, boolean loved) {
		Wish wish = wish(player);
		if (wish == null) {
			return;
		}
		wish = wish.trusting(wish.trust() + (loved ? 2 : 1));
		player.setAttached(WISH, wish);
		if (!wish.isLed()) {
			say(player, loved ? "loves" : "trusts", true, wish.trust(), Wish.TRUSTS);
			return;
		}
		Bond bond = bond(dragon);
		dragon.setAttached(BOND, new Bond(Stage.LED, bond.friend(), bond.town(), bond.breed(), bond.home()));
		breed.follow(dragon, player);
		dragon.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 0.8f);
		player.level().sendParticles(ParticleTypes.HEART, dragon.getX(), dragon.getY(1.1), dragon.getZ(), 12, 0.8, 0.5, 0.8, 0);
		Stories.news(player, "livingseasons.wish.won", "livingseasons.wish.won.text", wish.townName(), Sign.FRIEND);
	}

	/** Costs some of the good name in the village, and trust. */
	private static void hurt(ServerPlayer player, Entity dragon) {
		long now = player.level().getGameTime();
		if (HURT.getOrDefault(dragon.getUUID(), 0L) > now) {
			return;
		}
		HURT.put(dragon.getUUID(), now + 100);
		Bond bond = bond(dragon);
		Town town = Towns.get(player.level().getServer(), bond.town());
		if (town != null) {
			Villages.thank(player, town, -40, "dragon_hurt");
		}
		Wish wish = wish(player);
		if (bond.stage() == Stage.SHY && wish != null && bond.friend().equals(player.getUUID())) {
			player.setAttached(WISH, wish.trusting(wish.trust() - 2));
		}
	}

	/** Beaten: it gets away to heal, and can be won over again. The keeper of a village comes back by itself. */
	private static void flee(TamableAnimal dragon) {
		ServerLevel level = (ServerLevel) dragon.level();
		Bond bond = bond(dragon);
		poof(dragon);
		dragon.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2, 1);
		if (bond.stage() == Stage.KEEPER) {
			Keeper keeper = keeper(level.getServer(), bond.town());
			if (keeper != null) {
				keep(level.getServer(), new Keeper(keeper.town(), keeper.breed(), keeper.friend(), keeper.dragon(), level.getGameTime() + RECOVERS));
			}
			level.players().stream().filter(p -> p.distanceToSqr(dragon) < 80 * 80).forEach(p -> p.sendSystemMessage(Component.translatable("livingseasons.wish.beaten").withStyle(ChatFormatting.GOLD)));
		} else {
			ServerPlayer friend = level.getServer().getPlayerList().getPlayer(bond.friend());
			Wish wish = friend == null ? null : wish(friend);
			Town town = Towns.get(level.getServer(), bond.town());
			BlockPos nest = town == null ? null : nest(level, town, level.getRandom());
			if (wish != null && nest != null) {
				friend.setAttached(WISH, wish.at(nest).trusting(2).with(Optional.empty()));
				friend.sendSystemMessage(Component.translatable("livingseasons.wish.fled").withStyle(ChatFormatting.GOLD));
			}
		}
		dragon.discard();
	}

	private static void poof(Entity dragon) {
		((ServerLevel) dragon.level()).sendParticles(ParticleTypes.CLOUD, dragon.getX(), dragon.getY(0.5), dragon.getZ(), 40, 1, 0.8, 1, 0.05);
	}
}
