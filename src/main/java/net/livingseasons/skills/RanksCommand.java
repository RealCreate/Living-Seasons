package net.livingseasons.skills;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * /ranks                               your rank, mission progress and perks on every track
 * /ranks (player)                      someone else's (operators)
 * /ranks set (player) (track) (0-4)    set a rank, for testing (operators)
 */
public final class RanksCommand {
	private RanksCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
		for (Track track : Track.values()) {
			set.then(Commands.argument("player", EntityArgument.player())
				.then(Commands.literal(track.id)
					.then(Commands.argument("rank", IntegerArgument.integer(0, Track.MAX_RANK))
						.executes(c -> {
							ServerPlayer target = EntityArgument.getPlayer(c, "player");
							int rank = IntegerArgument.getInteger(c, "rank");
							int progress = 0;
							while (track.rankFor(progress) < rank) {
								progress = track.nextGoal(progress);
							}
							Skills.setProgress(target, track, progress);
							c.getSource().sendSuccess(() -> Component.literal(target.getName().getString() + "'s " + track.displayName
								+ " rank is now " + Track.RANK_NAMES[rank] + "."), true);
							return 1;
						}))));
		}
		dispatcher.register(Commands.literal("ranks")
			.executes(c -> show(c.getSource(), c.getSource().getPlayerOrException()))
			.then(set)
			.then(Commands.argument("player", EntityArgument.player())
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.executes(c -> show(c.getSource(), EntityArgument.getPlayer(c, "player")))));
	}

	private static int show(CommandSourceStack source, ServerPlayer player) throws CommandSyntaxException {
		if (!SkillsConfig.INSTANCE.ranks) {
			source.sendFailure(Component.literal("Ranks are turned off in config/livingseasons-skills.json."));
			return 0;
		}
		Ranks ranks = Skills.ranks(player);
		MutableComponent text = Component.literal("Ranks of " + player.getName().getString()).withStyle(ChatFormatting.GOLD);
		for (Track track : Track.values()) {
			int progress = ranks.progress(track);
			int rank = track.rankFor(progress);
			int next = track.nextGoal(progress);
			text.append(Component.literal("\n" + track.displayName + ": ").withStyle(ChatFormatting.WHITE))
				.append(Component.literal(Track.RANK_NAMES[rank]).withStyle(rank == Track.MAX_RANK ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.YELLOW))
				.append(Component.literal(next < 0 ? " (max)" : " (" + progress + "/" + next + " " + track.mission + ")").withStyle(ChatFormatting.GRAY));
			if (rank > 0) {
				text.append(Component.literal("\n   " + Skills.perkText(track, rank)).withStyle(ChatFormatting.DARK_GRAY));
			}
		}
		source.sendSuccess(() -> text, false);
		return 1;
	}
}
