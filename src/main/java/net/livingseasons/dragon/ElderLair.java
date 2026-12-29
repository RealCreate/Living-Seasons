package net.livingseasons.dragon;

import net.livingseasons.end.EndBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the elder dragon sleeps: a rock that floats high over the far End, with seven broken pillars around it, one for
 * each of its powers. It is built when someone comes near for the first time and not with the land, so that it is also in
 * worlds that are older than it is.
 */
final class ElderLair {
	static final int RADIUS = 44;
	private static final int HEIGHT = 176;
	private static final int NEAR = 240;
	private static final int BLOCKS_PER_TICK = 4000;
	static final int PILLARS = 7;
	static final double PILLAR_RING = 32;
	private static final BlockPos ALTAR_PLACE = new BlockPos(0, 1, 26);

	static final Block ALTAR = ElderItems.altar(Altar::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1, 3600000).lightLevel(s -> 11).noLootTable().pushReaction(PushReaction.IMMOVEABLE));

	private record Piece(BlockPos pos, BlockState state) {
	}

	private static @Nullable List<Piece> work;
	private static int done;

	private ElderLair() {
	}

	static void init() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> work = null);
	}

	/** The middle of the arena: the block that the dragon sleeps on. The same for a seed forever. */
	static BlockPos center(ServerLevel end) {
		RandomSource random = RandomSource.create(end.getSeed() ^ 0xE1DE2D4A607L);
		double turn = random.nextDouble() * Mth.TWO_PI, far = 5000 + 1500 * random.nextDouble();
		return new BlockPos((int) (Math.cos(turn) * far), HEIGHT, (int) (Math.sin(turn) * far));
	}

	static Vec3 arrival(ServerLevel end) {
		return Vec3.atBottomCenterOf(center(end).offset(0, 1, 35));
	}

	static void tick(ServerLevel end) {
		if (work != null) {
			build(end);
			return;
		}
		if (end.getGameTime() % 20 != 0 || end.players().isEmpty()) {
			return;
		}
		BlockPos center = center(end);
		boolean near = false;
		for (ServerPlayer player : end.players()) {
			near |= Math.hypot(player.getX() - center.getX(), player.getZ() - center.getZ()) < NEAR;
		}
		if (!near) {
			return;
		}
		end.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(center), 5);
		if (!end.hasChunksAt(center.offset(-RADIUS - 4, 0, -RADIUS - 4), center.offset(RADIUS + 4, 0, RADIUS + 4))) {
			return;
		}
		ElderStory.State state = ElderStory.state(end.getServer());
		if (!state.lair()) {
			start(end);
		} else if (state.backAt() <= end.getServer().overworld().getGameTime() && ElderStory.dragon(end.getServer()) == null && end.areEntitiesLoaded(ChunkPos.containing(center).pack())) {
			sleep(end);
		}
	}

	/** Lays the dragon down in its lair, asleep. */
	static void sleep(ServerLevel end) {
		ElderDragon elder = ElderStory.bring(end, Vec3.atBottomCenterOf(center(end).above()), 0);
		if (elder != null) {
			elder.setHealth(elder.getMaxHealth());
			elder.setAsleep(true);
		}
	}

	/** Builds the lair, or repairs what is broken. */
	static void start(ServerLevel end) {
		work = draw(end);
		done = 0;
	}

	/** All at once, for tests. */
	static void finish(ServerLevel end) {
		while (work != null) {
			build(end);
		}
	}

	private static void build(ServerLevel end) {
		int until = Math.min(work.size(), done + BLOCKS_PER_TICK);
		for (; done < until; done++) {
			Piece piece = work.get(done);
			if (end.getBlockState(piece.pos) != piece.state) {
				end.setBlock(piece.pos, piece.state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		if (done == work.size()) {
			work = null;
			ElderStory.remember(end.getServer(), ElderStory.state(end.getServer()).built());
		}
	}

	private static List<Piece> draw(ServerLevel end) {
		BlockPos center = center(end);
		RandomSource random = RandomSource.create(end.getSeed() ^ 0x1A12L);
		SimplexNoise noise = new SimplexNoise(random);
		List<Piece> out = new ArrayList<>();
		BlockState rock = EndBlocks.VOIDSTONE.defaultBlockState(), bricks = EndBlocks.VOIDSTONE_BRICKS.defaultBlockState(), dark = Blocks.OBSIDIAN.defaultBlockState(),
			black = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), rune = EndBlocks.CHISELED_VOIDSTONE.defaultBlockState();
		for (int x = -RADIUS - 3; x <= RADIUS + 3; x++) {
			for (int z = -RADIUS - 3; z <= RADIUS + 3; z++) {
				double r = Math.hypot(x, z), turn = Math.atan2(x, -z);
				double edge = RADIUS - 2 + 3.5 * noise.get(Math.cos(turn) * 1.6, Math.sin(turn) * 1.6);
				if (r > edge) {
					continue;
				}
				double in = 1 - r / edge;
				int deep = (int) (2 + 21 * Math.pow(in, 0.7) + 5 * noise.get(x * 0.09, z * 0.09) * Math.min(1, in * 4) + 7 * Math.max(0, noise.get(x * 0.17 + 40, z * 0.17)) * in);
				for (int y = -Math.max(1, deep); y < 0; y++) {
					double vein = noise.get(x * 0.11 + y * 0.13, z * 0.11 - y * 0.07);
					out.add(new Piece(center.offset(x, y, z), Math.abs(vein) < 0.06 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : vein > 0.45 ? dark : rock));
				}
				// The floor: worn paving, two rings of runes, and a ray of light to each pillar.
				double sector = turn / Mth.TWO_PI * PILLARS;
				int kind = Math.floorMod((int) Math.round(sector), PILLARS);
				double beside = Math.abs(sector - Math.round(sector)) * Mth.TWO_PI / PILLARS * r;
				double wear = noise.get(x * 0.13, z * 0.13 + 90);
				BlockState floor = r > edge - 3 || wear > 0.5 ? rock : wear < -0.35 ? cracked : noise.get(x * 0.4, z * 0.4) > 0 ? black : bricks;
				if (wear < 0.55 && (Math.abs(r - 13) < 0.5 || Math.abs(r - 28) < 0.5)) {
					floor = rune;
				} else if (r > 14 && r < 28 && beside < 0.6 && wear < 0.5) {
					floor = light(kind);
				} else if (r < 12.4 && r > 10.6) {
					floor = Blocks.GILDED_BLACKSTONE.defaultBlockState();
				}
				out.add(new Piece(center.offset(x, 0, z), floor));
				// Rocks stand up along the rim.
				int crag = r > edge - 4 && Math.abs(beside) > 3 && z < RADIUS * 0.8 ? (int) (4.5 * noise.get(x * 0.21 - 30, z * 0.21)) : 0;
				crag = Math.max(crag, r > edge - 1.6 ? 1 : 0);
				for (int y = 1; y <= 26; y++) {
					out.add(new Piece(center.offset(x, y, z), y <= crag ? rock : Blocks.AIR.defaultBlockState()));
				}
			}
		}
		for (int i = 0; i < PILLARS; i++) {
			double turn = Mth.TWO_PI * i / PILLARS;
			int px = (int) Math.round(Math.sin(turn) * PILLAR_RING), pz = (int) Math.round(-Math.cos(turn) * PILLAR_RING);
			int high = 11 + random.nextInt(8);
			for (int x = -3; x <= 3; x++) {
				for (int z = -3; z <= 3; z++) {
					double r = Math.max(Math.abs(x), Math.abs(z)) + 0.35 * Math.min(Math.abs(x), Math.abs(z));
					int top = r < 0.5 ? high + 2 : r < 1.2 ? high + (x + z > 0 ? 1 : 0) : r < 1.4 ? high - 1 : r < 2.8 ? (int) (high - 3 - 4 * random.nextDouble() - (x + z > 0 ? 2 : 0)) : r < 3.4 ? 1 + random.nextInt(2) : 0;
					for (int y = 1; y <= top; y++) {
						boolean core = r < 1.4, shows = y >= high - 1 && r < 1.2 || (y % 5 == 3 && r > 1.9 && r < 2.8 && (x == 0 || z == 0));
						out.add(new Piece(center.offset(px + x, y, pz + z), shows ? light(i) : core ? dark : random.nextInt(4) == 0 ? cracked : y % 5 == 0 ? rune : bricks));
					}
				}
			}
			if (i == 1 || i == 5) {
				// The ribs of those who came before.
				BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();
				double lie = turn + Math.PI / PILLARS;
				for (int rib = 0; rib < 5; rib++) {
					double bx = Math.sin(lie) * (22 + rib * 2.6), bz = -Math.cos(lie) * (22 + rib * 2.6);
					for (int s = -1; s <= 1; s += 2) {
						for (int k = 0; k <= 7 - Math.abs(rib - 2); k++) {
							double wide = 3.2 * Math.sin(0.5 + k * 0.33) * s;
							out.add(new Piece(center.offset((int) Math.round(bx + Math.cos(lie) * wide), 1 + k, (int) Math.round(bz + Math.sin(lie) * wide)), bone.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.Y)));
						}
					}
				}
			}
		}
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				if (Math.abs(x) + Math.abs(z) < 4) {
					out.add(new Piece(center.offset(ALTAR_PLACE).offset(x, -1, z), Math.abs(x) + Math.abs(z) == 3 ? rune : Blocks.GILDED_BLACKSTONE.defaultBlockState()));
				}
			}
		}
		out.add(new Piece(center.offset(ALTAR_PLACE), ALTAR.defaultBlockState()));
		return out;
	}

	private static BlockState light(int kind) {
		return switch (DragonKind.of(kind)) {
			case VOID -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
			case EMBER -> Blocks.SHROOMLIGHT.defaultBlockState();
			case FROST -> EndBlocks.AZURE_CRYSTAL.defaultBlockState();
			case BLOOM -> EndBlocks.ROSE_CRYSTAL.defaultBlockState();
			case SUN -> Blocks.OCHRE_FROGLIGHT.defaultBlockState();
			case SOUL -> Blocks.VERDANT_FROGLIGHT.defaultBlockState();
			case TIDE -> Blocks.SEA_LANTERN.defaultBlockState();
		};
	}

	/** Whoever sees the dragon and holds the chart wakes it here. */
	private static final class Altar extends Block {
		Altar(Properties properties) {
			super(properties);
		}

		@Override
		protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player who, InteractionHand hand, BlockHitResult hit) {
			if (hand != InteractionHand.MAIN_HAND) {
				return InteractionResult.PASS;
			}
			if (who instanceof ServerPlayer player && level instanceof ServerLevel server) {
				String answer = wake(server, player, stack);
				if (answer != null) {
					player.sendSystemMessage(Component.translatable("livingseasons.elder." + answer), true);
				}
			}
			return InteractionResult.SUCCESS;
		}

		@Override
		public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
			DragonKind kind = DragonKind.of(random.nextInt(DragonKind.values().length));
			level.addParticle(new net.minecraft.core.particles.DustParticleOptions(kind.color, 1), pos.getX() + random.nextDouble(), pos.getY() + 1.1, pos.getZ() + random.nextDouble(), 0, 0.05, 0);
			level.addParticle(ParticleTypes.END_ROD, pos.getX() + random.nextDouble(), pos.getY() + 1.1, pos.getZ() + random.nextDouble(), 0, 0.03, 0);
		}
	}

	/** Whether the wild one fights here, where nobody can call their own. */
	static boolean isFightNear(ServerPlayer player) {
		ElderDragon wild = player.level().dimension() == Level.END ? ElderStory.dragon(player.level().getServer()) : null;
		return wild != null && wild.fight != null && wild.fight.here(player);
	}

	/** Wakes the dragon for a fight. Otherwise says what is missing, or null if the player knows already. */
	static @Nullable String wake(ServerLevel level, ServerPlayer player, ItemStack held) {
		if (level.dimension() != Level.END || work != null) {
			return "wait";
		}
		boolean friend = ElderStory.isFriend(player);
		if (friend) {
			if (!player.getInventory().contains(stack -> stack.is(ElderItems.HORN))) {
				player.getInventory().placeItemBackInInventory(new ItemStack(ElderItems.HORN), net.minecraft.util.Prediction.SERVER_ONLY); // for whoever lost theirs
			}
			if (ElderConfig.INSTANCE.rematchDays < 0) {
				return "knows_you";
			}
			long week = ElderStory.untilRematch(level.getServer(), player.getUUID());
			if (week > 0) {
				player.sendSystemMessage(week > 24000 ? Component.translatable("livingseasons.elder.rematch.days", (week + 23999) / 24000) : Component.translatable("livingseasons.elder.rematch.minutes", (week + 1199) / 1200), true);
				return null;
			}
			if (!held.is(ElderItems.HORN) && !held.is(ElderItems.CHART)) {
				return "rematch.ready";
			}
		} else if (!held.is(ElderItems.CHART)) {
			return "needs_chart";
		}
		if (!friend && !player.hasEffect(Elder.SIGHT)) {
			return "needs_sight";
		}
		ElderStory.State state = ElderStory.state(level.getServer());
		long left = state.backAt() - level.getServer().overworld().getGameTime();
		if (left > 0) {
			player.sendSystemMessage(Component.translatable("livingseasons.elder.gone", (left + 1199) / 1200), true);
			return null;
		}
		ElderDragon elder = ElderStory.dragon(level.getServer());
		if (elder != null && elder.fight != null) {
			return "fights";
		}
		if (elder == null || !elder.isAsleep()) {
			elder = ElderStory.bring(level, Vec3.atBottomCenterOf(center(level).above()), 0);
		}
		if (elder == null) {
			return "wait";
		}
		if (friend) {
			// It knows them, and shows itself.
			player.addEffect(new net.minecraft.world.effect.MobEffectInstance(Elder.SIGHT, 1200));
		}
		start(level);
		elder.fight = new ElderFight(elder, level, Vec3.atBottomCenterOf(center(level).above()), player);
		return null;
	}
}
