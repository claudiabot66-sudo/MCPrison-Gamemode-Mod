package com.mcprison.game;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Answers "is this position in the prison?" on both sides. The client is told the footprint by the server. */
public final class PrisonArea {
	public record Footprint(int minX, int minZ, int maxX, int maxZ) {
		public boolean contains(BlockPos pos) {
			return pos.getX() >= this.minX && pos.getX() <= this.maxX && pos.getZ() >= this.minZ && pos.getZ() <= this.maxZ;
		}
	}

	private static volatile Footprint client;

	private PrisonArea() {
	}

	public static void setClient(Footprint footprint) {
		client = footprint;
	}

	public static boolean contains(Level level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD) {
			return false;
		}
		if (level.isClientSide) {
			Footprint footprint = client;
			return footprint != null && footprint.contains(pos);
		}
		PrisonGame game = PrisonGame.get();
		return game != null && game.layout() != null && game.layout().inFootprint(pos);
	}
}
