package com.mcprison;

import com.mcprison.game.PrisonCommands;
import com.mcprison.game.PrisonEvents;
import com.mcprison.network.ModNetworking;
import com.mcprison.registry.ModBlocks;
import com.mcprison.registry.ModCreativeTab;
import com.mcprison.registry.ModEntities;
import com.mcprison.registry.ModItems;
import com.mcprison.registry.ModSounds;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MCPrison implements ModInitializer {
	public static final String MOD_ID = "mcprison";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModSounds.init();
		ModBlocks.init();
		ModItems.init();
		ModEntities.init();
		ModCreativeTab.init();
		ModNetworking.init();
		PrisonEvents.init();
		PrisonCommands.init();
	}
}
