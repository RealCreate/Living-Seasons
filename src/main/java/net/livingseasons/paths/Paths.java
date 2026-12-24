package net.livingseasons.paths;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.Danger;
import net.livingseasons.paths.PathGoals.Event;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Paths: five ways to play that never end. Every XP a skill earns also counts for its path, even when the skill is at its highest
 * level or waits for a trial. For other code: {@link #main} and {@link #add}.
 */
public final class Paths {
	public static final AttachmentType<PathData> DATA = AttachmentRegistry.<PathData>create(LivingSeasons.id("paths"), b -> b
		.persistent(PathData.CODEC).copyOnDeath().initializer(() -> PathData.EMPTY).syncWith(PathData.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	/** The danger level where the far lands begin for quests, at 2100 blocks from the start. */
	static final int FAR = 4;
	/** Those who played before paths existed find this many of the gifts they would have had. */
	private static final int GIFTS_AT_START = 5;

	private Paths() {
	}

	public static void init() {
		PathQuests.init();
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> PathsCommand.register(dispatcher));
		// After Skills, which turns even older progress into levels.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> joined(handler.player));
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof ServerPlayer player && killed instanceof Enemy) {
				String type = BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).getPath();
				PathQuests.happened(player, Event.SLAY, type, 1);
				if (Danger.level(level, killed.blockPosition()) >= FAR) {
					PathQuests.happened(player, Event.SLAY_FAR, type, 1);
				}
				if (player.getVehicle() instanceof LivingEntity mount && mount.getControllingPassenger() == player) {
					PathQuests.happened(player, Event.SLAY_RIDING, type, 1);
				}
				PathPerks.onKill(player);
			}
		});
	}

	public static boolean on() {
		return SkillsConfig.INSTANCE.skills && SkillsConfig.INSTANCE.paths;
	}

	public static PathData data(Player player) {
		return player.getAttachedOrElse(DATA, PathData.EMPTY);
	}

	/** The path a player cares about most, or null if none is chosen. */
	public static @Nullable Path main(Player player) {
		return on() ? data(player).mainPath() : null;
	}

	/** Whether a player has this perk now. */
	public static boolean has(Player player, PathPerk perk) {
		return on() && data(player).has(perk);
	}

	/** What the levels of a path give a player now. */
	public static float bonus(Player player, Path path) {
		return on() ? path.bonusAt(data(player).level(path)) : 0;
	}

	/** The title of the main path, such as "Knight". */
	public static @Nullable String title(Player player) {
		Path main = main(player);
		return main == null ? null : data(player).title(main);
	}

	private static void joined(ServerPlayer player) {
		if (!on()) {
			return;
		}
		if (!player.hasAttached(DATA)) {
			PathData data = PathData.EMPTY;
			SkillData skills = Skills.data(player);
			for (Path path : Path.values()) {
				double xp = 0;
				for (Skill skill : path.skills) {
					xp += skills.xp(skill);
					for (int i = 0; i < skills.prestige(skill); i++) {
						xp += Leveling.totalXpFor(Skill.MAX_LEVEL, i);
					}
				}
				data = data.withXp(path, (long) (xp * path.weight));
				data = data.withGift(path, Math.max(1, data.level(path) - GIFTS_AT_START));
			}
			player.setAttached(DATA, data);
			if (!skills.equals(SkillData.EMPTY)) {
				player.sendSystemMessage(Component.literal("New: paths! ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
					.append(Component.literal("Your skills already took you some way along them. Press K, turn to Paths and pick your main path.").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withBold(false))));
			}
		}
		PathQuests.fill(player);
	}

	// --- XP ---

	/** Every XP a skill earns, also what the skill itself has no room for. */
	public static void fromSkill(ServerPlayer player, Skill skill, int amount) {
		Path path = Path.of(skill);
		add(player, path, Math.max(1, Math.round(amount * path.weight)));
	}

	/** Gives XP on a path. The main path gets half as much again. */
	public static void add(ServerPlayer player, Path path, int amount) {
		if (!on() || amount <= 0 || player.isCreative() || player.isSpectator()) {
			return;
		}
		PathData before = data(player);
		boolean main = before.mainPath() == path;
		if (main) {
			amount = Math.round(amount * (1 + SkillsConfig.INSTANCE.mainPathBonus));
		}
		PathData after = before.withXp(path, before.xp(path) + amount);
		player.setAttached(DATA, after);
		int from = before.level(path);
		int to = after.level(path);
		if (to > from) {
			climbed(player, path, from, to, main);
		}
	}

	private static void climbed(ServerPlayer player, Path path, int from, int to, boolean main) {
		boolean titled = to / Path.TITLE_LEVELS > from / Path.TITLE_LEVELS;
		if (titled) {
			player.sendSystemMessage(Component.literal(path.displayName + " path level " + to + ". ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal("You are now a " + path.title(to) + ". A big gift waits in your book (K).").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withBold(false))));
			player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1f);
		} else if (main) {
			player.sendSystemMessage(Component.literal(path.displayName + " path level " + to).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal("  A gift waits in your book (K).").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		}
		for (PathPerk perk : PathPerk.of(path)) {
			if (from < perk.level && to >= perk.level) {
				player.sendSystemMessage(Component.literal("New perk: " + perk.displayName + ". ").withStyle(ChatFormatting.AQUA)
					.append(Component.literal(perk.description).withStyle(ChatFormatting.GRAY)));
			}
		}
		if (main && titled) {
			showTitle(player);
		}
	}

	// --- Choices, from the book ---

	static void choose(ServerPlayer player, Path path) {
		player.setAttached(DATA, data(player).withMain(path));
		PathPerks.refresh(player);
		showTitle(player);
		player.sendSystemMessage(Component.literal("Your main path is now " + path.displayName + ". ").withStyle(ChatFormatting.GOLD)
			.append(Component.literal("The others keep growing too, and all your perks stay.").withStyle(ChatFormatting.GRAY)));
		player.level().playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8f, 1f);
	}

	/** Hands over every gift that waits on a path. */
	static int takeGifts(ServerPlayer player, Path path) {
		PathData data = data(player);
		int waiting = data.waiting(path);
		if (waiting == 0) {
			return 0;
		}
		int to = data.level(path);
		player.setAttached(DATA, data.withGift(path, to));
		for (int level = data.gift(path) + 1; level <= to; level++) {
			for (ItemStack stack : PathGifts.of(path, level, player.getUUID(), player.level().registryAccess())) {
				player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
			}
		}
		player.inventoryMenu.broadcastChanges();
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 0.9f);
		return waiting;
	}

	static void set(ServerPlayer player, Path path, int level) {
		player.setAttached(DATA, data(player).withXp(path, Path.total(level)).withGift(path, Math.min(level, data(player).gift(path))));
		PathPerks.refresh(player);
		showTitle(player);
	}

	/** The list of players shows the title behind the name. */
	private static void showTitle(ServerPlayer player) {
		player.level().getServer().getPlayerList().broadcastAll(
			new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), List.of(player)));
	}

	// --- What happens in the world ---

	/** The things skills count for their trials. */
	public static void trial(ServerPlayer player, Trial.Kind kind, String key, int amount) {
		switch (kind) {
			case ARROW_KILL -> PathQuests.happened(player, Event.ARROW_KILL, key, 1);
			case BLOCK -> PathQuests.happened(player, Event.BLOCK, key, 1);
			case CHEST -> PathQuests.happened(player, Event.CHEST, key, 1);
			case MOVE -> PathQuests.happened(player, Event.MOVE, key, amount);
			case HARVEST -> PathQuests.happened(player, Event.HARVEST, key, 1);
			case ORE_MINED -> PathQuests.happened(player, Event.ORE_MINED, key, 1);
			case BLOCK_MINED -> PathQuests.happened(player, Event.BLOCK_MINED, key, 1);
			case TREE_FELLED -> PathQuests.happened(player, Event.TREE_FELLED, key, 1);
			case BREED -> PathQuests.happened(player, Event.BREED, key, 1);
			case DUG -> PathQuests.happened(player, Event.DUG, key, 1);
			case CATCH -> PathQuests.happened(player, Event.CATCH, key, 1);
			case RIDE -> PathQuests.happened(player, Event.RIDE, key, amount);
			case TAME -> PathQuests.happened(player, Event.TAME, key, 1);
			case CARVE -> PathQuests.happened(player, Event.CARVE, key, 1);
			case BREW -> PathQuests.happened(player, Event.BREW, key, 1);
			default -> {
			}
		}
	}

	/** The things advancements count that skills do not. */
	public static void deed(ServerPlayer player, String kind, String key) {
		switch (kind) {
			case "place" -> PathQuests.happened(player, Event.PLACE, key, 1);
			case "quest" -> {
				add(player, Path.TRADER, 60);
				PathQuests.happened(player, Event.QUEST, key, 1);
			}
			case "caravan" -> {
				add(player, Path.TRADER, 150);
				PathQuests.happened(player, Event.CARAVAN, key, 1);
			}
			default -> {
			}
		}
	}

	/** A trade with a villager or a wandering trader. */
	public static void traded(ServerPlayer player, MerchantOffer offer) {
		if (!on() || player.isCreative()) {
			return;
		}
		int earned = offer.getResult().is(Items.EMERALD) ? offer.getResult().getCount() : 0;
		int spent = emeralds(offer.getCostA()) + emeralds(offer.getCostB());
		add(player, Path.TRADER, 4 + 2 * Math.max(earned, Math.min(spent, 32)));
		PathQuests.happened(player, Event.TRADE, "", 1);
		PathQuests.happened(player, Event.EARN, "", earned);
		PathQuests.happened(player, Event.SPEND, "", spent);
		if (player.getRandom().nextFloat() < bonus(player, Path.TRADER)) {
			player.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD), Prediction.SERVER_ONLY);
		}
	}

	private static int emeralds(ItemStack stack) {
		return stack.is(Items.EMERALD) ? stack.getCount() : 0;
	}
}
