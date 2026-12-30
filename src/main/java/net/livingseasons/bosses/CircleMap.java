package net.livingseasons.bosses;

import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** The clans know where the old stone circles stand. Whoever beats their army finds a map with one of them. */
public final class CircleMap {
	public static final TagKey<Structure> CIRCLES = TagKey.create(Registries.STRUCTURE, LivingSeasons.id("season_circles"));
	/** How many squares of the grid of circles it looks through, in each direction. */
	private static final int SQUARES = 5;

	private CircleMap() {
	}

	/** With the first army that they beat, and with every warlord. */
	public static ItemStack loot(ServerPlayer player, boolean warlord) {
		return BossConfig.INSTANCE.seasonBosses && (warlord || Deeds.count(player, "circle_map") == 0) ? make(player) : ItemStack.EMPTY;
	}

	/** Empty if there is no circle anywhere near, as in a world that was all explored before there were any. */
	static ItemStack make(ServerPlayer player) {
		ServerLevel level = player.level().getServer().overworld();
		BlockPos from = player.level() == level ? player.blockPosition() : BlockPos.ZERO;
		BlockPos at = level.findNearestMapStructure(CIRCLES, from, SQUARES, false);
		if (at == null) {
			return ItemStack.EMPTY;
		}
		at = at.offset(8, 0, 8);
		ItemStack map = MapItem.create(level, at.getX(), at.getZ(), (byte) 2, true, true);
		MapItem.renderBiomePreviewMap(level, map);
		MapItemSavedData.addTargetDecoration(map, at, "+", MapDecorationTypes.RED_X);
		map.set(DataComponents.ITEM_NAME, Component.translatable("livingseasons.circle_map").withStyle(ChatFormatting.GOLD));
		Deeds.add(player, "circle_map", 1);
		return map;
	}
}
