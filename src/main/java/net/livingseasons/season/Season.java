package net.livingseasons.season;

import java.util.Locale;

public enum Season {
	SPRING, SUMMER, FALL, WINTER;

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String displayName() {
		String id = id();
		return Character.toUpperCase(id.charAt(0)) + id.substring(1);
	}

	public static Season byId(String id) {
		for (Season s : values()) {
			if (s.id().equals(id) || (s == FALL && id.equals("autumn"))) {
				return s;
			}
		}
		return null;
	}
}
