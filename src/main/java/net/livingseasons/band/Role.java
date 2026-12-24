package net.livingseasons.band;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Who can fight at your side: the companions, of whom there is one each, and the kinds of soldiers. */
public enum Role implements StringRepresentable {
	/** Draws monsters away from you, and takes less damage. */
	ROWAN("rowan", true, 44, 14, 5, 0.32, Style.BLADE, Items.IRON_SWORD, Items.SHIELD),
	/** Lights up monsters that are after you, and makes you walk faster. */
	TOLK("tolk", true, 30, 6, 5, 0.37, Style.BLADE, Items.IRON_SPEAR, Items.AIR),
	WREN("wren", true, 28, 6, 5, 0.34, Style.BOW, Items.BOW, Items.AIR),
	/** Heals you and the others. */
	MAREN("maren", true, 30, 6, 3, 0.33, Style.LIGHT, Items.BLAZE_ROD, Items.AIR),
	/** Hits everything around at once. */
	BJORN("bjorn", true, 50, 8, 8, 0.31, Style.BLADE, Items.IRON_AXE, Items.AIR),
	/** Throws fire that hurts monsters and burns nothing else. */
	EMBER("ember", true, 28, 6, 7, 0.33, Style.FIRE, Items.BREEZE_ROD, Items.AIR),
	FOOTMAN("footman", false, 30, 10, 4, 0.32, Style.BLADE, Items.IRON_SPEAR, Items.SHIELD),
	ARCHER("archer", false, 24, 5, 4, 0.33, Style.BOW, Items.BOW, Items.AIR);

	public enum Style {
		BLADE, BOW, LIGHT, FIRE;

		public boolean isRanged() {
			return this != BLADE;
		}
	}

	public static final Codec<Role> CODEC = StringRepresentable.fromEnum(Role::values);

	private final String id;
	public final boolean companion;
	final double health;
	final double armor;
	final double damage;
	final double speed;
	public final Style style;
	public final Item weapon;
	final Item offhand;

	Role(String id, boolean companion, double health, double armor, double damage, double speed, Style style, Item weapon, Item offhand) {
		this.id = id;
		this.companion = companion;
		this.health = health;
		this.armor = armor;
		this.damage = damage;
		this.speed = speed;
		this.style = style;
		this.weapon = weapon;
		this.offhand = offhand;
	}

	@Override
	public String getSerializedName() {
		return id;
	}

	/** The name of a companion, or what kind of soldier it is. */
	public Component title() {
		return Component.translatable("livingseasons.band." + id);
	}

	/** One line on what they are good at. */
	public Component about() {
		return Component.translatable("livingseasons.band." + id + ".about");
	}
}
