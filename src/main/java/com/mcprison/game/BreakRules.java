package com.mcprison.game;

import com.mcprison.registry.ModBlocks;
import com.mcprison.registry.ModItems;
import com.mcprison.registry.ModSounds;
import com.mcprison.registry.ModTags;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Which tool breaks which block. Without the right tool a prison block takes no damage at all. */
public final class BreakRules {
	private static final int DEFAULT_TICKS = 60;
	private static final Map<Block, Integer> TICKS = Map.ofEntries(
			Map.entry(ModBlocks.PRISON_WALL, 160),
			Map.entry(ModBlocks.CRACKED_PRISON_WALL, 100),
			Map.entry(ModBlocks.PRISON_FLOOR, 120),
			Map.entry(ModBlocks.REINFORCED_CONCRETE, 400),
			Map.entry(ModBlocks.CELL_BARS, 140),
			Map.entry(ModBlocks.CELL_DOOR, 240),
			Map.entry(ModBlocks.SECURITY_DOOR, 400),
			Map.entry(ModBlocks.VENT_COVER, 60),
			Map.entry(ModBlocks.CHAIN_LINK_FENCE, 40),
			Map.entry(ModBlocks.RAZOR_WIRE, 60));

	private BreakRules() {
	}

	/** True if the prison rules decide how this block breaks, false if vanilla does. */
	public static boolean applies(BlockState state, Player player, BlockPos pos) {
		if (state.isAir() || player.getAbilities().instabuild) {
			return false;
		}
		if (state.is(ModTags.PRISON_BLOCKS)) {
			return true;
		}
		// Grass tufts and flowers still pop off by hand.
		return state.getDestroySpeed(player.level(), pos) != 0.0F && PrisonArea.contains(player.level(), pos);
	}

	/** The tool this block needs, or null if nothing breaks it. */
	public static Item toolFor(BlockState state) {
		if (state.is(ModTags.NEEDS_SPOON)) {
			return ModItems.SPOON;
		}
		if (state.is(ModTags.NEEDS_SCREWDRIVER)) {
			return ModItems.SCREWDRIVER;
		}
		if (state.is(ModTags.NEEDS_WIRE_CUTTERS)) {
			return ModItems.WIRE_CUTTERS;
		}
		if (state.is(ModTags.NEEDS_FILE)) {
			return ModItems.FILE;
		}
		if (state.is(ModTags.NEEDS_MAKESHIFT_PICKAXE)) {
			return ModItems.MAKESHIFT_PICKAXE;
		}
		return null;
	}

	/** Damage per tick, 1 being a whole block. */
	public static float progress(BlockState state, Player player, BlockPos pos) {
		if (state.getDestroySpeed(player.level(), pos) < 0.0F) {
			return 0.0F;
		}
		Item tool = toolFor(state);
		if (tool == null || !player.getMainHandItem().is(tool)) {
			return 0.0F;
		}
		return 1.0F / TICKS.getOrDefault(state.getBlock(), tool == ModItems.SPOON ? 30 : DEFAULT_TICKS);
	}

	public static SoundEvent toolSound(Item tool) {
		if (tool == ModItems.SCREWDRIVER) {
			return ModSounds.TOOL_UNSCREW;
		}
		if (tool == ModItems.WIRE_CUTTERS) {
			return ModSounds.TOOL_SNIP;
		}
		return tool == ModItems.FILE ? ModSounds.TOOL_FILE : ModSounds.TOOL_CHIP;
	}
}
