package com.mcprison.worldgen.plan;

/** Block states the planner places. Custom blocks are named here only, so a property change is a one-line edit. */
final class Blocks {
	static final String AIR = "minecraft:air";
	static final String WALL = "mcprison:prison_wall";
	static final String CRACKED = "mcprison:cracked_prison_wall";
	static final String FLOOR = "mcprison:prison_floor";
	static final String CONCRETE = "mcprison:reinforced_concrete";
	static final String BARS = "mcprison:cell_bars";
	static final String FENCE = "mcprison:chain_link_fence";
	static final String RAZOR = "mcprison:razor_wire";
	static final String TABLE = "mcprison:cafeteria_table";
	static final String ROOF = "minecraft:smooth_stone";
	static final String LAMP = "minecraft:sea_lantern";
	/** Invisible, and as good as air to everyone walking through it. */
	static final String GLOW = "minecraft:light[level=15]";
	static final String LANTERN = "minecraft:lantern[hanging=true]";

	private Blocks() {
	}

	static String facing(String id, Side side) {
		return id + "[facing=" + side + "]";
	}

	/** A grille standing upright, flush with the side of the wall that {@code front} points out of. */
	static String vent(Side front) {
		return "mcprison:vent_cover[facing=" + front.opposite() + ",half=bottom,open=true]";
	}

	static String locker(Side front, boolean upper) {
		return "mcprison:prison_locker[facing=" + front + ",half=" + (upper ? "upper" : "lower") + "]";
	}

	static String door(String id, Side facing, boolean upper, boolean rightHinge) {
		return id + "[facing=" + facing + ",half=" + (upper ? "upper" : "lower") + ",hinge="
				+ (rightHinge ? "right" : "left") + "]";
	}

	static String bed(Side headSide, boolean head) {
		return "mcprison:prison_bed[facing=" + headSide + ",part=" + (head ? "head" : "foot") + "]";
	}

	static String washer(Side front) {
		return facing("mcprison:washing_machine", front);
	}

	/** A stool or bench: the backrest is on {@code back}. */
	static String seat(Side back) {
		return facing("minecraft:spruce_stairs", back);
	}
}
