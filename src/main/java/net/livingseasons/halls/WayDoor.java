package net.livingseasons.halls;

import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A door of light that the Waymaker's Key opens. It stands for fifteen seconds, and everyone may walk through. Never saved. */
public class WayDoor extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("way_door"));
	public static final EntityType<WayDoor> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<WayDoor>of(WayDoor::new, MobCategory.MISC)
		.sized(1.3f, 2.6f).noSave().noSummon().fireImmune().clientTrackingRange(8).build(KEY));
	public static final int STAYS = 300, OPENS = 20;
	private static final int RESTS = 1200;

	private @Nullable ServerLevel there;
	private Vec3 spot = Vec3.ZERO;
	private float look;
	private @Nullable ServerPlayer owner;

	public WayDoor(EntityType<? extends WayDoor> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	static void init() {
	}

	/** Opens one in front of a player. */
	public static void open(ServerPlayer player, ServerLevel there, Vec3 spot, float look, String name) {
		ServerLevel level = player.level();
		WayDoor door = new WayDoor(TYPE, level);
		door.there = there;
		door.spot = spot;
		door.look = look;
		door.owner = player;
		Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(2.2));
		if (!level.noCollision(door, TYPE.getDimensions().makeBoundingBox(at))) {
			at = player.position();
		}
		door.snapTo(at.x, at.y, at.z, player.getYRot(), 0);
		level.addFreshEntity(door);
		level.playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 1.5f, 0.7f);
		level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2, 0.7f);
		player.sendOverlayMessage(Component.literal(name).withStyle(ChatFormatting.GOLD));
		if (!player.isCreative()) {
			player.getCooldowns().addCooldown(new ItemStack(HallItems.KEY), RESTS);
		}
		Deeds.add(player, "relic/key", 1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			if (random.nextInt(2) == 0) {
				level().addParticle(new DustParticleOptions(House.FOUR[random.nextInt(4)].color, 1), getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.02, 0);
			}
			return;
		}
		if (tickCount > STAYS || there == null) {
			level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 0.5f);
			discard();
			return;
		}
		if (tickCount < OPENS) {
			return;
		}
		for (Entity e : level.getEntities(this, getBoundingBox().inflate(-0.35, 0, -0.35), e -> e instanceof ServerPlayer p && !p.isSpectator() || e instanceof TamableAnimal pet && pet.isTame())) {
			Entity goes = e.getRootVehicle();
			if (goes.isOnPortalCooldown()) {
				continue;
			}
			goes.setPortalCooldown(60);
			goes.teleport(new TeleportTransition(there, spot, Vec3.ZERO, look, 0, TeleportTransition.PLACE_PORTAL_TICKET));
			goes.resetFallDistance();
			there.playSound(null, spot.x, spot.y, spot.z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.1f);
			if (e instanceof ServerPlayer p && p != owner && owner != null && !owner.isRemoved()) {
				Deeds.event(owner, "together", "door", 1);
			}
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
