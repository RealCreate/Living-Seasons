package net.livingseasons.client;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.net.SeasonSyncPayload;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/** Client state: the synced clock, when to rebuild chunk colors, and how thick the blizzard fog is. */
public final class ClientSeasons {
	private ClientSeasons() {
	}

	/** Colors change in this many steps per year; chunks are rebuilt only when the step changes. */
	private static final int COLOR_STEPS = 96;

	private static volatile int seaLevel = 63;
	private static int lastSignature = Integer.MIN_VALUE;
	private static float blizzard = 0f;
	private static float blizzardPrev = 0f;

	public static int seaLevel() {
		return seaLevel;
	}

	public static void onSync(SeasonSyncPayload payload) {
		SeasonsConfig.INSTANCE.daysPerSeason = Math.max(1, payload.daysPerSeason());
		SeasonClock.set(payload.yearTicks(), payload.windAngle(), payload.windStrength(), payload.stormy());
	}

	public static void onDisconnect() {
		SeasonClock.setActive(false);
		Climate.clearRivers(true);
		lastSignature = Integer.MIN_VALUE;
		blizzard = 0f;
		blizzardPrev = 0f;
	}

	private static int signature() {
		if (!SeasonClock.isActive()) {
			return -1;
		}
		SeasonsConfig cfg = SeasonsConfig.INSTANCE;
		int step = (int) (SeasonClock.phase() * COLOR_STEPS);
		return step * 4 + (cfg.seasonalColors ? 1 : 0) + (cfg.bareTreesInWinter ? 2 : 0);
	}

	public static void tick(Minecraft client) {
		SeasonClock.markClientThread();
		ClientLevel level = client.level;
		if (level == null) {
			return;
		}
		seaLevel = level.getSeaLevel();

		int sig = signature();
		if (sig != lastSignature) {
			if (lastSignature != Integer.MIN_VALUE) {
				rebuildAllChunks(client, level);
			}
			lastSignature = sig;
		}

		blizzardPrev = blizzard;
		float target = 0f;
		if (client.player != null && SeasonsConfig.INSTANCE.blizzardFog) {
			BlockPos eye = BlockPos.containing(client.player.getEyePosition());
			if (Climate.isBlizzardAt(level, eye)) {
				target = Math.min(1f, level.getRainLevel(1f) * level.getThunderLevel(1f) * 0.6f + SeasonClock.windStrength() * 0.6f);
			}
		}
		blizzard += (target - blizzard) * 0.03f;
	}

	public static float blizzard(float partialTick) {
		return blizzardPrev + (blizzard - blizzardPrev) * partialTick;
	}

	/** Re-mesh all loaded chunks in the background so new leaf/grass colors and bare trees show up. */
	private static void rebuildAllChunks(Minecraft client, ClientLevel level) {
		if (client.player == null) {
			return;
		}
		int rd = client.options.getEffectiveRenderDistance() + 1;
		int cx = SectionPos.blockToSectionCoord(client.player.getBlockX());
		int cz = SectionPos.blockToSectionCoord(client.player.getBlockZ());
		level.setSectionRangeDirty(cx - rd, level.getMinSectionY(), cz - rd, cx + rd, level.getMaxSectionY(), cz + rd);
	}
}
