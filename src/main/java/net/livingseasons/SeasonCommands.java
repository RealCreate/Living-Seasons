package net.livingseasons;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.SeasonServer;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;


/**
 * /season                          what season and day it is, and the wind
 * /season set (spring|summer|fall|winter) [day]
 * /season wind (degrees) (0-1)
 */
public final class SeasonCommands {
	private SeasonCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> setNode = Commands.literal("set")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
		for (Season season : Season.values()) {
			setNode.then(Commands.literal(season.id())
				.executes(c -> set(c, season, 1))
				.then(Commands.argument("day", IntegerArgument.integer(1))
					.executes(c -> set(c, season, IntegerArgument.getInteger(c, "day")))));
		}
		dispatcher.register(Commands.literal("season")
			.executes(SeasonCommands::info)
			.then(setNode)
			.then(Commands.literal("stats")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.argument("radius", IntegerArgument.integer(1, 128))
					.executes(c -> stats(c, IntegerArgument.getInteger(c, "radius")))))
			.then(Commands.literal("wind")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.argument("degrees", FloatArgument.floatArg(0f, 360f))
					.then(Commands.argument("strength", FloatArgument.floatArg(0f, 1f))
						.executes(SeasonCommands::wind)))));
	}

	private static String compass(float radians) {
		// Wind angle is the direction the wind blows toward; report where it comes from like a weather forecast.
		float from = (radians * Mth.RAD_TO_DEG + 180f) % 360f;
		if (from < 0) {
			from += 360f;
		}
		// Minecraft: +X east, +Z south.
		String[] names = {"east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast"};
		return names[Math.round(from / 45f) % 8];
	}

	private static int info(CommandContext<CommandSourceStack> c) {
		Season s = SeasonClock.season();
		int days = net.livingseasons.config.SeasonsConfig.INSTANCE.daysPerSeason;
		float wind = SeasonClock.windStrength();
		String windText = wind < 0.2f ? "calm" : wind < 0.45f ? "a breeze" : wind < 0.7f ? "windy" : "a gale";
		c.getSource().sendSuccess(() -> Component.literal(s.displayName() + ", day " + SeasonClock.dayOfSeason() + " of " + days
			+ ". Wind: " + windText + " from the " + compass(SeasonClock.windAngle()) + "."), false);
		if (c.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer player
			&& !net.livingseasons.config.SeasonsConfig.INSTANCE.cozy()) {
			float body = net.livingseasons.survival.BodyTemperature.body(player);
			float feel = net.livingseasons.survival.BodyTemperature.feelsLike(player.level(), player);
			c.getSource().sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
				"You feel %s (%+.0f). It feels like %+.0f here.", net.livingseasons.survival.BodyTemperature.describe(body),
				body * 100f, feel * 100f)), false);
		}
		return 1;
	}

	private static int set(CommandContext<CommandSourceStack> c, Season s, int day) {
		int days = net.livingseasons.config.SeasonsConfig.INSTANCE.daysPerSeason;
		int d = Math.min(day, days);
		long seasonLen = SeasonClock.yearLength() / 4L;
		long ticks = s.ordinal() * seasonLen + (d - 1) * SeasonClock.TICKS_PER_DAY + 1;
		SeasonServer.setYearTicks(c.getSource().getServer(), ticks);
		c.getSource().sendSuccess(() -> Component.literal("It is now " + s.displayName() + ", day " + d + "."), true);
		return 1;
	}

	/** Count what the seasons did around you: snow depth, ice, leaf piles, burned ground. For testing and curiosity. */
	private static int stats(CommandContext<CommandSourceStack> c, int radius) {
		net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
		net.minecraft.core.BlockPos center = net.minecraft.core.BlockPos.containing(c.getSource().getPosition());
		int[] snowByDepth = new int[4];
		int snowColumns = 0, maxSnow = 0, thinIce = 0, ice = 0, leafPiles = 0, scorched = 0, water = 0, columns = 0;
		for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
			for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
				if (!level.hasChunkAt(new net.minecraft.core.BlockPos(x, 0, z))) {
					continue;
				}
				columns++;
				net.livingseasons.world.SnowColumn col = net.livingseasons.world.SnowColumn.at(level, x, z);
				if (col.layers > 0) {
					snowColumns++;
					maxSnow = Math.max(maxSnow, col.layers);
					snowByDepth[Math.min(3, (col.layers - 1) / 4)]++;
				}
				net.minecraft.world.level.block.state.BlockState below = level.getBlockState(col.ground());
				net.minecraft.world.level.block.state.BlockState at = level.getBlockState(col.base);
				if (below.is(net.livingseasons.block.ModBlocks.THIN_ICE)) thinIce++;
				if (below.is(net.minecraft.world.level.block.Blocks.ICE)) ice++;
				if (below.is(net.minecraft.world.level.block.Blocks.WATER)) water++;
				if (below.is(net.livingseasons.block.ModBlocks.SCORCHED_EARTH)) scorched++;
				int g = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (level.getBlockState(new net.minecraft.core.BlockPos(x, g, z)).is(net.livingseasons.block.ModBlocks.LEAF_PILE) || at.is(net.livingseasons.block.ModBlocks.LEAF_PILE)) leafPiles++;
			}
		}
		net.livingseasons.world.SnowColumn here = net.livingseasons.world.SnowColumn.at(level, center.getX(), center.getZ());
		String centerInfo = " | center: snow " + here.layers + " on " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(here.ground()).getBlock())
			+ " at y=" + here.ground().getY();
		final String msg = centerInfo + " | " + String.format("%d columns: snow on %d (1-4 layers: %d, 5-8: %d, 9-12: %d, 13+: %d, deepest %d), water %d, thin ice %d, ice %d, leaf piles %d, scorched %d. Temp here %.2f",
			columns, snowColumns, snowByDepth[0], snowByDepth[1], snowByDepth[2], snowByDepth[3], maxSnow, water, thinIce, ice, leafPiles, scorched,
			net.livingseasons.world.Climate.temperature(level, center));
		c.getSource().sendSuccess(() -> Component.literal(msg), false);
		return snowColumns;
	}

	private static int wind(CommandContext<CommandSourceStack> c) {
		float deg = FloatArgument.getFloat(c, "degrees");
		float strength = FloatArgument.getFloat(c, "strength");
		SeasonServer.setWind(c.getSource().getServer(), deg * Mth.DEG_TO_RAD, strength);
		c.getSource().sendSuccess(() -> Component.literal("Wind set."), true);
		return 1;
	}
}
