package net.livingseasons.dragon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What a world remembers about its elder dragons, and what each player knows about them.
 *
 * <p>There is never more than one wild one: it sleeps in its lair, and after it was beaten it is back there a while later.
 * Everyone who has beaten it has one of their own, which only they can call and steer, so that on a server nobody is too
 * late and nobody has to share. The world knows the ids of the dragons that count, and any other one that turns up,
 * because it was left in a place that nobody visits, vanishes.
 */
final class ElderStory {
	/**
	 * The elder dragon of one player, and how often they have beaten the wild one.
	 *
	 * @param dragon  no id while it is healing or was never called
	 * @param wins    0 for those who won before anyone counted
	 * @param againAt when they can fight the wild one again
	 */
	record Mount(Optional<UUID> dragon, long healedAt, int wins, long againAt) {
		static final Codec<Mount> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.optionalFieldOf("dragon").forGetter(Mount::dragon),
			Codec.LONG.optionalFieldOf("healed_at", 0L).forGetter(Mount::healedAt),
			Codec.INT.optionalFieldOf("wins", 0).forGetter(Mount::wins),
			Codec.LONG.optionalFieldOf("again_at", 0L).forGetter(Mount::againAt)
		).apply(i, Mount::new));
		static final Mount NEW = new Mount(Optional.empty(), 0, 0, 0);

		Mount with(Optional<UUID> dragon, long healedAt) {
			return new Mount(dragon, healedAt, wins, againAt);
		}

		Mount won(long againAt) {
			return new Mount(dragon, healedAt, Math.max(1, wins) + 1, againAt);
		}

		Mount wonFirst(long againAt) {
			return new Mount(dragon, healedAt, 1, againAt);
		}
	}

	/**
	 * What the world remembers. It is saved with the End.
	 *
	 * @param dragon  the wild one
	 * @param friends everyone who has beaten it
	 * @param backAt  when the wild one is back in its lair after it was beaten
	 * @param mounts  the dragons of the friends
	 */
	record State(Optional<UUID> dragon, List<UUID> friends, long backAt, boolean lair, Map<UUID, Mount> mounts) {
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.optionalFieldOf("dragon").forGetter(State::dragon),
			UUIDUtil.CODEC.listOf().optionalFieldOf("friends", List.of()).forGetter(State::friends),
			Codec.LONG.optionalFieldOf("back_at", 0L).forGetter(State::backAt),
			Codec.BOOL.optionalFieldOf("lair", false).forGetter(State::lair),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Mount.CODEC).optionalFieldOf("mounts", Map.of()).forGetter(State::mounts)
		).apply(i, State::new));
		static final State NEW = new State(Optional.empty(), List.of(), 0, false, Map.of());

		State wild(@Nullable UUID dragon) {
			return new State(Optional.ofNullable(dragon), friends, backAt, lair, mounts);
		}

		State beaten(long backAt) {
			return new State(Optional.empty(), friends, backAt, lair, mounts);
		}

		State friend(UUID player) {
			if (friends.contains(player)) {
				return this;
			}
			List<UUID> all = new ArrayList<>(friends);
			all.add(player);
			return new State(dragon, List.copyOf(all), backAt, lair, mounts);
		}

		State built() {
			return new State(dragon, friends, backAt, true, mounts);
		}

		Mount mount(UUID player) {
			return mounts.getOrDefault(player, Mount.NEW);
		}

		State mount(UUID player, Mount mount) {
			Map<UUID, Mount> all = new HashMap<>(mounts);
			all.put(player, mount);
			return new State(dragon, friends, backAt, lair, Map.copyOf(all));
		}
	}

	private static final AttachmentType<State> STATE = AttachmentRegistry.<State>create(LivingSeasons.id("elder_dragon"), b -> b.persistent(State.CODEC));
	/** The kinds of their own dragons that have already told a player what they remember. */
	private static final AttachmentType<List<DragonKind>> TOLD = AttachmentRegistry.<List<DragonKind>>create(LivingSeasons.id("elder_told"), b -> b.persistent(DragonKind.CODEC.listOf()).copyOnDeath());
	/** Whether a player can read the recipe of the potion. */
	private static final AttachmentType<Boolean> LEARNED = AttachmentRegistry.<Boolean>create(LivingSeasons.id("elder_recipe"), b -> b.persistent(Codec.BOOL).copyOnDeath());
	/** Whether whoever last worked at a brewing stand knows how to brew the potion. */
	private static final AttachmentType<Boolean> SKILLED = AttachmentRegistry.<Boolean>create(LivingSeasons.id("elder_brewer"), b -> b.persistent(Codec.BOOL));
	/** The time from which a friend can brush it again. */
	static final AttachmentType<Long> BRUSHED = AttachmentRegistry.<Long>create(LivingSeasons.id("elder_brushed"), b -> b.persistent(Codec.LONG).copyOnDeath());
	private static final float CHEST_CHANCE = 0.12f;

	private ElderStory() {
	}

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.dimension() == Level.END) {
				ElderLair.tick(level);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Dragon dragon && !(dragon instanceof ElderDragon) && dragon.isWild() && dragon.level() instanceof ServerLevel level && source.getEntity() instanceof ServerPlayer) {
				dragon.spawnAtLocation(level, new ItemStack(ElderItems.memory(dragon.kind())));
			}
		});
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			String path = table.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
			if ((path.equals("chests/end_ruins") || path.equals("chests/end_bones") || path.equals("chests/end_observatory") || path.equals("chests/end_nest") || path.equals("chests/end_city_treasure"))
				&& context.getRandom().nextFloat() < CHEST_CHANCE) {
				drops.add(new ItemStack(ElderItems.memory(DragonKind.of(context.getRandom().nextInt(DragonKind.values().length)))));
			}
		});
	}

	// --- The world ---

	static State state(MinecraftServer server) {
		ServerLevel end = server.getLevel(Level.END);
		return end == null ? State.NEW : end.getAttachedOrElse(STATE, State.NEW);
	}

	static void remember(MinecraftServer server, State state) {
		ServerLevel end = server.getLevel(Level.END);
		if (end != null) {
			end.setAttached(STATE, state);
		}
	}

	static boolean isFriend(ServerPlayer player) {
		return state(player.level().getServer()).friends.contains(player.getUUID());
	}

	private static @Nullable ElderDragon find(MinecraftServer server, Optional<UUID> id) {
		return id.map(uuid -> server.overworld().getEntityInAnyDimension(uuid)).orElse(null) instanceof ElderDragon elder && !elder.isRemoved() ? elder : null;
	}

	/** The wild one, if it is loaded. */
	static @Nullable ElderDragon dragon(MinecraftServer server) {
		return find(server, state(server).dragon);
	}

	/** The one of this player, if it is loaded. */
	static @Nullable ElderDragon own(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return find(server, state(server).mount(player.getUUID()).dragon);
	}

	/** Whether the world counts on this dragon: as the wild one, or as the one of its owner. */
	static boolean counts(MinecraftServer server, ElderDragon elder) {
		State state = state(server);
		Optional<UUID> id = !elder.isTame() ? state.dragon : elder.getOwnerReference() == null ? Optional.empty() : state.mount(elder.getOwnerReference().getUUID()).dragon;
		return id.map(elder.getUUID()::equals).orElse(false);
	}

	private static @Nullable ElderDragon make(ServerLevel level, Vec3 at, float yaw, @Nullable ElderDragon before) {
		ElderDragon elder = Elder.DRAGON.create(level, EntitySpawnReason.TRIGGERED);
		if (elder == null) {
			return null;
		}
		elder.snapTo(at.x, at.y, at.z, yaw, 0);
		elder.setYBodyRot(yaw);
		elder.setYHeadRot(yaw);
		elder.setUnique();
		if (before != null) {
			elder.setHealth(before.getHealth());
			elder.setCustomName(before.getCustomName());
			before.ejectPassengers();
			before.discard();
		}
		return elder;
	}

	/** Puts the wild one into the world at this place, and lets the one from elsewhere vanish. */
	static @Nullable ElderDragon bring(ServerLevel level, Vec3 at, float yaw) {
		MinecraftServer server = level.getServer();
		ElderDragon elder = make(level, at, yaw, dragon(server));
		if (elder != null) {
			remember(server, state(server).wild(elder.getUUID()));
			level.addFreshEntity(elder);
		}
		return elder;
	}

	/** The dragon that was wild until now belongs to this player from here on. */
	static void give(ElderDragon elder, ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		State state = state(server);
		if (state.dragon.map(elder.getUUID()::equals).orElse(false)) {
			state = state.wild(null);
		}
		remember(server, state.mount(player.getUUID(), state.mount(player.getUUID()).with(Optional.of(elder.getUUID()), 0)));
		elder.belongTo(player);
	}

	/** Puts a player's own one into the world at this place, in the air, and lets the one from elsewhere vanish. */
	static @Nullable ElderDragon bringOwn(ServerPlayer player, Vec3 at, float yaw) {
		ElderDragon elder = make(player.level(), at, yaw, own(player));
		if (elder != null) {
			give(elder, player);
			elder.setFlying(true);
			player.level().addFreshEntity(elder);
		}
		return elder;
	}

	/** A player's own one fell, and needs time to heal. */
	static void fell(MinecraftServer server, UUID owner, long healedAt) {
		State state = state(server);
		remember(server, state.mount(owner, state.mount(owner).with(Optional.empty(), healedAt)));
	}

	/** How often this player has beaten it. */
	static int wins(ServerPlayer player) {
		return isFriend(player) ? Math.max(1, state(player.level().getServer()).mount(player.getUUID()).wins) : 0;
	}

	/** Ticks until this friend can fight the wild one again. */
	static long untilRematch(MinecraftServer server, UUID player) {
		return Math.max(0, state(server).mount(player).againAt - server.overworld().getGameTime());
	}

	/** When someone who wins now can fight it again. */
	static long nextRematch(MinecraftServer server) {
		return server.overworld().getGameTime() + Math.max(0, ElderConfig.INSTANCE.rematchDays) * 24000L;
	}

	/** Brings their dragon to a friend who blows the horn. */
	static boolean call(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (!isFriend(player)) {
			return say(player, "unknown");
		}
		if (ElderLair.isFightNear(player)) {
			return say(player, "not_against_its_own");
		}
		long left = state(server).mount(player.getUUID()).healedAt - server.overworld().getGameTime();
		if (left > 0) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.heals", (left + 1199) / 1200), true);
			return false;
		}
		ElderDragon now = own(player);
		if (now != null && now.hasPassenger(player)) {
			return say(player, "here");
		}
		if (now != null && now.level() == player.level() && now.distanceTo(player) < 24) {
			now.setOrderedToSit(false);
			return say(player, "here");
		}
		// Out of the sky behind the player, as high as there is room for it.
		Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-22);
		for (int up : new int[]{34, 24, 16, 9, 4, 1}) {
			for (double far : new double[]{1, 0.5, 0, -0.6}) {
				Vec3 at = player.position().add(back.scale(far)).add(0, up, 0);
				if (at.y + 8 < player.level().getMaxY() + 200 && player.level().noCollision(Elder.DRAGON.getDimensions().makeBoundingBox(at))) {
					ElderDragon elder = bringOwn(player, at, player.getYRot());
					if (elder != null) {
						elder.playSound(SoundEvents.ENDER_DRAGON_GROWL, 8, 0.6f);
						player.sendSystemMessage(Component.translatable("livingseasons.elder.comes").withStyle(ChatFormatting.GOLD), true);
						return true;
					}
				}
			}
		}
		return say(player, "no_room");
	}

	private static boolean say(ServerPlayer player, String key) {
		player.sendSystemMessage(Component.translatable("livingseasons.elder." + key), true);
		return false;
	}

	// --- What a player knows ---

	/** A player's own grown dragon tastes a star shard and remembers the one that all seven come from. Once for each kind. */
	static boolean tell(ServerPlayer player, Dragon dragon, ItemStack shard) {
		DragonKind kind = dragon.kind();
		List<DragonKind> told = player.getAttachedOrElse(TOLD, List.of());
		if (told.contains(kind)) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.told", dragon.getDisplayName(), kind.title()), true);
			return false;
		}
		List<DragonKind> all = new ArrayList<>(told);
		all.add(kind);
		player.setAttached(TOLD, List.copyOf(all));
		shard.consume(1, player);
		player.getInventory().placeItemBackInInventory(new ItemStack(ElderItems.memory(kind)), Prediction.SERVER_ONLY);
		player.sendSystemMessage(Component.translatable("livingseasons.elder.memory." + kind.getSerializedName()).withStyle(ChatFormatting.ITALIC).withColor(kind.color));
		Vec3 at = dragon.mouth();
		player.level().sendParticles(new DustParticleOptions(kind.color, 1.6f), at.x, at.y, at.z, 40, 0.6, 0.6, 0.6, 0);
		dragon.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3, 0.6f);
		Deeds.event(player, "elder", "memory", 1);
		return true;
	}

	/** The best Alchemy level ever. A game in which that skill does not exist takes Enchanting for it. */
	private static int alchemy(ServerPlayer player) {
		if (!SkillsConfig.INSTANCE.skills) {
			return Skill.MAX_LEVEL;
		}
		Skill skill = Skill.ENCHANTING;
		for (Skill s : Skill.values()) {
			if (s.name().equals("ALCHEMY")) {
				skill = s;
			}
		}
		return Skills.data(player).bestLevel(skill);
	}

	static boolean knowsRecipe(ServerPlayer player) {
		return player.getAttachedOrElse(LEARNED, false);
	}

	/** Reads the recipe on the chart, if the player has the skill for it. */
	static void learn(ServerPlayer player) {
		int need = ElderConfig.INSTANCE.learnAlchemy;
		if (alchemy(player) < need && !player.isCreative()) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.recipe.hard", need).withStyle(ChatFormatting.GRAY));
			return;
		}
		player.setAttached(LEARNED, true);
		player.sendSystemMessage(Component.translatable("livingseasons.elder.recipe.learned", ElderConfig.INSTANCE.brewAlchemy).withStyle(ChatFormatting.LIGHT_PURPLE));
		player.playSound(SoundEvents.PLAYER_LEVELUP, 1, 0.6f);
		Deeds.event(player, "elder", "recipe", 1);
	}

	/** Whoever opens a brewing stand is the one who brews there from now on. */
	static void worksAt(ServerPlayer player, BrewingStandBlockEntity stand) {
		boolean skilled = player.isCreative() || knowsRecipe(player) && alchemy(player) >= ElderConfig.INSTANCE.brewAlchemy;
		stand.setAttached(SKILLED, skilled);
		if (!skilled && stand.getItem(3).is(net.livingseasons.end.EndItems.ENDER_AMBER)) {
			player.sendSystemMessage(knowsRecipe(player) ? Component.translatable("livingseasons.elder.brew.hard", ElderConfig.INSTANCE.brewAlchemy) : Component.translatable("livingseasons.elder.brew.unknown"), true);
		}
	}

	/** Whether what is in this stand may be brewed: ender amber only makes something for those who know how. */
	static boolean mayBrew(BrewingStandBlockEntity stand) {
		return !stand.getItem(3).is(net.livingseasons.end.EndItems.ENDER_AMBER) || stand.getAttachedOrElse(SKILLED, false);
	}
}
