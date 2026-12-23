package net.livingseasons.compat;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.end.EndLand;
import net.minecraft.util.Interval;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * The shape of our End, see {@link EndLand}.
 *
 * @param part whether this is the rock itself or the number that picks the biome
 * @param middle what lies in the middle of the End: the game's own density, with the dragon's island in it
 */
public record EndLandFunction(Part part, DensityFunction middle) implements DensityFunction {
	public static final MapCodec<EndLandFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			StringRepresentable.fromEnum(Part::values).fieldOf("part").forGetter(EndLandFunction::part),
			DensityFunction.CODEC.fieldOf("middle").forGetter(EndLandFunction::middle)).apply(i, EndLandFunction::new));
	/** Up to here everything is the game's own. Its island ends far inside of this and ours begin outside of it. */
	private static final int MIDDLE = 600;

	public enum Part implements StringRepresentable {
		ROCK("rock"), LAND("land");

		private final String name;

		Part(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	private static EndLand cached;

	/** The islands of a world. The same for its terrain, plants and buildings. */
	public static EndLand land(RandomState random) {
		return land(random.getOrCreateRandomFactory(LivingSeasons.id("end_land")).at(0, 0, 0).nextLong());
	}

	private static synchronized EndLand land(long seed) {
		if (cached == null || cached.seed() != seed) {
			cached = new EndLand(seed);
		}
		return cached;
	}

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		return new Sampler(part, middle.compileSampler(context), land(context.createRandom(LivingSeasons.id("end_land")).forkPositional().at(0, 0, 0).nextLong()));
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		DensityFunction m = rule.rewrite(middle);
		return m == middle ? this : new EndLandFunction(part, m);
	}

	@Override
	public Interval range() {
		return part == Part.LAND ? Interval.of(-1f, 1f) : Interval.encapsulating(middle.range(), Interval.of(-1f, 1f));
	}

	@Override
	public int domainAxes() {
		return part == Part.LAND ? AXIS_X | AXIS_Z : ALL_AXES;
	}

	@Override
	public MapCodec<EndLandFunction> codec() {
		return CODEC;
	}

	private record Sampler(Part part, DensitySampler middle, EndLand land) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			if (part == Part.ROCK && inside(volume.minBlockX(), volume.minBlockZ()) && inside(volume.maxBlockX(), volume.maxBlockZ())
					&& inside(volume.minBlockX(), volume.maxBlockZ()) && inside(volume.maxBlockX(), volume.minBlockZ())) {
				middle.sampleVolume(context, out, volume);
				return;
			}
			for (int i = 0; i < volume.sizeX(); i++) {
				int x = volume.blockX(i);
				for (int j = 0; j < volume.sizeZ(); j++) {
					int z = volume.blockZ(j);
					boolean inside = inside(x, z);
					EndLand.Column column = part == Part.LAND || inside ? null : land.column(x, z);
					float same = part == Part.LAND ? number(x, z) : 0;
					for (int k = 0; k < volume.sizeY(); k++) {
						out.set(volume.indexUnchecked(i, k, j), part == Part.LAND ? same : inside ? middle.sampleValue(context, x, volume.blockY(k), z)
								: rock(land.density(column, x, volume.blockY(k), z)));
					}
				}
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			if (part == Part.LAND) {
				return number(x, z);
			}
			return inside(x, z) ? middle.sampleValue(context, x, y, z) : rock(land.density(land.column(x, z), x, y, z));
		}

		/** The game places blocks where this is above 0. */
		private static float rock(double depth) {
			return (float) Math.clamp(depth / 12, -1, 1);
		}

		private static boolean inside(int x, int z) {
			return (long) x * x + (long) z * z < (long) MIDDLE * MIDDLE;
		}

		/** -1 for the middle of the End, then one step of a tenth for each land. */
		private float number(int x, int z) {
			return inside(x, z) ? -1 : land.region(x, z).ordinal() * 0.1f;
		}
	}
}
