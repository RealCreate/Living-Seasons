package net.livingseasons.client.dragonarmor;

import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonWings;
import net.livingseasons.dragonarmor.WingState;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skills;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

/** Small marks under the crosshair: wingbeats left in flight, and arrows that wrapped wings can still stop. */
public final class WingHud {
	private static final int EDGE = 0xC0180C24;
	private static final int FULL = 0xFFC48CF4;
	private static final int EMPTY = 0x80503C60;

	private WingHud() {
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		DragonGear gear = DragonWings.worn(player);
		boolean flying = DragonWings.flying(player);
		if (!gear.wings() || !flying && !DragonWings.wrapped(player)) {
			return;
		}
		WingState state = DragonWings.state(player);
		DragonConfig c = DragonConfig.INSTANCE;
		int x = g.guiWidth() / 2;
		int y = g.guiHeight() / 2 + 12;
		if (flying) {
			int most = Math.max(state.beats(), c.wingbeats + (Skills.data(player).has(Perk.STRONG_PINIONS) ? 1 : 0));
			for (int i = 0; i < most; i++) {
				wing(g, x - most * 6 + i * 12, y, i < state.beats() ? FULL : EMPTY);
			}
		} else {
			int most = Math.max(state.guard(), c.guard[gear.shards()] + (Skills.data(player).has(Perk.UNBROKEN_GUARD) ? 4 : 0));
			for (int i = 0; i < most; i++) {
				int left = x - most * 2 + i * 4;
				g.fill(left, y, left + 4, y + 5, EDGE);
				g.fill(left + 1, y + 1, left + 3, y + 4, i < state.guard() ? FULL : EMPTY);
			}
		}
	}

	/** A pair of wings, eleven wide. */
	private static void wing(GuiGraphicsExtractor g, int x, int y, int color) {
		for (int s = -1; s <= 1; s += 2) {
			int[][] parts = {{0, 2, 2}, {1, 1, 2}, {2, 0, 3}, {3, 0, 3}, {4, 1, 2}};
			for (int[] p : parts) {
				int left = x + 5 + s * p[0];
				g.fill(left, y + p[1], left + 1, y + p[1] + p[2], color);
			}
		}
	}
}
