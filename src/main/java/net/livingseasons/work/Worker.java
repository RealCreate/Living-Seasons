package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.EnumMap;
import java.util.Map;

/**
 * Someone who works for a home village.
 *
 * @param xp     what they have learned in each job
 * @param hungry the storehouse had nothing for them to eat today
 * @param ate    the day of the world when they last asked for a meal
 */
public record Worker(Job job, Map<Job, Integer> xp, boolean hungry, long ate) {
	static final Codec<Worker> CODEC = RecordCodecBuilder.create(i -> i.group(
		Job.CODEC.fieldOf("job").forGetter(Worker::job),
		Codec.unboundedMap(Job.CODEC, Codec.INT).optionalFieldOf("xp", Map.of()).forGetter(Worker::xp),
		Codec.BOOL.optionalFieldOf("hungry", false).forGetter(Worker::hungry),
		Codec.LONG.optionalFieldOf("ate", -1L).forGetter(Worker::ate)
	).apply(i, Worker::new));

	static final StreamCodec<RegistryFriendlyByteBuf, Worker> STREAM_CODEC = StreamCodec.of((buf, w) -> {
		buf.writeEnum(w.job);
		buf.writeVarInt(w.xp(w.job));
		buf.writeBoolean(w.hungry);
	}, buf -> {
		Job job = buf.readEnum(Job.class);
		return new Worker(job, Map.of(job, buf.readVarInt()), buf.readBoolean(), -1);
	});

	public int xp(Job job) {
		return xp.getOrDefault(job, 0);
	}

	public Rank rank(Job job) {
		return Rank.of(xp(job));
	}

	Worker learns(Job what, int by) {
		Map<Job, Integer> more = new EnumMap<>(Job.class);
		more.putAll(xp);
		more.merge(what, by, Integer::sum);
		return new Worker(job, Map.copyOf(more), hungry, ate);
	}

	Worker does(Job other) {
		return new Worker(other, xp, hungry, ate);
	}

	Worker eats(boolean hungry, long day) {
		return new Worker(job, xp, hungry, day);
	}
}
