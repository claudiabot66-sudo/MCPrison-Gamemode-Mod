package com.mcprison.game;

import com.mcprison.MCPrison;
import com.mcprison.block.PrisonDoorBlock;
import com.mcprison.entity.PrisonPopulation;
import com.mcprison.network.ModNetworking;
import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonGenerator;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.PrisonRoom;
import com.mcprison.prison.RoomType;
import com.mcprison.registry.ModItems;
import com.mcprison.registry.ModSounds;
import com.mcprison.registry.ModTags;
import com.mcprison.schedule.PrisonSchedule;
import com.mcprison.schedule.SchedulePeriod;
import com.mcprison.worldgen.ProceduralPrisonGenerator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * The rules of the gamemode for one running server. Mobs ask it what is allowed and report captures to it;
 * everything it must remember lives in {@link PrisonState}.
 */
public final class PrisonGame {
	/** How far past the outer wall a prisoner has to get. */
	public static final int ESCAPE_DISTANCE = 24;
	private static final int SENTENCE_SPACING = 1024;
	private static final int LOCKDOWN_TICKS = 3600;
	private static final int LIGHTS_OUT_GRACE = 400;
	private static final int ROLL_CALL_TICKS = 40;
	private static final int NOISE_TICKS = 160;
	private static final int ASSAULT_TICKS = 300;
	private static final int CAPTURE_COOLDOWN = 60;

	private static PrisonGame instance;

	private final MinecraftServer server;
	private final PrisonState state;
	private final PrisonGenerator generator = new ProceduralPrisonGenerator();

	private final Map<UUID, ServerBossEvent> bars = new HashMap<>();
	private final Map<UUID, Integer> rollCallTicks = new HashMap<>();
	private final Set<UUID> rollCallExcused = new HashSet<>();
	/** Players who were there when the current roll call began. */
	private final Set<UUID> rollCallExpected = new HashSet<>();
	private final Map<UUID, Crime> crimes = new HashMap<>();
	private final Map<UUID, Long> assaultUntil = new HashMap<>();
	private final Map<UUID, Long> lastCapture = new HashMap<>();
	private int lastIndex = -1;
	private long lastDayTime = -1;
	private boolean busy;

	private PrisonGame(MinecraftServer server) {
		this.server = server;
		this.state = PrisonState.of(server.overworld());
	}

	/** The running game, or null on the client's own or before a server has started. */
	public static PrisonGame get() {
		return instance;
	}

	static void start(MinecraftServer server) {
		instance = new PrisonGame(server);
	}

	static void stop() {
		instance = null;
	}

	// ---- Questions the other parts of the mod ask ----

	/** Null in a world that has no prison. */
	public PrisonLayout layout() {
		return this.state.layout;
	}

	public ServerLevel level() {
		return this.server.overworld();
	}

	public SchedulePeriod period() {
		return PrisonSchedule.periodAt(this.level().getDayTime());
	}

	public boolean isLockdown() {
		return this.state.lockdownTicks > 0;
	}

	/** Where prisoners belong now. CELL_BLOCK means their own cell. */
	public RoomType prisonerDestination() {
		return this.isLockdown() ? RoomType.CELL_BLOCK : this.period().destination();
	}

	/** 1 on the first day of the sentence. */
	public int day() {
		return (int) (this.level().getDayTime() / PrisonSchedule.DAY - this.state.firstDay) + 1;
	}

	/** True for a player the rules and the guards apply to. */
	public boolean isPrisoner(ServerPlayer player) {
		PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
		return this.state.layout != null && prisoner != null && !prisoner.escaped && player.isAlive()
				&& !player.isCreative() && !player.isSpectator() && player.level() == this.level();
	}

	public PrisonCell cellOf(ServerPlayer player) {
		PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
		return prisoner == null || this.state.layout == null ? null : this.state.layout.cells().get(prisoner.cell);
	}

	/** What a guard who sees this player should arrest them for right now. */
	public Offence offence(ServerPlayer player) {
		if (!this.isPrisoner(player)) {
			return Offence.NONE;
		}
		BlockPos pos = player.blockPosition();
		long now = this.level().getGameTime();
		if (!this.state.layout.inFootprint(pos)) {
			return Offence.ESCAPING;
		}
		boolean inOwnCell = this.isInOwnCell(player);
		if (this.isLockdown() && !inOwnCell) {
			return Offence.LOCKDOWN;
		}
		if (this.assaultUntil.getOrDefault(player.getUUID(), 0L) > now) {
			return Offence.ASSAULT;
		}
		Crime crime = this.crimes.get(player.getUUID());
		if (crime != null && now - crime.gameTime() < NOISE_TICKS) {
			return Offence.VANDALISM;
		}
		Offence area = this.areaOffence(pos, inOwnCell);
		if (area != Offence.NONE) {
			return area;
		}
		return player.getMainHandItem().is(ModTags.CONTRABAND) ? Offence.CONTRABAND : Offence.NONE;
	}

	/** Whether the player may stand there in the current period. Ignores what they did. */
	public boolean isPlayerAllowedAt(ServerPlayer player, BlockPos pos) {
		if (!this.isPrisoner(player)) {
			return true;
		}
		PrisonCell cell = this.cellOf(player);
		boolean inOwnCell = cell != null && cell.bounds().isInside(pos);
		return this.state.layout.inFootprint(pos) && (inOwnCell || !this.isLockdown()) && this.areaOffence(pos, inOwnCell) == Offence.NONE;
	}

	private Offence areaOffence(BlockPos pos, boolean inOwnCell) {
		if (inOwnCell) {
			return Offence.NONE;
		}
		PrisonRoom room = this.state.layout.roomAt(pos);
		if (room != null && room.type().restricted()) {
			return Offence.RESTRICTED_AREA;
		}
		PrisonSchedule.Entry entry = PrisonSchedule.entryAt(this.level().getDayTime());
		int elapsed = PrisonSchedule.timeOfDay(this.level().getDayTime()) - entry.start();
		return entry.period() == SchedulePeriod.LIGHTS_OUT && elapsed > LIGHTS_OUT_GRACE ? Offence.OUT_OF_CELL : Offence.NONE;
	}

	/** The last block this player broke, or null. Guards near it can come and look. */
	public Crime recentCrime(ServerPlayer player) {
		Crime crime = this.crimes.get(player.getUUID());
		return crime != null && this.level().getGameTime() - crime.gameTime() < NOISE_TICKS ? crime : null;
	}

	/** Whether cell doors are open to prisoners now. */
	public boolean cellDoorsUnlocked() {
		return !this.isLockdown() && this.period() != SchedulePeriod.LIGHTS_OUT;
	}

	public boolean canUseCellDoor(ServerPlayer player) {
		return this.state.layout == null || !this.isPrisoner(player) || this.cellDoorsUnlocked()
				|| this.state.layout.cellAt(player.blockPosition()) == null;
	}

	private boolean isInOwnCell(ServerPlayer player) {
		PrisonCell cell = this.cellOf(player);
		return cell != null && cell.bounds().isInside(player.blockPosition());
	}

	// ---- Starting ----

	/** Builds the first prison of this world, or just wakes up an existing one. */
	public void begin(BlockPos origin) {
		if (this.state.layout == null) {
			this.applyGameRules();
			this.build(origin);
			this.level().setDayTime(0);
			this.state.firstDay = 0;
		}
		this.keepLoaded(this.state.layout, true);
	}

	private void applyGameRules() {
		GameRules rules = this.level().getGameRules();
		rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, this.server);
		rules.getRule(GameRules.RULE_DOINSOMNIA).set(false, this.server);
		rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, this.server);
		rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, this.server);
		rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, this.server);
		rules.getRule(GameRules.RULE_DO_IMMEDIATE_RESPAWN).set(true, this.server);
		rules.getRule(GameRules.RULE_SPAWN_RADIUS).set(0, this.server);
	}

	private void build(BlockPos origin) {
		long seed = this.level().getSeed() + this.state.sentence * 31L;
		this.busy = true;
		try {
			this.state.layout = this.generator.generate(this.level(), origin, seed);
		} finally {
			this.busy = false;
		}
		this.state.originals.clear();
		this.state.searchedLockers.clear();
		this.state.lockdownTicks = 0;
		this.state.setDirty();
		PrisonCell cell = this.state.layout.cells().getFirst();
		this.level().setDefaultSpawnPos(cell.spawn(), cell.spawnYaw());
		this.keepLoaded(this.state.layout, true);
		PrisonPopulation.populate(this.level(), this.state.layout);
		MCPrison.LOGGER.info("Built a prison at {} with {} rooms and {} cells", origin.toShortString(),
				this.state.layout.rooms().size(), this.state.layout.cells().size());
	}

	/** The schedule keeps running everywhere in the prison, not just around the player. */
	private void keepLoaded(PrisonLayout layout, boolean loaded) {
		BoundingBox bounds = layout.bounds();
		for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
			for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
				this.level().setChunkForced(x, z, loaded);
			}
		}
	}

	void onJoin(ServerPlayer player) {
		if (this.state.layout == null) {
			return;
		}
		this.sendFootprint(player);
		PrisonState.Prisoner prisoner = this.state.prisoners.computeIfAbsent(player.getUUID(), id -> {
			PrisonState.Prisoner created = new PrisonState.Prisoner();
			created.cell = this.state.prisoners.size() % Math.min(PrisonLayout.PLAYER_CELLS, this.state.layout.cells().size());
			return created;
		});
		if (!prisoner.settled) {
			this.settle(player, prisoner);
		}
	}

	/** Puts a player in their cell at the start of a sentence. */
	private void settle(ServerPlayer player, PrisonState.Prisoner prisoner) {
		prisoner.settled = true;
		prisoner.escaped = false;
		prisoner.timesCaught = 0;
		prisoner.blocksBroken = 0;
		prisoner.lastMeal = -1;
		prisoner.arrivedAt = this.level().getGameTime();
		this.state.setDirty();
		player.getInventory().clearContent();
		this.sendToCell(player);
		title(player, Component.translatable("title.mcprison.welcome").withStyle(ChatFormatting.GOLD),
				Component.translatable("title.mcprison.welcome.subtitle"));
		player.sendSystemMessage(Component.translatable("message.mcprison.intro").withStyle(ChatFormatting.GRAY));
		award(player, "root");
	}

	void onLeave(ServerPlayer player) {
		ServerBossEvent bar = this.bars.remove(player.getUUID());
		if (bar != null) {
			bar.removeAllPlayers();
		}
		this.rollCallExpected.remove(player.getUUID());
	}

	/** Dying costs a run, like being caught. */
	void onRespawn(ServerPlayer player) {
		PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
		if (this.state.layout == null || prisoner == null || prisoner.escaped) {
			return;
		}
		this.confiscate(player);
		this.sendToCell(player);
		this.restoreBlocks();
		this.rollCallExcused.add(player.getUUID());
		title(player, Component.translatable("title.mcprison.died").withStyle(ChatFormatting.RED),
				Component.translatable("title.mcprison.died.subtitle"));
	}

	private void sendToCell(ServerPlayer player) {
		PrisonCell cell = this.cellOf(player);
		BlockPos spawn = cell.spawn();
		player.stopRiding();
		if (player.isSleeping()) {
			player.stopSleepInBed(true, true);
		}
		player.teleportTo(this.level(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, cell.spawnYaw(), 0.0F);
		player.setDeltaMovement(0, 0, 0);
		player.fallDistance = 0;
		player.setRespawnPosition(Level.OVERWORLD, spawn, cell.spawnYaw(), true, false);
	}

	private void sendFootprint(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, ModNetworking.FootprintPayload.TYPE)) {
			BoundingBox bounds = this.state.layout.bounds();
			ServerPlayNetworking.send(player, new ModNetworking.FootprintPayload(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ()));
		}
	}

	// ---- The day ----

	void tick() {
		if (this.state.layout == null) {
			return;
		}
		long dayTime = this.level().getDayTime();
		int index = PrisonSchedule.indexAt(dayTime);
		if (index != this.lastIndex) {
			// Sleeping or a time command can skip a roll call; nobody can be blamed for that.
			boolean ranNormally = this.lastDayTime >= 0 && dayTime - this.lastDayTime >= 0 && dayTime - this.lastDayTime <= 20;
			this.changePeriod(index, ranNormally);
		}
		this.lastDayTime = dayTime;

		if (this.isLockdown()) {
			this.state.lockdownTicks--;
			this.state.setDirty();
			if (this.state.lockdownTicks == 0) {
				this.endLockdown();
				this.broadcast(Component.translatable("message.mcprison.lockdown_over").withStyle(ChatFormatting.GREEN));
			} else if (this.state.lockdownTicks % 40 == 0) {
				this.playToPrisoners(ModSounds.ALARM_SIREN, 0.5F);
			}
		}

		for (ServerPlayer player : List.copyOf(this.server.getPlayerList().getPlayers())) {
			this.tickPlayer(player, dayTime);
		}
	}

	private void tickPlayer(ServerPlayer player, long dayTime) {
		if (!this.isPrisoner(player)) {
			ServerBossEvent bar = this.bars.get(player.getUUID());
			if (bar != null && player.isAlive()) {
				bar.setVisible(false);
			}
			return;
		}
		if (this.state.layout.distanceOutside(player.blockPosition()) >= ESCAPE_DISTANCE) {
			this.escape(player);
			return;
		}
		if (this.period() == SchedulePeriod.ROLL_CALL) {
			PrisonRoom room = this.state.layout.roomAt(player.blockPosition());
			if (room != null && room.type() == SchedulePeriod.ROLL_CALL.destination()) {
				int ticks = this.rollCallTicks.merge(player.getUUID(), 1, Integer::sum);
				if (ticks == ROLL_CALL_TICKS) {
					player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
				}
			}
		}
		this.updateBar(player, dayTime);
	}

	private void changePeriod(int index, boolean ranNormally) {
		SchedulePeriod previous = this.lastIndex < 0 ? null : PrisonSchedule.ENTRIES.get(this.lastIndex).period();
		SchedulePeriod period = PrisonSchedule.ENTRIES.get(index).period();
		boolean firstTick = this.lastIndex < 0;
		this.lastIndex = index;

		if (previous == SchedulePeriod.ROLL_CALL && ranNormally) {
			List<ServerPlayer> missing = this.server.getPlayerList().getPlayers().stream()
					.filter(this::isPrisoner)
					.filter(player -> this.rollCallExpected.contains(player.getUUID()))
					.filter(player -> !this.answeredRollCall(player)).toList();
			if (!missing.isEmpty()) {
				this.startLockdown(missing.getFirst().getDisplayName());
			}
		}
		this.rollCallTicks.clear();
		this.rollCallExcused.clear();
		this.rollCallExpected.clear();
		if (period == SchedulePeriod.ROLL_CALL && !firstTick) {
			this.server.getPlayerList().getPlayers().forEach(player -> this.rollCallExpected.add(player.getUUID()));
		}
		if (period == SchedulePeriod.WAKE_UP) {
			PrisonPopulation.replenish(this.level(), this.state.layout);
		}
		if (!firstTick) {
			this.playToPrisoners(ModSounds.SCHEDULE_BELL, 0.7F);
		}
		this.applyDoors();
		this.applyLights();
	}

	private boolean answeredRollCall(ServerPlayer player) {
		return this.rollCallExcused.contains(player.getUUID())
				|| this.rollCallTicks.getOrDefault(player.getUUID(), 0) >= ROLL_CALL_TICKS;
	}

	private void updateBar(ServerPlayer player, long dayTime) {
		ServerBossEvent bar = this.bars.computeIfAbsent(player.getUUID(), id ->
				new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS));
		if (!bar.getPlayers().contains(player)) {
			bar.removeAllPlayers();
			bar.addPlayer(player);
		}
		bar.setVisible(true);
		PrisonSchedule.Entry entry = PrisonSchedule.entryAt(dayTime);
		if (this.isLockdown()) {
			bar.setName(Component.translatable("bossbar.mcprison.lockdown").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			bar.setColor(BossEvent.BossBarColor.RED);
			bar.setProgress(this.state.lockdownTicks / (float) LOCKDOWN_TICKS);
			return;
		}
		Component objective = entry.period() == SchedulePeriod.ROLL_CALL && this.answeredRollCall(player)
				? Component.translatable("period.mcprison.roll_call.answered").withStyle(ChatFormatting.GREEN)
				: entry.period().objective();
		bar.setName(Component.translatable("bossbar.mcprison.schedule", this.day(), PrisonSchedule.clock(dayTime),
				entry.period().displayName().copy().withStyle(ChatFormatting.BOLD), objective));
		bar.setColor(entry.period().color());
		bar.setProgress(1.0F - entry.progress(PrisonSchedule.timeOfDay(dayTime)));
	}

	// ---- Lockdown ----

	private void startLockdown(Component missing) {
		this.state.lockdownTicks = LOCKDOWN_TICKS;
		this.state.setDirty();
		this.applyDoors();
		this.applyLights();
		this.playToPrisoners(ModSounds.ALARM_SIREN, 0.7F);
		for (ServerPlayer player : this.prisoners()) {
			title(player, Component.translatable("title.mcprison.lockdown").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
					Component.translatable("title.mcprison.lockdown.subtitle", missing));
		}
	}

	private void endLockdown() {
		this.state.lockdownTicks = 0;
		this.state.setDirty();
		this.applyDoors();
		this.applyLights();
	}

	/** For the test command. In play, only a missed roll call starts a lockdown. */
	void forceLockdown() {
		if (this.state.layout != null) {
			this.startLockdown(Component.literal("?"));
		}
	}

	private void applyDoors() {
		boolean open = this.cellDoorsUnlocked();
		for (PrisonCell cell : this.state.layout.cells()) {
			PrisonDoorBlock.setDoorOpen(this.level(), cell.door(), open);
		}
	}

	private void applyLights() {
		boolean night = this.period() == SchedulePeriod.LIGHTS_OUT;
		this.state.layout.alarms().forEach(pos -> this.setLit(pos, this.isLockdown()));
		this.state.layout.searchlights().forEach(pos -> this.setLit(pos, night || this.isLockdown()));
	}

	private void setLit(BlockPos pos, boolean lit) {
		BlockState current = this.level().getBlockState(pos);
		if (current.hasProperty(BlockStateProperties.LIT) && current.getValue(BlockStateProperties.LIT) != lit) {
			this.level().setBlock(pos, current.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_ALL);
		}
	}

	// ---- Breaking and restoring ----

	/**
	 * Called before any block in the world changes. Property changes such as a door opening are not damage,
	 * except on bars and fences, which let go of a neighbour that was broken.
	 */
	public void beforeBlockChange(ServerLevel level, BlockPos pos, BlockState next) {
		if (this.busy || this.state.layout == null || level != this.level() || !this.state.layout.inFootprint(pos)
				|| this.state.originals.containsKey(pos)) {
			return;
		}
		BlockState current = level.getBlockState(pos);
		if (!current.is(next.getBlock()) || current.getBlock() instanceof CrossCollisionBlock) {
			this.state.originals.put(pos.immutable(), current);
			this.state.setDirty();
		}
	}

	void onBlockBroken(ServerPlayer player, BlockPos pos) {
		if (!this.isPrisoner(player) || !this.state.layout.inFootprint(pos)) {
			return;
		}
		this.crimes.put(player.getUUID(), new Crime(pos.immutable(), this.level().getGameTime()));
		this.state.prisoners.get(player.getUUID()).blocksBroken++;
		this.state.setDirty();
	}

	void onAssault(ServerPlayer player) {
		this.assaultUntil.put(player.getUUID(), this.level().getGameTime() + ASSAULT_TICKS);
	}

	/** Puts back everything changed since the run began. Returns how many blocks that was. */
	public int restoreBlocks() {
		Map<BlockPos, BlockState> originals = new HashMap<>(this.state.originals);
		int changed = 0;
		this.busy = true;
		try {
			// Exactly as they were, without neighbours reacting to a half finished wall.
			for (Map.Entry<BlockPos, BlockState> entry : originals.entrySet()) {
				if (!this.level().getBlockState(entry.getKey()).is(entry.getValue().getBlock())) {
					changed++;
				}
				this.level().setBlock(entry.getKey(), entry.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		} finally {
			this.busy = false;
		}
		this.state.originals.clear();
		this.state.setDirty();
		this.freeStuckPlayers(originals.keySet());
		this.applyDoors();
		this.reconnect(originals.keySet());
		this.applyLights();
		return changed;
	}

	/** Bars also hold on to doors, which may have been open when the bars were recorded and be shut now. */
	private void reconnect(Set<BlockPos> restored) {
		this.busy = true;
		try {
			for (BlockPos pos : restored) {
				BlockState current = this.level().getBlockState(pos);
				if (current.getBlock() instanceof CrossCollisionBlock) {
					this.level().setBlock(pos, Block.updateFromNeighbourShapes(current, this.level(), pos),
							Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		} finally {
			this.busy = false;
		}
	}

	/** Another player may be standing in a hole that just closed. */
	private void freeStuckPlayers(Set<BlockPos> restored) {
		for (ServerPlayer player : this.prisoners()) {
			BlockPos feet = player.blockPosition();
			if ((restored.contains(feet) || restored.contains(feet.above())) && !this.level().noCollision(player)) {
				this.sendToCell(player);
			}
		}
	}

	// ---- Capture ----

	/**
	 * A guard caught this player: back to the cell, tools taken, every broken block repaired.
	 * Safe to call repeatedly. Returns false if nothing happened.
	 */
	public boolean capture(ServerPlayer player, Entity guard) {
		long now = this.level().getGameTime();
		Long last = this.lastCapture.get(player.getUUID());
		if (!this.isPrisoner(player) || last != null && now - last < CAPTURE_COOLDOWN) {
			return false;
		}
		Offence offence = this.offence(player);
		this.lastCapture.put(player.getUUID(), now);
		this.crimes.remove(player.getUUID());
		this.assaultUntil.remove(player.getUUID());
		this.rollCallExcused.add(player.getUUID());
		this.state.prisoners.get(player.getUUID()).timesCaught++;
		this.state.lockdownTicks = 0;

		player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
		this.confiscate(player);
		this.sendToCell(player);
		int repaired = this.restoreBlocks();
		player.playNotifySound(ModSounds.CAUGHT, SoundSource.PLAYERS, 1.0F, 1.0F);
		title(player, Component.translatable("title.mcprison.caught").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
				Component.translatable(offence.messageKey()));
		if (repaired > 0) {
			player.sendSystemMessage(Component.translatable("message.mcprison.repaired", repaired).withStyle(ChatFormatting.GRAY));
		}
		return true;
	}

	/** Takes contraband out of the inventory. Whatever is inside a contraband pouch stays hidden. */
	private void confiscate(ServerPlayer player) {
		int taken = 0;
		if (player.containerMenu.getCarried().is(ModTags.CONTRABAND)) {
			player.containerMenu.setCarried(ItemStack.EMPTY);
			taken++;
		}
		player.closeContainer();
		Container inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(ModTags.CONTRABAND)) {
				taken += stack.getCount();
				inventory.setItem(slot, ItemStack.EMPTY);
			}
		}
		if (taken > 0) {
			player.sendSystemMessage(Component.translatable("message.mcprison.confiscated", taken).withStyle(ChatFormatting.GRAY));
		}
	}

	// ---- Meals and lockers ----

	public void serveMeal(ServerPlayer player) {
		if (!this.isPrisoner(player)) {
			return;
		}
		if (!this.period().isMeal() || this.isLockdown()) {
			hint(player, "message.mcprison.no_meal");
			return;
		}
		PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
		long meal = this.level().getDayTime() / PrisonSchedule.DAY * PrisonSchedule.ENTRIES.size() + PrisonSchedule.indexAt(this.level().getDayTime());
		if (prisoner.lastMeal == meal) {
			hint(player, "message.mcprison.already_ate");
			return;
		}
		prisoner.lastMeal = meal;
		this.state.setDirty();
		player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.PRISON_MEAL));
		player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.0F);
	}

	public void searchLocker(ServerPlayer player, BlockPos lower) {
		if (!this.isPrisoner(player)) {
			return;
		}
		long today = this.level().getDayTime() / PrisonSchedule.DAY;
		Long searched = this.state.searchedLockers.get(lower);
		if (searched != null && searched == today) {
			hint(player, "message.mcprison.locker_empty");
			return;
		}
		this.state.searchedLockers.put(lower.immutable(), today);
		this.state.setDirty();
		this.level().playSound(null, lower, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.6F, 1.2F);
		LootTable table = this.server.reloadableRegistries().getLootTable(
				ResourceKey.create(Registries.LOOT_TABLE, MCPrison.id("gameplay/locker")));
		LootParams params = new LootParams.Builder(this.level())
				.withParameter(LootContextParams.ORIGIN, player.position())
				.withParameter(LootContextParams.THIS_ENTITY, player)
				.create(LootContextParamSets.CHEST);
		MutableComponent found = Component.empty();
		boolean any = false;
		for (ItemStack stack : table.getRandomItems(params)) {
			if (any) {
				found.append(", ");
			}
			found.append(stack.getCount() + " ").append(stack.getHoverName());
			any = true;
			player.getInventory().placeItemBackInInventory(stack);
		}
		player.displayClientMessage(any ? Component.translatable("message.mcprison.locker_found", found)
				: Component.translatable("message.mcprison.locker_empty"), true);
	}

	// ---- Escape and the next sentence ----

	void escape(ServerPlayer player) {
		PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
		prisoner.escaped = true;
		this.state.setDirty();
		ServerBossEvent bar = this.bars.remove(player.getUUID());
		if (bar != null) {
			bar.removeAllPlayers();
		}
		player.setRespawnPosition(Level.OVERWORLD, this.surface(player.blockPosition()), player.getYRot(), true, false);
		player.playNotifySound(ModSounds.ESCAPE, SoundSource.PLAYERS, 1.0F, 1.0F);
		award(player, "escape");
		player.sendSystemMessage(Component.translatable("message.mcprison.new_sentence").withStyle(ChatFormatting.GRAY));
		int seconds = (int) ((this.level().getGameTime() - prisoner.arrivedAt) / 20);
		if (ServerPlayNetworking.canSend(player, ModNetworking.EscapedPayload.TYPE)) {
			ServerPlayNetworking.send(player, new ModNetworking.EscapedPayload(this.day(), prisoner.timesCaught, prisoner.blocksBroken, seconds));
		} else {
			title(player, Component.translatable("title.mcprison.escaped").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
					Component.translatable("title.mcprison.escaped.subtitle"));
		}
		if (this.isLockdown() && this.prisoners().isEmpty()) {
			this.endLockdown();
		}
	}

	private BlockPos surface(BlockPos pos) {
		return this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
	}

	public void requestNewSentence(ServerPlayer player) {
		PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
		if (this.state.layout == null || prisoner == null || !prisoner.escaped) {
			return;
		}
		if (!this.prisoners().isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.mcprison.others_inside").withStyle(ChatFormatting.YELLOW));
			return;
		}
		this.newSentence();
	}

	/** Moves everyone to a freshly generated prison, away from the old one. */
	public void newSentence() {
		if (this.state.layout == null) {
			return;
		}
		PrisonLayout old = this.state.layout;
		PrisonPopulation.clear(this.level(), old);
		this.keepLoaded(old, false);
		this.state.sentence++;
		BlockPos origin = old.origin().offset(SENTENCE_SPACING, 0, 0);
		this.build(origin);
		long tomorrow = (this.level().getDayTime() / PrisonSchedule.DAY + 1);
		this.level().setDayTime(tomorrow * PrisonSchedule.DAY);
		this.state.firstDay = tomorrow;
		this.lastIndex = -1;
		this.lastDayTime = -1;
		this.crimes.clear();
		this.assaultUntil.clear();
		this.state.prisoners.values().forEach(prisoner -> prisoner.settled = false);
		for (ServerPlayer player : List.copyOf(this.server.getPlayerList().getPlayers())) {
			this.sendFootprint(player);
			PrisonState.Prisoner prisoner = this.state.prisoners.get(player.getUUID());
			if (prisoner != null) {
				this.settle(player, prisoner);
			}
		}
	}

	// ---- Helpers ----

	private List<ServerPlayer> prisoners() {
		List<ServerPlayer> result = new ArrayList<>();
		for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
			if (this.isPrisoner(player)) {
				result.add(player);
			}
		}
		return result;
	}

	private void playToPrisoners(SoundEvent sound, float volume) {
		this.prisoners().forEach(player -> player.playNotifySound(sound, SoundSource.BLOCKS, volume, 1.0F));
	}

	private void broadcast(Component message) {
		this.prisoners().forEach(player -> player.sendSystemMessage(message));
	}

	public static void hint(ServerPlayer player, String key, Object... args) {
		player.displayClientMessage(Component.translatable(key, args), true);
	}

	private static void title(ServerPlayer player, Component title, Component subtitle) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
		player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
		player.connection.send(new ClientboundSetTitleTextPacket(title));
	}

	private void award(ServerPlayer player, String name) {
		AdvancementHolder advancement = this.server.getAdvancements().get(MCPrison.id(name));
		if (advancement != null) {
			player.getAdvancements().award(advancement, "granted");
		}
	}
}
