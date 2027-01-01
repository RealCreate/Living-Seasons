package net.livingseasons.wild;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

import java.util.List;

/** The animals and birds of the mod. Their shapes, skins and eggs come from tools/animals. */
public final class WildAnimals {
	public static final EntityType<Deer> DEER = register("deer", EntityType.Builder.<Deer>of(Deer::new, MobCategory.MISC).sized(0.95f, 1.7f).eyeHeight(1.6f).clientTrackingRange(10));
	public static final EntityType<Bear> BEAR = register("bear", EntityType.Builder.<Bear>of(Bear::new, MobCategory.MISC).sized(1.4f, 1.4f).eyeHeight(1.2f).clientTrackingRange(10));
	public static final EntityType<Squirrel> SQUIRREL = register("squirrel", EntityType.Builder.<Squirrel>of(Squirrel::new, MobCategory.MISC).sized(0.4f, 0.45f).clientTrackingRange(6).updateInterval(2));
	public static final EntityType<Hedgehog> HEDGEHOG = register("hedgehog", EntityType.Builder.<Hedgehog>of(Hedgehog::new, MobCategory.MISC).sized(0.45f, 0.35f).clientTrackingRange(5));
	public static final EntityType<Songbird> SONGBIRD = register("songbird", EntityType.Builder.<Songbird>of(Songbird::new, MobCategory.MISC).sized(0.3f, 0.3f).clientTrackingRange(6).updateInterval(2));
	public static final EntityType<WildGoose> WILD_GOOSE = register("wild_goose", EntityType.Builder.<WildGoose>of(WildGoose::new, MobCategory.MISC).sized(0.6f, 0.9f).clientTrackingRange(12).updateInterval(2));
	public static final EntityType<BarnOwl> BARN_OWL = register("barn_owl", EntityType.Builder.<BarnOwl>of(BarnOwl::new, MobCategory.MISC).sized(0.45f, 0.6f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Stork> STORK = register("stork", EntityType.Builder.<Stork>of(Stork::new, MobCategory.MISC).sized(0.6f, 1.35f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Moose> MOOSE = register("moose", EntityType.Builder.<Moose>of(Moose::new, MobCategory.MISC).sized(1.45f, 2.2f).eyeHeight(2.1f).clientTrackingRange(10));
	public static final EntityType<Penguin> PENGUIN = register("penguin", EntityType.Builder.<Penguin>of(Penguin::new, MobCategory.MISC).sized(0.62f, 1.35f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Seal> SEAL = register("seal", EntityType.Builder.<Seal>of(Seal::new, MobCategory.MISC).sized(0.95f, 0.6f).eyeHeight(0.4f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Puffin> PUFFIN = register("puffin", EntityType.Builder.<Puffin>of(Puffin::new, MobCategory.MISC).sized(0.4f, 0.55f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<ArcticHare> ARCTIC_HARE = register("arctic_hare", EntityType.Builder.<ArcticHare>of(ArcticHare::new, MobCategory.MISC).sized(0.5f, 0.6f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<SnowyOwl> SNOWY_OWL = register("snowy_owl", EntityType.Builder.<SnowyOwl>of(SnowyOwl::new, MobCategory.MISC).sized(0.55f, 0.95f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Crocodile> CROCODILE = register("crocodile", EntityType.Builder.<Crocodile>of(Crocodile::new, MobCategory.MISC).sized(1.3f, 0.75f).eyeHeight(0.6f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Otter> OTTER = register("otter", EntityType.Builder.<Otter>of(Otter::new, MobCategory.MISC).sized(0.6f, 0.5f).eyeHeight(0.4f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Beaver> BEAVER = register("beaver", EntityType.Builder.<Beaver>of(Beaver::new, MobCategory.MISC).sized(0.75f, 0.6f).eyeHeight(0.45f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Duck> DUCK = register("duck", EntityType.Builder.<Duck>of(Duck::new, MobCategory.MISC).sized(0.45f, 0.6f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Swan> SWAN = register("swan", EntityType.Builder.<Swan>of(Swan::new, MobCategory.MISC).sized(0.8f, 1.3f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Heron> HERON = register("heron", EntityType.Builder.<Heron>of(Heron::new, MobCategory.MISC).sized(0.6f, 1.6f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Kingfisher> KINGFISHER = register("kingfisher", EntityType.Builder.<Kingfisher>of(Kingfisher::new, MobCategory.MISC).sized(0.3f, 0.4f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Elephant> ELEPHANT = register("elephant", EntityType.Builder.<Elephant>of(Elephant::new, MobCategory.MISC).sized(2.5f, 3.1f).eyeHeight(2.9f).clientTrackingRange(12));
	public static final EntityType<Giraffe> GIRAFFE = register("giraffe", EntityType.Builder.<Giraffe>of(Giraffe::new, MobCategory.MISC).sized(1.2f, 3.6f).eyeHeight(3.4f).clientTrackingRange(12));
	public static final EntityType<Zebra> ZEBRA = register("zebra", EntityType.Builder.<Zebra>of(Zebra::new, MobCategory.MISC).sized(1.1f, 1.7f).eyeHeight(1.6f).clientTrackingRange(10));
	public static final EntityType<Lion> LION = register("lion", EntityType.Builder.<Lion>of(Lion::new, MobCategory.MISC).sized(1.1f, 1.2f).eyeHeight(1.05f).clientTrackingRange(10));
	public static final EntityType<Rhino> RHINO = register("rhino", EntityType.Builder.<Rhino>of(Rhino::new, MobCategory.MISC).sized(1.7f, 1.8f).eyeHeight(1.4f).clientTrackingRange(10));
	public static final EntityType<Flamingo> FLAMINGO = register("flamingo", EntityType.Builder.<Flamingo>of(Flamingo::new, MobCategory.MISC).sized(0.5f, 1.5f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Toucan> TOUCAN = register("toucan", EntityType.Builder.<Toucan>of(Toucan::new, MobCategory.MISC).sized(0.35f, 0.5f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Peafowl> PEACOCK = register("peacock", EntityType.Builder.<Peafowl>of(Peafowl::new, MobCategory.MISC).sized(0.6f, 1.1f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Eagle> EAGLE = register("eagle", EntityType.Builder.<Eagle>of(Eagle::new, MobCategory.MISC).sized(0.7f, 1.05f).clientTrackingRange(12).updateInterval(2));
	public static final EntityType<Woodpecker> WOODPECKER = register("woodpecker", EntityType.Builder.<Woodpecker>of(Woodpecker::new, MobCategory.MISC).sized(0.3f, 0.45f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Badger> BADGER = register("badger", EntityType.Builder.<Badger>of(Badger::new, MobCategory.MISC).sized(0.75f, 0.6f).eyeHeight(0.45f).clientTrackingRange(8));
	public static final EntityType<Raccoon> RACCOON = register("raccoon", EntityType.Builder.<Raccoon>of(Raccoon::new, MobCategory.MISC).sized(0.6f, 0.6f).eyeHeight(0.5f).clientTrackingRange(8));
	public static final EntityType<Lynx> LYNX = register("lynx", EntityType.Builder.<Lynx>of(Lynx::new, MobCategory.MISC).sized(0.75f, 0.95f).eyeHeight(0.85f).clientTrackingRange(10));
	public static final EntityType<Boar> BOAR = register("boar", EntityType.Builder.<Boar>of(Boar::new, MobCategory.MISC).sized(1.05f, 1.1f).eyeHeight(0.8f).clientTrackingRange(10));
	public static final EntityType<Whale> HUMPBACK_WHALE = register("humpback_whale", EntityType.Builder.<Whale>of(Whale::new, MobCategory.MISC).sized(3.0f, 2.4f).eyeHeight(1.44f).clientTrackingRange(14).updateInterval(2).noLootTable());
	public static final EntityType<Whale> BLUE_WHALE = register("blue_whale", EntityType.Builder.<Whale>of(Whale::new, MobCategory.MISC).sized(3.4f, 2.6f).eyeHeight(1.56f).clientTrackingRange(16).updateInterval(2).noLootTable());
	public static final EntityType<Whale> SPERM_WHALE = register("sperm_whale", EntityType.Builder.<Whale>of(Whale::new, MobCategory.MISC).sized(3.0f, 2.8f).eyeHeight(1.68f).clientTrackingRange(14).updateInterval(2).noLootTable());
	public static final EntityType<Whale> ORCA = register("orca", EntityType.Builder.<Whale>of(Whale::new, MobCategory.MISC).sized(1.7f, 1.6f).eyeHeight(0.96f).clientTrackingRange(12).updateInterval(2).noLootTable());
	public static final EntityType<Shark> GREAT_WHITE_SHARK = register("great_white_shark", EntityType.Builder.<Shark>of(Shark::new, MobCategory.MISC).sized(1.6f, 1.5f).eyeHeight(0.90f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Shark> HAMMERHEAD_SHARK = register("hammerhead_shark", EntityType.Builder.<Shark>of(Shark::new, MobCategory.MISC).sized(1.2f, 1.1f).eyeHeight(0.66f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Shark> REEF_SHARK = register("reef_shark", EntityType.Builder.<Shark>of(Shark::new, MobCategory.MISC).sized(0.7f, 0.6f).eyeHeight(0.36f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Shark> WHALE_SHARK = register("whale_shark", EntityType.Builder.<Shark>of(Shark::new, MobCategory.MISC).sized(2.8f, 2.6f).eyeHeight(1.56f).clientTrackingRange(12).updateInterval(2));
	public static final EntityType<Ray> MANTA_RAY = register("manta_ray", EntityType.Builder.<Ray>of(Ray::new, MobCategory.MISC).sized(2.4f, 0.8f).eyeHeight(0.48f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<Ray> EAGLE_RAY = register("eagle_ray", EntityType.Builder.<Ray>of(Ray::new, MobCategory.MISC).sized(1.4f, 0.5f).eyeHeight(0.30f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Ray> STINGRAY = register("stingray", EntityType.Builder.<Ray>of(Ray::new, MobCategory.MISC).sized(1.0f, 0.35f).eyeHeight(0.21f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Jellyfish> MOON_JELLYFISH = register("moon_jellyfish", EntityType.Builder.<Jellyfish>of(Jellyfish::new, MobCategory.MISC).sized(0.5f, 0.6f).eyeHeight(0.36f).clientTrackingRange(6).updateInterval(2));
	public static final EntityType<Jellyfish> LIONS_MANE_JELLYFISH = register("lions_mane_jellyfish", EntityType.Builder.<Jellyfish>of(Jellyfish::new, MobCategory.MISC).sized(1.2f, 1.6f).eyeHeight(0.96f).clientTrackingRange(8).updateInterval(2));
	public static final EntityType<Jellyfish> NIGHT_LIGHT_JELLYFISH = register("night_light_jellyfish", EntityType.Builder.<Jellyfish>of(Jellyfish::new, MobCategory.MISC).sized(0.4f, 0.5f).eyeHeight(0.30f).clientTrackingRange(6).updateInterval(2));
	public static final EntityType<Seahorse> SEAHORSE = register("seahorse", EntityType.Builder.<Seahorse>of(Seahorse::new, MobCategory.MISC).sized(0.4f, 0.8f).eyeHeight(0.48f).clientTrackingRange(6).updateInterval(2).noLootTable());
	public static final EntityType<StorkNest> STORK_NEST = register("stork_nest", EntityType.Builder.<StorkNest>of(StorkNest::new, MobCategory.MISC).sized(1.5f, (float) StorkNest.HIGH).clientTrackingRange(10).updateInterval(40));

	static final java.util.Set<EntityType<?>> COLD = java.util.Set.of(MOOSE, PENGUIN, SEAL, PUFFIN, ARCTIC_HARE, SNOWY_OWL);

	private WildAnimals() {
	}

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	public static void init() {
		WildSounds.init();
		Songbird.Kind.values();
		animal(DEER, Deer.attributes());
		animal(BEAR, Bear.attributes());
		animal(SQUIRREL, Squirrel.attributes());
		animal(HEDGEHOG, Hedgehog.attributes());
		animal(SONGBIRD, Songbird.attributes());
		animal(WILD_GOOSE, WildGoose.attributes());
		animal(BARN_OWL, BarnOwl.attributes());
		animal(STORK, Stork.attributes());
		animal(MOOSE, Moose.attributes());
		animal(PENGUIN, Penguin.attributes());
		animal(SEAL, Seal.attributes());
		animal(PUFFIN, Puffin.attributes());
		animal(ARCTIC_HARE, ArcticHare.attributes());
		animal(SNOWY_OWL, SnowyOwl.attributes());
		animal(CROCODILE, Crocodile.attributes());
		animal(OTTER, Otter.attributes());
		animal(BEAVER, Beaver.attributes());
		animal(DUCK, Duck.attributes());
		animal(SWAN, Swan.attributes());
		animal(HERON, Heron.attributes());
		animal(KINGFISHER, Kingfisher.attributes());
		animal(ELEPHANT, Elephant.attributes());
		animal(GIRAFFE, Giraffe.attributes());
		animal(ZEBRA, Zebra.attributes());
		animal(LION, Lion.attributes());
		animal(RHINO, Rhino.attributes());
		animal(FLAMINGO, Flamingo.attributes());
		animal(TOUCAN, Toucan.attributes());
		animal(PEACOCK, Peafowl.attributes());
		animal(EAGLE, Eagle.attributes());
		animal(WOODPECKER, Woodpecker.attributes());
		animal(BADGER, Badger.attributes());
		animal(RACCOON, Raccoon.attributes());
		animal(LYNX, Lynx.attributes());
		animal(BOAR, Boar.attributes());
		animal(HUMPBACK_WHALE, Whale.attributes(80));
		animal(BLUE_WHALE, Whale.attributes(120));
		animal(SPERM_WHALE, Whale.attributes(100));
		animal(ORCA, Whale.attributes(50));
		animal(GREAT_WHITE_SHARK, Shark.attributes(40, 6));
		animal(HAMMERHEAD_SHARK, Shark.attributes(30, 4));
		animal(REEF_SHARK, Shark.attributes(14, 2));
		animal(WHALE_SHARK, Shark.attributes(80, 1));
		animal(MANTA_RAY, Ray.attributes(24));
		animal(EAGLE_RAY, Ray.attributes(12));
		animal(STINGRAY, Ray.attributes(10));
		animal(MOON_JELLYFISH, Jellyfish.attributes(4));
		animal(LIONS_MANE_JELLYFISH, Jellyfish.attributes(10));
		animal(NIGHT_LIGHT_JELLYFISH, Jellyfish.attributes(4));
		animal(SEAHORSE, Seahorse.attributes());
		ServerTickEvents.END_LEVEL_TICK.register(WildSpawns::tick);
	}

	private static <T extends WildAnimal> void animal(EntityType<T> type, AttributeSupplier.Builder attributes) {
		FabricDefaultAttributeRegistry.register(type, attributes);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BuiltInRegistries.ENTITY_TYPE.getKey(type).withSuffix("_spawn_egg"));
		Item egg = Registry.register(BuiltInRegistries.ITEM, key, new SpawnEggItem(new Item.Properties().setId(key).spawns(type)));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(egg));
	}

	/** Those of the land, the air and the rivers, and those of the sea. */
	static final List<EntityType<? extends WildAnimal>> LAND = List.of(DEER, BEAR, SQUIRREL, HEDGEHOG, SONGBIRD, WILD_GOOSE, BARN_OWL, STORK, MOOSE, PENGUIN, SEAL, PUFFIN, ARCTIC_HARE, SNOWY_OWL,
		CROCODILE, OTTER, BEAVER, DUCK, SWAN, HERON, KINGFISHER,
		ELEPHANT, GIRAFFE, ZEBRA, LION, RHINO, FLAMINGO, TOUCAN, PEACOCK,
		EAGLE, WOODPECKER, BADGER, RACCOON, LYNX, BOAR), SEA = List.of(HUMPBACK_WHALE, BLUE_WHALE, SPERM_WHALE, ORCA, GREAT_WHITE_SHARK, HAMMERHEAD_SHARK, REEF_SHARK, WHALE_SHARK,
		MANTA_RAY, EAGLE_RAY, STINGRAY, MOON_JELLYFISH, LIONS_MANE_JELLYFISH, NIGHT_LIGHT_JELLYFISH, SEAHORSE);

	public static List<EntityType<? extends WildAnimal>> all() {
		return java.util.stream.Stream.concat(LAND.stream(), SEA.stream()).toList();
	}

	/** Runs, or rides something that does. */
	static boolean isLoud(LivingEntity e) {
		return e.isSprinting() || e.isPassenger();
	}
}
