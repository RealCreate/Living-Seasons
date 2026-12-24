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
	SECOND_WIND("second_wind", "Second Wind", "Dropping below 3 hearts heals you fast, once every 5 minutes."),

	DOUBLE_CATCH("double_catch", "Double Catch", "20% chance to pull up two instead of one."),
	TREASURE_ANGLER("treasure_angler", "Treasure Angler", "Treasure bites twice as often in open water."),
	ICE_FISHER("ice_fisher", "Ice Fisher", "Fish bite 50% faster in winter."),
	SALVAGER("salvager", "Salvager", "1 in 20 catches also brings up something from a shipwreck."),

	BUTCHER("butcher", "Butcher", "Animals you slay drop one more of everything they drop."),
	SHEPHERD("shepherd", "Shepherd", "Shearing a sheep gives 2 more wool."),
	NURSERY("nursery", "Nursery", "Babies you breed grow up in half the time."),
	LOYAL_PACK("loyal_pack", "Loyal Pack", "Your tamed animals deal 50% more damage and take half."),

	SOFT_LANDING("soft_landing", "Soft Landing", "Falls of up to 8 blocks never hurt."),
	MOUNTAIN_GOAT("mountain_goat", "Mountain Goat", "Walk up whole blocks without jumping."),
	DODGE("dodge", "Dodge", "12% chance to dodge an attack completely."),
	MARATHON("marathon", "Marathon", "Sprinting makes you half as hungry."),

	TREASURE_SENSE("treasure_sense", "Treasure Sense", "Sparks lead you to unopened treasure chests within 24 blocks."),
	LUCKY_STRIKE("lucky_strike", "Lucky Strike", "10% chance that a monster you slay drops everything twice."),
	JACKPOT("jackpot", "Jackpot", "1 in 10 treasure chests also holds a treasure from an end city or a bastion."),
	NINE_LIVES("nine_lives", "Nine Lives", "A deadly blow leaves you at 1 heart instead, once every 20 minutes."),

	CLEAVE("cleave", "Cleave", "Axe hits also strike the monsters next to your target, for 30% of the damage."),
	FRENZY("frenzy", "Frenzy", "Slaying something with an axe gives you Strength for 8 seconds."),
	ARMOR_BREAKER("armor_breaker", "Armor Breaker", "Axes deal 30% more damage to anyone in armor."),
	CRIPPLING_BLOW("crippling_blow", "Crippling Blow", "Axe hits weaken the target for 4 seconds."),

	CAVALRY("cavalry", "Cavalry", "Spears deal 40% more damage while you ride."),
	FIRST_STRIKE("first_strike", "First Strike", "Spears deal 40% more damage to unhurt enemies."),
	MOMENTUM("momentum", "Momentum", "Slaying something with a spear gives you Speed II for 8 seconds."),
	PHALANX("phalanx", "Phalanx", "Take 20% less damage from enemies in front of you while holding a spear."),

	FEATHERWEIGHT("featherweight", "Featherweight", "Falls hurt you half as much while you hold a mace."),
	HEAVY_HANDED("heavy_handed", "Heavy Handed", "Mace hits stagger the target for 2 seconds."),
	METEOR("meteor", "Meteor", "Smash attacks deal 30% more damage."),
	AFTERSHOCK("aftershock", "Aftershock", "Smash attacks hurt monsters within 4 blocks for 40% of the damage."),

	SEA_HUNTER("sea_hunter", "Sea Hunter", "Tridents deal 30% more damage while you are in water or rain."),
	HARPOON("harpoon", "Harpoon", "A thrown trident pulls what it hits toward you."),
	THUNDERHEAD("thunderhead", "Thunderhead", "15% chance that a thrown trident calls lightning, in any weather."),
	TIDEWALKER("tidewalker", "Tidewalker", "Breathe underwater and swim fast while you hold a trident."),

	BULWARK("bulwark", "Bulwark", "Take 10% less damage while you carry a shield in either hand."),
	SHIELD_BASH("shield_bash", "Shield Bash", "Blocking a blow throws the attacker back."),
	RALLY("rally", "Rally", "Blocking heals half a heart, once every 2 seconds."),
	ARROW_CATCHER("arrow_catcher", "Arrow Catcher", "Arrows you block end up in your inventory."),

	PATHFINDER("pathfinder", "Pathfinder", "Move 20% faster on paths, gravel, cobblestone and planks."),
	FRESH_EYES("fresh_eyes", "Fresh Eyes", "A discovery gives 50% more XP in every skill for 5 minutes."),
	TRAILBLAZER("trailblazer", "Trailblazer", "A discovery heals you and gives you Speed for a minute."),
	CAVE_EYES("cave_eyes", "Cave Eyes", "See in the dark underground."),

	HORSE_WHISPERER("horse_whisperer", "Horse Whisperer", "A wild horse, donkey or mule trusts you the moment you sit on it."),
	WAR_MOUNT("war_mount", "War Mount", "Your mount takes 40% less damage while you ride it."),
	WHISTLE("whistle", "Whistle", "Press H to call your last mount, from anywhere in the same dimension. Once a minute."),
	GOOD_CARE("good_care", "Good Care", "Your mount heals half a heart every 2 seconds while you ride it."),

	FINE_GRINDER("fine_grinder", "Fine Grinder", "Every rune you are missing takes one rune dust less."),
	THRIFTY_CARVER("thrifty_carver", "Thrifty Carver", "Carving takes a third less iron, gold and other material."),
	DEEP_CARVER("deep_carver", "Deep Carver", "Everything you carve holds one more rune."),
	RUNE_FINDER("rune_finder", "Rune Finder", "Find runes half again as often, in chests and from monsters."),

	SCALE_SAVER("scale_saver", "Scale Saver", "Grafting takes a quarter fewer scales and shards."),
	DEEP_LUNGS("deep_lungs", "Deep Lungs", "The Dragon's Roar rests half as long."),
	STRONG_PINIONS("strong_pinions", "Strong Pinions", "Your dragon wings have one more wingbeat."),
	UNBROKEN_GUARD("unbroken_guard", "Unbroken Guard", "Your dragon wings stop 4 more arrows before they need a rest."),

	QUICK_BOIL("quick_boil", "Quick Boil", "What you put into a brewing stand yourself brews twice as fast."),
	BOTTOMLESS_FLASK("bottomless_flask", "Bottomless Flask", "1 in 4 potions you drink stays full."),
	FRUGAL_BREWER("frugal_brewer", "Frugal Brewer", "30% chance that a brew does not use up the ingredient you put in."),
	IRON_STOMACH("iron_stomach", "Iron Stomach", "Poison, weakness and other harmful effects wear off in half the time.");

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
