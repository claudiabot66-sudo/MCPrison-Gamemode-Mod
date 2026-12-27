package com.mcprison.worldgen.plan;

public enum RoomKind {
	CORRIDOR(false), CELL_BLOCK(false), CELL(false), CAFETERIA(false), KITCHEN(false), YARD(false),
	SHOWERS(false), WORKSHOP(false), LAUNDRY(false), LIBRARY(false), INFIRMARY(false),
	GUARD_ROOM(true), WARDEN_OFFICE(true), RECEPTION(true), TOWER(true), VENT(true), GROUNDS(true);

	/** Prisoners cannot simply walk in: these sit behind security doors, vents or the outer walls. */
	public final boolean staffOnly;

	RoomKind(boolean staffOnly) {
		this.staffOnly = staffOnly;
	}
}
