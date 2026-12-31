package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.Homes.Trade;

import java.util.LinkedHashMap;
import java.util.Map;

/** Everything that a village is made of, drawn when it is asked for. */
final class Buildings {
	enum Kind {
		SMALL, HOME, LARGE, HALL, CHAPEL, TOWER, BARN, WELL, STALL, FIELD, PEN, DOCK, GATE, LAMP, TOUCH, STORE, MINE, SMITHY, SCHOOL, ROOST
	}

	/** One building of one village. The seed decides everything that is not said here. */
	record Design(Kind kind, Trade trade, String style, long seed) {
	}

	/** The last few plans: every chunk that a house stands in asks for it. */
	private static final Map<Design, HousePlan> DRAWN = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Design, HousePlan> eldest) {
			return size() > 160;
		}
	};

	private Buildings() {
	}

	static HousePlan get(Design design) {
		synchronized (DRAWN) {
			HousePlan plan = DRAWN.get(design);
			if (plan != null) {
				return plan;
			}
		}
		HousePlan plan = draw(design);
		synchronized (DRAWN) {
			DRAWN.put(design, plan);
		}
		return plan;
	}

	private static HousePlan draw(Design design) {
		HousePlan plan = new HousePlan(design.seed);
		Yards yards = new Yards(plan, VillageStyles.get(design.style).variant(plan.roll(3, 1, 4, 95)), design.trade);
		switch (design.kind) {
			case SMALL -> yards.home(0);
			case HOME -> yards.home(1);
			case LARGE -> yards.home(2);
			case HALL -> yards.hall();
			case CHAPEL -> yards.chapel();
			case TOWER -> yards.tower();
			case BARN -> yards.barn();
			case WELL -> yards.well();
			case STALL -> yards.stall();
			case FIELD -> yards.field();
			case PEN -> yards.pen();
			case DOCK -> yards.dock();
			case GATE -> yards.gate();
			case LAMP -> yards.lamp();
			case TOUCH -> yards.touch();
			case STORE -> yards.store();
			case MINE -> yards.mine();
			case SMITHY -> yards.smithy();
			case SCHOOL -> yards.school();
			case ROOST -> yards.roost();
		}
		plan.finish();
		return plan;
	}
}
