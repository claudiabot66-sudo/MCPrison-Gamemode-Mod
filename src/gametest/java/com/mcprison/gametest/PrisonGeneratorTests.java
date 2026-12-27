package com.mcprison.gametest;

import com.mcprison.block.PrisonDoorBlock;
import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.PrisonRoom;
import com.mcprison.prison.RoomType;
import com.mcprison.registry.ModBlocks;
import com.mcprison.worldgen.ProceduralPrisonGenerator;
import com.mcprison.worldgen.plan.PrisonPlanner;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.pathfinder.Path;

/** Builds whole prisons in a real level, far from the other tests. */
public class PrisonGeneratorTests implements FabricGameTest {
	private static PrisonLayout build(ServerLevel level, int slot, long seed) {
		BlockPos origin = new BlockPos(4096, 64, 4096 + slot * 512);
		long start = System.nanoTime();
		PrisonLayout layout = new ProceduralPrisonGenerator().generate(level, origin, seed);
		System.out.printf("Prison %d built in %d ms%n", seed, (System.nanoTime() - start) / 1_000_000);
		return layout;
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void everyPlannedBlockStateExists(GameTestHelper helper) {
		for (long seed = 0; seed < 100; seed++) {
			ProceduralPrisonGenerator.parsePalette(helper.getLevel().holderLookup(Registries.BLOCK),
					PrisonPlanner.plan(seed).blocks().palette());
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1200)
	public void layoutMatchesTheBlocks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PrisonLayout layout = build(level, 0, 11);
		for (PrisonCell cell : layout.cells()) {
			BlockState bed = level.getBlockState(cell.bed());
			helper.assertTrue(bed.is(ModBlocks.PRISON_BED) && bed.getValue(BedBlock.PART) == BedPart.HEAD, "no bed head: " + cell);
			helper.assertTrue(level.getBlockState(cell.door()).is(ModBlocks.CELL_DOOR), "no door: " + cell);
			helper.assertTrue(level.getBlockState(cell.spawn()).isAir(), "spawn blocked: " + cell);
		}
		layout.securityDoors().forEach(p ->
				helper.assertTrue(level.getBlockState(p).is(ModBlocks.SECURITY_DOOR), "no security door at " + p));
		layout.alarms().forEach(p -> helper.assertTrue(level.getBlockState(p).is(ModBlocks.ALARM), "no alarm at " + p));
		helper.assertTrue(!layout.alarms().isEmpty() && !layout.searchlights().isEmpty(), "nothing to light up");
		layout.searchlights().forEach(p ->
				helper.assertTrue(level.getBlockState(p).is(ModBlocks.SEARCHLIGHT), "no searchlight at " + p));
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1200)
	public void mobsFindTheirWay(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		List<PrisonLayout> layouts = List.of(build(level, 1, 100), build(level, 2, 101), build(level, 3, 102));
		layouts.forEach(layout -> keepLoaded(level, layout, true));
		helper.startSequence().thenIdle(5).thenExecute(() -> {
			layouts.forEach(layout -> checkPaths(helper, level, layout));
			layouts.forEach(layout -> keepLoaded(level, layout, false));
		}).thenSucceed();
	}

	private static void keepLoaded(ServerLevel level, PrisonLayout layout, boolean loaded) {
		for (int x = layout.bounds().minX() >> 4; x <= layout.bounds().maxX() >> 4; x++) {
			for (int z = layout.bounds().minZ() >> 4; z <= layout.bounds().maxZ() >> 4; z++) {
				level.setChunkForced(x, z, loaded);
			}
		}
	}

	private static void checkPaths(GameTestHelper helper, ServerLevel level, PrisonLayout layout) {
		layout.cells().forEach(cell -> PrisonDoorBlock.setDoorOpen(level, cell.door(), true));
		BlockPos corridor = layout.rooms(RoomType.CORRIDOR).getFirst().spots().getFirst();
		for (PrisonCell cell : layout.cells()) {
			assertPath(helper, level, cell.spawn(), corridor, "cell " + cell.id());
			assertPath(helper, level, corridor, cell.spawn(), "back to cell " + cell.id());
		}
		Set<RoomType> shared = Set.of(RoomType.YARD, RoomType.CAFETERIA, RoomType.WORKSHOP, RoomType.SHOWERS,
				RoomType.LIBRARY, RoomType.INFIRMARY, RoomType.KITCHEN, RoomType.STORAGE, RoomType.CELL_BLOCK);
		for (PrisonRoom room : layout.rooms()) {
			if (shared.contains(room.type())) {
				room.spots().forEach(spot -> assertPath(helper, level, corridor, spot, room.type().toString()));
			}
		}
		layout.securityDoors().forEach(door -> PrisonDoorBlock.setDoorOpen(level, door, true));
		for (List<BlockPos> patrol : layout.patrols()) {
			BlockPos from = patrol.getLast();
			for (BlockPos point : patrol) {
				assertPath(helper, level, from, point, "patrol");
				from = point;
			}
		}
		assertPath(helper, level, corridor, layout.rooms(RoomType.GATE).getFirst().spots().getFirst(), "gate");
		assertPath(helper, level, corridor, layout.rooms(RoomType.GUARD_ROOM).getFirst().spots().getFirst(), "guard room");
		for (PrisonRoom grounds : layout.rooms(RoomType.PERIMETER)) {
			BlockPos post = grounds.spots().get(grounds.spots().size() / 2);
			assertPath(helper, level, corridor, post, "grounds");
		}
	}

	/** A walker must not be led through a vent that it cannot fit through. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void ventsAreNotAWayThroughForMobs(GameTestHelper helper) {
		helper.assertFalse(ModBlocks.VENT_COVER.defaultBlockState()
				.setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, true)
				.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND), "vent looks walkable");
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1200)
	public void barsAndFencesConnect(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PrisonLayout layout = build(level, 4, 7);
		int loose = 0;
		for (BlockPos pos : BlockPos.betweenClosed(layout.bounds().minX(), layout.origin().getY(), layout.bounds().minZ(),
				layout.bounds().maxX(), layout.origin().getY() + 3, layout.bounds().maxZ())) {
			BlockState state = level.getBlockState(pos);
			if (state.is(ModBlocks.CHAIN_LINK_FENCE) || state.is(ModBlocks.CELL_BARS)) {
				boolean joined = Direction.Plane.HORIZONTAL.stream().anyMatch(d ->
						state.getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d)));
				loose += joined ? 0 : 1;
			}
		}
		helper.assertTrue(loose == 0, loose + " bars or fences stand alone");
		helper.succeed();
	}

	private static void assertPath(GameTestHelper helper, ServerLevel level, BlockPos from, BlockPos to, String what) {
		if (from.equals(to)) {
			return;
		}
		Zombie walker = new Zombie(EntityType.ZOMBIE, level);
		walker.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(256);
		walker.moveTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
		walker.setOnGround(true);
		GroundPathNavigation navigation = (GroundPathNavigation) walker.getNavigation();
		// The node budget was fixed from the default follow range when the zombie was made.
		navigation.setMaxVisitedNodesMultiplier(32);
		Path path = navigation.createPath(to, 0);
		helper.assertTrue(path != null && path.canReach(), "no path (" + what + ") from " + from + " to " + to
				+ ", got as far as " + (path == null ? "nothing" : path.getEndNode() + " in " + path.getNodeCount() + " steps"));
	}
}
