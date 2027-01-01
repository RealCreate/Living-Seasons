package net.livingseasons.dragonfight;

import com.mojang.serialization.Codec;
import net.livingseasons.bars.Helper;
import net.livingseasons.bars.Helpers;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragonarmor.DragonSpoils;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneDrops;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.together.Owed;
import net.livingseasons.mixin.EnderDragonFightAccessor;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import net.minecraft.world.level.levelgen.feature.EndSpikeFeature;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Ender Dragon as a fight to prepare for. It keeps its 200 health, its model and its portal, so that everything that
 * knows Minecraft's dragon still works; blows on it are made smaller instead. It fights in three stages, grows with the
 * number of players and with every win, and only its own fight on the main island is changed, not a summoned dragon.
 */
public final class DragonFights {
	public static final int MAX_RANK = 5;
	static final int STAGES = 3;
	/** The most health that one blow can take: a mace from the sky must not end the fight. */
	static final float MOST_PER_BLOW = 12f;
	/** What is left of a blow while crystals stand. */
	static final float WARDED = 0.25f;
	/** What is left of a blow by someone with no weapon skill at all. */
	static final float UNSKILLED = 0.2f;
	private static final int CRYSTAL_BLOWS = 3, MOST_CRYSTAL_BLOWS = 6;
	private static final int MOST_COUNTED = 8;
	/** Whoever was here this many ticks ago still counts for the group: leaving for a moment does not make the dragon weak. */
	private static final int REMEMBERED = 3600;
	/** After so many ticks alone the dragon heals, but only up to where its stage began. */
	static final int LEFT_ALONE = 2400;

	private static final AttachmentType<DragonState> STATE = AttachmentRegistry.<DragonState>create(LivingSeasons.id("dragon_fight"), b -> b.persistent(DragonState.CODEC));
	private static final AttachmentType<Integer> WINS = AttachmentRegistry.<Integer>create(LivingSeasons.id("dragon_wins"), b -> b.persistent(Codec.INT));
	/** Blows that a crystal took, and when the last one was. */
	static final AttachmentType<Integer> BLOWS = AttachmentRegistry.<Integer>create(LivingSeasons.id("crystal_blows"));
	static final AttachmentType<Long> LAST_BLOW = AttachmentRegistry.<Long>create(LivingSeasons.id("crystal_last_blow"));

	private DragonFights() {
	}

	public static void init() {
		DragonFightConfig.load();
		PortalGate.init();
		Owed.register("ender_dragon", (player, about, late) -> {
			if (late) {
				player.sendSystemMessage(Component.translatable("livingseasons.owed.ender_dragon").withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			if (about.getBooleanOr("credit", false)) {
				credit(player);
			}
			reward(player, about.getIntOr("rank", 0));
			net.livingseasons.together.Company.paid(player, about, "ender_dragon");
			net.livingseasons.story.Stories.slewDragon(player);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof EnderDragon dragon && source.getEntity() instanceof ServerPlayer player && state(dragon) instanceof DragonState state) {
				state.slayer = player.getUUID();
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			// Worlds from before this count start with one if their dragon is dead.
			for (ServerLevel level : server.getAllLevels()) {
				if (level.getDragonFight() != null && !level.hasAttached(WINS)) {
					level.setAttached(WINS, level.getDragonFight().hasPreviouslyKilledDragon() ? 1 : 0);
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> DragonAttacks.clear());
	}

	// --- Who fights ---

	/** What we know about this dragon, or null if it is not the one of the fight on the main island. */
	static @Nullable DragonState state(EnderDragon dragon) {
		if (!DragonFightConfig.INSTANCE.hardDragon || !(dragon.level() instanceof ServerLevel level) || dragon.getDragonFight() == null
			|| !dragon.getUUID().equals(dragon.getDragonFight().dragonUUID())) {
			return null;
		}
		DragonState state = dragon.getAttached(STATE);
		if (state == null) {
			state = new DragonState(Math.min(MAX_RANK, wins(level)), level.getGameTime());
			dragon.setAttached(STATE, state);
		}
		return state;
	}

	/** If this is the dragon of our fight, which rewards its fighters itself. */
	public static boolean owns(EnderDragon dragon) {
		return state(dragon) != null;
	}

	/** The dragon of the fight in this world if it is alive now. */
	private static @Nullable EnderDragon dragon(ServerLevel level) {
		EnderDragonFight fight = level.getDragonFight();
		return fight != null && fight.dragonUUID() != null && level.getEntity(fight.dragonUUID()) instanceof EnderDragon dragon && dragon.isAlive() ? dragon : null;
	}

	/** Dragons beaten in this world. */
	public static int wins(ServerLevel level) {
		return level.getAttachedOrElse(WINS, 0);
	}

	static boolean fights(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator() && !player.isCreative();
	}

	/** The players in the arena. */
	private static List<ServerPlayer> players(EnderDragon dragon) {
		return ((EnderDragonFightAccessor) dragon.getDragonFight()).livingseasons$event().getPlayers().stream()
			.filter(p -> p.level() == dragon.level() && fights(p)).toList();
	}

	// --- How strong it is ---

	private static float mild() {
		return SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1f;
	}

	static float toughness(int group, int rank) {
		DragonFightConfig c = DragonFightConfig.INSTANCE;
		return Math.max(0.1f, (c.toughness + c.toughnessPerPlayer * (group - 1)) * (1f + c.strongerEachWin * rank) * mild());
	}

	static float power(int group, int rank) {
		DragonFightConfig c = DragonFightConfig.INSTANCE;
		return (c.power + c.powerPerPlayer * (group - 1)) * (1f + c.strongerEachWin / 2 * rank) * mild();
	}

	/** How much of a blow goes through the scales, by the best weapon skill: all of it from the level in the config on. */
	static float through(SkillData data) {
		int need = DragonFightConfig.INSTANCE.scalesStrength;
		if (need <= 1 || !SkillsConfig.INSTANCE.skills) {
			return 1f;
		}
		return UNSKILLED + (1f - UNSKILLED) * Math.min(1f, data.bestLevel(MountDemand.bestWeapon(data)) / (float) need);
	}

	static float stageTop(EnderDragon dragon, int stage) {
		return dragon.getMaxHealth() * (STAGES - stage) / STAGES;
	}

	/** Called for all damage, before armor. */
	public static float modifyDamage(LivingEntity target, DamageSource source, float damage) {
		if (damage <= 0f) {
			return damage;
		}
		if (target instanceof EnderDragon dragon) {
			DragonState state = state(dragon);
			return state == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? damage : hurtDragon(dragon, state, source, damage);
		}
		if (target instanceof ServerPlayer && source.getEntity() instanceof EnderDragon dragon) {
			DragonState state = state(dragon);
			if (state != null) {
				float power = power(state.group, state.rank);
				// No armor helps against its breath and the void, so those grow only half as much.
				return damage * (source.is(DamageTypeTags.BYPASSES_ARMOR) ? 1f + (power - 1f) / 2 : power);
			}
		}
		return damage;
	}

	private static float hurtDragon(EnderDragon dragon, DragonState state, DamageSource source, float damage) {
		ServerLevel level = (ServerLevel) dragon.level();
		if (source.getEntity() instanceof ServerPlayer player) {
			state.fighters.add(player.getUUID()); // in creative too: whoever tries the fight out sees what it gives
			if (player.isCreative()) {
				return damage;
			}
			// Minecraft lets a mob take only two blows a second, no matter from how many players. Here everyone's blows count.
			long now = level.getGameTime();
			Long last = state.struck.get(player.getUUID());
			if (last == null || now - last >= 10) {
				dragon.damageCooldownTime = Math.min(dragon.damageCooldownTime, 10);
				state.struck.put(player.getUUID(), now);
			}
			float through = through(Skills.data(player));
			if (through < 0.6f) {
				level.playSound(null, dragon.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 3f, 0.6f);
				player.sendSystemMessage(Component.translatable("livingseasons.dragon.glances").withStyle(ChatFormatting.GRAY), true);
			}
			damage *= through;
		}
		if (dragon.getDragonFight().aliveCrystals() > 0) {
			damage *= WARDED;
			level.sendParticles(ParticleTypes.END_ROD, true, true, dragon.getX(), dragon.getY() + 2, dragon.getZ(), 12, 2.5, 1.5, 2.5, 0.02);
		}
		if (source.is(DamageTypeTags.IS_EXPLOSION)) {
			damage *= 0.5f; // beds and crystals
		}
		return Math.min(MOST_PER_BLOW, damage / toughness(state.group, state.rank));
	}

	// --- Its crystals ---

	/** A crystal on a pillar takes more than one blow while the dragon lives. True if this blow only cracked it. */
	public static boolean holds(EndCrystal crystal, ServerLevel level, DamageSource source) {
		EnderDragon dragon = dragon(level);
		DragonState state = dragon == null ? null : state(dragon);
		if (state == null || source.getEntity() == dragon || !onPillar(level, crystal)) {
			return false;
		}
		ServerPlayer player = source.getEntity() instanceof ServerPlayer p ? p : null;
		if (player != null && player.isCreative()) {
			state.broken.add(crystal.blockPosition());
			return false;
		}
		if (player != null) {
			state.fighters.add(player.getUUID());
		}
		long now = level.getGameTime();
		if (now - crystal.getAttachedOrElse(LAST_BLOW, -100L) < 5) {
			return true; // the other arrows of a volley
		}
		crystal.setAttached(LAST_BLOW, now);
		int blows = crystal.getAttachedOrElse(BLOWS, 0) + 1;
		int needed = crystalBlows(state.group);
		if (blows >= needed) {
			state.broken.add(crystal.blockPosition());
			return false;
		}
		crystal.setAttached(BLOWS, blows);
		level.playSound(null, crystal.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 6f, 0.6f + 0.6f * blows / needed);
		level.sendParticles(ParticleTypes.END_ROD, true, true, crystal.getX(), crystal.getY() + 1, crystal.getZ(), 30, 0.6, 0.8, 0.6, 0.12);
		if (player != null) {
			player.sendSystemMessage(Component.translatable("livingseasons.dragon.crystal_cracks", blows, needed).withStyle(ChatFormatting.LIGHT_PURPLE), true);
		}
		return true;
	}

	static int crystalBlows(int group) {
		return Math.min(MOST_CRYSTAL_BLOWS, CRYSTAL_BLOWS + group - 1);
	}

	private static boolean onPillar(ServerLevel level, EndCrystal crystal) {
		for (EndSpikeFeature.EndSpike spike : EndSpikeFeature.getSpikesForLevel(level)) {
			if (Math.abs(spike.getCenterX() + 0.5 - crystal.getX()) < 3 && Math.abs(spike.getCenterZ() + 0.5 - crystal.getZ()) < 3) {
				return true;
			}
		}
		return false;
	}

	/** Some of the broken crystals come back, on the pillars they stood on. */
	private static void callCrystals(EnderDragon dragon, DragonState state, int count) {
		ServerLevel level = (ServerLevel) dragon.level();
		Util.shuffle(state.broken, level.getRandom());
		for (int i = 0; i < count && !state.broken.isEmpty(); i++) {
			BlockPos pos = state.broken.removeLast();
			if (!level.getEntitiesOfClass(EndCrystal.class, new net.minecraft.world.phys.AABB(pos).inflate(1)).isEmpty()) {
				continue;
			}
			EndCrystal crystal = new EndCrystal(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			level.addFreshEntity(crystal);
			DragonAttacks.beam(crystal, dragon.getFightOrigin().atY(128));
			level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 8f, 0.7f);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, true, true, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 80, 0.8, 1.2, 0.8, 0.1);
		}
		((EnderDragonFightAccessor) dragon.getDragonFight()).livingseasons$countCrystals();
	}

	// --- Every tick ---

	public static void tick(EnderDragon dragon) {
		DragonState state = state(dragon);
		if (state == null || dragon.isDeadOrDying() || dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING) {
			return;
		}
		ServerLevel level = (ServerLevel) dragon.level();
		long now = level.getGameTime();
		List<ServerPlayer> players = players(dragon);
		if (!players.isEmpty()) {
			if (now - state.lastFight > LEFT_ALONE) {
				dragon.setHealth(Math.max(dragon.getHealth(), stageTop(dragon, state.stage)));
			}
			state.lastFight = now;
			players.forEach(p -> state.seen.put(p.getUUID(), now));
		}
		state.seen.values().removeIf(t -> now - t > REMEMBERED);
		state.group = Math.clamp(state.seen.size(), 1, MOST_COUNTED);
		while (state.stage < STAGES - 1 && dragon.getHealth() <= stageTop(dragon, state.stage + 1)) {
			nextStage(dragon, state, players);
		}
		if (dragon.getHealth() > stageTop(dragon, state.stage)) {
			dragon.setHealth(stageTop(dragon, state.stage)); // crystals heal it only to where the stage began
		}
		if (dragon.tickCount % 10 == 0) {
			bar(dragon, state);
		}
		DragonAttacks.tick(dragon, state, players);
	}

	private static void nextStage(EnderDragon dragon, DragonState state, List<ServerPlayer> players) {
		state.stage++;
		callCrystals(dragon, state, Math.min(8, 1 + state.stage + state.group + state.rank / 2));
		DragonAttacks.roar(dragon, state, players);
		Component text = Component.translatable("livingseasons.dragon.stage_" + state.stage).withStyle(ChatFormatting.LIGHT_PURPLE);
		players.forEach(p -> p.sendSystemMessage(text, true));
		if (dragon.getPhaseManager().getCurrentPhase().isSitting()) {
			dragon.getPhaseManager().setPhase(EnderDragonPhase.TAKEOFF);
		}
	}

	private static void bar(EnderDragon dragon, DragonState state) {
		ServerBossEvent event = ((EnderDragonFightAccessor) dragon.getDragonFight()).livingseasons$event();
		int crystals = dragon.getDragonFight().aliveCrystals();
		event.setOverlay(BossEvent.BossBarOverlay.NOTCHED_6);
		event.setColor(crystals > 0 ? BossEvent.BossBarColor.PURPLE : state.stage == STAGES - 1 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PINK);
		if (!dragon.hasCustomName()) {
			MutableComponent name = name(dragon, state);
			event.setName(crystals > 0 ? name.append(" · ").append(Component.translatable("livingseasons.dragon.crystals", crystals)) : name);
		}
		if (state.helpers == null) {
			state.helpers = new Helpers(event);
		}
		state.helpers.count(Helper.CRYSTAL, crystals, crystals + state.broken.size());
		state.helpers.look(Helper.PHANTOM, DragonAttacks.brood((ServerLevel) dragon.level()));
		state.helpers.tell(false);
	}

	private static MutableComponent name(EnderDragon dragon, DragonState state) {
		MutableComponent name = dragon.getType().getDescription().copy();
		return state.rank > 0 ? name.append(" " + Danger.roman(state.rank + 1)) : name;
	}

	// --- The end ---

	/** The dragon of the fight is dead, just before the portal opens. */
	public static void onKilled(EnderDragon dragon) {
		ServerLevel level = (ServerLevel) dragon.level();
		DragonState state = state(dragon);
		level.setAttached(WINS, wins(level) + 1);
		DragonAttacks.end(level);
		ServerBossEvent event = ((EnderDragonFightAccessor) dragon.getDragonFight()).livingseasons$event();
		event.setName(dragon.getDisplayName()); // the next dragon starts without this one's number
		if (state == null) {
			return;
		}
		if (DragonFightConfig.INSTANCE.eggEachWin) {
			((EnderDragonFightAccessor) dragon.getDragonFight()).livingseasons$setKilledBefore(false); // true again in a moment, once the egg is there
		}
		List<ServerPlayer> winners = new ArrayList<>();
		for (UUID id : state.fighters) {
			CompoundTag about = new CompoundTag();
			about.putInt("rank", state.rank);
			about.putBoolean("credit", !id.equals(state.slayer));
			net.livingseasons.together.Company.won(about, state.fighters.size());
			Owed.pay(level.getServer(), id, "ender_dragon", about);
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
			if (player != null) {
				winners.add(player);
			}
		}
		if (!winners.isEmpty()) {
			MutableComponent names = Component.empty();
			for (int i = 0; i < winners.size(); i++) {
				names.append(i == 0 ? "" : ", ").append(winners.get(i).getDisplayName());
			}
			level.getServer().getPlayerList().broadcastSystemMessage(
				Component.translatable("livingseasons.dragon.slain", name(dragon, state), names).withStyle(ChatFormatting.LIGHT_PURPLE), false);
		}
	}

	/** The game counts a dragon only for whoever struck last. Here everyone who fought gets the statistic and the advancement. */
	private static void credit(ServerPlayer player) {
		EnderDragon dragon = EntityTypes.ENDER_DRAGON.create(player.level(), EntitySpawnReason.TRIGGERED); // never put into the world
		if (dragon != null) {
			DamageSource blow = player.damageSources().playerAttack(player);
			player.awardKillScore(dragon, blow);
			player.awardStat(Stats.ENTITY_KILLED.get(EntityTypes.ENDER_DRAGON));
			Deeds.event(player, "kill", "ender_dragon", 1);
		}
	}

	private static void reward(ServerPlayer player, int rank) {
		DragonSpoils.reward(player, 1f + 0.12f * rank);
		RandomSource random = player.getRandom();
		if (RuneConfig.INSTANCE.runes) {
			for (int i = 0; i < 2 + rank / 2; i++) {
				Holder<Enchantment> rune = RuneDrops.random(player.level(), false, random);
				if (rune != null) {
					player.getInventory().placeItemBackInInventory(Carving.stack(rune, true, 1), Prediction.SERVER_ONLY);
				}
			}
		}
		if (SkillsConfig.INSTANCE.skills) {
			int xp = 300 + 100 * rank;
			Skills.addXp(player, MountDemand.bestWeapon(Skills.data(player)), xp);
			Skills.addXp(player, Skill.TOUGHNESS, xp);
		}
	}

	/** Whether this entity is the dragon of a fight that we changed. For anyone who hands out more for it. */
	public static boolean isOurs(Entity entity) {
		return entity instanceof EnderDragon dragon && state(dragon) != null;
	}
}
