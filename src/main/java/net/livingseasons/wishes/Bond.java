package net.livingseasons.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;
import java.util.UUID;

/**
 * What a dragon is to a village. Kept on the dragon itself.
 *
 * @param friend the player who looks for it, or who brought it
 * @param town   the village that wished for it
 * @param home   its nest, or the middle of the village
 */
public record Bond(Stage stage, UUID friend, String town, String breed, BlockPos home) {
	public enum Stage implements StringRepresentable {
		/** Lives wild, harms nobody and has to be won over. */
		SHY,
		/** Follows the player who won it over, on its way to the village. */
		LED,
		/** Lives in the village and watches over it. */
		KEEPER;

		static final Codec<Stage> CODEC = StringRepresentable.fromEnum(Stage::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	static final Codec<Bond> CODEC = RecordCodecBuilder.create(i -> i.group(
		Stage.CODEC.fieldOf("stage").forGetter(Bond::stage),
		UUIDUtil.CODEC.fieldOf("friend").forGetter(Bond::friend),
		Codec.STRING.fieldOf("town").forGetter(Bond::town),
		Codec.STRING.fieldOf("breed").forGetter(Bond::breed),
		BlockPos.CODEC.fieldOf("home").forGetter(Bond::home)
	).apply(i, Bond::new));
}
