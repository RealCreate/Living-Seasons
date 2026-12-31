package net.livingseasons.carts;

import net.livingseasons.ships.Ship;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A cage for one animal, monster or small dragon. It is as large as whoever sits in it. It stands on the ground, where it
 * can be pulled along on a lead, on the bed of a cart, or hangs on ropes under a dragon that someone rides.
 *
 * <p>Whoever is inside is its passenger, and it is a passenger of the cart or dragon, so they stay together when the
 * land unloads and when the player leaves the game.
 */
public class Cage extends VehicleEntity implements Leashable {
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(Cage.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(Cage.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DEPTH = SynchedEntityData.defineId(Cage.class, EntityDataSerializers.FLOAT);

	/** What the empty cage adds to the weight. */
	static final double WEIGHT = 0.5;
	/** Its floor is this thick. */
	public static final float FLOOR = 0.14f;
	private static final float SMALL_W = 1.1f;
	private static final float SMALL_H = 1.3f;
	/** The widest and highest animals that fit. On the largest cart that is as high as the mines allow. */
	private static final float MOST_W = 2.05f;
	private static final float MOST_H = 2.25f;
	private static final float MOST_DEPTH = 3.7f;

	private Leashable.@Nullable LeashData leash;
	/** How it swings behind the dragon, in blocks. */
	private Vec3 sway = Vec3.ZERO;
	private @Nullable Vec3 carrierBefore;
	private Vec3 hung = Vec3.ZERO;
	private int flown;
	private int landed;

	public Cage(EntityType<? extends Cage> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	// --- Data ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(WIDTH, SMALL_W);
		data.define(HEIGHT, SMALL_H);
		data.define(DEPTH, SMALL_W);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (WIDTH.equals(accessor) || HEIGHT.equals(accessor)) {
			refreshDimensions();
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return EntityDimensions.scalable(entityData.get(WIDTH), entityData.get(HEIGHT)).withEyeHeight(entityData.get(HEIGHT) * 0.9f);
	}

	/** How long it is. Its box is as wide as it is, because boxes are always square. */
	public float depth() {
		return entityData.get(DEPTH);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putFloat("width", entityData.get(WIDTH));
		output.putFloat("height", entityData.get(HEIGHT));
		output.putFloat("depth", depth());
		output.putInt("flown", flown);
		writeLeashData(output, leash);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		size(input.getFloatOr("width", SMALL_W), input.getFloatOr("height", SMALL_H), input.getFloatOr("depth", SMALL_W));
		flown = input.getIntOr("flown", 0);
		readLeashData(input);
	}

	private void size(float width, float height, float depth) {
		entityData.set(WIDTH, width);
		entityData.set(HEIGHT, height);
		entityData.set(DEPTH, depth);
	}

	/** Grows or shrinks to fit whoever is inside. */
	private void fit() {
		Mob inside = occupant();
		if (inside == null) {
			size(SMALL_W, SMALL_H, SMALL_W);
			return;
		}
		float width = Math.max(SMALL_W, inside.getBbWidth() + 0.24f);
		size(width, Math.max(SMALL_H, inside.getBbHeight() + 0.3f), Math.clamp(Cargo.length(inside) * 1.4f, width, Math.max(width, MOST_DEPTH)));
	}

	// --- Who is inside ---

	public @Nullable Mob occupant() {
		return getFirstPassenger() instanceof Mob mob ? mob : null;
	}

	/** Whether that one is small enough for a cage. */
	public static boolean fits(Mob mob) {
		return mob.getBbWidth() <= MOST_W && mob.getBbHeight() <= MOST_H;
	}

	/** Shuts someone in who agrees to it. Tells the player why if it does not work. */
	boolean shutIn(Player player, Mob mob) {
		String no = occupant() != null ? "cage_full" : !fits(mob) ? "too_big" : Cargo.refusal(player, mob);
		if (no != null) {
			Cart.say(player, no);
			return false;
		}
		return shutIn(mob);
	}

	/** Shuts someone in, no questions asked. False if there is someone in it already. */
	public boolean shutIn(Mob mob) {
		if (occupant() != null || !fits(mob)) {
			return false;
		}
		Cargo.settle(mob);
		mob.removeLeash();
		if (!mob.startRiding(this, true, true)) {
			return false;
		}
		fit();
		playSound(SoundEvents.IRON_DOOR_CLOSE, 0.7f, 1.2f);
		return true;
	}

	/** Opens the door. */
	public void letOut() {
		ejectPassengers();
		playSound(SoundEvents.IRON_DOOR_OPEN, 0.7f, 1.2f);
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return passenger instanceof Mob && getPassengers().isEmpty();
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		if (!level().isClientSide() && !isRemoved()) {
			Cargo.wake(passenger);
			fit();
		}
	}

	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		return position().add(0, FLOOR, 0);
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		// Someone long needs room for the head.
		Vec3 back = new Vec3(0, 0, (getBbWidth() - depth()) * 0.12).yRot(-getYRot() * Mth.DEG_TO_RAD);
		move.accept(passenger, getX() + back.x, getY() + FLOOR, getZ() + back.z);
		still(passenger, getYRot());
	}

	/** Someone who is carried looks ahead. */
	public static void still(Entity passenger, float yaw) {
		passenger.setYRot(yaw);
		passenger.setYBodyRot(yaw);
		passenger.setYHeadRot(yaw);
		passenger.resetFallDistance();
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return free(level(), passenger, position(), getYRot(), getBbWidth() / 2, depth() / 2);
	}

	/** Firm ground with room for someone next to a thing: behind it, at its sides, in front of it, or else where it is. */
	public static Vec3 free(Level level, Entity who, Vec3 middle, float yaw, double halfWidth, double halfLength) {
		double own = who.getBbWidth() / 2 + 0.3;
		for (double more = 0; more < 3; more += 1) {
			double side = halfWidth + own + more;
			double along = halfLength + own + more;
			for (Vec3 way : new Vec3[]{new Vec3(0, 0, -along), new Vec3(side, 0, 0), new Vec3(-side, 0, 0), new Vec3(side, 0, -along), new Vec3(-side, 0, -along), new Vec3(0, 0, along)}) {
				Vec3 to = middle.add(way.yRot(-yaw * Mth.DEG_TO_RAD));
				// Two blocks up are enough for a hill, and no one is put behind a wall.
				HitResult hit = level.clip(new ClipContext(to.add(0, 2, 0), to.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
				if (hit.getType() == HitResult.Type.MISS || hit.getLocation().y > to.y + 1.9) {
					continue;
				}
				Vec3 spot = hit.getLocation().add(0, 0.01, 0);
				if (level.noBlockCollision(who, who.getDimensions(Pose.STANDING).makeBoundingBox(spot))
					&& level.clip(new ClipContext(middle.add(0, 1.2, 0), spot.add(0, 0.8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS) {
					return spot;
				}
			}
		}
		return middle;
	}

	// --- Under a dragon ---

	/** The cage that hangs under this one, or null. */
	public static @Nullable Cage under(Entity carrier) {
		for (Entity e : carrier.getPassengers()) {
			if (e instanceof Cage cage) {
				return cage;
			}
		}
		return null;
	}

	/** How many sit on it, not counting a cage that hangs under it. */
	public static int riders(Entity carrier) {
		return carrier.getPassengers().size() - (under(carrier) == null ? 0 : 1);
	}

	/** How much of its speed a flying animal keeps with what hangs under it. */
	public static double drag(Entity carrier) {
		Cage cage = under(carrier);
		return cage == null ? 1 : 1 - 0.35 * Math.min(1, Cargo.weight(cage) / Math.max(1, Cargo.weight(carrier) / 2));
	}

	/** Whether it hangs under a dragon right now, and does not stand on a cart. */
	public boolean isHung() {
		return getVehicle() instanceof LivingEntity;
	}

	/** Ties it under the animal that the player rides. Tells them why if it does not work. */
	private boolean hang(Player player, LivingEntity carrier) {
		double lifts = Cargo.lifts(carrier);
		String no = lifts <= 0 || carrier.getControllingPassenger() != player ? "cant_lift" : under(carrier) != null ? "lifts_one" : Cargo.weight(this) > lifts ? "too_heavy" : null;
		if (no != null) {
			Cart.say(player, no);
			return false;
		}
		if (leash != null && getLeashHolder() == player && !player.isCreative()) {
			Cart.giveLead(player, this);
		}
		removeLeash();
		if (!startRiding(carrier, true, true)) {
			return false;
		}
		flown = 0;
		landed = 0;
		playSound(SoundEvents.LEAD_TIED, 1, 0.8f);
		Cart.say(player, "hung");
		return true;
	}

	/** Where the ropes are tied to the carrier, above its feet. */
	public static double knot(Entity carrier) {
		return carrier.getBbHeight() * 0.42;
	}

	private double rope(Entity carrier) {
		return 0.7 + 0.45 * carrier.getBbHeight();
	}

	private double ground(double x, double top, double z, double down) {
		HitResult hit = level().clip(new ClipContext(new Vec3(x, top, z), new Vec3(x, top - down, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		return hit.getType() == HitResult.Type.MISS ? Double.NEGATIVE_INFINITY : hit.getLocation().y;
	}

	/** Its place while it hangs: under the dragon in the air, and at its side when that comes down. */
	private void swing(Entity carrier) {
		Vec3 now = carrier.position();
		Vec3 way = carrierBefore == null || carrierBefore.distanceToSqr(now) > 100 ? Vec3.ZERO : now.subtract(carrierBefore);
		carrierBefore = now;
		Vec3 pull = way.multiply(-1.1, 0, -1.1);
		sway = sway.add(pull.subtract(sway).scale(0.12));
		double rope = rope(carrier) + getBbHeight();
		double high = now.y - ground(now.x, now.y + 0.2, now.z, rope + 0.4);
		double up = Math.clamp(high / rope, 0, 1);
		double aside = (1 - up) * (carrier.getBbWidth() / 2 + getBbWidth() / 2 + 0.5);
		float yaw = carrier instanceof LivingEntity living ? living.yBodyRot : carrier.getYRot();
		Vec3 to = now.add(new Vec3(-aside, 0, 0).yRot(-yaw * Mth.DEG_TO_RAD)).add(sway.scale(up));
		double y = Math.max(now.y - rope, ground(to.x, now.y + 1.2, to.z, rope + 1.4));
		if (hung.distanceToSqr(to.x, y, to.z) < 36) {
			// Up and down steps in a few ticks, not at once.
			y = hung.y + (y - hung.y) * (up < 1 ? 0.5 : 0.8);
		}
		hung = new Vec3(to.x, y, to.z);
		setPos(to.x, y, to.z);
		setYRot(Mth.approachDegrees(getYRot(), yaw, 9));
		if (level() instanceof ServerLevel) {
			boolean touches = getY() < ground(to.x, y + 0.6, to.z, 0.9) + 0.12;
			flown += touches ? 0 : 1;
			landed = touches && flown > 20 && way.horizontalDistance() < 0.12 ? landed + 1 : 0;
			if (landed > 3) {
				Player pilot = carrier.getControllingPassenger() instanceof Player player ? player : null;
				stopRiding();
				playSound(SoundEvents.LEAD_UNTIED, 1, 0.8f);
				if (pilot != null) {
					Cart.say(pilot, "set_down");
				}
			}
		}
	}

	@Override
	public void rideTick() {
		super.rideTick();
		if (getVehicle() instanceof LivingEntity carrier) {
			swing(carrier);
		} else {
			carrierBefore = null;
		}
	}

	/** Off a cart it goes next to it. Under a dragon it falls, and nobody gets hurt. */
	@Override
	public void stopRiding() {
		Entity from = getVehicle();
		super.stopRiding();
		if (!level().isClientSide() && !isRemoved() && from != null && !from.isRemoved()) {
			if (from instanceof Cart cart) {
				Vec3 spot = free(level(), this, cart.position(), cart.getYRot(), cart.tier().boxWidth / 2, cart.tier().length / 2);
				teleportTo(spot.x, spot.y, spot.z);
			} else if (from instanceof Ship ship) {
				Vec3 spot = ship.ashore(this);
				teleportTo(spot.x, spot.y, spot.z);
			} else if (!level().noBlockCollision(this, getBoundingBox())) {
				Vec3 spot = free(level(), this, from.position(), from.getYRot(), from.getBbWidth() / 2, from.getBbWidth() / 2);
				teleportTo(spot.x, spot.y, spot.z);
			}
			setDeltaMovement(Vec3.ZERO);
		}
	}

	// --- Every tick ---

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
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
		if (level() instanceof ServerLevel) {
			if (tickCount % 20 == 0) {
				// Dragons grow.
				fit();
			}
			if (leash != null && getLeashHolder() instanceof Player player && player.getVehicle() instanceof LivingEntity mount && Cargo.lifts(mount) > 0 && mount.getControllingPassenger() == player && !hang(player, mount)) {
				dropLeash();
			}
		}
		if (isPassenger()) {
			return;
		}
		if (isLocalInstanceAuthoritative()) {
			Vec3 v = getDeltaMovement();
			double fall = isInWater() ? Math.min(v.y * 0.8 + 0.03, 0.06) : (v.y - getGravity()) * 0.98;
			double slide = onGround() ? 0.7 : 0.94;
			setDeltaMovement(v.x * slide, fall, v.z * slide);
			move(MoverType.SELF, getDeltaMovement());
		} else {
			setDeltaMovement(Vec3.ZERO);
		}
		applyEffectsFromBlocks();
	}

	@Override
	protected double getDefaultGravity() {
		return 0.05;
	}

	@Override
	public float maxUpStep() {
		return 1.1f;
	}

	// --- Being used ---

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (getVehicle() instanceof Cart cart && cart.isGuided()) {
			return InteractionResult.PASS;
		}
		if (player.getVehicle() instanceof LivingEntity mount && !isHung()) {
			if (hand == InteractionHand.MAIN_HAND && !level().isClientSide()) {
				hang(player, mount);
			}
			return InteractionResult.SUCCESS;
		}
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (occupant() == null) {
			for (Leashable led : Leashable.leashableLeashedTo(player)) {
				if (led instanceof Mob mob && mob.distanceToSqr(this) < 144) {
					if (!level().isClientSide() && shutIn(player, mob) && !player.isCreative()) {
						Cart.giveLead(player, this);
					}
					return InteractionResult.SUCCESS;
				}
			}
		}
		if (player.isSecondaryUseActive() && player.getItemInHand(hand).isEmpty()) {
			if (!level().isClientSide()) {
				if (isPassenger()) {
					stopRiding();
				} else if (occupant() != null) {
					letOut();
				} else {
					ItemStack stack = asItem();
					removeLeash();
					discard();
					playSound(SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.8f, 1);
					if (!player.getInventory().add(stack)) {
						spawnAtLocation((ServerLevel) level(), stack);
					}
				}
			}
			return InteractionResult.SUCCESS;
		}
		InteractionResult leashed = super.interact(player, hand, location);
		if (leashed != InteractionResult.PASS) {
			return leashed;
		}
		if (!level().isClientSide()) {
			Cart.say(player, isPassenger() ? "cage_on" : occupant() == null ? "cage_empty" : "cage_hint");
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public Leashable.@Nullable LeashData getLeashData() {
		return leash;
	}

	@Override
	public void setLeashData(Leashable.@Nullable LeashData data) {
		leash = data;
	}

	@Override
	public Vec3 getLeashOffset() {
		return new Vec3(0, getBbHeight() * 0.9, getBbWidth() * 0.5);
	}

	/** Close behind whoever pulls it, so that it can be led through a gate. */
	@Override
	public double leashElasticDistance() {
		return 3.5 + getBbWidth();
	}

	// --- Being hit ---

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isRemoved() || !(source.getEntity() instanceof Player player) || source.getDirectEntity() != player || getVehicle() instanceof Cart cart && cart.isGuided()) {
			return false;
		}
		if (occupant() != null || isPassenger()) {
			setHurtDir(-getHurtDir());
			setHurtTime(6);
			setDamage(8);
			markHurt();
			Cart.say(player, isPassenger() ? "cage_on" : "cage_hint");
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

	@Override
	public void remove(RemovalReason reason) {
		if (!level().isClientSide() && reason.shouldDestroy() && isLeashed()) {
			dropLeash();
		}
		super.remove(reason);
	}

	private ItemStack asItem() {
		ItemStack stack = new ItemStack(Carts.CAGE_ITEM);
		if (hasCustomName()) {
			stack.set(DataComponents.CUSTOM_NAME, getCustomName());
		}
		return stack;
	}

	@Override
	protected Item getDropItem() {
		return Carts.CAGE_ITEM;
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
		return !isPassenger();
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
		return Component.translatable("item.livingseasons.cage");
	}
}
