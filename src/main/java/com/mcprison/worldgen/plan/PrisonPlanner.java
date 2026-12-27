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
	/** Open land kept outside the wall. */
	private static final int APRON = 10;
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
		RoomFurnisher furnisher = new RoomFurnisher(plan);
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
		addGroundsPatrol();
		plantTrees();
		return new PrisonPlan(seed, plan.grid, SURFACE, walls, List.copyOf(plan.rooms), List.copyOf(cells),
				choosePlayerCell(), List.copyOf(plan.doors), List.copyOf(patrols), List.copyOf(towerPosts),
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
		groups.add(group(new Slot(RoomKind.WORKSHOP, between(12, 16), between(10, 14))));
		groups.add(group(new Slot(RoomKind.ROLL_CALL, between(19, 22), between(15, 17))));
		groups.add(group(new Slot(RoomKind.YARD, between(23, 28), between(20, 24))));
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
		plan.grid.fill(new Box(w.x0(), SURFACE, w.z0(), w.x1(), WALL_TOP, w.z0() + 1), Blocks.CONCRETE);
		plan.grid.fill(new Box(w.x0(), SURFACE, w.z1() - 1, w.x1(), WALL_TOP, w.z1()), Blocks.CONCRETE);
		plan.grid.fill(new Box(w.x0(), SURFACE, w.z0(), w.x0() + 1, WALL_TOP, w.z1()), Blocks.CONCRETE);
		plan.grid.fill(new Box(w.x1() - 1, SURFACE, w.z0(), w.x1(), WALL_TOP, w.z1()), Blocks.CONCRETE);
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
		plan.door(reception.at(reception.middle(), FEET, -1), Door.Type.SECURITY, reception.vSide(), -1, false);
		plan.door(reception.at(reception.middle(), FEET, reception.depth()), Door.Type.SECURITY, reception.vSide(),
				-1, false);
	}

	private void openDoorways() {
		for (Slot slot : slots) {
			int middle = slot.doorMiddle();
			if (slot.kind.staffOnly) {
				plan.door(slot.frame.at(middle, FEET, -1), Door.Type.SECURITY, slot.frame.vSide(), -1, false);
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

	private void addWeakWall() {
		List<Slot> options = slots.stream().filter(s -> CAN_HAVE_WEAK_WALL.contains(s.kind)).toList();
		Slot slot = options.get(random.nextInt(options.size()));
		Frame f = slot.frame;
		int u = between(3, slot.width - 4);
		int outer = outerWallV(f);
		plan.grid.fill(f.box(u - 1, SURFACE + 1, outer - 1, u + 1, FEET + 2, outer), Blocks.WALL);
		plan.grid.fill(f.box(u, FEET, slot.depth, u, FEET + 1, slot.depth), Blocks.CRACKED);
		plan.grid.fill(f.box(u, FEET, outer - 1, u, FEET + 1, outer), Blocks.CRACKED);
		plan.keepClear(f.at(u, FEET, slot.depth - 1));
		plan.keepClear(f.at(u, FEET, slot.depth - 2));
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.WEAK_WALL, List.of(Tool.MAKESHIFT_PICKAXE),
				f.at(u, FEET, slot.depth), f.at(u, FEET, outer + 1)));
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
		Pos vent = f.at(1, FEET, 1);
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.TUNNEL, List.of(Tool.SCREWDRIVER, Tool.FILE), vent,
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
				f.at(gap, FEET, yard.depth), f.at(gap, FEET, outer + 1)));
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
		plan.door(f.at(middle, FEET, outer - 1), Door.Type.SECURITY, f.vSide(), -1, !clockwise);
		plan.door(f.at(middle + 1, FEET, outer - 1), Door.Type.SECURITY, f.vSide(), -1, clockwise);
		escapeRoutes.add(new EscapeRoute(EscapeRoute.Kind.FRONT_GATE, List.of(Tool.GUARD_KEYCARD),
				f.at(middle, FEET, -1), f.at(middle, FEET, outer + 1)));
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
		plan.door(f.at(5, FEET, 3), Door.Type.SECURITY, f.uSide().opposite(), -1, false);
		Pos post = f.at(4, TOWER_FLOOR + 1, 4);
		towerPosts.add(post);
		plan.addRoom(RoomKind.TOWER, f.box(1, TOWER_FLOOR + 1, 1, 5, TOWER_FLOOR + 3, 5), List.of(post));
	}

	private void addGroundsPatrol() {
		int x0 = walls.x0() + 7;
		int x1 = walls.x1() - 7;
		int z0 = walls.z0() + 7;
		int z1 = walls.z1() - 7;
		int x = (x0 + x1) / 2;
		int z = (z0 + z1) / 2;
		List<Pos> round = List.of(new Pos(x0, FEET, z0), new Pos(x, FEET, z0), new Pos(x1, FEET, z0),
				new Pos(x1, FEET, z), new Pos(x1, FEET, z1), new Pos(x, FEET, z1), new Pos(x0, FEET, z1),
				new Pos(x0, FEET, z));
		plan.addRoom(RoomKind.GROUNDS, new Box(walls.x0() + WALL_THICKNESS, FEET, walls.z0() + WALL_THICKNESS,
				walls.x1() - WALL_THICKNESS, WALL_TOP, walls.z1() - WALL_THICKNESS), round);
		patrols.add(new Patrol("perimeter", true, round));
	}

	private void plantTrees() {
		int inset = 3;
		for (int x = inset; x < plan.grid.width - inset; x += between(6, 13)) {
			plantTree(x, inset);
			plantTree(Math.min(x + 3, plan.grid.width - 1 - inset), plan.grid.depth - 1 - inset);
		}
		for (int z = inset + 7; z < plan.grid.depth - inset - 7; z += between(6, 13)) {
			plantTree(inset, z);
			plantTree(plan.grid.width - 1 - inset, z);
		}
	}

	private void plantTree(int x, int z) {
		boolean nearExit = escapeRoutes.stream()
				.anyMatch(r -> Math.abs(r.exit().x() - x) < 5 && Math.abs(r.exit().z() - z) < 8);
		int trunk = between(4, 5);
		Box crown = new Box(x - 2, FEET + 2, z - 2, x + 2, FEET + trunk, z + 2);
		if (nearExit || !plan.grid.get(x, SURFACE, z).equals("minecraft:grass_block") || !isEmpty(crown)) {
			return;
		}
		String leaves = "minecraft:oak_leaves[persistent=true]";
		plan.grid.fill(new Box(x - 2, FEET + trunk - 2, z - 2, x + 2, FEET + trunk - 1, z + 2), leaves);
		plan.grid.fill(new Box(x - 1, FEET + trunk, z - 1, x + 1, FEET + trunk, z + 1), leaves);
		plan.grid.set(x, FEET + trunk + 1, z, leaves);
		plan.grid.fill(new Box(x, FEET, z, x, FEET + trunk, z), "minecraft:oak_log");
	}

	private boolean isEmpty(Box box) {
		for (int x = box.x0(); x <= box.x1(); x++) {
			for (int y = box.y0(); y <= box.y1(); y++) {
				for (int z = box.z0(); z <= box.z1(); z++) {
					if (!plan.grid.isAir(new Pos(x, y, z))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private int choosePlayerCell() {
		List<Integer> vented = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++) {
			if (cells.get(i).vented()) {
				vented.add(i);
			}
		}
		return vented.get(random.nextInt(vented.size()));
	}

	private List<ToolSpot> hideTools() {
		List<Container> free = new ArrayList<>(plan.containers);
		Collections.shuffle(free, random);
		List<ToolSpot> spots = new ArrayList<>();
		hide(Tool.GUARD_KEYCARD, EnumSet.of(RoomKind.GUARD_ROOM), free, spots);
		hide(Tool.MAKESHIFT_PICKAXE, EnumSet.of(RoomKind.WORKSHOP), free, spots);
		hide(Tool.SPOON, EnumSet.of(RoomKind.KITCHEN), free, spots);
		hide(Tool.SCREWDRIVER, EnumSet.of(RoomKind.WORKSHOP, RoomKind.LAUNDRY), free, spots);
		hide(Tool.WIRE_CUTTERS, EnumSet.of(RoomKind.WORKSHOP, RoomKind.LAUNDRY, RoomKind.SHOWERS), free, spots);
		hide(Tool.FILE, EnumSet.of(RoomKind.KITCHEN, RoomKind.LIBRARY, RoomKind.INFIRMARY), free, spots);
		return List.copyOf(spots);
	}

	private static void hide(Tool tool, Set<RoomKind> where, List<Container> free, List<ToolSpot> spots) {
		Container container = free.stream().filter(c -> where.contains(c.room())).findFirst().orElseThrow();
		free.remove(container);
		spots.add(new ToolSpot(tool, container.pos(), container.room()));
	}
}
