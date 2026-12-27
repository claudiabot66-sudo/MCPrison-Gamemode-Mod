package com.mcprison.game;

import com.mcprison.entity.GuardEntity;
import com.mcprison.entity.PrisonMob;
import com.mcprison.entity.PrisonerEntity;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.RoomType;
import com.mcprison.schedule.PrisonSchedule;
import com.mcprison.schedule.SchedulePeriod;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

/** Lets the mobs live through a whole day in a generated prison, then has them hunt a player. */
public class PrisonDayTest implements FabricGameTest {
	/** How long before a period ends everyone has to be where it wants them. */
	private static final int CHECK_BEFORE_END = 100;
	private static final int BEDTIME_CHECK = 17500;
	private static final int CATCH_TICKS = 600;
	private static final int LOCKDOWN_CHECK_TICKS = 1500;
	private static final int MAX_RELOCATIONS = 3;

	private final List<String> problems = new ArrayList<>();
	private final Map<UUID, Vec3> lastSeen = new HashMap<>();
	private int relocations;
	private ServerPlayer player;
	private int phaseTicks;
	private int phase;

	@GameTest(template = EMPTY_STRUCTURE, batch = "prison_day", timeoutTicks = 24000)
	public void mobsLiveThroughADay(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PrisonGame game = PrisonGame.get();
		List.copyOf(level.getServer().getPlayerList().getPlayers()).forEach(level.getServer().getPlayerList()::remove);
		level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, level.getServer());
		if (game.layout() == null) {
			game.begin(new BlockPos(20000, 64, 20000));
		} else {
			game.newSentence();
		}
		level.setDayTime(PrisonSchedule.DAY * 10L);
		helper.onEachTick(() -> this.tick(helper, game));
	}

	private void tick(GameTestHelper helper, PrisonGame game) {
		this.countRelocations(game);
		switch (this.phase) {
			case 0 -> this.watchSchedule(helper, game);
			case 1 -> this.watchCatch(helper, game);
			case 2 -> this.watchLockdown(helper, game);
			default -> {
			}
		}
		this.phaseTicks++;
	}

	private void next() {
		this.phase++;
		this.phaseTicks = 0;
	}

	private void watchSchedule(GameTestHelper helper, PrisonGame game) {
		int time = PrisonSchedule.timeOfDay(game.level().getDayTime());
		PrisonSchedule.Entry entry = PrisonSchedule.entryAt(time);
		boolean night = entry.period() == SchedulePeriod.LIGHTS_OUT;
		if (time != (night ? BEDTIME_CHECK : entry.end() - CHECK_BEFORE_END)) {
			return;
		}
		List<PrisonerEntity> prisoners = mobs(game, PrisonerEntity.class);
		int expected = game.layout().cells().size() - PrisonLayout.PLAYER_CELLS;
		if (prisoners.size() != expected) {
			this.problems.add("expected " + expected + " prisoners, found " + prisoners.size());
		}
		int before = this.problems.size();
		for (PrisonerEntity prisoner : prisoners) {
			if (night ? !prisoner.isSleeping() : !inPlace(game, prisoner)) {
				this.problems.add(entry.period() + ": prisoner " + prisoner.getIndex() + " is at "
						+ prisoner.blockPosition().toShortString() + ", " + prisoner.getActivity());
			}
		}
		System.out.printf("[prison day] %s: %d of %d prisoners in place, %d relocated so far%n", entry.period(),
				prisoners.size() - this.problems.size() + before, prisoners.size(), this.relocations);
		if (game.isLockdown()) {
			this.problems.add("a lockdown started by itself");
		}
		if (night) {
			this.placeSuspect(helper, game);
			this.next();
		}
	}

	private static boolean inPlace(PrisonGame game, PrisonerEntity prisoner) {
		RoomType destination = game.prisonerDestination();
		Stream<BlockPos> spots = destination == RoomType.CELL_BLOCK
				? game.layout().cells().stream().map(cell -> cell.spawn())
				: game.layout().rooms(destination).stream().flatMap(room -> room.spots().stream());
		return spots.anyMatch(spot -> spot.distToCenterSqr(prisoner.position()) < 1.5 * 1.5);
	}

	/** Puts a player out of their cell at night, down the corridor from a guard. */
	private void placeSuspect(GameTestHelper helper, PrisonGame game) {
		this.player = join(game.level());
		List<BlockPos> spots = game.layout().rooms(RoomType.CORRIDOR).stream()
				.map(room -> room.spots()).filter(list -> list.size() > 1).findFirst().orElseThrow();
		BlockPos hiding = spots.getFirst();
		BlockPos post = spots.stream().filter(spot -> !spot.equals(hiding))
				.min(java.util.Comparator.comparingDouble(hiding::distSqr)).orElseThrow();
		this.player.teleportTo(hiding.getX() + 0.5, hiding.getY(), hiding.getZ() + 0.5);
		GuardEntity guard = mobs(game, GuardEntity.class).getFirst();
		guard.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
		this.lastSeen.clear();
		helper.assertTrue(game.offence(this.player) == Offence.OUT_OF_CELL, "the player is not wanted: " + game.offence(this.player));
	}

	private void watchCatch(GameTestHelper helper, PrisonGame game) {
		if (game.isLockdown()) {
			helper.fail("a chase started a lockdown");
		}
		if (this.player.blockPosition().equals(game.cellOf(this.player).spawn())) {
			System.out.printf("[prison day] player caught after %d ticks%n", this.phaseTicks);
			game.forceLockdown();
			this.lastSeen.clear();
			this.next();
		} else if (this.phaseTicks > CATCH_TICKS) {
			helper.fail("no guard caught the player; guard is " + mobs(game, GuardEntity.class).getFirst().getMode());
		}
	}

	private void watchLockdown(GameTestHelper helper, PrisonGame game) {
		if (this.phaseTicks < LOCKDOWN_CHECK_TICKS) {
			return;
		}
		List<GuardEntity> guards = mobs(game, GuardEntity.class);
		if (!game.isLockdown() || !guards.stream().allMatch(GuardEntity::hasRiotGear)) {
			this.problems.add("guards are not in riot gear during a lockdown");
		}
		long asleep = mobs(game, PrisonerEntity.class).stream().filter(prisoner -> !inPlace(game, prisoner)).count();
		if (asleep > 0) {
			this.problems.add(asleep + " prisoners are out of their cells in a lockdown");
		}
		System.out.printf("[prison day] lockdown with %d guards, %d mobs relocated in all%n", guards.size(), this.relocations);
		if (this.relocations > MAX_RELOCATIONS) {
			this.problems.add(this.relocations + " mobs got stuck and had to be relocated");
		}
		game.level().getServer().getPlayerList().remove(this.player);
		this.next();
		this.problems.forEach(problem -> System.out.println("[prison day] PROBLEM " + problem));
		helper.assertTrue(this.problems.isEmpty(), this.problems.size() + " problems, first: "
				+ (this.problems.isEmpty() ? "" : this.problems.getFirst()));
		helper.succeed();
	}

	/** Relocating hides a mob that got stuck, so the test reports each one. */
	private void countRelocations(PrisonGame game) {
		for (PrisonMob mob : mobs(game, PrisonMob.class)) {
			Vec3 last = this.lastSeen.put(mob.getUUID(), mob.position());
			if (last != null && last.distanceToSqr(mob.position()) > 3.0 * 3.0) {
				this.relocations++;
				System.out.printf("[prison day] %s %d relocated from %s to %s at %s%n", mob.getType().toShortString(),
						mob.getIndex(), BlockPos.containing(last).toShortString(), mob.blockPosition().toShortString(), game.period());
			}
		}
	}

	private static <T extends PrisonMob> List<T> mobs(PrisonGame game, Class<T> type) {
		return new ArrayList<>(game.level().getEntities(EntityTypeTest.forClass(type),
				mob -> game.layout().distanceOutside(mob.blockPosition()) < 64));
	}

	private static ServerPlayer join(ServerLevel level) {
		GameProfile profile = new GameProfile(UUID.randomUUID(), "test-runaway");
		ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
		player.setGameMode(GameType.SURVIVAL);
		return player;
	}
}
