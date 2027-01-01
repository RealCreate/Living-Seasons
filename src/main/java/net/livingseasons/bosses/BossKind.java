package net.livingseasons.bosses;

import net.livingseasons.season.Season;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

/** The four beasts of the old houses. Each wakes only in its own season. */
public enum BossKind {
	THORN_STAG("thorn_stag", Season.SPRING, 0x8fe05a, 0xf7a8cb, BossEvent.BossBarColor.GREEN, ParticleTypes.CHERRY_LEAVES),
	CINDER_GIANT("cinder_giant", Season.SUMMER, 0xff8a1e, 0xffe27a, BossEvent.BossBarColor.RED, ParticleTypes.FLAME),
	/** The Harvestwing, which took over the id of the Hollow Reaper. */
	HOLLOW_REAPER("hollow_reaper", Season.FALL, 0xffc23c, 0xd8561a, BossEvent.BossBarColor.YELLOW, ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFFE0701E)),
	FROST_MATRIARCH("frost_matriarch", Season.WINTER, 0x86cdf3, 0xffffff, BossEvent.BossBarColor.BLUE, ParticleTypes.SNOWFLAKE);

	public final String id;
	public final Season season;
	/** The color of its warnings on the ground, and the one that mixes with it. */
	public final int color, second;
	final BossEvent.BossBarColor bar;
	final ParticleOptions spark;

	BossKind(String id, Season season, int color, int second, BossEvent.BossBarColor bar, ParticleOptions spark) {
		this.id = id;
		this.season = season;
		this.color = color;
		this.second = second;
		this.bar = bar;
		this.spark = spark;
	}

	public Component title() {
		return Component.translatable("entity.livingseasons." + id);
	}

	public static BossKind of(Season season) {
		return values()[season.ordinal()];
	}
}
