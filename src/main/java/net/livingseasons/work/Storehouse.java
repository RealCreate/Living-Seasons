package net.livingseasons.work;

import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.worldgen.villages.VillageBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.UseOnContext;

/** The plans that put up a storehouse in a home village, in the style of its houses. */
final class Storehouse {
	private static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("storehouse_plans"));
	static final Item PLANS = Registry.register(BuiltInRegistries.ITEM, KEY, new Plans(new Item.Properties().setId(KEY).stacksTo(1).rarity(Rarity.UNCOMMON)));

	private Storehouse() {
	}

	static void init() {
	}

	private static final class Plans extends Item {
		Plans(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult useOn(UseOnContext context) {
			if (!(context.getPlayer() instanceof ServerPlayer player)) {
				return InteractionResult.SUCCESS;
			}
			ServerLevel level = player.level();
			BlockPos at = context.getClickedPos().relative(context.getClickedFace());
			Direction ahead = context.getHorizontalDirection();
			HomeVillages.Residence lives = HomeVillages.of(player);
			Town town = lives == null ? null : Towns.get(level.getServer(), lives.town());
			String refused = town == null ? "no_home" : !Work.isInReach(player, at) ? "not_home" : VillageBuilder.refuse(level, town, at, ahead);
			if (refused != null) {
				player.sendSystemMessage(Component.translatable("livingseasons.work." + refused).withStyle(ChatFormatting.RED), true);
				return InteractionResult.FAIL;
			}
			context.getItemInHand().consume(1, player);
			BlockPos desk = VillageBuilder.build(level, town, at, ahead);
			Work.placedDesk(player, desk, false);
			Deeds.event(player, "work", "storehouse", 1);
			level.playSound(null, at, SoundEvents.VILLAGER_WORK_MASON, SoundSource.BLOCKS, 2, 0.8f);
			player.sendSystemMessage(Component.translatable("livingseasons.work.storehouse", town.name()).withStyle(ChatFormatting.GOLD));
			return InteractionResult.SUCCESS_SERVER;
		}
	}
}
