package net.livingseasons.client.wild;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.wild.Songbird;
import net.livingseasons.wild.WildSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/**
 * Birds that one hears and does not see: they sing from the leaves around the player, most of all on spring mornings, little in fall
 * and winter, and hardly in the rain. At night an owl calls now and then. The more leaves there are, the more birds.
 */
public final class Birdsong {
	private static final int NEAR = 7, FAR = 26, HIGH = 28, TRIES = 14;
	/** Ticks until one may sing again. */
	private static int wait = 60;

	private Birdsong() {
	}

	static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null || mc.player == null || mc.isPaused() || --wait > 0) {
			return;
		}
		wait = 12;
		if (!SeasonsConfig.INSTANCE.birdsong || level.dimension() != Level.OVERWORLD) {
			return;
		}
		if (level.getBrightness(LightLayer.SKY, BlockPos.containing(mc.player.getEyePosition())) == 0) {
			return; // deep in a cave
		}
		RandomSource random = level.getRandom();
		long time = Math.floorMod(level.getOverworldClockTime(), 24000L);
		float much = liveliness(time) * (level.isThundering() ? 0 : level.isRaining() ? 0.15f : 1);
		if (random.nextFloat() >= much) {
			return;
		}
		BlockPos at = tree(level, BlockPos.containing(mc.player.getEyePosition()), random);
		SoundEvent song = at == null ? null : song(random, time);
		if (song != null) {
			mc.getSoundManager().play(new SimpleSoundInstance(song, SoundSource.AMBIENT, 0.55f + random.nextFloat() * 0.3f, 0.94f + random.nextFloat() * 0.12f, random, at));
			wait = 16 + random.nextInt(30);
		}
	}

	private static Season season() {
		return SeasonClock.isActive() ? SeasonClock.season() : Season.SUMMER;
	}

	/** How likely one sings in a moment, from 0 to 1. */
	private static float liveliness(long time) {
		float year = switch (season()) {
			case SPRING -> 1;
			case SUMMER -> 0.6f;
			case FALL -> 0.25f;
			case WINTER -> 0.14f;
		};
		// Before sunrise and in the first hours all sing at once.
		float day = time > 22800 || time < 2500 ? 1 : time < 5000 ? 0.6f : time < 10000 ? 0.35f : time < 12800 ? 0.6f : time < 13400 ? 0.15f : -1;
		return day < 0 ? 0.02f : year * day * 0.75f;
	}

	/** Leaves at a random place around someone. There have to be some in most directions for a real choir. */
	private static @Nullable BlockPos tree(ClientLevel level, BlockPos around, RandomSource random) {
		for (int i = 0; i < TRIES; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, far = NEAR + random.nextDouble() * (FAR - NEAR);
			int x = around.getX() + (int) (Math.cos(a) * far), z = around.getZ() + (int) (Math.sin(a) * far);
			BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
			if (level.hasChunkAt(p) && Math.abs(p.getY() - around.getY()) < HIGH && level.getBlockState(p).is(BlockTags.LEAVES)) {
				return p;
			}
		}
		return null;
	}

	private static @Nullable SoundEvent song(RandomSource random, long time) {
		if (time > 13400 && time < 22800) {
			return random.nextInt(4) == 0 ? WildSounds.OWL_SCREECH : WildSounds.OWL_CALL;
		}
		Season season = season();
		for (int i = 0; i < 12; i++) {
			Songbird.Kind kind = Songbird.Kind.values()[random.nextInt(Songbird.Kind.values().length)];
			if (kind.isInTrees() && kind.sings(season)) {
				return kind.song;
			}
		}
		return null;
	}
}
