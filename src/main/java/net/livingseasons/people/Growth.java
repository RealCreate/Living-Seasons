package net.livingseasons.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.worldgen.villages.Blueprint.Model;
import net.livingseasons.worldgen.villages.Blueprint.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What players have made of a village they live in: how large it is allowed to be, where its border runs, and what its builders have
 * put up. It stays with the village when they move away.
 *
 * @param core   the land that always belongs to it
 * @param border the land where it may build
 */
public record Growth(String town, ResourceKey<Level> dimension, Step step, BoundingBox core, BoundingBox border, List<Built> built) {
	/** @param box what the building takes up */
	public record Built(Spot spot, BoundingBox box) {
		static final Codec<Built> CODEC = RecordCodecBuilder.create(i -> i.group(
			Spot.CODEC.fieldOf("spot").forGetter(Built::spot),
			BoundingBox.CODEC.fieldOf("box").forGetter(Built::box)
		).apply(i, Built::new));
	}

	private static final Codec<Growth> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(Growth::town),
		Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Growth::dimension),
		Codec.STRING.xmap(Step::valueOf, Step::name).fieldOf("step").forGetter(Growth::step),
		BoundingBox.CODEC.fieldOf("core").forGetter(Growth::core),
		BoundingBox.CODEC.fieldOf("border").forGetter(Growth::border),
		Built.CODEC.listOf().optionalFieldOf("built", List.of()).forGetter(Growth::built)
	).apply(i, Growth::new));

	private static final AttachmentType<Map<String, Growth>> ALL = AttachmentRegistry.create(LivingSeasons.id("village_growth"), b -> b.persistent(
		CODEC.listOf().xmap(list -> {
			Map<String, Growth> out = new LinkedHashMap<>();
			list.forEach(g -> out.put(g.town(), g));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	/** How long each side of the border may be, for every step. */
	private static final int[] WIDEST = {96, 112, 136, 176, 224, 272};
	/** How far above and below its land a village reaches. */
	private static final int UP = 40, DOWN = 16;

	static void init() {
	}

	private static Map<String, Growth> all(MinecraftServer server) {
		return server.overworld().getAttachedOrCreate(ALL);
	}

	/** Null for a village that nobody has ever lived in. */
	public static @Nullable Growth of(MinecraftServer server, String town) {
		return all(server).get(town);
	}

	private Growth save(MinecraftServer server) {
		Map<String, Growth> all = all(server);
		all.put(town, this);
		server.overworld().setAttached(ALL, all); // marks it for saving
		HomeVillages.moved(server, this);
		return this;
	}

	/** The village whose border runs around a place, or null. */
	public static @Nullable String at(ServerLevel level, BlockPos pos) {
		for (Growth g : all(level.getServer()).values()) {
			if (g.dimension == level.dimension() && within(g.border, pos.getX(), pos.getZ()) && pos.getY() >= g.core.minY() - DOWN && pos.getY() <= g.core.maxY() + UP) {
				return g.town;
			}
		}
		return null;
	}

	private static boolean within(BoundingBox box, int x, int z) {
		return x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ();
	}

	/** Whether a block belongs to something that a builder has put up. */
	public static boolean inHouse(ServerLevel level, BlockPos pos) {
		String town = at(level, pos);
		return town != null && (of(level.getServer(), town).covers(pos) || net.livingseasons.work.Work.isBuilding(level.getServer(), town, pos));
	}

	public boolean covers(BlockPos pos) {
		return built.stream().anyMatch(b -> b.box.isInside(pos));
	}

	/** Someone moves in: from now on it grows as its players want. */
	static Growth begin(ServerLevel level, Town town, BoundingBox land) {
		Growth known = of(level.getServer(), town.id());
		if (known != null) {
			return known;
		}
		Step step = Step.found(level, town);
		return new Growth(town.id(), level.dimension(), step, land, land, List.of()).wider(12).save(level.getServer());
	}

	/** How long a side may be, which is never less than it was from the start. */
	public int widest(boolean alongX) {
		return Math.max(WIDEST[step.ordinal()], (alongX ? core.getXSpan() : core.getZSpan()) + 24);
	}

	/** The border moved outward on all sides, as far as it may be. */
	private Growth wider(int by) {
		return new Growth(town, dimension, step, core, fit(border.inflatedBy(by, 0, by)), built);
	}

	/** The nearest border to the one that someone wishes for: around all of the village, and not too large. */
	private BoundingBox fit(BoundingBox wish) {
		BoundingBox least = least();
		int[] x = fit(wish.minX(), wish.maxX(), least.minX(), least.maxX(), widest(true)), z = fit(wish.minZ(), wish.maxZ(), least.minZ(), least.maxZ(), widest(false));
		return new BoundingBox(x[0], core.minY(), z[0], x[1], core.maxY(), z[1]);
	}

	private static int[] fit(int from, int to, int leastFrom, int leastTo, int widest) {
		from = Math.min(from, leastFrom);
		to = Math.max(to, leastTo);
		int over = to - from + 1 - Math.max(widest, leastTo - leastFrom + 1);
		if (over > 0) {
			// From both sides, but never into the village.
			int left = Math.clamp(over / 2, Math.max(0, over - (to - leastTo)), leastFrom - from);
			from += left;
			to -= over - left;
		}
		return new int[] {from, to};
	}

	/** The land that the border has to go around: where the village began, and everything that was built. */
	public BoundingBox least() {
		BoundingBox least = core;
		for (Built b : built) {
			least = BoundingBox.encapsulating(least, b.box.inflatedBy(2));
		}
		return least;
	}

	/** Moves the border. */
	Growth redraw(MinecraftServer server, BoundingBox wish) {
		return new Growth(town, dimension, step, core, fit(wish), built).save(server);
	}

	/** The next step, and as much more land as it gives. */
	Growth up(MinecraftServer server) {
		Step next = Step.values()[step.ordinal() + 1];
		return new Growth(town, dimension, next, core, border, built).wider((WIDEST[next.ordinal()] - WIDEST[step.ordinal()]) / 2).save(server);
	}

	/** A building is finished. */
	public Growth with(MinecraftServer server, Spot spot) {
		List<Built> all = new ArrayList<>(built);
		all.add(new Built(spot, spot.box()));
		return new Growth(town, dimension, step, core, border, List.copyOf(all)).save(server);
	}

	public int homes() {
		return (int) built.stream().filter(b -> b.spot.print().model().isHome()).count();
	}

	/** Homes whose beds are gone are homes no longer. */
	void look(ServerLevel level) {
		List<Built> left = built.stream().filter(b -> !b.spot.print().model().isHome() || !stands(level, b.box) || BlockPos.betweenClosedStream(b.box).anyMatch(p -> level.getBlockState(p).is(net.minecraft.tags.BlockTags.BEDS))).toList();
		if (left.size() < built.size()) {
			new Growth(town, dimension, step, core, border, left).save(level.getServer());
		}
	}

	private static boolean stands(ServerLevel level, BoundingBox box) {
		return level.isLoaded(new BlockPos(box.minX(), box.minY(), box.minZ())) && level.isLoaded(new BlockPos(box.maxX(), box.minY(), box.maxZ()))
			&& level.isLoaded(new BlockPos(box.minX(), box.minY(), box.maxZ())) && level.isLoaded(new BlockPos(box.maxX(), box.minY(), box.minZ()));
	}

	// --- What the next step asks for ---

	/**
	 * @param homes  how many homes it takes
	 * @param mood   how happy its people have to be on average
	 * @param models buildings it has to have
	 */
	public record Wants(int homes, int mood, List<Model> models) {
	}

	private static final Map<Step, Wants> WANTS = Map.of(
		Step.FARMSTEAD, new Wants(3, 0, List.of(Model.WELL)),
		Step.HAMLET, new Wants(5, 45, List.of(Model.STOREHOUSE, Model.FIELD)),
		Step.VILLAGE, new Wants(9, 50, List.of(Model.BARN, Model.TOWER)),
		Step.TOWN, new Wants(17, 55, List.of(Model.MINE, Model.SMITHY, Model.CHAPEL)),
		Step.CITY, new Wants(31, 60, List.of(Model.HALL, Model.LANDMARK, Model.STALL)));

	/** What it takes to go further, or null for a city. */
	public @Nullable Wants wants() {
		return step == Step.CITY ? null : WANTS.get(Step.values()[step.ordinal() + 1]);
	}

	/** Which buildings the village has, whoever made them. */
	public Set<Model> has(ServerLevel level, Town at) {
		Set<Model> has = EnumSet.noneOf(Model.class);
		has.addAll(Towns.models(level, at));
		built.forEach(b -> has.add(b.spot.print().model()));
		has.addAll(net.livingseasons.work.Work.has(level.getServer(), town));
		return has;
	}

	/** Whether there is still room for a home under the limit of the server. */
	public boolean hasRoom(ServerLevel level, Town at) {
		return Towns.homes(level, at) < VillagerConfig.INSTANCE.mostHomes;
	}
}
