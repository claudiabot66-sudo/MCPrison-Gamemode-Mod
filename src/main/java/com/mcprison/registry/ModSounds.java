package com.mcprison.registry;

import com.mcprison.MCPrison;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent ALARM_SIREN = register("alarm_siren");
	public static final SoundEvent SCHEDULE_BELL = register("schedule_bell");
	public static final SoundEvent GUARD_WHISTLE = register("guard_whistle");
	public static final SoundEvent CELL_DOOR_OPEN = register("cell_door_open");
	public static final SoundEvent CELL_DOOR_CLOSE = register("cell_door_close");
	public static final SoundEvent SECURITY_DOOR_OPEN = register("security_door_open");
	public static final SoundEvent SECURITY_DOOR_CLOSE = register("security_door_close");
	public static final SoundEvent TOOL_CHIP = register("tool_chip");
	public static final SoundEvent TOOL_UNSCREW = register("tool_unscrew");
	public static final SoundEvent TOOL_SNIP = register("tool_snip");
	public static final SoundEvent TOOL_FILE = register("tool_file");
	public static final SoundEvent BLOCK_BREACH = register("block_breach");
	public static final SoundEvent CAUGHT = register("caught");
	public static final SoundEvent ESCAPE = register("escape");

	private ModSounds() {
	}

	private static SoundEvent register(String name) {
		ResourceLocation id = MCPrison.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {
	}
}
