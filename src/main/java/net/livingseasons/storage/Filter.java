package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.BucketItem;

import java.util.List;

/**
 * What may pass.
 *
 * @param items  the things it is about. None at all lets everything pass
 * @param except whether it is everything but these
 */
public record Filter(List<ItemVariant> items, boolean except) {
	public static final Filter ALL = new Filter(List.of(), false);
	public static final Codec<Filter> CODEC = RecordCodecBuilder.create(i -> i.group(
		ItemVariant.CODEC.listOf().fieldOf("items").forGetter(Filter::items), Codec.BOOL.optionalFieldOf("except", false).forGetter(Filter::except)).apply(i, Filter::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, Filter> STREAM_CODEC = StreamCodec.composite(
		ItemVariant.PACKET_CODEC.apply(ByteBufCodecs.list(54)), Filter::items, ByteBufCodecs.BOOL, Filter::except, Filter::new);

	public boolean isEmpty() {
		return items.isEmpty();
	}

	/** Whether it names this. Something plain stands for all of its kind, however worn or enchanted. */
	private boolean names(ItemVariant what) {
		for (ItemVariant item : items) {
			if (item.equals(what) || !item.hasComponents() && item.isOf(what.getItem())) {
				return true;
			}
		}
		return false;
	}

	public boolean passes(ItemVariant what) {
		return isEmpty() || names(what) != except;
	}

	/** For fluids, their buckets stand in the filter. */
	public boolean passes(FluidVariant what) {
		return isEmpty() || items.stream().anyMatch(i -> i.getItem() instanceof BucketItem b && what.isOf(b.getContent())) != except;
	}

	/** Whether this was asked for by name. */
	public boolean wants(ItemVariant what) {
		return !isEmpty() && !except && names(what);
	}
}
