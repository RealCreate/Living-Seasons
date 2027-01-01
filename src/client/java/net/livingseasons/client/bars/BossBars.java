package net.livingseasons.client.bars;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bars.BarPayload;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.mixin.BossOverlayAccessor;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every boss and army has a boss bar of its own. The server sends Minecraft's own bars, and the words in their names say whose they are,
 * as for the music. The first of ours is big and shows a mark for each helper, those below it are slim and count them.
 * The pictures come from tools/bars/build_bars.py.
 */
public final class BossBars {
	/** Where the filling is in a picture, and its size. */
	private static final int X = 29, Y = 20, LONG = 182, THICK = 5;
	private static final int W = 240, H = 44, SIZE = 256;
	private static final int FLOW = 88, FRAMES = 16, TRAIL = 168, CLOSED = 173;
	/** The room that a big bar and a slim one take. */
	private static final int BIG = 40, SLIM = 23;
	private static final int MARK = 10, MOST_MARKS = 14;
	private static final Identifier MARKS = LivingSeasons.id("textures/gui/bars/marks.png");

	/** What is drawn, and the color of its name. */
	private static final Map<String, Integer> COLORS = new HashMap<>();
	private static final Map<String, Identifier> PICTURES = new HashMap<>();

	static {
		String[] looks = {"thorn_stag", "c9f7a0", "cinder_giant", "ffc477", "hollow_reaper", "ffd27a", "frost_matriarch", "d5f3ff",
			"keeper_thorn", "c3e8a0", "keeper_cinder", "ffcf8a", "keeper_hollow", "dcc2ff", "keeper_frost", "c5ecff", "keeper_closed", "ffe38a",
			"ender_dragon", "eeb0ff", "crystal_colossus", "bff4ff",
			"elder_dragon_void", "d79aff", "elder_dragon_ember", "ff9a5c", "elder_dragon_frost", "a9e2ff", "elder_dragon_bloom", "ffa9d3",
			"elder_dragon_sun", "ffdf7a", "elder_dragon_soul", "84f0d4", "elder_dragon_tide", "7adcff", "elder_dragon_alpha", "fff3d6",
			"army_thorn", "a4e87a", "army_cinder", "ffb45c", "army_hollow", "c79aff", "army_frost", "a9defa",
			"warlord_thorn", "a4e87a", "warlord_cinder", "ffb45c", "warlord_hollow", "c79aff", "warlord_frost", "a9defa"};
		for (int i = 0; i < looks.length; i += 2) {
			COLORS.put(looks[i], 0xff000000 | Integer.parseInt(looks[i + 1], 16));
			PICTURES.put(looks[i], LivingSeasons.id("textures/gui/bars/" + looks[i] + ".png"));
		}
	}

	private static final Map<UUID, BarPayload> HELPERS = new HashMap<>();
	private static final Map<UUID, Trail> TRAILS = new HashMap<>();

	/** The light behind the filling: it waits for a moment after a hit and then follows. */
	private static final class Trail {
		float at, was;
		long hit, now;

		float follow(float progress) {
			long time = Util.getMillis();
			if (progress < was - 0.0005f) {
				hit = time;
			}
			was = progress;
			if (progress >= at || now == 0) {
				at = progress;
			} else if (time - hit > 450) {
				at = Math.max(progress, at - Math.min(100, time - now) * 0.0005f);
			}
			now = time;
			return at;
		}
	}

	private static int height;
	private static long drawn;

	private BossBars() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(BarPayload.TYPE, (payload, context) -> HELPERS.put(payload.bar(), payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			HELPERS.clear();
			TRAILS.clear();
		}));
	}

	/** Draws all bars if one of them is ours, and says whether it did. */
	public static boolean draw(BossOverlayAccessor overlay, GuiGraphicsExtractor g) {
		var bars = overlay.livingseasons$events().values();
		if (!SeasonsConfig.INSTANCE.bossBars || bars.stream().allMatch(b -> look(b.getName()) == null)) {
			return false;
		}
		g.nextStratum();
		Font font = Minecraft.getInstance().font;
		int middle = g.guiWidth() / 2, y = 0;
		boolean first = true;
		for (LerpingBossEvent bar : bars) {
			String look = look(bar.getName());
			if (look == null) {
				overlay.livingseasons$bar(g, middle - LONG / 2, y + 12, bar);
				g.text(font, bar.getName(), middle - font.width(bar.getName()) / 2, y + 3, -1);
				y += 19;
			} else {
				y += ours(g, font, bar, look, middle, y, first);
				first = false;
			}
			if (y >= g.guiHeight() / 3) {
				break;
			}
		}
		height = y;
		drawn = Util.getMillis();
		return true;
	}

	/** How much of the top of the screen our bars take right now, below the season dial. For whatever else hangs there. */
	public static int height() {
		return Util.getMillis() - drawn < 250 ? height : 0;
	}

	/** Returns how much room it takes. */
	private static int ours(GuiGraphicsExtractor g, Font font, LerpingBossEvent bar, String look, int middle, int top, boolean big) {
		Identifier picture = PICTURES.get(look);
		BarPayload helpers = HELPERS.get(bar.getId());
		int width = font.width(bar.getName()), name = top + (big ? 6 : 1);
		// A long name does not fit between what stands up at both ends, so it goes above it.
		int y = big ? top + (width > 166 ? 9 : 0) : top - 6;
		if (y > top) {
			name = top + 2;
		}
		int x = middle - W / 2, left = x + X, in = y + Y;
		ClientCompat.blit(g, picture, x, y, 0, big ? 0 : H, W, H, SIZE, SIZE);
		float progress = Math.clamp(bar.getProgress(), 0, 1);
		int full = Mth.lerpDiscrete(progress, 0, LONG), trail = Mth.lerpDiscrete(TRAILS.computeIfAbsent(bar.getId(), id -> new Trail()).follow(progress), 0, LONG);
		if (helpers != null && helpers.closed()) {
			ClientCompat.blit(g, picture, left, in, 0, CLOSED, LONG, THICK, SIZE, SIZE);
		} else {
			if (trail > full) {
				ClientCompat.blit(g, picture, left + full, in, full, TRAIL, trail - full, THICK, SIZE, SIZE);
			}
			if (full > 0) {
				int frame = (int) (Util.getMillis() / 110 % FRAMES);
				ClientCompat.blit(g, picture, left, in, 0, FLOW + frame * THICK, full, THICK, SIZE, SIZE);
				if (full < LONG) {
					ClientCompat.blit(g, picture, left + full - 1, in, 241, 0, 1, THICK, SIZE, SIZE);
				}
			}
		}
		g.text(font, bar.getName(), middle - width / 2, name, COLORS.get(look));
		if (helpers != null && !helpers.groups().isEmpty()) {
			if (big) {
				marks(g, font, helpers.groups(), middle, y + 30);
			} else {
				count(g, font, helpers.groups(), left + LONG + 17, in - 2);
			}
		}
		return big ? BIG + y - top : SLIM;
	}

	/** One mark for each, or a number when there are too many. */
	private static void marks(GuiGraphicsExtractor g, Font font, List<BarPayload.Group> groups, int middle, int y) {
		int all = groups.stream().mapToInt(BarPayload.Group::total).sum();
		if (all > MOST_MARKS) {
			count(g, font, groups, middle - (widthOf(font, groups) - 5) / 2, y);
			return;
		}
		int x = middle - (all * MARK + (groups.size() - 1) * 5) / 2;
		for (BarPayload.Group group : groups) {
			for (int i = 0; i < group.total(); i++) {
				mark(g, group, i < group.alive(), x, y);
				x += MARK;
			}
			x += 5;
		}
	}

	private static void count(GuiGraphicsExtractor g, Font font, List<BarPayload.Group> groups, int x, int y) {
		for (BarPayload.Group group : groups) {
			mark(g, group, group.alive() > 0, x, y);
			String text = String.valueOf(group.alive());
			g.text(font, text, x + MARK + 1, y + 1, group.alive() > 0 ? -1 : 0xff8a8a8a);
			x += MARK + 6 + font.width(text);
		}
	}

	private static int widthOf(Font font, List<BarPayload.Group> groups) {
		return groups.stream().mapToInt(group -> MARK + 6 + font.width(String.valueOf(group.alive()))).sum();
	}

	private static void mark(GuiGraphicsExtractor g, BarPayload.Group group, boolean alive, int x, int y) {
		ClientCompat.blit(g, MARKS, x, y, group.helper() * MARK, alive ? 0 : MARK, MARK, MARK, SIZE, 32);
	}

	/** What the server has told about this bar, or null. */
	public static @Nullable BarPayload helpers(UUID bar) {
		return HELPERS.get(bar);
	}

	// --- Whose bar it is ---

	/** The name of the picture for a bar with this name, or null for a bar that is not ours. */
	public static @Nullable String look(Component name) {
		List<String> words = new ArrayList<>();
		collect(name, words);
		boolean led = words.contains("livingseasons.army.led"), army = words.stream().anyMatch(w -> w.startsWith("livingseasons.army."));
		for (String word : words) {
			String look = word;
			if (army) {
				look = (led ? "warlord_" : "army_") + word.substring(word.lastIndexOf('.') + 1);
			} else if (word.equals("livingseasons.elder.alpha")) {
				look = "elder_dragon_alpha";
			} else if (word.startsWith("livingseasons.dragon.kind.")) {
				look = "elder_dragon_" + word.substring("livingseasons.dragon.kind.".length());
			} else if (word.startsWith("entity.livingseasons.") || word.equals("entity.minecraft.ender_dragon")) {
				look = word.substring(word.lastIndexOf('.') + 1);
			}
			if (COLORS.containsKey(look)) {
				return look;
			}
		}
		return null;
	}

	private static void collect(Component text, List<String> words) {
		if (text.getContents() instanceof TranslatableContents translated) {
			words.add(translated.getKey());
			for (Object arg : translated.getArgs()) {
				if (arg instanceof Component inner) {
					collect(inner, words);
				}
			}
		}
		text.getSiblings().forEach(part -> collect(part, words));
	}
}
