package net.livingseasons.storage;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;

/** A coffer. It belongs into a vault, and keeps its things when it is taken out. Used in the hand, it can be told what to hold. */
public final class CofferItem extends Item {
	public final CofferTier tier;

	CofferItem(CofferTier tier, Properties properties) {
		super(properties);
		this.tier = tier;
	}

	public static @Nullable CofferTier tier(ItemStack stack) {
		return stack.getItem() instanceof CofferItem item ? item.tier : null;
	}

	/** What is in it. A new one gets its number here. */
	static Coffer contents(MinecraftServer server, ItemStack stack) {
		Vaults.Seal seal = stack.get(Vaults.SEAL);
		if (seal == null) {
			seal = new Vaults.Seal(UUID.randomUUID(), 0, 0);
			stack.set(Vaults.SEAL, seal);
		}
		return Coffer.of(server, seal.id());
	}

	/** Writes on the outside how much is in it. */
	static void label(MinecraftServer server, ItemStack stack) {
		Coffer coffer = contents(server, stack);
		Vaults.Seal seal = stack.get(Vaults.SEAL);
		if (seal.count() != coffer.count() || seal.kinds() != coffer.kinds()) {
			stack.set(Vaults.SEAL, new Vaults.Seal(seal.id(), coffer.count(), coffer.kinds()));
		}
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p) {
			PipeMenu.open(p, hand);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		Vaults.Seal seal = stack.get(Vaults.SEAL);
		return seal != null && seal.count() > 0;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		Vaults.Seal seal = stack.get(Vaults.SEAL);
		return seal == null ? 0 : (int) Math.clamp(1 + 12 * seal.count() / tier.room, 1, 13);
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return light(stack);
	}

	/** Green while there is room, orange when it gets tight, red when it is full. */
	public static int light(ItemStack stack) {
		CofferTier tier = tier(stack);
		Vaults.Seal seal = stack.get(Vaults.SEAL);
		if (tier == null || seal == null) {
			return 0x58D860;
		}
		double full = Math.max((double) seal.count() / tier.room, (double) seal.kinds() / tier.kinds);
		return full >= 1 ? 0xE84038 : full >= 0.8 ? 0xF0A030 : 0x58D860;
	}

	@SuppressWarnings("deprecation")
	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Vaults.Seal seal = stack.get(Vaults.SEAL);
		lines.accept(Component.translatable("livingseasons.storage.coffer.count", String.format("%,d", seal == null ? 0 : seal.count()), String.format("%,d", tier.room)).withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.storage.coffer.kinds", seal == null ? 0 : seal.kinds(), tier.kinds).withStyle(ChatFormatting.GRAY));
		Filter filter = stack.getOrDefault(Vaults.FILTER, Filter.ALL);
		if (!filter.isEmpty()) {
			lines.accept(Component.translatable(filter.except() ? "livingseasons.storage.coffer.except" : "livingseasons.storage.coffer.only", filter.items().getFirst().toStack().getHoverName(),
				filter.items().size() > 1 ? " +" + (filter.items().size() - 1) : "").withStyle(ChatFormatting.GOLD));
		}
	}
}
