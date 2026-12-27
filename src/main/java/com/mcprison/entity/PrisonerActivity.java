package com.mcprison.entity;

/** What a prisoner does, and how it is posed, once it has reached its place for the period. */
public enum PrisonerActivity {
	IDLE, ROLL_CALL, EAT, WORK, EXERCISE, REST, SLEEP, EAT_SEATED;

	private static final PrisonerActivity[] VALUES = values();

	public static PrisonerActivity byId(int id) {
		return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
	}
}
