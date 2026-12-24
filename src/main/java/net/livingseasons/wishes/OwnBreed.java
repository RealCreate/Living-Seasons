package net.livingseasons.wishes;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Our own dragons, one breed for each of their varieties. */
record OwnBreed(DragonKind kind) implements Breed {
	/** Half grown: large enough to fight, too small to carry anyone. */
	private static final float GROWTH = 0.62f;

	@Override
	public String id() {
		return LivingSeasons.MOD_ID + ":" + kind.getSerializedName();
	}

	@Override
	public Component title() {
		return kind.title();
	}

	@Override
	public ItemStack icon() {
		return new ItemStack(Dragons.MORSELS.get(kind));
	}

	@Override
	public @Nullable TamableAnimal make(ServerLevel level) {
		Dragon dragon = Dragons.DRAGON.create(level, EntitySpawnReason.EVENT);
		if (dragon != null) {
			dragon.setKind(kind);
			dragon.setGrowth(GROWTH);
			dragon.setHealth(dragon.getMaxHealth());
		}
		return dragon;
	}

	@Override
	public boolean eats(TamableAnimal dragon, ItemStack food) {
		return dragon.isFood(food);
	}

	@Override
	public boolean loves(TamableAnimal dragon, ItemStack food) {
		return Dragon.taste(food) == kind;
	}

	@Override
	public List<ItemStack> foods(Level level) {
		return BuiltInRegistries.ITEM.get(kind.food).map(all -> all.stream().map(ItemStack::new).toList()).orElse(List.of());
	}

	@Override
	public void fly(TamableAnimal dragon, Vec3 to, double pace) {
		((Dragon) dragon).steer(to, pace);
	}

	@Override
	public void settle(TamableAnimal dragon, BlockPos home, int radius) {
		Breed.super.settle(dragon, home, radius);
		((Dragon) dragon).setHome(home, radius);
	}

	@Override
	public void follow(TamableAnimal dragon, ServerPlayer player) {
		((Dragon) dragon).leaveHome();
		Breed.super.follow(dragon, player);
	}
}
