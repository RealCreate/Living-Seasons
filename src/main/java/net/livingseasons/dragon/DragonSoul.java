package net.livingseasons.dragon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * All that makes a dragon this dragon. It goes back into its egg when it falls in a fight, and out again when that hatches.
 *
 * @param saddle the saddle that it wore, with what is in its bags. Not there for an egg from an older version
 */
public record DragonSoul(DragonKind kind, float growth, List<Integer> tastes, Optional<Component> name, UUID owner, String ownerName, boolean saddled, Optional<ItemStackTemplate> saddle) {
	public static final Codec<DragonSoul> CODEC = RecordCodecBuilder.create(i -> i.group(
		DragonKind.CODEC.fieldOf("kind").forGetter(DragonSoul::kind),
		Codec.FLOAT.fieldOf("growth").forGetter(DragonSoul::growth),
		Codec.INT.listOf().optionalFieldOf("tastes", List.of()).forGetter(DragonSoul::tastes),
		ComponentSerialization.CODEC.optionalFieldOf("name").forGetter(DragonSoul::name),
		UUIDUtil.CODEC.fieldOf("owner").forGetter(DragonSoul::owner),
		Codec.STRING.optionalFieldOf("owner_name", "").forGetter(DragonSoul::ownerName),
		Codec.BOOL.optionalFieldOf("saddled", false).forGetter(DragonSoul::saddled),
		ItemStackTemplate.CODEC.optionalFieldOf("saddle").forGetter(DragonSoul::saddle)
	).apply(i, DragonSoul::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, DragonSoul> STREAM_CODEC = StreamCodec.composite(
		DragonKind.STREAM_CODEC, DragonSoul::kind,
		ByteBufCodecs.FLOAT, DragonSoul::growth,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)), DragonSoul::tastes,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs::optional), DragonSoul::name,
		UUIDUtil.STREAM_CODEC, DragonSoul::owner,
		ByteBufCodecs.STRING_UTF8, DragonSoul::ownerName,
		ByteBufCodecs.BOOL, DragonSoul::saddled,
		ItemStackTemplate.STREAM_CODEC.apply(ByteBufCodecs::optional), DragonSoul::saddle,
		DragonSoul::new);

	public Component title() {
		return name.orElseGet(kind::title);
	}
}
