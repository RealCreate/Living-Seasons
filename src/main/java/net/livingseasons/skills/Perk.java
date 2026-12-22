package net.livingseasons.skills;

/** Perks you choose: one of two at Journeyman and one of two at Master, for each skill. */
public enum Perk {
	LOG_CARRIER("log_carrier", "Log Carrier", "Logs of a felled tree go straight into your inventory."),
	REPLANTER("replanter", "Replanter", "A sapling plants itself on the stump of a tree you fell."),
	CLEAN_CUT("clean_cut", "Clean Cut", "Felling wears your axe half as much."),
	GIANT_SLAYER("giant_slayer", "Giant Slayer", "Trees of 30 or more logs fall 40% faster."),

	VEIN_MINER("vein_miner", "Vein Miner", "Mining an ore mines the rest of its vein too, up to 16 more (sneak to mine one)."),
	PROSPECTOR("prospector", "Prospector", "10% chance that an ore drops twice."),
	DEEP_DELVER("deep_delver", "Deep Delver", "Mine 30% faster below y 0."),
	GOLD_RUSH("gold_rush", "Gold Rush", "Mining an ore gives you Haste for 10 seconds."),

	TREASURE_HUNTER("treasure_hunter", "Treasure Hunter", "Now and then you dig up flint, bones, string, gold nuggets or an emerald."),
	SNOW_PLOUGH("snow_plough", "Snow Plough", "Dig snow, sand and gravel 50% faster."),
	ARCHAEOLOGIST("archaeologist", "Archaeologist", "Treasure turns up twice as often and can be diamonds or a name tag."),
	WIDE_SHOVEL("wide_shovel", "Wide Shovel", "Shovelling snow clears a 3 by 3 patch at once."),

	REPLANT("replant", "Replant", "Harvesting a ripe crop replants it with a seed from your inventory."),
	GREEN_THUMB("green_thumb", "Green Thumb", "Harvesting can make the crops around it grow a stage."),
	HARVEST_MOON("harvest_moon", "Harvest Moon", "Every fall harvest drops one extra crop."),
	BUMPER_CROP("bumper_crop", "Bumper Crop", "20% more chance of an extra crop all year."),

	CRITICAL_STRIKE("critical_strike", "Critical Strike", "15% chance for a sword hit to deal 50% more damage."),
	LIFESTEAL("lifesteal", "Lifesteal", "Sword hits heal you for 10% of the damage they deal."),
	EXECUTIONER("executioner", "Executioner", "50% more damage to enemies below 30% health."),
	GUARDIAN("guardian", "Guardian", "Take 15% less damage while holding a sword."),

	ARROW_RETRIEVAL("arrow_retrieval", "Arrow Retrieval", "Half of your arrows that hit come back to you."),
	STEADY_AIM("steady_aim", "Steady Aim", "Arrows deal 30% more damage from 24 or more blocks."),
	PINNING_SHOT("pinning_shot", "Pinning Shot", "Arrow hits slow the target for 2 seconds."),
	HEADHUNTER("headhunter", "Headhunter", "15% chance for an arrow to deal double damage."),

	WINTER_COAT("winter_coat", "Winter Coat", "30% less freezing and hypothermia damage on top of your level."),
	THICK_SKIN("thick_skin", "Thick Skin", "8% less damage from everything while wearing armor."),
	IRON_WILL("iron_will", "Iron Will", "25% less damage while you are below 4 hearts."),
	SECOND_WIND("second_wind", "Second Wind", "Dropping below 3 hearts heals you fast, once every 5 minutes.");

	public final String id;
	public final String displayName;
	public final String description;

	Perk(String id, String displayName, String description) {
		this.id = id;
		this.displayName = displayName;
		this.description = description;
	}

	public static Perk byId(String id) {
		for (Perk p : values()) {
			if (p.id.equals(id)) {
				return p;
			}
		}
		return null;
	}
}
