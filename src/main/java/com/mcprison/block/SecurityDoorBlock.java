package com.mcprison.block;

import com.mcprison.game.PrisonGame;
import com.mcprison.registry.ModItems;
import com.mcprison.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Opens for a guard keycard anywhere in the inventory, then shuts itself. */
public class SecurityDoorBlock extends PrisonDoorBlock {
	private static final int OPEN_TICKS = 60;

	public SecurityDoorBlock(Properties properties) {
		super(properties, ModSounds.SECURITY_DOOR_OPEN, ModSounds.SECURITY_DOOR_CLOSE);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer serverPlayer && !state.getValue(OPEN)) {
			ItemStack keycard = findKeycard(player);
			if (player.getAbilities().instabuild) {
				setDoorOpen(level, pos, true);
			} else if (!keycard.isEmpty()) {
				setDoorOpen(level, pos, true);
				keycard.hurtAndBreak(1, (ServerLevel) level, serverPlayer, item -> { });
			} else {
				level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.6F, 0.6F);
				PrisonGame.hint(serverPlayer, "message.mcprison.needs_keycard");
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	private static ItemStack findKeycard(Player player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(ModItems.GUARD_KEYCARD)) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	@Override
	protected void onOpened(Level level, BlockPos lower) {
		level.scheduleTick(lower, this, OPEN_TICKS);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) {
			level.scheduleTick(pos, this, 20);
			return;
		}
		setDoorOpen(level, pos, false);
	}
}
