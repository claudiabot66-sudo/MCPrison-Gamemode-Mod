package com.mcprison.block;

import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.pathfinder.PathComputationType;

/** Screwed shut: it never swings open, it has to be unscrewed. */
public class VentCoverBlock extends TrapDoorBlock {
	public VentCoverBlock(Properties properties) {
		super(BlockSetType.IRON, properties);
	}

	/** Upright covers have the "open" shape, which would otherwise look like a gap to mobs. */
	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}
}
