package net.livingseasons.client.maps;

import net.livingseasons.LivingSeasons;
import net.livingseasons.runes.RunePayloads;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.WaypointVisibilityType;
import xaero.hud.minimap.waypoint.thirdparty.ThirdPartyWaypoints;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.List;

/** The runestones as waypoints on Xaero's World Map, which gets them from Xaero's Minimap. They are never saved with the player's own. */
final class XaeroStones implements MapStones.Marks {
	/** Xaero's Minimap only looks at blocks that have changed, unless it is told to start over. */
	static void redrawMinimap() {
		MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
		if (session != null) {
			session.getProcessor().getMinimapWriter().setClearBlockColours(true);
		}
	}

	@Override
	public boolean oneDimension() {
		return true;
	}

	@Override
	public boolean show(List<RunePayloads.Entry> stones, ResourceKey<Level> dimension) {
		MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
		MinimapWorld world = session == null ? null : session.getWorldManager().getCurrentWorld();
		if (world == null || world.getContainer() == null || world.getDimId() != dimension) {
			return false;
		}
		ThirdPartyWaypoints group = world.getContainer().getThirdPartyWaypointManager().get(LivingSeasons.id("runestones"));
		group.clear();
		for (RunePayloads.Entry stone : stones) {
			if (stone.dimension() != dimension) {
				continue;
			}
			WaypointColor color = switch (stone.kind()) {
				case RUNESTONE -> WaypointColor.AQUA;
				case GREAT -> WaypointColor.GOLD;
				case WAYSHRINE -> WaypointColor.PURPLE;
			};
			Waypoint mark = new Waypoint(stone.pos().getX(), stone.pos().getY(), stone.pos().getZ(), stone.name(), "R", color, WaypointPurpose.NORMAL);
			// Only on the big map. In the world and around the minimap, a dozen stones would be in the way.
			mark.setVisibility(WaypointVisibilityType.WORLD_MAP_LOCAL);
			group.add(stone.id().toString(), mark);
		}
		return true;
	}
}
