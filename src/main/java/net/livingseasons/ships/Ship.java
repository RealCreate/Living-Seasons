package net.livingseasons.ships;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.livingseasons.LivingSeasons;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.carts.Cage;
import net.livingseasons.carts.Cargo;
import net.livingseasons.carts.Cart;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.survival.TerrainEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A ship of one of six levels, from a rowboat to a dragon ship. Whoever is at the helm steers it from their own game, like a
 * boat of the game itself. Friends, animals and cages are passengers, so the game keeps them together with it.
 *
 * <p>The game knows only a square box around the middle of an entity. A ship is much longer, so it looks for itself whether
 * its whole hull has room ({@link #fits}), and where a click meets it ({@link #touched}).
 */
public class Ship extends VehicleEntity implements HasCustomInventoryScreen, Container, ExtendedMenuProvider<ShipMenu.Opening> {
	static final EntityDataSerializer<ShipLook> LOOK_SERIALIZER = EntityDataSerializer.forValueType(ShipLook.STREAM_CODEC);
	static final EntityDataSerializer<Crew> CREW_SERIALIZER = EntityDataSerializer.forValueType(Crew.STREAM_CODEC);
	private static final EntityDataAccessor<ShipLook> LOOK = SynchedEntityData.defineId(Ship.class, LOOK_SERIALIZER);
	private static final EntityDataAccessor<Crew> CREW = SynchedEntityData.defineId(Ship.class, CREW_SERIALIZER);
	/** How full it is, from 0 to 8, for the load that you can see. */
	private static final EntityDataAccessor<Integer> LOAD = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);

	/** How much faster the strongest wind from behind makes it. */
	private static final double TAILWIND = 0.2;
	private static final double OVER_LAND = 0.05;
	/** How far above the keel the hull needs room, without the mast. */
	private static final double HEADROOM = 1.7;
	/** Ticks until a cannon is loaded again. */
	static final int RELOAD = 60;

	private NonNullList<ItemStack> items = NonNullList.withSize(ShipTier.MOST_SLOTS, ItemStack.EMPTY);
	private boolean loadChanged = true;

	private double speed;
	private double turning;
	private final long[] fired = {-RELOAD, -RELOAD};

	// What the eye sees, worked out the same way on both sides.
	private @Nullable Vec3 before;
	private float yawBefore;
	private double pace;
	private double ahead;
	public float pitch;
	public float pitchO;
	public float roll;
	public float rollO;
	public double lift;
	public double liftO;
	/** Blocks gone so far, for the oars. */
	public double gone;
	public double goneO;
	/** 1 with the sails set, 0 with them rolled up. */
	public float sails;
	public float sailsO;
	/** 1 with the masts laid down, 0 with them up. */
	public float down;
	public float downO;
	private double nextStroke;
	/** Sails set although nobody is on board, for pictures. */
	public boolean showOff;

	public Ship(EntityType<? extends Ship> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	// --- Data ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(LOOK, ShipLook.DEFAULT);
		data.define(CREW, Crew.NOBODY);
		data.define(LOAD, 0);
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
		ShipTier tier = tier();
		return EntityDimensions.scalable(tier.beam, tier.floor + tier.side + 0.1f).withEyeHeight(tier.floor);
	}

	public ShipLook look() {
		return entityData.get(LOOK);
	}

	public void setLook(ShipLook look) {
		entityData.set(LOOK, look);
	}

	public ShipTier tier() {
		return look().tier();
	}

	public Crew crew() {
		return entityData.get(CREW);
	}

	public void setCrew(Crew crew) {
		entityData.set(CREW, crew);
	}

	/** How full it looks, 0 to 8. */
	public int load() {
		return entityData.get(LOAD);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("look", ShipLook.CODEC, look());
		output.store("crew", Crew.CODEC, crew());
		ContainerHelper.saveAllItems(output, items);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		setLook(input.read("look", ShipLook.CODEC).orElse(ShipLook.DEFAULT));
		setCrew(input.read("crew", Crew.CODEC).orElse(Crew.NOBODY));
		items = NonNullList.withSize(ShipTier.MOST_SLOTS, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, items);
		loadChanged = true;
	}

	// --- Who is where ---

	/** The animals, monsters, dragons and cages on deck. */
	public List<Entity> cargo() {
		return getPassengers().stream().filter(Cargo::isStowed).toList();
	}

	/** Everyone who sits on it. */
	public List<Entity> riders() {
		return getPassengers().stream().filter(e -> !Cargo.isStowed(e)).toList();
	}

	/** Whoever is at the helm: the first one on board who may be there. */
	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		for (Entity e : getPassengers()) {
			if (e instanceof Player player && crew().allows(player)) {
				return player;
			}
		}
		return null;
	}

	/** Which seat someone has. The helm stays free for the crew. */
	private int seatOf(Entity rider) {
		Entity helm = getControllingPassenger();
		if (rider == helm) {
			return 0;
		}
		int i = 1;
		for (Entity e : riders()) {
			if (e == rider) {
				break;
			}
			i += e == helm ? 0 : 1;
		}
		return Math.min(i, tier().seats.size() - 1);
	}

	/** Whether there is a seat for this one. */
	private boolean seatFree(Entity who) {
		int others = riders().size();
		return others < tier().seats.size() - (getControllingPassenger() == null && !(who instanceof Player p && crew().allows(p)) ? 1 : 0);
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return Cargo.isStowed(passenger) || seatFree(passenger);
	}

	/** From behind, a player on board sees the whole ship. */
	private AttributeModifier view() {
		return new AttributeModifier(LivingSeasons.id("ship_view"), 1 + tier().length * 0.7, AttributeModifier.Operation.ADD_VALUE);
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		if (passenger instanceof ServerPlayer player) {
			player.getAttribute(Attributes.CAMERA_DISTANCE).addOrUpdateTransientModifier(view());
		}
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		if (!level().isClientSide() && !isRemoved() && passenger instanceof Mob && Cargo.isStowed(passenger)) {
			Cargo.wake(passenger);
		}
		if (passenger instanceof ServerPlayer player) {
			player.getAttribute(Attributes.CAMERA_DISTANCE).removeModifier(view().id());
		}
	}

	// --- Animals on deck ---

	/** Room for two next to each other. */
	private record Row(Entity left, @Nullable Entity right, double length) {
	}

	private static double lengthOf(Entity e) {
		return e instanceof Cage cage ? cage.depth() : e.getAttachedOrElse(Cargo.STOWED, 1f);
	}

	/** Who stands where: small ones in pairs, large ones alone, in the order in which they came. */
	private List<Row> rows(List<Entity> cargo) {
		List<Row> rows = new ArrayList<>(6);
		for (Entity e : cargo) {
			Row last = rows.isEmpty() ? null : rows.getLast();
			if (last != null && last.right == null && last.left.getBbWidth() + e.getBbWidth() <= tier().hold.width() + 0.1) {
				rows.set(rows.size() - 1, new Row(last.left, e, Math.max(last.length, lengthOf(e))));
			} else {
				rows.add(new Row(e, null, lengthOf(e)));
			}
		}
		return rows;
	}

	private static double sum(List<Row> rows) {
		return rows.stream().mapToDouble(Row::length).sum();
	}

	/** The place of one of the cargo, from the middle of the ship. */
	private Vec3 stand(Entity who) {
		ShipTier tier = tier();
		List<Row> rows = rows(cargo());
		double z = (tier.hold.from() + tier.hold.to() + sum(rows)) / 2;
		for (Row row : rows) {
			if (row.left == who || row.right == who) {
				double side = row.right == null ? 0 : Math.min(tier.hold.width() / 4, row.right.getBbWidth() / 2 + 0.05) * (row.left == who ? 1 : -1);
				return new Vec3(side, tier.floor, z - row.length / 2);
			}
			z -= row.length;
		}
		return new Vec3(0, tier.floor, 0);
	}

	/** Why this one does not fit on deck, as the key of a message, or null if it does. */
	private @Nullable String tooMuch(Entity who) {
		ShipTier tier = tier();
		if (who instanceof Cage && tier.ordinal() < ShipTier.RIVER_BARGE.ordinal()) {
			return "cage_small";
		}
		if (who.getBbWidth() > tier.hold.width() || who.getBbHeight() > tier.hold.head() || Cargo.length(who) > tier.hold.length() + 0.35) {
			return "too_big";
		}
		List<Entity> all = new ArrayList<>(cargo());
		all.add(who);
		if (all.size() > tier.animals) {
			return "deck_full";
		}
		who.setAttached(Cargo.STOWED, Cargo.length(who));
		return sum(rows(all)) > tier.hold.length() + 0.35 ? "deck_full" : null;
	}

	/** Brings a cage, or someone who agrees to it, on board. Tells the player why if it does not work. */
	private boolean stow(Player player, Entity who) {
		String refusal = who instanceof Mob mob ? Cargo.refusal(player, mob) : null;
		if (refusal != null) {
			Cart.say(player, refusal);
			return false;
		}
		String no = tooMuch(who);
		if (no != null) {
			who.removeAttached(Cargo.STOWED);
			say(player, no);
			return false;
		}
		return stow(who);
	}

	/** Brings a cage or someone on board, no questions asked. False if there is no room. */
	public boolean stow(Entity who) {
		if (level().isClientSide() || !(who instanceof Mob || who instanceof Cage) || who.getVehicle() == this) {
			return false;
		}
		if (tooMuch(who) != null) {
			who.removeAttached(Cargo.STOWED);
			return false;
		}
		if (who instanceof Mob mob) {
			Cargo.settle(mob);
		}
		if (who instanceof Leashable leashed) {
			leashed.removeLeash();
		}
		if (!who.startRiding(this, true, true)) {
			who.removeAttached(Cargo.STOWED);
			return false;
		}
		playSound(SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.8f, 0.8f);
		return true;
	}

	/** Puts one of the cargo on land. False, and they stay on board, if there is no land next to the ship. */
	public boolean land(Entity who) {
		if (shore(who) == null) {
			return false;
		}
		who.stopRiding();
		return true;
	}

	/** Puts everyone on deck on land. False if someone had to stay on board. */
	public boolean unload() {
		boolean all = true;
		for (Entity who : cargo()) {
			all &= land(who);
		}
		return all;
	}

	// --- Where things are on it ---

	/** A place on the ship as seen from its middle in the world, from one with x to the left, y up and z ahead. */
	private Vec3 at(double x, double y, double z) {
		double lean = Math.toRadians(roll), tilt = Math.toRadians(pitch);
		double rx = x * Math.cos(lean) - y * Math.sin(lean);
		double ry = y * Math.cos(lean) + x * Math.sin(lean);
		return new Vec3(rx, ry * Math.cos(tilt) + z * Math.sin(tilt), z * Math.cos(tilt) - ry * Math.sin(tilt)).yRot(-getYRot() * Mth.DEG_TO_RAD);
	}

	private Vec3 flat(double x, double y, double z, float yaw) {
		return new Vec3(x, y, z).yRot(-yaw * Mth.DEG_TO_RAD);
	}

	/** How high the deck is at the helm: the largest ships have a small deck of its own for it. */
	public static float helmDeck(ShipTier tier) {
		return tier.ordinal() >= ShipTier.TRADING_SHIP.ordinal() ? 0.35f : 0;
	}

	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		Vec3 spot;
		if (Cargo.isStowed(passenger)) {
			spot = stand(passenger);
		} else {
			int i = seatOf(passenger);
			spot = tier().seats.get(i).add(0, tier().floor + 0.3 + (i == 0 ? helmDeck(tier()) : 0), 0);
		}
		return position().add(0, lift, 0).add(at(spot.x, spot.y, spot.z));
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		if (Cargo.isStowed(passenger)) {
			Vec3 place = getPassengerRidingPosition(passenger);
			move.accept(passenger, place.x, place.y, place.z);
			Cage.still(passenger, getYRot());
			return;
		}
		super.positionRider(passenger, move);
		if (passenger instanceof LivingEntity) {
			passenger.setYBodyRot(getYRot());
			passenger.resetFallDistance();
		}
		if (isLocalInstanceAuthoritative() && turning != 0) {
			// They turn with the ship, as in a boat.
			passenger.setYRot(passenger.getYRot() + (float) turning);
			passenger.setYHeadRot(passenger.getYHeadRot() + (float) turning);
		}
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		if (!Cargo.isStowed(passenger)) {
			passenger.setYBodyRot(getYRot());
		}
	}

	// --- The whole hull ---

	/** A place in the world, seen from the middle of the ship: x to the left, y up, z ahead. */
	private Vec3 local(Vec3 world) {
		return world.subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD);
	}

	private AABB hull() {
		ShipTier tier = tier();
		return new AABB(-tier.beam / 2, 0, -tier.length / 2, tier.beam / 2, tier.floor + tier.side + 0.5, tier.length / 2);
	}

	/** Where a look meets the ship, or null. */
	public @Nullable Vec3 touched(Vec3 eye, Vec3 way, double reach) {
		Vec3 from = local(eye);
		Vec3 to = local(eye.add(way.scale(reach)));
		return hull().clip(from, to).map(p -> p.yRot(-getYRot() * Mth.DEG_TO_RAD).add(position())).orElse(null);
	}

	/** How far someone is from its hull. */
	public double distanceFromHull(Vec3 world) {
		return Math.sqrt(hull().distanceToSqr(local(world)));
	}

	/** The surface of the water at a place, near a height. NaN where there is none. Ice on water counts, so that a ship can lie frozen in. */
	private double surface(double x, double z, double y) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int by = Mth.floor(y + 2.2); by >= Mth.floor(y - 1.2); by--) {
			pos.set(Mth.floor(x), by, Mth.floor(z));
			BlockState state = level().getBlockState(pos);
			FluidState fluid = state.getFluidState();
			if (fluid.is(FluidTags.WATER)) {
				return by + fluid.getHeight(level(), pos);
			}
			if (isIce(state) && level().getFluidState(pos.below()).is(FluidTags.WATER) && by <= y + tier().draft) {
				return by + 0.9;
			}
		}
		return Double.NaN;
	}

	private static boolean isIce(BlockState state) {
		return state.is(BlockTags.ICE) || state.is(ModBlocks.THIN_ICE);
	}

	/** Whether nothing of the land is in the way of its hull there. */
	private boolean fits(Vec3 where, float yaw) {
		ShipTier tier = tier();
		float end = tier.length / 2 - 0.2f;
		int steps = Mth.ceil(end * 2 / 0.8);
		for (int i = 0; i <= steps; i++) {
			float z = -end + 2 * end * i / steps;
			double half = Math.max(0, tier.half(z) - 0.2);
			for (double x = -half; x <= half + 0.001; x += Math.max(0.4, half)) {
				Vec3 at = where.add(flat(x, 0, z, yaw));
				if (blocked(new AABB(at.x - 0.2, where.y + 0.2, at.z - 0.2, at.x + 0.2, where.y + HEADROOM, at.z + 0.2))) {
					return false;
				}
			}
		}
		return true;
	}

	private boolean blocked(AABB box) {
		for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
			BlockState state = level().getBlockState(pos);
			if (state.isAir() || gives(state)) {
				continue;
			}
			for (AABB part : state.getCollisionShape(level(), pos).toAabbs()) {
				if (part.move(pos).intersects(box)) {
					return true;
				}
			}
		}
		return false;
	}

	/** What the bow pushes away or breaks. */
	private boolean gives(BlockState state) {
		return state.is(Blocks.LILY_PAD) || state.is(ModBlocks.THIN_ICE) && tier().breaksIce();
	}

	/** Whether it could be put there: on water from end to end, with room for all of it. */
	boolean launches(Vec3 where, float yaw) {
		for (float z : new float[]{0, tier().length * 0.35f, -tier().length * 0.35f}) {
			Vec3 at = where.add(flat(0, 0, z, yaw));
			double water = surface(at.x, at.z, where.y);
			if (Double.isNaN(water) || Math.abs(water - where.y - tier().draft) > 0.7) {
				return false;
			}
		}
		return fits(where, yaw);
	}

	/** Water lilies and thin ice in front of it break. */
	private void clearWay() {
		ShipTier tier = tier();
		double reach = 1 + pace * 6;
		Vec3 way = flat(0, 0, 1, getYRot());
		int water = Mth.floor(getY() + tier.draft);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (double z = 0; z <= tier.length / 2 + reach; z += 0.8) {
			double half = z > tier.length * 0.3 ? tier.beam * 0.42 : tier.beam / 2 + 0.4;
			for (double x = -half; x <= half; x += 0.7) {
				double wx = getX() + way.x * z + way.z * x;
				double wz = getZ() + way.z * z - way.x * x;
				for (int y = water - 1; y <= water + 1; y++) {
					BlockState state = level().getBlockState(pos.set(Mth.floor(wx), y, Mth.floor(wz)));
					if (state.is(Blocks.LILY_PAD)) {
						level().destroyBlock(pos, true, this);
					} else if (state.is(ModBlocks.THIN_ICE) && tier.breaksIce()) {
						level().levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
						level().setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
					}
				}
			}
		}
	}

	// --- Sailing ---

	/** From 0 to 1, how much the wind comes from behind. */
	public double tailwind() {
		if (tier().masts.isEmpty() || !SeasonClock.isActive()) {
			return 0;
		}
		Vec3 way = flat(0, 0, 1, getYRot());
		return Math.max(0, way.x * SeasonClock.windX() + way.z * SeasonClock.windZ()) * Math.clamp(SeasonClock.windStrength(), 0, 1);
	}

	/** Blocks per tick it can do on open water right now. */
	public double topSpeed() {
		return tier().speed() * (1 + TAILWIND * tailwind());
	}

	/**
	 * One tick at the helm.
	 *
	 * @param throttle 1 is as fast as it can, -1 is backwards
	 * @param turn     1 is as sharp to the right as it can, -1 to the left
	 */
	private void sail(double throttle, double turn) {
		turning = 0;
		if (!loaded(position())) {
			speed = 0;
			setDeltaMovement(Vec3.ZERO);
			return;
		}
		ShipTier tier = tier();
		if (throttle > 0 && !loaded(position().add(flat(0, 0, tier.length / 2 + 4, getYRot())))) {
			// It waits at the edge until the water ahead is there.
			throttle = 0;
			speed = Math.min(speed, 0);
		}
		double water = surface(getX(), getZ(), getY());
		boolean afloat = !Double.isNaN(water) && getY() < water - tier.draft + 0.3;
		double top = afloat ? topSpeed() : onGround() ? OVER_LAND : 0;
		// The bigger the ship, the more way it loses in a turn. So its circle stays small enough for a river.
		top *= 1 - 0.07 * tier.ordinal() * Math.min(1, Math.abs(rudder) / tier.turn);
		double wanted = throttle >= 0 ? top * throttle : throttle * top * 0.3;
		if (throttle == 0) {
			speed *= afloat ? 0.975 : 0.6;
		} else {
			speed += Math.clamp(wanted - speed, -tier.speed() * 0.045, tier.speed() * 0.035);
		}
		if (Math.abs(speed) < 0.002 && throttle == 0) {
			speed = 0;
		}
		speed = afloat ? speed : Math.clamp(speed, -OVER_LAND, OVER_LAND);

		// With oars a ship turns on the spot too, only slower.
		double sharp = tier.turn * (0.45 + 0.55 * Math.min(1, Math.abs(speed) / (tier.speed() * 0.4)));
		rudder += (Math.clamp(turn, -1, 1) * sharp - rudder) * 0.18;
		if (Math.abs(rudder) < 0.01) {
			rudder = 0;
		}
		boolean stuck = !fits(position(), getYRot());
		if (rudder != 0) {
			float yaw = getYRot() + (float) rudder;
			if (stuck || fits(position(), yaw)) {
				setYRot(yaw);
				turning = rudder;
			} else {
				rudder = 0;
			}
		}
		Vec3 go = flat(0, 0, speed, getYRot());
		if (speed != 0 && !stuck && !fits(position().add(go), getYRot())) {
			// Along the bank, if there is a way.
			Vec3 along = null;
			for (float off : new float[]{25, -25, 50, -50}) {
				Vec3 other = flat(0, 0, speed * 0.6, getYRot() + off);
				if (fits(position().add(other), getYRot())) {
					along = other;
					break;
				}
			}
			go = along == null ? Vec3.ZERO : along;
			speed *= along == null ? 0.2 : 0.85;
		}
		double rise;
		if (afloat) {
			rise = Math.clamp((water - tier.draft - getY()) * 0.25, -0.2, 0.2);
		} else {
			rise = (getDeltaMovement().y - getGravity()) * 0.98;
		}
		setDeltaMovement(go.x, rise, go.z);
		Vec3 from = position();
		move(MoverType.SELF, getDeltaMovement());
		if (horizontalCollision && position().subtract(from).horizontalDistance() < Math.abs(speed) * 0.5) {
			speed *= 0.4;
		}
	}

	private double rudder;

	private boolean loaded(Vec3 at) {
		return level().getChunkSource().getChunkNow(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4) != null;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.06;
	}

	/** Rough seas push it around, a light one more. Called where it is steered. */
	public void shove(double x, double z, float turn) {
		float heavy = 1 / (1 + tier().ordinal() * 0.8f);
		if (fits(position().add(x * heavy, 0, z * heavy), getYRot())) {
			move(MoverType.SELF, new Vec3(x * heavy, 0, z * heavy));
		}
		if (fits(position(), getYRot() + turn * heavy)) {
			setYRot(getYRot() + turn * heavy);
		}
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
				sail(Mth.sign(player.zza), -Mth.sign(player.xxa));
			} else if (level().isClientSide()) {
				setDeltaMovement(Vec3.ZERO);
				turning = 0;
			} else {
				sail(0, 0);
			}
		} else {
			setDeltaMovement(Vec3.ZERO);
			speed = 0;
			turning = 0;
		}
		applyEffectsFromBlocks();
		look(position());
		if (level() instanceof ServerLevel) {
			serverTick();
		} else {
			wake();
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
		if (getControllingPassenger() != null) {
			clearWay();
		}
		if (tickCount % 40 == 0) {
			for (Entity e : cargo()) {
				if (e instanceof Mob && Math.abs(Cargo.length(e) - lengthOf(e)) > 0.05) {
					// Dragons grow.
					e.setAttached(Cargo.STOWED, Cargo.length(e));
				}
			}
		}
	}

	/** Rocks it on the waves, leans it into the bend, and minds the sails and the masts. */
	private void look(Vec3 now) {
		pitchO = pitch;
		rollO = roll;
		liftO = lift;
		goneO = gone;
		sailsO = sails;
		downO = down;
		if (before == null || before.distanceToSqr(now) > 25) {
			before = now;
			yawBefore = getYRot();
		}
		Vec3 bow = flat(0, 0, 1, getYRot());
		Vec3 way = now.subtract(before);
		ahead = way.x * bow.x + way.z * bow.z;
		pace = way.horizontalDistance();
		gone += ahead;
		float turned = Mth.wrapDegrees(getYRot() - yawBefore);
		before = now;
		yawBefore = getYRot();

		ShipTier tier = tier();
		boolean afloat = !Double.isNaN(surface(now.x, now.z, now.y));
		float light = 1.4f / (1 + tier.ordinal() * 0.35f);
		float sea = !afloat ? 0 : TerrainEffects.isRoughSea(level(), this) ? level().isThundering() ? 4 : 2.6f : 1;
		double t = (level().getGameTime() + getId() * 17L) * 0.055;
		float full = (float) (pace / tier.speed());
		pitch += ((float) Math.sin(t) * 0.9f * light * sea + Math.min(1, full) * 1.2f * light - pitch) * 0.15f;
		roll += ((float) Math.sin(t * 0.73 + 1) * 1.1f * light * sea + Math.clamp(turned * full, -4, 4) * 1.3f - roll) * 0.12f;
		lift = afloat ? Math.sin(t * 0.9 + 2) * 0.03 * Math.min(2.2f, sea) : 0;

		boolean low = level().isClientSide() && lowAhead(bow);
		boolean set = (showOff || !riders().isEmpty() && ahead > 0.04) && !low;
		sails += Math.clamp((set ? 1 : 0) - sails, -0.08f, 0.05f);
		// The sails are rolled up first.
		down += Math.clamp((low && sails < 0.5f ? 1 : 0) - down, -0.05f, 0.09f);
	}

	/** Whether something hangs over the water where the masts are, or will be soon. */
	private boolean lowAhead(Vec3 bow) {
		ShipTier tier = tier();
		if (tier.masts.isEmpty()) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		double reach = 2 + pace * 26;
		for (ShipTier.Mast mast : tier.masts) {
			int from = Mth.floor(getY() + tier.floor + 2.4), to = Mth.floor(getY() + mast.top() + 0.3);
			for (double z = mast.z() - 1; z <= mast.z() + reach; z += 1) {
				for (double x = -mast.sail() / 2; x <= mast.sail() / 2; x += mast.sail() / 4) {
					pos.set(Mth.floor(getX() + bow.x * z + bow.z * x), 0, Mth.floor(getZ() + bow.z * z - bow.x * x));
					for (int y = from; y <= to; y++) {
						BlockState state = level().getBlockState(pos.setY(y));
						// Trees at the bank only brush it.
						if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.getCollisionShape(level(), pos).isEmpty()) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	/** Foam at the bow and behind it, and the sound of oars and of wood. */
	private void wake() {
		if (Math.abs(ahead) < 0.05) {
			return;
		}
		ShipTier tier = tier();
		double water = getY() + tier.draft + 0.05;
		double strong = Math.abs(ahead) / 0.4;
		for (int side = -1; side <= 1; side += 2) {
			if (random.nextFloat() < strong) {
				Vec3 at = position().add(flat(side * tier.half(tier.length * 0.4f), 0, tier.length * 0.42, getYRot()));
				Vec3 out = flat(side * 0.12, 0.08, 0.05, getYRot());
				level().addParticle(ParticleTypes.SPLASH, at.x, water, at.z, out.x, out.y, out.z);
			}
			if (random.nextFloat() < strong * 0.7) {
				Vec3 at = position().add(flat(side * random.nextDouble() * tier.beam * 0.35, 0, -tier.length / 2 - random.nextDouble() * 1.2, getYRot()));
				level().addParticle(ParticleTypes.BUBBLE_POP, at.x, water, at.z, 0, 0.01, 0);
			}
		}
		if (isSilent()) {
			return;
		}
		nextStroke += Math.abs(ahead);
		if (nextStroke > (tier.masts.isEmpty() ? 2.6 : 9)) {
			nextStroke = 0;
			level().playLocalSound(getX(), getY() + 0.4, getZ(), tier.masts.isEmpty() ? SoundEvents.BOAT_PADDLE_WATER : SoundEvents.WOODEN_TRAPDOOR_OPEN,
				SoundSource.NEUTRAL, tier.masts.isEmpty() ? 0.7f : 0.09f, (tier.masts.isEmpty() ? 0.85f : 0.45f) + random.nextFloat() * 0.2f, false);
		}
	}

	// --- Cannons ---

	/** Fires the cannon on the side that this player looks to, with gunpowder from the hold or from their bags. */
	void fire(ServerPlayer player) {
		ShipTier tier = tier();
		if (tier.cannons() == 0 || player.getVehicle() != this || player.isSpectator()) {
			return;
		}
		Vec3 aim = player.getLookAngle().yRot(getYRot() * Mth.DEG_TO_RAD);
		int side = aim.x >= 0 ? 1 : -1;
		double off = Math.toDegrees(Math.atan2(aim.z, Math.abs(aim.x)));
		if (Math.abs(off) > 55) {
			say(player, "aim");
			return;
		}
		long now = level().getGameTime();
		int gun = side > 0 ? 0 : 1;
		if (now - fired[gun] < RELOAD) {
			return;
		}
		if (!player.isCreative() && !takePowder(player)) {
			say(player, "no_powder");
			return;
		}
		fired[gun] = now;
		double up = Math.clamp(aim.y, -0.25, 0.6) + 0.06;
		double level = Math.sqrt(1 - Math.min(0.9, up * up));
		Vec3 way = flat(side * Math.cos(Math.toRadians(off)) * level, up, Math.sin(Math.toRadians(off)) * level, getYRot());
		Vec3 muzzle = position().add(flat(side * (tier.half(tier.cannonAt()) + 0.55), tier.floor + tier.side + 0.32, tier.cannonAt(), getYRot()));
		Cannonball ball = new Cannonball(level(), player, muzzle, tier.cannons());
		ball.shoot(way.x, way.y, way.z, 2.2f, 0.4f);
		level().addFreshEntity(ball);
		ServerLevel server = (ServerLevel) level();
		server.sendParticles(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 14, 0.15, 0.1, 0.15, 0.04);
		server.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 8, 0.08, 0.08, 0.08, 0.05);
		playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.9f, 1.5f);
	}

	private boolean takePowder(Player player) {
		if (crew().allows(player)) {
			for (int i = 0; i < getContainerSize(); i++) {
				if (items.get(i).is(Items.GUNPOWDER)) {
					removeItem(i, 1);
					return true;
				}
			}
		}
		Inventory pack = player.getInventory();
		for (int i = 0; i < pack.getContainerSize(); i++) {
			if (pack.getItem(i).is(Items.GUNPOWDER)) {
				pack.getItem(i).shrink(1);
				return true;
			}
		}
		return false;
	}

	// --- Being used ---

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (loadFrom(player)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			openCustomInventoryScreen(player);
			return InteractionResult.SUCCESS;
		}
		if (player.getVehicle() == null) {
			if (seatFree(player) && player.startRiding(this)) {
				if (getControllingPassenger() == player) {
					player.sendSystemMessage(tier().cannons() > 0
						? Component.translatable("livingseasons.ship.say.helm.cannons", Component.keybind("key.inventory"), Component.keybind("key.jump"))
						: Component.translatable("livingseasons.ship.say.helm", Component.keybind("key.inventory")));
				}
			} else {
				say(player, "no_seat");
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** Takes everyone that the player leads on board. False if the player leads no one. */
	private boolean loadFrom(Player player) {
		int led = 0;
		for (Leashable leashed : Leashable.leashableLeashedTo(player)) {
			if (!(leashed instanceof Mob || leashed instanceof Cage) || ((Entity) leashed).getVehicle() == this) {
				continue;
			}
			led++;
			if (!crew().allows(player)) {
				say(player, "not_yours");
				return true;
			}
			if (stow(player, (Entity) leashed) && !player.isCreative()) {
				Cart.giveLead(player, this);
			}
		}
		return led > 0;
	}

	static void say(Player player, String key) {
		if (player instanceof ServerPlayer sp) {
			sp.sendSystemMessage(Component.translatable("livingseasons.ship.say." + key), true);
		}
	}

	// --- Getting off ---

	/** Firm ground next to the hull with room for someone, the closest to where they are, or null. */
	private @Nullable Vec3 shore(Entity who) {
		ShipTier tier = tier();
		Vec3 here = who.position();
		Vec3 best = null;
		double own = who.getBbWidth() / 2 + 0.3;
		for (double out = 0; out <= 3; out += 1) {
			for (double z = -tier.length / 2 - out; z <= tier.length / 2 + out + 0.01; z += 1) {
				for (int side = -1; side <= 1; side++) {
					boolean end = Math.abs(z) > tier.length / 2 - 0.5;
					if (side == 0 && !end) {
						continue;
					}
					Vec3 to = position().add(flat(side * (tier.half((float) z) + own + out), 0, z + (end ? Math.signum(z) * own : 0), getYRot()));
					BlockHitResult hit = level().clip(new ClipContext(to.add(0, 3, 0), to.add(0, -1.2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
					if (hit.getType() == HitResult.Type.MISS || hit.getLocation().y > to.y + 2.9) {
						continue;
					}
					// Leaves on the water and ice that breaks are no land.
					BlockState ground = level().getBlockState(hit.getBlockPos());
					if (ground.is(Blocks.LILY_PAD) || ground.is(ModBlocks.THIN_ICE)) {
						continue;
					}
					Vec3 spot = hit.getLocation().add(0, 0.01, 0);
					if (level().getFluidState(BlockPos.containing(spot)).is(FluidTags.WATER) || best != null && best.distanceToSqr(here) <= spot.distanceToSqr(here)
						|| !level().noBlockCollision(who, who.getDimensions(Pose.STANDING).makeBoundingBox(spot))
						|| level().clip(new ClipContext(position().add(0, tier.floor + 1.4, 0).add(flat(0, 0, Math.clamp(z, -tier.length / 2, tier.length / 2), getYRot())), spot.add(0, 0.8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() != HitResult.Type.MISS) {
						continue;
					}
					best = spot;
				}
			}
			if (best != null) {
				return best;
			}
		}
		return null;
	}

	/** Where someone goes who gets off: on land if there is some, else into the water at the side. */
	public Vec3 ashore(Entity who) {
		Vec3 land = shore(who);
		if (land != null) {
			return land;
		}
		double z = Math.clamp(local(who.position()).z, -tier().length / 2, tier().length / 2);
		double out = tier().beam / 2 + who.getBbWidth() / 2 + 0.3;
		double side = Mth.wrapDegrees(who.getYRot() - getYRot()) >= 0 ? -out : out;
		for (double x : new double[]{side, -side}) {
			Vec3 spot = position().add(flat(x, tier().draft - 0.4, z, getYRot()));
			if (level().noBlockCollision(who, who.getDimensions(Pose.STANDING).makeBoundingBox(spot))) {
				return spot;
			}
		}
		// Walls on both sides: onto the deck.
		return position().add(0, tier().floor + tier().side + 0.2, 0);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return ashore(passenger);
	}

	// --- Being hit ---

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		// Only by hand, and only by its crew. No monster, fire or explosion takes a ship and its load away.
		if (isRemoved() || !(source.getEntity() instanceof Player player) || source.getDirectEntity() != player) {
			return false;
		}
		String no = !crew().allows(player) ? "not_yours" : !isEmpty() || !cargo().isEmpty() ? "not_empty" : null;
		if (no != null) {
			setHurtDir(-getHurtDir());
			setHurtTime(6);
			setDamage(8);
			markHurt();
			say(player, no);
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

	/** This ship as an item, with its level and looks. */
	public ItemStack asItem() {
		ItemStack stack = new ItemStack(Ships.ITEM);
		stack.set(Ships.LOOK, look());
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
		return Ships.ITEM;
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
		if (!(player instanceof ServerPlayer)) {
			return;
		}
		if (crew().allows(player)) {
			player.openMenu(this);
		} else {
			say(player, "not_yours");
		}
	}

	@Override
	public ShipMenu.Opening getScreenOpeningData(ServerPlayer player) {
		return new ShipMenu.Opening(getId(), getContainerSize());
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new ShipMenu(id, inventory, this, this);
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
		return !isRemoved() && crew().allows(player) && (player.getVehicle() == this || distanceFromHull(player.getEyePosition()) < player.entityInteractionRange() + 4);
	}

	@Override
	public void clearContent() {
		loadChanged = true;
		items.clear();
	}
}
