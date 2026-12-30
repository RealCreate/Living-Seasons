package net.livingseasons.ships;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.carts.CartLook.Lamp;
import net.livingseasons.carts.CartLook.Metal;
import net.livingseasons.carts.CartLook.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The level of a ship and everything its owner can choose about its looks. Patterns, lamps and metals are those of the carts,
 * open from the same levels on.
 *
 * @param wood    any block of planks, also one of another mod
 * @param sail    the color of the sails
 * @param stripes their second color
 */
public record ShipLook(ShipTier tier, Block wood, Pattern pattern, DyeColor sail, DyeColor stripes, Lamp lamp, Metal metal) {
	public static final ShipLook DEFAULT = new ShipLook(ShipTier.ROWBOAT, Blocks.OAK_PLANKS, Pattern.PLAIN, DyeColor.WHITE, DyeColor.RED, Lamp.NONE, Metal.IRON);

	public static final Codec<ShipLook> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(1, ShipTier.values().length).xmap(n -> ShipTier.values()[n - 1], ShipTier::level).optionalFieldOf("level", ShipTier.ROWBOAT).forGetter(ShipLook::tier),
		// Planks of a mod that is gone turn into oak, so that the ship and its load stay.
		BuiltInRegistries.BLOCK.byNameCodec().lenientOptionalFieldOf("wood", Blocks.OAK_PLANKS).forGetter(ShipLook::wood),
		StringRepresentable.fromEnum(Pattern::values).optionalFieldOf("pattern", Pattern.PLAIN).forGetter(ShipLook::pattern),
		DyeColor.CODEC.optionalFieldOf("sail", DyeColor.WHITE).forGetter(ShipLook::sail),
		DyeColor.CODEC.optionalFieldOf("stripes", DyeColor.RED).forGetter(ShipLook::stripes),
		StringRepresentable.fromEnum(Lamp::values).optionalFieldOf("lamp", Lamp.NONE).forGetter(ShipLook::lamp),
		StringRepresentable.fromEnum(Metal::values).optionalFieldOf("metal", Metal.IRON).forGetter(ShipLook::metal)
	).apply(i, ShipLook::new));

	private static <E extends Enum<E>> StreamCodec<io.netty.buffer.ByteBuf, E> byOrdinal(E[] values) {
		return ByteBufCodecs.idMapper(n -> values[Math.floorMod(n, values.length)], Enum::ordinal);
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, ShipLook> STREAM_CODEC = StreamCodec.composite(
		byOrdinal(ShipTier.values()), ShipLook::tier,
		ByteBufCodecs.registry(Registries.BLOCK), ShipLook::wood,
		byOrdinal(Pattern.values()), ShipLook::pattern,
		byOrdinal(DyeColor.values()), ShipLook::sail,
		byOrdinal(DyeColor.values()), ShipLook::stripes,
		byOrdinal(Lamp.values()), ShipLook::lamp,
		byOrdinal(Metal.values()), ShipLook::metal,
		ShipLook::new);

	/** Whether a ship of this level may look like this. */
	public boolean allowed() {
		return lamp.from().ordinal() <= tier.ordinal() && metal.from().ordinal() <= tier.ordinal() && wood.defaultBlockState().is(BlockTags.PLANKS);
	}

	public ShipLook withTier(ShipTier t) {
		// The first ship with room for lanterns gets them.
		Lamp l = lamp == Lamp.NONE && tier.ordinal() < ShipTier.TRADING_SHIP.ordinal() && t == ShipTier.TRADING_SHIP ? Lamp.LANTERN : lamp;
		return new ShipLook(t, wood, pattern, sail, stripes, l, metal);
	}

	public ShipLook withWood(Block b) {
		return new ShipLook(tier, b, pattern, sail, stripes, lamp, metal);
	}

	public ShipLook withPattern(Pattern p) {
		return new ShipLook(tier, wood, p, sail, stripes, lamp, metal);
	}

	public ShipLook withSail(DyeColor c) {
		return new ShipLook(tier, wood, pattern, c, stripes, lamp, metal);
	}

	public ShipLook withStripes(DyeColor c) {
		return new ShipLook(tier, wood, pattern, sail, c, lamp, metal);
	}

	public ShipLook withLamp(Lamp l) {
		return new ShipLook(tier, wood, pattern, sail, stripes, l, metal);
	}

	public ShipLook withMetal(Metal m) {
		return new ShipLook(tier, wood, pattern, sail, stripes, lamp, m);
	}
}
