package com.mcprison.entity;

import com.mcprison.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Ground navigation that plans through doors the mob is allowed to open, and around furniture. */
public class PrisonNavigation extends GroundPathNavigation {
	public PrisonNavigation(PrisonMob mob, Level level) {
		super(mob, level);
		setCanOpenDoors(true);
		setCanPassDoors(true);
		setCanFloat(true);
		setMaxVisitedNodesMultiplier(4.0F);
	}

	@Override
	protected PathFinder createPathFinder(int maxVisitedNodes) {
		// Called from the super constructor, so the mob is read through the inherited field.
		this.nodeEvaluator = new DoorAwareEvaluator((PrisonMob) this.mob);
		this.nodeEvaluator.setCanPassDoors(true);
		return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
	}

	private static final class DoorAwareEvaluator extends WalkNodeEvaluator {
		private final PrisonMob prisonMob;

		private DoorAwareEvaluator(PrisonMob mob) {
			this.prisonMob = mob;
		}

		@Override
		public PathType getPathType(PathfindingContext context, int x, int y, int z) {
			PathType type = super.getPathType(context, x, y, z);
			if (type == PathType.WALKABLE && context.getBlockState(new BlockPos(x, y - 1, z)).is(ModTags.NOT_CLIMBED)) {
				return PathType.BLOCKED;
			}
			if (type != PathType.DOOR_WOOD_CLOSED && type != PathType.DOOR_IRON_CLOSED) {
				return type;
			}
			BlockPos pos = new BlockPos(x, y, z);
			boolean openable = context.getBlockState(pos).getBlock() instanceof DoorBlock
					&& prisonMob.mayOpenDoor(pos);
			return openable ? PathType.DOOR_WOOD_CLOSED : PathType.DOOR_IRON_CLOSED;
		}
	}
}
