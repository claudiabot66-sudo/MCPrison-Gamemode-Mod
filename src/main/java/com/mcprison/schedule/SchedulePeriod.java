package com.mcprison.schedule;

import com.mcprison.prison.RoomType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

public enum SchedulePeriod {
	WAKE_UP("wake_up", RoomType.CELL_BLOCK, BossEvent.BossBarColor.WHITE),
	ROLL_CALL("roll_call", RoomType.YARD, BossEvent.BossBarColor.YELLOW),
	BREAKFAST("breakfast", RoomType.CAFETERIA, BossEvent.BossBarColor.GREEN),
	WORK("work", RoomType.WORKSHOP, BossEvent.BossBarColor.BLUE),
	LUNCH("lunch", RoomType.CAFETERIA, BossEvent.BossBarColor.GREEN),
	YARD_TIME("yard_time", RoomType.YARD, BossEvent.BossBarColor.BLUE),
	DINNER("dinner", RoomType.CAFETERIA, BossEvent.BossBarColor.GREEN),
	SHOWERS("showers", RoomType.SHOWERS, BossEvent.BossBarColor.BLUE),
	/** Everyone belongs in their own cell. */
	LIGHTS_OUT("lights_out", RoomType.CELL_BLOCK, BossEvent.BossBarColor.PURPLE);

	private final String id;
	private final RoomType destination;
	private final BossEvent.BossBarColor color;

	SchedulePeriod(String id, RoomType destination, BossEvent.BossBarColor color) {
		this.id = id;
		this.destination = destination;
		this.color = color;
	}

	public String id() {
		return this.id;
	}

	/** Where prisoners go. CELL_BLOCK means their own cell. */
	public RoomType destination() {
		return this.destination;
	}

	public BossEvent.BossBarColor color() {
		return this.color;
	}

	public boolean isMeal() {
		return this == BREAKFAST || this == LUNCH || this == DINNER;
	}

	public Component displayName() {
		return Component.translatable("period.mcprison." + this.id);
	}

	public Component objective() {
		return Component.translatable("period.mcprison." + this.id + ".objective");
	}
}
