package com.mcprison.schedule;

import java.util.List;
import java.util.Locale;

/** The daily timetable. It follows the world's time of day, where tick 0 is 06:00. */
public final class PrisonSchedule {
	public static final int DAY = 24000;

	/** One line of the timetable, from {@code start} (inclusive) to {@code end} (exclusive). */
	public record Entry(SchedulePeriod period, int start, int end) {
		public float progress(int timeOfDay) {
			return Math.clamp((timeOfDay - this.start) / (float) (this.end - this.start), 0.0F, 1.0F);
		}
	}

	public static final List<Entry> ENTRIES = List.of(
			new Entry(SchedulePeriod.WAKE_UP, 0, 1000),
			new Entry(SchedulePeriod.ROLL_CALL, 1000, 2500),
			new Entry(SchedulePeriod.BREAKFAST, 2500, 4000),
			new Entry(SchedulePeriod.WORK, 4000, 7000),
			new Entry(SchedulePeriod.LUNCH, 7000, 8500),
			new Entry(SchedulePeriod.YARD_TIME, 8500, 11000),
			new Entry(SchedulePeriod.ROLL_CALL, 11000, 12500),
			new Entry(SchedulePeriod.DINNER, 12500, 14000),
			new Entry(SchedulePeriod.SHOWERS, 14000, 15500),
			new Entry(SchedulePeriod.LIGHTS_OUT, 15500, DAY));

	private PrisonSchedule() {
	}

	public static int timeOfDay(long dayTime) {
		return (int) Math.floorMod(dayTime, (long) DAY);
	}

	public static int indexAt(long dayTime) {
		int time = timeOfDay(dayTime);
		for (int i = 0; i < ENTRIES.size(); i++) {
			if (time < ENTRIES.get(i).end()) {
				return i;
			}
		}
		return ENTRIES.size() - 1;
	}

	public static Entry entryAt(long dayTime) {
		return ENTRIES.get(indexAt(dayTime));
	}

	public static SchedulePeriod periodAt(long dayTime) {
		return entryAt(dayTime).period();
	}

	/** The prison clock, for example 07:30. */
	public static String clock(long dayTime) {
		int time = timeOfDay(dayTime);
		int hour = (time / 1000 + 6) % 24;
		int minute = time % 1000 * 60 / 1000 / 10 * 10;
		return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
	}
}
