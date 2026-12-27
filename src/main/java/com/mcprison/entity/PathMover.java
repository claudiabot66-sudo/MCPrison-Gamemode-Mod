package com.mcprison.entity;

import com.mcprison.entity.logic.StuckDetector;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Walks a mob to a block position and recovers when it gets stuck on the way. */
final class PathMover {
	private static final int REPATH_INTERVAL = 10;
	private static final double UNSEEN_DISTANCE_SQR = 48.0 * 48.0;

	private final PrisonMob mob;
	private final StuckDetector stuck = new StuckDetector();
	@Nullable
	private BlockPos destination;
	private int repathCooldown;

	PathMover(PrisonMob mob) {
		this.mob = mob;
	}

	/**
	 * Keeps walking towards {@code target}. Call every tick.
	 *
	 * @param mayRelocate whether a mob that is hopelessly stuck, and that no player can see, may be
	 *                    put at its destination
	 * @return true once the mob is within {@code reach} blocks of the target
	 */
	boolean moveTo(BlockPos target, double speed, double reach, boolean mayRelocate) {
		if (isAt(target, reach)) {
			stop();
			return true;
		}
		if (repathCooldown > 0) {
			repathCooldown--;
		}
		if (!target.equals(destination)) {
			if (destination == null || destination.distManhattan(target) > 3) {
				stuck.reset();
			}
			destination = target.immutable();
			if (repathCooldown <= 0 || mob.getNavigation().isDone()) {
				repath(speed);
			}
		} else if (mob.getNavigation().isDone() && repathCooldown <= 0) {
			repath(speed);
		}
		mob.getNavigation().setSpeedModifier(speed);

		switch (stuck.tick(mob.getX(), mob.getY(), mob.getZ())) {
			case NONE -> {
			}
			case REPATH -> repath(speed);
			case NUDGE -> {
				nudge();
				repath(speed);
			}
			case RELOCATE -> {
				if (mayRelocate && !isWatched(target)) {
					relocate(target);
				} else {
					repath(speed);
				}
			}
		}
		return false;
	}

	void stop() {
		destination = null;
		repathCooldown = 0;
		stuck.reset();
		mob.getNavigation().stop();
	}

	private boolean isAt(BlockPos target, double reach) {
		double dx = mob.getX() - (target.getX() + 0.5);
		double dz = mob.getZ() - (target.getZ() + 0.5);
		return dx * dx + dz * dz <= reach * reach && Math.abs(mob.getY() - target.getY()) < 1.5;
	}

	private void repath(double speed) {
		if (destination == null) {
			return;
		}
		repathCooldown = REPATH_INTERVAL;
		mob.getNavigation().moveTo(mob.getNavigation().createPath(destination, 0), speed);
	}

	/** Steps back to the middle of the block, which frees mobs caught on a door frame or corner. */
	private void nudge() {
		Vec3 centre = Vec3.atBottomCenterOf(mob.blockPosition());
		Vec3 push = new Vec3(centre.x - mob.getX(), 0.0, centre.z - mob.getZ()).scale(0.4);
		mob.setDeltaMovement(mob.getDeltaMovement().add(push));
		mob.hasImpulse = true;
	}

	private void relocate(BlockPos target) {
		debugStuck(target);
		mob.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, mob.getYRot(), 0.0F);
		stop();
	}

	private boolean isWatched(BlockPos target) {
		Vec3 arrival = Vec3.atCenterOf(target);
		for (ServerPlayer player : ((ServerLevel) mob.level()).players()) {
			if (player.isSpectator()) {
				continue;
			}
			boolean near = player.distanceToSqr(mob) < UNSEEN_DISTANCE_SQR && mob.canSee(player);
			if (near || player.distanceToSqr(arrival) < 16.0 * 16.0) {
				return true;
			}
		}
		return false;
	}

	private void debugStuck(BlockPos target) {
		net.minecraft.world.level.pathfinder.Path p = mob.getNavigation().createPath(target, 0);
		StringBuilder b = new StringBuilder("[stuck] " + mob.getType().toShortString() + mob.getIndex() + " pos=" + mob.position()
				+ " ground=" + mob.onGround() + " free=" + mob.level().noCollision(mob) + " target=" + target.toShortString());
		if (p == null) {
			b.append(" path=null");
		} else {
			b.append(" reach=" + p.canReach() + " nodes=" + p.getNodeCount() + " end=" + (p.getEndNode() == null ? null : p.getEndNode().asBlockPos().toShortString()) + " next=");
			for (int i = 0; i < Math.min(5, p.getNodeCount()); i++) {
				b.append(p.getNode(i).asBlockPos().toShortString()).append(p.getNode(i).type).append(" | ");
			}
		}
		System.out.println(b);
		BlockPos c = mob.blockPosition();
		for (int y = 0; y < 2; y++) {
			for (int z = -2; z <= 2; z++) {
				StringBuilder r = new StringBuilder("[stuck]   y" + y + " ");
				for (int x = -2; x <= 2; x++) {
					String n = mob.level().getBlockState(c.offset(x, y, z)).toString().replace("Block{mcprison:", "").replace("Block{minecraft:", "");
					r.append(String.format("%-44s", n.length() > 43 ? n.substring(0, 43) : n));
				}
				System.out.println(r);
			}
		}
	}
}
