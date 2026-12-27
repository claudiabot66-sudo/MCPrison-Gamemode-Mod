package com.mcprison.worldgen.plan;

public enum RoomKind {
	CORRIDOR(false), CELL_BLOCK(false), CELL(false), CAFETERIA(false), KITCHEN(false), YARD(false),
	SHOWERS(false), WORKSHOP(false), LAUNDRY(false), LIBRARY(false), INFIRMARY(false), ROLL_CALL(false),
	GUARD_ROOM(true), WARDEN_OFFICE(true), RECEPTION(true), TOWER(true), GROUNDS(true);

	/** Staff rooms sit behind security doors, so prisoners cannot walk into them. */
	public final boolean staffOnly;

	RoomKind(boolean staffOnly) {
		this.staffOnly = staffOnly;
	}
}
