package net.livingseasons.skills;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.livingseasons.LivingSeasons;
import net.livingseasons.world.SeasonServer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tool and armor ranks. Progress only changes when something happens (a block breaks, a mob dies, you take a hit),
 * plus one cheap check every 10 seconds for players out in a blizzard, so it costs nothing per tick.
 */
public final class Skills {
	public static final AttachmentType<Ranks> RANKS = AttachmentRegistry.<Ranks>create(LivingSeasons.id("ranks"), b -> b
		.persistent(Ranks.CODEC)
		.copyOnDeath()
		.initializer(() -> Ranks.EMPTY)
		.syncWith(Ranks.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private static final int LONG_SHOT = 24;
	/** Trees the player started felling, found just before the first log broke. */
	private static final Map<ServerPlayer, long[]> PENDING_FELL = new WeakHashMap<>();

	private Skills() {
	}

	public static void init() {
		SkillsConfig.load();
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> RanksCommand.register(dispatcher));

		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer sp) {
				long[] logs = TreeFelling.treeAt(sp, level, pos, state);
				if (logs != null && logs[0] == pos.asLong()) {
					PENDING_FELL.put(sp, logs);
				} else {
					PENDING_FELL.remove(sp);
				}
			}
			return true;
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer sp && level instanceof ServerLevel serverLevel) {
				long[] logs = PENDING_FELL.remove(sp);
				if (logs != null && logs[0] == pos.asLong()) {
					TreeFelling.fell(serverLevel, sp, logs);
				}
				onBlockBroken(serverLevel, sp, pos, state);
			}
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof ServerPlayer sp && killed instanceof Enemy && source.getDirectEntity() == sp
				&& Track.forTool(sp.getMainHandItem()) == Track.SWORD) {
				addProgress(sp, Track.SWORD, 1);
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (damageTaken <= 0f) {
				return;
			}
			if (source.getDirectEntity() instanceof AbstractArrow && source.getEntity() instanceof ServerPlayer shooter && shooter != entity) {
				addProgress(shooter, Track.BOW, shooter.distanceTo(entity) >= LONG_SHOT ? 3 : 1);
			}
			if (entity instanceof ServerPlayer sp && armorPieces(sp) >= 2) {
				addProgress(sp, Track.ARMOR, Math.max(1, Math.round(damageTaken)));
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Skills::tick);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> TreeFelling.clear());
	}

	public static Ranks ranks(Player player) {
		return player.getAttachedOrElse(RANKS, Ranks.EMPTY);
	}

	public static void setProgress(ServerPlayer player, Track track, int value) {
		player.setAttached(RANKS, ranks(player).with(track, value));
	}

	public static void addProgress(ServerPlayer player, Track track, int amount) {
		if (!SkillsConfig.INSTANCE.ranks || amount <= 0 || player.isCreative() || player.isSpectator()) {
			return;
		}
		Ranks before = ranks(player);
		int oldRank = before.rank(track);
		Ranks after = before.with(track, before.progress(track) + amount);
		player.setAttached(RANKS, after);
		int newRank = after.rank(track);
		if (newRank > oldRank) {
			player.sendSystemMessage(Component.literal(track.displayName + " rank up: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(Track.RANK_NAMES[newRank]).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
				.append(Component.literal(" (" + perkText(track, newRank) + ")").withStyle(ChatFormatting.GRAY)));
			player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
		}
	}

	/** What a rank gives, for chat and /ranks. */
	public static String perkText(Track track, int rank) {
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		int pct = Math.round(cfg.toolBonusPerRank * rank * 100);
		return switch (track) {
			case AXE -> "fells a tree in " + Math.round(cfg.fellingTimeByRank[rank] * 100) + "% of the time it takes to chop each log, +" + pct + "% speed on other wood";
			case PICKAXE, SHOVEL -> "+" + pct + "% mining speed";
			case HOE -> Math.round(cfg.hoeExtraCropChancePerRank * rank * 100) + "% chance of an extra crop";
			case SWORD -> "+" + pct + "% sword damage";
			case BOW -> "+" + pct + "% arrow damage";
			case ARMOR -> "-" + Math.round(cfg.armorProtectionPerRank * rank * 100) + "% damage taken in armor, -"
				+ Math.round(cfg.armorColdResistPerRank * rank * 100) + "% freezing and hypothermia damage";
		};
	}

	public static int armorPieces(LivingEntity entity) {
		int pieces = 0;
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && !entity.getItemBySlot(slot).isEmpty()) {
				pieces++;
			}
		}
		return pieces;
	}

	private static void onBlockBroken(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
		ItemStack tool = player.getMainHandItem();
		Track track = Track.forTool(tool);
		if (track == Track.PICKAXE && state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			addProgress(player, Track.PICKAXE, state.is(ConventionalBlockTags.ORES) ? 10 : 1);
		} else if (track == Track.SHOVEL && state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
			addProgress(player, Track.SHOVEL, 1);
		}
		if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
			int rank = ranks(player).rank(Track.HOE);
			if (track == Track.HOE && rank > 0 && level.getRandom().nextFloat() < rank * SkillsConfig.INSTANCE.hoeExtraCropChancePerRank) {
				List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, tool);
				if (!drops.isEmpty()) {
					Block.popResource(level, pos, drops.getFirst().copyWithCount(1));
				}
			}
			addProgress(player, Track.HOE, 1);
		}
	}

	private static void tick(MinecraftServer server) {
		TreeFelling.tickCrowns();
		if (server.getTickCount() % 200 != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (SeasonServer.isInBlizzard(player) && armorPieces(player) >= 2) {
				addProgress(player, Track.ARMOR, 2);
			}
		}
	}

	// --- Bonuses, called from mixins on both client and server ---

	/** Scales a block's per-tick break progress: tree felling time, and mining speed from tool ranks. */
	public static float modifyDestroyProgress(float progress, BlockState state, Player player, BlockGetter level, BlockPos pos) {
		if (progress <= 0f || player.isCreative()) {
			return progress;
		}
		long[] tree = TreeFelling.treeAt(player, level, pos, state);
		if (tree != null) {
			return progress * TreeFelling.progressMultiplier(player, tree.length);
		}
		if (!SkillsConfig.INSTANCE.ranks) {
			return progress;
		}
		ItemStack tool = player.getMainHandItem();
		Track track = Track.forTool(tool);
		if ((track == Track.AXE || track == Track.PICKAXE || track == Track.SHOVEL || track == Track.HOE) && tool.getDestroySpeed(state) > 1f) {
			return progress * (1f + SkillsConfig.INSTANCE.toolBonusPerRank * ranks(player).rank(track));
		}
		return progress;
	}

	/** Server: sword and bow ranks hit harder, armor ranks take less. */
	public static float modifyIncomingDamage(LivingEntity target, DamageSource source, float damage) {
		if (!SkillsConfig.INSTANCE.ranks || damage <= 0f) {
			return damage;
		}
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		if (source.getEntity() instanceof ServerPlayer attacker && attacker != target) {
			if (source.getDirectEntity() == attacker && Track.forTool(attacker.getMainHandItem()) == Track.SWORD) {
				damage *= 1f + cfg.toolBonusPerRank * ranks(attacker).rank(Track.SWORD);
			} else if (source.getDirectEntity() instanceof AbstractArrow) {
				damage *= 1f + cfg.toolBonusPerRank * ranks(attacker).rank(Track.BOW);
			}
		}
		if (target instanceof ServerPlayer player) {
			int rank = ranks(player).rank(Track.ARMOR);
			if (rank > 0) {
				if (source.is(DamageTypeTags.IS_FREEZING) || source.is(net.livingseasons.survival.BodyTemperature.HYPOTHERMIA)) {
					damage *= 1f - cfg.armorColdResistPerRank * rank;
				} else if (armorPieces(player) >= 2 && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
					damage *= 1f - cfg.armorProtectionPerRank * rank;
				}
			}
		}
		return damage;
	}
}
