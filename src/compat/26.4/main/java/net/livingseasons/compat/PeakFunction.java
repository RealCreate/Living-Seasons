package net.livingseasons.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.peaks.PeakNetwork;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * How high the mountains with pointed summits are at a place, see {@link PeakNetwork#height}. For terrain_v2.py.
 */
public record PeakFunction(DensityFunction mask, double spacing, double foot) implements DensityFunction {
	public static final MapCodec<PeakFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			DensityFunction.CODEC.fieldOf("mask").forGetter(PeakFunction::mask),
			Codec.DOUBLE.fieldOf("spacing").forGetter(PeakFunction::spacing),
			Codec.DOUBLE.fieldOf("foot").forGetter(PeakFunction::foot)).apply(i, PeakFunction::new));

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		DensitySampler in = mask.compileSampler(context);
		long seed = context.createRandom(LivingSeasons.id("peaks")).nextLong();
		// This reads spots far away from the chunk that is being made, so it gets a context of its own.
		return new Sampler(new PeakNetwork(seed, spacing, foot,
				(x, z) -> in.sampleValue(SamplerContext.builder().enableCaches().build(), x, 0, z)));
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		DensityFunction in = rule.rewrite(mask);
		return in == mask ? this : new PeakFunction(in, spacing, foot);
	}

	@Override
	public Interval range() {
		return Interval.of(0, 1.2F);
	}

	@Override
	public int domainAxes() {
		return AXIS_X | AXIS_Z;
	}

	@Override
	public MapCodec<PeakFunction> codec() {
		return CODEC;
	}

	private record Sampler(PeakNetwork peaks) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			for (int i = 0; i < volume.sizeX(); i++) {
				for (int j = 0; j < volume.sizeZ(); j++) {
					float value = (float) peaks.height(volume.blockX(i), volume.blockZ(j));
					for (int k = 0; k < volume.sizeY(); k++) {
						out.set(volume.indexUnchecked(i, k, j), value);
					}
				}
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			return (float) peaks.height(x, z);
		}
	}
}
