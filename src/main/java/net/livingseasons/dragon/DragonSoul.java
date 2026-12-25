package net.livingseasons.dragon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * All that makes a dragon this dragon. It goes back into its egg when it falls in a fight, and out again when that hatches.
 *
 * @param wild its species and coat for one of the {@link Species}, such as "galewing/dawn", and empty for one from the dragon egg
 */
public record DragonSoul(DragonKind kind, float growth, List<Integer> tastes, Optional<Component> name, UUID owner, String ownerName, boolean saddled, String wild) {
	public static final Codec<DragonSoul> CODEC = RecordCodecBuilder.create(i -> i.group(
		DragonKind.CODEC.fieldOf("kind").forGetter(DragonSoul::kind),
		Codec.FLOAT.fieldOf("growth").forGetter(DragonSoul::growth),
		Codec.INT.listOf().optionalFieldOf("tastes", List.of()).forGetter(DragonSoul::tastes),
		ComponentSerialization.CODEC.optionalFieldOf("name").forGetter(DragonSoul::name),
		UUIDUtil.CODEC.fieldOf("owner").forGetter(DragonSoul::owner),
		Codec.STRING.optionalFieldOf("owner_name", "").forGetter(DragonSoul::ownerName),
		Codec.BOOL.optionalFieldOf("saddled", false).forGetter(DragonSoul::saddled),
		Codec.STRING.optionalFieldOf("wild", "").forGetter(DragonSoul::wild)
	).apply(i, DragonSoul::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, DragonSoul> STREAM_CODEC = StreamCodec.composite(
		DragonKind.STREAM_CODEC, DragonSoul::kind,
		ByteBufCodecs.FLOAT, DragonSoul::growth,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)), DragonSoul::tastes,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs::optional), DragonSoul::name,
		UUIDUtil.STREAM_CODEC, DragonSoul::owner,
		ByteBufCodecs.STRING_UTF8, DragonSoul::ownerName,
		ByteBufCodecs.BOOL, DragonSoul::saddled,
		ByteBufCodecs.STRING_UTF8, DragonSoul::wild,
		DragonSoul::new);

	public Component title() {
		return name.orElseGet(this::breed);
	}

	/** What sort of dragon it is. */
	public Component breed() {
		Species species = Species.byId(wild.split("/")[0]);
		return species == null ? kind.title() : species.title();
	}
}
