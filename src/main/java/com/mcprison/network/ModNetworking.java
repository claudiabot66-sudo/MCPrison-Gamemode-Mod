package com.mcprison.network;

import com.mcprison.MCPrison;
import com.mcprison.game.PrisonGame;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class ModNetworking {
	/** Tells the client where the prison is, so it predicts block breaking the way the server decides it. */
	public record FootprintPayload(int minX, int minZ, int maxX, int maxZ) implements CustomPacketPayload {
		public static final Type<FootprintPayload> TYPE = new Type<>(MCPrison.id("footprint"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FootprintPayload> CODEC = StreamCodec.composite(
				ByteBufCodecs.INT, FootprintPayload::minX, ByteBufCodecs.INT, FootprintPayload::minZ,
				ByteBufCodecs.INT, FootprintPayload::maxX, ByteBufCodecs.INT, FootprintPayload::maxZ, FootprintPayload::new);

		@Override
		public Type<FootprintPayload> type() {
			return TYPE;
		}
	}

	/** Opens the escape screen. */
	public record EscapedPayload(int days, int timesCaught, int blocksBroken, int seconds) implements CustomPacketPayload {
		public static final Type<EscapedPayload> TYPE = new Type<>(MCPrison.id("escaped"));
		public static final StreamCodec<RegistryFriendlyByteBuf, EscapedPayload> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, EscapedPayload::days, ByteBufCodecs.VAR_INT, EscapedPayload::timesCaught,
				ByteBufCodecs.VAR_INT, EscapedPayload::blocksBroken, ByteBufCodecs.VAR_INT, EscapedPayload::seconds, EscapedPayload::new);

		@Override
		public Type<EscapedPayload> type() {
			return TYPE;
		}
	}

	/** An escaped player asks for a new prison. */
	public record NewSentencePayload() implements CustomPacketPayload {
		public static final Type<NewSentencePayload> TYPE = new Type<>(MCPrison.id("new_sentence"));
		public static final StreamCodec<RegistryFriendlyByteBuf, NewSentencePayload> CODEC = StreamCodec.unit(new NewSentencePayload());

		@Override
		public Type<NewSentencePayload> type() {
			return TYPE;
		}
	}

	private ModNetworking() {
	}

	public static void init() {
		PayloadTypeRegistry.playS2C().register(FootprintPayload.TYPE, FootprintPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(EscapedPayload.TYPE, EscapedPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(NewSentencePayload.TYPE, NewSentencePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(NewSentencePayload.TYPE, (payload, context) -> {
			PrisonGame game = PrisonGame.get();
			if (game != null) {
				game.requestNewSentence(context.player());
			}
		});
	}
}
