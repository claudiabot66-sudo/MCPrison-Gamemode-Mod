package com.mcprison.entity;

import com.mcprison.prison.PrisonLayout;
import net.minecraft.server.level.ServerLevel;

/** Placeholder: the mobs thread owns this class. Called by PrisonGame at the moments named below. */
public final class PrisonPopulation {
	private PrisonPopulation() {
	}

	/** A prison was just generated: spawn its prisoners and guards. */
	public static void populate(ServerLevel level, PrisonLayout layout) {
	}

	/** Every wake up: replace anyone who died since. */
	public static void replenish(ServerLevel level, PrisonLayout layout) {
	}

	/** The players are leaving this prison for a new one: remove everyone in it. */
	public static void clear(ServerLevel level, PrisonLayout layout) {
	}
}
