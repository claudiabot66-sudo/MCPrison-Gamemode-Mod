package com.mcprison.worldgen.plan;

import java.util.BitSet;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Floods the places someone two blocks tall can reach on foot, given the tools and doors they can use. */
final class PlanWalker {
	private static final int MOB_DROP = 3;
	private static final int PLAYER_DROP = 20;

	private final BlockGrid grid;
	private final Set<Tool> tools;
	private final boolean cellDoorsOpen;
	private final boolean climbs;
	private final int maxDrop;
	private final boolean[] passable;
	private final boolean[] climbable;
	private final BitSet seen;
	private final int[] queue;
	private int queued;

	/** The standing positions a walk covered. */
	record Reach(BlockGrid grid, BitSet seen) {
		boolean contains(Pos p) {
			return grid.inside(p.x(), p.y(), p.z()) && seen.get(index(grid, p.x(), p.y(), p.z()));
		}

		Stream<Pos> stream() {
			return seen.stream().mapToObj(i -> position(grid, i));
		}
	}

	private PlanWalker(BlockGrid grid, Set<Tool> tools, boolean cellDoorsOpen, boolean player) {
		this.grid = grid;
		this.tools = tools;
		this.cellDoorsOpen = cellDoorsOpen;
		this.climbs = player;
		this.maxDrop = player ? PLAYER_DROP : MOB_DROP;
		List<String> palette = grid.palette();
		this.passable = new boolean[palette.size()];
		this.climbable = new boolean[palette.size()];
		for (int i = 0; i < passable.length; i++) {
			String id = id(palette.get(i));
			passable[i] = isPassable(id);
			climbable[i] = climbs && (id.equals("ladder") || id.equals("spruce_trapdoor") || id.equals("water"));
		}
		int size = grid.width * grid.height * grid.depth;
		this.seen = new BitSet(size);
		this.queue = new int[size];
	}

	static Reach player(PrisonPlan plan, boolean cellDoorsOpen, Set<Tool> tools) {
		return new PlanWalker(plan.blocks(), tools, cellDoorsOpen, true)
				.flood(plan.cells().get(0).spawn());
	}

	static Reach prisonerMob(PrisonPlan plan, Pos from) {
		return new PlanWalker(plan.blocks(), EnumSet.noneOf(Tool.class), true, false).flood(from);
	}

	static Reach guardMob(PrisonPlan plan, Pos from) {
		return new PlanWalker(plan.blocks(), EnumSet.of(Tool.GUARD_KEYCARD), true, false).flood(from);
	}

	static String id(String state) {
		int bracket = state.indexOf('[');
		String full = bracket < 0 ? state : state.substring(0, bracket);
		return full.substring(full.indexOf(':') + 1);
	}

	private static int index(BlockGrid grid, int x, int y, int z) {
		return (y * grid.depth + z) * grid.width + x;
	}

	private static Pos position(BlockGrid grid, int index) {
		int layer = grid.width * grid.depth;
		return new Pos(index % grid.width, index / layer, index % layer / grid.width);
	}

	private boolean isPassable(String id) {
		return switch (id) {
			case "air", "ladder", "water", "alarm" -> true;
			case "spruce_trapdoor" -> climbs;
			case "cell_door" -> cellDoorsOpen;
			case "security_door" -> tools.contains(Tool.GUARD_KEYCARD);
			case "vent_cover" -> tools.contains(Tool.SCREWDRIVER);
			case "cracked_prison_wall" -> tools.contains(Tool.SPOON);
			case "prison_wall" -> tools.contains(Tool.MAKESHIFT_PICKAXE);
			case "chain_link_fence", "razor_wire" -> tools.contains(Tool.WIRE_CUTTERS);
			case "cell_bars" -> tools.contains(Tool.FILE);
			default -> false;
		};
	}

	private boolean passable(int x, int y, int z) {
		return grid.inside(x, y, z) && passable[grid.paletteIndex(x, y, z)];
	}

	private boolean climbable(int x, int y, int z) {
		return grid.inside(x, y, z) && climbable[grid.paletteIndex(x, y, z)];
	}

	private boolean fits(int x, int y, int z) {
		return passable(x, y, z) && passable(x, y + 1, z);
	}

	private boolean supported(int x, int y, int z) {
		// A trapdoor is open to climb through and closed to stand on.
		return !passable(x, y - 1, z) || climbable(x, y - 1, z) || climbable(x, y, z);
	}

	private Reach flood(Pos from) {
		if (fits(from.x(), from.y(), from.z())) {
			visit(from.x(), from.y(), from.z());
		}
		for (int next = 0; next < queued; next++) {
			Pos p = position(grid, queue[next]);
			int feet = p.y();
			for (Side side : Side.values()) {
				int x = p.x() + side.dx;
				int z = p.z() + side.dz;
				if (passable(p.x(), feet + 2, p.z()) && fits(x, feet + 1, z) && supported(x, feet + 1, z)) {
					visit(x, feet + 1, z);
				}
				if (!fits(x, feet, z)) {
					continue;
				}
				int y = feet;
				while (y > 1 && feet - y <= maxDrop && !supported(x, y, z)) {
					y--;
				}
				if (feet - y <= maxDrop && supported(x, y, z)) {
					visit(x, y, z);
				}
			}
			if (climbable(p.x(), feet, p.z()) && fits(p.x(), feet + 1, p.z())) {
				visit(p.x(), feet + 1, p.z());
			}
			if (climbable(p.x(), feet - 1, p.z())) {
				visit(p.x(), feet - 1, p.z());
			}
		}
		return new Reach(grid, seen);
	}

	private void visit(int x, int y, int z) {
		int index = index(grid, x, y, z);
		if (!seen.get(index)) {
			seen.set(index);
			queue[queued++] = index;
		}
	}
}
