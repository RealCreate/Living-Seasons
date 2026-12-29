package net.livingseasons.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.work.Job;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The family life of someone in a home village.
 *
 * @param child    they are still growing up
 * @param raised   they grew up in a village of players
 * @param babies   how many children they have had
 * @param next     the day of the world from which they may have another one
 * @param again    the day from which they want to meet someone new
 * @param waits    a couple without a home of their own
 * @param promised whom they will marry
 * @param wish     what they learn at school, or empty for the job of a parent
 * @param learned  what they know of each job before they have one
 */
public record Kin(boolean child, boolean raised, int babies, long next, long again, boolean waits, Optional<UUID> promised, Optional<Job> wish, Map<Job, Integer> learned) {
	static final Kin NONE = new Kin(false, false, 0, -1, -1, false, Optional.empty(), Optional.empty(), Map.of());
	private static final Codec<Kin> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.BOOL.optionalFieldOf("child", false).forGetter(Kin::child),
		Codec.BOOL.optionalFieldOf("raised", false).forGetter(Kin::raised),
		Codec.INT.optionalFieldOf("babies", 0).forGetter(Kin::babies),
		Codec.LONG.optionalFieldOf("next", -1L).forGetter(Kin::next),
		Codec.LONG.optionalFieldOf("again", -1L).forGetter(Kin::again),
		Codec.BOOL.optionalFieldOf("waits", false).forGetter(Kin::waits),
		UUIDUtil.CODEC.optionalFieldOf("promised").forGetter(Kin::promised),
		Job.CODEC.optionalFieldOf("wish").forGetter(Kin::wish),
		Codec.unboundedMap(Job.CODEC, Codec.INT).optionalFieldOf("learned", Map.of()).forGetter(Kin::learned)
	).apply(i, Kin::new));
	static final AttachmentType<Kin> KIN = AttachmentRegistry.<Kin>create(LivingSeasons.id("kin"), b -> b.persistent(CODEC));

	static Kin of(Villager villager) {
		return villager.getAttachedOrElse(KIN, NONE);
	}

	void save(Villager villager) {
		villager.setAttached(KIN, this);
	}

	Kin grows(boolean child) {
		return new Kin(child, true, babies, next, again, waits, promised, wish, learned);
	}

	Kin had(long next) {
		return new Kin(child, raised, babies + 1, next, again, waits, promised, wish, learned);
	}

	Kin tired(long again) {
		return new Kin(child, raised, babies, next, again, waits, promised, wish, learned);
	}

	Kin promises(Optional<UUID> who) {
		return new Kin(child, raised, babies, next, again, waits, who, wish, learned);
	}

	/** They live as a couple from now on, or no longer. */
	Kin lives(boolean waits, long next) {
		return new Kin(child, raised, babies, next, again, waits, Optional.empty(), wish, learned);
	}

	Kin wishes(Optional<Job> job) {
		return new Kin(child, raised, babies, next, again, waits, promised, job, learned);
	}

	Kin learns(Job job, int by, int most) {
		Map<Job, Integer> more = new EnumMap<>(Job.class);
		more.putAll(learned);
		more.put(job, Math.max(more.getOrDefault(job, 0), Math.min(most, more.getOrDefault(job, 0) + by)));
		return new Kin(child, raised, babies, next, again, waits, promised, wish, Map.copyOf(more));
	}
}
