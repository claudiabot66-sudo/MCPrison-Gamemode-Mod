package com.mcprison.worldgen.plan;

import static com.mcprison.worldgen.plan.PlanBuilder.CEILING;
import static com.mcprison.worldgen.plan.PlanBuilder.FEET;
import static com.mcprison.worldgen.plan.PlanBuilder.UPPER_CEILING;
import static com.mcprison.worldgen.plan.PlanBuilder.UPPER_FEET;

import java.util.ArrayList;
import java.util.List;

import com.mcprison.worldgen.plan.PrisonPlan.Cell;
import com.mcprison.worldgen.plan.PrisonPlan.Door;
import com.mcprison.worldgen.plan.PrisonPlan.Patrol;

/**
 * A hall with cells down both sides, one or two tiers high. The player's block also has a narrow service
 * chase behind one row of cells, which the cell vents open into.
 */
final class CellBlockBuilder {
	private static final int CELL_WIDTH = 3;
	private static final int CELL_DEPTH = 4;
	private static final int CATWALK = 3;
	/** Rows at the far end of a two-tier hall taken by the stairs and the bridge above them. */
	private static final int STAIR_ROWS = 7;

	private final PlanBuilder plan;
	private final Frame frame;
	private final int tiers;
	private final boolean chase;
	private final int hallStart;
	private final int hallEnd;

	CellBlockBuilder(PlanBuilder plan, Frame frame, int tiers, boolean chase) {
		this.plan = plan;
		this.frame = frame;
		this.tiers = tiers;
		this.chase = chase;
		this.hallStart = (chase ? 2 : 0) + CELL_DEPTH + 1;
		this.hallEnd = hallStart + hallWidth(tiers) - 1;
	}

	private static int hallWidth(int tiers) {
		return tiers == 2 ? 2 * CATWALK + 3 : 7;
	}

	static int width(int tiers, boolean chase) {
		return (chase ? 2 : 0) + 2 * (CELL_DEPTH + 1) + hallWidth(tiers);
	}

	static int depth(int cellsPerRow) {
		return cellsPerRow * (CELL_WIDTH + 1) - 1;
	}

	static int ceiling(int tiers) {
		return tiers == 2 ? UPPER_CEILING : CEILING;
	}

	int doorwayMiddle() {
		return (hallStart + hallEnd) / 2;
	}

	void build(List<Cell> cells, List<Patrol> patrols) {
		int last = frame.depth() - 1;
		plan.carve(frame.box(hallStart, FEET, 0, hallEnd, ceiling(tiers) - 1, last));
		for (int u = hallStart + 1; u < hallEnd; u += 2) {
			for (int v = 2; v < last; v += 5) {
				plan.grid.set(frame.at(u, ceiling(tiers), v), Blocks.LAMP);
			}
		}
		if (tiers == 2) {
			buildUpperTier();
		}
		if (chase) {
			buildChase();
		}
		furnishHall();

		List<Pos> spots = new ArrayList<>(loop(FEET));
		if (tiers == 2) {
			spots.addAll(loop(UPPER_FEET));
		}
		int block = plan.addRoom(RoomKind.CELL_BLOCK,
				frame.box(hallStart, FEET, 0, hallEnd, ceiling(tiers) - 1, last), spots);
		patrols.add(new Patrol("cell_block_" + block, false, loop(FEET)));
		if (tiers == 2) {
			patrols.add(new Patrol("cell_block_" + block + "_upper", false, loop(UPPER_FEET)));
		}
		for (int tier = 0; tier < tiers; tier++) {
			int feet = tier == 0 ? FEET : UPPER_FEET;
			for (int v = 0; v < frame.depth(); v += CELL_WIDTH + 1) {
				Pos left = frame.at(hallStart - 2, feet, v);
				Pos right = frame.at(hallEnd + 2, feet, v);
				buildCell(cells, feet, chase && tier == 0,
						new Frame(left.x(), left.z(), frame.vSide(), frame.uSide().opposite(), CELL_WIDTH, CELL_DEPTH));
				buildCell(cells, feet, false,
						new Frame(right.x(), right.z(), frame.vSide(), frame.uSide(), CELL_WIDTH, CELL_DEPTH));
			}
		}
	}

	private List<Pos> loop(int feet) {
		int last = frame.depth() - 2;
		return List.of(frame.at(hallStart + 1, feet, 1), frame.at(hallStart + 1, feet, last),
				frame.at(hallEnd - 1, feet, last), frame.at(hallEnd - 1, feet, 1));
	}

	private void buildUpperTier() {
		int last = frame.depth() - 1;
		int gapStart = hallStart + CATWALK;
		int gapEnd = hallEnd - CATWALK;
		int stairs = frame.depth() - STAIR_ROWS;
		plan.grid.fill(frame.box(hallStart, CEILING, 0, gapStart - 1, CEILING, last), Blocks.FLOOR);
		plan.grid.fill(frame.box(gapEnd + 1, CEILING, 0, hallEnd, CEILING, last), Blocks.FLOOR);
		plan.grid.fill(frame.box(gapStart, CEILING, last - 1, gapEnd, CEILING, last), Blocks.FLOOR);
		plan.grid.fill(frame.box(gapStart - 1, UPPER_FEET, 0, gapStart - 1, UPPER_FEET, last - 2), "minecraft:iron_bars");
		plan.grid.fill(frame.box(gapEnd + 1, UPPER_FEET, 0, gapEnd + 1, UPPER_FEET, last - 2), "minecraft:iron_bars");
		for (int step = 0; step < CEILING - PlanBuilder.SURFACE; step++) {
			int v = stairs + step;
			if (step > 0) {
				plan.grid.fill(frame.box(gapStart, FEET, v, gapEnd, FEET + step - 1, v), "minecraft:stone_bricks");
			}
			plan.grid.fill(frame.box(gapStart, FEET + step, v, gapEnd, FEET + step, v),
					Blocks.facing("minecraft:stone_brick_stairs", frame.vSide()));
		}
		for (int v = 2; v <= last; v += 4) {
			plan.grid.set(frame.at(hallStart + 1, CEILING - 1, v), Blocks.LANTERN);
			plan.grid.set(frame.at(hallEnd - 1, CEILING - 1, v), Blocks.LANTERN);
		}
	}

	private void buildChase() {
		int last = frame.depth() - 1;
		plan.carve(frame.box(0, FEET, 0, 0, CEILING - 1, last));
		plan.grid.fill(frame.box(0, CEILING - 1, 0, 0, CEILING - 1, last),
				"minecraft:chain[axis=" + frame.vSide().axis() + "]");
		plan.addRoom(RoomKind.VENT, frame.box(0, FEET, 0, 0, CEILING - 1, last), List.of(frame.at(0, FEET, 1)));
		for (int v = 2; v <= last; v += 7) {
			plan.grid.set(frame.at(0, CEILING - 1, v), Blocks.LANTERN);
		}
	}

	private void furnishHall() {
		int middle = doorwayMiddle();
		int end = tiers == 2 ? frame.depth() - STAIR_ROWS - 2 : frame.depth() - 4;
		for (int v = 4; v <= end; v += 4) {
			plan.furnish(frame.at(middle, FEET, v), Blocks.TABLE);
			plan.furnish(frame.at(middle - 1, FEET, v), Blocks.seat(frame.uSide().opposite()));
			plan.furnish(frame.at(middle + 1, FEET, v), Blocks.seat(frame.uSide()));
		}
		plan.furnish(frame.at(middle, CEILING - 1, 0), Blocks.facing("mcprison:alarm", frame.vSide()));
	}

	private void buildCell(List<Cell> cells, int feet, boolean vented, Frame cell) {
		plan.carve(cell.interior(feet, feet + 3));
		plan.grid.fill(cell.box(0, feet, -1, CELL_WIDTH - 1, feet + 3, -1), Blocks.BARS);
		Pos door = cell.at(1, feet, -1);
		plan.door(door, Door.Type.CELL, cell.vSide(), false);

		int back = CELL_DEPTH - 1;
		int bedSide = plan.chance(50) ? 0 : CELL_WIDTH - 1;
		int washSide = CELL_WIDTH - 1 - bedSide;
		Side fromWashWall = washSide == 0 ? cell.uSide() : cell.uSide().opposite();
		plan.furnish(cell.at(bedSide, feet, back - 1), Blocks.bed(cell.vSide(), false));
		plan.furnish(cell.at(bedSide, feet, back), Blocks.bed(cell.vSide(), true));
		plan.furnish(cell.at(washSide, feet, back), Blocks.facing("mcprison:prison_toilet", cell.toDoor()));
		plan.furnish(cell.at(washSide, feet, back - 2), Blocks.facing("mcprison:prison_sink", fromWashWall));
		plan.furnish(cell.at(1, feet + 3, 1), Blocks.LANTERN);
		if (vented) {
			plan.grid.set(cell.at(1, feet, CELL_DEPTH), Blocks.vent(cell.toDoor()));
			plan.grid.set(cell.at(1, feet + 1, CELL_DEPTH), Blocks.vent(cell.toDoor()));
		}
		Pos spawn = cell.at(1, feet, 1);
		int room = plan.addRoom(RoomKind.CELL, cell.interior(feet, feet + 3), List.of(spawn));
		cells.add(new Cell(room, spawn, cell.at(bedSide, feet, back), door, cell.toDoor(), vented));
	}

	/** Barred slits in outer cell walls. One block high, so nobody fits through. */
	void addWindows() {
		for (int tier = 0; tier < tiers; tier++) {
			int y = (tier == 0 ? FEET : UPPER_FEET) + 2;
			for (int v = 1; v < frame.depth(); v += CELL_WIDTH + 1) {
				window(frame.at(frame.width(), y, v), frame.uSide());
				if (!chase) {
					window(frame.at(-1, y, v), frame.uSide().opposite());
				}
			}
		}
	}

	private void window(Pos p, Side outwards) {
		Pos outside = p.step(outwards, 1);
		if (plan.roof[outside.x()][outside.z()] < p.y() - 1 && plan.grid.isAir(outside)) {
			plan.grid.set(p, Blocks.BARS);
		}
	}
}
