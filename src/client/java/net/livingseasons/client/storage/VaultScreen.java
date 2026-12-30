package net.livingseasons.client.storage;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.storage.CofferItem;
import net.livingseasons.storage.CofferTier;
import net.livingseasons.storage.VaultEntity;
import net.livingseasons.storage.VaultMenu;
import net.livingseasons.storage.Vaults;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The shelves of a vault, and beside each coffer how full it is. */
public final class VaultScreen extends StorageScreen<VaultMenu> {
	public VaultScreen(VaultMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, false);
	}

	@Override
	void page(GuiGraphicsExtractor g) {
		heading(g, title, W / 2, PAGE_W);
		long all = 0, room = 0;
		for (int i = 0; i < VaultEntity.PLACES; i++) {
			ItemStack coffer = menu.slots.get(i).getItem();
			CofferTier tier = CofferItem.tier(coffer);
			int x = VaultMenu.LEFT + i % 2 * VaultMenu.COLUMN + 20, y = VaultMenu.TOP + i / 2 * VaultMenu.ROW;
			if (tier == null) {
				g.text(font, t("vault.empty"), x, y + 4, Seals.FADED, false);
				continue;
			}
			Vaults.Seal seal = coffer.get(Vaults.SEAL);
			long count = seal == null ? 0 : seal.count();
			double full = Math.max((double) count / tier.room, seal == null ? 0 : (double) seal.kinds() / tier.kinds);
			all += count;
			room += tier.room;
			bar(g, x, y + 1, 54, full);
			g.text(font, brief(count) + "/" + brief(tier.room), x, y + 9, Seals.INK, false);
		}
		Seals.centered(g, font, room == 0 ? t("vault.none") : t("vault.all", String.format("%,d", all), String.format("%,d", room)), W / 2, 22, Seals.FADED);
	}
}
