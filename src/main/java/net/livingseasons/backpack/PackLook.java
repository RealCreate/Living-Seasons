package net.livingseasons.backpack;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/** What everyone can see of the backpack that a player wears. What is in it only its wearer is told, while it is open. */
public record PackLook(PackTier tier, int cloth, PackScales scales) {
	public static final StreamCodec<ByteBuf, PackLook> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT.map(PackTier::of, PackTier::ordinal), PackLook::tier,
		ByteBufCodecs.INT, PackLook::cloth, PackScales.STREAM_CODEC, PackLook::scales, PackLook::new);

	static PackLook of(PackTier tier, ItemStack stack) {
		return new PackLook(tier, DyedItemColor.getOrDefault(stack, 0xff000000 | tier.cloth), stack.getOrDefault(Backpacks.SCALES, PackScales.NONE));
	}

	/** How it would look one level up. */
	public PackLook up() {
		PackTier next = tier.next();
		return next == null ? this : new PackLook(next, (cloth & 0xffffff) == tier.cloth ? 0xff000000 | next.cloth : cloth, scales);
	}
}
