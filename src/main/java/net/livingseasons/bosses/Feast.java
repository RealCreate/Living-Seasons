package net.livingseasons.bosses;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The harvest feast that the Harvestwing leaves on top of everything else. Whoever eats of it shares it with every player close by. */
public final class Feast {
	private static final double TABLE = 8;
	public static final Item TURKEY = food("feast_turkey", 14, 1.0f, Rarity.RARE, () -> List.of(new MobEffectInstance(MobEffects.REGENERATION, 200, 1), new MobEffectInstance(MobEffects.ABSORPTION, 3600, 1)));
	public static final Item PIE = food("feast_pie", 9, 0.8f, Rarity.UNCOMMON, () -> List.of(new MobEffectInstance(MobEffects.HASTE, 3600, 0)));
	public static final Item CORN = food("feast_corn", 7, 0.8f, Rarity.UNCOMMON, () -> List.of(new MobEffectInstance(MobEffects.SPEED, 3600, 0)));

	private Feast() {
	}

	private static Item food(String name, int nutrition, float saturation, Rarity rarity, Supplier<List<MobEffectInstance>> gives) {
		return BossItems.register(name, p -> new Dish(p, gives), new Item.Properties().rarity(rarity).food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build()));
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(output -> List.of(TURKEY, PIE, CORN).forEach(output::accept));
	}

	/** What a win leaves, by how often it was beaten before. */
	public static List<ItemStack> loot(int rank) {
		return List.of(new ItemStack(TURKEY, Math.min(3, 1 + rank / 2)), new ItemStack(PIE, Math.min(6, 2 + rank)), new ItemStack(CORN, Math.min(16, 4 + 2 * rank)));
	}

	private static final class Dish extends Item {
		private final Supplier<List<MobEffectInstance>> gives;

		Dish(Properties properties, Supplier<List<MobEffectInstance>> gives) {
			super(properties);
			this.gives = gives;
		}

		@Override
		public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
			String dish = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this).getPath();
			ItemStack left = super.finishUsingItem(stack, level, eater);
			if (eater instanceof ServerPlayer player) {
				List<ServerPlayer> table = player.level().getPlayers(p -> p.isAlive() && !p.isSpectator() && p.distanceTo(player) <= TABLE);
				for (ServerPlayer p : table) {
					gives.get().forEach(p::addEffect);
					if (p != player) {
						p.level().sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 2, p.getZ(), 5, 0.4, 0.3, 0.4, 0);
						p.sendSystemMessage(Component.translatable("livingseasons.feast.shared", player.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
					}
				}
				Deeds.event(player, "feast", dish, 1);
				if (table.size() > 1) {
					Deeds.event(player, "feast_shared", dish, 1);
				}
			}
			return left;
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
		}
	}
}
