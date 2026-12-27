package com.mcprison.prison;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum RoomType implements StringRepresentable {
	CELL_BLOCK("cell_block", false),
	CAFETERIA("cafeteria", false),
	YARD("yard", false),
	WORKSHOP("workshop", false),
	SHOWERS("showers", false),
	LIBRARY("library", false),
	INFIRMARY("infirmary", false),
	CORRIDOR("corridor", false),
	KITCHEN("kitchen", true),
	STORAGE("storage", true),
	GUARD_ROOM("guard_room", true),
	SECURITY("security", true),
	VENT("vent", true),
	/** The strip between the building and the outer wall. */
	PERIMETER("perimeter", true),
	GATE("gate", true);

	public static final Codec<RoomType> CODEC = StringRepresentable.fromEnum(RoomType::values);

	private final String name;
	private final boolean restricted;

	RoomType(String name, boolean restricted) {
		this.name = name;
		this.restricted = restricted;
	}

	/** A guard who sees a player in a restricted room arrests them. */
	public boolean restricted() {
		return this.restricted;
	}

	@Override
	public String getSerializedName() {
		return this.name;
	}
}
