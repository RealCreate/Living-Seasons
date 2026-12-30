package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/** Something on its way through a pipe: a few things of one kind, or some of a fluid. */
public final class Parcel {
	static final int NORMAL = 16, SLOWEST = 20, FASTEST = 2;
	static final Codec<Parcel> CODEC = RecordCodecBuilder.create(i -> i.group(
		ItemVariant.CODEC.optionalFieldOf("item", ItemVariant.blank()).forGetter(p -> p.item),
		FluidVariant.CODEC.optionalFieldOf("fluid", FluidVariant.blank()).forGetter(p -> p.fluid),
		Codec.LONG.fieldOf("amount").forGetter(p -> p.amount),
		Direction.CODEC.optionalFieldOf("from").forGetter(p -> Optional.ofNullable(p.from)),
		Direction.CODEC.optionalFieldOf("to").forGetter(p -> Optional.ofNullable(p.to)),
		Codec.INT.fieldOf("progress").forGetter(p -> p.progress),
		Codec.INT.fieldOf("speed").forGetter(p -> p.speed),
		GlobalPos.CODEC.optionalFieldOf("target").forGetter(p -> Optional.ofNullable(p.target))
	).apply(i, (item, fluid, amount, from, to, progress, speed, target) -> {
		Parcel p = new Parcel(item, fluid, amount);
		p.from = from.orElse(null);
		p.to = to.orElse(null);
		p.progress = progress;
		p.speed = Math.clamp(speed, FASTEST, SLOWEST);
		p.target = target.orElse(null);
		return p;
	}));

	private static int last;

	/** The same in every pipe that it passes, until the world is closed. */
	public int id = ++last;
	public final ItemVariant item;
	public final FluidVariant fluid;
	public long amount;
	/** The side where it came in, or null if it was made here. */
	public @Nullable Direction from;
	/** The side where it goes out, or null as long as it doesn't know. */
	public @Nullable Direction to;
	/** How many ticks it has been in this pipe, and how many it takes. */
	public int progress, speed = NORMAL;
	/** Whether it waits at the end for room. */
	public boolean held;
	/** Whether it was put in by someone who is not done yet, and has to be looked at on the next tick. */
	boolean fresh;
	/** Where the network sends it. */
	@Nullable GlobalPos target;

	public Parcel(ItemVariant item, FluidVariant fluid, long amount) {
		this.item = item;
		this.fluid = fluid;
		this.amount = amount;
	}

	static Parcel of(ItemVariant item, long amount) {
		return new Parcel(item, FluidVariant.blank(), amount);
	}

	static Parcel of(FluidVariant fluid, long amount) {
		return new Parcel(ItemVariant.blank(), fluid, amount);
	}

	boolean same(Parcel other) {
		return item.equals(other.item) && fluid.equals(other.fluid);
	}
}
