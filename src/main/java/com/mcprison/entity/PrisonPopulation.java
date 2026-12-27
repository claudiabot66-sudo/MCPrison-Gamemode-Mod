package com.mcprison.entity;

import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.registry.ModEntities;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Keeps one prisoner in every cell that is not a player's, and one guard on every patrol route. */
public final class PrisonPopulation {
	private PrisonPopulation() {
	}

	/** A prison was just generated: spawn its prisoners and guards. */
	public static void populate(ServerLevel level, PrisonLayout layout) {
		fill(level, layout, Set.of(), Set.of());
	}

	/** Every wake up: replace anyone who died since. */
	public static void replenish(ServerLevel level, PrisonLayout layout) {
		// Right after a world loads its mobs may still be missing; counting then would duplicate them.
		if (entitiesLoaded(level, layout.bounds())) {
			fill(level, layout, indices(level, layout, PrisonerEntity.class), indices(level, layout, GuardEntity.class));
		}
	}

	/** The players are leaving this prison for a new one: remove everyone in it. */
	public static void clear(ServerLevel level, PrisonLayout layout) {
		members(level, layout, PrisonMob.class).forEach(PrisonMob::discard);
	}

	private static void fill(ServerLevel level, PrisonLayout layout, Set<Integer> prisoners, Set<Integer> guards) {
		for (int i = 0; i < layout.cells().size() - PrisonLayout.PLAYER_CELLS; i++) {
			PrisonCell cell = PrisonView.cellOf(layout, i);
			if (cell != null && !prisoners.contains(i)) {
				spawn(ModEntities.PRISONER, level, cell.spawn(), cell.spawnYaw(), i);
			}
		}
		for (int i = 0; i < layout.patrols().size(); i++) {
			List<BlockPos> route = layout.patrols().get(i);
			if (!route.isEmpty() && !guards.contains(i)) {
				spawn(ModEntities.GUARD, level, route.getFirst(), 0.0F, i);
			}
		}
	}

	private static void spawn(EntityType<? extends PrisonMob> type, ServerLevel level, BlockPos pos, float yaw, int index) {
		PrisonMob mob = type.create(level);
		if (mob != null) {
			mob.assign(index);
			mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0F);
			mob.setYHeadRot(yaw);
			level.addFreshEntity(mob);
		}
	}

	private static Set<Integer> indices(ServerLevel level, PrisonLayout layout, Class<? extends PrisonMob> type) {
		Set<Integer> found = new HashSet<>();
		members(level, layout, type).forEach(mob -> found.add(mob.getIndex()));
		return found;
	}

	private static <T extends PrisonMob> List<? extends T> members(ServerLevel level, PrisonLayout layout, Class<T> type) {
		return level.getEntities(EntityTypeTest.forClass(type),
				mob -> mob.isAlive() && layout.distanceOutside(mob.blockPosition()) <= PrisonView.MAX_DISTANCE);
	}

	private static boolean entitiesLoaded(ServerLevel level, BoundingBox bounds) {
		for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
			for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
				if (!level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
					return false;
				}
			}
		}
		return true;
	}
}
