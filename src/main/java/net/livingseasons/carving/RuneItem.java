package net.livingseasons.carving;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jspecify.annotations.Nullable;

/** A small stone with one rune on it. Which one is in its component. */
public class RuneItem extends Item {
	public final boolean greater;

	public RuneItem(boolean greater, Properties properties) {
		super(properties);
		this.greater = greater;
	}

	public static @Nullable Holder<Enchantment> rune(ItemStack stack) {
		return stack.getItem() instanceof RuneItem ? stack.get(Carving.RUNE) : null;
	}

	@Override
	public Component getName(ItemStack stack) {
		Holder<Enchantment> rune = stack.get(Carving.RUNE);
		return rune == null ? super.getName(stack)
			: Component.translatable(getDescriptionId() + ".of", rune.value().description().copy().withStyle(s -> s.withColor((ChatFormatting) null)));
	}
}
