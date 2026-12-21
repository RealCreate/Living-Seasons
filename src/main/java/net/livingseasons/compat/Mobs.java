package net.livingseasons.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * Vanilla entity types looked up by id. Minecraft moved these constants between classes across 26.x,
 * but the ids never change, so this works the same on every supported version.
 */
public final class Mobs {
	public static final EntityType<?> CHICKEN = get("chicken");
	public static final EntityType<?> COW = get("cow");
	public static final EntityType<?> DOLPHIN = get("dolphin");
	public static final EntityType<?> DONKEY = get("donkey");
	public static final EntityType<?> DROWNED = get("drowned");
	public static final EntityType<?> HORSE = get("horse");
	public static final EntityType<?> HUSK = get("husk");
	public static final EntityType<?> LIGHTNING_BOLT = get("lightning_bolt");
	public static final EntityType<?> LLAMA = get("llama");
	public static final EntityType<?> PIG = get("pig");
	public static final EntityType<?> RABBIT = get("rabbit");
	public static final EntityType<?> SALMON = get("salmon");
	public static final EntityType<?> SHEEP = get("sheep");
	public static final EntityType<?> SKELETON = get("skeleton");
	public static final EntityType<?> SLIME = get("slime");
	public static final EntityType<?> SPIDER = get("spider");
	public static final EntityType<?> STRAY = get("stray");
	public static final EntityType<?> TURTLE = get("turtle");
	public static final EntityType<?> WOLF = get("wolf");
	public static final EntityType<?> ZOMBIE = get("zombie");

	private Mobs() {
	}

	private static EntityType<?> get(String id) {
		return BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace(id))
			.orElseThrow(() -> new IllegalStateException("Missing vanilla entity type " + id));
	}

	/** The entity type, cast to the entity class the caller knows it has. */
	@SuppressWarnings("unchecked")
	public static <T extends Entity> EntityType<T> as(EntityType<?> type) {
		return (EntityType<T>) type;
	}
}
