package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Dragons;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** A piece of a dragon's breath. Fire swells and cools from white over the dragon's color to dark, sparks fall, smoke rises. */
final class BreathParticle extends SingleQuadParticle {
	private enum Layers { FIRE, SPARK, SMOKE }

	private final Layers kind;
	private final SpriteSet sprites;
	private final float red;
	private final float green;
	private final float blue;
	private final float full;
	private final float spin;

	private BreathParticle(Layers kind, ClientLevel level, double x, double y, double z, double xd, double yd, double zd, ColorParticleOption color, SpriteSet sprites, RandomSource random) {
		super(level, x, y, z, sprites.first());
		this.sprites = sprites;
		this.kind = kind;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		// No two puffs quite alike, so that the flame has depth.
		float shade = kind == Layers.SPARK ? 1 : 0.78f + random.nextFloat() * 0.22f;
		red = color.getRed() * shade;
		green = color.getGreen() * shade;
		blue = color.getBlue() * shade;
		roll = oRoll = random.nextInt(4) * Mth.HALF_PI;
		spin = (random.nextFloat() - 0.5f) * 0.12f;
		setSize(0.15f, 0.15f);
		switch (kind) {
			case FIRE -> {
				friction = 0.9f;
				gravity = -0.02f;
				// The fire of the elder dragon is larger. How much is in what would be the alpha of its color, see ElderDragon.puff.
				full = (0.5f + random.nextFloat() * 0.5f) * (1 + (1 - color.getAlpha()) * 4);
				lifetime = 15 + random.nextInt(9);
			}
			case SPARK -> {
				friction = 0.93f;
				gravity = 0.25f;
				full = 0.05f + random.nextFloat() * 0.06f;
				lifetime = 18 + random.nextInt(22);
			}
			default -> {
				friction = 0.95f;
				gravity = -0.03f;
				full = 0.4f + random.nextFloat() * 0.5f;
				lifetime = 35 + random.nextInt(30);
			}
		}
		paint();
	}

	@Override
	public void tick() {
		super.tick();
		oRoll = roll;
		if (kind != Layers.SPARK) {
			roll += spin;
		}
		paint();
	}

	private void paint() {
		float t = Math.min(1, age / (float) lifetime);
		switch (kind) {
			case FIRE -> {
				quadSize = full * (0.24f + 0.76f * Mth.sqrt(t));
				// White hot at first, then its color, and dark at the end.
				float white = Math.max(0, 0.25f - t * 2);
				float dark = t < 0.55f ? 1 : 1 - (t - 0.55f) * 1.3f;
				setColor(Mth.lerp(white, red, 1) * dark, Mth.lerp(white, green, 1) * dark, Mth.lerp(white, blue, 1) * dark);
				tatter(t < 0.35f ? 0 : (t - 0.35f) / 0.65f);
			}
			case SPARK -> {
				quadSize = full * (1 - t * 0.6f);
				float white = 0.75f * (1 - t);
				setColor(Mth.lerp(white, red, 1), Mth.lerp(white, green, 1), Mth.lerp(white, blue, 1));
			}
			default -> {
				quadSize = full * (0.4f + 0.9f * t);
				setColor(red, green, blue);
				tatter(0.25f + 0.75f * t);
			}
		}
	}

	/** From a whole cloud at 0 to the last scraps at 1. */
	private void tatter(float gone) {
		setSprite(sprites.get(Math.round(gone * 100), 100));
	}

	@Override
	protected Layer getLayer() {
		return Layer.OPAQUE;
	}

	@Override
	public int getLightCoords(float partial) {
		return kind == Layers.SMOKE ? super.getLightCoords(partial) : 15728880;
	}

	static void init() {
		ParticleProviderRegistry.getInstance().register(Dragons.FIRE, sprites -> new Provider(Layers.FIRE, sprites));
		ParticleProviderRegistry.getInstance().register(Dragons.SPARK, sprites -> new Provider(Layers.SPARK, sprites));
		ParticleProviderRegistry.getInstance().register(Dragons.SMOKE, sprites -> new Provider(Layers.SMOKE, sprites));
	}

	private record Provider(Layers kind, SpriteSet sprites) implements ParticleProvider<ColorParticleOption> {
		@Override
		public Particle createParticle(ColorParticleOption color, ClientLevel level, double x, double y, double z, double xd, double yd, double zd, RandomSource random) {
			return new BreathParticle(kind, level, x, y, z, xd, yd, zd, color, sprites, random);
		}
	}
}
