package net.livingseasons.compat;

import com.mojang.serialization.MapCodec;
import net.livingseasons.mixin.compat.LegacyRandomSourceAccessor;
import net.livingseasons.worldgen.nether.NetherLand;
import net.livingseasons.yungs.Yungs;
import net.minecraft.util.Interval;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Hands the shape and climate of {@link NetherLand} to the generator, see tools/worldgen/nether.py. */
public record NetherFunction(Part part) implements DensityFunction {
	public static final MapCodec<NetherFunction> CODEC = StringRepresentable.fromEnum(Part::values).fieldOf("part").xmap(NetherFunction::new, NetherFunction::part);

	public enum Part implements StringRepresentable {
		DENSITY("density"), HEAT("heat"), DAMP("damp"), STRANGE("strange"), RARE("rare"), LAKE("lake");

		private final String name;

		Part(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}

		double of(NetherLand.Column c) {
			return switch (this) {
				case HEAT -> c.heat();
				case DAMP -> c.damp();
				case STRANGE -> c.strange();
				case RARE -> c.rare();
				case LAKE -> c.lake();
				case DENSITY -> throw new IllegalStateException();
			};
		}
	}

	@Override
	@SuppressWarnings("deprecation")
	public DensitySampler compileSampler(CompileContext context) {
		// The game starts this one from the world's own seed, and fortresses are placed by its lower 48 bits.
		long scrambled = ((LegacyRandomSourceAccessor) context.createEndIslandRandom()).livingseasons$seed().get();
		return new Sampler(part, NetherLand.of(scrambled ^ 0x5DEECE66DL, Yungs.has(Yungs.FORTRESSES)));
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		return this;
	}

	@Override
	public Interval range() {
		return Interval.of(-1.5f, 1.5f);
	}

	@Override
	public int domainAxes() {
		return part == Part.DENSITY ? ALL_AXES : AXIS_X | AXIS_Z;
	}

	@Override
	public MapCodec<NetherFunction> codec() {
		return CODEC;
	}

	private record Sampler(Part part, NetherLand land) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			double[] layers = new double[NetherLand.LAYERS];
			for (int i = 0; i < volume.sizeX(); i++) {
				for (int j = 0; j < volume.sizeZ(); j++) {
					NetherLand.Column column = land.column(volume.blockX(i), volume.blockZ(j));
					if (part == Part.DENSITY) {
						land.densities(column, layers);
					}
					for (int k = 0; k < volume.sizeY(); k++) {
						out.set(volume.indexUnchecked(i, k, j), (float) (part == Part.DENSITY ? NetherLand.between(layers, volume.blockY(k)) : part.of(column)));
					}
				}
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			NetherLand.Column column = land.column(x, z);
			if (part != Part.DENSITY) {
				return (float) part.of(column);
			}
			double[] layers = new double[NetherLand.LAYERS];
			land.densities(column, layers);
			return (float) NetherLand.between(layers, y);
		}
	}
}
