package net.livingseasons.dragon;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.livingseasons.wild.WildSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Where the wild dragons come from. They count for none of the game's limits: near a player there is never more than one, sometimes with a young one. */
public final class DrakeSpawns {
	/** How often it is tried for every player, in ticks, and how often that comes to something. */
	private static final int EVERY = 400, CHANCE = 10;
	private static final int AROUND = 160;

	private DrakeSpawns() {
	}

	static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || !SeasonsConfig.INSTANCE.wildDragons || !level.getGameRules().get(GameRules.SPAWN_MOBS)) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && (level.getGameTime() + player.getId() * 13L) % EVERY == 0 && level.getRandom().nextInt(CHANCE) == 0) {
				someone(level, player);
			}
		}
	}

	/** One of those that live in the land around this player, if none is there yet. */
	public static @Nullable Drake someone(ServerLevel level, ServerPlayer player) {
		if (!level.getEntitiesOfClass(Drake.class, player.getBoundingBox().inflate(AROUND, 200, AROUND), Drake::isFree).isEmpty()) {
			return null;
		}
		RandomSource random = level.getRandom();
		for (Species species : shuffled(random)) {
			BlockPos at = spot(level, player, random, species);
			if (at == null || net.livingseasons.villagers.Towns.at(level, at) != null || species.temper == Species.Temper.PROUD && Danger.on() && Danger.level(level, at) < 2) {
				continue;
			}
			Drake drake = put(level, species, at, Dragon.GROWN);
			if (drake != null && random.nextInt(4) == 0) {
				Drake young = put(level, species, at.offset(random.nextInt(7) - 3, 0, random.nextInt(7) - 3), 0.3f);
				if (young != null) {
					young.setCoat(drake.coat());
				}
			}
			return drake;
		}
		return null;
	}

	/** Firm ground of any sort in its land, also bare rock and sand. */
	private static @Nullable BlockPos spot(ServerLevel level, ServerPlayer player, RandomSource random, Species species) {
		for (int i = 0; i < 8; i++) {
			BlockPos p = WildSpawns.column(level, player, random, 40, 72);
			if (p != null && Math.abs(p.getY() - player.getY()) < 48 && level.getFluidState(p).isEmpty() && level.getBiome(p).is(species.home)) {
				BlockState on = level.getBlockState(p.below());
				if (on.isFaceSturdy(level, p.below(), Direction.UP) && !on.is(BlockTags.LEAVES) && !on.is(BlockTags.LOGS) && !on.is(Blocks.POWDER_SNOW)) {
					return p;
				}
			}
		}
		return null;
	}

	private static List<Species> shuffled(RandomSource random) {
		List<Species> all = new ArrayList<>(List.of(Species.values()));
		for (int i = all.size() - 1; i > 0; i--) {
			all.set(i, all.set(random.nextInt(i + 1), all.get(i)));
		}
		return all;
	}

	private static @Nullable Drake put(ServerLevel level, Species species, BlockPos at, float growth) {
		Drake drake = species.type().create(level, EntitySpawnReason.NATURAL);
		if (drake == null) {
			return null;
		}
		drake.anyCoat();
		drake.setGrowth(growth);
		drake.setHealth(drake.getMaxHealth());
		float yaw = level.getRandom().nextFloat() * 360;
		drake.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
		drake.setYHeadRot(yaw);
		drake.setYBodyRot(yaw);
		if (!level.noCollision(drake)) {
			return null;
		}
		return level.addFreshEntity(drake) ? drake : null;
	}
}
