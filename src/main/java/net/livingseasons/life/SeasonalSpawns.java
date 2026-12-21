package net.livingseasons.life;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Extra spawns that follow the seasons, on top of vanilla's: undead on long winter nights, wolf packs
 * in the snow, spiders in the fall, slimes in autumn swamps, drowned along stormy winter coasts,
 * dolphins, turtles and salmon in summer. One try per player every 10 seconds, with a local cap so it
 * never piles up.
 */
public final class SeasonalSpawns {
	private SeasonalSpawns() {
	}

	public static void tick(ServerLevel level) {
		if (!SeasonClock.isActive() || !SeasonsConfig.INSTANCE.seasonalMobs || level.dimension() != Level.OVERWORLD) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || (level.getGameTime() + player.getId()) % 200 != 0) {
				continue;
			}
			trySpawn(level, player, random);
		}
	}

	private static void trySpawn(ServerLevel level, ServerPlayer player, RandomSource random) {
		Season season = SeasonClock.season();
		boolean night = level.isDarkOutside();
		Holder<Biome> biome = level.getBiome(player.blockPosition());
		boolean cold = Climate.temperature(level, player.blockPosition()) < 0.2f || biome.is(ConventionalBiomeTags.IS_SNOWY);

		if (season == Season.WINTER && night) {
			if (cold && (biome.is(ConventionalBiomeTags.IS_TAIGA) || biome.is(ConventionalBiomeTags.IS_SNOWY)) && random.nextFloat() < 0.04f) {
				wolfPack(level, player, random);
				return;
			}
			if (random.nextFloat() < 0.5f) {
				EntityType<?> type = cold && random.nextBoolean() ? EntityTypes.STRAY : random.nextBoolean() ? EntityTypes.ZOMBIE : EntityTypes.SKELETON;
				spawnNear(level, player, type, MobCategory.MONSTER, false, random);
			}
		} else if (season == Season.FALL) {
			if (night && random.nextFloat() < 0.35f) {
				spawnNear(level, player, EntityTypes.SPIDER, MobCategory.MONSTER, false, random);
			}
			if (biome.is(ConventionalBiomeTags.IS_SWAMP) && random.nextFloat() < 0.3f) {
				spawnNear(level, player, EntityTypes.SLIME, MobCategory.MONSTER, false, random);
			}
		} else if (season == Season.SUMMER && !night) {
			if (biome.is(ConventionalBiomeTags.IS_OCEAN) && random.nextFloat() < 0.3f) {
				spawnNear(level, player, EntityTypes.DOLPHIN, MobCategory.WATER_CREATURE, true, random);
			} else if (biome.is(ConventionalBiomeTags.IS_BEACH) && random.nextFloat() < 0.2f) {
				spawnNear(level, player, EntityTypes.TURTLE, MobCategory.CREATURE, false, random);
			} else if (biome.is(ConventionalBiomeTags.IS_RIVER) && random.nextFloat() < 0.4f) {
				spawnNear(level, player, EntityTypes.SALMON, MobCategory.WATER_AMBIENT, true, random);
			}
		}

		if (season == Season.WINTER && level.isRaining()
			&& (biome.is(ConventionalBiomeTags.IS_BEACH) || biome.is(ConventionalBiomeTags.IS_OCEAN)) && random.nextFloat() < 0.35f) {
			spawnNear(level, player, EntityTypes.DROWNED, MobCategory.MONSTER, true, random);
		}
	}

	private static Entity spawnNear(ServerLevel level, ServerPlayer player, EntityType<?> type, MobCategory category, boolean inWater,
		RandomSource random) {
		AABB area = player.getBoundingBox().inflate(48, 24, 48);
		int cap = category == MobCategory.MONSTER ? 14 : 6;
		int nearby = level.getEntitiesOfClass(Mob.class, area,
			m -> category == MobCategory.MONSTER ? m.getType().getCategory() == MobCategory.MONSTER : m.getType() == type).size();
		if (nearby >= cap) {
			return null;
		}
		for (int attempt = 0; attempt < 4; attempt++) {
			float angle = random.nextFloat() * Mth.TWO_PI;
			int dist = 24 + random.nextInt(17);
			int x = player.getBlockX() + Math.round(Mth.cos(angle) * dist);
			int z = player.getBlockZ() + Math.round(Mth.sin(angle) * dist);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
				continue;
			}
			BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
			if (inWater) {
				pos = pos.below();
				if (!level.getFluidState(pos).isSource()) {
					continue;
				}
			}
			if (!SpawnPlacements.isSpawnPositionOk(type, level, pos)
				|| !SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL, pos, random)) {
				continue;
			}
			Entity entity = type.spawn(level, pos, EntitySpawnReason.NATURAL);
			if (entity != null) {
				return entity;
			}
		}
		return null;
	}

	/** A hungry winter wolf pack. On "survival" difficulty they hunt the player. */
	private static void wolfPack(ServerLevel level, ServerPlayer player, RandomSource random) {
		Entity leader = spawnNear(level, player, EntityTypes.WOLF, MobCategory.CREATURE, false, random);
		if (!(leader instanceof Wolf)) {
			return;
		}
		int size = 2 + random.nextInt(3);
		for (int i = 0; i < size; i++) {
			BlockPos p = leader.blockPosition().offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2);
			p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
			Entity wolf = EntityTypes.WOLF.spawn(level, p, EntitySpawnReason.NATURAL);
			if (wolf instanceof Wolf w && SeasonsConfig.INSTANCE.survival() && !player.isCreative()) {
				w.setPersistentAngerTarget(EntityReference.of(player));
				w.startPersistentAngerTimer();
			}
		}
		if (SeasonsConfig.INSTANCE.survival() && !player.isCreative() && leader instanceof Wolf w) {
			w.setPersistentAngerTarget(EntityReference.of(player));
			w.startPersistentAngerTimer();
		}
	}

	/** Desert husks are stronger in the summer heat. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		if (entity instanceof Husk husk && SeasonClock.isActive() && SeasonsConfig.INSTANCE.seasonalMobs
			&& SeasonClock.season() == Season.SUMMER && !husk.hasEffect(MobEffects.STRENGTH)) {
			husk.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 6000, 0));
			husk.addEffect(new MobEffectInstance(MobEffects.SPEED, 6000, 0));
		}
	}
}
