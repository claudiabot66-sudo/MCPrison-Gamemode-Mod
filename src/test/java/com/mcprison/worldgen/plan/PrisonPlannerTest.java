package com.mcprison.worldgen.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

class PrisonPlannerTest {
	/** Override with -Dmcprison.seeds=2000 for a deep sweep. */
	private static final int SEEDS = Integer.getInteger("mcprison.seeds", 60);
	private static final Set<Tool> NO_TOOLS = EnumSet.noneOf(Tool.class);

	private static void everySeed(Consumer<PrisonPlan> check) {
		LongStream.range(0, SEEDS).parallel().map(i -> i * 0x9E3779B97F4A7C15L).forEach(seed -> {
			try {
				check.accept(PrisonPlanner.plan(seed));
			} catch (AssertionError | RuntimeException e) {
				throw new AssertionError("seed " + seed + ": " + e.getMessage(), e);
			}
		});
	}

	private static PlanWalker.Reach reachedFromCell(PrisonPlan plan) {
		return PlanWalker.prisonerMob(plan, plan.cells().get(0).spawn());
	}

	private static boolean escapes(PrisonPlan plan, PlanWalker.Reach reached) {
		return reached.stream().anyMatch(p -> plan.hasEscaped(p.x(), p.z()));
	}

	private static boolean canOpen(PlanWalker.Reach reached, Pos container) {
		return Arrays.stream(Side.values()).anyMatch(s -> reached.contains(container.step(s, 1)));
	}

	@Test
	void sameSeedGivesTheSamePrison() {
		assertEquals(fingerprint(PrisonPlanner.plan(42)), fingerprint(PrisonPlanner.plan(42)));
		assertEquals(PrisonPlanner.plan(42).rooms(), PrisonPlanner.plan(42).rooms());
	}

	@Test
	void differentSeedsGiveDifferentPrisons() {
		Set<Integer> seen = new HashSet<>();
		for (long seed = 0; seed < 40; seed++) {
			seen.add(PrisonPlanner.plan(seed).rooms().hashCode());
		}
		assertEquals(40, seen.size());
	}

	private static int fingerprint(PrisonPlan plan) {
		BlockGrid g = plan.blocks();
		int hash = 1;
		for (int y = 0; y < g.height; y++) {
			for (int z = 0; z < g.depth; z++) {
				for (int x = 0; x < g.width; x++) {
					hash = hash * 31 + g.get(x, y, z).hashCode();
				}
			}
		}
		return hash;
	}

	@Test
	void everyPrisonHasTheRoomsTheScheduleNeeds() {
		everySeed(plan -> {
			for (RoomKind kind : List.of(RoomKind.CORRIDOR, RoomKind.CELL_BLOCK, RoomKind.CELL, RoomKind.CAFETERIA,
					RoomKind.KITCHEN, RoomKind.YARD, RoomKind.SHOWERS, RoomKind.WORKSHOP, RoomKind.VENT,
					RoomKind.GUARD_ROOM, RoomKind.RECEPTION, RoomKind.TOWER)) {
				assertFalse(plan.rooms(kind).isEmpty(), "no " + kind);
			}
			assertTrue(plan.cells().size() >= 16, "only " + plan.cells().size() + " cells");
			for (RoomKind kind : List.of(RoomKind.YARD, RoomKind.CAFETERIA, RoomKind.WORKSHOP, RoomKind.SHOWERS)) {
				long places = plan.rooms(kind).get(0).spots().stream().distinct().count();
				assertTrue(places >= plan.cells().size(), kind + " has room for " + places + " of " + plan.cells().size());
			}
		});
	}

	@Test
	void roomInteriorsNeverOverlap() {
		everySeed(plan -> {
			List<PrisonPlan.Room> rooms = plan.rooms().stream()
					.filter(r -> r.kind() != RoomKind.CELL_BLOCK && r.kind() != RoomKind.GROUNDS).toList();
			for (int i = 0; i < rooms.size(); i++) {
				for (int j = i + 1; j < rooms.size(); j++) {
					assertFalse(rooms.get(i).interior().intersects(rooms.get(j).interior()),
							rooms.get(i) + " overlaps " + rooms.get(j));
				}
			}
		});
	}

	@Test
	void prisonersCanWalkToEverySpotInTheirRooms() {
		everySeed(plan -> {
			PlanWalker.Reach reached = reachedFromCell(plan);
			for (PrisonPlan.Room room : plan.rooms()) {
				if (!room.kind().staffOnly) {
					assertFalse(room.spots().isEmpty(), room.kind() + " has no spots");
					room.spots().forEach(p -> assertTrue(reached.contains(p), room.kind() + " spot cut off: " + p));
				}
			}
			plan.cells().forEach(c -> assertTrue(reached.contains(c.spawn()), "cell cut off: " + c));
		});
	}

	@Test
	void prisonersCanWalkBackToTheirCellFromEverySpot() {
		everySeed(plan -> {
			Pos home = plan.cells().get(0).spawn();
			for (PrisonPlan.Room room : plan.rooms()) {
				if (!room.kind().staffOnly) {
					assertTrue(PlanWalker.prisonerMob(plan, room.spots().get(0)).contains(home),
							"no way back from " + room.kind());
				}
			}
		});
	}

	@Test
	void guardsCanWalkEveryPatrolAndStaffRoom() {
		everySeed(plan -> {
			Pos post = plan.rooms(RoomKind.GUARD_ROOM).get(0).spots().get(0);
			PlanWalker.Reach reached = PlanWalker.guardMob(plan, post);
			for (PrisonPlan.Patrol patrol : plan.patrols()) {
				assertTrue(patrol.points().size() >= 2, patrol.name() + " is not a round");
				patrol.points().forEach(p -> assertTrue(reached.contains(p), patrol.name() + " cut off: " + p));
			}
			for (PrisonPlan.Room room : plan.rooms()) {
				if (room.kind() != RoomKind.TOWER && room.kind() != RoomKind.VENT) {
					room.spots().forEach(p -> assertTrue(reached.contains(p), room.kind() + " cut off: " + p));
				}
			}
			assertEquals(4, plan.towerPosts().size());
		});
	}

	@Test
	void ordinaryPatrolsNeedNoSecurityDoor() {
		everySeed(plan -> {
			PlanWalker.Reach reached = reachedFromCell(plan);
			plan.patrols().stream().filter(p -> !p.staffRoute()).flatMap(p -> p.points().stream())
					.forEach(p -> assertTrue(reached.contains(p), "patrol point cut off: " + p));
		});
	}

	@Test
	void nobodyEscapesWithoutTools() {
		everySeed(plan -> assertFalse(escapes(plan, PlanWalker.player(plan, true, NO_TOOLS)), "open prison"));
	}

	@Test
	void lockedCellHoldsAPlayerWithoutTools() {
		everySeed(plan -> {
			Box cell = plan.rooms().get(plan.cells().get(0).room()).interior();
			PlanWalker.player(plan, false, NO_TOOLS).stream()
					.forEach(p -> assertTrue(cell.containsColumn(p.x(), p.z()), "leaks at " + p));
		});
	}

	@Test
	void everyRouteWorksWithOnlyItsOwnTools() {
		everySeed(plan -> {
			Set<PrisonPlan.EscapeRoute.Kind> kinds = EnumSet.noneOf(PrisonPlan.EscapeRoute.Kind.class);
			for (PrisonPlan.EscapeRoute route : plan.escapeRoutes()) {
				kinds.add(route.kind());
				PlanWalker.Reach reached = PlanWalker.player(plan, true, EnumSet.copyOf(route.tools()));
				assertTrue(reached.contains(route.exit()), route + " does not get out");
				assertTrue(plan.hasEscaped(route.exit().x(), route.exit().z()), route + " ends inside");
			}
			assertEquals(EnumSet.allOf(PrisonPlan.EscapeRoute.Kind.class), kinds);
		});
	}

	@Test
	void tunnelRouteStartsInsideTheLockedPlayerCell() {
		everySeed(plan -> assertTrue(escapes(plan,
				PlanWalker.player(plan, false, EnumSet.of(Tool.SCREWDRIVER, Tool.FILE))), "tunnel blocked"));
	}

	@Test
	void hiddenToolsCanBeReachedOnceTheVentsAreOpen() {
		everySeed(plan -> {
			PlanWalker.Reach reached = PlanWalker.player(plan, true, EnumSet.of(Tool.SCREWDRIVER));
			assertEquals(3, plan.toolSpots().size());
			plan.toolSpots().forEach(s -> assertTrue(canOpen(reached, s.container()), "out of reach: " + s));
			assertEquals(3, plan.toolSpots().stream().map(PrisonPlan.ToolSpot::container).distinct().count());
		});
	}

	@Test
	void thereAreEnoughLockersToSearch() {
		everySeed(plan -> {
			PlanWalker.Reach reached = PlanWalker.player(plan, true, NO_TOOLS);
			List<Pos> lockers = new ArrayList<>();
			forEachBlock(plan.blocks(), (p, state) -> {
				if (state.startsWith("mcprison:prison_locker") && state.contains("half=lower")) {
					lockers.add(p);
					assertEquals(state.replace("lower", "upper"), plan.blocks().get(p.up(1)));
				}
			});
			assertTrue(lockers.size() >= 10 && lockers.size() <= 16, lockers.size() + " lockers");
			assertTrue(lockers.stream().filter(p -> canOpen(reached, p)).count() >= 7, "too few public lockers");
		});
	}

	@Test
	void theOuterWallCannotBeDugUnderWithASpoon() {
		everySeed(plan -> {
			Box w = plan.walls();
			for (int y = 0; y <= plan.surfaceY(); y++) {
				for (int x = w.x0(); x <= w.x1(); x++) {
					assertHard(plan, x, y, w.z0());
					assertHard(plan, x, y, w.z1());
				}
				for (int z = w.z0(); z <= w.z1(); z++) {
					assertHard(plan, w.x0(), y, z);
					assertHard(plan, w.x1(), y, z);
				}
			}
		});
	}

	private static void assertHard(PrisonPlan plan, int x, int y, int z) {
		String id = PlanWalker.id(plan.blocks().get(x, y, z));
		assertFalse(id.equals("dirt") || id.equals("grass_block") || id.equals("air"), "soft wall foot: " + id);
	}

	@Test
	void theLandOutsideTheWallIsOpenAndLevel() {
		everySeed(plan -> {
			BlockGrid g = plan.blocks();
			Box w = plan.walls();
			assertTrue(w.x0() >= 25 && w.z0() >= 25 && g.width - 1 - w.x1() >= 25 && g.depth - 1 - w.z1() >= 25);
			for (int x = 0; x < g.width; x++) {
				for (int z = 0; z < g.depth; z++) {
					for (int y = plan.surfaceY() + 1; plan.hasEscaped(x, z) && y < g.height; y++) {
						assertEquals(Blocks.AIR, g.get(x, y, z));
					}
				}
			}
		});
	}

	@Test
	void openGroundIsMarkedAndDoorwaysAreNot() {
		everySeed(plan -> {
			PlanWalker.Reach outdoors = PlanWalker.guardMob(plan, plan.rooms(RoomKind.GROUNDS).get(0).spots().get(0));
			PlanWalker.Reach indoors = reachedFromCell(plan);
			List<PrisonPlan.Room> grounds = plan.rooms(RoomKind.GROUNDS);
			indoors.stream().forEach(p -> assertTrue(grounds.stream().noneMatch(r -> r.interior().contains(p)),
					"public place marked as outdoors: " + p));
			outdoors.stream().filter(p -> !plan.hasEscaped(p.x(), p.z()) && isGround(plan, p.up(-1)))
					.forEach(p -> assertTrue(grounds.stream().anyMatch(r -> r.interior().contains(p)),
							"unmarked ground at " + p));
		});
	}

	private static boolean isGround(PrisonPlan plan, Pos p) {
		return PlanWalker.id(plan.blocks().get(p)).equals("grass_block");
	}

	@Test
	void theKeycardIsNotLyingInAPublicRoom() {
		everySeed(plan -> {
			PlanWalker.Reach reached = PlanWalker.player(plan, true, NO_TOOLS);
			plan.toolSpots().stream().filter(s -> s.tool() == Tool.GUARD_KEYCARD)
					.forEach(s -> assertFalse(canOpen(reached, s.container())));
		});
	}

	@Test
	void containersAreRealBlocks() {
		everySeed(plan -> plan.containers().forEach(c -> {
			String id = PlanWalker.id(plan.blocks().get(c.pos()));
			assertTrue(id.equals("barrel"), c + " is " + id);
		}));
	}

	@Test
	void doorsAndBedsAreComplete() {
		everySeed(plan -> {
			BlockGrid g = plan.blocks();
			Set<Pos> listed = new HashSet<>();
			for (PrisonPlan.Door door : plan.doors()) {
				listed.add(door.pos());
				assertTrue(g.get(door.pos()).contains("half=lower"), door + " has no lower half");
				assertTrue(g.get(door.pos().up(1)).contains("half=upper"), door + " has no upper half");
				assertFalse(g.isAir(door.pos().up(-1)), door + " floats");
			}
			forEachBlock(g, (p, state) -> {
				if (state.contains("half=lower") && PlanWalker.id(state).endsWith("_door")) {
					assertTrue(listed.contains(p), "unlisted door at " + p);
				}
				if (state.contains("part=foot")) {
					Side side = side(state);
					assertEquals(state.replace("foot", "head"), g.get(p.step(side, 1)), "bed without head at " + p);
				}
			});
		});
	}

	@Test
	void nothingFloats() {
		everySeed(plan -> {
			BlockGrid g = plan.blocks();
			Set<Pos> grounded = new HashSet<>();
			ArrayDeque<Pos> queue = new ArrayDeque<>();
			grounded.add(new Pos(0, 0, 0));
			queue.add(new Pos(0, 0, 0));
			while (!queue.isEmpty()) {
				Pos p = queue.poll();
				List<Pos> next = new ArrayList<>(List.of(p.up(1), p.up(-1)));
				for (Side s : Side.values()) {
					next.add(p.step(s, 1));
				}
				for (Pos n : next) {
					if (g.inside(n.x(), n.y(), n.z()) && !g.isAir(n) && grounded.add(n)) {
						queue.add(n);
					}
				}
			}
			forEachBlock(g, (p, state) -> {
				if (!state.equals(Blocks.AIR)) {
					assertTrue(grounded.contains(p), state + " floats at " + p);
				}
			});
		});
	}

	@Test
	void attachedBlocksHaveSomethingToHangOn() {
		everySeed(plan -> {
			BlockGrid g = plan.blocks();
			forEachBlock(g, (p, state) -> {
				switch (PlanWalker.id(state)) {
					case "lantern" -> assertTrue(full(g, p.up(1)), "lantern hangs on nothing at " + p);
					case "ladder", "alarm" -> assertTrue(full(g, p.step(side(state).opposite(), 1)),
							state + " has no wall at " + p);
					case "barrel", "prison_toilet", "cafeteria_table", "spruce_stairs", "lectern",
							"prison_bed", "brewing_stand", "anvil", "grindstone" ->
						assertFalse(g.isAir(p.up(-1)), state + " stands on nothing at " + p);
					default -> { }
				}
			});
		});
	}

	@Test
	void everyIndoorFloorIsLit() {
		everySeed(plan -> {
			int[][][] light = light(plan.blocks());
			PlanWalker.Reach reached = PlanWalker.guardMob(plan, plan.rooms(RoomKind.GUARD_ROOM).get(0).spots().get(0));
			for (PrisonPlan.Room room : plan.rooms()) {
				if (room.kind().staffOnly && room.kind() != RoomKind.GUARD_ROOM) {
					continue;
				}
				int needed = room.kind() == RoomKind.YARD ? 1 : 4;
				reached.stream().filter(room.interior()::contains).forEach(p ->
						assertTrue(light[p.x()][p.y()][p.z()] >= needed, room.kind() + " is dark at " + p));
			}
		});
	}

	private static int[][][] light(BlockGrid g) {
		int[][][] light = new int[g.width][g.height][g.depth];
		ArrayDeque<Pos> queue = new ArrayDeque<>();
		forEachBlock(g, (p, state) -> {
			String id = PlanWalker.id(state);
			if (id.equals("sea_lantern") || id.equals("lantern")) {
				light[p.x()][p.y()][p.z()] = 15;
				queue.add(p);
			}
		});
		while (!queue.isEmpty()) {
			Pos p = queue.poll();
			int next = light[p.x()][p.y()][p.z()] - 1;
			List<Pos> around = new ArrayList<>(List.of(p.up(1), p.up(-1)));
			for (Side s : Side.values()) {
				around.add(p.step(s, 1));
			}
			for (Pos n : around) {
				if (g.inside(n.x(), n.y(), n.z()) && !full(g, n) && light[n.x()][n.y()][n.z()] < next) {
					light[n.x()][n.y()][n.z()] = next;
					queue.add(n);
				}
			}
		}
		return light;
	}

	@Test
	void cellsAreFurnishedAlike() {
		everySeed(plan -> {
			for (PrisonPlan.Cell cell : plan.cells()) {
				Box in = plan.rooms().get(cell.room()).interior();
				Set<String> ids = new HashSet<>();
				for (int x = in.x0(); x <= in.x1(); x++) {
					for (int y = in.y0(); y <= in.y1(); y++) {
						for (int z = in.z0(); z <= in.z1(); z++) {
							ids.add(PlanWalker.id(plan.blocks().get(x, y, z)));
						}
					}
				}
				assertTrue(ids.containsAll(Set.of("prison_bed", "prison_toilet", "prison_sink", "lantern")), "" + ids);
			}
			plan.cells().subList(0, PrisonPlan.PLAYER_CELLS).forEach(c -> assertTrue(c.vented(), "no vent: " + c));
		});
	}

	private static boolean full(BlockGrid g, Pos p) {
		return switch (PlanWalker.id(g.get(p))) {
			case "prison_wall", "cracked_prison_wall", "prison_floor", "reinforced_concrete", "smooth_stone",
					"sea_lantern", "stone", "dirt", "grass_block", "stone_bricks", "mossy_stone_bricks",
					"cracked_stone_bricks", "polished_andesite", "white_concrete", "coarse_dirt",
					"gray_concrete" -> true;
			default -> false;
		};
	}

	private static Side side(String state) {
		int at = state.indexOf("facing=") + 7;
		int end = at;
		while (Character.isLetter(state.charAt(end))) {
			end++;
		}
		return Side.valueOf(state.substring(at, end).toUpperCase(java.util.Locale.ROOT));
	}

	private interface BlockCheck {
		void accept(Pos pos, String state);
	}

	private static void forEachBlock(BlockGrid g, BlockCheck check) {
		for (int y = 0; y < g.height; y++) {
			for (int z = 0; z < g.depth; z++) {
				for (int x = 0; x < g.width; x++) {
					check.accept(new Pos(x, y, z), g.get(x, y, z));
				}
			}
		}
	}
}
