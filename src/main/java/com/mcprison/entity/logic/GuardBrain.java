package com.mcprison.entity.logic;

/**
 * Decides what a guard is doing. Holds no Minecraft types so that it can be unit tested.
 *
 * <p>Ordinary offences only ever move a single guard between modes. {@link Mode#LOCKDOWN} is entered
 * solely because the prison reports a lockdown; nothing in here can start one.
 */
public final class GuardBrain {
	public enum Mode {
		PATROL, INVESTIGATE, CHASE, SEARCH, LOCKDOWN;

		private static final Mode[] VALUES = values();

		public static Mode byId(int id) {
			return id >= 0 && id < VALUES.length ? VALUES[id] : PATROL;
		}

		public boolean isAlert() {
			return this == CHASE || this == SEARCH || this == LOCKDOWN;
		}
	}

	/**
	 * What the guard perceives this tick.
	 *
	 * @param visible   the suspect is inside the guard's view cone with a clear line of sight
	 * @param offending the suspect is out of bounds or has recently committed a crime
	 * @param noise     a crime was committed within earshot since the last tick
	 * @param arrived   the guard has reached the place it was heading for
	 */
	public record Senses(boolean visible, double distance, boolean offending, boolean sneaking,
						 boolean lockdown, boolean noise, boolean arrived) {
	}

	public static final float MAX_SUSPICION = 100.0F;
	public static final float INVESTIGATE_AT = 40.0F;
	public static final double SIGHT_RANGE = 20.0;
	public static final double LOCKDOWN_SIGHT_RANGE = 32.0;
	public static final double POINT_BLANK = 3.5;
	static final int LOSE_SIGHT_TICKS = 60;
	static final int SEARCH_TICKS = 160;
	static final int INVESTIGATE_LINGER_TICKS = 60;
	static final int INVESTIGATE_TIMEOUT_TICKS = 400;

	private Mode mode = Mode.PATROL;
	private float suspicion;
	private int ticksInMode;
	private int ticksUnseen;
	private int lingerTicks;

	public Mode mode() {
		return mode;
	}

	public float suspicion() {
		return suspicion;
	}

	public static double sightRange(boolean lockdown) {
		return lockdown ? LOCKDOWN_SIGHT_RANGE : SIGHT_RANGE;
	}

	public Mode tick(Senses senses) {
		ticksInMode++;
		updateSuspicion(senses);

		switch (mode) {
			case PATROL, LOCKDOWN -> {
				if (suspicion >= MAX_SUSPICION) {
					enter(Mode.CHASE);
				} else if (senses.noise() || suspicion >= INVESTIGATE_AT) {
					enter(Mode.INVESTIGATE);
				} else if (senses.lockdown() != (mode == Mode.LOCKDOWN)) {
					enter(resting(senses));
				}
			}
			case INVESTIGATE -> {
				if (suspicion >= MAX_SUSPICION) {
					enter(Mode.CHASE);
				} else if (senses.noise()) {
					enter(Mode.INVESTIGATE);
				} else {
					lingerTicks = senses.arrived() ? lingerTicks + 1 : 0;
					if (lingerTicks > INVESTIGATE_LINGER_TICKS || ticksInMode > INVESTIGATE_TIMEOUT_TICKS) {
						suspicion = 0.0F;
						enter(resting(senses));
					}
				}
			}
			case CHASE -> {
				ticksUnseen = senses.visible() ? 0 : ticksUnseen + 1;
				if (ticksUnseen > LOSE_SIGHT_TICKS) {
					enter(Mode.SEARCH);
				}
			}
			case SEARCH -> {
				if (senses.visible()) {
					enter(Mode.CHASE);
				} else if (ticksInMode > SEARCH_TICKS) {
					suspicion = 0.0F;
					enter(resting(senses));
				}
			}
		}
		return mode;
	}

	/** Starts a chase at once, for example because the player hit the guard. */
	public void provoke() {
		suspicion = MAX_SUSPICION;
		if (mode != Mode.CHASE) {
			enter(Mode.CHASE);
		}
		ticksUnseen = 0;
	}

	/** Forgets the suspect, after a capture or when the suspect is gone. */
	public void calm(boolean lockdown) {
		suspicion = 0.0F;
		enter(lockdown ? Mode.LOCKDOWN : Mode.PATROL);
	}

	private void updateSuspicion(Senses senses) {
		if (!senses.visible() || !senses.offending()) {
			if (mode != Mode.CHASE && mode != Mode.SEARCH) {
				suspicion = Math.max(0.0F, suspicion - 0.5F);
			}
			return;
		}
		float gain;
		if (senses.lockdown() || senses.distance() <= POINT_BLANK) {
			gain = MAX_SUSPICION;
		} else {
			double closeness = Math.max(0.0, 1.0 - senses.distance() / SIGHT_RANGE);
			gain = (float) (2.0 + 8.0 * closeness);
			if (senses.sneaking()) {
				gain *= 0.4F;
			}
		}
		suspicion = Math.min(MAX_SUSPICION, suspicion + gain);
	}

	private static Mode resting(Senses senses) {
		return senses.lockdown() ? Mode.LOCKDOWN : Mode.PATROL;
	}

	private void enter(Mode next) {
		mode = next;
		ticksInMode = 0;
		ticksUnseen = 0;
		lingerTicks = 0;
	}
}
