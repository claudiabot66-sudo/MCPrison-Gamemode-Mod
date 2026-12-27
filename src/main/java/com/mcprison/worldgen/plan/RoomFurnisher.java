package com.mcprison.worldgen.plan;

import static com.mcprison.worldgen.plan.PlanBuilder.CEILING;
import static com.mcprison.worldgen.plan.PlanBuilder.FEET;
import static com.mcprison.worldgen.plan.PlanBuilder.SURFACE;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Fills carved rooms with furniture and works out where people stand to use it. */
final class RoomFurnisher {
	private static final String BARREL = "minecraft:barrel[facing=up]";

	/** First row of the basketball court in the yard. */
	private static final int COURT_START = 14;

	/** Rooms the schedule sends every prisoner to at once. */
	private static final Set<RoomKind> FOR_EVERYONE =
			EnumSet.of(RoomKind.YARD, RoomKind.CAFETERIA, RoomKind.WORKSHOP, RoomKind.SHOWERS);

	private final PlanBuilder plan;
	private final int prisoners;
	private Frame f;
	private RoomKind kind;
	private List<Pos> spots;

	RoomFurnisher(PlanBuilder plan, int prisoners) {
		this.plan = plan;
		this.prisoners = prisoners;
	}

	void furnish(RoomKind kind, Frame frame) {
		this.kind = kind;
		this.f = frame;
		this.spots = new ArrayList<>();
		switch (kind) {
			case CAFETERIA -> cafeteria();
			case KITCHEN -> kitchen();
			case SHOWERS -> showers();
			case WORKSHOP -> workshop();
			case LAUNDRY -> laundry();
			case LIBRARY -> library();
			case INFIRMARY -> infirmary();
			case GUARD_ROOM -> guardRoom();
			case WARDEN_OFFICE -> wardenOffice();
			case RECEPTION -> reception();
			case YARD -> yard();
			default -> throw new IllegalArgumentException("No furniture for " + kind);
		}
		if (kind != RoomKind.YARD) {
			plan.ceilingLamps(f, CEILING);
		}
		spots.removeIf(p -> !plan.grid.isAir(p) || !plan.grid.isAir(p.up(1)));
		if (FOR_EVERYONE.contains(kind)) {
			addStandingRoom();
		}
		plan.addRoom(kind, f.interior(FEET, CEILING - 1), spots);
	}

	/** Tops the list up with open floor, every other tile first, until everyone has a place of their own. */
	private void addStandingRoom() {
		for (int parity = 0; parity < 2; parity++) {
			for (int v = 1; v < f.depth(); v++) {
				for (int u = 0; u < f.width() && spots.size() < prisoners; u++) {
					Pos p = f.at(u, FEET, v);
					if ((u + v) % 2 == parity && plan.isFree(p) && plan.isFree(p.up(1)) && !spots.contains(p)) {
						spots.add(p);
					}
				}
			}
		}
	}

	private boolean put(int u, int v, String state) {
		return plan.furnish(f.at(u, FEET, v), state);
	}

	private void putAbove(int u, int v, String state) {
		if (!plan.grid.isAir(f.at(u, FEET, v))) {
			plan.furnish(f.at(u, FEET + 1, v), state);
		}
	}

	private void locker(int u, int v, Side front) {
		Pos lower = f.at(u, FEET, v);
		if (plan.isFree(lower) && plan.isFree(lower.up(1))) {
			plan.furnish(lower, Blocks.locker(front, false));
			plan.furnish(lower.up(1), Blocks.locker(front, true));
		}
	}

	private void barrel(int u, int v) {
		plan.container(f.at(u, FEET, v), kind, BARREL);
	}

	private void spot(int u, int v) {
		spots.add(f.at(u, FEET, v));
	}

	private void floor(int u, int v, String state) {
		plan.grid.set(f.at(u, SURFACE, v), state);
	}

	private Side right() {
		return f.uSide();
	}

	private Side left() {
		return f.uSide().opposite();
	}

	private int lastU() {
		return f.width() - 1;
	}

	private int lastV() {
		return f.depth() - 1;
	}

	/** Long tables with stools on alternating places, and aisles between them. */
	private void cafeteria() {
		int groups = f.width() / 5;
		int start = (f.width() - (groups * 5 - 2)) / 2;
		for (int g = 0; g < groups; g++) {
			int table = start + g * 5 + 1;
			for (int v = 2; v <= lastV() - 2; v++) {
				put(table, v, Blocks.TABLE);
				if (v % 2 == 0) {
					put(table - 1, v, Blocks.seat(left()));
					put(table + 1, v, Blocks.seat(right()));
				} else {
					spot(table - 1, v);
					spot(table + 1, v);
				}
			}
		}
		alarmOverDoor();
	}

	private void kitchen() {
		String[] line = {Blocks.facing("minecraft:smoker", f.toDoor()) , Blocks.facing("minecraft:furnace", f.toDoor()),
				"minecraft:cauldron", "minecraft:smooth_stone", Blocks.facing("minecraft:smoker", f.toDoor())};
		barrel(0, lastV());
		barrel(lastU(), lastV());
		for (int u = 1; u < lastU(); u++) {
			put(u, lastV(), line[(u - 1) % line.length]);
			spot(u, lastV() - 1);
		}
		int island = f.depth() / 2;
		for (int u = 2; u <= lastU() - 2; u++) {
			put(u, island, "minecraft:smooth_stone");
		}
		barrel(lastU(), 0);
	}

	private void showers() {
		for (int v = 1; v <= lastV(); v++) {
			for (int side = 0; side < 2; side++) {
				int u = side == 0 ? 0 : lastU();
				if (v % 2 == 0) {
					if (put(u, v, "minecraft:white_concrete")) {
						putAbove(u, v, "minecraft:white_concrete");
					}
				} else {
					plan.furnish(f.at(u, CEILING - 1, v), "minecraft:lightning_rod[facing=down]");
					spot(u, v);
				}
			}
		}
		for (int u = 0; u < f.width(); u++) {
			for (int v = 0; v < f.depth(); v++) {
				if ((u + v) % 2 == 0) {
					floor(u, v, "minecraft:polished_andesite");
				}
			}
		}
		locker(0, 0, f.vSide());
		locker(lastU(), 0, f.vSide());
	}

	private void workshop() {
		String[] bench = {"minecraft:crafting_table", "minecraft:smithing_table",
				Blocks.facing("minecraft:stonecutter", f.toDoor()), "minecraft:crafting_table",
				"minecraft:grindstone[face=floor,facing=" + f.toDoor() + "]", "minecraft:fletching_table",
				Blocks.facing("minecraft:anvil", right())};
		int shift = plan.random.nextInt(bench.length);
		int middle = f.middle();
		for (int v = 3; v <= lastV() - 2; v += 3) {
			for (int u = 1; u < lastU(); u++) {
				if (Math.abs(u - middle) > 1) {
					put(u, v, bench[(shift + u + v) % bench.length]);
					spot(u, v - 1);
				}
			}
		}
		lockersAlongBack(1, 4);
		barrel(lastU(), lastV());
		barrel(lastU() - 1, lastV());
		barrel(0, 0);
	}

	private void laundry() {
		for (int v = 1; v < lastV(); v++) {
			String washer = Blocks.facing("minecraft:dropper", left());
			if (v % 3 != 0) {
				put(lastU(), v, washer);
				putAbove(lastU(), v, washer);
				spot(lastU() - 1, v);
			}
		}
		barrel(0, lastV());
		put(1, lastV(), "minecraft:white_wool");
		put(2, lastV(), "minecraft:light_gray_wool");
		putAbove(1, lastV(), "minecraft:orange_wool");
		barrel(lastU(), lastV());
		locker(0, 0, f.vSide());
		locker(1, 0, f.vSide());
		put(2, 3, "minecraft:orange_wool");
		spot(1, 2);
	}

	private void library() {
		for (int v = 2; v <= lastV() - 2; v += 3) {
			for (int u = 0; u <= lastU(); u++) {
				if (Math.abs(u - f.middle()) > 1) {
					if (put(u, v, "minecraft:bookshelf")) {
						putAbove(u, v, "minecraft:bookshelf");
					}
					spot(u, v + 1);
				}
			}
		}
		put(f.middle(), lastV(), Blocks.facing("minecraft:lectern", f.toDoor()));
		barrel(0, lastV());
		locker(lastU(), lastV(), f.toDoor());
	}

	private void infirmary() {
		for (int v = 1; v <= lastV() - 1; v += 2) {
			if (plan.isFree(f.at(0, FEET, v)) && plan.isFree(f.at(1, FEET, v))) {
				put(1, v, Blocks.bed(left(), false));
				put(0, v, Blocks.bed(left(), true));
				spot(2, v);
			}
		}
		put(lastU(), 1, "minecraft:cauldron");
		put(lastU(), 2, "minecraft:smooth_quartz");
		putAbove(lastU(), 2, "minecraft:brewing_stand");
		put(lastU(), 3, "minecraft:smooth_quartz");
		locker(lastU(), lastV(), f.toDoor());
		barrel(lastU() - 1, lastV());
	}

	private void guardRoom() {
		lockersAlongBack(0, 3);
		barrel(lastU(), lastV());
		int row = f.depth() / 2;
		for (int u = f.middle() - 1; u <= f.middle() + 1; u++) {
			put(u, row, "minecraft:dark_oak_planks");
			put(u, row + 1, Blocks.seat(f.vSide()));
			spot(u, row - 1);
		}
		alarmOverDoor();
		put(lastU(), 0, Blocks.facing("minecraft:furnace", f.vSide()));
		spot(1, 1);
	}

	private void wardenOffice() {
		for (int u = 0; u <= lastU(); u++) {
			if (put(u, lastV(), "minecraft:bookshelf")) {
				putAbove(u, lastV(), "minecraft:bookshelf");
			}
		}
		for (int u = f.middle() - 1; u <= f.middle() + 1; u++) {
			put(u, lastV() - 3, "minecraft:dark_oak_planks");
		}
		put(f.middle(), lastV() - 2, Blocks.seat(f.vSide()));
		locker(0, 0, f.vSide());
		spot(1, lastV() - 2);
		spot(1, 1);
	}

	private void reception() {
		for (int v = 1; v <= 4; v++) {
			put(1, v, "minecraft:dark_oak_planks");
		}
		spot(0, 2);
		for (int v = 1; v <= lastV() - 1; v++) {
			put(lastU(), v, Blocks.seat(right()));
		}
		spot(f.middle(), 3);
	}

	/** Roll call rows nearest the building, a basketball court behind them, and a running track around both. */
	private void yard() {
		int middle = f.middle();
		for (int u = 0; u < f.width(); u++) {
			for (int v = 0; v < f.depth(); v++) {
				boolean track = u < 3 || v < 3 || u > lastU() - 3 || v > lastV() - 3;
				floor(u, v, track ? "minecraft:smooth_red_sandstone" : "minecraft:coarse_dirt");
			}
		}
		rollCallRows();
		basketballCourt(middle);
		for (int u : new int[] {1, middle, lastU() - 1}) {
			for (int v : new int[] {1, f.depth() / 2, lastV() - 1}) {
				if (u != middle || v == lastV() - 1) {
					lampPost(u, v);
				}
			}
		}
		for (int side : new int[] {-1, 1}) {
			plan.grid.set(f.at(middle + side * 4, CEILING - 1, -1), Blocks.LAMP);
		}
		// Flush floodlights cover the ground the lamp posts do not reach.
		for (int u : new int[] {middle - 6, middle + 6}) {
			for (int v : new int[] {7, COURT_START + 1, lastV() - 5}) {
				floor(u, v, Blocks.LAMP);
			}
		}
		for (int v = COURT_START + 2; v <= COURT_START + 5; v++) {
			put(3, v, Blocks.seat(left()));
			put(lastU() - 3, v, "minecraft:smooth_stone_slab[type=bottom]");
		}
		put(lastU() - 3, COURT_START, "minecraft:iron_block");
	}

	private void rollCallRows() {
		for (int v = 3; v < COURT_START - 1; v++) {
			for (int u = 4; u <= lastU() - 4; u++) {
				boolean marked = v % 2 == 0 && u % 2 == 0;
				floor(u, v, marked ? "minecraft:yellow_concrete" : "minecraft:light_gray_concrete");
				if (marked) {
					spot(u, v);
				}
			}
		}
	}

	private void basketballCourt(int middle) {
		int far = lastV() - 4;
		for (int u = middle - 4; u <= middle + 4; u++) {
			for (int v = COURT_START; v <= far; v++) {
				boolean line = Math.abs(u - middle) == 4 || v == COURT_START || v == far || v == (COURT_START + far) / 2;
				floor(u, v, line ? "minecraft:white_concrete" : "minecraft:gray_concrete");
			}
		}
		for (int v : new int[] {COURT_START, far}) {
			for (int y = FEET; y < FEET + 3; y++) {
				plan.furnish(f.at(middle, y, v), "minecraft:stone_brick_wall");
			}
			plan.furnish(f.at(middle, FEET + 3, v), "minecraft:white_concrete");
			plan.furnish(f.at(middle, FEET + 3, v == far ? v - 1 : v + 1), "minecraft:hopper[facing=down]");
		}
	}

	private void lampPost(int u, int v) {
		for (int y = FEET; y < FEET + 4; y++) {
			plan.furnish(f.at(u, y, v), "minecraft:cobblestone_wall");
		}
		plan.furnish(f.at(u, FEET + 4, v), Blocks.LAMP);
	}

	private void lockersAlongBack(int from, int count) {
		for (int u = from; u < from + count && u <= lastU(); u++) {
			locker(u, lastV(), f.toDoor());
		}
	}

	private void alarmOverDoor() {
		plan.furnish(f.at(f.middle(), CEILING - 1, 0), Blocks.facing("mcprison:alarm", f.vSide()));
	}
}
