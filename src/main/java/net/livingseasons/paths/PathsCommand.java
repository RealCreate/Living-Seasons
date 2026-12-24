package net.livingseasons.paths;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.livingseasons.compat.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /paths                                  your level and title on every path
 * /paths main (path)                      choose your main path
 * /paths gifts (path)                     take the gifts that wait there
 * /paths collect (path) (1 to 3)          take the reward of a finished quest
 * /paths swap (path) (1 to 3)             another quest instead, once a day
 * /paths set (player) (path) (level)      set a level (operators)
 */
final class PathsCommand {
	private static final int MOST = 1000;

	private PathsCommand() {
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("paths").executes(c -> show(c.getSource()));
		LiteralArgumentBuilder<CommandSourceStack> main = Commands.literal("main");
		LiteralArgumentBuilder<CommandSourceStack> gifts = Commands.literal("gifts");
		LiteralArgumentBuilder<CommandSourceStack> collect = Commands.literal("collect");
		LiteralArgumentBuilder<CommandSourceStack> swap = Commands.literal("swap");
		var player = Commands.argument("player", EntityArgument.player());
		for (Path path : Path.values()) {
			main.then(Commands.literal(path.id).executes(c -> {
				ServerPlayer p = player(c.getSource());
				if (p == null) {
					return 0;
				}
				Paths.choose(p, path);
				return 1;
			}));
			gifts.then(Commands.literal(path.id).executes(c -> {
				ServerPlayer p = player(c.getSource());
				if (p == null) {
					return 0;
				}
				int n = Paths.takeGifts(p, path);
				if (n == 0) {
					c.getSource().sendFailure(Component.literal("No gift waits on the " + path.displayName + " path."));
				}
				return n;
			}));
			collect.then(Commands.literal(path.id).then(Commands.argument("quest", Compat.integer(1, PathGoals.COUNT)).executes(c -> {
				ServerPlayer p = player(c.getSource());
				if (p == null) {
					return 0;
				}
				if (PathQuests.collect(p, path, Compat.getInteger(c, "quest") - 1)) {
					return 1;
				}
				c.getSource().sendFailure(Component.literal("That quest is not done yet."));
				return 0;
			})));
			swap.then(Commands.literal(path.id).then(Commands.argument("quest", Compat.integer(1, PathGoals.COUNT)).executes(c -> {
				ServerPlayer p = player(c.getSource());
				if (p == null) {
					return 0;
				}
				if (PathQuests.swap(p, path, Compat.getInteger(c, "quest") - 1)) {
					return 1;
				}
				c.getSource().sendFailure(Component.literal("You can swap one unfinished quest a day on each path."));
				return 0;
			})));
			player.then(Commands.literal(path.id).then(Commands.argument("level", Compat.integer(1, MOST)).executes(c -> {
				ServerPlayer p = EntityArgument.getPlayer(c, "player");
				int level = Compat.getInteger(c, "level");
				Paths.set(p, path, level);
				c.getSource().sendSuccess(() -> Component.empty().append(p.getDisplayName()).append(Component.literal(" is now at " + path.displayName + " path level " + level + ".")), true);
				return level;
			})));
		}
		root.then(main).then(gifts).then(collect).then(swap);
		root.then(Commands.literal("set").requires(Compat.operators()).then(player));
		dispatcher.register(root);
	}

	/** Whoever asks, or null, with a word about it, if paths are switched off. */
	private static ServerPlayer player(CommandSourceStack source) throws CommandSyntaxException {
		if (!Paths.on()) {
			source.sendFailure(Component.literal("Paths are switched off here."));
			return null;
		}
		return source.getPlayerOrException();
	}

	private static int show(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = player(source);
		if (player == null) {
			return 0;
		}
		PathData data = Paths.data(player);
		for (Path path : Path.values()) {
			int level = data.level(path);
			boolean main = data.mainPath() == path;
			source.sendSuccess(() -> Component.literal(path.displayName + " " + level).withStyle(main ? ChatFormatting.GOLD : ChatFormatting.YELLOW)
				.append(Component.literal("  " + path.title(level) + (main ? ", your main path" : "")).withStyle(ChatFormatting.GRAY)), false);
		}
		return 1;
	}
}
