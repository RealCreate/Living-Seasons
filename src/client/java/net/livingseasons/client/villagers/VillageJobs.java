package net.livingseasons.client.villagers;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The block that stands for each job. */
public final class VillageJobs {
	private VillageJobs() {
	}

	public static Item icon(String job) {
		return switch (job) {
			case "armorer" -> Items.BLAST_FURNACE;
			case "butcher" -> Items.SMOKER;
			case "cartographer" -> Items.CARTOGRAPHY_TABLE;
			case "cleric" -> Items.BREWING_STAND;
			case "farmer" -> Items.COMPOSTER;
			case "fisherman" -> Items.BARREL;
			case "fletcher" -> Items.FLETCHING_TABLE;
			case "leatherworker" -> Items.SADDLE;
			case "librarian" -> Items.LECTERN;
			case "mason" -> Items.STONECUTTER;
			case "shepherd" -> Items.LOOM;
			case "toolsmith" -> Items.SMITHING_TABLE;
			case "weaponsmith" -> Items.GRINDSTONE;
			default -> Items.BELL;
		};
	}
}
