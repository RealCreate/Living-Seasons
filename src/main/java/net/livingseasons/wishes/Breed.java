package net.livingseasons.wishes;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** A kind of dragon that a village can wish for. Other mods can add theirs with {@link VillageDragons#add}. */
public interface Breed {
	/** The same forever, such as "livingseasons:frost". */
	String id();

	Component title();

	/** What stands for it in the book. */
	ItemStack icon();

	/** A young one that nobody owns yet, not in the world yet. */
	@Nullable TamableAnimal make(ServerLevel level);

	/** Whether it takes this from a hand. */
	boolean eats(TamableAnimal dragon, ItemStack food);

	/** Whether it likes this best of all. */
	boolean loves(TamableAnimal dragon, ItemStack food);

	/** What it likes best, for the book. Asked for again and again, so remember it. */
	List<ItemStack> foods(Level level);

	/** Sends it through the air for the next moment. Called every tick. Pace 1 is as fast as it can. */
	void fly(TamableAnimal dragon, Vec3 to, double pace);

	/** Down to the ground from here. Called every tick until it stands. */
	default void land(TamableAnimal dragon) {
	}

	/** It has a home now, and nobody it follows: its nest while it is shy, and later the village. Its own habits must not harm anyone. */
	default void settle(TamableAnimal dragon, BlockPos home, int radius) {
		dragon.setHomeTo(home, radius);
	}

	default boolean isSitting(TamableAnimal dragon) {
		return dragon.isOrderedToSit();
	}

	/** It waits here, or comes along again. */
	default void sit(TamableAnimal dragon, boolean sit) {
		dragon.setOrderedToSit(sit);
		dragon.getNavigation().stop();
	}

	/** It follows the player who won it over. */
	default void follow(TamableAnimal dragon, net.minecraft.server.level.ServerPlayer player) {
		dragon.clearHome();
		dragon.tame(player);
		dragon.setOrderedToSit(false);
	}

	static int ground(ServerLevel level, double x, double z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
	}
}
