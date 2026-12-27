package com.mcprison.worldgen;

import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonGenerator;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.PrisonRoom;
import com.mcprison.prison.RoomType;
import com.mcprison.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Placeholder: a tiny fixed prison for testing the rules. The generator thread owns this class. */
public class ProceduralPrisonGenerator implements PrisonGenerator {
	@Override
	public PrisonLayout generate(ServerLevel level, BlockPos origin, long seed) {
		BoundingBox bounds = new BoundingBox(origin.getX() - 12, origin.getY() - 1, origin.getZ() - 12,
				origin.getX() + 12, origin.getY() + 4, origin.getZ() + 12);
		for (BlockPos pos : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ())) {
			boolean wall = pos.getX() == bounds.minX() || pos.getX() == bounds.maxX() || pos.getZ() == bounds.minZ() || pos.getZ() == bounds.maxZ();
			Block block = pos.getY() == bounds.minY() ? ModBlocks.PRISON_FLOOR : wall ? ModBlocks.PRISON_WALL : Blocks.AIR;
			level.setBlock(pos, block.defaultBlockState(), 2);
		}
		// One cell in the north west corner, its door facing south.
		BlockPos corner = new BlockPos(bounds.minX() + 1, origin.getY(), bounds.minZ() + 1);
		for (int y = 0; y < 4; y++) {
			for (int i = 0; i <= 3; i++) {
				level.setBlock(corner.offset(3, y, i), ModBlocks.CRACKED_PRISON_WALL.defaultBlockState(), 2);
				level.setBlock(corner.offset(i, y, 3), ModBlocks.CELL_BARS.defaultBlockState(), 3);
			}
		}
		BlockState bed = ModBlocks.PRISON_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
		level.setBlock(corner.south(), bed.setValue(BedBlock.PART, BedPart.FOOT), 18);
		level.setBlock(corner, bed.setValue(BedBlock.PART, BedPart.HEAD), 18);
		BlockPos door = corner.offset(1, 0, 3);
		BlockState doorState = ModBlocks.CELL_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
		level.setBlock(door, doorState, 18);
		level.setBlock(door.above(), doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
		PrisonCell cell = new PrisonCell(0, BoundingBox.fromCorners(corner, corner.offset(2, 3, 2)), corner, corner.offset(1, 0, 1), 0.0F, door);
		PrisonRoom yard = new PrisonRoom(RoomType.YARD, BoundingBox.fromCorners(origin, origin.offset(10, 3, 10)), List.of(origin.offset(5, 0, 5)));
		PrisonRoom cafeteria = new PrisonRoom(RoomType.CAFETERIA, BoundingBox.fromCorners(origin.offset(1, 0, -10), origin.offset(10, 3, -1)),
				List.of(origin.offset(5, 0, -5)));
		return new PrisonLayout(seed, origin, bounds, List.of(yard, cafeteria), List.of(cell), List.of(),
				List.of(List.of(origin, origin.offset(5, 0, 5))), List.of(), List.of());
	}
}
