package com.mcprison.worldgen.plan;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.mcprison.worldgen.plan.PrisonPlan.Container;
import com.mcprison.worldgen.plan.PrisonPlan.Door;
import com.mcprison.worldgen.plan.PrisonPlan.Room;

/** The half-finished prison: its blocks plus the lists that end up in the {@link PrisonPlan}. */
final class PlanBuilder {
	/** Height of the ground surface block. */
	static final int SURFACE = 8;
	/** Height of the feet of someone standing on the ground. */
	static final int FEET = SURFACE + 1;
	/** Ceiling block of an ordinary room, and the floor of an upper tier of cells. */
	static final int CEILING = SURFACE + 5;
	static final int UPPER_FEET = CEILING + 1;
	static final int UPPER_CEILING = CEILING + 5;

	/** Rooms people spend the day in. The vents stay gloomy. */
	private static final Set<RoomKind> BRIGHT = EnumSet.complementOf(
			EnumSet.of(RoomKind.VENT, RoomKind.YARD, RoomKind.TOWER, RoomKind.GROUNDS));

	final Random random;
	final BlockGrid grid;
	/** Roof height of the building over each column, 0 outdoors. */
	final int[][] roof;
	final List<Room> rooms = new ArrayList<>();
	final List<Door> doors = new ArrayList<>();
	final List<Container> containers = new ArrayList<>();
	private final Set<Pos> keptClear = new HashSet<>();

	PlanBuilder(Random random, int width, int height, int depth) {
		this.random = random;
		this.grid = new BlockGrid(width, height, depth);
		this.roof = new int[width][depth];
	}

	/** A solid block of building that rooms are then carved out of. */
	void mass(Box columns, int ceiling) {
		grid.fill(new Box(columns.x0(), SURFACE, columns.z0(), columns.x1(), SURFACE, columns.z1()), Blocks.FLOOR);
		grid.fill(new Box(columns.x0(), FEET, columns.z0(), columns.x1(), ceiling, columns.z1()), Blocks.WALL);
		for (int x = columns.x0(); x <= columns.x1(); x++) {
			for (int z = columns.z0(); z <= columns.z1(); z++) {
				if (roof[x][z] <= ceiling) {
					grid.set(x, ceiling + 1, z, Blocks.ROOF);
					roof[x][z] = ceiling + 1;
				}
			}
		}
	}

	void carve(Box box) {
		grid.fill(box, Blocks.AIR);
	}

	int addRoom(RoomKind kind, Box interior, List<Pos> spots) {
		int id = rooms.size();
		rooms.add(new Room(id, kind, interior, List.copyOf(spots)));
		return id;
	}

	void keepClear(Pos feet) {
		keptClear.add(feet);
		keptClear.add(feet.up(1));
	}

	boolean isFree(Pos p) {
		return grid.isAir(p) && !keptClear.contains(p);
	}

	/** Places a furnishing unless something is there already or the space has to stay walkable. */
	boolean furnish(Pos p, String state) {
		if (!isFree(p)) {
			return false;
		}
		grid.set(p, state);
		return true;
	}

	void container(Pos p, RoomKind room, String state) {
		if (furnish(p, state)) {
			containers.add(new Container(p, room));
		}
	}

	void door(Pos lower, Door.Type type, Side facing, boolean rightHinge) {
		String id = type == Door.Type.CELL ? "mcprison:cell_door" : "mcprison:security_door";
		grid.set(lower, Blocks.door(id, facing, false, rightHinge));
		grid.set(lower.up(1), Blocks.door(id, facing, true, rightHinge));
		doors.add(new Door(lower, type, facing));
		keepClear(lower.step(facing, 1));
		keepClear(lower.step(facing.opposite(), 1));
	}

	/** Lamps set flush into the ceiling, evenly spread over the room. */
	void ceilingLamps(Frame f, int ceiling) {
		int across = Math.max(1, Math.round(f.width() / 5f));
		int along = Math.max(1, Math.round(f.depth() / 5f));
		for (int i = 0; i < across; i++) {
			for (int j = 0; j < along; j++) {
				grid.set(f.at(f.width() * (2 * i + 1) / (2 * across), ceiling, f.depth() * (2 * j + 1) / (2 * along)),
						Blocks.LAMP);
			}
		}
	}

	/** Fills in the light between the lamps, which on their own leave rooms gloomy at head height and below. */
	void glow() {
		for (Room room : rooms) {
			if (!BRIGHT.contains(room.kind())) {
				continue;
			}
			Box in = room.interior();
			for (int y = in.y0() + 2; y <= in.y1(); y += UPPER_FEET - FEET) {
				for (int x = in.x0() + (in.x1() - in.x0()) % 3 / 2; x <= in.x1(); x += 3) {
					for (int z = in.z0() + (in.z1() - in.z0()) % 3 / 2; z <= in.z1(); z += 3) {
						if (grid.isAir(new Pos(x, y, z))) {
							grid.set(x, y, z, Blocks.GLOW);
						}
					}
				}
			}
		}
	}

	boolean chance(int percent) {
		return random.nextInt(100) < percent;
	}

	int between(int low, int high) {
		return low + random.nextInt(high - low + 1);
	}
}
