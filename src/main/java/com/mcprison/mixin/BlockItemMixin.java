package com.mcprison.mixin;

import com.mcprison.game.PrisonArea;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prisoners cannot build inside the prison, or they would simply pillar over the wall. */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void mcprison$noBuilding(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
		Player player = context.getPlayer();
		if (player != null && !player.getAbilities().instabuild && PrisonArea.contains(context.getLevel(), context.getClickedPos())) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
