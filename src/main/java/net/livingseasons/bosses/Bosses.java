package net.livingseasons.bosses;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

import java.util.List;

/** The four season bosses, the circles they are called in, and what they leave behind. */
public final class Bosses {
	/** Armor does not help against it, Protection does. */
	public static final ResourceKey<DamageType> WRATH = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("season_wrath"));

	public static final EntityType<ThornStag> THORN_STAG = register("thorn_stag", EntityType.Builder.<ThornStag>of(ThornStag::new, MobCategory.MONSTER).sized(3.6f, 6).eyeHeight(5.2f).fireImmune().clientTrackingRange(12));
	public static final EntityType<CinderGiant> CINDER_GIANT = register("cinder_giant", EntityType.Builder.<CinderGiant>of(CinderGiant::new, MobCategory.MONSTER).sized(4.4f, 8.3f).eyeHeight(7.3f).fireImmune().clientTrackingRange(12));
	/** The Harvestwing. Its id is that of the boss it took the place of, so that worlds, items and advancements go on. */
	public static final EntityType<Harvestwing> HOLLOW_REAPER = register("hollow_reaper", EntityType.Builder.<Harvestwing>of(Harvestwing::new, MobCategory.MONSTER).sized(3, 6.2f).eyeHeight(5.6f).fireImmune().clientTrackingRange(12).updateInterval(2));
	public static final EntityType<FrostMatriarch> FROST_MATRIARCH = register("frost_matriarch", EntityType.Builder.<FrostMatriarch>of(FrostMatriarch::new, MobCategory.MONSTER).sized(4.8f, 6.9f).eyeHeight(5.6f).fireImmune().clientTrackingRange(12));
	public static final EntityType<BossProp> PROP = register("boss_prop", EntityType.Builder.<BossProp>of(BossProp::new, MobCategory.MISC).sized(1, 1.3f).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(1));

	private Bosses() {
	}

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	static EntityType<? extends SeasonBoss> type(BossKind kind) {
		return switch (kind) {
			case THORN_STAG -> THORN_STAG;
			case CINDER_GIANT -> CINDER_GIANT;
			case HOLLOW_REAPER -> HOLLOW_REAPER;
			case FROST_MATRIARCH -> FROST_MATRIARCH;
		};
	}

	public static void init() {
		BossConfig.load();
		FabricDefaultAttributeRegistry.register(THORN_STAG, SeasonBoss.attributes(0.3));
		FabricDefaultAttributeRegistry.register(CINDER_GIANT, SeasonBoss.attributes(0.22));
		FabricDefaultAttributeRegistry.register(HOLLOW_REAPER, SeasonBoss.attributes(0.28));
		FabricDefaultAttributeRegistry.register(FROST_MATRIARCH, SeasonBoss.attributes(0.24));
		BossSounds.init();
		BossItems.init();
		Feast.init();
		for (EntityType<? extends SeasonBoss> type : List.of(THORN_STAG, CINDER_GIANT, HOLLOW_REAPER, FROST_MATRIARCH)) {
			Item egg = BossItems.register(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath() + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawns(type));
			CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(egg));
		}
		SeasonCircle.register();
		BossRewards.init();
		BossPowers.init();
	}
}
