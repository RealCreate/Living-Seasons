package net.livingseasons.carts;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.livingseasons.LivingSeasons;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Riding;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A cart that animals pull. The animals in front are passengers like those who sit on it, so the game itself keeps them
 * together with the cart and its load: when land unloads, when the driver leaves the game, and through portals.
 *
 * <p>It is driven in one of three ways. A player on the bench drives it from their own game, like a boat. A cart in tow
 * ({@link #follow}) goes where the one in front of it went, which can be a player on foot, a rider or another cart. And
 * other code can send it somewhere with {@link #driveTo}, for caravans of villagers.
 */
public class Cart extends VehicleEntity implements HasCustomInventoryScreen, Container, ExtendedMenuProvider<CartMenu.Opening> {
	static final EntityDataSerializer<CartLook> LOOK_SERIALIZER = EntityDataSerializer.forValueType(CartLook.STREAM_CODEC);
	private static final EntityDataAccessor<CartLook> LOOK = SynchedEntityData.defineId(Cart.class, LOOK_SERIALIZER);
	/** The entity this cart follows, plus one, or 0. */
	private static final EntityDataAccessor<Integer> LEADER = SynchedEntityData.defineId(Cart.class, EntityDataSerializers.INT);
	/** How full it is, from 0 to 8, for the load that you can see. */
	private static final EntityDataAccessor<Integer> LOAD = SynchedEntityData.defineId(Cart.class, EntityDataSerializers.INT);
	/** Driven by other code: players can't get on, open it or break it. */
	private static final EntityDataAccessor<Boolean> GUIDED = SynchedEntityData.defineId(Cart.class, EntityDataSerializers.BOOLEAN);

	/** Blocks per tick on open ground, for every unit of an animal's speed. */
	private static final double PACE = 1.35;
	private static final double ROAD = 1.25;
	private static final double BY_HAND = 0.17;
	private static final double RADIUS = 4.5;
	private static final double STEP = 1.1;
	/** Animals don't walk over an edge that is deeper than this. */
	private static final double DROP = 2.6;
	private static final double LOSE = 28;

	private static final AttributeModifier VIEW = new AttributeModifier(LivingSeasons.id("cart_view"), 3.5, AttributeModifier.Operation.ADD_VALUE);

	private NonNullList<ItemStack> items = NonNullList.withSize(CartTier.MOST_SLOTS, ItemStack.EMPTY);
	private @Nullable UUID leader;
	private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
	private @Nullable Vec3 goal;
	private double goalPace;

	private double speed;
	private double driven;
	private boolean loadChanged = true;

	// What the eye sees, worked out the same way on both sides.
	private @Nullable Vec3 before;
	private float yawBefore;
	private double visualY = Double.NaN;
	private double pace;
	public float steer;
	public float steerO;
	public float pitch;
	public float pitchO;
	public double lift;
	public double liftO;
	/** Blocks rolled so far. */
	public double rolled;
	public double rolledO;
	private double nextStep;
	private double nextCreak;

	public Cart(EntityType<? extends Cart> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	// --- Data ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(LOOK, CartLook.DEFAULT);
		data.define(LEADER, 0);
		data.define(LOAD, 0);
		data.define(GUIDED, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (LOOK.equals(accessor)) {
			refreshDimensions();
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		CartTier tier = tier();
		return EntityDimensions.scalable(tier.boxWidth, tier.boxHeight).withEyeHeight(tier.floor);
	}

	public CartLook look() {
		return entityData.get(LOOK);
	}

	public void setLook(CartLook look) {
		entityData.set(LOOK, look);
	}

	public CartTier tier() {
		return look().tier();
	}

	/** How full it looks, 0 to 8. */
	public int load() {
		return entityData.get(LOAD);
	}

	public boolean isGuided() {
		return entityData.get(GUIDED);
	}

	/** Keeps players off the bench and out of the load, for carts that belong to someone else. */
	public void setGuided(boolean guided) {
		entityData.set(GUIDED, guided);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("look", CartLook.CODEC, look());
		ContainerHelper.saveAllItems(output, items);
		output.storeNullable("leader", UUIDUtil.CODEC, leader);
		output.putBoolean("guided", isGuided());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		setLook(input.read("look", CartLook.CODEC).orElse(CartLook.DEFAULT));
		items = NonNullList.withSize(CartTier.MOST_SLOTS, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, items);
		leader = input.read("leader", UUIDUtil.CODEC).orElse(null);
		setGuided(input.getBooleanOr("guided", false));
		loadChanged = true;
	}

	// --- Who is where ---

	/** Whether this kind of animal can pull a cart. */
	public static boolean pulls(Entity entity) {
		return entity instanceof Mob && entity.is(Carts.PULLERS);
	}

	/** The animals in front. */
	public List<Mob> animals() {
		List<Mob> list = new ArrayList<>(2);
		for (Entity e : getPassengers()) {
			if (e instanceof Mob mob && pulls(mob)) {
				list.add(mob);
			}
		}
		return list;
	}

	/** Everyone who sits on it, the driver first. */
	public List<Entity> riders() {
		List<Entity> list = new ArrayList<>(4);
		for (Entity e : getPassengers()) {
			if (!pulls(e)) {
				list.add(e);
			}
		}
		return list;
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		if (isGuided()) {
			return null;
		}
		for (Entity e : getPassengers()) {
			if (!pulls(e)) {
				return e instanceof Player player ? player : null;
			}
		}
		return null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		if (pulls(passenger)) {
			return animals().size() < tier().animals;
		}
		return riders().size() < tier().seats && !(isGuided() && passenger instanceof Player);
	}

	/** From behind, a player on the bench sees the whole cart and not only the inside of its roof. */
	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		if (passenger instanceof ServerPlayer player) {
			player.getAttribute(Attributes.CAMERA_DISTANCE).addOrUpdateTransientModifier(VIEW);
		}
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		if (passenger instanceof ServerPlayer player) {
			player.getAttribute(Attributes.CAMERA_DISTANCE).removeModifier(VIEW.id());
		}
	}

	/** Puts an animal in front of the cart. False if there is no room. A lead it was on goes back to whoever held it. */
	public boolean harness(Mob animal) {
		if (level().isClientSide() || !pulls(animal) || animal.isBaby() || !animal.isAlive() || animals().size() >= tier().animals) {
			return false;
		}
		if (animal.isLeashed()) {
			if (animal.getLeashHolder() instanceof Player player && !player.isCreative()) {
				animal.removeLeash();
				giveLead(player);
			} else {
				animal.removeLeash();
			}
		}
		animal.ejectPassengers();
		if (!animal.startRiding(this, true, true)) {
			return false;
		}
		animal.getNavigation().stop();
		playSound(SoundEvents.HORSE_SADDLE.value(), 0.8f, 0.9f);
		return true;
	}

	/** Not into the empty hand, because the next click with it is meant for the bench. */
	private void giveLead(Player player) {
		Inventory pack = player.getInventory();
		ItemStack lead = new ItemStack(Items.LEAD);
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < pack.getNonEquipmentItems().size(); i++) {
				ItemStack there = pack.getItem(i);
				if (pass == 0 ? ItemStack.isSameItemSameComponents(there, lead) && there.getCount() < there.getMaxStackSize() : there.isEmpty() && i != pack.getSelectedSlot()) {
					lead.grow(there.getCount());
					pack.setItem(i, lead);
					return;
				}
			}
		}
		spawnAtLocation((ServerLevel) level(), lead);
	}

	/** Lets every animal go. */
	public void unharness() {
		animals().forEach(Entity::stopRiding);
	}

	// --- Where things are on it ---

	/** A place on the cart in the world, from one with x to the left, y up and z ahead. */
	private Vec3 at(double x, double y, double z) {
		double tilt = Math.toRadians(pitch);
		return new Vec3(x, y * Math.cos(tilt) + z * Math.sin(tilt), z * Math.cos(tilt) - y * Math.sin(tilt)).yRot(-getYRot() * Mth.DEG_TO_RAD);
	}

	/** Where animal number i stands, seen from the middle of the cart. */
	private Vec3 spot(int i, int count, float yaw, float steer) {
		CartTier tier = tier();
		double side = count < 2 ? 0 : i == 0 ? 0.52 : -0.52;
		Vec3 pivot = new Vec3(0, 0, tier.length / 2).yRot(-yaw * Mth.DEG_TO_RAD);
		return pivot.add(new Vec3(side, 0, tier.reach() - tier.length / 2).yRot(-(yaw + steer) * Mth.DEG_TO_RAD));
	}

	private Vec3 seat(int i) {
		CartTier tier = tier();
		if (i < 2) {
			double side = tier.seats < 2 ? 0 : i == 0 ? 0.32 : -0.32;
			return new Vec3(side, tier.bench(), tier.length / 2 + 0.02);
		}
		// The others sit on the back and look at the road behind.
		return new Vec3(tier.seats < 4 ? 0 : i == 2 ? 0.34 : -0.34, tier.floor + 0.1, -tier.length / 2 - 0.12);
	}

	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		Vec3 seat = seat(Math.max(0, riders().indexOf(passenger)));
		return position().add(0, lift, 0).add(at(seat.x, seat.y, seat.z));
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		if (!pulls(passenger)) {
			super.positionRider(passenger, move);
			return;
		}
		List<Mob> animals = animals();
		int i = animals.indexOf(passenger);
		Vec3 spot = spot(i, animals.size(), getYRot(), steer);
		double ground = walk(position(), getYRot(), steer, spot);
		// No footing: a wall, a cliff, or land that has not loaded yet.
		double y = Double.isFinite(ground) ? ground : getY();
		// Up and down steps in a few ticks, not at once.
		double now = passenger.getY();
		if (Math.abs(now - y) < 2.5 && passenger.position().distanceToSqr(getX() + spot.x, now, getZ() + spot.z) < 9) {
			y = now + (y - now) * 0.45;
		}
		move.accept(passenger, getX() + spot.x, y, getZ() + spot.z);
		float yaw = getYRot() + steer;
		passenger.setYRot(yaw);
		passenger.setYBodyRot(yaw);
		float head = Mth.wrapDegrees(passenger.getYHeadRot() - yaw);
		passenger.setYHeadRot(yaw + Math.clamp(head, -25f, 25f));
		passenger.resetFallDistance();
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		if (pulls(passenger)) {
			return;
		}
		float ahead = getYRot() + (riders().indexOf(passenger) >= 2 ? 180 : 0);
		passenger.setYBodyRot(ahead);
		float off = Mth.wrapDegrees(passenger.getYRot() - ahead);
		float kept = Math.clamp(off, -120f, 120f);
		passenger.yRotO += kept - off;
		passenger.setYRot(passenger.getYRot() + kept - off);
		passenger.setYHeadRot(passenger.getYRot());
	}

	/** The end of the cart where the next one is tied to. */
	public Vec3 hook(float partial) {
		return getPosition(partial).add(0, Mth.lerp(partial, liftO, lift), 0).add(at(0, tier().floor - 0.12, -tier().length / 2 - 0.2));
	}

	/** Where the rope to the one in front starts: the nose of the shafts. */
	public Vec3 nose() {
		return at(0, 0.75, tier().reach() + (animals().isEmpty() ? 0 : 0.5));
	}

	// --- The ground ---

	/** The top of the ground at a place, looked for from a step above to a drop below. NaN where there is a wall, negative infinity where there is nothing. */
	private double ground(double x, double z, double from) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int top = Mth.floor(from + STEP);
		int bottom = Mth.floor(from - DROP);
		double inX = x - Mth.floor(x);
		double inZ = z - Mth.floor(z);
		for (int y = top; y >= bottom; y--) {
			pos.set(Mth.floor(x), y, Mth.floor(z));
			BlockState state = level().getBlockState(pos);
			VoxelShape shape = state.getCollisionShape(level(), pos);
			if (!shape.isEmpty()) {
				for (AABB box : shape.toAabbs()) {
					if (inX >= box.minX && inX <= box.maxX && inZ >= box.minZ && inZ <= box.maxZ) {
						double height = y + shape.max(Direction.Axis.Y);
						return height > from + STEP ? Double.NaN : height;
					}
				}
			}
			FluidState fluid = state.getFluidState();
			if (fluid.is(FluidTags.WATER) && ground(pos.below()) == null) {
				// Too deep to stand: they swim.
				return y + fluid.getHeight(level(), pos) - 0.85;
			}
		}
		return Double.NEGATIVE_INFINITY;
	}

	/** The block if it holds something up, or null. */
	private @Nullable BlockState ground(BlockPos pos) {
		BlockState state = level().getBlockState(pos);
		return state.getCollisionShape(level(), pos).isEmpty() ? null : state;
	}

	/** Follows the ground from the front of the cart to an animal, step by step. NaN if a wall is in between, negative infinity at a cliff. */
	private double walk(Vec3 from, float yaw, float steer, Vec3 to) {
		Vec3 start = new Vec3(to.x, 0, to.z).normalize().scale(tier().boxWidth / 2);
		double y = from.y;
		int steps = 5;
		for (int i = 1; i <= steps; i++) {
			double t = i / (double) steps;
			double next = ground(from.x + Mth.lerp(t, start.x, to.x), from.z + Mth.lerp(t, start.z, to.z), y);
			if (Double.isNaN(next) || Double.isInfinite(next)) {
				return next;
			}
			y = next;
		}
		return y;
	}

	/** Whether the animals have room to stand if the cart is there. */
	private boolean room(Vec3 where, float yaw, float steer) {
		int count = animals().size();
		Vec3 ahead = new Vec3(0, 0, 0.35).yRot(-(yaw + steer) * Mth.DEG_TO_RAD);
		for (int i = 0; i < count; i++) {
			Vec3 spot = spot(i, count, yaw, steer);
			double y = walk(where, yaw, steer, spot);
			if (Double.isNaN(y) || Double.isInfinite(y)) {
				return false;
			}
			// Their chest, above the knee, because the next step up may be right in front of them.
			double noseX = where.x + spot.x + ahead.x;
			double noseZ = where.z + spot.z + ahead.z;
			if (Double.isInfinite(ground(noseX + ahead.x * 0.6, noseZ + ahead.z * 0.6, y))
				|| !level().noBlockCollision(this, AABB.ofSize(new Vec3(noseX, y + 1.4, noseZ), 0.5, 0.3, 0.5))) {
				return false;
			}
		}
		return true;
	}

	// --- Driving ---

	/** Blocks per tick it can do here with these animals. */
	public double topSpeed() {
		List<Mob> animals = animals();
		if (animals.isEmpty()) {
			return tier() == CartTier.HANDCART ? BY_HAND : 0;
		}
		double sum = 0;
		for (Mob mob : animals) {
			sum += mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
		}
		double top = sum / animals.size() * PACE * (animals.size() > 1 ? 1.15 : 1) * tier().pace;
		BlockState below = level().getBlockState(getOnPos());
		if (below.is(Carts.ROADS)) {
			top *= ROAD;
		} else if (below.is(BlockTags.SAND) || below.is(BlockTags.SNOW)) {
			top *= 0.75;
		}
		if (SkillsConfig.INSTANCE.skills && getControllingPassenger() instanceof Player player) {
			top *= 1 + Leveling.bonus(Skills.data(player), Skill.RIDING, SkillsConfig.INSTANCE.mountSpeedAtMax) + Paths.bonus(player, Path.RIDER);
			if (Paths.has(player, PathPerk.SWIFT_WHEELS)) {
				top *= 1.15;
			}
		}
		return isInWater() ? Math.min(top * 0.5, 0.12) : Math.min(top, 0.75);
	}

	/**
	 * One tick of driving.
	 *
	 * @param throttle 1 is as fast as the animals can, -1 is backwards
	 * @param turn     1 is as sharp to the right as it can, -1 to the left
	 */
	private void drive(double throttle, double turn, double top) {
		if (!loaded(position())) {
			speed = 0;
			setDeltaMovement(Vec3.ZERO);
			return;
		}
		if (throttle > 0 && !loaded(position().add(new Vec3(0, 0, tier().reach() + 2).yRot(-getYRot() * Mth.DEG_TO_RAD)))) {
			// It waits at the edge until the land ahead is there.
			throttle = 0;
			speed = Math.min(speed, 0);
		}
		boolean able = top > 0;
		double wanted = !able ? 0 : throttle >= 0 ? top * throttle : throttle * Math.min(top, 0.1);
		speed += Math.clamp(wanted - speed, -0.03, 0.014);
		if (Math.abs(speed) < 0.002 && wanted == 0) {
			speed = 0;
		}
		// On the spot the animals step aside slowly. The faster it goes, the wider the bend.
		double sharp = Math.toDegrees(Math.abs(speed) / RADIUS);
		float yaw = getYRot() + (float) (able ? Math.clamp(turn, -1, 1) * Math.clamp(sharp, 1.4, 4.5) : 0);
		float nextSteer = steering(yaw - getYRot(), speed);
		boolean stuck = !room(position(), getYRot(), steer);
		if (yaw != getYRot() && (stuck || room(position(), yaw, nextSteer))) {
			setYRot(yaw);
		}
		Vec3 ahead = new Vec3(0, 0, speed).yRot(-getYRot() * Mth.DEG_TO_RAD);
		if (speed > 0 && !stuck && !room(position().add(ahead), getYRot(), steer)) {
			speed = 0;
			ahead = Vec3.ZERO;
		}
		double fall = getDeltaMovement().y;
		if (isInWater() && getFluidHeight(FluidTags.WATER) > 0.6) {
			fall = Math.min(fall * 0.8 + 0.04, 0.1);
		} else {
			fall = (fall - getGravity()) * 0.98;
		}
		if (isInWater() && horizontalCollision && speed != 0) {
			// Out of the water, onto the bank.
			fall = 0.32;
		}
		setDeltaMovement(ahead.x, fall, ahead.z);
		Vec3 from = position();
		move(MoverType.SELF, getDeltaMovement());
		if (horizontalCollision && position().subtract(from).horizontalDistance() < Math.abs(speed) * 0.5) {
			speed *= 0.4;
		}
	}

	private boolean loaded(Vec3 at) {
		return level().getChunkSource().getChunkNow(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4) != null;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.06;
	}

	@Override
	public float maxUpStep() {
		return (float) STEP;
	}

	/** Turns towards a place and goes there. */
	private void head(Vec3 to, double top) {
		double dx = to.x - getX();
		double dz = to.z - getZ();
		float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - getYRot());
		drive(top <= 0 ? 0 : Math.abs(off) > 60 ? 0.35 : 1, off / 10, top);
	}

	/**
	 * Sends the cart to a place in a straight line, for whoever drives it from the server, such as a villager. Call it again
	 * for the next bend. It stops there by itself.
	 *
	 * @param pace 1 is as fast as the animals can
	 */
	public void driveTo(Vec3 place, double pace) {
		goal = place;
		goalPace = pace;
	}

	public void halt() {
		goal = null;
	}

	/** Whether it has arrived where {@link #driveTo} sent it. */
	public boolean arrived() {
		return goal == null;
	}

	// --- In tow ---

	/** Goes after a player or another cart from now on, or stops doing so. */
	public void follow(@Nullable Entity who) {
		leader = who == null ? null : who.getUUID();
		trail.clear();
		entityData.set(LEADER, who == null ? 0 : who.getId() + 1);
	}

	/** The one it goes after, if they are around. */
	public @Nullable Entity leader() {
		int id = entityData.get(LEADER);
		return id == 0 ? null : level().getEntity(id - 1);
	}

	public boolean isInTow() {
		return level().isClientSide() ? entityData.get(LEADER) != 0 : leader != null;
	}

	/** Whether that cart goes after this one, also with others in between. */
	private boolean leads(Cart other) {
		Entity e = other;
		for (int i = 0; i < 32 && e instanceof Cart cart; i++) {
			if (cart == this) {
				return true;
			}
			e = cart.leader();
		}
		return false;
	}

	private void tow() {
		Entity who = ((ServerLevel) level()).getEntity(leader);
		if (who == null || who.isRemoved()) {
			// Not loaded, or not in the game right now. It waits here.
			entityData.set(LEADER, 0);
			trail.clear();
			drive(0, 0, 0);
			return;
		}
		entityData.set(LEADER, who.getId() + 1);
		boolean cart = who instanceof Cart;
		Vec3 end = cart ? ((Cart) who).hook(1) : who.getRootVehicle().position();
		if (end.distanceTo(position()) > LOSE) {
			follow(null);
			drive(0, 0, 0);
			return;
		}
		if (trail.isEmpty() || trail.getLast().distanceToSqr(end) > 0.36) {
			trail.add(end);
		}
		double reach = tier().reach();
		while (trail.size() > 1 && flat(trail.getFirst()) < reach + 0.4) {
			trail.removeFirst();
		}
		double gap = flat(end) - reach - (cart ? 1.6 : 2.2);
		double top = topSpeed();
		if (who instanceof Player && top == 0) {
			drive(0, 0, 0);
			return;
		}
		// A little faster than the one in front, to catch up.
		double pace = Math.clamp(gap * 0.12, 0, Math.max(top, cart ? ((Cart) who).pace * 1.3 : top));
		if (pace < 0.02) {
			drive(0, 0, top);
		} else {
			head(trail.getFirst(), pace);
		}
	}

	private double flat(Vec3 p) {
		return Math.sqrt((p.x - getX()) * (p.x - getX()) + (p.z - getZ()) * (p.z - getZ()));
	}

	// --- Every tick ---

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.EVENTS;
	}

	@Override
	public void tick() {
		if (getHurtTime() > 0) {
			setHurtTime(getHurtTime() - 1);
		}
		if (getDamage() > 0) {
			setDamage(getDamage() - 1);
		}
		super.tick();
		if (isLocalInstanceAuthoritative()) {
			if (getControllingPassenger() instanceof Player player) {
				drive(Mth.sign(player.zza), -Mth.sign(player.xxa), topSpeed());
			} else if (level().isClientSide()) {
				setDeltaMovement(Vec3.ZERO);
			} else if (goal != null) {
				if (flat(goal) < 1.2) {
					goal = null;
					drive(0, 0, topSpeed());
				} else {
					head(goal, topSpeed() * goalPace);
				}
			} else if (leader != null) {
				tow();
			} else {
				drive(0, 0, topSpeed());
			}
		} else {
			setDeltaMovement(Vec3.ZERO);
			speed = 0;
		}
		applyEffectsFromBlocks();
		look(position());
		if (level() instanceof ServerLevel) {
			serverTick();
		} else {
			sounds();
		}
	}

	private void serverTick() {
		if (loadChanged) {
			loadChanged = false;
			int full = 0;
			for (int i = 0; i < getContainerSize(); i++) {
				full += items.get(i).isEmpty() ? 0 : 1;
			}
			entityData.set(LOAD, full == 0 ? 0 : Math.clamp(Mth.ceil(full * 8f / getContainerSize()), 1, 8));
		}
		if (pace > 0.03) {
			for (Mob mob : animals()) {
				if (mob instanceof AbstractHorse horse && horse.isEating()) {
					horse.setEating(false);
				}
			}
		}
		if (getControllingPassenger() instanceof ServerPlayer player) {
			if (leader != null) {
				follow(null);
			}
			driven += pace < 2 ? pace : 0;
			if (driven >= 40) {
				Riding.drove(player, (int) driven);
				driven -= (int) driven;
			}
		}
	}

	private float steering(float turned, double pace) {
		if (Math.abs(turned) < 0.01f) {
			return steer * 0.8f;
		}
		double angle = Math.abs(pace) < 0.03 ? Math.signum(turned) * 22 : Math.toDegrees(Math.atan(Math.toRadians(turned) * tier().reach() / Math.abs(pace)));
		return steer + ((float) Math.clamp(angle, -32, 32) - steer) * 0.25f;
	}

	/** Tilts the cart with the land, turns the wheels, and swings the shafts into the bend. */
	private void look(Vec3 now) {
		steerO = steer;
		pitchO = pitch;
		liftO = lift;
		rolledO = rolled;
		if (before == null || before.distanceToSqr(now) > 25) {
			before = now;
			yawBefore = getYRot();
			visualY = now.y;
		}
		Vec3 ahead = new Vec3(0, 0, 1).yRot(-getYRot() * Mth.DEG_TO_RAD);
		Vec3 way = now.subtract(before);
		double rolling = way.x * ahead.x + way.z * ahead.z;
		pace = Math.sqrt(way.x * way.x + way.z * way.z);
		rolled += rolling;
		steer = steering(Mth.wrapDegrees(getYRot() - yawBefore), rolling);
		before = now;
		yawBefore = getYRot();

		double axle = tier().length / 2 - 0.35;
		double front = ground(now.x + ahead.x * axle, now.z + ahead.z * axle, now.y);
		double back = ground(now.x - ahead.x * axle, now.z - ahead.z * axle, now.y);
		front = Math.abs(front - now.y) <= 1.6 ? front : now.y;
		back = Math.abs(back - now.y) <= 1.6 ? back : now.y;
		boolean firm = !isInWater() && Math.abs(front - now.y) + Math.abs(back - now.y) < 3;
		float tilt = firm ? (float) Math.toDegrees(Math.atan2(front - back, axle * 2)) : 0;
		pitch += (Math.clamp(tilt, -28, 28) - pitch) * 0.25f;
		double y = firm ? (front + back) / 2 : now.y;
		visualY = Double.isNaN(visualY) || Math.abs(visualY - y) > 3 ? y : visualY + (y - visualY) * 0.35;
		lift = visualY - now.y;
	}

	/** Blocks per tick it moves right now, for the legs of the animals. */
	public double pace() {
		return pace;
	}

	private void sounds() {
		if (isSilent()) {
			return;
		}
		double gone = Math.abs(rolled - rolledO);
		nextStep += gone;
		nextCreak += gone;
		List<Mob> animals = animals();
		if (nextStep > 1.1 && !animals.isEmpty()) {
			nextStep = 0;
			Mob mob = animals.get(random.nextInt(animals.size()));
			boolean wood = level().getBlockState(mob.getOnPos()).is(BlockTags.MINEABLE_WITH_AXE);
			level().playLocalSound(mob.getX(), mob.getY(), mob.getZ(), wood ? SoundEvents.HORSE_STEP_WOOD : SoundEvents.HORSE_STEP, SoundSource.NEUTRAL, 0.22f, 0.9f + random.nextFloat() * 0.2f, false);
		}
		if (nextCreak > 5) {
			nextCreak = random.nextDouble() * 2;
			level().playLocalSound(getX(), getY() + 0.5, getZ(), SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.NEUTRAL, 0.1f, 0.5f + random.nextFloat() * 0.15f, false);
		}
	}

	// --- Being used ---

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (isGuided()) {
			return InteractionResult.PASS;
		}
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		boolean lead = player.getItemInHand(hand).is(Items.LEAD);
		if (level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (harnessFrom(player)) {
			return InteractionResult.SUCCESS;
		}
		if (lead) {
			tie(player);
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			openCustomInventoryScreen(player);
			return InteractionResult.SUCCESS;
		}
		if (player.getVehicle() instanceof Mob mount && pulls(mount)) {
			if (harness(mount)) {
				player.startRiding(this, true, true);
			} else {
				say(player, "no_room");
			}
			return InteractionResult.SUCCESS;
		}
		if (player.getVehicle() == null && riders().size() < tier().seats && player.startRiding(this)) {
			if (getControllingPassenger() == player && topSpeed() == 0) {
				say(player, "no_animals");
			}
			return InteractionResult.SUCCESS;
		}
		if (player.getVehicle() == null) {
			openCustomInventoryScreen(player);
		}
		return InteractionResult.SUCCESS;
	}

	/** Harnesses the animals that the player leads. True if there were any. */
	private boolean harnessFrom(Player player) {
		int led = 0;
		int done = 0;
		boolean wild = false;
		for (Leashable leashed : Leashable.leashableLeashedTo(player)) {
			if (leashed instanceof Mob mob && pulls(mob)) {
				led++;
				if (mob instanceof AbstractHorse horse && !horse.isTamed()) {
					wild = true;
				} else if (harness(mob)) {
					done++;
				}
			}
		}
		if (led > 0 && done == 0) {
			say(player, wild ? "wild" : "no_room");
		}
		return led > 0;
	}

	/** A click with a lead: the cart comes along, stops doing so, or is tied behind this one. */
	private void tie(Player player) {
		for (Cart other : level().getEntitiesOfClass(Cart.class, getBoundingBox().inflate(24), c -> c != this && player.getUUID().equals(c.leader))) {
			if (other.leads(this)) {
				say(player, "circle");
			} else if (level().getEntitiesOfClass(Cart.class, getBoundingBox().inflate(24), c -> getUUID().equals(c.leader)).isEmpty()) {
				other.follow(this);
				playSound(SoundEvents.LEAD_TIED, 1, 1);
				say(player, "hitched");
			} else {
				say(player, "taken");
			}
			return;
		}
		if (leader != null) {
			follow(null);
			playSound(SoundEvents.LEAD_UNTIED, 1, 1);
			say(player, "untied");
		} else if (topSpeed() == 0) {
			say(player, "no_animals");
		} else {
			follow(player);
			playSound(SoundEvents.LEAD_TIED, 1, 1);
			say(player, "follows");
		}
	}

	static void say(Player player, String key) {
		if (player instanceof ServerPlayer sp) {
			sp.sendSystemMessage(Component.translatable("livingseasons.cart.say." + key), true);
		}
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		if (pulls(passenger)) {
			return passenger.position();
		}
		// Next to the bench, on the side they look to first.
		float side = Mth.wrapDegrees(passenger.getYRot() - getYRot()) >= 0 ? -1 : 1;
		double out = tier().boxWidth / 2 + 0.5;
		for (float s : new float[]{side, -side}) {
			for (double along : new double[]{tier().length / 2 - 0.3, 0, -tier().length / 2 + 0.3}) {
				Vec3 spot = new Vec3(s * out, 0, along).yRot(-getYRot() * Mth.DEG_TO_RAD).add(position());
				double y = ground(spot.x, spot.z, getY());
				if (Double.isFinite(y) && level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(spot.x, y, spot.z))) {
					return new Vec3(spot.x, y, spot.z);
				}
			}
		}
		return super.getDismountLocationForPassenger(passenger);
	}

	// --- Being hit ---

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		// Only by hand. No monster, fire or explosion takes a cart and its load away.
		if (isGuided() || isRemoved() || !(source.getEntity() instanceof Player player) || source.getDirectEntity() != player) {
			return false;
		}
		if (!isEmpty()) {
			setHurtDir(-getHurtDir());
			setHurtTime(6);
			setDamage(8);
			markHurt();
			say(player, "not_empty");
			return true;
		}
		return super.hurtServer(level, source, damage);
	}

	@Override
	protected void destroy(ServerLevel level, DamageSource source) {
		kill(level);
		if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
			spawnAtLocation(level, asItem());
		}
	}

	/** This cart as an item, with its level and looks. */
	public ItemStack asItem() {
		ItemStack stack = new ItemStack(Carts.ITEM);
		stack.set(Carts.LOOK, look());
		if (hasCustomName()) {
			stack.set(DataComponents.CUSTOM_NAME, getCustomName());
		}
		return stack;
	}

	@Override
	public void remove(RemovalReason reason) {
		if (!level().isClientSide() && reason.shouldDestroy()) {
			Containers.dropContents(level(), this, this);
		}
		super.remove(reason);
	}

	@Override
	protected Item getDropItem() {
		return Carts.ITEM;
	}

	@Override
	public ItemStack getPickResult() {
		return asItem();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean canBeCollidedWith(@Nullable Entity other) {
		return true;
	}

	@Override
	public boolean canCollideWith(Entity other) {
		return other.canBeCollidedWith(this) && !isPassengerOfSameVehicle(other);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean dismountsUnderwater() {
		return false;
	}

	@Override
	protected Component getTypeName() {
		return tier().title();
	}

	// --- The load ---

	@Override
	public void openCustomInventoryScreen(Player player) {
		if (player instanceof ServerPlayer && !isGuided()) {
			player.openMenu(this);
		}
	}

	@Override
	public CartMenu.Opening getScreenOpeningData(ServerPlayer player) {
		return new CartMenu.Opening(getId(), getContainerSize());
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new CartMenu(id, inventory, this, this);
	}

	@Override
	public int getContainerSize() {
		return tier().slots;
	}

	@Override
	public boolean isEmpty() {
		return items.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		loadChanged = true;
		return ContainerHelper.removeItem(items, slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		loadChanged = true;
		return ContainerHelper.takeItem(items, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		loadChanged = true;
		items.set(slot, stack);
		stack.limitSize(getMaxStackSize(stack));
	}

	@Override
	public void setChanged() {
		loadChanged = true;
	}

	@Override
	public boolean stillValid(Player player) {
		return !isRemoved() && (player.getVehicle() == this || player.isWithinEntityInteractionRange(getBoundingBox(), 4));
	}

	@Override
	public void clearContent() {
		loadChanged = true;
		items.clear();
	}

}
