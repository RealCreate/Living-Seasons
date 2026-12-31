package net.livingseasons.festive;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A wreath on a wall or a door. It belongs to the block it hangs on, and finds its place from how that block stands now, so it
 * swings along with a door. On a door it always hangs on the upper half, and clicks go through it to the door.
 */
public class Wreath extends BlockAttachedEntity {
	private static final EntityDataAccessor<Direction> SIDE = SynchedEntityData.defineId(Wreath.class, EntityDataSerializers.DIRECTION);
	private static final EntityDataAccessor<Boolean> BOW = SynchedEntityData.defineId(Wreath.class, EntityDataSerializers.BOOLEAN);

	/** Half as wide as it is, and how thick. */
	private static final double HALF = 0.4, THICK = 0.17;

	/** Villagers hung it up. They take it down when winter ends, and it gives nothing. */
	private boolean theirs;
	private @Nullable BlockState before;

	public Wreath(EntityType<? extends Wreath> type, Level level) {
		super(type, level);
	}

	Wreath(Level level, BlockPos on, Direction side, boolean bow, boolean theirs) {
		super(Festive.WREATH, level, on);
		this.theirs = theirs;
		entityData.set(SIDE, side);
		entityData.set(BOW, bow);
		setPos(on.getX(), on.getY(), on.getZ());
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(SIDE, Direction.NORTH);
		data.define(BOW, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (SIDE.equals(accessor) && pos != null) {
			recalculateBoundingBox();
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("side", Direction.CODEC, entityData.get(SIDE));
		output.putBoolean("bow", hasBow());
		output.putBoolean("theirs", theirs);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(SIDE, input.read("side", Direction.CODEC).filter(d -> d.getAxis().isHorizontal()).orElse(Direction.NORTH));
		entityData.set(BOW, input.getBooleanOr("bow", false));
		theirs = input.getBooleanOr("theirs", false);
		recalculateBoundingBox();
	}

	public boolean hasBow() {
		return entityData.get(BOW);
	}

	Direction side() {
		return entityData.get(SIDE);
	}

	public boolean isTheirs() {
		return theirs;
	}

	/** The way it looks now. The side it was hung on turns with an open door. */
	public Direction facing() {
		Direction side = entityData.get(SIDE);
		BlockState on = level().getBlockState(pos);
		if (!(on.getBlock() instanceof DoorBlock) || !on.getValue(DoorBlock.OPEN)) {
			return side;
		}
		return on.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT ? side.getCounterClockWise() : side.getClockWise();
	}

	/** Where its back touches the block. */
	public Vec3 spot() {
		Direction to = facing();
		var shape = level().getBlockState(pos).getShape(level(), pos);
		double out = shape.isEmpty() ? 0.5 : to.getAxisDirection() == Direction.AxisDirection.POSITIVE ? shape.max(to.getAxis()) - 0.5 : 0.5 - shape.min(to.getAxis());
		return Vec3.atCenterOf(pos).add(to.getStepX() * out, 0, to.getStepZ() * out);
	}

	@Override
	protected void recalculateBoundingBox() {
		setPosRaw(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		Direction to = facing();
		Vec3 middle = spot().add(to.getStepX() * THICK / 2, 0, to.getStepZ() * THICK / 2);
		boolean alongX = to.getAxis() == Direction.Axis.X;
		setBoundingBox(AABB.ofSize(middle, alongX ? THICK : HALF * 2, HALF * 2, alongX ? HALF * 2 : THICK));
	}

	/** Whether a wreath can hang there: on doors, and on walls that are firm in the middle. */
	static boolean fits(Level level, BlockPos on, Direction side) {
		BlockState state = level.getBlockState(on);
		if (!side.getAxis().isHorizontal()) {
			return false;
		}
		if (state.getBlock() instanceof DoorBlock) {
			return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER && state.getValue(DoorBlock.FACING).getAxis() == side.getAxis();
		}
		return state.isFaceSturdy(level, on, side) && level.getBlockState(on.relative(side)).getCollisionShape(level, on.relative(side)).isEmpty();
	}

	@Override
	public boolean survives() {
		return fits(level(), pos, entityData.get(SIDE));
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved()) {
			return;
		}
		BlockState now = level().getBlockState(pos);
		if (now != before) {
			before = now;
			recalculateBoundingBox();
			if (level() instanceof ServerLevel level && !survives()) {
				discard();
				dropItem(level, null);
				return;
			}
		}
		if (theirs && level() instanceof ServerLevel level && tickCount % 100 == 40 && !Festive.isSeason()) {
			playSound(SoundEvents.AZALEA_LEAVES.breakSound().orElseThrow(), 0.8f, 1);
			Festive.leaves(level, getBoundingBox().getCenter());
			discard();
		}
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		BlockState on = level().getBlockState(pos);
		if (hand != InteractionHand.MAIN_HAND || !(on.getBlock() instanceof DoorBlock)) {
			return InteractionResult.PASS;
		}
		return on.useWithoutItem(level(), player, new BlockHitResult(location, facing(), pos, false));
	}

	@Override
	public void dropItem(ServerLevel level, @Nullable Entity by) {
		playSound(SoundEvents.AZALEA_LEAVES.breakSound().orElseThrow(), 1, 1);
		Festive.leaves(level, getBoundingBox().getCenter());
		if (theirs) {
			if (by instanceof Player) {
				Festive.leaveBare(level, pos);
			}
			return;
		}
		if (level.getGameRules().get(GameRules.ENTITY_DROPS) && !(by instanceof Player player && player.isCreative())) {
			spawnAtLocation(level, getPickResult());
		}
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(hasBow() ? Festive.BOW_WREATH_ITEM : Festive.WREATH_ITEM);
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
		return new ClientboundAddEntityPacket(this, 0, getPos());
	}
}
