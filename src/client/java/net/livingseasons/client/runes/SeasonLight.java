package net.livingseasons.client.runes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The colors in which runes glow: green in spring, gold in summer, orange in fall and pale blue in winter.
 *
 * @param tone {@link #DEEP}, {@link #MAIN} or {@link #LIGHT}. Each rune is made of all three, like worked gold.
 */
public record SeasonLight(int tone) implements ItemTintSource {
	static final int DEEP = 0, MAIN = 1, LIGHT = 2;
	static final MapCodec<SeasonLight> CODEC = Codec.intRange(DEEP, LIGHT).optionalFieldOf("tone", MAIN).xmap(SeasonLight::new, SeasonLight::tone);
	private static final int[][] COLORS = {
		{0xFF22A85C, 0xFFE2851A, 0xFFCE3F1C, 0xFF3F90E6},
		{0xFF5EEA72, 0xFFFFC92E, 0xFFFF7E30, 0xFF7ED8FF},
		{0xFFD2FFB4, 0xFFFFF3B0, 0xFFFFC878, 0xFFE6FBFF}};

	/** The main color now. */
	static int color() {
		return color(MAIN);
	}

	/** The color now. It changes over the last tenth of a season. */
	static int color(int tone) {
		int season = SeasonClock.season().ordinal();
		float turn = Math.max(0f, SeasonClock.seasonProgress() - 0.9f) * 10f;
		return ARGB.srgbLerp(turn, COLORS[tone][season], COLORS[tone][(season + 1) % 4]);
	}

	@Override
	public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
		return color(tone);
	}

	@Override
	public MapCodec<SeasonLight> type() {
		return CODEC;
	}
}
