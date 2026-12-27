package com.mcprison.client;

import com.mcprison.client.entity.PrisonEntityRenderers;
import com.mcprison.game.PrisonArea;
import com.mcprison.network.ModNetworking;
import com.mcprison.registry.ModBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.RenderType;

public class MCPrisonClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(), ModBlocks.CELL_BARS, ModBlocks.CELL_DOOR, ModBlocks.SECURITY_DOOR,
				ModBlocks.VENT_COVER, ModBlocks.CHAIN_LINK_FENCE, ModBlocks.RAZOR_WIRE);

		PrisonEntityRenderers.init();

		ClientPlayNetworking.registerGlobalReceiver(ModNetworking.FootprintPayload.TYPE, (payload, context) ->
				PrisonArea.setClient(new PrisonArea.Footprint(payload.minX(), payload.minZ(), payload.maxX(), payload.maxZ())));
		ClientPlayNetworking.registerGlobalReceiver(ModNetworking.EscapedPayload.TYPE, (payload, context) ->
				context.client().setScreen(new EscapedScreen(payload)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PrisonArea.setClient(null));
	}
}
