package net.livingseasons.client.maps;

import com.mojang.blaze3d.platform.NativeImage;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.display.DisplayType;
import journeymap.api.v2.client.display.MarkerOverlay;
import journeymap.api.v2.client.model.MapImage;
import journeymap.api.v2.common.JourneyMapPlugin;
import net.livingseasons.LivingSeasons;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RunePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The runestones on JourneyMap, drawn as on our own maps. Only JourneyMap loads this class. */
@JourneyMapPlugin(apiVersion = "2.0.0")
public final class JourneyMapStones implements IClientPlugin, MapStones.Marks {
	private static final Identifier ART = LivingSeasons.id("textures/gui/runes/map.png");
	/** Where the stones are in that picture. */
	private static final int ART_X = 402, ART_STEP = 18, W = 14, H = 16;

	private IClientAPI api;

	@Override
	public String getModId() {
		return LivingSeasons.MOD_ID;
	}

	@Override
	public void initialize(IClientAPI api) {
		this.api = api;
		MapStones.journeyMap(this);
	}

	@Override
	public boolean oneDimension() {
		return false;
	}

	@Override
	public boolean show(List<RunePayloads.Entry> stones, ResourceKey<Level> dimension) throws Exception {
		api.removeAll(LivingSeasons.MOD_ID, DisplayType.Marker);
		Map<RuneKind, NativeImage> pictures = pictures();
		for (RunePayloads.Entry stone : stones) {
			MapImage icon = new MapImage(pictures.get(stone.kind())).setAnchorX(W / 2.0).setAnchorY(H - 1.0).setBlur(false);
			MarkerOverlay mark = new MarkerOverlay(LivingSeasons.MOD_ID, stone.pos(), icon);
			mark.setDimension(stone.dimension()).setTitle(stone.name() + "\n" + MapStones.kind(stone).getString());
			api.show(mark);
		}
		return true;
	}

	private static Map<RuneKind, NativeImage> pictures() throws IOException {
		Map<RuneKind, NativeImage> out = new EnumMap<>(RuneKind.class);
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(ART); NativeImage art = NativeImage.read(in)) {
			for (RuneKind kind : RuneKind.values()) {
				NativeImage picture = new NativeImage(W, H, false);
				for (int y = 0; y < H; y++) {
					for (int x = 0; x < W; x++) {
						picture.setPixel(x, y, art.getPixel(ART_X + x, kind.ordinal() * ART_STEP + y));
					}
				}
				out.put(kind, picture);
			}
		}
		return out;
	}
}
