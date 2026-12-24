package net.livingseasons.worldgen.trees;

import net.livingseasons.worldgen.WorldgenBlocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How a kind of tree grows. {@link TreeGrower} turns these numbers and a seed into blocks, so no two trees are the same.
 * Lengths are in blocks for a tree of {@link #height}; the grower scales them with the height it picks.
 *
 * <p>These numbers shape the terrain of every Living Worlds 2 world, so changing them changes trees in new chunks only.
 */
public final class TreeSpecies {
	public enum Form {
		/** One trunk to the top with rings of side branches: firs, spruces, pines, redwoods. */
		CONIFER,
		/** A trunk that forks into limbs that fork again, with leaves in clumps: oaks, maples, birches, willows, cherries. */
		SPREADING,
		/** Limbs that all reach up to one flat canopy: acacias, stone pines, baobabs, rainforest giants. */
		UMBRELLA,
		/** A thin curved trunk with a crown of arching fronds. */
		PALM,
		/** Bare limbs that sweep out and up, each with one big round puff of leaves at its end, like a cloud. */
		CLOUD,
		/** A stout trunk that opens into a dense fan of bare branches under one wide, domed roof of leaves: dragon blood trees. */
		PARASOL,
		/** Small and round, on almost no trunk. */
		BUSH
	}

	private static final Map<String, TreeSpecies> ALL = new LinkedHashMap<>();

	public final String name;
	public final Form form;
	/** Wood and leaves by vanilla block name, e.g. "oak" for oak_log, oak_wood and oak_leaves. */
	public String wood = "oak", leaves = "oak";
	/** Wood of the branches where it differs from the trunk's; null is the same. */
	public @Nullable String branches = null;
	/** A second leaf block mixed in, and how much of the crown it takes. */
	public String leaves2 = null;
	public double leaves2Share = 0;

	/** The wood and leaves of Biomes O' Plenty that take their place in worlds that build with that mod's blocks; null keeps ours. */
	private @Nullable String plentyWood, plentyLeaves;

	public double minHeight = 8, maxHeight = 12;
	/** Trunk radius at chest height, and how much wider the foot is (1 = no flare). */
	public double trunk = 0.5, flare = 1;
	/** Surface roots: how many, and how far they reach in trunk radii. */
	public int roots = 0;
	public double rootReach = 3;
	/** Sideways bend of the trunk as a share of the height. */
	public double bend = 0.04;
	/** Where the crown starts, as a share of the height. */
	public double crownBase = 0.3;
	public double crownRadius = 4;

	/** Spreading and umbrella: main limbs, how far they lean out (0 = straight up, 1 = flat), forks per limb, levels. */
	public int limbs = 4, levels = 2;
	public double limbLean = 0.6;
	/** Pull on branches: above 0 they turn up, below 0 they hang. */
	public double lift = 0.03;
	/** Restless direction changes: 0 straight, 0.4 gnarled like a bonsai. */
	public double gnarl = 0.12;
	/** Leaf clumps: half width, half height, and how much of the edge is ragged. */
	public double clump = 2.6, clumpHeight = 1.7, ragged = 0.4;
	/** Leaves hanging in strings under the crown. */
	public int strands = 0;
	/** Conifer outline: 0 = narrow column, 1 = cone, above 1 = most of the green near the top. */
	public double cone = 1;
	/** Conifer: blocks between rings of branches, and how much branches slope down. */
	public double ring = 2, droop = 0.25;
	/** Conifer: bare broken twigs under the crown. */
	public boolean deadTwigs = false;
	/** No leaves at all. */
	public boolean dead = false;
	/** Stands on arching roots in shallow water. */
	public boolean stilts = false;

	private TreeSpecies(String name, Form form) {
		this.name = name;
		this.form = form;
	}

	public static TreeSpecies get(String name) {
		TreeSpecies s = ALL.get(name);
		if (s == null) {
			throw new IllegalArgumentException("Unknown tree species " + name);
		}
		return s;
	}

	public static Map<String, TreeSpecies> all() {
		return ALL;
	}

	/** This tree's log, wood or leaves in the world that is loading, by the end of the block's name. */
	BlockState block(String end) {
		boolean leaf = end.equals("_leaves");
		String plenty = leaf ? plentyLeaves : plentyWood;
		return WorldgenBlocks.block(plenty == null ? null : plenty + end, (leaf ? leaves : wood) + end);
	}

	private static void plenty(@Nullable String wood, @Nullable String leaves, String... trees) {
		for (String tree : trees) {
			TreeSpecies s = get(tree);
			s.plentyWood = wood;
			s.plentyLeaves = leaves;
		}
	}

	private static TreeSpecies add(String name, Form form, String wood, String leaves, double min, double max) {
		TreeSpecies s = new TreeSpecies(name, form);
		s.wood = wood;
		s.leaves = leaves;
		s.minHeight = min;
		s.maxHeight = max;
		ALL.put(name, s);
		return s;
	}

	private TreeSpecies trunk(double radius, double flare, int roots, double reach) {
		this.trunk = radius;
		this.flare = flare;
		this.roots = roots;
		this.rootReach = reach;
		return this;
	}

	private TreeSpecies crown(double base, double radius) {
		this.crownBase = base;
		this.crownRadius = radius;
		return this;
	}

	private TreeSpecies limbs(int limbs, int levels, double lean, double lift, double gnarl) {
		this.limbs = limbs;
		this.levels = levels;
		this.limbLean = lean;
		this.lift = lift;
		this.gnarl = gnarl;
		return this;
	}

	private TreeSpecies clump(double width, double height, double ragged) {
		this.clump = width;
		this.clumpHeight = height;
		this.ragged = ragged;
		return this;
	}

	private TreeSpecies needles(double cone, double ring, double droop) {
		this.cone = cone;
		this.ring = ring;
		this.droop = droop;
		return this;
	}

	private TreeSpecies bend(double bend) {
		this.bend = bend;
		return this;
	}

	private TreeSpecies mix(String second, double share) {
		this.leaves2 = second;
		this.leaves2Share = share;
		return this;
	}

	static {
		// Temperate forests
		add("oak", Form.SPREADING, "oak", "oak", 11, 17).trunk(1.05, 1.6, 4, 2.6).crown(0.34, 6).limbs(5, 2, 0.62, 0.02, 0.16).clump(2.8, 2.1, 0.4);
		add("young_oak", Form.SPREADING, "oak", "oak", 7, 10).trunk(0.5, 1, 0, 0).crown(0.4, 3.4).limbs(3, 1, 0.55, 0.04, 0.14).clump(2.4, 1.7, 0.45);
		add("great_oak", Form.SPREADING, "oak", "oak", 19, 26).trunk(1.6, 1.8, 6, 3).crown(0.3, 11).limbs(6, 3, 0.7, 0.01, 0.17).clump(3.1, 2.4, 0.4).bend(0.05);
		add("elder_oak", Form.SPREADING, "dark_oak", "oak", 26, 34).trunk(2.6, 1.9, 8, 3.2).crown(0.28, 17).limbs(7, 3, 0.74, 0.006, 0.18).clump(3.5, 2.6, 0.4).bend(0.06);
		add("dark_oak", Form.SPREADING, "dark_oak", "dark_oak", 13, 19).trunk(1.4, 1.8, 6, 2.6).crown(0.42, 8).limbs(6, 2, 0.8, 0.02, 0.18).clump(3.3, 2.1, 0.3);
		add("maple", Form.SPREADING, "oak", "oak", 13, 20).trunk(1.05, 1.5, 4, 2.4).crown(0.26, 6).limbs(6, 2, 0.45, 0.04, 0.1).clump(2.8, 2.2, 0.38);
		add("beech", Form.SPREADING, "pale_oak", "oak", 15, 22).trunk(1.05, 1.7, 5, 2.4).crown(0.4, 6.5).limbs(6, 2, 0.4, 0.05, 0.08).clump(2.8, 2, 0.35);
		add("birch", Form.SPREADING, "birch", "birch", 13, 20).trunk(0.5, 1, 0, 0).crown(0.38, 3.8).limbs(7, 1, 0.42, 0.03, 0.08).clump(1.9, 1.6, 0.5).bend(0.03);
		add("birch_clump", Form.SPREADING, "birch", "birch", 10, 15).trunk(0.5, 1, 0, 0).crown(0.1, 4.6).limbs(4, 1, 0.3, 0.05, 0.08).clump(2.2, 1.8, 0.5);
		add("old_birch", Form.SPREADING, "birch", "birch", 21, 29).trunk(0.9, 1.4, 4, 2).crown(0.42, 6).limbs(8, 2, 0.45, 0.0, 0.1).clump(2.2, 1.7, 0.5);
		add("poplar", Form.SPREADING, "oak", "birch", 17, 25).trunk(0.6, 1.3, 0, 0).crown(0.12, 2.6).limbs(12, 1, 0.22, 0.09, 0.05).clump(1.7, 2.1, 0.4).bend(0.01);
		// Warm and wet
		add("willow", Form.SPREADING, "oak", "oak", 11, 17).trunk(1.1, 1.8, 6, 3).crown(0.38, 8).limbs(6, 2, 0.72, -0.012, 0.16).clump(3.0, 1.8, 0.35).strands = 6;
		add("elder_willow", Form.SPREADING, "dark_oak", "oak", 21, 28).trunk(2.2, 2, 8, 3.4).crown(0.36, 15).limbs(7, 3, 0.74, -0.006, 0.17).clump(3.3, 2, 0.35).strands = 7;
		add("swamp_oak", Form.SPREADING, "mangrove", "oak", 12, 18).trunk(0.8, 2.1, 7, 4).crown(0.5, 6).limbs(5, 2, 0.75, 0.0, 0.2).clump(2.7, 1.5, 0.4).strands = 4;
		add("mangrove", Form.UMBRELLA, "mangrove", "mangrove", 10, 16).trunk(0.6, 1, 8, 5).crown(0.55, 5.5).limbs(5, 1, 0.65, 0.05, 0.14).clump(2.8, 1.5, 0.4).stilts = true;
		add("jungle", Form.UMBRELLA, "jungle", "jungle", 17, 27).trunk(1.05, 1.8, 5, 3.2).crown(0.55, 8.5).limbs(6, 2, 0.6, 0.04, 0.12).clump(2.8, 1.3, 0.4);
		add("jungle_young", Form.SPREADING, "jungle", "jungle", 8, 13).trunk(0.5, 1, 0, 0).crown(0.45, 3.6).limbs(5, 1, 0.7, 0.0, 0.12).clump(2.3, 1.3, 0.45);
		add("kapok", Form.UMBRELLA, "jungle", "jungle", 36, 50).trunk(1.9, 2.4, 8, 4).crown(0.6, 20).limbs(8, 3, 0.72, 0.03, 0.12).clump(3.3, 1.5, 0.38);
		add("banyan", Form.UMBRELLA, "dark_oak", "jungle", 18, 26).trunk(2.4, 2, 10, 3).crown(0.42, 13).limbs(9, 2, 0.8, 0.03, 0.16).clump(3.4, 1.9, 0.35).strands = 5;
		add("palm", Form.PALM, "jungle", "jungle", 9, 16).trunk(0.5, 1.6, 4, 2).crown(0.95, 7).bend(0.26);
		add("tall_palm", Form.PALM, "jungle", "jungle", 17, 25).trunk(0.6, 1.8, 5, 2.4).crown(0.95, 7).bend(0.18);
		// Dry
		add("acacia", Form.UMBRELLA, "acacia", "acacia", 8, 13).trunk(0.6, 1.3, 3, 2).crown(0.42, 6).limbs(4, 1, 0.68, 0.03, 0.14).clump(3.4, 0.9, 0.3).bend(0.12);
		add("great_acacia", Form.UMBRELLA, "acacia", "acacia", 14, 20).trunk(1.1, 1.5, 5, 2.4).crown(0.42, 11).limbs(6, 2, 0.7, 0.03, 0.12).clump(3.6, 1.0, 0.28).bend(0.1);
		add("baobab", Form.UMBRELLA, "acacia", "acacia", 17, 24).trunk(3.0, 1.35, 7, 1.6).crown(0.66, 9).limbs(8, 2, 0.72, 0.04, 0.16).clump(2.8, 1.1, 0.4).bend(0.02);
		add("stone_pine", Form.UMBRELLA, "spruce", "spruce", 13, 19).trunk(0.7, 1.3, 3, 2).crown(0.6, 7).limbs(6, 1, 0.66, 0.05, 0.1).clump(3.4, 1.2, 0.3).bend(0.08);
		add("mesquite", Form.SPREADING, "acacia", "acacia", 5, 8).trunk(0.6, 1.2, 3, 2).crown(0.14, 5).limbs(4, 1, 0.7, 0.02, 0.3).clump(2.4, 1.0, 0.5);
		add("juniper", Form.SPREADING, "spruce", "acacia", 5, 9).trunk(0.7, 1.4, 3, 2).crown(0.18, 3.4).limbs(4, 1, 0.5, 0.05, 0.3).clump(2.1, 1.6, 0.45).mix("spruce", 0.3);
		// Grey bark, and red branches under a dark evergreen roof.
		add("dragon_blood", Form.PARASOL, "acacia", "spruce", 11, 16).trunk(1.05, 1.9, 6, 2.6).crown(0.44, 7.5).bend(0.05).branches = "stripped_mangrove";
		add("great_dragon_blood", Form.PARASOL, "acacia", "spruce", 18, 24).trunk(1.75, 2, 9, 2.8).crown(0.44, 13).bend(0.04).branches = "stripped_mangrove";
		add("young_dragon_blood", Form.PARASOL, "acacia", "spruce", 6, 9).trunk(0.6, 1.4, 4, 2).crown(0.5, 3.8).bend(0.08).branches = "stripped_mangrove";
		// Blossom
		add("cherry", Form.SPREADING, "cherry", "cherry", 10, 15).trunk(0.9, 1.7, 5, 2.4).crown(0.36, 7).limbs(5, 2, 0.74, 0.03, 0.24).clump(2.9, 1.6, 0.35).bend(0.14);
		add("great_cherry", Form.SPREADING, "cherry", "cherry", 18, 25).trunk(2.0, 1.9, 8, 3).crown(0.34, 14).limbs(7, 3, 0.78, 0.02, 0.24).clump(3.3, 1.8, 0.35).bend(0.12);
		add("pale_oak", Form.SPREADING, "pale_oak", "pale_oak", 12, 18).trunk(1.2, 1.8, 6, 3).crown(0.4, 7).limbs(6, 2, 0.74, -0.01, 0.24).clump(2.9, 1.7, 0.35).strands = 4;
		// Cold and high
		add("spruce", Form.CONIFER, "spruce", "spruce", 14, 23).trunk(0.6, 1.4, 0, 0).crown(0.1, 5.2).needles(1, 2, 0.3);
		add("young_spruce", Form.CONIFER, "spruce", "spruce", 7, 12).trunk(0.5, 1, 0, 0).crown(0.08, 3.5).needles(1, 2, 0.2);
		add("fir", Form.CONIFER, "spruce", "spruce", 22, 34).trunk(0.9, 1.6, 5, 2.2).crown(0.16, 6.6).needles(0.8, 2.4, 0.38);
		add("great_fir", Form.CONIFER, "spruce", "spruce", 38, 54).trunk(1.7, 1.8, 7, 2.6).crown(0.24, 9.6).needles(0.75, 3, 0.36).deadTwigs = true;
		add("pine", Form.CONIFER, "spruce", "spruce", 17, 27).trunk(0.6, 1.3, 0, 0).crown(0.55, 5.2).needles(0.35, 2.4, -0.05).deadTwigs = true;
		add("larch", Form.CONIFER, "spruce", "birch", 15, 24).trunk(0.6, 1.3, 0, 0).crown(0.16, 5).needles(0.9, 2.6, 0.1);
		add("alpine_fir", Form.CONIFER, "spruce", "spruce", 9, 17).trunk(0.5, 1.2, 0, 0).crown(0.04, 3.1).needles(0.7, 2, 0.4);
		add("krummholz", Form.SPREADING, "spruce", "spruce", 3, 6).trunk(0.5, 1, 0, 0).crown(0.1, 3).limbs(3, 1, 0.8, 0.0, 0.34).clump(2.0, 1.1, 0.5).bend(0.3);
		add("redwood", Form.CONIFER, "mangrove", "spruce", 50, 72).trunk(2.4, 2, 9, 2.6).crown(0.4, 9.5).needles(0.5, 3.2, 0.2).deadTwigs = true;
		add("giant_redwood", Form.CONIFER, "mangrove", "spruce", 78, 104).trunk(4.2, 2, 12, 2.4).crown(0.42, 15).needles(0.5, 3.6, 0.2).deadTwigs = true;
		// Giants that need more room than one chunk's reach
		add("world_oak", Form.SPREADING, "dark_oak", "oak", 58, 76).trunk(6.0, 2, 12, 3.2).crown(0.3, 38).limbs(8, 4, 0.72, 0.004, 0.16).clump(4.0, 2.6, 0.4).bend(0.06);
		add("world_cherry", Form.SPREADING, "cherry", "cherry", 46, 60).trunk(5.0, 2, 11, 3.2).crown(0.32, 34).limbs(8, 4, 0.76, 0.01, 0.22).clump(3.9, 2.3, 0.35).bend(0.12);
		add("world_willow", Form.SPREADING, "dark_oak", "oak", 46, 58).trunk(5.0, 2.1, 12, 3.6).crown(0.36, 34).limbs(8, 4, 0.74, -0.004, 0.17).clump(3.9, 2.3, 0.35).strands = 8;
		add("world_kapok", Form.UMBRELLA, "jungle", "jungle", 80, 104).trunk(4.6, 2.6, 13, 3.8).crown(0.62, 50).limbs(9, 4, 0.72, 0.02, 0.12).clump(4.4, 2.0, 0.38);
		// Dead wood and undergrowth
		TreeSpecies snag = add("snag", Form.CONIFER, "spruce", "spruce", 10, 22).trunk(0.6, 1.4, 3, 2).crown(0.25, 3.4).needles(0.8, 3, 0.1);
		snag.dead = true;
		TreeSpecies bare = add("dead_oak", Form.SPREADING, "oak", "oak", 8, 14).trunk(0.8, 1.6, 5, 2.6).crown(0.34, 6).limbs(4, 2, 0.66, 0.03, 0.3);
		bare.dead = true;
		add("azalea", Form.SPREADING, "oak", "azalea", 6, 10).trunk(0.6, 1.3, 3, 2).crown(0.34, 4).limbs(4, 1, 0.62, 0.03, 0.2).clump(2.4, 1.6, 0.4).mix("flowering_azalea", 0.35);
		// Poplar wood exists since Minecraft 26.3; only the packs for those versions name these.
		for (String color : new String[] {"red", "orange", "yellow"}) {
			add(color + "_poplar", Form.SPREADING, "poplar", color + "_poplar", 15, 24).trunk(0.6, 1.3, 0, 0).crown(0.14, 3.0).limbs(12, 1, 0.24, 0.08, 0.05).clump(1.8, 2.1, 0.4).bend(0.02);
		}
		add("aspen", Form.SPREADING, "birch", "birch", 16, 25).trunk(0.5, 1, 0, 0).crown(0.42, 2.6).limbs(9, 1, 0.3, 0.06, 0.06).clump(1.7, 1.9, 0.45).bend(0.02);
		add("cypress", Form.CONIFER, "spruce", "spruce", 13, 22).trunk(0.5, 1.2, 0, 0).crown(0.06, 1.9).needles(0.35, 1.5, -0.3);
		add("olive", Form.SPREADING, "oak", "acacia", 6, 9).trunk(1.0, 1.5, 5, 2.2).crown(0.26, 4.6).limbs(5, 1, 0.66, 0.03, 0.34).clump(2.4, 1.5, 0.42).bend(0.16);
		add("swamp_cypress", Form.SPREADING, "mangrove", "oak", 20, 30).trunk(1.1, 2.6, 8, 3).crown(0.55, 6).limbs(8, 1, 0.8, -0.005, 0.12).clump(2.6, 1.3, 0.45).bend(0.02).strands = 5;
		// Clouds: clump is the size of the puff at the end of a limb, half width and half height.
		add("cloud_tree", Form.CLOUD, "dark_oak", "oak", 40, 50).trunk(2.6, 1.9, 10, 3.2).crown(0.29, 17.5).limbs(8, 1, 0.7, 0, 0.1).clump(6, 5.6, 0.1).bend(0.2).mix("azalea", 0.15);
		add("small_cloud_tree", Form.CLOUD, "dark_oak", "oak", 15, 23).trunk(1.1, 1.8, 6, 3).crown(0.32, 7.5).limbs(5, 0, 0.7, 0, 0.1).clump(3.6, 3.3, 0.12).bend(0.24).mix("azalea", 0.15);
		add("blossom_cloud_tree", Form.CLOUD, "pale_oak", "cherry", 38, 48).trunk(2.5, 1.9, 10, 3.2).crown(0.29, 17.5).limbs(8, 1, 0.7, 0, 0.1).clump(6, 5.4, 0.1).bend(0.22);
		add("small_blossom_cloud_tree", Form.CLOUD, "pale_oak", "cherry", 14, 22).trunk(1.1, 1.8, 6, 3).crown(0.32, 7.5).limbs(5, 0, 0.7, 0, 0.1).clump(3.6, 3.2, 0.12).bend(0.26);
		// Weeping puffs on pale wood; the biome colors the leaves.
		add("moon_tree", Form.CLOUD, "pale_oak", "oak", 34, 44).trunk(2.3, 2, 10, 3.4).crown(0.34, 16).limbs(7, 1, 0.7, 0, 0.1).clump(5.8, 4.6, 0.1).bend(0.24).strands = 7;
		add("small_moon_tree", Form.CLOUD, "pale_oak", "oak", 13, 20).trunk(1, 1.9, 6, 3).crown(0.36, 7).limbs(5, 0, 0.7, 0, 0.1).clump(3.5, 2.8, 0.12).bend(0.26).strands = 4;
		// Flat, wide pads in storeys around a leaning trunk, like a giant bonsai.
		add("storey_tree", Form.CLOUD, "dark_oak", "oak", 34, 46).trunk(2.4, 2, 10, 3.4).crown(0.26, 15.5).limbs(9, 0, 0.7, 0, 0.1).clump(6.4, 2.9, 0.1).bend(0.34);
		add("small_storey_tree", Form.CLOUD, "dark_oak", "oak", 12, 19).trunk(1, 1.9, 6, 3).crown(0.28, 7).limbs(6, 0, 0.7, 0, 0.1).clump(3.8, 2, 0.12).bend(0.36);
		add("bush", Form.BUSH, "oak", "oak", 2, 3.4).crown(0, 2.3).clump(2.2, 1.5, 0.5);
		add("spruce_bush", Form.BUSH, "spruce", "spruce", 2, 3).crown(0, 2).clump(1.9, 1.4, 0.5);
		add("jungle_bush", Form.BUSH, "jungle", "jungle", 2, 4).crown(0, 2.6).clump(2.5, 1.5, 0.5);
		add("dry_bush", Form.BUSH, "acacia", "acacia", 2, 3).crown(0, 2).clump(1.9, 1.1, 0.6);

		plenty("maple", null, "maple");
		plenty("redwood", "redwood", "redwood", "giant_redwood");
		plenty("fir", "fir", "fir", "great_fir", "alpine_fir");
		plenty("pine", "pine", "pine", "stone_pine");
		plenty("palm", "palm", "palm", "tall_palm");
		plenty("willow", "willow", "willow", "elder_willow", "world_willow");
		plenty("mahogany", "mahogany", "kapok", "world_kapok", "banyan");
		plenty("dead", null, "snag", "dead_oak");
		plenty(null, "cypress", "cypress");
		plenty("origin_oak", "flowering_oak", "cloud_tree", "small_cloud_tree");
		plenty("maple", null, "blossom_cloud_tree", "small_blossom_cloud_tree");
		plenty("magic", "magic", "moon_tree", "small_moon_tree");
		plenty("jacaranda", "jacaranda", "storey_tree", "small_storey_tree");
	}
}
