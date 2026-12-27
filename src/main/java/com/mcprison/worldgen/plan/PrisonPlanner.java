package com.mcprison.worldgen.plan;

import static com.mcprison.worldgen.plan.PlanBuilder.CEILING;
import static com.mcprison.worldgen.plan.PlanBuilder.FEET;
import static com.mcprison.worldgen.plan.PlanBuilder.SURFACE;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.mcprison.worldgen.plan.PrisonPlan.Cell;
import com.mcprison.worldgen.plan.PrisonPlan.Container;
import com.mcprison.worldgen.plan.PrisonPlan.Door;
import com.mcprison.worldgen.plan.PrisonPlan.EscapeRoute;
import com.mcprison.worldgen.plan.PrisonPlan.Patrol;
import com.mcprison.worldgen.plan.PrisonPlan.ToolSpot;

/**
 * Plans a prison from a seed: a main corridor with rooms packed along both sides, a reception at one end,
 * open ground around it, and a perimeter wall with four towers. The same seed always gives the same prison.
 */
public final class PrisonPlanner {
	private static final int HEIGHT = 26;
	/** Open land kept outside the wall, so that nobody has to push through trees to get away. */
	private static final int APRON = 26;
	private static final int WALL_THICKNESS = 2;
	/** Ground between the wall and the building. */
	private static final int STRIP = 8;
	private static final int CORRIDOR_WIDTH = 5;
	private static final int RECEPTION_DEPTH = 7;
	private static final int WALL_TOP = SURFACE + 7;
	private static final int TOWER_FLOOR = SURFACE + 9;
	private static final Set<RoomKind> CAN_HAVE_WEAK_WALL =
			EnumSet.of(RoomKind.SHOWERS, RoomKind.LAUNDRY, RoomKind.WORKSHOP, RoomKind.LIBRARY, RoomKind.KITCHEN);

	/** One room-sized space along the corridor. */
	private static final class Slot {
		final RoomKind kind;
		final int width;
		final int depth;
		int tiers = 1;
		boolean chase;
		Frame frame;
		CellBlockBuilder cellBlock;

		Slot(RoomKind kind, int width, int depth) {
			this.kind = kind;
			this.width = width;
			this.depth = depth;
		}

		int ceiling() {
			return CellBlockBuilder.ceiling(tiers);
		}

		int doorMiddle() {
			return cellBlock != null ? cellBlock.doorwayMiddle() : frame.middle();
		}
	}

	private final long seed;
	private final Random random;
	private final List<Slot> slots = new ArrayList<>();
	private final List<Cell> cells = new ArrayList<>();
	private final List<Patrol> patrols = new ArrayList<>();
	private final List<Pos> towerPosts = new ArrayList<>();
	private final List<EscapeRoute> escapeRoutes = new ArrayList<>();
	private PlanBuilder plan;
	private Box walls;
	private Frame corridor;
	private Frame reception;

	private PrisonPlanner(long seed) {
		this.seed = seed;
		this.random = new Random(seed);
	}

	public static PrisonPlan plan(long seed) {
		return new PrisonPlanner(seed).build();
	}

	private PrisonPlan build() {
		layOutSite();
		buildLand();
		buildPerimeter();
		buildMasses();
		buildCorridorAndReception();
		openDoorways();
		addWeakWall();
		for (Slot slot : slots) {
			if (slot.cellBlock != null) {
				slot.cellBlock.build(cells, patrols);
			}
		}
		Slot playerBlock = slots.stream().filter(s -> s.chase).findFirst().orElseThrow();
		addTunnel(playerBlock);
		fenceYard();
		Frame yard = slot(RoomKind.YARD).frame;
		patrols.add(new Patrol("yard", false, List.of(yard.at(2, FEET, 2), yard.at(2, FEET, yard.depth() - 3),
				yard.at(yard.width() - 3, FEET, yard.depth() - 3), yard.at(yard.width() - 3, FEET, 2))));
		RoomFurnisher furnisher = new RoomFurnisher(plan, cells.size());
		for (Slot slot : slots) {
			if (slot.cellBlock == null) {
				furnisher.furnish(slot.kind, slot.frame);
			}
		}
		furnisher.furnish(RoomKind.RECEPTION, reception);
		addWindows();
		trimRoofs();
		addGate();
		addTowers();
		addGrounds();
		plan.glow();
		return new PrisonPlan(seed, plan.grid, SURFACE, walls, List.copyOf(plan.rooms), playerCellsFirst(),
				List.copyOf(plan.doors), List.copyOf(patrols), List.copyOf(towerPosts),
				List.copyOf(plan.containers), hideTools(), List.copyOf(escapeRoutes));
	}

	private int between(int low, int high) {
		return low + random.nextInt(high - low + 1);
	}

	// --- Site layout ---------------------------------------------------------------------------------------

	/** Rooms that must stay next to each other travel as one group. */
	private List<List<Slot>> chooseRooms() {
		List<List<Slot>> groups = new ArrayList<>();
		int blocks = between(2, 3);
		for (int i = 0; i < blocks; i++) {
			int tiers = i == 2 ? 1 : between(1, 2);
			boolean chase = i == 0;
			int perRow = tiers == 2 ? 4 : between(4, 5);
			Slot slot = new Slot(RoomKind.CELL_BLOCK, CellBlockBuilder.width(tiers, chase),
					CellBlockBuilder.depth(perRow));
			slot.tiers = tiers;
			slot.chase = chase;
			groups.add(group(slot));
		}
		groups.add(group(new Slot(RoomKind.CAFETERIA, between(15, 20), between(12, 16)),
				new Slot(RoomKind.KITCHEN, between(7, 9), between(8, 10))));

		List<RoomKind> optional = new ArrayList<>(List.of(RoomKind.LIBRARY, RoomKind.INFIRMARY, RoomKind.WARDEN_OFFICE));
		Collections.shuffle(optional, random);
		List<RoomKind> small = new ArrayList<>(List.of(RoomKind.LAUNDRY, RoomKind.SHOWERS));
		small.addAll(optional.subList(0, between(1, 3)));
		RoomKind besideGuards = small.get(random.nextInt(2));
		for (RoomKind kind : small) {
			Slot slot = new Slot(kind, between(9, 12), between(8, 11));
			if (kind == besideGuards) {
				groups.add(group(slot, new Slot(RoomKind.GUARD_ROOM, between(8, 10), between(7, 9))));
			} else {
				groups.add(group(slot));
			}
		}
		groups.add(group(new Slot(RoomKind.WORKSHOP, between(13, 16), between(11, 14))));
		groups.add(group(new Slot(RoomKind.YARD, between(27, 31), between(27, 30))));
		Collections.shuffle(groups, random);
		return groups;
	}

	private List<Slot> group(Slot... members) {
		List<Slot> group = new ArrayList<>(List.of(members));
		if (random.nextBoolean()) {
			Collections.reverse(group);
		}
		return group;
	}

	private void layOutSite() {
		List<Slot> north = new ArrayList<>();
		List<Slot> south = new ArrayList<>();
		for (List<Slot> group : chooseRooms()) {
			(length(north) <= length(south) ? north : south).addAll(group);
		}
		int length = Math.max(length(north), length(south));
		int deepestNorth = north.stream().mapToInt(s -> s.depth).max().orElseThrow();
		int deepestSouth = south.stream().mapToInt(s -> s.depth).max().orElseThrow();
		boolean receptionEast = random.nextBoolean();

		int edge = APRON + WALL_THICKNESS + STRIP;
		int corridorX = edge + 1 + (receptionEast ? 0 : RECEPTION_DEPTH + 1);
		int corridorZ = edge + deepestNorth + 2;
		int width = 2 * edge + length + RECEPTION_DEPTH + 3;
		int depth = corridorZ + CORRIDOR_WIDTH + deepestSouth + 2 + edge;

		plan = new PlanBuilder(random, width, HEIGHT, depth);
		walls = new Box(APRON, 0, APRON, width - 1 - APRON, HEIGHT - 1, depth - 1 - APRON);
		corridor = new Frame(corridorX, corridorZ, Side.EAST, Side.SOUTH, length, CORRIDOR_WIDTH);
		int receptionX = receptionEast ? corridorX + length + 1 : corridorX - 2;
		reception = new Frame(receptionX, corridorZ - 2, Side.SOUTH, receptionEast ? Side.EAST : Side.WEST,
				CORRIDOR_WIDTH + 4, RECEPTION_DEPTH);
		placeRow(north, corridorX, length, corridorZ - 2, Side.NORTH);
		placeRow(south, corridorX, length, corridorZ + CORRIDOR_WIDTH + 1, Side.SOUTH);
	}

	private static int length(List<Slot> row) {
		return row.stream().mapToInt(s -> s.width + 1).sum() - 1;
	}

	private void placeRow(List<Slot> row, int corridorX, int length, int z, Side outwards) {
		int x = corridorX + between(0, length - length(row));
		for (Slot slot : row) {
			boolean mirrored = random.nextBoolean();
			slot.frame = new Frame(mirrored ? x + slot.width - 1 : x, z, mirrored ? Side.WEST : Side.EAST, outwards,
					slot.width, slot.depth);
			if (slot.kind == RoomKind.CELL_BLOCK) {
				slot.cellBlock = new CellBlockBuilder(plan, slot.frame, slot.tiers, slot.chase);
			}
			slots.add(slot);
			x += slot.width + 1;
		}
	}

	private Slot slot(RoomKind kind) {
		return slots.stream().filter(s -> s.kind == kind).findFirst().orElseThrow();
	}

	// --- Land and buildings --------------------------------------------------------------------------------

	private void buildLand() {
		int x1 = plan.grid.width - 1;
		int z1 = plan.grid.depth - 1;
		plan.grid.fill(new Box(0, 0, 0, x1, SURFACE - 4, z1), "minecraft:stone");
		plan.grid.fill(new Box(0, SURFACE - 3, 0, x1, SURFACE - 1, z1), "minecraft:dirt");
		plan.grid.fill(new Box(0, SURFACE, 0, x1, SURFACE, z1), "minecraft:grass_block");
	}

	private void buildPerimeter() {
		Box w = walls;
		// Concrete down to the stone: nobody digs under this wall with a spoon.
		int foundation = SURFACE - 4;
		plan.grid.fill(new Box(w.x0(), foundation, w.z0(), w.x1(), WALL_TOP, w.z0() + 1), Blocks.CONCRETE);
		plan.grid.fill(new Box(w.x0(), foundation, w.z1() - 1, w.x1(), WALL_TOP, w.z1()), Blocks.CONCRETE);
		plan.grid.fill(new Box(w.x0(), foundation, w.z0(), w.x0() + 1, WALL_TOP, w.z1()), Blocks.CONCRETE);
		plan.grid.fill(new Box(w.x1() - 1, foundation, w.z0(), w.x1(), WALL_TOP, w.z1()), Blocks.CONCRETE);
		for (int x = w.x0(); x <= w.x1(); x++) {
			plan.grid.set(x, WALL_TOP + 1, w.z0(), Blocks.RAZOR);
			plan.grid.set(x, WALL_TOP + 1, w.z1(), Blocks.RAZOR);
			if ((x - w.x0()) % 9 == 4) {
				plan.grid.set(x, WALL_TOP - 1, w.z0() + 1, Blocks.LAMP);
				plan.grid.set(x, WALL_TOP - 1, w.z1() - 1, Blocks.LAMP);
			}
		}
		for (int z = w.z0(); z <= w.z1(); z++) {
			plan.grid.set(w.x0(), WALL_TOP + 1, z, Blocks.RAZOR);
			plan.grid.set(w.x1(), WALL_TOP + 1, z, Blocks.RAZOR);
			if ((z - w.z0()) % 9 == 4) {
				plan.grid.set(w.x0() + 1, WALL_TOP - 1, z, Blocks.LAMP);
				plan.grid.set(w.x1() - 1, WALL_TOP - 1, z, Blocks.LAMP);
			}
		}
	}

	private void buildMasses() {
		plan.mass(corridor.box(-1, 0, -1, corridor.width(), 0, corridor.depth()), CEILING);
		plan.mass(reception.box(-1, 0, -1, reception.width(), 0, reception.depth()), CEILING);
		// Tall blocks go last so that a low neighbour's roof does not cut into a shared wall.
		slots.stream().filter(s -> s.kind != RoomKind.YARD).sorted(Comparator.comparingInt(Slot::ceiling))
				.forEach(s -> plan.mass(s.frame.box(-1, 0, -1, s.width, 0, s.depth), s.ceiling()));
		for (Slot slot : slots) {
			if (slot.kind != RoomKind.YARD && slot.cellBlock == null) {
				plan.carve(slot.frame.interior(FEET, CEILING - 1));
			}
		}
	}

	private void buildCorridorAndReception() {
		plan.carve(corridor.interior(FEET, CEILING - 1));
		plan.carve(reception.interior(FEET, CEILING - 1));
		int middle = corridor.depth() / 2;
		List<Pos> stops = new ArrayList<>();
		for (int u = 0; u < corridor.width(); u++) {
			plan.grid.set(corridor.at(u, SURFACE, 0), "minecraft:polished_andesite");
			plan.grid.set(corridor.at(u, SURFACE, corridor.depth() - 1), "minecraft:polished_andesite");
			if (u % 6 == 3) {
				plan.grid.set(corridor.at(u, CEILING, middle), Blocks.LAMP);
			}
			if (u % 12 == 2) {
				stops.add(corridor.at(u, FEET, middle));
			}
		}
		plan.addRoom(RoomKind.CORRIDOR, corridor.interior(FEET, CEILING - 1), stops);
		patrols.add(new Patrol("corridor", false, List.copyOf(stops)));
		boolean east = reception.vSide() == Side.EAST;
		plan.furnish(corridor.at(east ? 0 : corridor.width() - 1, CEILING - 1, middle),
				Blocks.facing("mcprison:alarm", reception.vSide()));
		// A staff door at the far end saves guards the long way round to the grounds.
		plan.door(corridor.at(east ? -1 : corridor.width(), FEET, middle), Door.Type.SECURITY,
				reception.vSide().opposite(), false);
		plan.door(reception.at(reception.middle(), FEET, -1), Door.Type.SECURITY, reception.vSide(), false);
		plan.door(reception.at(reception.middle(), FEET, reception.depth()), Door.Type.SECURITY, reception.vSide(), false);
	}

	private void openDoorways() {
		for (Slot slot : slots) {
			int middle = slot.doorMiddle();
			if (slot.kind.staffOnly) {
				plan.door(slot.frame.at(middle, FEET, -1), Door.Type.SECURITY, slot.frame.vSide(), false);
				continue;
			}
			plan.carve(slot.frame.box(middle - 1, FEET, -1, middle + 1, FEET + 2, -1));
			for (int u = middle - 1; u <= middle + 1; u++) {
				plan.keepClear(slot.frame.at(u, FEET, 0));
			}
		}
		connect(slot(RoomKind.CAFETERIA), slot(RoomKind.KITCHEN), false);
		Slot guards = slot(RoomKind.GUARD_ROOM);
		Slot neighbour = slots.stream().filter(s -> s.kind == RoomKind.LAUNDRY || s.kind == RoomKind.SHOWERS)
				.filter(s -> sharedWallX(s, guards) >= 0).findFirst().orElseThrow();
		connect(neighbour, guards, true);
	}

	/** The column of the wall between two rooms in one row, or -1 when they are not neighbours. */
	private static int sharedWallX(Slot a, Slot b) {
		if (a.frame.vSide() != b.frame.vSide()) {
			return -1;
		}
		Box left = a.frame.interior(FEET, FEET);
		Box right = b.frame.interior(FEET, FEET);
		if (left.x0() > right.x0()) {
			return sharedWallX(b, a);
		}
		return left.x1() + 2 == right.x0() ? left.x1() + 1 : -1;
	}

	/** Opens the wall between two neighbours: a plain opening, or a vent whose cover faces {@code a}. */
	private void connect(Slot a, Slot b, boolean vent) {
		int x = sharedWallX(a, b);
		int v = between(2, Math.min(a.depth, b.depth) - 3);
		Pos opening = new Pos(x, FEET, a.frame.at(0, FEET, v).z());
		Side towardsA = a.frame.interior(FEET, FEET).x0() < x ? Side.WEST : Side.EAST;
		for (int y = 0; y < 2; y++) {
			plan.grid.set(opening.up(y), vent ? Blocks.vent(towardsA) : Blocks.AIR);
		}
		for (int n = -2; n <= 2; n++) {
			if (n != 0) {
				plan.keepClear(opening.step(Side.EAST, n));
			}
		}
	}

	// --- Escape routes -------------------------------------------------------------------------------------

	/** Local {@code v} of the outer face of the perimeter wall, seen from a room beside the corridor. */
	private int outerWallV(Frame f) {
		return f.vSide() == Side.NORTH ? f.z() - walls.z0() : walls.z1() - f.z();
	}

	/** Crumbling masonry a spoon gets through, then a patch in the outer wall whose far side needs the pickaxe. */
	private void addWeakWall() {
		List<Slot> options = slots.stream().filter(s -> CAN_HAVE_WEAK_WALL.contains(s.kind)).toList();
		Slot slot = options.get(random.nextInt(options.size()));
		Frame f = slot.frame;
		int u = between(3, slot.width - 4);
		int outer = outerWallV(f);
		plan.grid.fill(f.box(u - 1, SURFACE + 1, outer - 1, u + 1, FEET + 2, outer), Blocks.WALL);
		plan.grid.fill(f.box(u, FEET, slot.depth, u, FEET + 1, slot.depth), Blocks.CRACKED);
		plan.grid.fill(f.box(u, FEET, outer - 1, u, FEET + 1, outer - 1), Blocks.CRACKED);
		plan.keepClear(f.at(u, FEET, slot.depth - 1));
		plan.keepClear(f.at(u, FEET, slot.depth - 2));
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.WEAK_WALL, List.of(Tool.SPOON, Tool.MAKESHIFT_PICKAXE),
				f.at(u, FEET, outer + 1)));
	}

	/** A drain from the service chase, under the grounds and the wall, to an outfall in the open. */
	private void addTunnel(Slot block) {
		Frame f = block.frame;
		int start = block.depth - 1;
		int outer = outerWallV(f);
		int end = outer + 4;
		int low = SURFACE - 5;
		Box shell = f.box(-2, low - 2, start + 1, 2, low + 3, end + 1);
		for (int y = shell.y0(); y <= shell.y1(); y++) {
			for (int z = shell.z0(); z <= shell.z1(); z++) {
				for (int x = shell.x0(); x <= shell.x1(); x++) {
					plan.grid.set(x, y, z, oldBrick());
				}
			}
		}
		plan.carve(f.box(0, low, start + 1, 0, low + 1, start + 2));
		plan.carve(f.box(-1, low, start + 3, 1, low + 2, end - 1));
		plan.grid.fill(f.box(0, low - 1, start + 5, 0, low - 1, outer - 3), "minecraft:water");
		plan.grid.fill(f.box(-1, low, outer, 1, low + 2, outer), Blocks.BARS);
		for (int v = start + 4; v < end - 1; v += 8) {
			if (v != outer) {
				plan.grid.set(f.at(-1, low + 2, v), Blocks.LANTERN);
			}
		}
		plan.grid.fill(f.box(0, low, start, 0, SURFACE, start), Blocks.facing("minecraft:ladder", f.uSide()));
		plan.grid.fill(f.box(-1, SURFACE, end - 1, 1, SURFACE, end + 1), "minecraft:stone_bricks");
		plan.grid.fill(f.box(0, low, end, 0, SURFACE, end), Blocks.facing("minecraft:ladder", f.toDoor()));
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.TUNNEL, List.of(Tool.SCREWDRIVER, Tool.FILE),
				f.at(0, FEET, end + 1)));
	}

	private String oldBrick() {
		int roll = random.nextInt(10);
		return roll < 3 ? "minecraft:mossy_stone_bricks" : roll < 5 ? "minecraft:cracked_stone_bricks"
				: "minecraft:stone_bricks";
	}

	/** Chain link around the yard, and a fenced service gap in the wall opposite it. */
	private void fenceYard() {
		Slot yard = slot(RoomKind.YARD);
		Frame f = yard.frame;
		for (int v = 0; v <= yard.depth; v++) {
			fencePost(f.at(-1, FEET, v));
			fencePost(f.at(yard.width, FEET, v));
		}
		for (int u = 0; u < yard.width; u++) {
			fencePost(f.at(u, FEET, yard.depth));
		}
		// The gap sits off centre, clear of the lamp post in the middle of the far side.
		int gap = f.middle() + (random.nextBoolean() ? 5 : -5);
		int outer = outerWallV(f);
		plan.carve(f.box(gap - 2, FEET, outer - 1, gap + 2, FEET + 4, outer - 1));
		plan.grid.fill(f.box(gap - 2, FEET, outer, gap + 2, FEET + 4, outer), Blocks.FENCE);
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.FENCE, List.of(Tool.WIRE_CUTTERS),
				f.at(gap, FEET, outer + 1)));
	}

	private void fencePost(Pos base) {
		if (plan.roof[base.x()][base.z()] > 0) {
			return;
		}
		plan.grid.set(base.up(-1), Blocks.ROOF);
		for (int i = 0; i < 4; i++) {
			plan.grid.set(base.up(i), Blocks.FENCE);
		}
		plan.grid.set(base.up(4), Blocks.RAZOR);
	}

	private void addGate() {
		Frame f = reception;
		int outer = f.vSide() == Side.EAST ? walls.x1() - f.x() : f.x() - walls.x0();
		int middle = f.middle();
		int edge = outer + APRON;
		plan.grid.fill(f.box(middle - 1, SURFACE, f.depth() + 1, middle + 2, SURFACE, edge), "minecraft:gray_concrete");
		plan.grid.fill(f.box(middle - 1, FEET, outer - 1, middle + 2, FEET + 3, outer), "minecraft:polished_andesite");
		plan.carve(f.box(middle, FEET, outer - 1, middle + 1, FEET + 1, outer));
		// Hinges go on the outer posts so the pair opens from the middle.
		boolean clockwise = f.vSide() == Side.EAST;
		plan.door(f.at(middle, FEET, outer - 1), Door.Type.SECURITY, f.vSide(), !clockwise);
		plan.door(f.at(middle + 1, FEET, outer - 1), Door.Type.SECURITY, f.vSide(), clockwise);
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.FRONT_GATE, List.of(Tool.GUARD_KEYCARD),
				f.at(middle, FEET, outer + 1)));
	}

	// --- Finishing -----------------------------------------------------------------------------------------

	private void addWindows() {
		for (Slot slot : slots) {
			if (slot.cellBlock != null) {
				slot.cellBlock.addWindows();
			} else if (slot.kind != RoomKind.YARD) {
				for (int u = 1; u < slot.width - 1; u++) {
					Pos p = slot.frame.at(u, FEET + 2, slot.depth);
					boolean nearCrack = plan.grid.get(p.up(-1)).equals(Blocks.CRACKED);
					if (u % 4 != 0 && !nearCrack && plan.grid.isAir(p.step(slot.frame.toDoor(), 1))) {
						plan.grid.set(p, Blocks.BARS);
					}
				}
			}
		}
	}

	/** A low kerb along every roof edge. */
	private void trimRoofs() {
		for (int x = 1; x < plan.grid.width - 1; x++) {
			for (int z = 1; z < plan.grid.depth - 1; z++) {
				int height = plan.roof[x][z];
				if (height == 0) {
					continue;
				}
				for (Side side : Side.values()) {
					if (plan.roof[x + side.dx][z + side.dz] < height) {
						plan.furnish(new Pos(x, height + 1, z), "minecraft:smooth_stone_slab[type=bottom]");
					}
				}
			}
		}
	}

	private void addTowers() {
		addTower(new Frame(walls.x0(), walls.z0(), Side.EAST, Side.SOUTH, 7, 7));
		addTower(new Frame(walls.x1(), walls.z0(), Side.WEST, Side.SOUTH, 7, 7));
		addTower(new Frame(walls.x0(), walls.z1(), Side.EAST, Side.NORTH, 7, 7));
		addTower(new Frame(walls.x1(), walls.z1(), Side.WEST, Side.NORTH, 7, 7));
	}

	/** The frame starts at the outer corner of the wall, so high {@code u} and {@code v} face the prison. */
	private void addTower(Frame f) {
		plan.grid.fill(f.box(1, SURFACE, 1, 5, TOWER_FLOOR - 1, 5), Blocks.CONCRETE);
		plan.carve(f.box(2, FEET, 2, 4, TOWER_FLOOR - 1, 4));
		plan.grid.fill(f.box(0, TOWER_FLOOR, 0, 6, TOWER_FLOOR, 6), Blocks.CONCRETE);
		plan.grid.fill(f.box(0, TOWER_FLOOR + 1, 0, 6, TOWER_FLOOR + 1, 6), Blocks.CONCRETE);
		plan.carve(f.box(1, TOWER_FLOOR + 1, 1, 5, TOWER_FLOOR + 1, 5));
		for (int u : new int[] {0, 6}) {
			for (int v : new int[] {0, 6}) {
				plan.grid.fill(f.box(u, TOWER_FLOOR + 1, v, u, TOWER_FLOOR + 3, v), Blocks.CONCRETE);
			}
		}
		plan.grid.fill(f.box(0, TOWER_FLOOR + 4, 0, 6, TOWER_FLOOR + 4, 6), Blocks.ROOF);
		plan.grid.set(f.at(3, TOWER_FLOOR + 4, 3), Blocks.LAMP);
		plan.grid.set(f.at(4, TOWER_FLOOR - 1, 4), Blocks.LANTERN);
		plan.grid.fill(f.box(2, FEET, 2, 2, TOWER_FLOOR - 1, 2), Blocks.facing("minecraft:ladder", f.uSide()));
		plan.grid.set(f.at(2, TOWER_FLOOR, 2),
				"minecraft:spruce_trapdoor[facing=" + f.uSide() + ",half=top,open=false]");
		plan.grid.set(f.at(6, TOWER_FLOOR + 2, 3), Blocks.facing("mcprison:searchlight", f.uSide()));
		plan.grid.set(f.at(3, TOWER_FLOOR + 2, 6), Blocks.facing("mcprison:searchlight", f.vSide()));
		plan.door(f.at(5, FEET, 3), Door.Type.SECURITY, f.uSide().opposite(), false);
		Pos post = f.at(4, TOWER_FLOOR + 1, 4);
		towerPosts.add(post);
		plan.addRoom(RoomKind.TOWER, f.box(1, TOWER_FLOOR + 1, 1, 5, TOWER_FLOOR + 3, 5), List.of(post));
	}

	/**
	 * The open ground inside the wall. It is split into boxes that leave out the buildings, because a doorway
	 * inside one of them would count as being outdoors.
	 */
	private void addGrounds() {
		int x0 = walls.x0() + 7;
		int x1 = walls.x1() - 7;
		int z0 = walls.z0() + 7;
		int z1 = walls.z1() - 7;
		int x = (x0 + x1) / 2;
		int z = (z0 + z1) / 2;
		List<Pos> round = List.of(new Pos(x0, FEET, z0), new Pos(x, FEET, z0), new Pos(x1, FEET, z0),
				new Pos(x1, FEET, z), new Pos(x1, FEET, z1), new Pos(x, FEET, z1), new Pos(x0, FEET, z1),
				new Pos(x0, FEET, z));
		patrols.add(new Patrol("perimeter", true, round));

		int near = WALL_THICKNESS;
		int far = WALL_THICKNESS + STRIP - 1;
		grounds(new Box(walls.x0() + near, 0, walls.z0() + near, walls.x1() - near, HEIGHT - 1, walls.z0() + far),
				List.of(round.get(0), round.get(1), round.get(2)));
		grounds(new Box(walls.x0() + near, 0, walls.z1() - far, walls.x1() - near, HEIGHT - 1, walls.z1() - near),
				List.of(round.get(4), round.get(5), round.get(6)));
		grounds(new Box(walls.x0() + near, 0, walls.z0() + near, walls.x0() + far, HEIGHT - 1, walls.z1() - near),
				List.of(round.get(7)));
		grounds(new Box(walls.x1() - far, 0, walls.z0() + near, walls.x1() - near, HEIGHT - 1, walls.z1() - near),
				List.of(round.get(3)));
		addPockets(corridor.z() - 2, Side.NORTH);
		addPockets(corridor.z() + corridor.depth() + 1, Side.SOUTH);
	}

	/** Ground between the backs of one row of rooms and the strip along the wall. */
	private void addPockets(int z, Side outwards) {
		int stripZ = outwards == Side.NORTH ? walls.z0() + WALL_THICKNESS + STRIP : walls.z1() - WALL_THICKNESS - STRIP;
		int length = Math.abs(stripZ - z) + 1;
		int from = walls.x0() + WALL_THICKNESS + STRIP;
		int to = walls.x1() - WALL_THICKNESS - STRIP;
		int runStart = from;
		int runDepth = openFrom(from, z, outwards, length);
		for (int x = from + 1; x <= to + 1; x++) {
			int depth = x > to ? -1 : openFrom(x, z, outwards, length);
			if (depth != runDepth) {
				if (runDepth < length) {
					Pos inner = new Pos(runStart, 0, z + outwards.dz * runDepth);
					Pos outer = new Pos(x - 1, HEIGHT - 1, stripZ);
					grounds(Box.of(inner, outer), List.of(new Pos((runStart + x - 1) / 2, FEET, stripZ)));
				}
				runStart = x;
				runDepth = depth;
			}
		}
	}

	/** How far out from the corridor the open ground starts in this column. */
	private int openFrom(int x, int z, Side outwards, int length) {
		for (int v = length - 1; v >= 0; v--) {
			int at = z + outwards.dz * v;
			if (plan.roof[x][at] > 0 || slot(RoomKind.YARD).frame.box(-1, 0, 0, slot(RoomKind.YARD).width, 0,
					slot(RoomKind.YARD).depth).containsColumn(x, at)) {
				return v + 1;
			}
		}
		return 0;
	}

	private void grounds(Box box, List<Pos> spots) {
		plan.addRoom(RoomKind.GROUNDS, box, spots);
	}

	private List<Cell> playerCellsFirst() {
		List<Cell> vented = new ArrayList<>(cells.stream().filter(Cell::vented).toList());
		Collections.shuffle(vented, random);
		List<Cell> ordered = new ArrayList<>(vented.subList(0, PrisonPlan.PLAYER_CELLS));
		cells.stream().filter(c -> !ordered.contains(c)).toList().forEach(ordered::add);
		return List.copyOf(ordered);
	}

	/** A spoon, a keycard and one other tool lie in barrels. Lockers and the crafting table supply the rest. */
	private List<ToolSpot> hideTools() {
		List<Container> free = new ArrayList<>(plan.containers);
		Collections.shuffle(free, random);
		List<ToolSpot> spots = new ArrayList<>();
		hide(Tool.GUARD_KEYCARD, EnumSet.of(RoomKind.GUARD_ROOM), free, spots);
		hide(Tool.SPOON, EnumSet.of(RoomKind.KITCHEN), free, spots);
		List<Tool> others = List.of(Tool.SCREWDRIVER, Tool.WIRE_CUTTERS, Tool.FILE, Tool.MAKESHIFT_PICKAXE);
		hide(others.get(random.nextInt(others.size())),
				EnumSet.of(RoomKind.WORKSHOP, RoomKind.LAUNDRY, RoomKind.LIBRARY, RoomKind.INFIRMARY), free, spots);
		return List.copyOf(spots);
	}

	private static void hide(Tool tool, Set<RoomKind> where, List<Container> free, List<ToolSpot> spots) {
		Container container = free.stream().filter(c -> where.contains(c.room())).findFirst().orElseThrow();
		free.remove(container);
		spots.add(new ToolSpot(tool, container.pos(), container.room()));
	}
}
