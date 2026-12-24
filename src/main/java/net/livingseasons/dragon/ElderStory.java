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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What a world remembers about its one elder dragon, and what each player knows about it.
 *
 * <p>There is never more than one: the world knows the id of the dragon that counts, and any other one that turns up,
 * because it was left in a place that nobody visits, vanishes. Everyone who has beaten it is its friend and can call it,
 * so on a server nobody is too late: whoever comes after the first finds the way to the same dragon and earns it too.
 */
final class ElderStory {
	/** What the world remembers. It is saved with the End. */
	record State(Optional<UUID> dragon, List<UUID> friends, long healedAt, float health, boolean lair) {
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.optionalFieldOf("dragon").forGetter(State::dragon),
			UUIDUtil.CODEC.listOf().optionalFieldOf("friends", List.of()).forGetter(State::friends),
			Codec.LONG.optionalFieldOf("healed_at", 0L).forGetter(State::healedAt),
			Codec.FLOAT.optionalFieldOf("health", 0f).forGetter(State::health),
			Codec.BOOL.optionalFieldOf("lair", false).forGetter(State::lair)
		).apply(i, State::new));
		static final State NEW = new State(Optional.empty(), List.of(), 0, 0, false);

		State with(@Nullable UUID dragon) {
			return new State(Optional.ofNullable(dragon), friends, healedAt, health, lair);
		}

		State fallen(long healedAt) {
			return new State(Optional.empty(), friends, healedAt, 0, lair);
		}

		State friend(UUID player) {
			List<UUID> all = new ArrayList<>(friends);
			all.add(player);
			return new State(dragon, List.copyOf(all), healedAt, health, lair);
		}

		State built() {
			return new State(dragon, friends, healedAt, health, true);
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

	/** The dragon that counts, if it is loaded. */
	static @Nullable ElderDragon dragon(MinecraftServer server) {
		return state(server).dragon.map(id -> server.overworld().getEntityInAnyDimension(id)).orElse(null) instanceof ElderDragon elder && !elder.isRemoved() ? elder : null;
	}

	/** Puts the one dragon into the world at this place, and lets the one from elsewhere vanish. */
	static @Nullable ElderDragon bring(ServerLevel level, Vec3 at, float yaw) {
		MinecraftServer server = level.getServer();
		ElderDragon before = dragon(server);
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
			before.ejectPassengers();
			before.discard();
		}
		remember(server, state(server).with(elder.getUUID()));
		level.addFreshEntity(elder);
		return elder;
	}

	/** Brings it to a friend who blows the horn. */
	static boolean call(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		State state = state(server);
		if (!state.friends.contains(player.getUUID())) {
			return say(player, "stranger");
		}
		long left = state.healedAt - server.overworld().getGameTime();
		if (left > 0) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.heals", (left + 1199) / 1200), true);
			return false;
		}
		ElderDragon now = dragon(server);
		if (now != null && now.fight != null) {
			return say(player, "fights");
		}
		if (now != null && now.isVehicle()) {
			return say(player, now.hasPassenger(player) ? "here" : "taken");
		}
		if (now != null && now.level() == player.level() && now.distanceTo(player) < 24) {
			now.belongTo(player);
			now.setOrderedToSit(false);
			return say(player, "here");
		}
		// Out of the sky behind the player, as high as there is room for it.
		Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-22);
		for (int up : new int[]{34, 24, 16, 9, 4, 1}) {
			for (double far : new double[]{1, 0.5, 0, -0.6}) {
				Vec3 at = player.position().add(back.scale(far)).add(0, up, 0);
				if (at.y + 8 < player.level().getMaxY() + 200 && player.level().noCollision(Elder.DRAGON.getDimensions().makeBoundingBox(at))) {
					ElderDragon elder = bring(player.level(), at, player.getYRot());
					if (elder != null) {
						elder.belongTo(player);
						elder.setFlying(true);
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
