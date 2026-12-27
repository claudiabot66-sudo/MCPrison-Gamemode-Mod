package com.mcprison.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Bars that also reach a prison door beside them. Plain iron bars only do so while the door stands open. */
public class PrisonBarsBlock extends IronBarsBlock {
	public PrisonBarsBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = super.getStateForPlacement(context);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			state = joinDoor(state, direction, context.getLevel().getBlockState(context.getClickedPos().relative(direction)));
		}
		return state;
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
			BlockPos pos, BlockPos neighbourPos) {
		return joinDoor(super.updateShape(state, direction, neighbour, level, pos, neighbourPos), direction, neighbour);
	}

	private static BlockState joinDoor(BlockState state, Direction direction, BlockState neighbour) {
		return direction.getAxis().isHorizontal() && neighbour.getBlock() instanceof PrisonDoorBlock
				? state.setValue(PROPERTY_BY_DIRECTION.get(direction), true) : state;
	}
}
