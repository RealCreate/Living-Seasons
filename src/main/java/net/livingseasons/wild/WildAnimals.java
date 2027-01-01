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
		ServerTickEvents.END_LEVEL_TICK.register(WildSpawns::tick);
	}

	private static <T extends WildAnimal> void animal(EntityType<T> type, AttributeSupplier.Builder attributes) {
		FabricDefaultAttributeRegistry.register(type, attributes);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BuiltInRegistries.ENTITY_TYPE.getKey(type).withSuffix("_spawn_egg"));
		Item egg = Registry.register(BuiltInRegistries.ITEM, key, new SpawnEggItem(new Item.Properties().setId(key).spawns(type)));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(egg));
	}

	public static List<EntityType<? extends WildAnimal>> all() {
		return List.of(DEER, BEAR, SQUIRREL, HEDGEHOG, SONGBIRD, WILD_GOOSE, BARN_OWL, STORK, MOOSE, PENGUIN, SEAL, PUFFIN, ARCTIC_HARE, SNOWY_OWL,
			CROCODILE, OTTER, BEAVER, DUCK, SWAN, HERON, KINGFISHER);
	}

	/** Runs, or rides something that does. */
	static boolean isLoud(LivingEntity e) {
		return e.isSprinting() || e.isPassenger();
	}
}
