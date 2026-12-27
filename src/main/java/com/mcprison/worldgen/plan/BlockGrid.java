package com.mcprison.worldgen.plan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A dense box of block states, stored as command-style strings such as {@code minecraft:ladder[facing=east]}. */
public final class BlockGrid {
	public final int width;
	public final int height;
	public final int depth;
	private final short[] cells;
	private final List<String> palette = new ArrayList<>();
	private final Map<String, Short> ids = new HashMap<>();

	public BlockGrid(int width, int height, int depth) {
		this.width = width;
		this.height = height;
		this.depth = depth;
		this.cells = new short[width * height * depth];
		idOf(Blocks.AIR);
	}

	public boolean inside(int x, int y, int z) {
		return x >= 0 && y >= 0 && z >= 0 && x < width && y < height && z < depth;
	}

	public String get(int x, int y, int z) {
		return inside(x, y, z) ? palette.get(cells[index(x, y, z)]) : Blocks.AIR;
	}

	public String get(Pos p) {
		return get(p.x(), p.y(), p.z());
	}

	public boolean isAir(Pos p) {
		String state = get(p);
		return state.equals(Blocks.AIR) || state.equals(Blocks.GLOW);
	}

	public void set(int x, int y, int z, String state) {
		if (!inside(x, y, z)) {
			throw new IllegalArgumentException("Outside the prison plan: " + x + "," + y + "," + z);
		}
		cells[index(x, y, z)] = idOf(state);
	}

	public void set(Pos p, String state) {
		set(p.x(), p.y(), p.z(), state);
	}

	public void fill(Box b, String state) {
		for (int y = b.y0(); y <= b.y1(); y++) {
			for (int z = b.z0(); z <= b.z1(); z++) {
				for (int x = b.x0(); x <= b.x1(); x++) {
					set(x, y, z, state);
				}
			}
		}
	}

	/** Distinct states used by this plan. The index of a state is its value in {@link #paletteIndex}. */
	public List<String> palette() {
		return List.copyOf(palette);
	}

	public int paletteIndex(int x, int y, int z) {
		return cells[index(x, y, z)];
	}

	private int index(int x, int y, int z) {
		return (y * depth + z) * width + x;
	}

	private short idOf(String state) {
		return ids.computeIfAbsent(state, s -> {
			palette.add(s);
			return (short) (palette.size() - 1);
		});
	}
}
