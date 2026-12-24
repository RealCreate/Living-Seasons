package net.livingseasons.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.nether.NetherNoise;
import net.livingseasons.worldgen.relief.Relief;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Gullies, ledges and rough ground on hillsides, see {@link Relief}. For terrain_v2.py.
 *
 * @param bumps false for the height of the land with all that, true for what to add to the density of each block so that the steps
 *              of a slope are uneven. The land is then the finished one.
 * @param strength 1 for gullies as deep as {@link Relief} makes them, less for shallower ones
 * @param land the height of the land in vanilla's offset unit
 * @param valley how far up the valley of a river a place is, see {@link RiverFunction}
 * @param built what volcanoes add to the land, in the same unit. They have a shape of their own that stays.
 */
public record ReliefFunction(boolean bumps, double strength, DensityFunction land, DensityFunction valley, DensityFunction built) implements DensityFunction {
	public static final MapCodec<ReliefFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.BOOL.optionalFieldOf("bumps", false).forGetter(ReliefFunction::bumps),
			Codec.DOUBLE.fieldOf("strength").forGetter(ReliefFunction::strength),
			DensityFunction.CODEC.fieldOf("land").forGetter(ReliefFunction::land),
			DensityFunction.CODEC.fieldOf("valley").forGetter(ReliefFunction::valley),
			DensityFunction.CODEC.fieldOf("built").forGetter(ReliefFunction::built)).apply(i, ReliefFunction::new));
	/** Above any ground, in offset units. */
	private static final float MOST = 0.6F;

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		DensitySampler in = land.compileSampler(context);
		long seed = context.createRandom(LivingSeasons.id("relief")).nextLong();
		// This reads spots outside the chunk that is being made, so it gets a context of its own.
		Relief relief = new Relief(seed, (x, z) -> blocks(in.sampleValue(SamplerContext.builder().enableCaches().build(), x, 0, z)));
		return new Sampler(bumps, strength, relief, in, valley.compileSampler(context), built.compileSampler(context));
	}

	private static double blocks(double offset) {
		return 128 + 128 * offset;
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		DensityFunction l = rule.rewrite(land), v = rule.rewrite(valley), b = rule.rewrite(built);
		return l == land && v == valley && b == built ? this : new ReliefFunction(bumps, strength, l, v, b);
	}

	@Override
	public Interval range() {
		if (bumps) {
			return Interval.of(-MOST, MOST);
		}
		Interval range = land.range();
		return Interval.of(range.min() - MOST, range.max() + MOST);
	}

	@Override
	public int domainAxes() {
		return bumps ? ALL_AXES : land.domainAxes() | AXIS_X | AXIS_Z;
	}

	@Override
	public MapCodec<ReliefFunction> codec() {
		return CODEC;
	}

	private record Sampler(boolean bumps, double strength, Relief relief, DensitySampler land, DensitySampler valley, DensitySampler built) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			if (bumps) {
				sampleBumps(context, out, volume);
				return;
			}
			land.sampleVolume(context, out, volume);
			for (int i = 0; i < volume.sizeX(); i++) {
				for (int j = 0; j < volume.sizeZ(); j++) {
					// The land is the same at every height.
					float change = change(context, volume.blockX(i), volume.blockZ(j), out.get(volume.indexUnchecked(i, 0, j)));
					for (int k = 0; k < volume.sizeY(); k++) {
						int index = volume.indexUnchecked(i, k, j);
						out.set(index, out.get(index) + change);
					}
				}
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			// Chunks are made in volumes. Who asks for one block, such as a road that looks for its way, wants the lie of the land.
			if (bumps) {
				return 0;
			}
			float value = land.sampleValue(context, x, y, z);
			return value + change(context, x, z, value);
		}

		private float change(SamplerContext context, int x, int z, float value) {
			double height = blocks(value);
			if (height < Relief.LOW) {
				return 0;
			}
			return (float) (strength * relief.at(x, z, height, room(context, x, z)) / 128);
		}

		private double room(SamplerContext context, int x, int z) {
			return NetherNoise.step(0.06, 0.3, valley.sampleValue(context, x, 0, z)) * (1 - NetherNoise.step(1, 6, Math.abs(128 * built.sampleValue(context, x, 0, z))));
		}

		private void sampleBumps(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			for (int i = 0; i < volume.sizeX(); i++) {
				for (int j = 0; j < volume.sizeZ(); j++) {
					int x = volume.blockX(i), z = volume.blockZ(j);
					double height = blocks(land.sampleValue(context, x, 0, z)), bump = bump(context, x, z, height);
					for (int k = 0; k < volume.sizeY(); k++) {
						out.set(volume.indexUnchecked(i, k, j), (float) Relief.density(bump, volume.blockY(k) - height));
					}
				}
			}
		}

		private double bump(SamplerContext context, int x, int z, double height) {
			return height < Relief.LOW ? 0 : relief.bump(x, z, height, room(context, x, z));
		}
	}
}
