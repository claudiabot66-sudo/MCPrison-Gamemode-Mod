package com.mcprison.worldgen.plan;

/**
 * A room's own coordinates. {@code u} runs along the wall with the door and {@code v} runs from that wall
 * into the room, so furnishing code is written once and works for any rotation or mirror image.
 */
record Frame(int x, int z, Side uSide, Side vSide, int width, int depth) {
	Pos at(int u, int y, int v) {
		return new Pos(x + uSide.dx * u + vSide.dx * v, y, z + uSide.dz * u + vSide.dz * v);
	}

	Box box(int u0, int y0, int v0, int u1, int y1, int v1) {
		return Box.of(at(u0, y0, v0), at(u1, y1, v1));
	}

	Box interior(int y0, int y1) {
		return box(0, y0, 0, width - 1, y1, depth - 1);
	}

	/** Direction from the back of the room towards its door. */
	Side toDoor() {
		return vSide.opposite();
	}

	int middle() {
		return width / 2;
	}
}
