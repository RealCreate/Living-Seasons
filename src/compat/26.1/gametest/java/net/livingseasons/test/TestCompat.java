package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;

import java.util.function.Predicate;

/** Test helpers whose Fabric API differs between Minecraft versions. */
public final class TestCompat {
	private TestCompat() {
	}

	/** How visible a player is to a mob, 1 being fully. */
	static double visibility(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.entity.LivingEntity looker) {
		return player.getVisibilityPercent(looker);
	}

	/** Takes the pop-ups in the corner off the screen, so that they do not cover a screenshot. */
	public static void clearToasts(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.getToastManager().clear());
	}

	public static void waitFor(ClientGameTestContext context, TestServerContext server, Predicate<MinecraftServer> condition, int maxTicks) {
		// This Fabric API has no server-side wait yet: check once a second.
		for (int waited = 0; waited < maxTicks; waited += 20) {
			if (server.computeOnServer(condition::test)) {
				return;
			}
			context.waitTicks(20);
		}
		throw new AssertionError("Timed out after " + maxTicks + " ticks");
	}

	public static void waitForChunksRender(TestSingleplayerContext sp) {
		sp.getClientLevel().waitForChunksRender();
	}

	/** Looks up biomes straight from the world generator, by quart position (block / 4). */
	interface Biomes {
		net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> at(int quartX, int quartY, int quartZ);
	}

	static Biomes biomes(net.minecraft.server.level.ServerLevel level) {
		var gen = level.getChunkSource().getGenerator();
		var sampler = level.getChunkSource().randomState().sampler();
		return (x, y, z) -> gen.getBiomeSource().getNoiseBiome(x, y, z, sampler);
	}
}
