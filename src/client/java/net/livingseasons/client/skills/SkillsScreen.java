package net.livingseasons.client.skills;

import net.livingseasons.season.Season;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * Press K: every skill on the left, and for the one you pick, its level and XP bar, what the level gives, its season
 * bonus, the current trial and the perks. Built only from vanilla widgets, so it looks the same on every version.
 */
public class SkillsScreen extends Screen {
	private static Skill selected = Skill.WOODCUTTING;
	private final @Nullable Screen parent;
	private SkillData shown = SkillData.EMPTY;

	public SkillsScreen(@Nullable Screen parent) {
		super(Component.literal("Skills"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		SkillData data = Skills.data(minecraft.player);
		shown = data;
		int top = Math.max(10, height / 2 - 100);
		int left = Math.max(10, width / 2 - 200);

		for (int i = 0; i < Skill.values().length; i++) {
			Skill skill = Skill.values()[i];
			MutableComponent label = Component.literal(skill.displayName + " " + data.level(skill));
			if (Skills.openPerkTier(data, skill) >= 0) {
				label.append(Component.literal(" !").withStyle(ChatFormatting.AQUA));
			}
			Button b = Button.builder(label, btn -> {
				selected = skill;
				rebuildWidgets();
			}).bounds(left, top + i * 24, 110, 20).build();
			b.active = skill != selected;
			addRenderableWidget(b);
		}
		addRenderableWidget(Button.builder(Component.literal("Done"), btn -> onClose()).bounds(left, top + Skill.values().length * 24 + 6, 110, 20).build());

		int x = left + 122;
		int w = Math.min(300, width - x - 10);
		int y = top;
		Skill skill = selected;
		int level = data.level(skill);
		int passed = data.passed(skill);

		y = line(x, y, w, Component.literal(skill.displayName + "  ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("Level " + level + "  " + data.title(skill)).withStyle(ChatFormatting.YELLOW)), 14);

		int xp = data.xp(skill);
		int prev = Leveling.totalXpFor(level);
		int next = Leveling.totalXpFor(level + 1);
		float frac = level >= Skill.MAX_LEVEL ? 1f : Math.clamp((xp - prev) / (float) Math.max(1, next - prev), 0f, 1f);
		int filled = Math.round(frac * 50);
		boolean capped = SkillsConfig.INSTANCE.trials && level >= Leveling.levelCap(passed) && level < Skill.MAX_LEVEL;
		MutableComponent bar = Component.literal("|".repeat(filled)).withStyle(capped ? ChatFormatting.GOLD : ChatFormatting.GREEN)
			.append(Component.literal("|".repeat(50 - filled)).withStyle(ChatFormatting.DARK_GRAY))
			.append(Component.literal(level >= Skill.MAX_LEVEL ? "  max level" : capped ? "  waiting for the trial" : "  " + (xp - prev) + " / " + (next - prev) + " XP")
				.withStyle(ChatFormatting.GRAY));
		y = line(x, y, w, bar, 14);
		y = line(x, y, w, Component.literal(Skills.effectText(skill, level)).withStyle(ChatFormatting.WHITE), 12);
		if (skill.bonusSeason != null && SkillsConfig.INSTANCE.seasonalXpBonus) {
			y = line(x, y, w, Component.literal("+" + Math.round((skill.bonusMultiplier - 1f) * 100) + "% XP in " + skill.bonusSeason.displayName().toLowerCase()
				+ " (" + skill.bonusReason + ")").withStyle(ChatFormatting.AQUA), 12);
		}
		y += 6;

		if (SkillsConfig.INSTANCE.trials) {
			if (passed < skill.trials.size()) {
				Trial trial = skill.trials.get(passed);
				int count = Math.min(data.trialCount(trial), trial.goal());
				y = line(x, y, w, Component.literal("Trial for " + Skill.TITLES[passed + 1] + " (from level " + Leveling.levelCap(passed) + ")")
					.withStyle(ChatFormatting.GOLD), 12);
				y = line(x, y, w, Component.literal(trial.text() + "  " + count + "/" + trial.goal())
					.withStyle(count >= trial.goal() ? ChatFormatting.GREEN : ChatFormatting.WHITE), 12);
			} else {
				y = line(x, y, w, Component.literal("All trials passed.").withStyle(ChatFormatting.GREEN), 12);
			}
			y += 6;
		}

		for (int tier = 0; tier < 2; tier++) {
			String title = tier == 0 ? "Journeyman" : "Master";
			Perk chosen = data.perk(skill, tier);
			Perk[] options = skill.perkOptions(tier);
			if (chosen != null) {
				y = line(x, y, w, Component.literal(title + " perk: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(chosen.displayName).withStyle(ChatFormatting.YELLOW)), 12);
				y = line(x, y, w, Component.literal(chosen.description).withStyle(ChatFormatting.GRAY), 14);
			} else if (Skills.openPerkTier(data, skill) == tier) {
				y = line(x, y, w, Component.literal("Choose your " + title + " perk:").withStyle(ChatFormatting.AQUA), 14);
				for (Perk p : options) {
					addRenderableWidget(Button.builder(Component.literal(p.displayName), btn -> choose(skill, p)).bounds(x, y, 100, 20).build());
					addRenderableWidget(new StringWidget(x + 106, y + 6, w - 106, 10, Component.literal(p.description).withStyle(ChatFormatting.GRAY), font)
						.setMaxWidth(w - 106));
					y += 24;
				}
			} else {
				y = line(x, y, w, Component.literal(title + " perk: " + options[0].displayName + " or " + options[1].displayName)
					.withStyle(ChatFormatting.DARK_GRAY), 14);
			}
		}
	}

	private int line(int x, int y, int w, Component text, int step) {
		addRenderableWidget(new StringWidget(x, y, w, 10, text, font).setMaxWidth(w));
		return y + step;
	}

	private void choose(Skill skill, Perk perk) {
		if (minecraft != null && minecraft.player != null) {
			minecraft.player.connection.sendCommand("skills perk " + skill.id + " " + perk.id);
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (minecraft != null && minecraft.player != null && !Skills.data(minecraft.player).equals(shown)) {
			rebuildWidgets();
		}
	}

	@Override
	public void onClose() {
		if (minecraft != null) {
			net.livingseasons.client.compat.ClientCompat.setScreen(minecraft, parent);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
