package net.livingseasons.end;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/** Who lives in our End. Their shapes and skins are written by tools/end/build_creatures.py. */
public final class EndCreatures {
	public static final EntityType<Skyray> SKYRAY = register("skyray", EntityType.Builder.<Skyray>of(Skyray::new, MobCategory.AMBIENT).sized(1.7f, 0.6f).clientTrackingRange(10).updateInterval(2));
	public static final EntityType<VoidStalker> VOID_STALKER = register("void_stalker", EntityType.Builder.<VoidStalker>of(VoidStalker::new, MobCategory.MONSTER).sized(0.7f, 2.5f).eyeHeight(2.2f).clientTrackingRange(8));
	public static final EntityType<Shardling> SHARDLING = register("shardling", EntityType.Builder.<Shardling>of(Shardling::new, MobCategory.MONSTER).sized(0.7f, 0.8f).clientTrackingRange(8));
	public static final EntityType<CrystalColossus> CRYSTAL_COLOSSUS = register("crystal_colossus", EntityType.Builder.<CrystalColossus>of(CrystalColossus::new, MobCategory.MONSTER).sized(2.4f, 4.4f).eyeHeight(3.8f).fireImmune().clientTrackingRange(10));
	public static final EntityType<Endling> ENDLING = register("endling", EntityType.Builder.<Endling>of(Endling::new, MobCategory.MISC).sized(0.6f, 2.1f).eyeHeight(1.85f).clientTrackingRange(10));

	private EndCreatures() {
	}

	private static <T extends Mob> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	static void init() {
		FabricDefaultAttributeRegistry.register(SKYRAY, Skyray.attributes());
		FabricDefaultAttributeRegistry.register(VOID_STALKER, VoidStalker.attributes());
		FabricDefaultAttributeRegistry.register(SHARDLING, Shardling.attributes());
		FabricDefaultAttributeRegistry.register(CRYSTAL_COLOSSUS, CrystalColossus.attributes());
		FabricDefaultAttributeRegistry.register(ENDLING, Endling.attributes());
		SpawnPlacements.register(SKYRAY, SpawnPlacementTypes.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING, (type, level, reason, pos, random) -> level.isEmptyBlock(pos));
		SpawnPlacements.register(VOID_STALKER, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules);
		SpawnPlacements.register(SHARDLING, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules);
		for (EntityType<? extends Mob> type : List.of(SKYRAY, VOID_STALKER, SHARDLING, CRYSTAL_COLOSSUS, ENDLING)) {
			Item egg = EndItems.register(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath() + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawns(type));
			CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(egg));
		}
	}
}
