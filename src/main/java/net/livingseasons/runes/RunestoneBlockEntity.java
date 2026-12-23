package net.livingseasons.runes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;

/** Knows which stone this is. Its name and place are in {@link StoneBook}, so that a map can show stones that are not loaded. */
public class RunestoneBlockEntity extends BlockEntity {
	/** How long a new stone stands before a creeper has climbed it. */
	private static final long GROWN_AFTER = 24000;
	private static final int DRESS_EVERY = 60;

	/** What the client does for a stone every tick. Set by the client. */
	public static Consumer<RunestoneBlockEntity> ambience = stone -> {
	};

	private @Nullable UUID stone;
	private @Nullable UUID owner;
	/** Game time when a player placed it, or -1 if it has always been there. */
	private long placed = -1;
	/** Client only: 0 asleep to 1 awake, so that the runes light up slowly. */
	public float glow;
	public float lastGlow;
	public int age;

	public RunestoneBlockEntity(BlockPos pos, BlockState state) {
		super(Runestones.BLOCK_ENTITY, pos, state);
	}

	public @Nullable UUID stone() {
		return stone;
	}

	public RuneKind kind() {
		return ((RunestoneBlock) getBlockState().getBlock()).kind;
	}

	void placedBy(ServerPlayer player) {
		owner = player.getUUID();
		placed = player.level().getGameTime();
		if (stone != null) {
			// It was written down before we knew who placed it.
			Runestones.forget(player.level().getServer(), stone);
			stone = null;
		}
		writeDown(player.level());
	}

	/** Gives the stone its name and its page in the book. Stones from world generation do this once they first load. */
	private void writeDown(ServerLevel level) {
		StoneBook.Stone entry = stone == null ? null : Runestones.book(level.getServer()).get(stone);
		if (entry != null && entry.at(level.dimension(), worldPosition)) {
			return;
		}
		// New, or a copy of another stone made with commands or a structure block.
		stone = UUID.randomUUID();
		RunestoneBlock block = (RunestoneBlock) getBlockState().getBlock();
		Runestones.write(level.getServer(), new StoneBook.Stone(stone, RuneNames.name(level, worldPosition), level.dimension(), worldPosition, block.kind, block.rock,
			java.util.Optional.ofNullable(owner)));
		setChanged();
		level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
	}

	static void serverTick(Level level, BlockPos pos, BlockState state, RunestoneBlockEntity stone) {
		if (stone.age++ % DRESS_EVERY != 0 || !(level instanceof ServerLevel server)) {
			return;
		}
		if (stone.age == 1) {
			stone.writeDown(server);
		}
		RunestoneBlock block = (RunestoneBlock) state.getBlock();
		boolean grown = stone.placed < 0 || level.getGameTime() - stone.placed > GROWN_AFTER;
		block.dress(level, pos, Dress.of(level, pos, pos.above(block.kind.height), grown));
	}

	static void clientTick(Level level, BlockPos pos, BlockState state, RunestoneBlockEntity stone) {
		stone.age++;
		ambience.accept(stone);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level instanceof ServerLevel server && stone != null) {
			Runestones.forget(server.getServer(), stone);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		stone = input.read("stone", UUIDUtil.CODEC).orElse(null);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		placed = input.getLongOr("placed", -1);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("stone", UUIDUtil.CODEC, stone);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		output.putLong("placed", placed);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return saveCustomOnly(registries);
	}
}
