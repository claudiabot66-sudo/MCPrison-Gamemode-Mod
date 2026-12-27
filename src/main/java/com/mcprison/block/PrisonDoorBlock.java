package com.mcprison.block;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Shared door behaviour: opened by the game, by guards or by its own use rule, never by redstone. */
public abstract class PrisonDoorBlock extends DoorBlock {
	private final SoundEvent openSound;
	private final SoundEvent closeSound;

	protected PrisonDoorBlock(Properties properties, SoundEvent openSound, SoundEvent closeSound) {
		super(BlockSetType.IRON, properties);
		this.openSound = openSound;
		this.closeSound = closeSound;
	}

	/** Opens or closes the door whose lower or upper half is at {@code pos}. Safe to call on any block. */
	public static void setDoorOpen(Level level, BlockPos pos, boolean open) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof PrisonDoorBlock door) || state.getValue(OPEN) == open) {
			return;
		}
		BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
		BlockState lowerState = level.getBlockState(lower);
		if (!lowerState.is(door)) {
			return;
		}
		// The upper half copies the lower one through its shape update.
		level.setBlock(lower, lowerState.setValue(OPEN, open), 10);
		level.playSound(null, lower, open ? door.openSound : door.closeSound, SoundSource.BLOCKS, 0.8F,
				0.95F + level.random.nextFloat() * 0.1F);
		if (open) {
			door.onOpened(level, lower);
		}
	}

	protected void onOpened(Level level, BlockPos lower) {
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
			BlockPos from, boolean moved) {
	}
}
