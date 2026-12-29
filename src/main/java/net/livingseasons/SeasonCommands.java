package net.livingseasons;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.livingseasons.compat.Compat;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.SeasonServer;
import net.livingseasons.worldgen.rivers.RiverCaves;
import net.livingseasons.worldgen.rivers.RiverNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;


/**
 * /season                          what season and day it is, and the wind
 * /season set (spring|summer|fall|winter) [day]
 * /season wind (degrees) (0-1)
 * /season rivercave                where the nearest river runs through a mountain
 */
public final class SeasonCommands {
	private SeasonCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> setNode = Commands.literal("set")
			.requires(Compat.operators());
		for (Season season : Season.values()) {
			setNode.then(Commands.literal(season.id())
				.executes(c -> set(c, season, 1))
				.then(Commands.argument("day", Compat.integer(1, Integer.MAX_VALUE))
					.executes(c -> set(c, season, Compat.getInteger(c, "day")))));
		}
		dispatcher.register(Commands.literal("season")
			.executes(SeasonCommands::info)
			.then(setNode)
			.then(Commands.literal("stats")
				.requires(Compat.operators())
				.then(Commands.argument("radius", Compat.integer(1, 128))
					.executes(c -> stats(c, Compat.getInteger(c, "radius")))))
			.then(Commands.literal("rivercave")
				.requires(Compat.operators())
				.executes(SeasonCommands::riverCave))
			.then(Commands.literal("wind")
				.requires(Compat.operators())
				.then(Commands.argument("degrees", Compat.floatArg(0f, 360f))
					.then(Commands.argument("strength", Compat.floatArg(0f, 1f))
						.executes(SeasonCommands::wind)))));
	}

	private static int riverCave(CommandContext<CommandSourceStack> c) {
		ServerLevel level = c.getSource().getLevel();
		BlockPos here = BlockPos.containing(c.getSource().getPosition());
		RiverCaves caves = level.dimension() == Level.OVERWORLD ? RiverCaves.of(level.getChunkSource().getGenerator(), level.getChunkSource().randomState()) : null;
		if (caves == null) {
			c.getSource().sendFailure(Component.literal("No river runs through a mountain here. They come with worlds made in 1.74.0 or later."));
			return 0;
		}
		RiverNetwork.Tunnel tunnel = caves.nearest(here, 6000);
		if (tunnel == null) {
			c.getSource().sendFailure(Component.literal("No river runs through a mountain within 6,000 blocks."));
			return 0;
		}
		boolean first = Math.hypot(tunnel.x0() - here.getX(), tunnel.z0() - here.getZ()) <= Math.hypot(tunnel.x1() - here.getX(), tunnel.z1() - here.getZ());
		int x = first ? tunnel.x0() : tunnel.x1(), z = first ? tunnel.z0() : tunnel.z1();
		String place = x + " ~ " + z;
		Component link = Component.literal("[" + place + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
			.withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + x + " " + (level.getSeaLevel() + 1) + " " + z)));
		c.getSource().sendSuccess(() -> Component.literal("The nearest river through a mountain begins at ").append(link)
			.append(" (" + (int) tunnel.away(here.getX(), here.getZ()) + " blocks away) and is " + tunnel.length() + " blocks long."), false);
		return 1;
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
		float deg = Compat.getFloat(c, "degrees");
		float strength = Compat.getFloat(c, "strength");
		SeasonServer.setWind(c.getSource().getServer(), deg * Mth.DEG_TO_RAD, strength);
		c.getSource().sendSuccess(() -> Component.literal("Wind set."), true);
		return 1;
	}
}
