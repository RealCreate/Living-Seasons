package net.livingseasons.work;

import net.livingseasons.work.Works.Post;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The place around a work post as its workers see it: what there is to do, and who does it. Not saved. */
final class Site {
	private static final Map<String, Site> OPEN = new HashMap<>();
	private static final int MOST = 500;

	final ServerLevel level;
	final String town;
	Post post;
	private List<Chore> chores = List.of();
	private long looked = -1000;
	/** What someone is doing now. */
	final Set<BlockPos> taken = new HashSet<>();
	/** What nobody could reach or what has to grow again, and until when. */
	private final Map<BlockPos, Long> later = new HashMap<>();
	/** Those who work here now. */
	final Set<Hand> crew = new HashSet<>();

	private Site(ServerLevel level, Post post, String town) {
		this.town = town;
		this.level = level;
		this.post = post;
	}

	static void clear() {
		OPEN.clear();
	}

	Works works() {
		return Works.of(level.getServer(), town);
	}

	static Site of(ServerLevel level, Post post, String town) {
		Site site = OPEN.computeIfAbsent(level.dimension().identifier() + "/" + post.pos().asLong(), k -> new Site(level, post, town));
		if (site.level != level || !site.town.equals(town)) {
			site = new Site(level, post, town);
			OPEN.put(level.dimension().identifier() + "/" + post.pos().asLong(), site);
		}
		if (!site.post.equals(post)) {
			site.post = post;
			site.looked = -1000;
		}
		return site;
	}

	/** Everything there is to do here. Looks around again now and then, sooner if there was nothing. */
	List<Chore> chores() {
		long now = level.getGameTime();
		if (now - looked > (chores.isEmpty() ? 100 : 400)) {
			looked = now;
			later.values().removeIf(until -> until < now);
			crew.removeIf(h -> h.site != this || h.self.isRemoved());
			taken.clear();
			crew.forEach(h -> {
				if (h.chore != null) {
					taken.add(h.chore.at);
				}
			});
			List<Chore> found = new ArrayList<>();
			Chores.look(this, chore -> {
				if (found.size() < MOST && !later.containsKey(chore.at)) {
					found.add(chore);
				}
			});
			chores = found;
		}
		return chores;
	}

	void done(Chore chore) {
		taken.remove(chore.at);
		if (!chore.stays()) {
			chores.remove(chore);
		}
	}

	/** Looks around again the next time someone asks. */
	void again() {
		looked = -1000;
	}

	void leave(BlockPos pos, int ticks) {
		later.put(pos, level.getGameTime() + ticks);
	}

	boolean isLater(BlockPos pos) {
		return later.containsKey(pos);
	}
}
