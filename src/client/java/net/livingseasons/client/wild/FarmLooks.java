package net.livingseasons.client.wild;

import com.google.common.collect.MapMaker;
import net.livingseasons.LivingSeasons;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.wild.Motion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.CowVariant;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Minecraft's own animals in our looks. Only the picture changes, and each player's own game does it: size, drops, breeding and
 * behaviour are Minecraft's. Whatever a resource pack or another mod has changed stays as they made it.
 */
public final class FarmLooks {
	/** The looks of each shape. Which one an animal has comes from its id, so all players see the same. */
	private static final Map<String, String[]> SKINS = Map.ofEntries(
		Map.entry("cow", new String[]{"", "_black", "_cream", "_red"}), Map.entry("cow_cold", new String[]{"", "_black", "_silver", "_dun"}), Map.entry("cow_warm", new String[]{"", "_gray", "_speckled", "_sand"}),
		Map.entry("calf", new String[]{"", "_black", "_cream", "_red"}), Map.entry("calf_cold", new String[]{"", "_black", "_silver", "_dun"}), Map.entry("calf_warm", new String[]{"", "_gray", "_speckled", "_sand"}),
		Map.entry("mooshroom", new String[]{"", "_brown"}), Map.entry("calf_mooshroom", new String[]{"", "_brown"}),
		Map.entry("chicken", new String[]{"", "_brown", "_black", "_speckled"}), Map.entry("chicken_cold", new String[]{"", "_buff", "_white", "_dark"}), Map.entry("chicken_warm", new String[]{"", "_red", "_dark", "_cream"}));
	private static final Identifier RED = cow("mooshroom_red"), BROWN = cow("mooshroom_brown"), RED_BABY = cow("mooshroom_red_baby"), BROWN_BABY = cow("mooshroom_brown_baby");
	/** Which shape stands for which of Minecraft's pictures. Kinds that a data pack adds have others, and keep them. */
	private static final Map<Identifier, String> SHAPES = Map.ofEntries(
		Map.entry(cow("cow_temperate"), "cow"), Map.entry(cow("cow_cold"), "cow_cold"), Map.entry(cow("cow_warm"), "cow_warm"),
		Map.entry(cow("cow_temperate_baby"), "calf"), Map.entry(cow("cow_cold_baby"), "calf_cold"), Map.entry(cow("cow_warm_baby"), "calf_warm"),
		Map.entry(RED, "mooshroom"), Map.entry(BROWN, "mooshroom"), Map.entry(RED_BABY, "calf_mooshroom"), Map.entry(BROWN_BABY, "calf_mooshroom"),
		Map.entry(picture("chicken/chicken_temperate"), "chicken"), Map.entry(picture("chicken/chicken_cold"), "chicken_cold"), Map.entry(picture("chicken/chicken_warm"), "chicken_warm"));
	/** What a pack for Entity Model Features calls their shapes. */
	private static final Set<String> COWS = Set.of("cow", "cold_cow", "warm_cow", "cow_baby", "cold_cow_baby", "warm_cow_baby", "mooshroom", "mooshroom_baby"), CHICKENS = Set.of("chicken", "cold_chicken", "warm_chicken");

	private static final Map<Entity, Motion> MOTIONS = new MapMaker().weakKeys().makeMap();
	private static final Map<Entity, Integer> CALLS = new MapMaker().weakKeys().makeMap();
	private static final Map<Identifier, Boolean> PLAIN = new HashMap<>();
	private static @Nullable FarmRenderer cows, chickens;
	private static boolean cowsChanged, chickensChanged;

	private FarmLooks() {
	}

	private static Identifier cow(String name) {
		return picture("cow/" + name);
	}

	private static Identifier picture(String name) {
		return Identifier.withDefaultNamespace("textures/entity/" + name + ".png");
	}

	public static void load(EntityRendererProvider.Context context) {
		PLAIN.clear();
		ResourceManager resources = context.getResourceManager();
		cowsChanged = reshaped(resources, COWS);
		chickensChanged = reshaped(resources, CHICKENS);
		try {
			cows = new FarmRenderer(context, 0.7f, FarmMoves::cow, SKINS);
			chickens = new FarmRenderer(context, 0.3f, FarmMoves::chicken, SKINS);
		} catch (RuntimeException e) { // then they look as they always did
			LivingSeasons.LOGGER.error("The new looks of Minecraft's animals could not be read", e);
			cows = chickens = null;
		}
	}

	private static boolean reshaped(ResourceManager resources, Set<String> names) {
		for (String folder : new String[]{"optifine/cem", "emf/cem"}) {
			if (!resources.listResources(folder, id -> {
				String path = id.getPath(), name = path.substring(path.lastIndexOf('/') + 1);
				return name.endsWith(".jem") && names.contains(name.substring(0, name.length() - 4).replaceAll("\\d+$", ""));
			}).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	public static @Nullable EntityRenderer<?, ?> renderer(Entity entity) {
		if (!(entity instanceof AgeableMob animal) || shape(animal) == null) {
			return null;
		}
		return entity instanceof Chicken ? chickens : cows;
	}

	public static @Nullable EntityRenderer<?, ?> renderer(EntityRenderState state) {
		return state instanceof FarmState farm ? farm.chicken ? chickens : cows : null;
	}

	/** Our shape for this animal, or null when it stays as Minecraft or a pack has it. */
	static @Nullable String shape(AgeableMob animal) {
		if (cows == null || chickens == null || !SeasonsConfig.INSTANCE.newAnimalLooks) {
			return null;
		}
		boolean baby = animal.isBaby();
		Identifier texture;
		if (animal.getClass() == Chicken.class) { // the chick is fine as it is
			texture = baby || chickensChanged ? null : ((Chicken) animal).getVariant().value().modelAndTexture().asset().texturePath();
		} else if (cowsChanged) {
			texture = null;
		} else if (animal.getClass() == Cow.class) {
			CowVariant variant = ((Cow) animal).getVariant().value();
			texture = baby ? variant.babyTexture().texturePath() : variant.modelAndTexture().asset().texturePath();
		} else if (animal.getClass() == MushroomCow.class) {
			texture = ((MushroomCow) animal).getVariant() == MushroomCow.Variant.BROWN ? baby ? BROWN_BABY : BROWN : baby ? RED_BABY : RED;
		} else { // what other mods have made out of them
			return null;
		}
		String shape = texture == null ? null : SHAPES.get(texture);
		return shape != null && isPlain(texture) ? shape : null;
	}

	/** Which of the looks of its shape. */
	static int skin(AgeableMob animal, String shape) {
		if (animal instanceof MushroomCow mooshroom) {
			return mooshroom.getVariant() == MushroomCow.Variant.BROWN ? 1 : 0;
		}
		return Math.floorMod(animal.getUUID().hashCode() * 31 >>> 7, SKINS.get(shape).length);
	}

	/** Whether this picture is the one of Minecraft itself. */
	private static boolean isPlain(Identifier texture) {
		return PLAIN.computeIfAbsent(texture, id -> Minecraft.getInstance().getResourceManager().getResource(id).map(r -> r.sourcePackId().equals("vanilla")).orElse(false));
	}

	/** For the test: what each one does, and for how long it has stood still. */
	public static String about(Iterable<Entity> all) {
		StringBuilder b = new StringBuilder();
		for (Entity e : all) {
			Motion m = MOTIONS.get(e);
			if (m != null) {
				b.append(e.getType().toShortString()).append(" still ").append(m.still).append(" sits ").append(m.acts[FarmMoves.SIT]).append("; ");
			}
		}
		return b.toString();
	}

	static Motion motion(Entity animal) {
		return MOTIONS.computeIfAbsent(animal, a -> new Motion());
	}

	/** Until when it has its mouth open, in its own ticks. */
	static int calling(Entity animal) {
		return CALLS.getOrDefault(animal, 0);
	}

	/** The one whose voice this is opens its mouth. */
	static void heard(SoundInstance sound) {
		String id = sound.getIdentifier().getPath();
		if (!id.startsWith("entity.cow") && !id.startsWith("entity.chicken") || !id.endsWith(".ambient") && !id.endsWith(".hurt")) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || !mc.isSameThread()) {
			return;
		}
		boolean chicken = id.startsWith("entity.chicken");
		level.getEntitiesOfClass(AgeableMob.class, AABB.ofSize(new Vec3(sound.getX(), sound.getY(), sound.getZ()), 1.5, 1.5, 1.5), a -> shape(a) != null && a instanceof Chicken == chicken).stream()
			.min(Comparator.comparingDouble(a -> a.distanceToSqr(sound.getX(), sound.getY(), sound.getZ())))
			.ifPresent(a -> CALLS.put(a, a.tickCount + (chicken ? 14 : 28)));
	}
}
