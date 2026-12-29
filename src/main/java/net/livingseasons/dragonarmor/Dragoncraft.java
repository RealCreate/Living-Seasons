package net.livingseasons.dragonarmor;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** The skill of working with dragon scales. It has to be learned in the End first, from a dragonsmith's scroll. */
public final class Dragoncraft {
	/** Kept with the trials of the skill, so that it is saved and sent along with them. */
	private static final String LEARNED = "dragoncraft_learned";

	private Dragoncraft() {
	}

	public static boolean knows(SkillData data) {
		return !SkillsConfig.INSTANCE.skills || data.trials().containsKey(LEARNED);
	}

	public static SkillData learned(SkillData data) {
		return data.withTrial(LEARNED, 1);
	}

	/** Teaches a player the craft. False if they know it already. */
	public static boolean learn(ServerPlayer player) {
		SkillData data = Skills.data(player);
		if (knows(data)) {
			return false;
		}
		Skills.set(player, learned(data));
		Deeds.event(player, "dragoncraft", "learned", 1);
		player.sendSystemMessage(Component.translatable("livingseasons.dragoncraft.learned").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		player.sendSystemMessage(Component.translatable("livingseasons.dragoncraft.learned.how").withStyle(ChatFormatting.GRAY));
		player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 0.8f);
		return true;
	}

	/** Whether the player's skill is far enough for a step. What was reached once stays, also in a prestige. */
	public static boolean open(SkillData data, DragonConfig.Step step) {
		return !SkillsConfig.INSTANCE.skills || knows(data) && data.bestLevel(Skill.DRAGONCRAFT) >= step.level();
	}

	/** What a step costs this player. */
	public static DragonConfig.Step price(DragonConfig.Step step, Work work, SkillData data) {
		boolean saves = data.has(Perk.SCALE_SAVER) && (work == Work.SCALES || work == Work.SHARDS || work == Work.ELEMENT || work == Work.INFUSE);
		int parts = saves ? (step.parts() * 3 + 3) / 4 : step.parts();
		int xp = step.xp() == 0 ? 0 : Math.max(1, Math.round(step.xp() * (1f - Math.min(0.9f, SkillsConfig.INSTANCE.graftingSavingAtMax * data.power(Skill.DRAGONCRAFT)))));
		return new DragonConfig.Step(step.level(), parts, step.glue(), xp);
	}

	public static void xp(ServerPlayer player, int amount, boolean popup) {
		if (knows(Skills.data(player))) {
			Skills.addXp(player, Skill.DRAGONCRAFT, amount, popup);
		}
	}

	/** Counts something toward the trial of the skill. */
	static void event(ServerPlayer player, Trial.Kind kind, String key, int amount) {
		if (knows(Skills.data(player))) {
			Skills.trialEvent(player, Skill.DRAGONCRAFT, kind, key, amount, 0);
		}
	}
}
