package com.mcprison.mixin;

import com.mcprison.game.BreakRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Shadow
	protected abstract BlockState asState();

	@Inject(method = "getDestroyProgress", at = @At("HEAD"), cancellable = true)
	private void mcprison$useToolRules(Player player, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		BlockState state = this.asState();
		if (BreakRules.applies(state, player, pos)) {
			cir.setReturnValue(BreakRules.progress(state, player, pos));
		}
	}
}
