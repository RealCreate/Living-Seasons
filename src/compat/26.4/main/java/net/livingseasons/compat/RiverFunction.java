package net.livingseasons.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.rivers.RiverNetwork;
import java.util.Optional;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * How far up the valley of a river a place is, see {@link RiverNetwork#valley}. For terrain_v2.py.
 */
public record RiverFunction(DensityFunction continents, double spacing, double reach, double width, double springs, Optional<DensityFunction> mountains, boolean lookup) implements DensityFunction {
	public static final MapCodec<RiverFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			DensityFunction.CODEC.fieldOf("continents").forGetter(RiverFunction::continents),
			Codec.DOUBLE.fieldOf("spacing").forGetter(RiverFunction::spacing),
			Codec.DOUBLE.fieldOf("reach").forGetter(RiverFunction::reach),
			Codec.DOUBLE.fieldOf("width").forGetter(RiverFunction::width),
			Codec.DOUBLE.fieldOf("springs").forGetter(RiverFunction::springs),
			DensityFunction.CODEC.optionalFieldOf("mountains").forGetter(RiverFunction::mountains)).apply(i, (c, s, r, w, p, m) -> new RiverFunction(c, s, r, w, p, m, false)));

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		DensitySampler in = continents.compileSampler(context);
		long seed = context.createRandom(LivingSeasons.id("rivers")).nextLong();
		// This reads spots far away from the chunk that is being made, so it gets a context of its own.
		DensitySampler high = mountains.map(m -> m.compileSampler(context)).orElse(null);
		return new Sampler(new RiverNetwork(seed, spacing, reach, width, springs,
				(x, z) -> in.sampleValue(SamplerContext.builder().enableCaches().build(), x, 0, z),
				high == null ? null : (x, z) -> 128 * high.sampleValue(SamplerContext.builder().enableCaches().build(), x, 0, z)));
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		DensityFunction in = rule.rewrite(continents);
		Optional<DensityFunction> high = mountains.map(rule::rewrite);
		return in == continents && high.orElse(null) == mountains.orElse(null) ? this : new RiverFunction(in, spacing, reach, width, springs, high, lookup);
	}

	@Override
	public Interval range() {
		return Interval.of(0, 2);
	}

	@Override
	public int domainAxes() {
		return lookup ? ALL_AXES : AXIS_X | AXIS_Z;
	}

	/** The same rivers, for asking where they are, see {@link VolcanoFunction#forLookup}. */
	RiverFunction forLookup() {
		return new RiverFunction(continents, spacing, reach, width, springs, mountains, true);
	}

	@Override
	public MapCodec<RiverFunction> codec() {
		return CODEC;
	}

	record Sampler(RiverNetwork rivers) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			for (int i = 0; i < volume.sizeX(); i++) {
				for (int j = 0; j < volume.sizeZ(); j++) {
					float value = (float) rivers.valley(volume.blockX(i), volume.blockZ(j));
					for (int k = 0; k < volume.sizeY(); k++) {
						out.set(volume.indexUnchecked(i, k, j), value);
					}
				}
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			return (float) rivers.valley(x, z);
		}
	}
}
