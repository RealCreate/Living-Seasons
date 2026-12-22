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

		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set").requires(Compat.operators());
		LiteralArgumentBuilder<CommandSourceStack> trial = Commands.literal("trial").requires(Compat.operators());
		var setPlayer = Commands.argument("player", EntityArgument.player());
		var trialPlayer = Commands.argument("player", EntityArgument.player());
		for (Skill skill : Skill.values()) {
			setPlayer.then(Commands.literal(skill.id)
				.then(Commands.argument("level", Compat.integer(1, Skill.MAX_LEVEL))
					.executes(c -> {
						ServerPlayer target = EntityArgument.getPlayer(c, "player");
						int level = Compat.getInteger(c, "level");
						SkillData data = Skills.data(target);
						int passed = Math.min(skill.trials.size(), (level - 1) / Skill.TIER_LEVELS);
						data = data.withPassed(skill, passed).withXp(skill, Leveling.totalXpFor(level));
						for (int tier = 0; tier < 2; tier++) {
							if (passed < (tier + 1) * 2) {
								data = data.withPerk(skill, tier, null);
							}
						}
						Skills.set(target, data);
						c.getSource().sendSuccess(() -> Component.literal(target.getName().getString() + "'s " + skill.displayName
							+ " is now level " + level + "."), true);
						return 1;
					})));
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
			if (Skills.openPerkTier(data, skill) >= 0) {
				text.append(Component.literal("  perk to choose!").withStyle(ChatFormatting.AQUA));
			}
		}
		source.sendSuccess(() -> text, false);
		return 1;
	}
}
