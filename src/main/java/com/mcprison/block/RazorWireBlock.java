package com.mcprison.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Cuts any player who climbs into it. */
public class RazorWireBlock extends PrisonBarsBlock {
	public RazorWireBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
		if (!level.isClientSide && entity instanceof Player) {
			entity.hurt(level.damageSources().cactus(), 2.0F);
		}
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (!level.isClientSide && entity instanceof Player) {
			entity.hurt(level.damageSources().cactus(), 2.0F);
		}
	}
}
