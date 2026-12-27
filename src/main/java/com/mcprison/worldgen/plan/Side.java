package com.mcprison.worldgen.plan;

import java.util.Locale;

/** Horizontal direction, named the way Minecraft's {@code facing} property spells it. */
public enum Side {
	NORTH(0, -1), SOUTH(0, 1), EAST(1, 0), WEST(-1, 0);

	public final int dx;
	public final int dz;

	Side(int dx, int dz) {
		this.dx = dx;
		this.dz = dz;
	}

	public Side opposite() {
		return switch (this) {
			case NORTH -> SOUTH;
			case SOUTH -> NORTH;
			case EAST -> WEST;
			case WEST -> EAST;
		};
	}

	public String axis() {
		return dx != 0 ? "x" : "z";
	}

	@Override
	public String toString() {
		return name().toLowerCase(Locale.ROOT);
	}
}
