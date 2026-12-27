package com.mcprison.worldgen.plan;

/** A block position relative to the plan's north-west bottom corner. */
public record Pos(int x, int y, int z) {
	public Pos up(int n) {
		return new Pos(x, y + n, z);
	}

	public Pos step(Side side, int n) {
		return new Pos(x + side.dx * n, y, z + side.dz * n);
	}
}
