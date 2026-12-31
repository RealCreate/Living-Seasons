package net.livingseasons.halls;

import net.livingseasons.bosses.BossKind;
import net.livingseasons.season.Season;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/** The four houses that once closed the stones, each with a hall of its own, and the place where they did it. */
public enum House implements StringRepresentable {
	THORN(BossKind.THORN_STAG, 0x6CAB4A, 0xF7A8CB, DyeColor.GREEN),
	CINDER(BossKind.CINDER_GIANT, 0xFF7A18, 0xFFD84A, DyeColor.ORANGE),
	HOLLOW(BossKind.HOLLOW_REAPER, 0x9A4DFF, 0xE2912A, DyeColor.PURPLE),
	FROST(BossKind.FROST_MATRIARCH, 0x98D6F4, 0xFFFFFF, DyeColor.LIGHT_BLUE),
	/** Deep under the ground, where all four stood together. */
	CLOSED(null, 0xE8D8A0, 0x7F6BFF, DyeColor.BLACK);

	/** The four that have a season. */
	public static final House[] FOUR = {THORN, CINDER, HOLLOW, FROST};

	public final String id = name().toLowerCase(Locale.ROOT);
	/** The season boss whose things lie in its chests. */
	public final @Nullable BossKind beast;
	public final int color, second;
	public final DyeColor dye;

	House(@Nullable BossKind beast, int color, int second, DyeColor dye) {
		this.beast = beast;
		this.color = color;
		this.second = second;
		this.dye = dye;
	}

	public @Nullable Season season() {
		return beast == null ? null : beast.season;
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
