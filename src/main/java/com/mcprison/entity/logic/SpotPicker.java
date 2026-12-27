package com.mcprison.entity.logic;

/** Spreads mobs over the standing places of a room so that they do not pile up on one block. */
public final class SpotPicker {
	private SpotPicker() {
	}

	/**
	 * Picks a spot for one mob. Mobs with different indices get different spots as long as there are
	 * enough of them, and each mob's spot changes from one period to the next.
	 *
	 * @return an index in {@code [0, spots)}, or -1 when there are no spots
	 */
	public static int pick(int mobIndex, int periodId, int spots) {
		if (spots <= 0) {
			return -1;
		}
		return Math.floorMod(mobIndex + periodId * 7, spots);
	}
}
