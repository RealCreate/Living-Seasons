package net.livingseasons.end;

import com.mojang.datafixers.util.Pair;
import net.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.Optional;

/** Points the way to the places of the End, one after the other. */
class StarCompassItem extends EndItems.Described {
	static final TagKey<Structure> PLACES = TagKey.create(Registries.STRUCTURE, LivingSeasons.id("end_places"));
	/** How far it feels, in the squares that places are spread over. */
	private static final int REACH = 12;

	StarCompassItem(Properties properties) {
		super(properties);
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return stack.has(DataComponents.LODESTONE_TRACKER) || super.isFoil(stack);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel server)) {
			return InteractionResult.SUCCESS;
		}
		if (level.dimension() != Level.END) {
			player.sendOverlayMessage(Component.translatable(getDescriptionId() + ".wrong"));
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = player.getItemInHand(hand);
		player.getCooldowns().addCooldown(stack, 60);
		// Like a treasure map, a place that was shown once is not shown again.
		Pair<BlockPos, Holder<Structure>> found = server.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(PLACES)
			.map(places -> server.getChunkSource().getGenerator().findNearestMapStructure(server, places, player.blockPosition(), REACH, true)).orElse(null);
		if (found == null) {
			player.sendOverlayMessage(Component.translatable(getDescriptionId() + ".nothing"));
			return InteractionResult.SUCCESS;
		}
		BlockPos at = found.getFirst();
		int far = (int) Math.hypot(at.getX() - player.getX(), at.getZ() - player.getZ());
		stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(level.dimension(), at)), false));
		String name = found.getSecond().unwrapKey().map(key -> key.identifier().toLanguageKey("structure")).orElse("");
		player.sendOverlayMessage(Component.translatable(getDescriptionId() + ".found", Component.translatable(name).withStyle(ChatFormatting.LIGHT_PURPLE), far));
		level.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1, 1.2f);
		return InteractionResult.SUCCESS;
	}
}
