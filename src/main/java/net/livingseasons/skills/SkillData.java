package net.livingseasons.skills;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Everything a player has earned: XP per skill, trials passed per skill, trial progress, and chosen perks.
 * Immutable: every change makes a new copy, which the attachment saves and syncs to that player.
 *
 * @param xp      skill id to XP
 * @param passed  skill id to number of trials passed (0 to 4)
 * @param trials  trial id to count, and "trial id#kind" to 1 for trials that count different kinds
 * @param perks   "skill id:perk tier" to perk id
 */
public record SkillData(Map<String, Integer> xp, Map<String, Integer> passed, Map<String, Integer> trials, Map<String, String> perks) {
	public static final SkillData EMPTY = new SkillData(Map.of(), Map.of(), Map.of(), Map.of());

	private static final Codec<Map<String, Integer>> INT_MAP = Codec.unboundedMap(Codec.STRING, Codec.INT);
	public static final Codec<SkillData> CODEC = RecordCodecBuilder.create(i -> i.group(
		INT_MAP.optionalFieldOf("xp", Map.of()).forGetter(SkillData::xp),
		INT_MAP.optionalFieldOf("passed", Map.of()).forGetter(SkillData::passed),
		INT_MAP.optionalFieldOf("trials", Map.of()).forGetter(SkillData::trials),
		Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("perks", Map.of()).forGetter(SkillData::perks)
	).apply(i, SkillData::new));

	private static final StreamCodec<ByteBuf, Map<String, Integer>> INT_MAP_STREAM =
		ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT);
	public static final StreamCodec<RegistryFriendlyByteBuf, SkillData> STREAM_CODEC = StreamCodec.composite(
		INT_MAP_STREAM, SkillData::xp,
		INT_MAP_STREAM, SkillData::passed,
		INT_MAP_STREAM, SkillData::trials,
		ByteBufCodecs.<ByteBuf, String, String, Map<String, String>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), SkillData::perks,
		SkillData::new);

	public SkillData {
		xp = Map.copyOf(xp);
		passed = Map.copyOf(passed);
		trials = Map.copyOf(trials);
		perks = Map.copyOf(perks);
	}

	public int xp(Skill skill) {
		return xp.getOrDefault(skill.id, 0);
	}

	public int passed(Skill skill) {
		return passed.getOrDefault(skill.id, 0);
	}

	public int level(Skill skill) {
		return Leveling.levelFor(xp(skill), passed(skill));
	}

	public String title(Skill skill) {
		return Leveling.title(level(skill), passed(skill));
	}

	public int trialCount(Trial trial) {
		if (trial.isDistinct()) {
			String prefix = trial.id() + "#";
			int n = 0;
			for (String k : trials.keySet()) {
				if (k.startsWith(prefix)) {
					n++;
				}
			}
			return n;
		}
		return trials.getOrDefault(trial.id(), 0);
	}

	public @Nullable Perk perk(Skill skill, int perkTier) {
		String id = perks.get(skill.id + ":" + perkTier);
		return id == null ? null : Perk.byId(id);
	}

	public boolean has(Perk perk) {
		return perks.containsValue(perk.id);
	}

	public SkillData withXp(Skill skill, int value) {
		Map<String, Integer> m = new HashMap<>(xp);
		m.put(skill.id, Math.max(0, value));
		return new SkillData(m, passed, trials, perks);
	}

	public SkillData withPassed(Skill skill, int value) {
		Map<String, Integer> m = new HashMap<>(passed);
		m.put(skill.id, Math.clamp(value, 0, Skill.MAX_LEVEL / Skill.TIER_LEVELS - 1));
		return new SkillData(xp, m, trials, perks);
	}

	public SkillData withTrial(String key, int value) {
		Map<String, Integer> m = new HashMap<>(trials);
		m.put(key, value);
		return new SkillData(xp, passed, m, perks);
	}

	public SkillData withPerk(Skill skill, int perkTier, @Nullable Perk perk) {
		Map<String, String> m = new HashMap<>(perks);
		if (perk == null) {
			m.remove(skill.id + ":" + perkTier);
		} else {
			m.put(skill.id + ":" + perkTier, perk.id);
		}
		return new SkillData(xp, passed, trials, m);
	}
}
