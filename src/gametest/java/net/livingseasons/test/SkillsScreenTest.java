package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.skills.SkillsScreen;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.livingseasons.skills.Upgrade;
import net.minecraft.network.chat.Component;

import java.util.Map;

/** Opens the skills book in several states, clicks through it with the real mouse, and checks that every text fits. */
public class SkillsScreenTest implements FabricClientGameTest {
	/** Woodcutting: mid-level. Mining: stopped by its trial. Swords: a perk to choose. Archery: finished. */
	private static final SkillData DATA = new SkillData(
		Map.ofEntries(Map.entry("woodcutting", 8000), Map.entry("mining", 3000), Map.entry("digging", 40), Map.entry("farming", 1500),
			Map.entry("swords", 7000), Map.entry("archery", 100000), Map.entry("toughness", 300), Map.entry("fishing", 2200), Map.entry("agility", 700),
			Map.entry("luck", 12000), Map.entry("axes", 2600), Map.entry("spears", 400), Map.entry("tridents", 1300), Map.entry("exploration", 6100), Map.entry("alchemy", 9000)),
		Map.of("woodcutting", 2, "farming", 1, "swords", 2, "archery", 4, "fishing", 1, "luck", 2, "axes", 1, "tridents", 1, "exploration", 2, "alchemy", 2),
		Map.of("mi1", 13, "sw3", 4, "fa2", 40, "to1", 75, "fi2", 12, "ag1", 3140, "lu3", 2, "ax2", 6, "al3#swiftness", 1, "al3#healing", 1),
		Map.of("woodcutting:0", "log_carrier", "archery:0", "steady_aim", "archery:1", "headhunter", "luck:0", "treasure_sense", "alchemy:0", "quick_boil"),
		Map.of(), Map.of());

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.otherWanted(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			var server = sp.getServer();
			server.runOnServer(s -> Skills.set(s.getPlayerList().getPlayers().getFirst(), DATA));
			context.waitTicks(10);
			checkTextFits(context);

			context.runOnClient(mc -> ClientCompat.setScreen(mc, new SkillsScreen(null)));
			context.waitTicks(5);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_woodcutting");
			for (Skill skill : Skill.values()) {
				open(context, skill);
				TestCompat.clearToasts(context);
				context.takeScreenshot("skills_" + skill.id);
			}

			// The question mark turns to the explanation, and a skill turns back. Who has done nothing yet sees it first.
			click(context, 28, 27);
			hover(context, 5, 5);
			context.takeScreenshot("skills_explained");
			server.runOnServer(s -> Skills.set(s.getPlayerList().getPlayers().getFirst(), SkillData.EMPTY));
			context.waitTicks(5);
			context.runOnClient(mc -> ClientCompat.setScreen(mc, new SkillsScreen(null)));
			context.waitTicks(5);
			hover(context, 5, 5);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_first_time");
			open(context, Skill.FISHING);
			hover(context, 5, 5);
			context.takeScreenshot("skills_not_begun");
			server.runOnServer(s -> Skills.set(s.getPlayerList().getPlayers().getFirst(), DATA));
			context.waitTicks(5);

			// Tooltips: a shield on the road, the help mark, a locked perk.
			open(context, Skill.WOODCUTTING);
			hover(context, 217 + 90, 104);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_tooltip_road");
			hover(context, 217 + 30, 77);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_tooltip_felling");
			hover(context, 28, 27);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_tooltip_help");
			hover(context, 217 + 40 + 82 - 16, 185);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_tooltip_perk");

			// One click on a perk only marks it, the second takes it.
			open(context, Skill.SWORDS);
			click(context, 217 + 40 + 16, 185);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_perk_picked");
			if (server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()).has(Perk.LIFESTEAL))) {
				throw new AssertionError("One click must not take a perk");
			}
			click(context, 217 + 40 + 16, 185);
			context.waitTicks(10);
			if (!server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()).has(Perk.LIFESTEAL))) {
				throw new AssertionError("The second click must take the perk");
			}
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_perk_taken");

			// Prestige: archery is at level 100. The button takes two clicks, and so does an upgrade.
			open(context, Skill.ARCHERY);
			click(context, 217 + 80, 58);
			context.waitTicks(5);
			if (server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()).prestige(Skill.ARCHERY)) != 0) {
				throw new AssertionError("One click must not begin a prestige");
			}
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_prestige_button");
			click(context, 217 + 80, 58);
			context.waitTicks(10);
			SkillData after = server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()));
			if (after.prestige(Skill.ARCHERY) != 1 || after.level(Skill.ARCHERY) != 1 || after.points(Skill.ARCHERY) != 2 || !after.has(Perk.HEADHUNTER)) {
				throw new AssertionError("Archery must be in Prestige I with 2 points and its perks, not " + after);
			}
			click(context, 217 + 14 + 54 + 13, 140);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_upgrade_picked");
			click(context, 217 + 14 + 54 + 13, 140);
			context.waitTicks(10);
			after = server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()));
			if (after.rank(Upgrade.STALKER) != 1 || after.points(Skill.ARCHERY) != 1) {
				throw new AssertionError("The second click must buy the upgrade: " + after);
			}
			server.runCommand("skills set @p toughness 63 3");
			server.runCommand("execute as @p run skills upgrade toughness stone_blood");
			server.runCommand("execute as @p run skills upgrade toughness stone_blood");
			server.runCommand("execute as @p run skills upgrade toughness fireproof");
			context.waitTicks(5);
			open(context, Skill.TOUGHNESS);
			hover(context, 5, 5);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_prestige");

			click(context, 217 + 157, 15);
			if (context.computeOnClient(mc -> ClientCompat.screen(mc) != null)) {
				throw new AssertionError("The ribbon must close the book");
			}

			// A window too small for the book shrinks it.
			context.getInput().resizeWindow(640, 480);
			context.runOnClient(mc -> ClientCompat.setScreen(mc, new SkillsScreen(null)));
			context.waitTicks(5);
			open(context, Skill.FARMING);
			TestCompat.clearToasts(context);
			context.takeScreenshot("skills_small_window");
			context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
			context.getInput().resizeWindow(854, 480);
		}
	}

	/** Points at a spot given in book coordinates. */
	private static void hover(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int w = mc.getWindow().getGuiScaledWidth();
			int h = mc.getWindow().getGuiScaledHeight();
			double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0));
			double gui = mc.getWindow().getScreenWidth() / (double) w;
			return new double[]{((w - 400 * scale) / 2 + x * scale) * gui, ((h - 228 * scale) / 2 + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		hover(context, x, y);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	/** Turns to the skill's chapter and clicks its row. */
	private static void open(ClientGameTestContext context, Skill skill) {
		click(context, context.computeOnClient(mc -> SkillsScreen.tabX(mc.font, skill.chapter())) + 10, 48);
		click(context, 100, 70 + skill.chapter().skills().indexOf(skill) * 24);
	}

	private static void checkTextFits(ClientGameTestContext context) {
		String tooLong = context.computeOnClient(mc -> {
			StringBuilder out = new StringBuilder();
			for (Skill skill : Skill.values()) {
				for (Trial t : skill.trials) {
					if (mc.font.split(Component.literal(t.text()), 136).size() > 2) {
						out.append(t.text()).append('\n');
					}
				}
				// The two perk names stand side by side, centered 82 apart.
				for (Perk a : skill.perkOptions(0)) {
					for (Perk b : skill.perkOptions(1)) {
						if ((mc.font.width(a.displayName) + mc.font.width(b.displayName)) / 2 > 79) {
							out.append(a.displayName).append(" + ").append(b.displayName).append('\n');
						}
					}
				}
				if (Skill.Chapter.values().length * 6 < Skill.values().length || skill.chapter().skills().size() > 6 || !skill.chapter().skills().contains(skill)) {
					out.append(skill.displayName).append(" has no row in the book\n");
				}
				if (mc.font.width(Skills.howTo(skill)) > 136) {
					out.append(Skills.howTo(skill)).append('\n');
				}
				if (mc.font.width(Skills.effectText(skill, 1.3f)) > 104) {
					out.append(Skills.effectText(skill, 1.3f)).append('\n');
				}
			}
			return out.toString();
		});
		if (!tooLong.isEmpty()) {
			throw new AssertionError("Too long for the skills book:\n" + tooLong);
		}
	}
}
