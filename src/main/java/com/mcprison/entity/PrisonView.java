package com.mcprison.entity;

import com.mcprison.game.Crime;
import com.mcprison.game.PrisonGame;
import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.PrisonRoom;
import com.mcprison.prison.RoomType;
import com.mcprison.schedule.PrisonSchedule;
import com.mcprison.schedule.SchedulePeriod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** The prison as its prisoners and guards see it: where to be, which doors to use and whom to stop. */
record PrisonView(PrisonGame game, PrisonLayout layout) {
	/** Mobs further out than this, for example from a spawn egg, do not belong to the prison. */
	static final int MAX_DISTANCE = 64;

	@Nullable
	static PrisonView find(ServerLevel level, BlockPos pos) {
		PrisonGame game = PrisonGame.get();
		if (game == null || game.layout() == null || level != game.level()
				|| game.layout().distanceOutside(pos) > MAX_DISTANCE) {
			return null;
		}
		return new PrisonView(game, game.layout());
	}

	/** Changes whenever prisoners have to be somewhere else. */
	int periodId() {
		return PrisonSchedule.indexAt(game.level().getDayTime()) * 2 + (isLockdown() ? 1 : 0);
	}

	boolean isLockdown() {
		return game.isLockdown();
	}

	@Nullable
	static PrisonCell cellOf(PrisonLayout layout, int prisonerIndex) {
		int cells = layout.cells().size() - PrisonLayout.PLAYER_CELLS;
		return cells <= 0 ? null : layout.cells().get(PrisonLayout.PLAYER_CELLS + Math.floorMod(prisonerIndex, cells));
	}

	/** Where this prisoner may stand in the current period. */
	List<BlockPos> prisonerSpots(int prisonerIndex) {
		RoomType destination = game.prisonerDestination();
		if (destination == RoomType.CELL_BLOCK) {
			PrisonCell cell = cellOf(layout, prisonerIndex);
			return cell == null ? List.of() : List.of(cell.spawn());
		}
		return layout.rooms(destination).stream().flatMap(room -> room.spots().stream()).toList();
	}

	PrisonerActivity activity(int prisonerIndex) {
		if (isLockdown()) {
			return PrisonerActivity.REST;
		}
		SchedulePeriod period = game.period();
		return switch (period) {
			case ROLL_CALL -> PrisonerActivity.ROLL_CALL;
			case BREAKFAST, LUNCH, DINNER -> PrisonerActivity.EAT;
			case WORK -> PrisonerActivity.WORK;
			case YARD_TIME -> prisonerIndex % 3 == 0 ? PrisonerActivity.IDLE : PrisonerActivity.EXERCISE;
			case LIGHTS_OUT -> PrisonerActivity.SLEEP;
			case WAKE_UP, SHOWERS -> PrisonerActivity.IDLE;
		};
	}

	List<BlockPos> patrolRoute(int guardIndex) {
		List<List<BlockPos>> patrols = layout.patrols();
		return patrols.isEmpty() ? List.of() : patrols.get(Math.floorMod(guardIndex, patrols.size()));
	}

	/** One position in every room a guard can walk to, starting with the ways out. */
	List<BlockPos> lockdownPosts() {
		List<BlockPos> posts = new ArrayList<>();
		for (RoomType type : List.of(RoomType.GATE, RoomType.PERIMETER, RoomType.SECURITY)) {
			addPosts(posts, layout.rooms(type));
		}
		addPosts(posts, layout.rooms().stream().filter(room -> switch (room.type()) {
			case GATE, PERIMETER, SECURITY, VENT -> false;
			default -> true;
		}).toList());
		return posts;
	}

	private static void addPosts(List<BlockPos> posts, List<PrisonRoom> rooms) {
		for (PrisonRoom room : rooms) {
			if (!room.spots().isEmpty()) {
				posts.add(room.spots().get(room.spots().size() / 2));
			}
		}
	}

	/** The newest crime committed after {@code since}, or null. */
	@Nullable
	BlockPos crimeSince(long since) {
		Crime newest = null;
		for (ServerPlayer player : game.level().players()) {
			Crime crime = game.recentCrime(player);
			if (crime != null && crime.gameTime() > since && (newest == null || crime.gameTime() > newest.gameTime())) {
				newest = crime;
			}
		}
		return newest == null ? null : newest.pos();
	}

	/** A player back in their own cell with nothing held against them is left alone. */
	boolean isBackInCell(ServerPlayer player) {
		PrisonCell cell = game.cellOf(player);
		return cell != null && cell.bounds().isInside(player.blockPosition());
	}

	/** Guards have keys to everything. Prisoners get through unlocked cell doors and into their own cell. */
	boolean mayOpenDoor(PrisonMob mob, BlockPos door) {
		if (mob instanceof GuardEntity) {
			return true;
		}
		if (game.cellDoorsUnlocked()) {
			return isCellDoor(door);
		}
		PrisonCell own = cellOf(layout, mob.getIndex());
		return own != null && isDoor(own, door);
	}

	/** During the day cell doors stand open, so a mob passing through must not shut them. */
	boolean staysOpen(BlockPos door) {
		return game.cellDoorsUnlocked() && isCellDoor(door);
	}

	private boolean isCellDoor(BlockPos door) {
		return layout.cells().stream().anyMatch(cell -> isDoor(cell, door));
	}

	private static boolean isDoor(PrisonCell cell, BlockPos pos) {
		return cell.door().equals(pos) || cell.door().equals(pos.below());
	}
}
