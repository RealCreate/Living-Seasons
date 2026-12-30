package net.livingseasons.survival;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.ships.Ship;
import net.livingseasons.world.SnowColumn;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How the land itself fights back: wading through deep snow, thin cold air high up, and rough seas
 * in winter storms.
 */
public final class TerrainEffects {
	private TerrainEffects() {
	}

	/** Every 10 ticks per player. */
	public static void tick(ServerLevel level, ServerPlayer player) {
		if (!SeasonsConfig.INSTANCE.terrainEffects || !SeasonClock.isActive() || player.isCreative() || player.isSpectator()
			|| level.dimension() != Level.OVERWORLD) {
			return;
		}
		if ((player.tickCount + player.getId()) % 10 != 0) {
			return;
		}

		// Deep loose snow: hard going unless you have leather boots (snowshoes, more or less).
		if (!player.isPassenger() && player.onGround() && !player.getItemBySlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS)) {
			int depth = snowDepth(level, player.blockPosition());
			if (depth >= 4) {
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, depth >= 12 ? 1 : 0, true, false, false));
			}
		}

		// Thin air high on the mountains makes you hungry, much more so in winter.
		int above = player.getBlockY() - (level.getSeaLevel() + 90);
		if (above > 0 && !SeasonsConfig.INSTANCE.cozy()) {
			float winter = SeasonClock.season() == Season.WINTER ? 2f : 1f;
			player.causeFoodExhaustion(Math.min(0.25f, above * 0.0015f) * winter);
		}

		// Winter storms at sea throw boats around (the push itself happens on the client, which steers the boat).
		if (player.getVehicle() instanceof AbstractBoat boat && isRoughSea(level, boat) && level.isThundering()
			&& level.getRandom().nextInt(120) == 0) {
			boat.ejectPassengers(); // a big wave capsizes you
		}
		// Our own ships lose only the people, and only the small ones do. The animals and the load stay on board.
		if (player.getVehicle() instanceof Ship ship && ship.tier().capsizes() && isRoughSea(level, ship) && level.isThundering()
			&& level.getRandom().nextInt(120) == 0) {
			ship.riders().stream().filter(e -> e instanceof Player).toList().forEach(Entity::stopRiding);
		}
	}

	/** Fall and winter storms over the ocean. Shared with the client, which rocks the boat. */
	public static boolean isRoughSea(Level level, Entity boat) {
		Season season = SeasonClock.season();
		return SeasonsConfig.INSTANCE.terrainEffects && SeasonClock.isActive() && (season == Season.WINTER || season == Season.FALL)
			&& level.isRaining() && (boat instanceof Ship || boat.isInWater()) && level.getBiome(boat.blockPosition()).is(ConventionalBiomeTags.IS_OCEAN);
	}

	/** Snow layers you are standing in or on, looking at your block and the one below. */
	public static int snowDepth(ServerLevel level, BlockPos feet) {
		BlockState here = level.getBlockState(feet);
		if (here.is(Blocks.SNOW)) {
			return SnowColumn.at(level, feet.getX(), feet.getZ()).layers;
		}
		BlockState below = level.getBlockState(feet.below());
		if (below.is(Blocks.SNOW)) {
			return SnowColumn.at(level, feet.getX(), feet.getZ()).layers;
		}
		return 0;
	}

}
