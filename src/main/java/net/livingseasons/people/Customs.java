package net.livingseasons.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.StringRepresentable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How a home village lives.
 *
 * @param born the last day on which couples were asked for a baby
 * @param told the last day on which the players heard who waits for a home
 */
public record Customs(String town, Day day, long born, long told) {
	/** The working day. All have a break at noon. */
	public enum Day implements StringRepresentable {
		SHORT(1000, 4500, 7000, 9500, 78), NORMAL(500, 5000, 6500, 10000, Person.USUAL_MOOD), LONG(0, 5200, 6000, 11500, 38);

		static final Codec<Day> CODEC = StringRepresentable.fromEnum(Day::values);
		private final int from, noon, on, until;
		/** The mood that those who work come back to in time. */
		final int mood;

		Day(int from, int noon, int on, int until, int mood) {
			this.from = from;
			this.noon = noon;
			this.on = on;
			this.until = until;
			this.mood = mood;
		}

		public boolean isWork(long time) {
			return time >= from && time < noon || time >= on && time < until;
		}

		/** The break at noon and the hours before night. */
		boolean isFree(long time) {
			return time >= noon && time < on || time >= until && time < 11800;
		}

		/** When the evening begins, and everything in the bags goes home. */
		public int evening() {
			return until;
		}

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	private static final Codec<Customs> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(Customs::town),
		Day.CODEC.optionalFieldOf("day", Day.NORMAL).forGetter(Customs::day),
		Codec.LONG.optionalFieldOf("born", -1L).forGetter(Customs::born),
		Codec.LONG.optionalFieldOf("told", -1L).forGetter(Customs::told)
	).apply(i, Customs::new));
	private static final AttachmentType<Map<String, Customs>> ALL = AttachmentRegistry.create(LivingSeasons.id("village_customs"), b -> b.persistent(
		CODEC.listOf().xmap(list -> {
			Map<String, Customs> out = new LinkedHashMap<>();
			list.forEach(c -> out.put(c.town(), c));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	static void init() {
	}

	public static Customs of(MinecraftServer server, String town) {
		Map<String, Customs> all = server.overworld().getAttached(ALL);
		Customs there = all == null ? null : all.get(town);
		return there == null ? new Customs(town, Day.NORMAL, -1, -1) : there;
	}

	void save(MinecraftServer server) {
		Map<String, Customs> all = server.overworld().getAttachedOrCreate(ALL);
		all.put(town, this);
		server.overworld().setAttached(ALL, all); // marks it for saving
	}

	Customs with(Day day) {
		return new Customs(town, day, born, told);
	}

	Customs born(long today) {
		return new Customs(town, day, today, told);
	}

	Customs told(long today) {
		return new Customs(town, day, born, today);
	}
}
