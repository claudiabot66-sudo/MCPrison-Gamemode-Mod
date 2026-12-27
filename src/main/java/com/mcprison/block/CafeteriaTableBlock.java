package com.mcprison.block;

import com.mcprison.game.PrisonGame;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Serves one meal to each prisoner in each meal period. */
public class CafeteriaTableBlock extends Block {
	private static final VoxelShape SHAPE = Shapes.or(box(0, 13, 0, 16, 16, 16), box(6, 0, 6, 10, 13, 10));

	public CafeteriaTableBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	/** Mobs walk around it instead of trying to walk through. */
	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer serverPlayer) {
			PrisonGame game = PrisonGame.get();
			if (game != null) {
				game.serveMeal(serverPlayer);
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
