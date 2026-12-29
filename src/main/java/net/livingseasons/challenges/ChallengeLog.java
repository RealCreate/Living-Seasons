package net.livingseasons.challenges;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.season.Season;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The challenges of one player. Immutable.
 *
 * @param season  the number of the season in this world they were drawn for, or -1 before the first
 * @param name    which season that is
 * @param rank    0 to 2: how far the player was when it began, which sets amounts and rewards
 * @param open    one for each {@link Challenge.Slot}
 * @param swapped whether one was already changed for another this season
 * @param done    challenges finished since the beginning
 * @param full    seasons in which all of them were finished
 * @param streak  how many of those in a row, up to now
 */
public record ChallengeLog(int season, String name, int rank, List<Open> open, boolean swapped, int done, int full, int streak) {
	/** @param seen the kinds that counted, if only different ones do */
	public record Open(String id, int progress, List<String> seen) {
		static final Codec<Open> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(Open::id),
			Codec.INT.optionalFieldOf("progress", 0).forGetter(Open::progress),
			Codec.STRING.listOf().optionalFieldOf("seen", List.of()).forGetter(Open::seen)
		).apply(i, Open::new));

		/** The game of the player only shows the number. */
		static final StreamCodec<RegistryFriendlyByteBuf, Open> STREAM_CODEC = StreamCodec.of((buf, o) -> {
			buf.writeUtf(o.id);
			buf.writeVarInt(o.progress);
		}, buf -> new Open(buf.readUtf(), buf.readVarInt(), List.of()));

		public Open {
			seen = List.copyOf(seen);
		}

		public @Nullable Challenge what() {
			return Challenge.get(id);
		}

		public boolean isDone(int rank) {
			Challenge what = what();
			return what != null && progress >= what.amount(rank);
		}
	}

	public static final ChallengeLog EMPTY = new ChallengeLog(-1, "spring", 0, List.of(), false, 0, 0, 0);

	static final Codec<ChallengeLog> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("season").forGetter(ChallengeLog::season),
		Codec.STRING.fieldOf("name").forGetter(ChallengeLog::name),
		Codec.INT.optionalFieldOf("rank", 0).forGetter(ChallengeLog::rank),
		Open.CODEC.listOf().fieldOf("open").forGetter(ChallengeLog::open),
		Codec.BOOL.optionalFieldOf("swapped", false).forGetter(ChallengeLog::swapped),
		Codec.INT.optionalFieldOf("done", 0).forGetter(ChallengeLog::done),
		Codec.INT.optionalFieldOf("full", 0).forGetter(ChallengeLog::full),
		Codec.INT.optionalFieldOf("streak", 0).forGetter(ChallengeLog::streak)
	).apply(i, ChallengeLog::new));

	static final StreamCodec<RegistryFriendlyByteBuf, ChallengeLog> STREAM_CODEC = StreamCodec.of((buf, l) -> {
		buf.writeInt(l.season);
		buf.writeUtf(l.name);
		buf.writeVarInt(l.rank);
		Open.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, l.open);
		buf.writeBoolean(l.swapped);
		buf.writeVarInt(l.done);
		buf.writeVarInt(l.full);
		buf.writeVarInt(l.streak);
	}, buf -> new ChallengeLog(buf.readInt(), buf.readUtf(), buf.readVarInt(), Open.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
		buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

	public ChallengeLog {
		open = List.copyOf(open);
	}

	public Season which() {
		Season season = Season.byId(name);
		return season == null ? Season.SPRING : season;
	}

	public boolean isFull() {
		return !open.isEmpty() && open.stream().allMatch(o -> o.isDone(rank));
	}

	ChallengeLog with(int slot, Open one) {
		List<Open> list = new ArrayList<>(open);
		list.set(slot, one);
		return new ChallengeLog(season, name, rank, list, swapped, done, full, streak);
	}

	ChallengeLog swap(int slot, String id) {
		ChallengeLog l = with(slot, new Open(id, 0, List.of()));
		return new ChallengeLog(season, name, rank, l.open, true, done, full, streak);
	}

	/** One more is finished, and with it perhaps the whole season. */
	ChallengeLog finished() {
		boolean all = isFull();
		return new ChallengeLog(season, name, rank, open, swapped, done + 1, all ? full + 1 : full, all ? streak + 1 : streak);
	}
}
