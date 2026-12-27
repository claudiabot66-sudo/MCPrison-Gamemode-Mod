package com.mcprison.entity.logic;

/** Notices when a walking mob stops getting anywhere and escalates what to do about it. */
public final class StuckDetector {
	public enum Action {
		NONE, REPATH, NUDGE, RELOCATE
	}

	static final int CHECK_INTERVAL = 20;
	static final double MIN_PROGRESS = 0.6;

	private double lastX;
	private double lastY;
	private double lastZ;
	private int ticks;
	private int failedChecks;
	private boolean started;

	/** Call once per tick while the mob wants to be somewhere else. */
	public Action tick(double x, double y, double z) {
		if (!started) {
			started = true;
			remember(x, y, z);
			return Action.NONE;
		}
		if (++ticks < CHECK_INTERVAL) {
			return Action.NONE;
		}
		ticks = 0;
		double dx = x - lastX;
		double dy = y - lastY;
		double dz = z - lastZ;
		remember(x, y, z);
		if (dx * dx + dy * dy + dz * dz >= MIN_PROGRESS * MIN_PROGRESS) {
			failedChecks = 0;
			return Action.NONE;
		}
		failedChecks++;
		if (failedChecks <= 2) {
			return Action.REPATH;
		}
		return failedChecks <= 5 ? Action.NUDGE : Action.RELOCATE;
	}

	public void reset() {
		started = false;
		ticks = 0;
		failedChecks = 0;
	}

	private void remember(double x, double y, double z) {
		lastX = x;
		lastY = y;
		lastZ = z;
	}
}
