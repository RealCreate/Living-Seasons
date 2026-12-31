package net.livingseasons.client.carving;

import com.mojang.serialization.MapCodec;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.RuneItem;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Which rune stands for an enchantment, and its color: one color for weapons, one for armor, and so on. */
public final class RuneLook {
	private static final int GLYPHS = 24;
	private static final Map<String, int[]> LOOKS = new HashMap<>();

	static {
		family(0xFFF0604C, "sharpness", "smite", "bane_of_arthropods", "knockback", "sweeping_edge", "looting", "density", "breach", "wind_burst", "lunge");
		family(0xFFFF9A38, "fire_aspect", "flame");
		family(0xFF86D858, "power", "punch", "infinity", "multishot", "piercing", "quick_charge");
		family(0xFF6CB4F8, "protection", "fire_protection", "blast_protection", "projectile_protection", "feather_falling", "thorns", "soul_speed", "swift_sneak");
		family(0xFF52DCC8, "respiration", "aqua_affinity", "depth_strider", "frost_walker", "impaling", "loyalty", "riptide", "channeling", "luck_of_the_sea", "lure");
		family(0xFFF6CC50, "efficiency", "fortune", "silk_touch");
		family(0xFFCC8CFC, "unbreaking", "mending");
		// The legendary runes of the season bosses, in the colors of their seasons.
		family(0xFFA6F06A, "bramble", "second_spring");
		family(0xFFFF7A1E, "eruption", "ember_skin");
		family(0xFFB266FF, "harvest", "fading");
		family(0xFF9BE4FF, "rime", "ice_shell");
	}

	private RuneLook() {
	}

	private static void family(int color, String... names) {
		for (String name : names) {
			// Counted on through the families, so that neighbours in a list differ in shape too.
			LOOKS.put(name, new int[]{LOOKS.size() * 7 % GLYPHS, color});
		}
	}

	private static int[] of(ItemStack stack) {
		Holder<Enchantment> rune = RuneItem.rune(stack);
		String name = rune == null ? "" : rune.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		int[] look = LOOKS.get(name);
		return look != null ? look : new int[]{Math.floorMod(name.hashCode(), GLYPHS), 0xFFE8E0F8};
	}

	static void init() {
		Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, LivingSeasons.id("rune"), Color.CODEC);
		Registry.register(BuiltInClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, LivingSeasons.id("rune"), Shape.CODEC);
	}

	public record Color() implements ItemTintSource {
		static final MapCodec<Color> CODEC = MapCodec.unit(new Color());

		@Override
		public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
			return of(stack)[1];
		}

		@Override
		public MapCodec<Color> type() {
			return CODEC;
		}
	}

	public record Shape() implements RangeSelectItemModelProperty {
		static final MapCodec<Shape> CODEC = MapCodec.unit(new Shape());

		@Override
		public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
			return of(stack)[0];
		}

		@Override
		public MapCodec<Shape> type() {
			return CODEC;
		}
	}
}
