package net.livingseasons.wild;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.villagers.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Brings the wild animals, by land, season and time of day. They have a limit of their own around every player and count for none of
 * the game's, so that farms and everything else that spawns stay as they were.
 */
public final class WildSpawns {
	/** How far around a player they are counted. */
	private static final int AROUND = 80;
	/** How many there are around one player at most, all kinds together. */
	private static final int LIMIT = 26;
	/** The sea has room for its own. */
	private static final int SEA_LIMIT = 14;
	private static final int STORK_CHEER = 4;

	private WildSpawns() {
	}

	public static boolean isOn(ServerLevel level) {
		return SeasonsConfig.INSTANCE.wildAnimals && level.dimension() == Level.OVERWORLD && level.getGameRules().get(GameRules.SPAWN_MOBS);
	}

	static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || !isOn(level)) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			long time = level.getGameTime() + player.getId() * 7L;
			if (player.isSpectator()) {
				continue;
			}
			if (time % 60 == 0) {
				someone(level, player);
			}
			if (time % 60 == 30) {
				sea(level, player);
			}
			if (time % 200 == 100) {
				flock(level, player, false);
			}
			if (time % 400 == 0 && StorkNest.isTheirTime()) {
				roofs(level, player);
			}
		}
	}

	private static Season season() {
		return SeasonClock.isActive() ? SeasonClock.season() : Season.SUMMER;
	}

	static void someone(ServerLevel level, ServerPlayer player) {
		AABB box = player.getBoundingBox().inflate(AROUND, 64, AROUND);
		List<WildAnimal> here = level.getEntitiesOfClass(WildAnimal.class, box, a -> a.isWild() && !(a instanceof SeaAnimal) && !(a instanceof Stork) && !(a instanceof WildGoose g && g.isMigrating()));
		if (here.size() >= LIMIT) {
			return;
		}
		RandomSource random = level.getRandom();
		boolean night = level.isDarkOutside();
		Season season = season();
		for (int i = 0; i < 8; i++) {
			EntityType<? extends WildAnimal> type = WildAnimals.LAND.get(random.nextInt(WildAnimals.LAND.size()));
			long same = here.stream().filter(a -> a.getType() == type).count();
			if (type == WildAnimals.DEER && same < 3 && random.nextInt(3) == 0) {
				herd(level, player, random, season);
			} else if (type == WildAnimals.BEAR && same < 1) {
				if (season == Season.WINTER) {
					den(level, player, random);
				} else if (random.nextInt(4) == 0) {
					bears(level, player, random, season);
				}
			} else if (type == WildAnimals.SQUIRREL && same < 4 && !night && (season != Season.WINTER || random.nextInt(4) == 0)) {
				put(level, WildAnimals.SQUIRREL, spot(level, player, random, 22, 40, WildSpawns::isWood), a -> { });
			} else if (type == WildAnimals.HEDGEHOG && same < 2 && season != Season.WINTER && (night || random.nextInt(8) == 0)) {
				put(level, WildAnimals.HEDGEHOG, spot(level, player, random, 18, 36, b -> isWood(b) || isMeadow(b)), a -> { });
			} else if (type == WildAnimals.SONGBIRD && same < 9 && !night) {
				birds(level, player, random, season);
			} else if (type == WildAnimals.WILD_GOOSE && same < 3 && !night && (season == Season.SPRING || season == Season.SUMMER)) {
				gaggle(level, player, random, season);
			} else if (type == WildAnimals.BARN_OWL && same < 1 && night && random.nextInt(3) == 0) {
				put(level, WildAnimals.BARN_OWL, tree(level, spot(level, player, random, 24, 44, b -> isWood(b) || isMeadow(b))), a -> { });
			} else if (type == WildAnimals.MOOSE && same < 1 && random.nextInt(3) == 0) {
				moose(level, player, random, season);
			} else if (type == WildAnimals.PENGUIN && same < 3) {
				colony(level, WildAnimals.PENGUIN, shore(level, player, random, WildSpawns::isPolar), random, 5 + random.nextInt(4), season == Season.SPRING || season == Season.SUMMER ? 4 : 0, true);
			} else if (type == WildAnimals.SEAL && same < 2) {
				colony(level, WildAnimals.SEAL, shore(level, player, random, WildSpawns::isColdCoast), random, 2 + random.nextInt(3), season == Season.SPRING || season == Season.WINTER ? 3 : 0, false);
			} else if (type == WildAnimals.PUFFIN && same < 3 && !night) {
				colony(level, WildAnimals.PUFFIN, shore(level, player, random, WildSpawns::isColdCoast), random, 3 + random.nextInt(4), 0, false);
			} else if (type == WildAnimals.ARCTIC_HARE && same < 3) {
				put(level, WildAnimals.ARCTIC_HARE, spot(level, player, random, 22, 44, WildSpawns::isSnowy), a -> { });
			} else if (type == WildAnimals.SNOWY_OWL && same < 1 && random.nextInt(3) == 0) {
				put(level, WildAnimals.SNOWY_OWL, spot(level, player, random, 24, 48, b -> isSnowy(b) && !b.is(BiomeTags.IS_TAIGA)), a -> { });
			} else if (type == WildAnimals.CROCODILE && same < 2 && random.nextInt(2) == 0) {
				crocodiles(level, player, random, season);
			} else if (type == WildAnimals.OTTER && same < 2) {
				colony(level, WildAnimals.OTTER, unfrozen(level, shore(level, player, random, WildSpawns::isFresh)), random, 1 + random.nextInt(3), isYoungTime(season) ? 2 : 0, false);
			} else if (type == WildAnimals.BEAVER && same < 2) {
				BlockPos at = unfrozen(level, shore(level, player, random, WildSpawns::isFresh));
				if (at != null && isWooded(level, at)) {
					colony(level, WildAnimals.BEAVER, at, random, 1 + random.nextInt(3), isYoungTime(season) ? 2 : 0, false);
				}
			} else if (type == WildAnimals.DUCK && same < 5) {
				ducks(level, player, random, season);
			} else if (type == WildAnimals.SWAN && same < 1) {
				swans(level, player, random, season);
			} else if (type == WildAnimals.HERON && same < 2 && !night) {
				BlockPos at = unfrozen(level, shore(level, player, random, WildSpawns::isFresh));
				put(level, WildAnimals.HERON, at, a -> { });
			} else if (type == WildAnimals.KINGFISHER && same < 2 && !night) {
				BlockPos at = tree(level, unfrozen(level, shore(level, player, random, WildSpawns::isFresh)));
				put(level, WildAnimals.KINGFISHER, at, a -> { });
			} else if (type == WildAnimals.ELEPHANT && same < 1) {
				plains(level, type, player, random, 1 + random.nextInt(3), season == Season.WINTER ? 0 : 1 + random.nextInt(2), 36);
			} else if (type == WildAnimals.GIRAFFE && same < 2) {
				plains(level, type, player, random, 2 + random.nextInt(2), isYoungTime(season) ? random.nextInt(2) : 0, 32);
			} else if (type == WildAnimals.ZEBRA && same < 3) {
				plains(level, type, player, random, 4 + random.nextInt(4), isYoungTime(season) ? 1 + random.nextInt(2) : 0, 32);
			} else if (type == WildAnimals.LION && same < 1 && random.nextInt(2) == 0) {
				plains(level, type, player, random, 2 + random.nextInt(3), random.nextInt(3), 38);
			} else if (type == WildAnimals.RHINO && same < 1 && random.nextInt(2) == 0) {
				plains(level, type, player, random, 1, random.nextInt(3) == 0 ? 1 : 0, 34);
			} else if (type == WildAnimals.FLAMINGO && same < 3) {
				flamingos(level, player, random);
			} else if (type == WildAnimals.TOUCAN && same < 4 && !night) {
				BlockPos at = spot(level, player, random, 18, 40, b -> b.is(BiomeTags.IS_JUNGLE));
				for (int k = random.nextInt(3); at != null && k >= 0; k--) {
					put(level, WildAnimals.TOUCAN, tree(level, beside(level, at, random, 4)), a -> { });
				}
			} else if (type == WildAnimals.PEACOCK && same < 2) {
				peafowl(level, player, random);
			} else if (type == WildAnimals.EAGLE && same < 1 && !night && random.nextInt(2) == 0) {
				eagles(level, player, random);
			} else if (type == WildAnimals.WOODPECKER && same < 2 && !night) {
				BlockPos at = spot(level, player, random, 18, 38, WildSpawns::isWood);
				put(level, WildAnimals.WOODPECKER, tree(level, at), a -> { });
			} else if (type == WildAnimals.BADGER && same < 1 && (night || random.nextInt(4) == 0)) {
				family(level, type, spot(level, player, random, 20, 42, b -> isWood(b) || isMeadow(b) || b.is(BiomeTags.IS_SAVANNA)), random, 1 + random.nextInt(2), isYoungTime(season) ? random.nextInt(3) : 0);
			} else if (type == WildAnimals.RACCOON && same < 2) {
				family(level, type, spot(level, player, random, 20, 42, b -> isWood(b) || b.is(ConventionalBiomeTags.IS_SWAMP) || b.is(BiomeTags.IS_RIVER)), random, 1 + random.nextInt(3), isYoungTime(season) ? random.nextInt(3) : 0);
			} else if (type == WildAnimals.LYNX && same < 1 && random.nextInt(3) == 0) {
				family(level, type, spot(level, player, random, 28, 52, b -> isWood(b) || isHigh(b)), random, 1, isYoungTime(season) && random.nextInt(2) == 0 ? 1 + random.nextInt(2) : 0);
			} else if (type == WildAnimals.BOAR && same < 1 && random.nextInt(2) == 0) {
				BlockPos at = spot(level, player, random, 28, 52, WildSpawns::isWood);
				boolean alone = random.nextInt(3) == 0;
				family(level, type, at, random, alone ? 1 : 2 + random.nextInt(2), !alone && isYoungTime(season) ? 2 + random.nextInt(4) : 0);
			}
		}
	}

	// --- Mountains and woods ---

	private static boolean isHigh(Holder<Biome> b) {
		return b.is(ConventionalBiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_HILL) || b.is(ConventionalBiomeTags.IS_WINDSWEPT);
	}

	/** One, or a pair, on the heights and along cold coasts and rivers. */
	private static void eagles(ServerLevel level, ServerPlayer player, RandomSource random) {
		for (int i = 0; i < 8; i++) {
			BlockPos at = column(level, player, random, 26, 56);
			if (at == null || !level.getFluidState(at.below()).isEmpty() || Towns.at(level, at) != null) {
				continue;
			}
			Holder<Biome> b = level.getBiome(at);
			if (isHigh(b) || isColdCoast(b) || random.nextInt(3) == 0 && (b.is(BiomeTags.IS_TAIGA) || b.is(BiomeTags.IS_RIVER))) {
				int many = 1 + random.nextInt(2), coat = coat(level, WildAnimals.EAGLE, at);
				for (int k = 0; k < many; k++) {
					put(level, WildAnimals.EAGLE, tree(level, at.offset(k * 3, 0, k * 2)), a -> a.setCoat(coat));
				}
				return;
			}
		}
	}

	/** Some old ones and their young. Where there are young ones, the old are females. */
	private static void family(ServerLevel level, EntityType<? extends WildAnimal> type, @Nullable BlockPos at, RandomSource random, int old, int young) {
		if (at == null || Towns.at(level, at) != null) {
			return;
		}
		for (int i = 0; i < old + young; i++) {
			int n = i;
			for (int q = 0; q < 3; q++) {
				if (put(level, type, i == 0 ? at : beside(level, at, random, 4), a -> {
					a.setKind(old > 1 || young > 0 ? 1 : 0);
					if (n >= old) {
						a.setKind(random.nextInt(2));
						a.setAge(-48000);
					}
				})) {
					break;
				}
			}
		}
	}

	// --- The sea ---

	private static boolean isWarmSea(Holder<Biome> b) {
		return b.is(Biomes.WARM_OCEAN) || b.is(Biomes.LUKEWARM_OCEAN) || b.is(Biomes.DEEP_LUKEWARM_OCEAN);
	}

	private static boolean isColdSea(Holder<Biome> b) {
		return b.is(Biomes.COLD_OCEAN) || b.is(Biomes.DEEP_COLD_OCEAN) || b.is(Biomes.FROZEN_OCEAN) || b.is(Biomes.DEEP_FROZEN_OCEAN);
	}

	private static boolean isSea(Holder<Biome> b) {
		return b.is(BiomeTags.IS_OCEAN);
	}

	static void sea(ServerLevel level, ServerPlayer player) {
		RandomSource random = level.getRandom();
		BlockPos at = column(level, player, random, 30, 68);
		if (at == null || !isSea(level.getBiome(at))) {
			return;
		}
		SeaAnimal.Water w = SeaAnimal.water(level, at.getX(), at.getZ());
		if (w == null || w.deep() < 3 || Math.abs(w.surface() - player.getY()) > 70) {
			return;
		}
		List<SeaAnimal> here = level.getEntitiesOfClass(SeaAnimal.class, player.getBoundingBox().inflate(AROUND, 80, AROUND), SeaAnimal::isWild);
		if (here.size() >= SEA_LIMIT) {
			return;
		}
		Holder<Biome> b = level.getBiome(at);
		boolean warm = isWarmSea(b), cold = isColdSea(b), night = level.isDarkOutside();
		Season season = season();
		boolean winter = season == Season.WINTER || season == Season.SPRING;
		long whales = here.stream().filter(a -> a instanceof Whale q && !q.isOrca()).count();
		for (int i = 0; i < 3; i++) {
			EntityType<? extends WildAnimal> type = WildAnimals.SEA.get(random.nextInt(WildAnimals.SEA.size()));
			long same = here.stream().filter(a -> a.getType() == type).count();
			if (type == WildAnimals.HUMPBACK_WHALE) {
				// They have their calves in warm seas in winter, and eat in cold ones in summer.
				if (whales == 0 && w.deep() >= 14 && (winter ? !cold : !warm)) {
					pod(level, type, at, w, random, 1 + random.nextInt(2), winter && random.nextInt(2) == 0 ? 1 : 0);
					return;
				}
			} else if (type == WildAnimals.BLUE_WHALE) {
				if (whales == 0 && w.deep() >= 20 && random.nextInt(2) == 0) {
					pod(level, type, at, w, random, 1, random.nextInt(5) == 0 ? 1 : 0);
					return;
				}
			} else if (type == WildAnimals.SPERM_WHALE) {
				if (whales == 0 && w.deep() >= 24) {
					pod(level, type, at, w, random, 1 + random.nextInt(2), random.nextInt(3) == 0 ? 1 : 0);
					return;
				}
			} else if (type == WildAnimals.ORCA) {
				if (same == 0 && w.deep() >= 11 && !warm && random.nextInt(2) == 0) {
					pod(level, type, at, w, random, 2 + random.nextInt(3), random.nextInt(2));
					return;
				}
			} else if (type == WildAnimals.GREAT_WHITE_SHARK) {
				if (same == 0 && w.deep() >= 9 && !b.is(Biomes.WARM_OCEAN) && !b.is(Biomes.FROZEN_OCEAN) && !b.is(Biomes.DEEP_FROZEN_OCEAN) && random.nextInt(2) == 0) {
					pod(level, type, at, w, random, 1, 0);
					return;
				}
			} else if (type == WildAnimals.HAMMERHEAD_SHARK) {
				if (same == 0 && w.deep() >= 8 && warm) {
					pod(level, type, at, w, random, 1 + random.nextInt(3), 0);
					return;
				}
			} else if (type == WildAnimals.REEF_SHARK) {
				if (same < 2 && w.deep() >= 5 && warm) {
					pod(level, type, at, w, random, 1 + random.nextInt(2), 0);
					return;
				}
			} else if (type == WildAnimals.WHALE_SHARK) {
				if (same == 0 && w.deep() >= 12 && warm && random.nextInt(2) == 0) {
					pod(level, type, at, w, random, 1, 0);
					return;
				}
			} else if (type == WildAnimals.MANTA_RAY) {
				if (same == 0 && w.deep() >= 9 && warm) {
					pod(level, type, at, w, random, 1 + random.nextInt(3), 0);
					return;
				}
			} else if (type == WildAnimals.EAGLE_RAY) {
				if (same == 0 && w.deep() >= 5 && warm) {
					pod(level, type, at, w, random, 2 + random.nextInt(3), 0);
					return;
				}
			} else if (type == WildAnimals.STINGRAY) {
				if (same < 2 && w.deep() < 26 && !cold) {
					pod(level, type, at, w, random, 1, 0);
					return;
				}
			} else if (type == WildAnimals.MOON_JELLYFISH) {
				if (same == 0 && w.deep() >= 4 && !b.is(Biomes.FROZEN_OCEAN) && !b.is(Biomes.DEEP_FROZEN_OCEAN) && season != Season.WINTER) {
					pod(level, type, at, w, random, 3 + random.nextInt(4), 0);
					return;
				}
			} else if (type == WildAnimals.LIONS_MANE_JELLYFISH) {
				if (same == 0 && w.deep() >= 7 && !warm) {
					pod(level, type, at, w, random, 1 + random.nextInt(2), 0);
					return;
				}
			} else if (type == WildAnimals.NIGHT_LIGHT_JELLYFISH) {
				if (same == 0 && w.deep() >= 5 && !cold && (night || random.nextInt(4) == 0)) {
					pod(level, type, at, w, random, 3 + random.nextInt(4), 0);
					return;
				}
			} else if (type == WildAnimals.SEAHORSE && same < 3 && warm) {
				BlockPos grass = Seahorse.plant(level, new BlockPos(at.getX(), w.bottom() + 2, at.getZ()), 8, random);
				if (grass != null && SeaAnimal.water(level, grass.getX(), grass.getZ()) instanceof SeaAnimal.Water g) {
					pod(level, type, grass, g, random, 2 + random.nextInt(2), 0);
					return;
				}
			}
		}
	}

	/** Some of a kind under water, and their young. */
	private static void pod(ServerLevel level, EntityType<? extends WildAnimal> type, BlockPos at, SeaAnimal.Water w, RandomSource random, int old, int young) {
		float yaw = random.nextFloat() * 360, wide = type.getWidth(), high = type.getHeight();
		double deep = type == WildAnimals.STINGRAY || type == WildAnimals.SEAHORSE ? 0.3 : (w.deep() - high - 2) * random.nextDouble() * 0.8 + 0.6;
		int far = Math.max(2, Mth.ceil(wide * 2.2));
		boolean one = type == WildAnimals.ORCA;
		for (int i = 0; i < old + young; i++) {
			int n = i;
			for (int k = 0; k < 8; k++) {
				int x = i == 0 ? at.getX() : at.getX() + random.nextInt(far * 2 + 1) - far, z = i == 0 ? at.getZ() : at.getZ() + random.nextInt(far * 2 + 1) - far;
				SeaAnimal.Water q = SeaAnimal.water(level, x, z);
				if (q == null || q.deep() < high + 1) {
					continue;
				}
				int y = Mth.floor(Math.min(q.bottom() + deep, q.surface() - high - 0.5));
				if (put(level, type, new BlockPos(x, Math.max(y, q.bottom()), z), a -> {
					a.setKind(one ? (n == 0 ? Whale.BULL : Whale.COW) : 0);
					a.setYRot(yaw);
					a.yBodyRot = a.yHeadRot = yaw;
					if (n >= old) {
						a.setKind(Whale.COW);
						a.setAge(-48000);
					}
				})) {
					break;
				}
			}
		}
	}

	private static boolean isWood(Holder<Biome> biome) {
		return biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(ConventionalBiomeTags.IS_FOREST);
	}

	private static boolean isMeadow(Holder<Biome> biome) {
		return biome.is(ConventionalBiomeTags.IS_PLAINS) || biome.is(ConventionalBiomeTags.IS_SWAMP) || biome.is(Biomes.MEADOW);
	}

	private static boolean isSnowy(Holder<Biome> biome) {
		return biome.is(ConventionalBiomeTags.IS_SNOWY) || biome.is(ConventionalBiomeTags.IS_ICY);
	}

	/** Where penguins live: ice and snow, but not the woods. */
	private static boolean isPolar(Holder<Biome> biome) {
		return isSnowy(biome) && !isWood(biome) && !biome.is(ConventionalBiomeTags.IS_MOUNTAIN);
	}

	/** Shores and ice of a cold sea. */
	private static boolean isColdCoast(Holder<Biome> biome) {
		return biome.is(ConventionalBiomeTags.IS_STONY_SHORES) || biome.is(Biomes.SNOWY_BEACH) || biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN) || biome.is(BiomeTags.IS_BEACH) && biome.value().getBaseTemperature() < 0.5f;
	}

	/** Rivers, swamps and mangroves. */
	private static boolean isFresh(Holder<Biome> biome) {
		return biome.is(BiomeTags.IS_RIVER) || biome.is(ConventionalBiomeTags.IS_SWAMP);
	}

	private static boolean isYoungTime(Season season) {
		return season == Season.SPRING || season == Season.SUMMER;
	}

	private static @Nullable BlockPos unfrozen(ServerLevel level, @Nullable BlockPos at) {
		return at == null || net.livingseasons.world.Climate.isFreezing(level, at) ? null : at;
	}

	/** Whether one of the lands around here is like that. Rivers are a land of their own. */
	private static boolean isBy(ServerLevel level, BlockPos at, java.util.function.Predicate<Holder<Biome>> land) {
		for (int i = 0; i < 8; i++) {
			double a = i * Mth.TWO_PI / 8;
			BlockPos p = at.offset((int) (Math.cos(a) * 24), 0, (int) (Math.sin(a) * 24));
			if (WildAnimal.isThere(level, p) && land.test(level.getBiome(p))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isWooded(ServerLevel level, BlockPos at) {
		return level.getBiome(at).is(ConventionalBiomeTags.IS_SWAMP) || isBy(level, at, WildSpawns::isWood);
	}

	/** In swamps, and where a river runs through a hot land. */
	private static void crocodiles(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		BlockPos at = unfrozen(level, shore(level, player, random, b -> isFresh(b) || b.is(BiomeTags.IS_JUNGLE)));
		if (at == null || !level.getBiome(at).is(ConventionalBiomeTags.IS_SWAMP) && !isBy(level, at, b -> b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_JUNGLE) || b.is(BiomeTags.IS_BADLANDS) || b.is(Biomes.DESERT))) {
			return;
		}
		boolean nest = isYoungTime(season) && random.nextInt(3) == 0;
		colony(level, WildAnimals.CROCODILE, at, random, nest ? 5 : 1 + random.nextInt(2), nest ? 1 : 0, false);
	}

	/** A place on open fresh water. */
	private static @Nullable BlockPos pond(ServerLevel level, ServerPlayer player, RandomSource random) {
		for (int i = 0; i < 12; i++) {
			BlockPos at = column(level, player, random, 24, 52);
			if (at != null && level.getFluidState(at.below()).is(FluidTags.WATER) && !level.getBiome(at).is(BiomeTags.IS_OCEAN) && !net.livingseasons.world.Climate.isFreezing(level, at)) {
				return at;
			}
		}
		return null;
	}

	/** Pairs of one kind, or a hen with her ducklings. */
	private static void ducks(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		BlockPos at = pond(level, player, random);
		if (at == null) {
			return;
		}
		int coat = coat(level, WildAnimals.DUCK, at);
		if (season == Season.WINTER && coat != 0) {
			return;
		}
		int young = isYoungTime(season) && random.nextInt(2) == 0 ? 3 + random.nextInt(4) : 0, old = young > 0 ? 1 : 2 + random.nextInt(4);
		afloat(level, WildAnimals.DUCK, at, random, old, young, a -> a.setCoat(coat), young > 0);
	}

	private static void swans(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		BlockPos at = pond(level, player, random);
		if (at != null) {
			int coat = coat(level, WildAnimals.SWAN, at);
			afloat(level, WildAnimals.SWAN, at, random, 2, isYoungTime(season) ? random.nextInt(5) : 0, a -> a.setCoat(coat), false);
		}
	}

	private static void afloat(ServerLevel level, EntityType<? extends WildAnimal> type, BlockPos at, RandomSource random, int old, int young, Consumer<WildAnimal> set, boolean hen) {
		for (int i = 0; i < old + young; i++) {
			int n = i;
			for (int k = 0; k < 6; k++) {
				BlockPos p = i == 0 ? at : at.offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2);
				p = new BlockPos(p.getX(), WildAnimal.top(level, p.getX(), p.getZ()), p.getZ());
				if (!level.getFluidState(p.below()).is(FluidTags.WATER)) {
					continue;
				}
				put(level, type, p, a -> {
					a.setKind(hen ? 1 : n % 2);
					set.accept(a);
					if (n >= old) {
						a.setAge(-48000);
					}
				});
				break;
			}
		}
	}

	// --- The warm lands ---

	/** A herd or a pride on the savanna. Of the old ones the first is a male, the others are females for the most part. */
	private static <T extends WildAnimal> void plains(ServerLevel level, EntityType<T> type, ServerPlayer player, RandomSource random, int old, int young, int near) {
		for (int i = 0; i < 4; i++) { // some need a lot of room
			BlockPos at = spot(level, player, random, near, 62, b -> b.is(BiomeTags.IS_SAVANNA));
			if (at == null || Towns.at(level, at) != null || !put(level, type, at, a -> a.setKind(type == WildAnimals.ELEPHANT && old > 1 ? 1 : 0))) {
				continue;
			}
			int far = type == WildAnimals.ELEPHANT ? 7 : 5;
			for (int k = 1; k < old + young; k++) {
				int n = k;
				for (int q = 0; q < 3; q++) {
					if (put(level, type, beside(level, at, random, far), a -> {
						a.setKind(type == WildAnimals.GIRAFFE ? random.nextInt(2) : 1);
						if (n >= old) {
							a.setKind(random.nextInt(2));
							a.setAge(-48000);
						}
					})) {
						break;
					}
				}
			}
			return;
		}
	}

	private static boolean isHot(Holder<Biome> b) {
		return b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_JUNGLE) || b.is(BiomeTags.IS_BADLANDS) || b.is(Biomes.DESERT) || b.is(Biomes.MANGROVE_SWAMP);
	}

	/** A flock in the shallows of a hot land. */
	private static void flamingos(ServerLevel level, ServerPlayer player, RandomSource random) {
		BlockPos at = shore(level, player, random, b -> isFresh(b) || isHot(b) || b.is(BiomeTags.IS_BEACH));
		if (at != null && (isHot(level.getBiome(at)) || isBy(level, at, WildSpawns::isHot))) {
			colony(level, WildAnimals.FLAMINGO, at, random, 5 + random.nextInt(5), 0, false);
		}
	}

	/** A peacock and his hens, in the jungle and below cherry trees. */
	private static void peafowl(ServerLevel level, ServerPlayer player, RandomSource random) {
		BlockPos at = spot(level, player, random, 20, 44, b -> b.is(BiomeTags.IS_JUNGLE) || b.is(Biomes.CHERRY_GROVE));
		if (at != null) {
			int many = 2 + random.nextInt(2);
			for (int i = 0; i < many; i++) {
				int n = i;
				put(level, WildAnimals.PEACOCK, i == 0 ? at : beside(level, at, random, 4), a -> a.setKind(n == 0 ? Peafowl.COCK : Peafowl.HEN));
			}
		}
	}

	/** Alone, or a cow with her calf. */
	private static void moose(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		boolean bull = random.nextInt(5) < 2, young = !bull && season != Season.WINTER && random.nextInt(2) == 0;
		for (int i = 0; i < 4; i++) { // it needs more room than others
			BlockPos at = spot(level, player, random, 32, 60, b -> b.is(BiomeTags.IS_TAIGA) || isSnowy(b) && isWood(b));
			if (at == null || Towns.at(level, at) != null || !put(level, WildAnimals.MOOSE, at, a -> a.setKind(bull ? Moose.BULL : Moose.COW))) {
				continue;
			}
			if (young) {
				put(level, WildAnimals.MOOSE, beside(level, at, random, 3), a -> {
					a.setKind(random.nextInt(2));
					a.setAge(-48000);
				});
			}
			return;
		}
	}

	/** Many of a kind close together. One in so many is young, or none if that is 0. */
	private static <T extends WildAnimal> void colony(ServerLevel level, EntityType<T> type, @Nullable BlockPos at, RandomSource random, int many, int young, boolean alike) {
		if (at == null || Towns.at(level, at) != null) {
			return;
		}
		int coat = coat(level, type, at);
		for (int i = 0; i < many; i++) {
			BlockPos p = at;
			for (int k = 0; k < 6 && i > 0; k++) {
				BlockPos q = at.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
				q = new BlockPos(q.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()), q.getZ());
				if (Math.abs(q.getY() - at.getY()) < 4 && isShore(level, q)) {
					p = q;
					break;
				}
			}
			boolean baby = i > 1 && young > 0 && random.nextInt(young) == 0;
			put(level, type, p, a -> {
				if (alike) {
					a.setCoat(coat);
				}
				if (baby) {
					a.setAge(-48000);
				}
			});
		}
	}

	/** Ground that nobody built: ice, snow, stone, sand and earth. */
	private static boolean isShore(ServerLevel level, BlockPos p) {
		BlockState on = level.getBlockState(p.below());
		return isGround(level, p) || level.getFluidState(p).isEmpty() && (on.is(BlockTags.ICE) || on.is(BlockTags.SAND) || on.is(BlockTags.BASE_STONE_OVERWORLD) || on.is(net.minecraft.world.level.block.Blocks.GRAVEL))
			&& level.getBlockState(p).getCollisionShape(level, p).isEmpty();
	}

	/** A place on such ground with water or ice close by. */
	private static @Nullable BlockPos shore(ServerLevel level, ServerPlayer player, RandomSource random, java.util.function.Predicate<Holder<Biome>> land) {
		for (int i = 0; i < 10; i++) {
			BlockPos p = column(level, player, random, 24, 52);
			if (p == null || !land.test(level.getBiome(p)) || !isShore(level, p) || Math.abs(p.getY() - player.getY()) > 40) {
				continue;
			}
			for (int k = 0; k < 16; k++) {
				BlockPos q = p.offset(random.nextInt(25) - 12, 0, random.nextInt(25) - 12);
				if (WildAnimal.isThere(level, q)) {
					int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()) - 1;
					q = new BlockPos(q.getX(), y, q.getZ());
					if (p.getY() - y < 12 && (level.getFluidState(q).is(FluidTags.WATER) || level.getBlockState(q).is(BlockTags.ICE))) {
						return p;
					}
				}
			}
		}
		return null;
	}

	private static void herd(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		BlockPos at = spot(level, player, random, 32, 60, b -> isWood(b) || isMeadow(b));
		if (at == null || Towns.at(level, at) != null) {
			return;
		}
		int many = 3 + random.nextInt(3), fawns = season == Season.SPRING || season == Season.SUMMER && random.nextBoolean() ? 1 + random.nextInt(2) : 0;
		for (int i = 0; i < many + fawns; i++) {
			int n = i;
			put(level, WildAnimals.DEER, i == 0 ? at : beside(level, at, random, 5), a -> {
				a.setKind(n == 0 || n == 1 && season == Season.FALL ? Deer.STAG : Deer.HIND);
				if (n >= many) {
					a.setKind(random.nextInt(2));
					a.setAge(-48000);
				}
			});
		}
	}

	private static void bears(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		BlockPos at = spot(level, player, random, 36, 60, b -> isWood(b) || b.is(BiomeTags.IS_RIVER) && isWood(level.getBiome(player.blockPosition())));
		if (at == null || Towns.at(level, at) != null || !put(level, WildAnimals.BEAR, at, a -> { })) {
			return;
		}
		if ((season == Season.SPRING || season == Season.SUMMER) && random.nextInt(3) == 0) {
			for (int i = 0; i <= random.nextInt(2); i++) {
				put(level, WildAnimals.BEAR, beside(level, at, random, 3), a -> a.setAge(-48000));
			}
		}
	}

	/** One that sleeps below an overhang or in the mouth of a cave. */
	private static void den(ServerLevel level, ServerPlayer player, RandomSource random) {
		for (int i = 0; i < 24; i++) {
			BlockPos up = column(level, player, random, 20, 56);
			if (up == null || !isWood(level.getBiome(up)) && !level.getBiome(up).is(ConventionalBiomeTags.IS_MOUNTAIN)) {
				continue;
			}
			BlockPos.MutableBlockPos p = up.mutable();
			for (int d = 0; d < 9; d++) {
				p.move(0, -1, 0);
				if (level.getBlockState(p).isAir() && Bear.isDen(level, p) && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p) > 0 && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p) == 0 && !Towns.inHouse(level, p)) {
					put(level, WildAnimals.BEAR, p.immutable(), a -> ((Bear) a).sleep());
					return;
				}
			}
		}
	}

	private static void birds(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		List<Songbird.Kind> kinds = Arrays.stream(Songbird.Kind.values()).filter(k -> k.stays(season)).toList();
		boolean village = Towns.at(level, player.blockPosition()) != null;
		Songbird.Kind kind = village && random.nextInt(3) == 0 ? Songbird.Kind.SPARROW : random.nextInt(5) == 0 && Songbird.Kind.SWALLOW.stays(season) ? Songbird.Kind.SWALLOW : kinds.get(random.nextInt(kinds.size()));
		boolean swallow = kind == Songbird.Kind.SWALLOW, open = swallow || kind == Songbird.Kind.GOLDFINCH || kind == Songbird.Kind.SPARROW;
		BlockPos at = spot(level, player, random, 18, 40, b -> isMeadow(b) || !open && isWood(b) || village && !swallow);
		if (at == null) {
			return;
		}
		int many = kind == Songbird.Kind.ROBIN ? 1 : kind == Songbird.Kind.BLACKBIRD || kind == Songbird.Kind.CARDINAL ? 2 : 2 + random.nextInt(kind == Songbird.Kind.SPARROW ? 4 : 2);
		for (int i = 0; i < many; i++) {
			int n = i;
			BlockPos p = beside(level, at, random, 4);
			put(level, WildAnimals.SONGBIRD, swallow && p != null ? p.above(6) : tree(level, p), a -> {
				a.setKind(kind.ordinal());
				if (many == 2) {
					a.setCoat(n); // a pair
				}
			});
		}
	}

	private static void gaggle(ServerLevel level, ServerPlayer player, RandomSource random, Season season) {
		for (int i = 0; i < 12; i++) {
			BlockPos at = column(level, player, random, 24, 52);
			if (at == null || !level.getFluidState(at.below()).is(FluidTags.WATER) || level.getBiome(at).is(BiomeTags.IS_OCEAN) || net.livingseasons.world.Climate.isFreezing(level, at)) {
				continue;
			}
			int many = 3 + random.nextInt(3), coat = coat(level, WildAnimals.WILD_GOOSE, at);
			for (int k = 0; k < many; k++) {
				BlockPos p = at.offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2);
				p = new BlockPos(p.getX(), WildAnimal.top(level, p.getX(), p.getZ()), p.getZ());
				boolean young = season == Season.SUMMER && k > 1 && random.nextInt(3) == 0;
				if (Math.abs(p.getY() - at.getY()) < 3) {
					put(level, WildAnimals.WILD_GOOSE, p, a -> {
						a.setCoat(coat);
						if (young) {
							a.setAge(-48000);
						}
					});
				}
			}
			return;
		}
	}

	/** Geese in the sky: to the south in fall, back to the north in spring. A flock crosses every few minutes. */
	public static boolean flock(ServerLevel level, ServerPlayer player, boolean now) {
		Season season = season();
		boolean south = season == Season.FALL;
		if (!now && (!SeasonClock.isActive() || !south && !(season == Season.SPRING && SeasonClock.seasonProgress() < 0.6f) || level.isDarkOutside() || level.isThundering() || level.getRandom().nextInt(24) != 0)) {
			return false;
		}
		if (!level.getEntitiesOfClass(WildGoose.class, player.getBoundingBox().inflate(150, 128, 150), WildGoose::isMigrating).isEmpty()) {
			return false;
		}
		RandomSource random = level.getRandom();
		Vec3 heading = new Vec3((random.nextFloat() - 0.5) * 0.3, 0, south ? 1 : -1).normalize(), beside = new Vec3(-heading.z, 0, heading.x);
		int far = Math.min(88, (level.getServer().getPlayerList().getSimulationDistance() - 1) * 16);
		Vec3 first = player.position().add(heading.scale(-far)).add(beside.scale(random.nextInt(29) - 14));
		int ground = level.getSeaLevel();
		for (int i = 0; i <= 8; i++) {
			BlockPos p = BlockPos.containing(first.add(heading.scale(i * far / 8.0)));
			if (WildAnimal.isThere(level, p)) {
				ground = Math.max(ground, WildAnimal.top(level, p.getX(), p.getZ()));
			}
		}
		double high = Math.max(ground + 20, player.getY() + 24) + random.nextInt(8);
		if (high > level.getMaxY() - 10 || !level.isPositionEntityTicking(BlockPos.containing(first))) {
			return false;
		}
		int many = 7 + random.nextInt(5), coat = coat(level, WildAnimals.WILD_GOOSE, player.blockPosition());
		for (int i = 0; i < many; i++) {
			int row = (i + 1) / 2, side = i % 2 == 0 ? 1 : -1;
			Vec3 place = heading.scale(-row * 1.7).add(beside.scale(side * row * 1.45)).add(0, random.nextFloat() * 0.5 - 0.25, 0);
			WildGoose goose = WildAnimals.WILD_GOOSE.create(level, EntitySpawnReason.EVENT);
			if (goose != null) {
				goose.setCoat(coat);
				goose.migrate(heading, place, high);
				goose.snapTo(first.x + place.x, high + place.y, first.z + place.z, goose.getYRot(), 0);
				level.addFreshEntity(goose);
			}
		}
		net.livingseasons.deeds.Deeds.near(level, player.blockPosition(), 48, "wild/flock");
		return true;
	}

	// --- Storks ---

	/** Finds a roof for storks in every village around a player that has none yet. */
	private static void roofs(ServerLevel level, ServerPlayer player) {
		for (Towns.Town town : Towns.all(level.getServer())) {
			if (town.dimension() != level.dimension() || !town.center().closerThan(player.blockPosition(), 110) || !level.isLoaded(town.center())) {
				continue;
			}
			BoundingBox land = Towns.land(level, town);
			if (land == null || !level.getEntitiesOfClass(StorkNest.class, AABB.of(land).inflate(16, 64, 16)).isEmpty()) {
				continue;
			}
			BlockPos roof = roof(level, town, land);
			if (roof != null) {
				nest(level, roof);
			}
		}
	}

	public static @Nullable StorkNest nest(ServerLevel level, BlockPos at) {
		StorkNest nest = WildAnimals.STORK_NEST.create(level, EntitySpawnReason.EVENT);
		if (nest != null) {
			nest.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
			level.addFreshEntity(nest);
		}
		return nest;
	}

	/** Whether the smoke of a hearth comes up here. */
	private static boolean isSmoky(ServerLevel level, BlockPos on) {
		return BlockPos.betweenClosedStream(on.offset(-1, -8, -1), on.offset(1, 1, 1)).anyMatch(p -> level.getBlockState(p).is(BlockTags.CAMPFIRES));
	}

	/** Room for a nest and two storks. */
	private static boolean isFree(ServerLevel level, BlockPos at) {
		return BlockPos.betweenClosedStream(at.offset(-1, 0, -1), at.offset(1, 2, 1)).allMatch(p -> level.getBlockState(p).getCollisionShape(level, p).isEmpty());
	}

	/** The best place high up on a house: a cold chimney, or else the ridge. */
	private static @Nullable BlockPos roof(ServerLevel level, Towns.Town town, BoundingBox land) {
		RandomSource random = level.getRandom();
		List<BoundingBox> houses = Towns.buildings(level, town);
		BlockPos best = null;
		double most = 0;
		for (int i = 0; i < 1200; i++) {
			BoundingBox b = houses.isEmpty() ? land : houses.get(random.nextInt(houses.size()));
			int x = b.minX() + random.nextInt(b.getXSpan()), z = b.minZ() + random.nextInt(b.getZSpan());
			if (!level.isLoaded(new BlockPos(x, 64, z))) {
				continue;
			}
			int y = WildAnimal.top(level, x, z);
			BlockPos on = new BlockPos(x, y - 1, z);
			BlockState state = level.getBlockState(on);
			var shape = state.getCollisionShape(level, on);
			if (state.is(BlockTags.LEAVES) || state.is(BlockTags.CAMPFIRES) || shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) != 1) {
				continue;
			}
			int lower = 0;
			for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				lower += WildAnimal.top(level, x + d.getStepX(), z + d.getStepZ()) < y ? 1 : 0;
			}
			double score = y - land.minY() + lower * 1.5 + random.nextFloat() - Math.max(0, y - town.center().getY() - 16) * 2;
			if (score > most && y > level.getHeight(Heightmap.Types.OCEAN_FLOOR, x + 6, z + 6) + 3 && Towns.inHouse(level, on) && !isSmoky(level, on) && isFree(level, on.above())) {
				most = score;
				best = on.above();
			}
		}
		return best;
	}

	/** How much better someone feels while storks nest near their home. */
	public static int cheer(ServerLevel level, Villager v) {
		if (!StorkNest.isTheirTime()) {
			return 0;
		}
		BlockPos home = v.getBrain().getMemory(MemoryModuleType.HOME).filter(at -> at.dimension() == level.dimension()).map(GlobalPos::pos).orElse(v.blockPosition());
		return level.getEntitiesOfClass(StorkNest.class, new AABB(home).inflate(48, 40, 48)).isEmpty() ? 0 : STORK_CHEER;
	}

	// --- Places ---

	/** The first free block at some place around a player, whatever is there. */
	private static @Nullable BlockPos column(ServerLevel level, ServerPlayer player, RandomSource random, int near, int far) {
		double a = random.nextDouble() * Mth.TWO_PI, r = near + random.nextDouble() * (far - near);
		int x = Mth.floor(player.getX() + Math.cos(a) * r), z = Mth.floor(player.getZ() + Math.sin(a) * r);
		if (!WildAnimal.isThere(level, new BlockPos(x, 0, z)) || !level.isPositionEntityTicking(new BlockPos(x, 0, z))) {
			return null;
		}
		BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		return level.getNearestPlayer(x, p.getY(), z, near - 2, false) == null ? p : null;
	}

	/** Natural ground in the right land. */
	private static @Nullable BlockPos spot(ServerLevel level, ServerPlayer player, RandomSource random, int near, int far, java.util.function.Predicate<Holder<Biome>> land) {
		for (int i = 0; i < 8; i++) {
			BlockPos p = column(level, player, random, near, far);
			if (p != null && isGround(level, p) && Math.abs(p.getY() - player.getY()) < 40 && land.test(level.getBiome(p))) {
				return p;
			}
		}
		return null;
	}

	private static boolean isGround(ServerLevel level, BlockPos p) {
		BlockState on = level.getBlockState(p.below());
		return level.getFluidState(p).isEmpty() && (on.is(BlockTags.ANIMALS_SPAWNABLE_ON) || on.is(BlockTags.DIRT) || on.is(BlockTags.SNOW)) && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
			&& !level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.POWDER_SNOW);
	}

	private static @Nullable BlockPos beside(ServerLevel level, BlockPos at, RandomSource random, int far) {
		for (int i = 0; i < 6; i++) {
			int x = at.getX() + random.nextInt(far * 2 + 1) - far, z = at.getZ() + random.nextInt(far * 2 + 1) - far;
			if (WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
				if (Math.abs(p.getY() - at.getY()) < 4 && isGround(level, p)) {
					return p;
				}
			}
		}
		return null;
	}

	/** Up on the leaves, if there are any. */
	private static @Nullable BlockPos tree(ServerLevel level, @Nullable BlockPos p) {
		return p == null ? null : new BlockPos(p.getX(), WildAnimal.top(level, p.getX(), p.getZ()), p.getZ());
	}

	/** One coat by chance for a whole flock. */
	private static int coat(ServerLevel level, EntityType<? extends WildAnimal> type, BlockPos at) {
		WildAnimal one = type.create(level, EntitySpawnReason.EVENT);
		if (one == null) {
			return 0;
		}
		one.setPos(Vec3.atBottomCenterOf(at));
		return one.anyCoat();
	}

	private static <T extends WildAnimal> boolean put(ServerLevel level, EntityType<T> type, @Nullable BlockPos at, Consumer<WildAnimal> set) {
		if (at == null) {
			return false;
		}
		T animal = type.create(level, EntitySpawnReason.NATURAL);
		if (animal == null) {
			return false;
		}
		animal.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		if (!level.noCollision(animal)) {
			animal.setPos(animal.position().add(0, 1, 0)); // a big one on a slope
			if (!level.noCollision(animal)) {
				return false;
			}
		}
		animal.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
		set.accept(animal);
		return level.addFreshEntity(animal);
	}
}
