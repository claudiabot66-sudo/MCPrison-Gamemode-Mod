package com.mcprison.gametest;

import com.mcprison.registry.ModBlocks;
import com.mcprison.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

public class PrisonGameTests implements FabricGameTest {
	private static float speed(GameTestHelper helper, Block block, Item tool) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, block);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
		return helper.getBlockState(pos).getDestroyProgress(player, helper.getLevel(), helper.absolutePos(pos));
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void prisonBlocksOnlyYieldToTheirTool(GameTestHelper helper) {
		helper.assertTrue(speed(helper, ModBlocks.PRISON_WALL, net.minecraft.world.item.Items.NETHERITE_PICKAXE) == 0, "wall broke to a netherite pickaxe");
		helper.assertTrue(speed(helper, ModBlocks.PRISON_WALL, ModItems.MAKESHIFT_PICKAXE) > 0, "wall resisted its tool");
		helper.assertTrue(speed(helper, ModBlocks.VENT_COVER, ModItems.SPOON) == 0, "vent broke to a spoon");
		helper.assertTrue(speed(helper, ModBlocks.VENT_COVER, ModItems.SCREWDRIVER) > 0, "vent resisted its tool");
		helper.assertTrue(speed(helper, ModBlocks.CELL_BARS, ModItems.FILE) > 0, "bars resisted their tool");
		helper.assertTrue(speed(helper, ModBlocks.RAZOR_WIRE, ModItems.WIRE_CUTTERS) > 0, "razor wire resisted its tool");
		helper.assertTrue(speed(helper, ModBlocks.CRACKED_PRISON_WALL, ModItems.SPOON) > 0, "cracked wall resisted its tool");
		helper.succeed();
	}
}
