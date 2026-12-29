package net.livingseasons.work;

/** How good someone is at a job. It comes from doing it, and stays when they do something else for a while. */
public enum Rank {
	APPRENTICE(0, 1f, 0, 4), SKILLED(300, 0.8f, 0.1f, 6), EXPERT(1500, 0.65f, 0.2f, 9), MASTER(5000, 0.5f, 0.35f, 12);

	/** The experience it takes. */
	public final int from;
	/** How long everything takes, compared with an apprentice. */
	final float time;
	/** How often one more of a thing comes home. */
	final float luck;
	/** How many stacks they carry before they go to the storehouse. */
	final int bag;

	Rank(int from, float time, float luck, int bag) {
		this.from = from;
		this.time = time;
		this.luck = luck;
		this.bag = bag;
	}

	public static Rank of(int xp) {
		Rank rank = APPRENTICE;
		for (Rank r : values()) {
			if (xp >= r.from) {
				rank = r;
			}
		}
		return rank;
	}

	public String key() {
		return "livingseasons.rank." + name().toLowerCase(java.util.Locale.ROOT);
	}

	/** Experience that the next one takes, or 0 for a master. */
	public int next() {
		return this == MASTER ? 0 : values()[ordinal() + 1].from;
	}
}
