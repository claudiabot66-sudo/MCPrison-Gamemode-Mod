package com.mcprison.game;

import net.minecraft.core.BlockPos;

/** The last block a player broke in the prison, so guards can investigate the noise. */
public record Crime(BlockPos pos, long gameTime) {
}
