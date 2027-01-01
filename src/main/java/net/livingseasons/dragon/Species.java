package net.livingseasons.dragon;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The dragons that live in the wild. Each has a land, a temper, and a use of its own once it trusts you. What makes one
 * of them special is in its own class; the rest is the same for all of them and in {@link Drake}.
 *
 * <p>A new one needs: an entry here, its shape and coats in tools/dragon (build_species.py writes the files), its sounds,
 * and the data files named after it (food, home, mount demand, beast).
 */
public enum Species {
	GALEWING("galewing", Galewing::new, DragonKind.VOID, 0xa9dcf2, Temper.SHY, 4, 90, 8, 0.24, 1.05, 1.7f, 2.4f, "dawn", "cirrus", "storm"),
	RIMEFEATHER("rimefeather", Rimefeather::new, DragonKind.FROST, 0x9fe2ff, Temper.CALM, 4, 110, 9, 0.27, 0.8, 1.7f, 2f, "snow", "dusk", "aurora"),
	ASHMANE("ashmane", Ashmane::new, DragonKind.EMBER, 0xff7a24, Temper.PROUD, 5, 190, 14, 0.27, 0.74, 2.1f, 2.3f, "ash", "obsidian", "gilded"),
	DUNESTRIDER("dunestrider", Dunestrider::new, DragonKind.SUN, 0xffc25a, Temper.SHY, 4, 90, 8, 0.36, 0, 1.5f, 2.3f, "amber", "salt", "canyon"),
	MOSSBACK("mossback", Mossback::new, DragonKind.BLOOM, 0x9fd86a, Temper.CALM, 3, 240, 11, 0.17, 0, 2.5f, 2.1f, "oak", "birch", "slate"),
	DUSKVEIL("duskveil", Duskveil::new, DragonKind.VOID, 0xffc070, Temper.SHY, 4, 95, 10, 0.27, 0.92, 1.7f, 2.1f, "plum", "bark", "moonlit"),
	QUILLCREST("quillcrest", Quillcrest::new, DragonKind.SUN, 0xffb080, Temper.CALM, 4, 150, 10, 0.24, 0.72, 2f, 1.9f, "hazel", "flint", "russet"),
	EMBERLASH("emberlash", Emberlash::new, DragonKind.EMBER, 0xff9838, Temper.PROUD, 5, 160, 12, 0.3, 0.76, 1.8f, 1.5f, "verdigris", "cinnabar", "bluefire"),
	CRAGBACK("cragback", Cragback::new, DragonKind.SOUL, 0x6ce4d4, Temper.CALM, 4, 260, 12, 0.2, 0, 2.2f, 1.9f, "copper", "granite", "geode"),
	TWINREED("twinreed", Twinreed::new, DragonKind.FROST, 0x8cdcff, Temper.CALM, 4, 120, 9, 0.27, 0.85, 1.7f, 2.7f, "apricot", "slateblue", "rosy");

	/** Whether it runs from people, minds its own ways, or wants to be beaten first. */
	public enum Temper {
		SHY, CALM, PROUD
	}

	public final String id;
	/** The hatched kind that it is nearest to. It has the same scales. */
	public final DragonKind near;
	/** The color of its glow. */
	public final int glow;
	public final Temper temper;
	/** So many meals win it over. */
	public final int meals;
	final double health, bite, walk, fly;
	/** The last one is the rare one. */
	public final List<String> coats;
	/** What it likes to eat. */
	public final TagKey<Item> food;
	/** The lands where it lives. */
	public final TagKey<Biome> home;
	/** Its voice: now and then, when it is hurt, and when it shows its strength. */
	public final SoundEvent call, cry, roar;
	private final EntityType<Drake> type;
	private @Nullable Build build;

	private static final class Types {
		static final Map<EntityType<?>, Species> ALL = new IdentityHashMap<>();
	}

	Species(String id, EntityType.EntityFactory<Drake> maker, DragonKind near, int glow, Temper temper, int meals, double health, double bite, double walk, double fly, float wide, float high, String... coats) {
		this.id = id;
		this.near = near;
		this.glow = glow;
		this.temper = temper;
		this.meals = meals;
		this.health = health;
		this.bite = bite;
		this.walk = walk;
		this.fly = fly;
		this.coats = List.of(coats);
		food = TagKey.create(Registries.ITEM, LivingSeasons.id("wild_dragon_food/" + id));
		home = TagKey.create(Registries.BIOME, LivingSeasons.id("wild_dragon_home/" + id));
		call = sound("call", 64);
		cry = sound("cry", 32);
		roar = sound("roar", 72);
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(id));
		EntityType.Builder<Drake> builder = EntityType.Builder.of(maker, MobCategory.MISC).sized(wide, high).eyeHeight(high * 0.86f).noLootTable().clientTrackingRange(16).updateInterval(2);
		if (near == DragonKind.EMBER) {
			builder.fireImmune();
		}
		type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
		Types.ALL.put(type, this);
	}

	private SoundEvent sound(String what, float range) {
		var key = LivingSeasons.id("wild_dragon." + id + "." + what);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createFixedRangeEvent(key, range));
	}

	public EntityType<Drake> type() {
		return type;
	}

	/** Whether it has wings to fly with. */
	public boolean flies() {
		return fly > 0;
	}

	public Build build() {
		if (build == null) {
			build = Build.read(id);
		}
		return build;
	}

	public MutableComponent title() {
		return Component.translatable("entity.livingseasons." + id).withColor(glow);
	}

	static Species of(EntityType<?> type) {
		return Types.ALL.get(type);
	}

	public static @Nullable Species byName(String id) {
		for (Species species : values()) {
			if (species.id.equals(id)) {
				return species;
			}
		}
		return null;
	}

	/** Everything that a dragon saddle fits. */
	static EntityType<?>[] mounts() {
		List<EntityType<?>> all = new ArrayList<>(List.of(Dragons.DRAGON));
		for (Species species : values()) {
			all.add(species.type);
		}
		return all.toArray(EntityType[]::new);
	}
}
