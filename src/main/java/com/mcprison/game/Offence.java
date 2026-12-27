package com.mcprison.game;

/** Why guards want a player. Ordered from mildest to worst. */
public enum Offence {
	NONE,
	CONTRABAND,
	OUT_OF_CELL,
	RESTRICTED_AREA,
	VANDALISM,
	ASSAULT,
	LOCKDOWN,
	ESCAPING;

	/** Translation key of the line shown to the player who is caught. */
	public String messageKey() {
		return "offence.mcprison." + this.name().toLowerCase(java.util.Locale.ROOT);
	}
}
