package net.livingseasons.client.carving;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.carving.Runes;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.CarvingPayloads;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.carving.MillPayloads;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneItem;
import net.livingseasons.client.compat.ClientCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** The looks of runes, and the books of the rune table and the rune mill. */
public final class CarvingClient {
	private CarvingClient() {
	}

	public static void init() {
		RuneLook.init();
		ClientPlayNetworking.registerGlobalReceiver(CarvingPayloads.Open.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) == null) {
				ClientCompat.setScreen(context.client(), new CarvingScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(CarvingPayloads.Done.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) instanceof CarvingScreen screen) {
				screen.flash();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(MillPayloads.Open.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) == null) {
				ClientCompat.setScreen(context.client(), new MillScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(MillPayloads.Done.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) instanceof MillScreen screen) {
				screen.flash();
			}
		});
		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			if (stack.is(Items.ENCHANTED_BOOK) && RuneConfig.INSTANCE.runes) {
				lines.add(Component.translatable("livingseasons.rune.book").withStyle(ChatFormatting.GRAY));
			} else if (RuneItem.rune(stack) != null) {
				Component about = CarvingScreen.about(RuneItem.rune(stack));
				if (about != null) {
					lines.add(about.copy().withStyle(ChatFormatting.GRAY));
				}
				lines.add(Component.translatable("livingseasons.rune.use").withStyle(ChatFormatting.BLUE));
				lines.add(Component.translatable(Runes.isLegendary(RuneItem.rune(stack)) ? "livingseasons.rune.use.legendary" : stack.is(Carving.GREATER) ? "livingseasons.rune.use.greater" : "livingseasons.rune.use.simple").withStyle(ChatFormatting.DARK_GRAY));
			} else if (BossItems.weaponOf(stack) != null) {
				List<Component> told = new ArrayList<>();
				BossItems.tip(stack, told::add);
				lines.addAll(Math.min(1, lines.size()), told);
			} else if (FireOpal.isSet(stack)) {
				lines.add(Component.translatable("livingseasons.fire_opal.set").withStyle(ChatFormatting.GOLD));
			}
		});
	}
}
