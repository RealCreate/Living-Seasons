package net.livingseasons.dragon;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.together.Owed;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.server.level.ServerPlayer;

/** Everything about the one elder dragon of a world. */
public final class Elder {
	private static final ResourceKey<EntityType<?>> DRAGON_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("elder_dragon"));
	private static final ResourceKey<EntityType<?>> BOLT_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("elder_bolt"));

	public static final EntityType<ElderDragon> DRAGON = Registry.register(BuiltInRegistries.ENTITY_TYPE, DRAGON_KEY, EntityType.Builder.<ElderDragon>of(ElderDragon::new, MobCategory.MISC)
		.sized(5.5f, 6.4f).eyeHeight(5.4f).fireImmune().noLootTable().clientTrackingRange(20).updateInterval(1).build(DRAGON_KEY));
	public static final EntityType<ElderBolt> BOLT = Registry.register(BuiltInRegistries.ENTITY_TYPE, BOLT_KEY, EntityType.Builder.<ElderBolt>of(ElderBolt::new, MobCategory.MISC)
		.sized(0.8f, 0.8f).fireImmune().noLootTable().clientTrackingRange(12).updateInterval(1).build(BOLT_KEY));
	/** Lets you see what hides: the elder dragon before it has accepted anyone. */
	public static final Holder<MobEffect> SIGHT = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id("elder_sight"), new Sight());

	public static final Holder<Potion> POTION = Registry.registerForHolder(BuiltInRegistries.POTION, LivingSeasons.id("elder_sight"), new Potion("elder_sight", new MobEffectInstance(SIGHT, 9600)));

	private static final class Sight extends MobEffect {
		Sight() {
			super(MobEffectCategory.BENEFICIAL, 0x8a3cff);
		}
	}

	private Elder() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(DRAGON, ElderDragon.createAttributes());
		ElderConfig.load();
		ElderItems.init();
		ElderLair.init();
		ElderStory.init();
		Owed.register("elder_dragon", (player, about, late) -> {
			if (late) {
				player.sendSystemMessage(Component.translatable("livingseasons.owed.elder_dragon").withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			ElderFight.reward(player, about);
			net.livingseasons.together.Company.paid(player, about, "elder_dragon");
		});
	}

	/** How often this player has beaten the elder dragon. */
	public static int wins(ServerPlayer player) {
		return ElderStory.wins(player);
	}

	/** Whether a player can read the recipe on the back of the chart. */
	public static boolean knowsRecipe(ServerPlayer player) {
		return ElderStory.knowsRecipe(player);
	}

	public static boolean isChart(ItemStack stack) {
		return stack.is(ElderItems.CHART);
	}

	public static boolean isMemory(ItemStack stack) {
		return ElderItems.isMemory(stack);
	}

	/** A player opens a brewing stand. */
	public static void openedStand(ServerPlayer player, BrewingStandBlockEntity stand) {
		ElderStory.worksAt(player, stand);
	}

	/** Whether what is in the stand may be brewed by whoever worked there last. */
	public static boolean mayBrew(BrewingStandBlockEntity stand) {
		return ElderStory.mayBrew(stand);
	}
}
