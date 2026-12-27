package com.mcprison.worldgen.plan;

import java.util.List;

/**
 * Everything known about one generated prison. All positions are relative to the plan's
 * north-west bottom corner, and every standing position is where the feet go.
 *
 * @param surfaceY    height of the ground surface block; people stand at {@code surfaceY + 1}
 * @param walls       outer edge of the perimeter wall; anyone outside its columns has escaped
 * @param playerCell  index into {@code cells} of the cell the player starts in
 */
public record PrisonPlan(long seed, BlockGrid blocks, int surfaceY, Box walls, List<Room> rooms, List<Cell> cells,
		int playerCell, List<Door> doors, List<Patrol> patrols, List<Pos> towerPosts, List<Container> containers,
		List<ToolSpot> toolSpots, List<EscapeRoute> escapeRoutes) {

	/** @param spots places where someone using the room stands, all reachable on foot */
	public record Room(int id, RoomKind kind, Box interior, List<Pos> spots) {
	}

	/** @param room id of the cell's own room; @param block id of the cell block it belongs to */
	public record Cell(int room, int block, Pos spawn, Pos bed, Pos door, boolean vented) {
	}

	/** @param pos lower half; @param cell index of the cell it closes, or -1 */
	public record Door(Pos pos, Type type, Side facing, int cell) {
		public enum Type { CELL, SECURITY }
	}

	/** @param staffRoute true when the round passes security doors */
	public record Patrol(String name, boolean staffRoute, List<Pos> points) {
	}

	public record Container(Pos pos, RoomKind room) {
	}

	public record ToolSpot(Tool tool, Pos container, RoomKind room) {
	}

	/** @param breach first block to open; @param exit standing position outside the wall */
	public record EscapeRoute(Kind kind, List<Tool> tools, Pos breach, Pos exit) {
		public enum Kind { TUNNEL, WEAK_WALL, FENCE, FRONT_GATE }
	}

	public List<Room> rooms(RoomKind kind) {
		return rooms.stream().filter(r -> r.kind() == kind).toList();
	}

	public boolean hasEscaped(int x, int z) {
		return !walls.containsColumn(x, z);
	}
}
