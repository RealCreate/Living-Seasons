package net.livingseasons.skills;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.survival.BodyTemperature;
import net.livingseasons.world.SeasonServer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Skills: XP from the work itself, levels 1 to 100, a trial every 20 levels, and perks at Journeyman and Master.
 * Everything here runs only when something happens (a block breaks, a mob dies, a hit lands), plus a cheap check
 * every 10 seconds for blizzards and distance run, so it costs nothing per tick.
 */
public final class Skills {
	public static final AttachmentType<SkillData> DATA = AttachmentRegistry.<SkillData>create(LivingSeasons.id("skills"), b -> b
		.persistent(SkillData.CODEC)
		.copyOnDeath()
		.initializer(() -> SkillData.EMPTY)
		.syncWith(SkillData.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));
	/** Rank progress from before levels existed. Read once and turned into levels. */
	private static final AttachmentType<Map<String, Integer>> LEGACY_RANKS = AttachmentRegistry.<Map<String, Integer>>create(LivingSeasons.id("ranks"), b -> b
		.persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.INT)));

	/** Trees the player started felling, found just before the first log broke. */
	private static final Map<ServerPlayer, long[]> PENDING_FELL = new WeakHashMap<>();
	private static final Map<ServerPlayer, Long> SECOND_WIND_USED = new WeakHashMap<>();
	private static boolean veinMining;

	private Skills() {
	}

	public static void init() {
		SkillsConfig.load();
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> SkillsCommand.register(dispatcher));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			migrate(handler.player);
			Adventuring.refreshAttributes(handler.player);
		});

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
					TreeFelling.fell(serverLevel, sp, logs, state);
				} else {
					onBlockBroken(serverLevel, sp, pos, state);
				}
			}
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (!(killer instanceof ServerPlayer sp) || !(killed instanceof Enemy)) {
				return;
			}
			String type = BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).getPath();
			if (source.getDirectEntity() == sp && Skill.forTool(sp.getMainHandItem()) == Skill.SWORDS) {
				addXp(sp, Skill.SWORDS, Math.max(2, Math.round(killed.getMaxHealth() / 2f)));
				trialEvent(sp, Skill.SWORDS, Trial.Kind.KILL, type, 1, 0);
			} else if (source.getDirectEntity() instanceof AbstractArrow) {
				trialEvent(sp, Skill.ARCHERY, Trial.Kind.ARROW_KILL, type, 1, sp.distanceTo(killed));
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register(Skills::afterDamage);
		ServerTickEvents.END_SERVER_TICK.register(Skills::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			TreeFelling.clear();
			Adventuring.clear();
		});
		SkillLoot.init();
		Adventuring.init();
	}

	public static SkillData data(Player player) {
		return player.getAttachedOrElse(DATA, SkillData.EMPTY);
	}

	public static void set(ServerPlayer player, SkillData data) {
		player.setAttached(DATA, data);
		Adventuring.refreshAttributes(player);
	}

	/** Players who earned ranks before levels existed keep them: rank n becomes level 20n with n trials passed. */
	private static void migrate(ServerPlayer player) {
		Map<String, Integer> old = player.getAttached(LEGACY_RANKS);
		if (old == null) {
			return;
		}
		String[][] map = {{"axe", "woodcutting"}, {"pickaxe", "mining"}, {"shovel", "digging"}, {"hoe", "farming"},
			{"sword", "swords"}, {"bow", "archery"}, {"armor", "toughness"}};
		int[][] goals = {{10, 50, 150, 400}, {500, 2500, 8000, 20000}, {300, 1500, 5000, 12000}, {50, 250, 800, 2000},
			{25, 100, 300, 800}, {20, 100, 300, 800}, {150, 750, 2500, 6000}};
		SkillData data = data(player);
		for (int i = 0; i < map.length; i++) {
			int progress = old.getOrDefault(map[i][0], 0);
			int rank = 0;
			while (rank < 4 && progress >= goals[i][rank]) {
				rank++;
			}
			Skill skill = Skill.byId(map[i][1]);
			if (rank > 0 && skill != null && data.passed(skill) < rank) {
				data = data.withPassed(skill, rank).withXp(skill, Math.max(data.xp(skill), Leveling.totalXpFor(Skill.TIER_LEVELS * rank + 1)));
			}
		}
		set(player, data);
		player.removeAttached(LEGACY_RANKS);
	}

	// --- XP, levels and trials ---

	public static void addXp(ServerPlayer player, Skill skill, int amount) {
		addXp(player, skill, amount, true);
	}

	/** @param popup false for XP that trickles in all the time, which would otherwise hide everything else above the hotbar */
	public static void addXp(ServerPlayer player, Skill skill, int amount, boolean popup) {
		if (!SkillsConfig.INSTANCE.skills || amount <= 0 || player.isCreative() || player.isSpectator()) {
			return;
		}
		boolean seasonal = SkillsConfig.INSTANCE.seasonalXpBonus && skill.bonusSeason != null && SeasonClock.season() == skill.bonusSeason;
		if (seasonal) {
			amount = Math.round(amount * skill.bonusMultiplier);
		}
		SkillData before = data(player);
		int passed = before.passed(skill);
		int oldLevel = before.level(skill);
		int cap = SkillsConfig.INSTANCE.trials ? Leveling.totalXpFor(Leveling.levelCap(passed)) : Leveling.totalXpFor(Skill.MAX_LEVEL);
		int oldXp = before.xp(skill);
		int newXp = Math.min(cap, oldXp + amount);
		SkillData after = before.withXp(skill, newXp);
		set(player, after);
		int newLevel = after.level(skill);

		if (popup && SkillsConfig.INSTANCE.xpPopups) {
			int next = Leveling.totalXpFor(newLevel + 1);
			int prev = Leveling.totalXpFor(newLevel);
			String progress = newXp >= cap && newLevel < Skill.MAX_LEVEL ? "trial needed"
				: newLevel >= Skill.MAX_LEVEL ? "max" : Math.round(100f * (newXp - prev) / Math.max(1, next - prev)) + "%";
			player.sendSystemMessage(Component.literal("+" + (newXp - oldXp) + " " + skill.displayName + " XP")
				.withStyle(seasonal ? ChatFormatting.AQUA : ChatFormatting.GREEN)
				.append(Component.literal("  Lv " + newLevel + " (" + progress + ")" + (seasonal ? "  " + skill.bonusReason : "")).withStyle(ChatFormatting.GRAY)), true);
		}
		if (newLevel > oldLevel) {
			player.sendSystemMessage(Component.literal(skill.displayName + " level " + newLevel).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal("  " + effectText(skill, newLevel)).withStyle(ChatFormatting.GRAY)));
			player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.4f);
		}
		if (oldXp < cap && newXp >= cap && passed < skill.trials.size() && SkillsConfig.INSTANCE.trials) {
			Trial trial = skill.trials.get(passed);
			player.sendSystemMessage(Component.literal(skill.displayName + " has reached level " + newLevel + ". To go further, pass its trial: ")
				.withStyle(ChatFormatting.YELLOW).append(Component.literal(trial.text() + " (" + Math.min(after.trialCount(trial), trial.goal()) + "/" + trial.goal() + ")")
					.withStyle(ChatFormatting.WHITE)));
		}
		checkTrial(player, skill);
	}

	/** Counts something toward the skill's current trial. */
	public static void trialEvent(ServerPlayer player, Skill skill, Trial.Kind kind, String key, int amount, double distance) {
		if (!player.isSpectator()) {
			Deeds.trial(player, kind, key, amount, distance);
		}
		if (!SkillsConfig.INSTANCE.skills || !SkillsConfig.INSTANCE.trials || player.isCreative() || player.isSpectator()) {
			return;
		}
		SkillData data = data(player);
		int passed = data.passed(skill);
		if (passed >= skill.trials.size()) {
			return;
		}
		Trial trial = skill.trials.get(passed);
		if (trial.kind() != kind) {
			return;
		}
		Trial.Event event = new Trial.Event(kind, key, amount, distance, SeasonClock.season());
		if (trial.isDistinct()) {
			String k = trial.distinctKey().apply(event);
			if (k == null || k.isEmpty() || data.trials().containsKey(trial.id() + "#" + k)) {
				return;
			}
			data = data.withTrial(trial.id() + "#" + k, 1);
		} else {
			int add = trial.counter().applyAsInt(event);
			if (add <= 0) {
				return;
			}
			data = data.withTrial(trial.id(), Math.min(trial.goal(), data.trialCount(trial) + add));
		}
		set(player, data);
		checkTrial(player, skill);
	}

	/** Passes the current trial once its goal is met and the skill is at its level cap. */
	private static void checkTrial(ServerPlayer player, Skill skill) {
		SkillData data = data(player);
		int passed = data.passed(skill);
		if (!SkillsConfig.INSTANCE.trials || passed >= skill.trials.size()) {
			return;
		}
		Trial trial = skill.trials.get(passed);
		int cap = Leveling.levelCap(passed);
		if (data.trialCount(trial) < trial.goal() || data.level(skill) < cap) {
			return;
		}
		passTrial(player, skill);
	}

	public static void passTrial(ServerPlayer player, Skill skill) {
		SkillData data = data(player);
		int passed = Math.min(skill.trials.size(), data.passed(skill) + 1);
		set(player, data.withPassed(skill, passed));
		String title = Skill.TITLES[passed];
		player.sendSystemMessage(Component.literal("Trial passed! ").withStyle(ChatFormatting.GOLD)
			.append(Component.literal("You are now " + ("AEIOU".indexOf(skill.displayName.charAt(0)) >= 0 ? "an " : "a ") + skill.displayName + " " + title + ".").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
		if (passed == 2 || passed == 4) {
			Perk[] options = skill.perkOptions(passed / 2 - 1);
			player.sendSystemMessage(Component.literal("Choose a perk: press K, or type /skills perk " + skill.id + " "
				+ options[0].id + " or " + options[1].id + ".").withStyle(ChatFormatting.AQUA));
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1f);
	}

	/** Which perk tiers the player can choose in now: 0 = Journeyman, 1 = Master. -1 if none waiting. */
	public static int openPerkTier(SkillData data, Skill skill) {
		int passed = data.passed(skill);
		if (passed >= 2 && data.perk(skill, 0) == null) {
			return 0;
		}
		if (passed >= 4 && data.perk(skill, 1) == null) {
			return 1;
		}
		return -1;
	}

	/** What the skill improves, in two words. */
	public static String effectName(Skill skill) {
		return switch (skill) {
			case WOODCUTTING -> "Felling speed";
			case MINING -> "Mining speed";
			case DIGGING -> "Digging speed";
			case FARMING -> "Extra crops";
			case SWORDS -> "Sword damage";
			case ARCHERY -> "Arrow damage";
			case TOUGHNESS -> "Damage taken";
			case FISHING -> "Bite speed";
			case HUSBANDRY -> "Twins";
			case AGILITY -> "Speed";
			case LUCK -> "Lucky finds";
		};
	}

	/** How much better the skill's level makes you. */
	public static String effectValue(Skill skill, int level) {
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		return switch (skill) {
			case WOODCUTTING -> String.format(Locale.ROOT, "%.2fx", 1f / Leveling.fellingTime(level));
			case MINING, DIGGING -> "+" + percent(level, cfg.miningSpeedAtMax);
			case FARMING -> percent(level, cfg.extraCropChanceAtMax);
			case SWORDS, ARCHERY -> "+" + percent(level, cfg.combatDamageAtMax);
			case TOUGHNESS -> "-" + percent(level, cfg.armorProtectionAtMax);
			case FISHING -> "+" + percent(level, cfg.biteSpeedAtMax);
			case HUSBANDRY -> percent(level, cfg.twinChanceAtMax);
			case AGILITY -> "+" + percent(level, cfg.moveSpeedAtMax);
			case LUCK -> percent(level, cfg.luckyFindChanceAtMax);
		};
	}

	/** One sentence on what the effect means. */
	public static String effectHelp(Skill skill) {
		return switch (skill) {
			case WOODCUTTING -> "How fast a whole tree falls, compared with chopping it log by log.";
			case MINING -> "How much faster you mine with a pickaxe.";
			case DIGGING -> "How much faster you dig with a shovel.";
			case FARMING -> "Your chance of an extra crop from every harvest.";
			case SWORDS -> "How much harder your sword hits.";
			case ARCHERY -> "How much harder your arrows hit.";
			case TOUGHNESS -> "How much less damage you take in armor. The cold hurts you less too.";
			case FISHING -> "How much sooner a fish bites.";
			case HUSBANDRY -> "Your chance of twins when you breed two animals.";
			case AGILITY -> "How much faster you move. Falls hurt you less too.";
			case LUCK -> "Your chance of an extra find in every treasure chest: the best of what that chest could hold. You also fish up more treasure.";
		};
	}

	/** The effect for chat, such as "Mining speed +24%". */
	public static String effectText(Skill skill, int level) {
		return effectName(skill) + " " + effectValue(skill, level);
	}

	private static String percent(int level, float atMax) {
		return Math.round(Leveling.bonus(level, atMax) * 100) + "%";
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

	// --- Events ---

	static void onTreeFelled(ServerPlayer player, String kind, int logs) {
		addXp(player, Skill.WOODCUTTING, Math.round(5 * TreeFelling.effort(logs)) + 5);
		trialEvent(player, Skill.WOODCUTTING, Trial.Kind.TREE_FELLED, kind, logs, 0);
	}

	private static @Nullable String oreKind(BlockState state) {
		if (state.is(ConventionalBlockTags.COAL_ORES)) return "coal";
		if (state.is(ConventionalBlockTags.COPPER_ORES)) return "copper";
		if (state.is(ConventionalBlockTags.IRON_ORES)) return "iron";
		if (state.is(ConventionalBlockTags.GOLD_ORES)) return "gold";
		if (state.is(ConventionalBlockTags.REDSTONE_ORES)) return "redstone";
		if (state.is(ConventionalBlockTags.LAPIS_ORES)) return "lapis";
		if (state.is(ConventionalBlockTags.DIAMOND_ORES)) return "diamond";
		if (state.is(ConventionalBlockTags.EMERALD_ORES)) return "emerald";
		if (state.is(ConventionalBlockTags.QUARTZ_ORES)) return "quartz";
		if (state.is(ConventionalBlockTags.NETHERITE_SCRAP_ORES)) return "netherite";
		return state.is(ConventionalBlockTags.ORES) ? "other" : null;
	}

	private static int oreXp(String kind) {
		return switch (kind) {
			case "coal", "copper", "quartz" -> 6;
			case "redstone" -> 8;
			case "iron" -> 10;
			case "lapis" -> 12;
			case "gold" -> 14;
			case "diamond", "emerald" -> 40;
			case "netherite" -> 60;
			default -> 6;
		};
	}

	private static void onBlockBroken(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
		ItemStack tool = player.getMainHandItem();
		Skill skill = Skill.forTool(tool);
		SkillData data = data(player);
		String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();

		if (skill == Skill.WOODCUTTING && state.is(BlockTags.LOGS)) {
			addXp(player, Skill.WOODCUTTING, 1);
		} else if (skill == Skill.MINING && state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			String ore = oreKind(state);
			addXp(player, Skill.MINING, ore != null ? oreXp(ore) : 1);
			trialEvent(player, Skill.MINING, Trial.Kind.BLOCK_MINED, blockId, 1, pos.getY());
			if (ore != null) {
				trialEvent(player, Skill.MINING, Trial.Kind.ORE_MINED, ore, 1, pos.getY());
				if (data.has(Perk.PROSPECTOR) && level.getRandom().nextFloat() < 0.1f) {
					Block.dropResources(state, level, pos, null, player, tool);
				}
				if (data.has(Perk.GOLD_RUSH)) {
					player.addEffect(new MobEffectInstance(MobEffects.HASTE, 200, 0, true, false, true));
				}
				if (data.has(Perk.VEIN_MINER) && !player.isShiftKeyDown() && !veinMining) {
					veinMine(level, player, pos, state, tool);
				}
			}
		} else if (skill == Skill.DIGGING && state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
			addXp(player, Skill.DIGGING, blockId.equals("clay") ? 3 : blockId.startsWith("soul_") ? 2 : 1);
			trialEvent(player, Skill.DIGGING, Trial.Kind.DUG, blockId, 1, 0);
			digTreasure(level, player, pos, state, data);
			if (data.has(Perk.WIDE_SHOVEL) && (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK)) && !veinMining) {
				clearSnow(level, player, pos);
			}
		}

		String crop = ripeCrop(state);
		if (crop != null) {
			onHarvest(level, player, pos, state, crop, tool, data);
		}
	}

	/** The crop's name if this is a ripe crop, else null. */
	private static @Nullable String ripeCrop(BlockState state) {
		Block block = state.getBlock();
		String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
		if (block instanceof CropBlock crop) {
			return crop.isMaxAge(state) ? id : null;
		}
		if (block instanceof NetherWartBlock) {
			return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE ? id : null;
		}
		if (block instanceof CocoaBlock) {
			return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE ? id : null;
		}
		return state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN) ? id : null;
	}

	private static void onHarvest(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, String crop, ItemStack tool, SkillData data) {
		addXp(player, Skill.FARMING, 4);
		trialEvent(player, Skill.FARMING, Trial.Kind.HARVEST, crop, 1, 0);
		float extra = Leveling.bonus(data.level(Skill.FARMING), SkillsConfig.INSTANCE.extraCropChanceAtMax);
		if (data.has(Perk.BUMPER_CROP)) {
			extra += 0.2f;
		}
		int extras = level.getRandom().nextFloat() < extra ? 1 : 0;
		if (data.has(Perk.HARVEST_MOON) && SeasonClock.season() == Season.FALL) {
			extras++;
		}
		if (extras > 0) {
			List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, tool);
			if (!drops.isEmpty()) {
				Block.popResource(level, pos, drops.getFirst().copyWithCount(extras));
			}
		}
		if (data.has(Perk.REPLANT) && state.getBlock() instanceof CropBlock cropBlock && level.getBlockState(pos).isAir()) {
			Item seed = state.getBlock().asItem();
			int slot = findItem(player, seed);
			if (slot >= 0 && cropBlock.defaultBlockState().canSurvive(level, pos)) {
				player.getInventory().getItem(slot).shrink(1);
				level.setBlockAndUpdate(pos, cropBlock.getStateForAge(0));
			}
		}
		if (data.has(Perk.GREEN_THUMB) && level.getRandom().nextFloat() < 0.3f) {
			for (int i = 0; i < 6; i++) {
				BlockPos p = pos.offset(level.getRandom().nextInt(5) - 2, 0, level.getRandom().nextInt(5) - 2);
				BlockState s = level.getBlockState(p);
				if (s.getBlock() instanceof CropBlock c && !c.isMaxAge(s)) {
					level.setBlockAndUpdate(p, c.getStateForAge(c.getAge(s) + 1));
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0);
				}
			}
		}
	}

	private static int findItem(ServerPlayer player, Item item) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (player.getInventory().getItem(i).is(item)) {
				return i;
			}
		}
		return -1;
	}

	private static void veinMine(ServerLevel level, ServerPlayer player, BlockPos start, BlockState ore, ItemStack tool) {
		veinMining = true;
		try {
			java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
			java.util.HashSet<BlockPos> seen = new java.util.HashSet<>();
			queue.add(start);
			seen.add(start);
			int mined = 0;
			while (!queue.isEmpty() && mined < 16 && !tool.isEmpty()) {
				BlockPos p = queue.poll();
				for (BlockPos n : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
					if (mined >= 16 || tool.isEmpty() || !seen.add(n.immutable())) {
						continue;
					}
					BlockState s = level.getBlockState(n);
					if (s.getBlock() == ore.getBlock()) {
						queue.add(n.immutable());
						Block.dropResources(s, level, n, level.getBlockEntity(n), player, tool);
						level.destroyBlock(n, false, player, 512);
						tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
						addXp(player, Skill.MINING, oreXp(oreKind(s) == null ? "other" : oreKind(s)) / 2);
						mined++;
					}
				}
			}
		} finally {
			veinMining = false;
		}
	}

	private static void clearSnow(ServerLevel level, ServerPlayer player, BlockPos center) {
		veinMining = true;
		try {
			for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
				BlockState s = level.getBlockState(p);
				if (!p.equals(center) && (s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK))) {
					level.destroyBlock(p, true, player, 512);
				}
			}
		} finally {
			veinMining = false;
		}
	}

	private static void digTreasure(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, SkillData data) {
		boolean hunter = data.has(Perk.TREASURE_HUNTER);
		boolean archaeologist = data.has(Perk.ARCHAEOLOGIST);
		if (!hunter && !archaeologist) {
			return;
		}
		if (!state.is(BlockTags.DIRT) && !state.is(BlockTags.SAND) && !state.is(Blocks.GRAVEL) && !state.is(Blocks.CLAY)) {
			return;
		}
		var random = level.getRandom();
		if (random.nextFloat() >= (archaeologist ? 0.03f : 0.015f)) {
			return;
		}
		float roll = random.nextFloat();
		Item item;
		if (archaeologist && roll < 0.04f) {
			item = Items.DIAMOND;
		} else if (archaeologist && roll < 0.08f) {
			item = Items.NAME_TAG;
		} else if (roll < 0.15f) {
			item = Items.EMERALD;
		} else if (roll < 0.35f) {
			item = Items.GOLD_NUGGET;
		} else if (roll < 0.55f) {
			item = Items.FLINT;
		} else if (roll < 0.75f) {
			item = Items.BONE;
		} else if (roll < 0.9f) {
			item = Items.STRING;
		} else {
			item = Items.CLAY_BALL;
		}
		Block.popResource(level, pos, new ItemStack(item));
		level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5f, 1.6f);
	}

	private static void afterDamage(LivingEntity entity, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (damageTaken <= 0f) {
			return;
		}
		if (source.getDirectEntity() instanceof AbstractArrow arrow && source.getEntity() instanceof ServerPlayer shooter && shooter != entity) {
			double distance = shooter.distanceTo(entity);
			addXp(shooter, Skill.ARCHERY, Math.round(damageTaken) + (int) (distance / 6));
			trialEvent(shooter, Skill.ARCHERY, Trial.Kind.ARROW_HIT, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath(), 1, distance);
			SkillData data = data(shooter);
			if (data.has(Perk.PINNING_SHOT)) {
				entity.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1));
			}
			if (data.has(Perk.ARROW_RETRIEVAL) && arrow.pickup == AbstractArrow.Pickup.ALLOWED && shooter.getRandom().nextBoolean()) {
				ItemStack back = new ItemStack(Items.ARROW);
				if (!shooter.getInventory().add(back)) {
					Block.popResource(shooter.level(), shooter.blockPosition(), back);
				}
			}
		}
		if (source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
			&& Skill.forTool(attacker.getMainHandItem()) == Skill.SWORDS && data(attacker).has(Perk.LIFESTEAL)) {
			attacker.heal(damageTaken * 0.1f);
		}
		if (entity instanceof ServerPlayer player) {
			if (source.is(DamageTypeTags.IS_FALL) && player.isAlive()) {
				addXp(player, Skill.AGILITY, Math.round(damageTaken * 3));
				trialEvent(player, Skill.AGILITY, Trial.Kind.FALL, "", 1, player.fallDistance);
			}
			if (armorPieces(player) >= 2) {
				addXp(player, Skill.TOUGHNESS, Math.max(1, Math.round(damageTaken * 2)));
				trialEvent(player, Skill.TOUGHNESS, Trial.Kind.DAMAGE_TAKEN, "", Math.max(1, Math.round(damageTaken)), player.isAlive() ? damageTaken : 0);
			}
			if (player.isAlive() && player.getHealth() < 6f && data(player).has(Perk.SECOND_WIND)) {
				long now = player.level().getGameTime();
				Long last = SECOND_WIND_USED.get(player);
				if (last == null || now - last >= 6000 || now < last) {
					SECOND_WIND_USED.put(player, now);
					player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 2));
					player.sendSystemMessage(Component.literal("Second Wind!").withStyle(ChatFormatting.GOLD), true);
				}
			}
		}
	}

	private static void tick(MinecraftServer server) {
		TreeFelling.tickCrowns();
		Adventuring.tick(server);
		if (server.getTickCount() % 200 != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (SeasonServer.isInBlizzard(player) && armorPieces(player) >= 2) {
				addXp(player, Skill.TOUGHNESS, 3);
				trialEvent(player, Skill.TOUGHNESS, Trial.Kind.BLIZZARD, "", 10, 0);
			}
		}
	}

	// --- Bonuses, called from mixins on both client and server ---

	/** Scales a block's per-tick break progress: tree felling time, and mining speed from skill levels and perks. */
	public static float modifyDestroyProgress(float progress, BlockState state, Player player, BlockGetter level, BlockPos pos) {
		if (progress <= 0f || player.isCreative()) {
			return progress;
		}
		long[] tree = TreeFelling.treeAt(player, level, pos, state);
		if (tree != null) {
			return progress * TreeFelling.progressMultiplier(player, tree.length);
		}
		if (!SkillsConfig.INSTANCE.skills) {
			return progress;
		}
		ItemStack tool = player.getMainHandItem();
		Skill skill = Skill.forTool(tool);
		if ((skill == Skill.MINING || skill == Skill.DIGGING || skill == Skill.WOODCUTTING || skill == Skill.FARMING) && tool.getDestroySpeed(state) > 1f) {
			SkillData data = data(player);
			float mult = 1f + Leveling.bonus(data.level(skill), SkillsConfig.INSTANCE.miningSpeedAtMax);
			if (skill == Skill.MINING && pos.getY() < 0 && data.has(Perk.DEEP_DELVER)) {
				mult *= 1.3f;
			}
			if (skill == Skill.DIGGING && data.has(Perk.SNOW_PLOUGH)
				&& (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL))) {
				mult *= 1.5f;
			}
			return progress * mult;
		}
		return progress;
	}

	/** Server: sword and bow skills hit harder, Toughness takes less. */
	public static float modifyIncomingDamage(LivingEntity target, DamageSource source, float damage) {
		if (!SkillsConfig.INSTANCE.skills || damage <= 0f) {
			return damage;
		}
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		Entity direct = source.getDirectEntity();
		if (source.getEntity() instanceof ServerPlayer attacker && attacker != target) {
			SkillData data = data(attacker);
			if (direct == attacker && Skill.forTool(attacker.getMainHandItem()) == Skill.SWORDS) {
				damage *= 1f + Leveling.bonus(data.level(Skill.SWORDS), cfg.combatDamageAtMax);
				if (data.has(Perk.CRITICAL_STRIKE) && attacker.getRandom().nextFloat() < 0.15f) {
					damage *= 1.5f;
					critEffect(target);
				}
				if (data.has(Perk.EXECUTIONER) && target.getHealth() < target.getMaxHealth() * 0.3f) {
					damage *= 1.5f;
				}
			} else if (direct instanceof AbstractArrow) {
				damage *= 1f + Leveling.bonus(data.level(Skill.ARCHERY), cfg.combatDamageAtMax);
				if (data.has(Perk.STEADY_AIM) && attacker.distanceTo(target) >= 24) {
					damage *= 1.3f;
				}
				if (data.has(Perk.HEADHUNTER) && attacker.getRandom().nextFloat() < 0.15f) {
					damage *= 2f;
					critEffect(target);
				}
			}
		}
		if (source.getEntity() instanceof TamableAnimal pet && pet.getOwner() instanceof ServerPlayer owner && data(owner).has(Perk.LOYAL_PACK)) {
			damage *= 1.5f;
		}
		if (target instanceof TamableAnimal pet && pet.getOwner() instanceof ServerPlayer owner && data(owner).has(Perk.LOYAL_PACK)) {
			damage *= 0.5f;
		}
		if (target instanceof ServerPlayer player) {
			SkillData data = data(player);
			if (source.is(DamageTypeTags.IS_FALL)) {
				damage *= 1f - Leveling.bonus(data.level(Skill.AGILITY), cfg.fallProtectionAtMax);
			}
			int level = data.level(Skill.TOUGHNESS);
			if (source.is(DamageTypeTags.IS_FREEZING) || source.is(BodyTemperature.HYPOTHERMIA)) {
				damage *= 1f - Leveling.bonus(level, cfg.coldResistanceAtMax);
				if (data.has(Perk.WINTER_COAT)) {
					damage *= 0.7f;
				}
			} else if (armorPieces(player) >= 2 && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
				damage *= 1f - Leveling.bonus(level, cfg.armorProtectionAtMax);
				if (data.has(Perk.THICK_SKIN)) {
					damage *= 0.92f;
				}
			}
			if (data.has(Perk.IRON_WILL) && player.getHealth() < 8f) {
				damage *= 0.75f;
			}
			if (data.has(Perk.GUARDIAN) && Skill.forTool(player.getMainHandItem()) == Skill.SWORDS) {
				damage *= 0.85f;
			}
		}
		return damage;
	}

	private static void critEffect(LivingEntity target) {
		if (target.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
		}
	}
}
