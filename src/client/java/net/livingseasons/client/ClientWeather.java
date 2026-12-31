package net.livingseasons.client;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.ships.Ship;
import net.livingseasons.survival.TerrainEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.biome.Biome;

/**
 * Local weather the player sees: desert sandstorms in the windy dry months, morning mist in spring
 * and fall, autumn fog over swamps, and boats rocking on stormy winter seas.
 */
public final class ClientWeather {
	private ClientWeather() {
	}

	private static float sand;
	private static float sandPrev;
	private static float mist;
	private static float mistPrev;

	public static void reset() {
		sand = sandPrev = mist = mistPrev = 0f;
	}

	public static float sandstorm(float partialTick) {
		return Mth.lerp(partialTick, sandPrev, sand);
	}

	public static float mist(float partialTick) {
		return Mth.lerp(partialTick, mistPrev, mist);
	}

	public static void tick(Minecraft client) {
		ClientLevel level = client.level;
		Player player = client.player;
		sandPrev = sand;
		mistPrev = mist;
		if (level == null || player == null || !SeasonClock.isActive() || !SeasonsConfig.INSTANCE.biomeEvents) {
			sand += (0f - sand) * 0.05f;
			mist += (0f - mist) * 0.05f;
			return;
		}
		BlockPos eye = BlockPos.containing(player.getEyePosition());
		Holder<Biome> biome = level.getBiome(eye);
		Season season = SeasonClock.season();
		boolean outside = level.canSeeSky(eye);
		float wind = SeasonClock.windStrength();
		long time = Math.floorMod(level.getOverworldClockTime(), 24000L);

		// Sandstorms: windy, dry desert and badlands days in summer and fall.
		float sandTarget = 0f;
		if (outside && !level.isRaining() && (season == Season.SUMMER || season == Season.FALL)
			&& (biome.is(ConventionalBiomeTags.IS_DESERT) || biome.is(ConventionalBiomeTags.IS_BADLANDS))) {
			sandTarget = Math.clamp((wind - 0.5f) / 0.3f, 0f, 1f);
		}
		sand += (sandTarget - sand) * 0.02f;

		// Morning mist in spring and fall over low ground and water; swamps stay foggy in the fall.
		float mistTarget = 0f;
		if (!level.isRaining() && (season == Season.SPRING || season == Season.FALL)) {
			boolean morning = time >= 23000L || time < 2500L;
			boolean low = eye.getY() < level.getSeaLevel() + 14 || biome.is(ConventionalBiomeTags.IS_RIVER) || biome.is(ConventionalBiomeTags.IS_SWAMP);
			if (morning && low) {
				float fade = time >= 23000L ? (time - 23000L) / 1000f : 1f - Math.max(0f, (time - 1500L) / 1000f);
				mistTarget = Math.clamp(fade, 0f, 1f) * (wind < 0.5f ? 1f : 0.4f);
			}
			if (season == Season.FALL && biome.is(ConventionalBiomeTags.IS_SWAMP)) {
				mistTarget = Math.max(mistTarget, 0.55f);
			}
		}
		mist += (mistTarget - mist) * 0.02f;

		if (sand > 0.05f) {
			sandParticles(level, player, level.getRandom(), wind);
		}

		// Rough seas rock the boat. The client steers the boat, so the push happens here.
		if (player.getVehicle() instanceof AbstractBoat boat && boat.getControllingPassenger() == player && TerrainEffects.isRoughSea(level, boat)) {
			float strength = level.isThundering() ? 0.025f : 0.01f;
			float swell = Mth.sin((level.getGameTime() % 120) / 120f * Mth.TWO_PI);
			boat.push(SeasonClock.windX() * strength, swell > 0.9f ? 0.06 : 0.0, SeasonClock.windZ() * strength);
			boat.setYRot(boat.getYRot() + swell * (level.isThundering() ? 1.6f : 0.6f));
		}
		if (player.getVehicle() instanceof Ship ship && ship.getControllingPassenger() == player && TerrainEffects.isRoughSea(level, ship)) {
			float strength = level.isThundering() ? 0.08f : 0.035f;
			float swell = Mth.sin((level.getGameTime() % 120) / 120f * Mth.TWO_PI);
			ship.shove(SeasonClock.windX() * strength, SeasonClock.windZ() * strength, swell * (level.isThundering() ? 1.6f : 0.6f));
		}
	}

	private static final DustParticleOptions SAND = new DustParticleOptions(0xD8B57A, 1.6f);

	private static void sandParticles(ClientLevel level, Player player, RandomSource random, float wind) {
		int count = (int) (sand * 24f);
		double vx = SeasonClock.windX() * wind * 0.6;
		double vz = SeasonClock.windZ() * wind * 0.6;
		for (int i = 0; i < count; i++) {
			double x = player.getX() + (random.nextDouble() - 0.5) * 24;
			double y = player.getY() + random.nextDouble() * 5 - 1;
			double z = player.getZ() + (random.nextDouble() - 0.5) * 24;
			level.addParticle(SAND, x, y, z, vx, 0.0, vz);
		}
	}
}
