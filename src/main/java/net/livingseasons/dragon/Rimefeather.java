package net.livingseasons.dragon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** A hunter of the snow in white feathers. Nobody hears it fly, monsters hardly notice who sits on it, and its down keeps the cold away. */
public class Rimefeather extends Drake {
	Rimefeather(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	/** Like an owl it sleeps by day. */
	@Override
	protected boolean isBedtime() {
		return !level().isDarkOutside() && !level().isRaining();
	}

	@Override
	protected float flapLoudness() {
		return 0;
	}

	@Override
	public double hides() {
		return 0.25;
	}

	@Override
	public float comfort(float feel) {
		return Math.max(feel, -0.05f);
	}

	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	protected Fire fire() {
		return new Fire(0xffffff, 0xa6e4ff, 0x4f9fe0, 0xe6f6ff, ParticleTypes.SNOWFLAKE, SoundEvents.BREEZE_WHIRL);
	}
}
