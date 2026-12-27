package com.mcprison.entity.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mcprison.entity.logic.GuardBrain.Mode;
import com.mcprison.entity.logic.GuardBrain.Senses;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EntityLogicTest {
	private static final Senses NOTHING = new Senses(false, 99, false, false, false, false, false);
	private static final Senses LOCKDOWN = new Senses(false, 99, false, false, true, false, false);

	private static Senses seen(double distance, boolean offending, boolean sneaking) {
		return new Senses(true, distance, offending, sneaking, false, false, false);
	}

	private static int ticksUntilChase(Senses senses) {
		GuardBrain brain = new GuardBrain();
		for (int i = 1; i < 2000; i++) {
			if (brain.tick(senses) == Mode.CHASE) {
				return i;
			}
		}
		return Integer.MAX_VALUE;
	}

	@Test
	void lawfulPlayerIsNeverChased() {
		assertEquals(Integer.MAX_VALUE, ticksUntilChase(seen(2, false, false)));
	}

	@Test
	void closerAndLessSneakyPlayersAreNoticedSooner() {
		int near = ticksUntilChase(seen(5, true, false));
		int far = ticksUntilChase(seen(18, true, false));
		int sneaking = ticksUntilChase(seen(18, true, true));
		assertEquals(1, ticksUntilChase(seen(2, true, true)));
		assertTrue(near < far, near + " < " + far);
		assertTrue(far < sneaking, far + " < " + sneaking);
	}

	@Test
	void ordinaryChaseNeverBecomesLockdownAndEndsInPatrol() {
		GuardBrain brain = new GuardBrain();
		brain.tick(seen(2, true, false));
		assertEquals(Mode.CHASE, brain.mode());
		Set<Mode> modes = new HashSet<>();
		for (int i = 0; i < 400; i++) {
			modes.add(brain.tick(NOTHING));
		}
		assertTrue(modes.contains(Mode.SEARCH));
		assertFalse(modes.contains(Mode.LOCKDOWN));
		assertEquals(Mode.PATROL, brain.mode());
	}

	@Test
	void searchingGuardResumesChaseOnSight() {
		GuardBrain brain = new GuardBrain();
		brain.provoke();
		while (brain.mode() == Mode.CHASE) {
			brain.tick(NOTHING);
		}
		assertEquals(Mode.SEARCH, brain.mode());
		assertEquals(Mode.CHASE, brain.tick(seen(15, false, true)));
	}

	@Test
	void lockdownFollowsThePrisonAndEndsWithIt() {
		GuardBrain brain = new GuardBrain();
		assertEquals(Mode.LOCKDOWN, brain.tick(LOCKDOWN));
		assertEquals(Mode.PATROL, brain.tick(NOTHING));
		brain.tick(LOCKDOWN);
		assertEquals(Mode.CHASE, brain.tick(new Senses(true, 30, true, true, true, false, false)));
		brain.calm(true);
		assertEquals(Mode.LOCKDOWN, brain.mode());
	}

	@Test
	void noiseIsInvestigatedThenForgotten() {
		GuardBrain brain = new GuardBrain();
		assertEquals(Mode.INVESTIGATE, brain.tick(new Senses(false, 99, false, false, false, true, false)));
		Senses arrived = new Senses(false, 99, false, false, false, false, true);
		for (int i = 0; i <= GuardBrain.INVESTIGATE_LINGER_TICKS; i++) {
			brain.tick(arrived);
		}
		assertEquals(Mode.PATROL, brain.mode());
	}

	@Test
	void unreachableNoiseTimesOut() {
		GuardBrain brain = new GuardBrain();
		brain.tick(new Senses(false, 99, false, false, false, true, false));
		for (int i = 0; i <= GuardBrain.INVESTIGATE_TIMEOUT_TICKS; i++) {
			brain.tick(NOTHING);
		}
		assertEquals(Mode.PATROL, brain.mode());
	}

	@Test
	void stuckMobEscalatesAndMovingMobDoesNot() {
		StuckDetector stuck = new StuckDetector();
		Set<StuckDetector.Action> actions = new HashSet<>();
		for (int i = 0; i < 200; i++) {
			actions.add(stuck.tick(5, 64, 5));
		}
		assertEquals(Set.of(StuckDetector.Action.values()), actions);

		StuckDetector moving = new StuckDetector();
		for (int i = 0; i < 400; i++) {
			assertEquals(StuckDetector.Action.NONE, moving.tick(i * 0.1, 64, 0));
		}
	}

	@Test
	void spotsAreDistinctAndChangeByPeriod() {
		Set<Integer> spots = new HashSet<>();
		for (int i = 0; i < 12; i++) {
			spots.add(SpotPicker.pick(i, 3, 12));
		}
		assertEquals(12, spots.size());
		assertNotEquals(SpotPicker.pick(0, 1, 12), SpotPicker.pick(0, 2, 12));
		assertEquals(-1, SpotPicker.pick(0, 1, 0));
	}

	@Test
	void viewConeLooksWhereMinecraftYawPoints() {
		assertTrue(ViewCone.contains(0, 0, 5));
		assertFalse(ViewCone.contains(0, 0, -5));
		assertTrue(ViewCone.contains(90, -5, 0));
		assertTrue(ViewCone.contains(-90, 5, 0));
		assertFalse(ViewCone.contains(90, 5, 0));
	}
}
