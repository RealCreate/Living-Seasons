package net.livingseasons.client.runes;

import com.mojang.serialization.MapCodec;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The color in which runes glow: green in spring, gold in summer, orange in fall and pale blue in winter. */
public final class SeasonLight implements ItemTintSource {
	static final MapCodec<SeasonLight> CODEC = MapCodec.unit(SeasonLight::new);
	private static final int[] COLORS = {0xFF6CF27A, 0xFFFFD640, 0xFFFF7E30, 0xFF86DCFF};

	/** The color now. It changes over the last tenth of a season. */
	static int color() {
		int season = SeasonClock.season().ordinal();
		float turn = Math.max(0f, SeasonClock.seasonProgress() - 0.9f) * 10f;
		return ARGB.srgbLerp(turn, COLORS[season], COLORS[(season + 1) % 4]);
	}

	@Override
	public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
		return color();
	}

	@Override
	public MapCodec<SeasonLight> type() {
		return CODEC;
	}
}
