package com.mcprison.game;

import com.mcprison.MCPrison;
import com.mcprison.entity.GuardEntity;
import com.mcprison.registry.ModSounds;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Connects the game to the server's events. */
public final class PrisonEvents {
	/** The only biome of the Prison Escape world type, which is how such a world is recognised. */
	public static final ResourceKey<Biome> PRISON_GROUNDS = ResourceKey.create(Registries.BIOME, MCPrison.id("prison_grounds"));

	/** First air block above the grass in that world type. */
	private static final int GROUND_LEVEL = 64;

	private PrisonEvents() {
	}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(PrisonEvents::onServerStarted);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PrisonGame.stop());
		ServerTickEvents.END_SERVER_TICK.register(server -> withGame(PrisonGame::tick));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> withGame(game -> game.onJoin(handler.player)));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> withGame(game -> game.onLeave(handler.player)));
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (!alive) {
				withGame(game -> game.onRespawn(newPlayer));
			}
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			if (player instanceof ServerPlayer serverPlayer) {
				explainTool(serverPlayer, level.getBlockState(pos), pos);
			}
			return InteractionResult.PASS;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer serverPlayer && entity instanceof GuardEntity) {
				withGame(game -> game.onAssault(serverPlayer));
			}
			return InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
				!(player instanceof ServerPlayer serverPlayer) || !BreakRules.applies(state, player, pos)
						|| breakWithTool(serverPlayer, state, pos));
	}

	private static void withGame(java.util.function.Consumer<PrisonGame> action) {
		PrisonGame game = PrisonGame.get();
		if (game != null) {
			action.accept(game);
		}
	}

	private static void onServerStarted(MinecraftServer server) {
		PrisonGame.start(server);
		ServerLevel level = server.overworld();
		boolean prisonWorld = level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream()
				.anyMatch(biome -> biome.is(PRISON_GROUNDS));
		if (prisonWorld) {
			PrisonGame.get().begin(new BlockPos(0, GROUND_LEVEL, 0));
		}
	}

	private static void explainTool(ServerPlayer player, BlockState state, BlockPos pos) {
		if (!BreakRules.applies(state, player, pos)) {
			return;
		}
		Item tool = BreakRules.toolFor(state);
		if (tool == null) {
			PrisonGame.hint(player, "message.mcprison.unbreakable");
		} else if (!player.getMainHandItem().is(tool)) {
			PrisonGame.hint(player, "message.mcprison.needs_tool", tool.getDescription());
		} else {
			player.level().playSound(null, pos, BreakRules.toolSound(tool), SoundSource.PLAYERS, 0.6F, 1.0F);
		}
	}

	/** Breaks the block without drops and wears the tool. Always returns false: vanilla has nothing left to do. */
	private static boolean breakWithTool(ServerPlayer player, BlockState state, BlockPos pos) {
		if (BreakRules.progress(state, player, pos) <= 0.0F) {
			return false;
		}
		ServerLevel level = player.serverLevel();
		level.levelEvent(player, 2001, pos, Block.getId(state));
		level.removeBlock(pos, false);
		level.playSound(null, pos, ModSounds.BLOCK_BREACH, SoundSource.BLOCKS, 0.8F, 1.0F);
		player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		withGame(game -> game.onBlockBroken(player, pos));
		return false;
	}
}
