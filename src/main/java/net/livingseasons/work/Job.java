package net.livingseasons.work;

import com.mojang.serialization.Codec;
import net.livingseasons.people.Step;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.block.Blocks;

import java.util.Locale;

/** What the people of a home village can do for it. Everyone can learn all of it. */
public enum Job implements StringRepresentable {
	FARMER(Step.CAMP, Items.IRON_HOE, 16), WOODCUTTER(Step.CAMP, Items.IRON_AXE, 32), FISHER(Step.CAMP, Items.FISHING_ROD, 16), GATHERER(Step.CAMP, Items.SWEET_BERRIES, 32),
	HERDER(Step.HAMLET, Items.SHEARS, 16), STOREKEEPER(Step.HAMLET, Items.WRITABLE_BOOK, 0),
	MINER(Step.VILLAGE, Items.IRON_PICKAXE, 7), SMITH(Step.VILLAGE, Items.ANVIL, 8), BUILDER(Step.CAMP, Items.BRICKS, 16), DEFENDER(Step.HAMLET, Items.BOW, 0),
	TRADER(Step.VILLAGE, Items.EMERALD, 4), DRAGON_KEEPER(Step.TOWN, Items.BRUSH, 12);

	public static final Codec<Job> CODEC = StringRepresentable.fromEnum(Job::values);
	/** Those that a work post can be for. */
	public static final Job[] OUTSIDE = {FARMER, WOODCUTTER, FISHER, GATHERER, HERDER, MINER, SMITH, TRADER, DRAGON_KEEPER};

	/** How large a village has to be for it. */
	public final Step from;
	public final Item icon;
	/** How far the place where they work may reach. */
	public final int widest;

	Job(Step from, Item icon, int widest) {
		this.from = from;
		this.icon = icon;
		this.widest = widest;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String key() {
		return "livingseasons.work." + getSerializedName();
	}

	public boolean usesTool() {
		return this != STOREKEEPER && this != SMITH && this != TRADER;
	}

	public boolean isTool(ItemStack stack) {
		return switch (this) {
			case FARMER -> stack.is(ItemTags.HOES);
			case WOODCUTTER, BUILDER -> stack.is(ItemTags.AXES);
			case FISHER -> stack.getItem() instanceof FishingRodItem;
			case GATHERER, HERDER -> stack.getItem() instanceof ShearsItem;
			case MINER -> stack.is(ItemTags.PICKAXES);
			case DEFENDER -> Watch.isWeapon(stack);
			case DRAGON_KEEPER -> stack.is(Items.BRUSH);
			case STOREKEEPER, SMITH, TRADER -> false;
		};
	}

	/** How much faster someone is with it than with their hands. */
	float speed(ItemStack tool) {
		if (!usesTool()) {
			return 1;
		}
		if (tool.isEmpty()) {
			return 0.6f;
		}
		return switch (this) {
			case FARMER -> metal(tool.getDestroySpeed(Blocks.HAY_BLOCK.defaultBlockState()));
			case WOODCUTTER, BUILDER -> metal(tool.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()));
			case MINER -> metal(tool.getDestroySpeed(Blocks.STONE.defaultBlockState()));
			default -> 1.2f;
		};
	}

	/** 1 for wood, 1.3 for iron, 1.5 for netherite. */
	private static float metal(float speed) {
		return Math.clamp(1 + (speed - 2) * 0.07f, 1f, 1.7f);
	}
}
