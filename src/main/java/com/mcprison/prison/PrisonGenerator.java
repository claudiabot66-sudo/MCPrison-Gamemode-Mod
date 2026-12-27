package com.mcprison.prison;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

@FunctionalInterface
public interface PrisonGenerator {
	/**
	 * Builds a prison and describes it. Runs on the server thread, before anyone is inside.
	 *
	 * @param origin centre of the prison, at the first air block above the ground
	 * @param seed   the same seed must give the same prison
	 */
	PrisonLayout generate(ServerLevel level, BlockPos origin, long seed);
}
