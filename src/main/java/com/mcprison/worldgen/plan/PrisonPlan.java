package com.mcprison.worldgen.plan;

import java.util.List;

/**
 * Everything known about one generated prison. All positions are relative to the plan's
 * north-west bottom corner, and every standing position is where the feet go.
 *
 * @param surfaceY    height of the ground surface block; people stand at {@code surfaceY + 1}
 * @param walls       outer edge of the perimeter wall; anyone outside its columns has escaped
 * @param cells       the first {@link #PLAYER_CELLS} have vents and are meant for players
 * @param containers  barrels, the only places a {@link ToolSpot} can be
 */
public record PrisonPlan(long seed, BlockGrid blocks, int surfaceY, Box walls, List<Room> rooms, List<Cell> cells,
		List<Door> doors, List<Patrol> patrols, List<Pos> towerPosts, List<Container> containers,
		List<ToolSpot> toolSpots, List<EscapeRoute> escapeRoutes) {
	public static final int PLAYER_CELLS = 2;

	/** @param spots places where someone using the room stands, all reachable on foot */
	public record Room(int id, RoomKind kind, Box interior, List<Pos> spots) {
	}

	/**
	 * @param room   id of the cell's own room
	 * @param bed    head half of the bed
	 * @param toDoor direction from the back of the cell to its door
	 */
	public record Cell(int room, Pos spawn, Pos bed, Pos door, Side toDoor, boolean vented) {
	}

	/** @param pos lower half */
	public record Door(Pos pos, Type type, Side facing) {
		public enum Type { CELL, SECURITY }
	}

	/** @param staffRoute true when the round passes security doors */
	public record Patrol(String name, boolean staffRoute, List<Pos> points) {
	}

	public record Container(Pos pos, RoomKind room) {
	}

	public record ToolSpot(Tool tool, Pos container, RoomKind room) {
	}

	/** @param exit standing position outside the wall */
	public record EscapeRoute(Kind kind, List<Tool> tools, Pos exit) {
		public enum Kind { TUNNEL, WEAK_WALL, FENCE, FRONT_GATE }
	}

	public List<Room> rooms(RoomKind kind) {
		return rooms.stream().filter(r -> r.kind() == kind).toList();
	}

	public boolean hasEscaped(int x, int z) {
		return !walls.containsColumn(x, z);
	}
}
