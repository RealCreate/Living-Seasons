package net.livingseasons.skills;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.livingseasons.compat.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * /skills                                   your levels, titles, trials and perks
 * /skills perk (skill) (perk)               choose a perk once you are Journeyman or Master
 * /skills prestige (skill)                 start again from level 100, for points
 * /skills upgrade (skill) (upgrade)         spend points on the next rank of an upgrade
 * /skills call                              whistle for your last mount
 * /skills (player)                          someone else's (operators)
 * /skills set (player) (skill) (level)      set a level, passing the trials below it (operators)
 * /skills trial (player) (skill)            pass the current trial (operators)
 */
public final class SkillsCommand {
	private SkillsCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("skills")
			.executes(c -> show(c.getSource(), c.getSource().getPlayerOrException()));

		LiteralArgumentBuilder<CommandSourceStack> perk = Commands.literal("perk");
		for (Skill skill : Skill.values()) {
			LiteralArgumentBuilder<CommandSourceStack> skillNode = Commands.literal(skill.id);
			for (Perk p : skill.perks) {
				skillNode.then(Commands.literal(p.id).executes(c -> choosePerk(c.getSource(), skill, p)));
			}
			perk.then(skillNode);
		}
		root.then(perk);
		root.then(Commands.literal("call").executes(c -> Riding.call(c.getSource().getPlayerOrException()) ? 1 : 0));

		LiteralArgumentBuilder<CommandSourceStack> prestige = Commands.literal("prestige");
		LiteralArgumentBuilder<CommandSourceStack> upgrade = Commands.literal("upgrade");
		for (Skill skill : Skill.values()) {
			prestige.then(Commands.literal(skill.id).executes(c -> prestige(c.getSource(), skill)));
			LiteralArgumentBuilder<CommandSourceStack> skillNode = Commands.literal(skill.id);
			for (Upgrade u : Upgrade.of(skill)) {
				skillNode.then(Commands.literal(u.id()).executes(c -> upgrade(c.getSource(), u)));
			}
			upgrade.then(skillNode);
		}
		root.then(prestige);
		root.then(upgrade);

		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set").requires(Compat.operators());
		LiteralArgumentBuilder<CommandSourceStack> trial = Commands.literal("trial").requires(Compat.operators());
		var setPlayer = Commands.argument("player", EntityArgument.player());
		var trialPlayer = Commands.argument("player", EntityArgument.player());
		for (Skill skill : Skill.values()) {
			setPlayer.then(Commands.literal(skill.id)
				.then(Commands.argument("level", Compat.integer(1, Skill.MAX_LEVEL))
					.executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "player"), skill, Compat.getInteger(c, "level"), -1))
					.then(Commands.argument("prestige", Compat.integer(0, 10))
						.executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "player"), skill, Compat.getInteger(c, "level"), Compat.getInteger(c, "prestige"))))));
			trialPlayer.then(Commands.literal(skill.id).executes(c -> {
				ServerPlayer target = EntityArgument.getPlayer(c, "player");
				Skills.passTrial(target, skill);
				c.getSource().sendSuccess(() -> Component.literal("Passed " + target.getName().getString() + "'s " + skill.displayName + " trial."), true);
				return 1;
			}));
		}
		root.then(set.then(setPlayer));
		root.then(trial.then(trialPlayer));
		root.then(Commands.argument("player", EntityArgument.player())
			.requires(Compat.operators())
			.executes(c -> show(c.getSource(), EntityArgument.getPlayer(c, "player"))));
		dispatcher.register(root);
	}

	/** @param prestige -1 leaves it as it is */
	private static int set(CommandSourceStack source, ServerPlayer target, Skill skill, int level, int prestige) {
		SkillData before = Skills.data(target);
		SkillData data = prestige < 0 ? before : before.withPrestige(skill, Math.min(prestige, SkillsConfig.INSTANCE.maxPrestige));
		int times = data.prestige(skill);
		int passed = times > 0 ? skill.trials.size() : Math.min(skill.trials.size(), (level - 1) / Skill.TIER_LEVELS);
		if (skill == Skill.DRAGONCRAFT) {
			data = net.livingseasons.dragonarmor.Dragoncraft.learned(data);
		}
		data = data.withPassed(skill, passed).withXp(skill, Leveling.totalXpFor(level, times));
		for (int tier = 0; tier < 2; tier++) {
			if (passed < (tier + 1) * 2) {
				data = data.withPerk(skill, tier, null);
			}
		}
		Skills.set(target, data);
		source.sendSuccess(() -> Component.literal(target.getName().getString() + "'s " + skill.displayName
			+ " is now " + (times > 0 ? "Prestige " + Prestige.roman(times) + " " : "") + "level " + level + "."), true);
		return 1;
	}

	private static int prestige(CommandSourceStack source, Skill skill) throws CommandSyntaxException {
		if (Prestige.begin(source.getPlayerOrException(), skill)) {
			return 1;
		}
		source.sendFailure(Component.literal(Skills.data(source.getPlayerOrException()).prestige(skill) >= SkillsConfig.INSTANCE.maxPrestige
			? skill.displayName + " has no higher prestige." : "Reach " + skill.displayName + " level 100 first."));
		return 0;
	}

	private static int upgrade(CommandSourceStack source, Upgrade upgrade) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (Prestige.buy(player, upgrade)) {
			return 1;
		}
		SkillData data = Skills.data(player);
		int rank = data.rank(upgrade);
		source.sendFailure(Component.literal(rank >= Upgrade.MAX_RANK ? upgrade.displayName() + " has no higher rank."
			: "The next rank of " + upgrade.displayName() + " costs " + Upgrade.cost(rank) + ". You have " + data.points(upgrade.skill()) + " points. Every prestige gives more."));
		return 0;
	}

	private static int choosePerk(CommandSourceStack source, Skill skill, Perk perk) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		SkillData data = Skills.data(player);
		int tier = Skills.openPerkTier(data, skill);
		if (tier < 0) {
			source.sendFailure(Component.literal("You have no " + skill.displayName + " perk to choose right now. Perks come at Journeyman and Master."));
			return 0;
		}
		Perk[] options = skill.perkOptions(tier);
		if (options[0] != perk && options[1] != perk) {
			source.sendFailure(Component.literal("Choose " + options[0].displayName + " or " + options[1].displayName + "."));
			return 0;
		}
		Skills.set(player, data.withPerk(skill, tier, perk));
		source.sendSuccess(() -> Component.literal("Perk chosen: ").withStyle(ChatFormatting.GOLD)
			.append(Component.literal(perk.displayName).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
			.append(Component.literal(". " + perk.description).withStyle(ChatFormatting.GRAY)), false);
		return 1;
	}

	private static int show(CommandSourceStack source, ServerPlayer player) {
		if (!SkillsConfig.INSTANCE.skills) {
			source.sendFailure(Component.literal("Skills are turned off in config/livingseasons-skills.json."));
			return 0;
		}
		SkillData data = Skills.data(player);
		MutableComponent text = Component.literal("Skills of " + player.getName().getString() + " (press K for details)").withStyle(ChatFormatting.GOLD);
		for (Skill skill : Skill.values()) {
			int level = data.level(skill);
			int passed = data.passed(skill);
			text.append(Component.literal("\n" + skill.displayName + " ").withStyle(ChatFormatting.WHITE))
				.append(Component.literal("Lv " + level + " " + data.title(skill)).withStyle(ChatFormatting.YELLOW));
			if (SkillsConfig.INSTANCE.trials && passed < skill.trials.size()) {
				Trial trial = skill.trials.get(passed);
				text.append(Component.literal("  trial: " + trial.text() + " (" + Math.min(data.trialCount(trial), trial.goal()) + "/" + trial.goal() + ")")
					.withStyle(ChatFormatting.GRAY));
			}
			if (Prestige.hasChoice(data, skill)) {
				text.append(Component.literal("  " + data.points(skill) + " points to spend!").withStyle(ChatFormatting.AQUA));
			}
			if (Skills.openPerkTier(data, skill) >= 0) {
				text.append(Component.literal("  perk to choose!").withStyle(ChatFormatting.AQUA));
			}
		}
		source.sendSuccess(() -> text, false);
		return 1;
	}
}
