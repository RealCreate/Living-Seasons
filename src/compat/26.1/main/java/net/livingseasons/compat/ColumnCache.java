package net.livingseasons.compat;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

import java.lang.ref.WeakReference;

import net.livingseasons.LivingSeasons;

/**
 * Remembers the last values of a terrain function that is the same all the way down a column.
 *
 * <p>These versions only cache terrain functions while a chunk is being made. Anything else that asks for a biome, such as
 * the search for places for 128 strongholds when a world is created, works every layer of our land out again for each use
 * of it, which took about a minute. From 26.3 the game does this by itself.
 */
public final class ColumnCache implements DensityFunction {
	private static final KeyDispatchDataCodec<ColumnCache> CODEC = KeyDispatchDataCodec.of(
			DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").xmap(ColumnCache::new, c -> c.input));
	private static final int SLOTS = 64;

	/** Immutable, so threads can share the slots: at worst one of them works a value out again. */
	private record Entry(int x, int z, double value) {
	}

	/** The last copy made of this function, and for whom. Weak, so it doesn't keep finished chunks in memory. */
	private record Mapped(WeakReference<Visitor> visitor, WeakReference<DensityFunction> result) {
	}

	private final DensityFunction input;
	private final ThreadLocal<Mapped> mapped = new ThreadLocal<>();
	private final int hash;
	private final Entry[] slots = new Entry[SLOTS];

	private ColumnCache(DensityFunction input) {
		this.input = input;
		this.hash = input.hashCode() * 31 + 7;
	}

	public static void register() {
		MapCodec<ColumnCache> codec = CODEC.codec();
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("column_cache"), codec);
	}

	@Override
	public double compute(FunctionContext context) {
		int x = context.blockX(), z = context.blockZ();
		int slot = (x * 0x9E3779B1 ^ z * 0x85EBCA77) >>> 26;
		Entry entry = slots[slot];
		if (entry == null || entry.x != x || entry.z != z) {
			entry = new Entry(x, z, input.compute(context));
			slots[slot] = entry;
		}
		return entry.value;
	}

	@Override
	public void fillArray(double[] output, ContextProvider contexts) {
		contexts.fillAllDirectly(output, this);
	}

	/**
	 * The game copies the whole terrain for every chunk and for every height it looks up. Many layers use the same layers
	 * below them, so each one is copied once and shared. Otherwise the work doubles with every layer.
	 */
	@Override
	public DensityFunction mapAll(Visitor visitor) {
		Mapped last = mapped.get();
		DensityFunction result = last != null && last.visitor.get() == visitor ? last.result.get() : null;
		if (result == null) {
			result = visitor.apply(new ColumnCache(input.mapAll(visitor)));
			mapped.set(new Mapped(new WeakReference<>(visitor), new WeakReference<>(result)));
		}
		return result;
	}

	@Override
	public double minValue() {
		return input.minValue();
	}

	@Override
	public double maxValue() {
		return input.maxValue();
	}

	@Override
	public KeyDispatchDataCodec<? extends DensityFunction> codec() {
		return CODEC;
	}

	@Override
	public boolean equals(Object other) {
		return this == other || other instanceof ColumnCache c && c.hash == hash && c.input.equals(input);
	}

	@Override
	public int hashCode() {
		return hash;
	}
}
