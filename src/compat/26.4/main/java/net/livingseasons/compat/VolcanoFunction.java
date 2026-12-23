package net.livingseasons.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.volcano.Volcano;
import net.livingseasons.worldgen.volcano.VolcanoShape;
import net.livingseasons.worldgen.volcano.Volcanoes;
import net.minecraft.util.Interval;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Puts volcanoes into a function of the terrain (see terrain_v2.py). In worlds without them it is not there at all: the
 * terrain gets the input itself, so worlds that were made before volcanoes existed stay exactly as they were.
 *
 * @param input what the function is without volcanoes
 * @param land height of the land without volcanoes, in vanilla's offset unit
 * @param valley 0 in the middle of a valley, growing to about 1 between two of them
 */
public record VolcanoFunction(VolcanoShape.Part part, DensityFunction input, DensityFunction land, DensityFunction valley, DensityFunction continents)
		implements DensityFunction {
	public static final MapCodec<VolcanoFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			StringRepresentable.fromEnum(VolcanoShape.Part::values).fieldOf("part").forGetter(VolcanoFunction::part),
			DensityFunction.CODEC.fieldOf("input").forGetter(VolcanoFunction::input),
			DensityFunction.CODEC.fieldOf("land").forGetter(VolcanoFunction::land),
			DensityFunction.CODEC.fieldOf("valley").forGetter(VolcanoFunction::valley),
			DensityFunction.CODEC.fieldOf("continents").forGetter(VolcanoFunction::continents)).apply(i, VolcanoFunction::new));

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		DensitySampler in = input.compileSampler(context);
		double chance = Volcanoes.chance();
		if (chance <= 0) {
			return in;
		}
		DensitySampler height = land.compileSampler(context), side = valley.compileSampler(context), inland = continents.compileSampler(context);
		long seed = context.createRandom(LivingSeasons.id("volcano")).nextLong();
		// These read spots far away from the chunk that is being made, so they get a context of their own.
		Volcanoes volcanoes = new Volcanoes(seed, chance, (x, z) -> {
			SamplerContext own = SamplerContext.builder().enableCaches().build();
			return new double[] {VolcanoShape.blocks(height.sampleValue(own, x, 0, z)), side.sampleValue(own, x, 0, z), inland.sampleValue(own, x, 0, z)};
		});
		return new Sampler(part, in, height, volcanoes);
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		DensityFunction in = rule.rewrite(input), l = rule.rewrite(land), v = rule.rewrite(valley), c = rule.rewrite(continents);
		return in == input && l == land && v == valley && c == continents ? this : new VolcanoFunction(part, in, l, v, c);
	}

	@Override
	public Interval range() {
		return Interval.encapsulating(input.range(), Interval.of((float) part.min, (float) part.max));
	}

	@Override
	public int domainAxes() {
		return part == VolcanoShape.Part.LOOKUP ? ALL_AXES : input.domainAxes() | AXIS_X | AXIS_Z;
	}

	/**
	 * The same volcanoes, for asking where they are instead of for their height. The game wraps functions that are the same at
	 * every y in another one, which would hide the sampler, so this one says it is not.
	 */
	VolcanoFunction forLookup() {
		return new VolcanoFunction(VolcanoShape.Part.LOOKUP, input, land, valley, continents);
	}

	@Override
	public MapCodec<VolcanoFunction> codec() {
		return CODEC;
	}

	/** Also tells the feature that paints the ground where the volcanoes are. */
	public record Sampler(VolcanoShape.Part part, DensitySampler input, DensitySampler land, Volcanoes volcanoes) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			input.sampleVolume(context, out, volume);
			if (!volcanoes.reach(volume.minBlockX(), volume.minBlockZ(), volume.maxBlockX(), volume.maxBlockZ())) {
				return;
			}
			for (int i = 0; i < volume.sizeX(); i++) {
				for (int j = 0; j < volume.sizeZ(); j++) {
					int x = volume.blockX(i), z = volume.blockZ(j);
					Volcano volcano = volcanoes.near(x, z);
					if (volcano == null) {
						continue;
					}
					double ground = VolcanoShape.blocks(land.sampleValue(context, x, 0, z));
					for (int k = 0; k < volume.sizeY(); k++) {
						int index = volume.indexUnchecked(i, k, j);
						out.set(index, (float) VolcanoShape.change(part, volcano, x, z, ground, out.get(index)));
					}
				}
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			float value = input.sampleValue(context, x, y, z);
			Volcano volcano = volcanoes.near(x, z);
			return volcano == null ? value : (float) VolcanoShape.change(part, volcano, x, z, VolcanoShape.blocks(land.sampleValue(context, x, 0, z)), value);
		}
	}
}
