package net.livingseasons.work;

import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.Step;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.worldgen.villages.VillageBuilder;
import net.livingseasons.worldgen.villages.VillageBuilder.What;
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

import java.util.List;
import java.util.Locale;

/** Plans that put up a building in a home village, in the style of its houses. */
final class Plans {
	static final Item STOREHOUSE = add("storehouse_plans", What.STOREHOUSE), MINE = add("mine_plans", What.MINE), SMITHY = add("smithy_plans", What.SMITHY);

	private static Item add(String name, What what) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Paper(what, new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.UNCOMMON)));
	}

	private Plans() {
	}

	static void init() {
	}

	private static final class Paper extends Item {
		private final What what;

		Paper(What what, Properties properties) {
			super(properties);
			this.what = what;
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
			String refused = town == null ? "no_home" : !Work.isInReach(player, at) ? "not_home" : what != What.STOREHOUSE && Step.of(level, town).compareTo(Step.VILLAGE) < 0 ? "too_small"
				: VillageBuilder.refuse(level, what, town, at, ahead);
			Mine mine = refused == null && what == What.MINE ? new Mine(VillageBuilder.shaft(level, town, at, ahead), VillageBuilder.rotation(ahead), List.of()) : null;
			if (mine != null) {
				refused = Works.of(level.getServer(), town.id()).mines().stream().anyMatch(mine::isNear) ? "other_mine" : mine.refuse(level);
			}
			if (refused != null) {
				player.sendSystemMessage(Component.translatable("livingseasons.work." + refused).withStyle(ChatFormatting.RED), true);
				return InteractionResult.FAIL;
			}
			context.getItemInHand().consume(1, player);
			BlockPos key = VillageBuilder.build(level, what, town, at, ahead);
			String name = what.name().toLowerCase(Locale.ROOT);
			if (what == What.STOREHOUSE) {
				Work.placedDesk(player, key, false);
			} else {
				Work.built(player, key, what == What.MINE ? Job.MINER : Job.SMITH, mine);
			}
			Deeds.event(player, "work", name, 1);
			level.playSound(null, at, SoundEvents.VILLAGER_WORK_MASON, SoundSource.BLOCKS, 2, 0.8f);
			player.sendSystemMessage(Component.translatable("livingseasons.work." + name, town.name()).withStyle(ChatFormatting.GOLD));
			return InteractionResult.SUCCESS_SERVER;
		}
	}
}
