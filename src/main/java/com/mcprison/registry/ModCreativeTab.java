package com.mcprison.registry;

import com.mcprison.MCPrison;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTab {
	public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MCPrison.id("prison"),
			FabricItemGroup.builder()
					.title(Component.translatable("itemGroup.mcprison.prison"))
					.icon(() -> new ItemStack(ModBlocks.CELL_BARS))
					.displayItems((params, output) -> ModItems.ALL.forEach(output::accept))
					.build());

	private ModCreativeTab() {
	}

	public static void init() {
	}
}
