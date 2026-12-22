package net.livingseasons.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootContext;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * The few things that differ between Minecraft versions, for Minecraft 26.1 to 26.1.2.
 * Every folder under src/compat has its own copy of this class with the same methods.
 */
public final class Compat {
	/** The Minecraft versions this build is for. */
	public static final String MINECRAFT = "26.1 to 26.1.2";

	private Compat() {
	}

	// --- Commands ---

	public static ArgumentType<Integer> integer(int min, int max) {
		return IntegerArgumentType.integer(min, max);
	}

	public static int getInteger(CommandContext<CommandSourceStack> context, String name) {
		return IntegerArgumentType.getInteger(context, name);
	}

	public static ArgumentType<Float> floatArg(float min, float max) {
		return FloatArgumentType.floatArg(min, max);
	}

	public static float getFloat(CommandContext<CommandSourceStack> context, String name) {
		return FloatArgumentType.getFloat(context, name);
	}

	/** Operators only (permission level 2). */
	public static Predicate<CommandSourceStack> operators() {
		return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
	}

	// --- Blocks ---

	public static BlockBehaviour.Properties leafLitterSound(BlockBehaviour.Properties properties) {
		return properties.sound(SoundType.LEAF_LITTER);
	}

	public static BlockBehaviour.Properties thinIceSound(BlockBehaviour.Properties properties) {
		return properties.sound(SoundType.GLASS);
	}

	public static BlockBehaviour.Properties rootedDirtSound(BlockBehaviour.Properties properties) {
		return properties.sound(SoundType.ROOTED_DIRT);
	}

	/** The sound of thin ice cracking under you (brittle ice sounds only exist from 26.4 on). */
	public static @Nullable SoundEvent iceCrackSound() {
		return SoundEvents.GLASS_HIT;
	}

	public static void playSnowBreak(ServerLevel level, BlockPos pos, float volume, float pitch) {
		level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, volume, pitch);
	}

	/** Leaf piles pop off when a piston pushes them. */
	public static BlockBehaviour.Properties popsWhenPushed(BlockBehaviour.Properties properties) {
		return properties.pushReaction(PushReaction.DESTROY);
	}

	// --- Players ---

	/**
	 * Called once a second while a player stands in a blizzard. Before 26.4 there is no freezing effect,
	 * so this fills the vanilla frost meter (it thaws 2 a tick) until the player is fully frozen and takes damage.
	 */
	public static void freezeInBlizzard(ServerPlayer player) {
		int required = player.getTicksRequiredToFreeze();
		player.setTicksFrozen(Math.min(required + 60, Math.max(player.getTicksFrozen(), 0) + 50));
	}

	/** An entity that takes part in a loot roll, or null. */
	public static @Nullable Entity lootEntity(LootContext context, ContextKey<Entity> key) {
		return context.getOptionalParameter(key);
	}

	// --- Advancements ---

	public static Component title(DisplayInfo display) {
		return display.getTitle();
	}

	public static Component description(DisplayInfo display) {
		return display.getDescription();
	}

	public static AdvancementType frame(DisplayInfo display) {
		return display.getType();
	}

	public static ItemStack icon(DisplayInfo display) {
		return display.getIcon().create();
	}
}
