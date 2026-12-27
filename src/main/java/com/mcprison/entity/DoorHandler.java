package com.mcprison.entity;

import com.mcprison.block.PrisonDoorBlock;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/**
 * Opens the doors on a mob's path as it reaches them and shuts them again behind it. Only doors this
 * mob opened are ever closed, so doors opened by players or by the schedule keep their state.
 */
final class DoorHandler {
	private static final double OPEN_DISTANCE_SQR = 1.8 * 1.8;
	private static final double CLOSE_DISTANCE_SQR = 1.1 * 1.1;
	private static final int NODES_AHEAD = 3;
	private static final String TAG = "OpenedDoors";

	private final PrisonMob mob;
	private final List<BlockPos> opened = new ArrayList<>();

	DoorHandler(PrisonMob mob) {
		this.mob = mob;
	}

	void tick() {
		openDoorsAhead();
		closeDoorsBehind();
	}

	private void openDoorsAhead() {
		// The schedule can shut a door on a mob that is halfway through it.
		openIfShut(mob.blockPosition());
		Path path = mob.getNavigation().getPath();
		if (path == null || path.isDone()) {
			return;
		}
		int last = Math.min(path.getNextNodeIndex() + NODES_AHEAD, path.getNodeCount());
		for (int i = path.getNextNodeIndex(); i < last; i++) {
			BlockPos pos = path.getNode(i).asBlockPos();
			if (mob.distanceToSqr(pos.getX() + 0.5, mob.getY(), pos.getZ() + 0.5) <= OPEN_DISTANCE_SQR) {
				openIfShut(pos);
			}
		}
	}

	private void openIfShut(BlockPos pos) {
		BlockState state = mob.level().getBlockState(pos);
		if (state.getBlock() instanceof DoorBlock door && !door.isOpen(state) && mob.mayOpenDoor(pos)) {
			setOpen(state, pos, true);
			BlockPos lower = lowerHalf(state, pos);
			if (!opened.contains(lower)) {
				opened.add(lower);
			}
		}
	}

	private void closeDoorsBehind() {
		Level level = mob.level();
		for (Iterator<BlockPos> it = opened.iterator(); it.hasNext();) {
			BlockPos pos = it.next();
			if (!level.isLoaded(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (!(state.getBlock() instanceof DoorBlock door) || !door.isOpen(state)) {
				it.remove();
				continue;
			}
			PrisonView prison = mob.prison();
			if (prison != null && prison.staysOpen(pos)) {
				it.remove();
				continue;
			}
			boolean clear = !isAhead(pos) && mob.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > CLOSE_DISTANCE_SQR
					&& level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.2, 0.0, 0.2)).isEmpty();
			if (clear) {
				setOpen(state, pos, false);
				it.remove();
			}
		}
	}

	/** Opening happens a little way off, so a door still to be walked through must not be shut again. */
	private boolean isAhead(BlockPos lower) {
		Path path = mob.getNavigation().getPath();
		if (path == null || path.isDone()) {
			return false;
		}
		int last = Math.min(path.getNextNodeIndex() + NODES_AHEAD, path.getNodeCount());
		for (int i = path.getNextNodeIndex(); i < last; i++) {
			if (path.getNode(i).asBlockPos().equals(lower)) {
				return true;
			}
		}
		return false;
	}

	private void setOpen(BlockState state, BlockPos pos, boolean open) {
		if (state.getBlock() instanceof PrisonDoorBlock) {
			PrisonDoorBlock.setDoorOpen(mob.level(), pos, open);
		} else if (state.getBlock() instanceof DoorBlock door) {
			door.setOpen(mob, mob.level(), state, pos, open);
		}
	}

	private static BlockPos lowerHalf(BlockState state, BlockPos pos) {
		return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.immutable();
	}

	void save(CompoundTag tag) {
		tag.putLongArray(TAG, opened.stream().mapToLong(BlockPos::asLong).toArray());
	}

	void load(CompoundTag tag) {
		opened.clear();
		for (long packed : tag.getLongArray(TAG)) {
			opened.add(BlockPos.of(packed));
		}
	}
}
