package net.livingseasons.client.runes;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** A rune or a spark that drifts up, sways a little and fades. It glows in the dark. */
final class RuneParticle extends SingleQuadParticle {
	private final float sway;
	private final float full;
	private final boolean flicker;

	private RuneParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, ColorParticleOption color, SpriteSet sprites, RandomSource random, boolean mote) {
		super(level, x, y, z, sprites.get(random));
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		friction = 0.94f;
		gravity = -0.004f;
		hasPhysics = false;
		sway = random.nextFloat() * Mth.TWO_PI;
		flicker = mote;
		full = mote ? 0.05f + random.nextFloat() * 0.04f : 0.1f + random.nextFloat() * 0.05f;
		quadSize = full;
		lifetime = mote ? 25 + random.nextInt(25) : 35 + random.nextInt(25);
		// Some are nearly white, as if they were hotter.
		float white = random.nextFloat() * 0.45f;
		setColor(Mth.lerp(white, color.getRed(), 1f), Mth.lerp(white, color.getGreen(), 1f), Mth.lerp(white, color.getBlue(), 1f));
		setAlpha(0f);
	}

	@Override
	public void tick() {
		super.tick();
		float t = age / (float) lifetime;
		setAlpha(Math.min(1f, Math.min(t * 6f, (1f - t) * 2.2f)) * (flicker && random.nextInt(5) == 0 ? 0.55f : 1f));
		quadSize = full * (1f - t * t * 0.5f);
		xd += Math.sin(age * 0.18 + sway) * 0.0009;
		zd += Math.cos(age * 0.18 + sway) * 0.0009;
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}

	@Override
	public int getLightCoords(float partial) {
		return 15728880;
	}

	record Provider(SpriteSet sprites, boolean mote) implements ParticleProvider<ColorParticleOption> {
		@Override
		public Particle createParticle(ColorParticleOption color, ClientLevel level, double x, double y, double z, double xd, double yd, double zd, RandomSource random) {
			return new RuneParticle(level, x, y, z, xd, yd, zd, color, sprites, random, mote);
		}
	}
}
