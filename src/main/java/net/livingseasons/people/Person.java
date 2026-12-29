package net.livingseasons.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;
import java.util.UUID;

/**
 * Who a villager is. It never changes how the game treats them: their trades, jobs and beds stay its own.
 *
 * @param family      the family name, shared by a couple and their children
 * @param look        a number that skin, hair and clothes follow from
 * @param partner     whom they live with, for as long as both are alive
 * @param partnerName kept when the partner is gone
 * @param mood        0 to 100
 * @param tale        what happened between them and players lately
 * @param home        the village on whose list they are, see {@link HomeVillages}, or empty
 */
public record Person(boolean woman, String name, String family, int look, Trait trait, Optional<UUID> partner, String partnerName, String mother, String father, int mood, Tale tale, String home) {
	public static final int USUAL_MOOD = 60;

	/**
	 * @param day    when someone last talked with them, in days of the world
	 * @param talks  how often on that day
	 * @param given  the last of their wishes that came true, by its number
	 */
	public record Tale(long day, int talks, long given) {
		static final Tale NONE = new Tale(-1, 0, -1);
		static final Codec<Tale> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.optionalFieldOf("day", -1L).forGetter(Tale::day),
			Codec.INT.optionalFieldOf("talks", 0).forGetter(Tale::talks),
			Codec.LONG.optionalFieldOf("given", -1L).forGetter(Tale::given)
		).apply(i, Tale::new));
	}

	public static final Codec<Person> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.BOOL.fieldOf("woman").forGetter(Person::woman),
		Codec.STRING.fieldOf("name").forGetter(Person::name),
		Codec.STRING.fieldOf("family").forGetter(Person::family),
		Codec.INT.fieldOf("look").forGetter(Person::look),
		Trait.CODEC.fieldOf("trait").forGetter(Person::trait),
		UUIDUtil.CODEC.optionalFieldOf("partner").forGetter(Person::partner),
		Codec.STRING.optionalFieldOf("partner_name", "").forGetter(Person::partnerName),
		Codec.STRING.optionalFieldOf("mother", "").forGetter(Person::mother),
		Codec.STRING.optionalFieldOf("father", "").forGetter(Person::father),
		Codec.INT.optionalFieldOf("mood", USUAL_MOOD).forGetter(Person::mood),
		Tale.CODEC.optionalFieldOf("tale", Tale.NONE).forGetter(Person::tale),
		Codec.STRING.optionalFieldOf("home", "").forGetter(Person::home)
	).apply(i, Person::new));

	/** What the players around them need to know to see and name them. */
	static final StreamCodec<RegistryFriendlyByteBuf, Person> STREAM_CODEC = StreamCodec.of((buf, p) -> {
		buf.writeBoolean(p.woman);
		buf.writeUtf(p.name);
		buf.writeUtf(p.family);
		buf.writeInt(p.look);
		buf.writeEnum(p.trait);
		ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).encode(buf, p.partner);
		buf.writeUtf(p.partnerName);
		buf.writeUtf(p.mother);
		buf.writeUtf(p.father);
		buf.writeVarInt(p.mood);
		buf.writeUtf(p.home);
	}, buf -> new Person(buf.readBoolean(), buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readEnum(Trait.class), ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).decode(buf),
		buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), Tale.NONE, buf.readUtf()));

	public Person {
		mood = Math.clamp(mood, 0, 100);
	}

	public String fullName() {
		return family.isEmpty() ? name : name + " " + family;
	}

	/** 0 miserable, 1 sad, 2 well, 3 happy, 4 very happy. */
	public static int feeling(int mood) {
		return mood < 20 ? 0 : mood < 40 ? 1 : mood < 65 ? 2 : mood < 85 ? 3 : 4;
	}

	public String feelingKey() {
		return "livingseasons.feeling." + feeling(mood);
	}

	Person marry(UUID who, String whose, String family) {
		return new Person(woman, name, family, look, trait, Optional.of(who), whose, mother, father, mood, tale, home);
	}

	/** Someone has parted them. */
	Person single() {
		return new Person(woman, name, family, look, trait, Optional.empty(), "", mother, father, mood - 35, tale, home);
	}

	Person bereaved() {
		return new Person(woman, name, family, look, trait, Optional.empty(), partnerName, mother, father, mood - 40, tale, home);
	}

	Person childOf(String mother, String father, String family) {
		return new Person(woman, name, family, look, trait, partner, partnerName, mother, father, mood, tale, home);
	}

	public Person feels(int mood) {
		return new Person(woman, name, family, look, trait, partner, partnerName, mother, father, mood, tale, home);
	}

	Person remembers(Tale tale) {
		return new Person(woman, name, family, look, trait, partner, partnerName, mother, father, mood, tale, home);
	}

	public Person livesIn(String home) {
		return new Person(woman, name, family, look, trait, partner, partnerName, mother, father, mood, tale, home);
	}
}
