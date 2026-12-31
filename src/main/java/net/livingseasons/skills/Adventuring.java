package net.livingseasons.skills;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.PersonalChests;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** What Agility, Husbandry, Fishing and Luck do outside of loot tables. Loot is in {@link SkillLoot}. */
public final class Adventuring {
	private static final long NINE_LIVES_COOLDOWN = 24000;
	private static final int SENSE_RANGE = 24;

	/** Distance statistics already turned into XP and trial progress: all movement, running, swimming (in cm). */
	private static final Map<ServerPlayer, long[]> COUNTED = new WeakHashMap<>();
	/** Game time of each player's last Nine Lives. By id, so that dying or rejoining does not reset it. */
	private static final Map<UUID, Long> NINE_LIVES_USED = new HashMap<>();

	private Adventuring() {
	}

	static void init() {
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> refreshAttributes(newPlayer));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player && Prestige.ignores(player, source)) && !dodges(entity, source));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !cheatsDeath(entity, source));
	}

	/** Forgets who used what when a world closes. */
	static void clear() {
		NINE_LIVES_USED.clear();
	}

	// --- Agility ---

	/** Speed, luck and the movement perks are attribute modifiers, so the client moves exactly as the server expects. */
	static void refreshAttributes(ServerPlayer player) {
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		SkillData data = Skills.data(player);
		boolean on = cfg.skills;
		modify(player, Attributes.MOVEMENT_SPEED, on ? Leveling.bonus(data, Skill.AGILITY, cfg.moveSpeedAtMax) : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modify(player, Attributes.LUCK, on ? Leveling.bonus(data, Skill.LUCK, 2f) : 0, AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.STEP_HEIGHT, on && data.has(Perk.MOUNTAIN_GOAT) ? 0.4 : 0, AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.SAFE_FALL_DISTANCE, on && data.has(Perk.SOFT_LANDING) ? 5 : 0, AttributeModifier.Operation.ADD_VALUE);
		Prestige.refresh(player);
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		var id = LivingSeasons.id("skills");
		AttributeModifier current = instance.getModifier(id);
		if (current == null ? amount == 0 : current.amount() == amount) {
			return;
		}
		if (amount == 0) {
			instance.removeModifier(id);
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
		}
	}

	/** Every 10 seconds: XP for the way you ran, swam and climbed, from the game's own statistics. 20 blocks of running is 1 XP. */
	static void countDistance(ServerPlayer player) {
		var stats = player.getStats();
		long run = stats.getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM));
		long swim = stats.getValue(Stats.CUSTOM.get(Stats.SWIM_ONE_CM));
		long climb = stats.getValue(Stats.CUSTOM.get(Stats.CLIMB_ONE_CM));
		long all = run + 2 * swim + 3 * climb;
		long[] counted = COUNTED.get(player);
		if (counted == null || all < counted[0] || run < counted[1] || swim < counted[2]) {
			COUNTED.put(player, new long[]{all, run, swim});
			return;
		}
		int xp = (int) ((all - counted[0]) / 2000);
		counted[0] += xp * 2000L;
		Skills.addXp(player, Skill.AGILITY, xp, false);
		int ran = (int) ((run - counted[1]) / 100);
		counted[1] += ran * 100L;
		if (ran > 0) {
			Skills.trialEvent(player, Skill.AGILITY, Trial.Kind.MOVE, "run", ran, 0);
		}
		int swam = (int) ((swim - counted[2]) / 100);
		counted[2] += swam * 100L;
		if (swam > 0) {
			Skills.trialEvent(player, Skill.AGILITY, Trial.Kind.MOVE, "swim", swam, 0);
		}
	}

	private static float dodgeChance(SkillData data) {
		return (data.has(Perk.DODGE) ? 0.12f : 0f) + data.value(Upgrade.CHARMED);
	}

	private static boolean dodges(LivingEntity entity, DamageSource source) {
		if (!SkillsConfig.INSTANCE.skills || !(entity instanceof ServerPlayer player) || source.getEntity() == null || source.getEntity() == entity
			|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || player.getRandom().nextFloat() >= dodgeChance(Skills.data(player))) {
			return false;
		}
		player.level().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(0.4), player.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.6f);
		player.sendSystemMessage(Component.literal("Dodged!").withStyle(ChatFormatting.GREEN), true);
		return true;
	}

	// --- Luck ---

	private static boolean cheatsDeath(LivingEntity entity, DamageSource source) {
		if (!SkillsConfig.INSTANCE.skills || !(entity instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
			|| !Skills.data(player).has(Perk.NINE_LIVES)) {
			return false;
		}
		long now = player.level().getServer().overworld().getGameTime();
		Long last = NINE_LIVES_USED.get(player.getUUID());
		if (last != null && now >= last && now - last < NINE_LIVES_COOLDOWN) {
			return false;
		}
		NINE_LIVES_USED.put(player.getUUID(), now);
		player.setHealth(2f);
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 4, true, false, true));
		player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 1.4f);
		player.sendSystemMessage(Component.literal("Nine Lives! That should have killed you.").withStyle(ChatFormatting.GOLD));
		return true;
	}

	/** Treasure Sense: sparks drift from the player toward the nearest chest nobody has opened yet, which chimes softly. */
	static void senseTreasure(ServerPlayer player) {
		BlockPos chest = nearestTreasure(player);
		if (chest == null) {
			return;
		}
		ServerLevel level = player.level();
		Vec3 from = player.getEyePosition().subtract(0, 0.4, 0);
		Vec3 way = Vec3.atCenterOf(chest).subtract(from);
		double length = way.length();
		Vec3 step = way.normalize();
		for (double d = 1.5; d < Math.min(6, length); d += 0.5) {
			Vec3 p = from.add(step.scale(d));
			level.sendParticles(ParticleTypes.WAX_ON, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
		}
		level.playSound(null, chest, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2f, 0.8f);
	}

	public static @Nullable BlockPos nearestTreasure(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos at = player.blockPosition();
		BlockPos best = null;
		double bestDistance = SENSE_RANGE * SENSE_RANGE;
		for (int cx = (at.getX() - SENSE_RANGE) >> 4; cx <= (at.getX() + SENSE_RANGE) >> 4; cx++) {
			for (int cz = (at.getZ() - SENSE_RANGE) >> 4; cz <= (at.getZ() + SENSE_RANGE) >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (be instanceof RandomizableContainer c && c.getLootTable() != null && SkillLoot.isTreasure(c.getLootTable().identifier().getPath())
						&& !PersonalChests.isOpenedBy(be, player)) {
						double d = be.getBlockPos().distSqr(at);
						if (d <= bestDistance) {
							bestDistance = d;
							best = be.getBlockPos();
						}
					}
				}
			}
		}
		return best;
	}

	// --- Husbandry ---

	/** Called when a player's two animals have a baby (or, for turtles and frogs, are about to lay eggs: then child is null). */
	public static void onBred(ServerPlayer player, Animal parent, Animal partner, @Nullable AgeableMob child) {
		if (!SkillsConfig.INSTANCE.skills) {
			return;
		}
		Skills.addXp(player, Skill.HUSBANDRY, 15);
		Skills.trialEvent(player, Skill.HUSBANDRY, Trial.Kind.BREED, BuiltInRegistries.ENTITY_TYPE.getKey(parent.getType()).getPath(), 1, 0);
		if (child == null || !(parent.level() instanceof ServerLevel level)) {
			return;
		}
		SkillData data = Skills.data(player);
		boolean nursery = data.has(Perk.NURSERY);
		if (nursery) {
			child.setAge(AgeableMob.BABY_START_AGE / 2);
		}
		if (parent.getRandom().nextFloat() < Leveling.bonus(data, Skill.HUSBANDRY, SkillsConfig.INSTANCE.twinChanceAtMax)) {
			AgeableMob twin = parent.getBreedOffspring(level, partner);
			if (twin != null) {
				twin.setBaby(true);
				if (nursery) {
					twin.setAge(AgeableMob.BABY_START_AGE / 2);
				}
				twin.snapTo(parent.getX(), parent.getY(), parent.getZ(), 0f, 0f);
				level.addFreshEntityWithPassengers(twin);
			}
		}
	}

	public static void onTamed(ServerPlayer player, Animal animal) {
		if (SkillsConfig.INSTANCE.skills) {
			Skills.addXp(player, Skill.HUSBANDRY, 25);
			Riding.onTamed(player, animal);
			Skills.trialEvent(player, Skill.HUSBANDRY, Trial.Kind.TAME, BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getPath(), 1, 0);
		}
	}

	// --- Fishing ---

	/** How many extra ticks to take off the wait for a bite, this tick. */
	public static int fasterBite(ServerPlayer player, RandomSource random) {
		if (!SkillsConfig.INSTANCE.skills) {
			return 0;
		}
		SkillData data = Skills.data(player);
		float speed = 1f + Leveling.bonus(data, Skill.FISHING, SkillsConfig.INSTANCE.biteSpeedAtMax);
		if (data.has(Perk.ICE_FISHER) && SeasonClock.season() == Season.WINTER) {
			speed *= 1.5f;
		}
		float extra = speed - 1f;
		int whole = (int) extra;
		return whole + (random.nextFloat() < extra - whole ? 1 : 0);
	}

	static void tick(MinecraftServer server) {
		if (!SkillsConfig.INSTANCE.skills) {
			return;
		}
		int now = server.getTickCount();
		if (now % 5 == 0) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Exploring.onRoad(player, Skills.data(player).has(Perk.PATHFINDER));
				Prestige.refresh(player);
				net.livingseasons.paths.PathPerks.refresh(player);
			}
		}
		if (now % 100 == 0) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!player.isSpectator() && Skills.data(player).has(Perk.TREASURE_SENSE)) {
					senseTreasure(player);
				}
				Exploring.look(player);
				Exploring.caveEyes(player, Skills.data(player));
				Weapons.tidewalk(player, Skills.data(player));
				if (now % 200 == 0) {
					countDistance(player);
				}
			}
		}
	}
}
