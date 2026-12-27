package com.mcprison.block;

import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.BlockSetType;

/** Screwed shut: it never swings open, it has to be unscrewed. */
public class VentCoverBlock extends TrapDoorBlock {
	public VentCoverBlock(Properties properties) {
		super(BlockSetType.IRON, properties);
	}
}
