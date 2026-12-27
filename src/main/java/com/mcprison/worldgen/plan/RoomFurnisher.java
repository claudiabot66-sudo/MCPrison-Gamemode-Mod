package com.mcprison.worldgen.plan;

import static com.mcprison.worldgen.plan.PlanBuilder.CEILING;
import static com.mcprison.worldgen.plan.PlanBuilder.FEET;
import static com.mcprison.worldgen.plan.PlanBuilder.SURFACE;

import java.util.ArrayList;
import java.util.List;

/** Fills carved rooms with furniture and works out where people stand to use it. */
final class RoomFurnisher {
	private static final String LOCKER = "mcprison:prison_locker";
	private static final String BARREL = "minecraft:barrel[facing=up]";

	private final PlanBuilder plan;
	private Frame f;
	private RoomKind kind;
	private List<Pos> spots;

	RoomFurnisher(PlanBuilder plan) {
		this.plan = plan;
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
			case ROLL_CALL -> rollCall();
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
		plan.addRoom(kind, f.interior(FEET, CEILING - 1), spots);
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
		plan.container(f.at(u, FEET, v), kind, Blocks.facing(LOCKER, front));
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
		lockersAlongBack(1, 3);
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

	/** Marked standing places in rows, facing a raised stage at the back. */
	private void rollCall() {
		for (int u = 1; u <= lastU() - 1; u += 2) {
			for (int v = 2; v <= lastV() - 4; v += 2) {
				floor(u, v, "minecraft:yellow_concrete");
				spot(u, v);
			}
		}
		for (int u = 2; u <= lastU() - 2; u++) {
			put(u, lastV(), "minecraft:polished_andesite");
			put(u, lastV() - 1, "minecraft:polished_andesite");
		}
		putAbove(f.middle(), lastV() - 1, Blocks.facing("minecraft:lectern", f.toDoor()));
		alarmOverDoor();
		plan.furnish(f.at(f.middle(), CEILING - 1, lastV()), Blocks.facing("mcprison:alarm", f.toDoor()));
	}

	private void guardRoom() {
		lockersAlongBack(0, f.width());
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

	private void yard() {
		int middle = f.middle();
		for (int u = 0; u < f.width(); u++) {
			for (int v = 0; v < f.depth(); v++) {
				boolean track = u < 3 || v < 3 || u > lastU() - 3 || v > lastV() - 3;
				floor(u, v, track ? "minecraft:smooth_red_sandstone" : "minecraft:coarse_dirt");
			}
		}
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
		// Flush floodlights around the court cover the ground the lamp posts do not reach.
		for (int u : new int[] {middle - 6, middle + 6}) {
			for (int v : new int[] {5, f.depth() / 2, lastV() - 5}) {
				floor(u, v, Blocks.LAMP);
			}
		}
		for (int v = 4; v <= 7; v++) {
			put(3, v, Blocks.seat(left()));
			spot(4, v);
			put(lastU() - 3, v, "minecraft:smooth_stone_slab[type=bottom]");
			spot(lastU() - 4, v);
		}
		put(lastU() - 3, 9, "minecraft:iron_block");
		put(lastU() - 3, 11, "minecraft:iron_block");
		spot(2, 2);
		spot(lastU() - 2, 2);
		spot(2, lastV() - 2);
		spot(lastU() - 2, lastV() - 2);
	}

	private void basketballCourt(int middle) {
		int near = 5;
		int far = lastV() - 4;
		for (int u = middle - 4; u <= middle + 4; u++) {
			for (int v = near; v <= far; v++) {
				boolean line = Math.abs(u - middle) == 4 || v == near || v == far || v == (near + far) / 2;
				floor(u, v, line ? "minecraft:white_concrete" : "minecraft:gray_concrete");
			}
		}
		for (int v : new int[] {near, far}) {
			for (int y = FEET; y < FEET + 3; y++) {
				plan.furnish(f.at(middle, y, v), "minecraft:stone_brick_wall");
			}
			plan.furnish(f.at(middle, FEET + 3, v), "minecraft:white_concrete");
			plan.furnish(f.at(middle, FEET + 3, v == near ? v + 1 : v - 1), "minecraft:hopper[facing=down]");
		}
		spot(middle - 2, near + 3);
		spot(middle + 2, near + 3);
		spot(middle - 2, far - 3);
		spot(middle + 2, far - 3);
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
