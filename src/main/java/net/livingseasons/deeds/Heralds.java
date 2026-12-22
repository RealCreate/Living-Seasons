package net.livingseasons.deeds;

import net.livingseasons.compat.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** How we name and color the three kinds of advancements, and what the chat says about them. */
public final class Heralds {
	private Heralds() {
	}

	public static String kind(AdvancementType type) {
		return switch (type) {
			case TASK -> "Deed";
			case GOAL -> "Feat";
			case CHALLENGE -> "Legend";
		};
	}

	/** Bronze, silver and gold. */
	public static int color(AdvancementType type) {
		return switch (type) {
			case TASK -> 0xE0A070;
			case GOAL -> 0xBFD4E8;
			case CHALLENGE -> 0xFFCE4A;
		};
	}

	/**
	 * Two lines: who did what, then what it took and what it gave. Works for the advancements of the game and of data packs too.
	 */
	public static MutableComponent announce(AdvancementHolder holder, DisplayInfo display, ServerPlayer player) {
		AdvancementType type = Compat.frame(display);
		int color = color(type);
		MutableComponent title = Component.empty().append(Compat.title(display)).withStyle(s -> s.withColor(color).withBold(true));
		MutableComponent hover = title.copy().append("\n").append(Component.literal(kind(type) + ", " + Standings.renown(type) + " renown").withStyle(s -> s.withBold(false).withColor(ChatFormatting.GRAY)));
		MutableComponent text = Component.literal(type == AdvancementType.CHALLENGE ? "★ " : "◆ ").withStyle(s -> s.withColor(color))
			.append(Component.empty().withStyle(ChatFormatting.WHITE).append(player.getDisplayName()))
			.append(Component.literal(type == AdvancementType.CHALLENGE ? " is now a legend: " : type == AdvancementType.GOAL ? " achieved " : " earned ").withStyle(ChatFormatting.GRAY))
			.append(title.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(hover))));
		text.append(Component.literal("\n   ").append(Compat.description(display)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		DeedBook.Deed deed = DeedBook.byId(holder.id());
		if (deed != null) {
			text.append(rewards(deed.reward()));
		}
		return text;
	}

	/** For a player whose past work already earned some. */
	static Component summary(int count) {
		return Component.literal("◆ ").withStyle(s -> s.withColor(color(AdvancementType.TASK)))
			.append(Component.literal("What you did before already earned you ").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(count == 1 ? "1 advancement" : count + " advancements").withStyle(s -> s.withColor(color(AdvancementType.CHALLENGE)).withBold(true)))
			.append(Component.literal(". See them in the Chronicle: press ").withStyle(ChatFormatting.GRAY))
			.append(Component.keybind("key.livingseasons.chronicle").withStyle(ChatFormatting.WHITE));
	}

	private static Component rewards(List<DeedBook.Reward> rewards) {
		MutableComponent line = Component.literal("\n   + ").withStyle(ChatFormatting.DARK_GREEN);
		for (int i = 0; i < rewards.size(); i++) {
			line.append(Component.empty().withStyle(ChatFormatting.GREEN).append(i > 0 ? ", " : "").append(rewards.get(i).text()));
		}
		return line;
	}
}
