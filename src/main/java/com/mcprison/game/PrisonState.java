package com.mcprison.game;

import com.mcprison.MCPrison;
import com.mcprison.prison.PrisonLayout;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** Everything about the prison that is saved with the world. */
public class PrisonState extends SavedData {
	/** What is remembered about one player. */
	public static class Prisoner {
		int cell;
		boolean settled;
		boolean escaped;
		int timesCaught;
		int blocksBroken;
		long arrivedAt;
		/** Meal period last eaten in, counted from the start of the world, or -1. */
		long lastMeal = -1;

		private CompoundTag save() {
			CompoundTag tag = new CompoundTag();
			tag.putInt("cell", this.cell);
			tag.putBoolean("settled", this.settled);
			tag.putBoolean("escaped", this.escaped);
			tag.putInt("times_caught", this.timesCaught);
			tag.putInt("blocks_broken", this.blocksBroken);
			tag.putLong("arrived_at", this.arrivedAt);
			tag.putLong("last_meal", this.lastMeal);
			return tag;
		}

		private static Prisoner load(CompoundTag tag) {
			Prisoner prisoner = new Prisoner();
			prisoner.cell = tag.getInt("cell");
			prisoner.settled = tag.getBoolean("settled");
			prisoner.escaped = tag.getBoolean("escaped");
			prisoner.timesCaught = tag.getInt("times_caught");
			prisoner.blocksBroken = tag.getInt("blocks_broken");
			prisoner.arrivedAt = tag.getLong("arrived_at");
			prisoner.lastMeal = tag.getLong("last_meal");
			return prisoner;
		}
	}

	PrisonLayout layout;
	int sentence;
	long firstDay;
	int lockdownTicks;
	final Map<UUID, Prisoner> prisoners = new HashMap<>();
	/** What stood at each changed position before this run touched it. */
	final Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
	/** The day each locker was last searched. */
	final Map<BlockPos, Long> searchedLockers = new HashMap<>();

	public static PrisonState of(ServerLevel overworld) {
		return overworld.getDataStorage().computeIfAbsent(
				new SavedData.Factory<>(PrisonState::new, PrisonState::load, DataFixTypes.LEVEL), "mcprison");
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		if (this.layout != null) {
			PrisonLayout.CODEC.encodeStart(NbtOps.INSTANCE, this.layout)
					.resultOrPartial(error -> MCPrison.LOGGER.error("Could not save the prison layout: {}", error))
					.ifPresent(encoded -> tag.put("layout", encoded));
		}
		tag.putInt("sentence", this.sentence);
		tag.putLong("first_day", this.firstDay);
		tag.putInt("lockdown_ticks", this.lockdownTicks);
		CompoundTag players = new CompoundTag();
		this.prisoners.forEach((id, prisoner) -> players.put(id.toString(), prisoner.save()));
		tag.put("prisoners", players);
		ListTag blocks = new ListTag();
		this.originals.forEach((pos, state) -> {
			CompoundTag entry = new CompoundTag();
			entry.putLong("pos", pos.asLong());
			entry.put("state", NbtUtils.writeBlockState(state));
			blocks.add(entry);
		});
		tag.put("originals", blocks);
		ListTag lockers = new ListTag();
		this.searchedLockers.forEach((pos, day) -> {
			CompoundTag entry = new CompoundTag();
			entry.putLong("pos", pos.asLong());
			entry.putLong("day", day);
			lockers.add(entry);
		});
		tag.put("lockers", lockers);
		return tag;
	}

	public static PrisonState load(CompoundTag tag, HolderLookup.Provider registries) {
		PrisonState state = new PrisonState();
		if (tag.contains("layout")) {
			state.layout = PrisonLayout.CODEC.parse(NbtOps.INSTANCE, tag.get("layout"))
					.resultOrPartial(error -> MCPrison.LOGGER.error("Could not load the prison layout: {}", error))
					.orElse(null);
		}
		state.sentence = tag.getInt("sentence");
		state.firstDay = tag.getLong("first_day");
		state.lockdownTicks = tag.getInt("lockdown_ticks");
		CompoundTag players = tag.getCompound("prisoners");
		for (String id : players.getAllKeys()) {
			state.prisoners.put(UUID.fromString(id), Prisoner.load(players.getCompound(id)));
		}
		var blocks = registries.lookupOrThrow(Registries.BLOCK);
		for (Tag entry : tag.getList("originals", Tag.TAG_COMPOUND)) {
			CompoundTag block = (CompoundTag) entry;
			state.originals.put(BlockPos.of(block.getLong("pos")), NbtUtils.readBlockState(blocks, block.getCompound("state")));
		}
		for (Tag entry : tag.getList("lockers", Tag.TAG_COMPOUND)) {
			CompoundTag locker = (CompoundTag) entry;
			state.searchedLockers.put(BlockPos.of(locker.getLong("pos")), locker.getLong("day"));
		}
		return state;
	}
}
