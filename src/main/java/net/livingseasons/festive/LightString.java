package net.livingseasons.festive;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * One end of a string of lights. The other end is another of these, up to {@link LightsItem#REACH} blocks away. The first end
 * draws the whole string. When one end goes, the other goes too, at once or as soon as its land is loaded.
 */
public class LightString extends BlockAttachedEntity {
	/** The hook, from the middle of the bottom of its block. */
	private static final EntityDataAccessor<Vector3fc> HOOK = SynchedEntityData.defineId(LightString.class, EntityDataSerializers.VECTOR3);
	/** From this hook to the other one. */
	private static final EntityDataAccessor<Vector3fc> SPAN = SynchedEntityData.defineId(LightString.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Boolean> COLORED = SynchedEntityData.defineId(LightString.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> FIRST = SynchedEntityData.defineId(LightString.class, EntityDataSerializers.BOOLEAN);

	public LightString(EntityType<? extends LightString> type, Level level) {
		super(type, level);
	}

	LightString(Level level, BlockPos on, Vec3 hook, Vec3 other, boolean colored, boolean first) {
		super(Festive.LIGHTS, level, on);
		entityData.set(HOOK, hook.subtract(Vec3.atBottomCenterOf(on)).toVector3f());
		entityData.set(SPAN, other.subtract(hook).toVector3f());
		entityData.set(COLORED, colored);
		entityData.set(FIRST, first);
		setPos(on.getX(), on.getY(), on.getZ());
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(HOOK, new Vector3f());
		data.define(SPAN, new Vector3f());
		data.define(COLORED, false);
		data.define(FIRST, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (HOOK.equals(accessor) && pos != null) {
			recalculateBoundingBox();
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("hook", Vec3.CODEC, new Vec3(entityData.get(HOOK)));
		output.store("span", Vec3.CODEC, span());
		output.putBoolean("colored", isColored());
		output.putBoolean("first", isFirst());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(HOOK, input.read("hook", Vec3.CODEC).orElse(Vec3.ZERO).toVector3f());
		entityData.set(SPAN, input.read("span", Vec3.CODEC).orElse(Vec3.ZERO).toVector3f());
		entityData.set(COLORED, input.getBooleanOr("colored", false));
		entityData.set(FIRST, input.getBooleanOr("first", false));
		recalculateBoundingBox();
	}

	public Vec3 hook() {
		return Vec3.atBottomCenterOf(pos).add(new Vec3(entityData.get(HOOK)));
	}

	public Vec3 span() {
		return new Vec3(entityData.get(SPAN));
	}

	public boolean isColored() {
		return entityData.get(COLORED);
	}

	/** Whether this end draws the string. */
	public boolean isFirst() {
		return entityData.get(FIRST);
	}

	@Override
	protected void recalculateBoundingBox() {
		setPosRaw(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		setBoundingBox(AABB.ofSize(hook(), 0.26, 0.26, 0.26));
	}

	@Override
	public boolean survives() {
		return !level().getBlockState(pos).getShape(level(), pos).isEmpty();
	}

	/** The other end, if its land is there. */
	private @Nullable LightString other() {
		Vec3 at = hook().add(span());
		return level().getEntitiesOfClass(LightString.class, AABB.ofSize(at, 0.4, 0.4, 0.4), o -> o != this && o.isFirst() != isFirst()
			&& o.hook().distanceToSqr(at) < 0.001 && o.span().add(span()).lengthSqr() < 0.001).stream().findFirst().orElse(null);
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved() || !(level() instanceof ServerLevel level) || tickCount % 10 != 0) {
			return;
		}
		if (!survives()) {
			discard();
			dropItem(level, null);
		} else if (tickCount % 100 == 50 && level.areEntitiesLoaded(ChunkPos.containing(BlockPos.containing(hook().add(span()))).pack()) && other() == null) {
			// Its other end went while this one was out of the world. That one has dropped the string.
			discard();
		}
	}

	@Override
	public void dropItem(ServerLevel level, @Nullable Entity by) {
		playSound(SoundEvents.LEAD_UNTIED, 1, 1.4f);
		LightString other = other();
		if (other != null) {
			other.discard();
		}
		if (level.getGameRules().get(GameRules.ENTITY_DROPS) && !(by instanceof Player player && player.isCreative())) {
			level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, hook().x, hook().y - 0.2, hook().z, getPickResult()));
		}
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(isColored() ? Festive.COLORED_ITEM : Festive.WARM_ITEM);
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 112 * 112;
	}

	@Override
	public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
		return new ClientboundAddEntityPacket(this, 0, getPos());
	}
}
