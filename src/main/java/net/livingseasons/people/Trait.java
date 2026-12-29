package net.livingseasons.people;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** What someone is like. It decides what they say, and whether they like a joke. */
public enum Trait implements StringRepresentable {
	CHEERFUL(3), SHY(0), PROUD(-1), CURIOUS(1), GRUMPY(-1), DREAMY(1), BRAVE(2), KIND(2);

	public static final com.mojang.serialization.Codec<Trait> CODEC = StringRepresentable.fromEnum(Trait::values);

	/** How often a joke goes well with them: 3 nearly always, -1 rarely. */
	final int humor;

	Trait(int humor) {
		this.humor = humor;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String key() {
		return "livingseasons.trait." + getSerializedName();
	}
}
