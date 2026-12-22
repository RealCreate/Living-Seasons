package net.livingseasons.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootContext;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * The few things that differ between Minecraft versions, for Minecraft 26.4 to 26.4.1.
 * Every folder under src/compat has its own copy of this class with the same methods.
 */
public final class Compat {
	/** The Minecraft versions this build is for. */
	public static final String MINECRAFT = "26.4 to 26.4.1";

	private Compat() {
	}

	// --- Commands ---

	public static ArgumentType<Integer> integer(int min, int max) {
		return IntegerArgument.integer(min, max);
	}

	public static int getInteger(CommandContext<CommandSourceStack> context, String name) {
		return IntegerArgument.getInteger(context, name);
	}

	public static ArgumentType<Float> floatArg(float min, float max) {
		return FloatArgument.floatArg(min, max);
	}

	public static float getFloat(CommandContext<CommandSourceStack> context, String name) {
		return FloatArgument.getFloat(context, name);
	}

	/** Operators only (permission level 2). */
	public static Predicate<CommandSourceStack> operators() {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
	}

	// --- Blocks ---

	public static BlockBehaviour.Properties leafLitterSound(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.LEAF_LITTER);
	}

	public static BlockBehaviour.Properties thinIceSound(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.BRITTLE_ICE);
	}

	public static BlockBehaviour.Properties rootedDirtSound(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.ROOTED_DIRT);
	}

	/** The sound of thin ice cracking under you. */
	public static @Nullable SoundEvent iceCrackSound() {
		return SoundEvents.BRITTLE_ICE_CRACK;
	}

	public static void playSnowBreak(ServerLevel level, BlockPos pos, float volume, float pitch) {
		SoundEvents.SNOW.breakSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, volume, pitch));
	}

	/** Leaf piles pop off when a piston pushes them. */
	public static BlockBehaviour.Properties popsWhenPushed(BlockBehaviour.Properties properties) {
		return properties.pushReaction(PushReaction.POPPED);
	}

	// --- Players ---

	/** Called once a second while a player stands in a blizzard. */
	public static void freezeInBlizzard(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.FREEZING, 50, 0, true, false, true));
	}

	/** An entity that takes part in a loot roll, or null. */
	public static @Nullable Entity lootEntity(LootContext context, ContextKey<Entity> key) {
		return context.getOptional(key);
	}

	// --- Advancements ---

	public static Component title(DisplayInfo display) {
		return display.title();
	}

	public static Component description(DisplayInfo display) {
		return display.description();
	}

	public static AdvancementType frame(DisplayInfo display) {
		return display.type();
	}

	public static ItemStack icon(DisplayInfo display) {
		return display.icon().create();
	}
}
