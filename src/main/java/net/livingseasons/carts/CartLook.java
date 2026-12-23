package net.livingseasons.carts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Locale;
import java.util.function.IntFunction;

/**
 * The level of a cart and everything its owner can choose about its looks.
 *
 * @param wood    any block of planks, also one of another mod
 * @param cloth   the color of the cloth roof
 * @param stripes the second color of the cloth roof
 */
public record CartLook(CartTier tier, Block wood, Roof roof, Pattern pattern, DyeColor cloth, DyeColor stripes, Lamp lamp, Metal metal) {
	/** A choice that is open from some level on. */
	public interface Choice extends StringRepresentable {
		CartTier from();

		String name();

		@Override
		default String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}

		default Component title() {
			return Component.translatable("livingseasons.cart." + getClass().getSimpleName().toLowerCase(Locale.ROOT) + "." + getSerializedName());
		}
	}

	public enum Roof implements Choice {
		OPEN(CartTier.HANDCART), CLOTH(CartTier.FARM_CART), WOOD(CartTier.WAGON);

		private final CartTier from;

		Roof(CartTier from) {
			this.from = from;
		}

		@Override
		public CartTier from() {
			return from;
		}
	}

	public enum Pattern implements Choice {
		PLAIN, BANDS, STRIPES, CHECKS, BORDER;

		@Override
		public CartTier from() {
			return CartTier.FARM_CART;
		}
	}

	public enum Lamp implements Choice {
		NONE(CartTier.HANDCART), LANTERN(CartTier.FARM_CART), SOUL(CartTier.FARM_CART);

		private final CartTier from;

		Lamp(CartTier from) {
			this.from = from;
		}

		@Override
		public CartTier from() {
			return from;
		}
	}

	public enum Metal implements Choice {
		IRON(CartTier.HANDCART), COPPER(CartTier.FARM_CART), GOLD(CartTier.MERCHANT_WAGON), NETHERITE(CartTier.GRAND_WAGON);

		private final CartTier from;

		Metal(CartTier from) {
			this.from = from;
		}

		@Override
		public CartTier from() {
			return from;
		}
	}

	public static final CartLook DEFAULT = new CartLook(CartTier.HANDCART, Blocks.OAK_PLANKS, Roof.OPEN, Pattern.PLAIN, DyeColor.WHITE, DyeColor.RED, Lamp.NONE, Metal.IRON);

	private static <E extends Enum<E> & StringRepresentable> Codec<E> choice(java.util.function.Supplier<E[]> values) {
		return StringRepresentable.fromEnum(values);
	}

	public static final Codec<CartLook> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(1, CartTier.values().length).xmap(n -> CartTier.values()[n - 1], CartTier::level).optionalFieldOf("level", CartTier.HANDCART).forGetter(CartLook::tier),
		// Planks of a mod that is gone turn into oak, so that the cart and its load stay.
		BuiltInRegistries.BLOCK.byNameCodec().lenientOptionalFieldOf("wood", Blocks.OAK_PLANKS).forGetter(CartLook::wood),
		choice(Roof::values).optionalFieldOf("roof", Roof.OPEN).forGetter(CartLook::roof),
		choice(Pattern::values).optionalFieldOf("pattern", Pattern.PLAIN).forGetter(CartLook::pattern),
		DyeColor.CODEC.optionalFieldOf("cloth", DyeColor.WHITE).forGetter(CartLook::cloth),
		DyeColor.CODEC.optionalFieldOf("stripes", DyeColor.RED).forGetter(CartLook::stripes),
		choice(Lamp::values).optionalFieldOf("lamp", Lamp.NONE).forGetter(CartLook::lamp),
		choice(Metal::values).optionalFieldOf("metal", Metal.IRON).forGetter(CartLook::metal)
	).apply(i, CartLook::new));

	private static <E extends Enum<E>> StreamCodec<io.netty.buffer.ByteBuf, E> byOrdinal(E[] values) {
		IntFunction<E> read = n -> values[Math.floorMod(n, values.length)];
		return ByteBufCodecs.idMapper(read, Enum::ordinal);
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, CartLook> STREAM_CODEC = StreamCodec.composite(
		byOrdinal(CartTier.values()), CartLook::tier,
		ByteBufCodecs.registry(Registries.BLOCK), CartLook::wood,
		byOrdinal(Roof.values()), CartLook::roof,
		byOrdinal(Pattern.values()), CartLook::pattern,
		byOrdinal(DyeColor.values()), CartLook::cloth,
		byOrdinal(DyeColor.values()), CartLook::stripes,
		byOrdinal(Lamp.values()), CartLook::lamp,
		byOrdinal(Metal.values()), CartLook::metal,
		CartLook::new);

	/** Whether a cart of this level may look like this. */
	public boolean allowed() {
		return roof.from().ordinal() <= tier.ordinal() && lamp.from().ordinal() <= tier.ordinal() && metal.from().ordinal() <= tier.ordinal()
			&& wood.defaultBlockState().is(BlockTags.PLANKS);
	}

	public CartLook withTier(CartTier t) {
		// The first cart that can have a roof gets one, so that the new level shows.
		Roof r = roof == Roof.OPEN && tier.ordinal() < CartTier.WAGON.ordinal() && t == CartTier.WAGON ? Roof.CLOTH : roof;
		Lamp l = lamp == Lamp.NONE && tier.ordinal() < CartTier.MERCHANT_WAGON.ordinal() && t == CartTier.MERCHANT_WAGON ? Lamp.LANTERN : lamp;
		return new CartLook(t, wood, r, pattern, cloth, stripes, l, metal);
	}

	public CartLook withWood(Block b) {
		return new CartLook(tier, b, roof, pattern, cloth, stripes, lamp, metal);
	}

	public CartLook withRoof(Roof r) {
		return new CartLook(tier, wood, r, pattern, cloth, stripes, lamp, metal);
	}

	public CartLook withPattern(Pattern p) {
		return new CartLook(tier, wood, roof, p, cloth, stripes, lamp, metal);
	}

	public CartLook withCloth(DyeColor c) {
		return new CartLook(tier, wood, roof, pattern, c, stripes, lamp, metal);
	}

	public CartLook withStripes(DyeColor c) {
		return new CartLook(tier, wood, roof, pattern, cloth, c, lamp, metal);
	}

	public CartLook withLamp(Lamp l) {
		return new CartLook(tier, wood, roof, pattern, cloth, stripes, l, metal);
	}

	public CartLook withMetal(Metal m) {
		return new CartLook(tier, wood, roof, pattern, cloth, stripes, lamp, m);
	}
}
