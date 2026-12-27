package com.mcprison.block;

import com.mcprison.game.PrisonGame;
import com.mcprison.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Unlocked by day. At lights out and in a lockdown it only opens from outside the cell. */
public class CellDoorBlock extends PrisonDoorBlock {
	public CellDoorBlock(Properties properties) {
		super(properties, ModSounds.CELL_DOOR_OPEN, ModSounds.CELL_DOOR_CLOSE);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer serverPlayer) {
			PrisonGame game = PrisonGame.get();
			if (game == null || game.canUseCellDoor(serverPlayer)) {
				setDoorOpen(level, pos, !state.getValue(OPEN));
			} else {
				level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 0.8F, 0.7F);
				PrisonGame.hint(serverPlayer, "message.mcprison.door_locked");
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
