package com.mcprison.worldgen.plan;

/** An axis-aligned block box, inclusive on both ends. */
public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
	public static Box of(Pos a, Pos b) {
		return new Box(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
				Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
	}

	public boolean contains(Pos p) {
		return p.x() >= x0 && p.x() <= x1 && p.y() >= y0 && p.y() <= y1 && p.z() >= z0 && p.z() <= z1;
	}

	public boolean containsColumn(int x, int z) {
		return x >= x0 && x <= x1 && z >= z0 && z <= z1;
	}

	public boolean intersects(Box o) {
		return x0 <= o.x1 && x1 >= o.x0 && y0 <= o.y1 && y1 >= o.y0 && z0 <= o.z1 && z1 >= o.z0;
	}
}
